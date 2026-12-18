"""Local macOS signing for the Dotkip Android release. No Play account access."""
import argparse
import gzip
import json
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
OUTPUTS = ROOT / "androidApp/build/outputs"
DEST = ROOT / "build/deployment/android"
SDK = Path(os.environ.get("ANDROID_HOME", Path.home() / "Library/Android/sdk"))
TOOLS = SDK / "build-tools/37.0.0"
JDK = Path(os.environ.get("JAVA_HOME", "/Applications/Android Studio.app/Contents/jbr/Contents/Home")) / "bin"
STORE = Path.home() / "Library/Application Support/Dotkip/Signing/upload.p12"
ALIAS = "dotkip-upload"
SERVICE = "app.dotkip.play-upload"
LOOKUP = ["/usr/bin/security", "find-generic-password", "-s", SERVICE, "-a", ALIAS]


def create_key():
    """Explicit one-time setup. Refuse to change either half of an existing key."""
    STORE.parent.mkdir(mode=0o700, parents=True, exist_ok=True)
    if os.path.lexists(STORE) or subprocess.run(LOOKUP, capture_output=True).returncode != 44:
        raise SystemExit("Key or password already exists, or Keychain unavailable. No changes made.")
    password = secrets.token_hex(32)
    with tempfile.TemporaryDirectory(dir=STORE.parent) as directory:
        temp = Path(directory) / "upload.p12"
        subprocess.run([JDK/"keytool", "-genkeypair", "-storetype", "PKCS12", "-alias", ALIAS,
                        "-keyalg", "RSA", "-keysize", "4096", "-validity", "10950",
                        "-dname", "CN=Dotkip Upload", "-keystore", temp, "-storepass:env", "DOTKIP_STORE_PASS"],
                       env={**os.environ, "DOTKIP_STORE_PASS": password}, check=True)
        # Pass the random hex password over a pipe. Keep it out of command lines and logs.
        add = f'add-generic-password -a {ALIAS} -s {SERVICE} -l "Dotkip Play upload" -w {password}\n'
        result = subprocess.run(["/usr/bin/security", "-i"], input=add, capture_output=True, text=True)
        if result.returncode or read_password() != password:
            raise SystemExit("Could not confirm password storage in Keychain.")
        os.link(temp, STORE)
    print("Created a new local upload key in", STORE)


def read_password():
    result = subprocess.run(LOOKUP + ["-w"], capture_output=True, text=True)
    if result.returncode or not result.stdout.strip():
        raise SystemExit("Unlock Keychain or restore the Dotkip upload password.")
    return result.stdout.rstrip("\n")


def sign():
    if not STORE.is_file():
        raise SystemExit("Upload key missing. Restore the established key before signing.")
    folder = OUTPUTS / "apk/release"
    metadata = json.loads((folder/"output-metadata.json").read_text())
    item, = metadata["elements"]
    if metadata["applicationId"] != "app.dotkip" or metadata["variantName"] != "release":
        raise SystemExit("Unexpected package or variant")
    base = f'Dotkip-{item["versionName"]}-{item["versionCode"]}'
    env = {**os.environ, "DOTKIP_STORE_PASS": read_password()}
    params = ["-keystore", STORE, "-storepass:env", "DOTKIP_STORE_PASS"]
    DEST.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=DEST.parent) as folder_tmp:
        stage = Path(folder_tmp)
        aab, apk = stage/(base+".aab"), stage/(base+".apk")
        subprocess.run([JDK/"jarsigner", *params, "-signedjar", aab,
                        OUTPUTS/"bundle/release/androidApp-release.aab", ALIAS], env=env, check=True)
        subprocess.run([TOOLS/"apksigner", "sign", "--ks", STORE, "--ks-key-alias", ALIAS,
                        "--ks-pass", "env:DOTKIP_STORE_PASS", "--v4-signing-enabled", "false",
                        "--out", apk, folder/item["outputFile"]], env=env, check=True)
        subprocess.run([JDK/"keytool", "-exportcert", "-rfc", *params, "-alias", ALIAS,
                        "-file", stage/"upload-certificate.pem"], env=env, check=True)
        with (OUTPUTS/"mapping/release/mapping.txt").open("rb") as src, gzip.open(stage/(base+"-mapping.txt.gz"), "wb") as dest:
            shutil.copyfileobj(src, dest)
        subprocess.run(["python3", ROOT/"tools/release/verify_android.py", stage], check=True)
        for path in stage.iterdir():
            path.replace(DEST/path.name)
    print("Verified artifacts in", DEST)


if __name__ == "__main__":
    os.umask(0o077)
    os.environ["JAVA_HOME"] = str(JDK.parent)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--init-key", action="store_true", help="Create a NEW upload key only, once, for an unpublished app")
    if parser.parse_args().init_key:
        create_key()
    else:
        sign()
