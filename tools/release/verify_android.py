"""Offline checks of the signed Android App Bundle and companion APK."""
import hashlib
import json
import os
from pathlib import Path
import ssl
import struct
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile
from android import DEST, JDK, ROOT, SDK, TOOLS


def check(condition, message):
    if not condition:
        raise SystemExit(message)


def run(*cmd):
    return subprocess.check_output(cmd, text=True)


def check_segments(data, name):
    check(data.startswith(b"\x7fELF\x02\x01"), f"Unexpected ABI: {name}")
    offset, = struct.unpack_from("<Q", data, 32)
    size, count = struct.unpack_from("<HH", data, 54)
    loads = [struct.unpack_from("<IIQQQQQQ", data, offset+i*size) for i in range(count)]
    loads = [header for header in loads if header[0] == 1]
    check(loads and all(h[-1] >= 16384 and (h[2]-h[3]) % 16384 == 0 for h in loads),
          f"Incompatible ELF segments: {name}")


def verify(directory):
    os.environ["JAVA_HOME"] = str(JDK.parent)
    os.environ["LC_ALL"] = "C"
    aab, = directory.glob("*.aab")
    apk = aab.with_suffix(".apk")
    cert = ssl.PEM_cert_to_DER_cert((directory/"upload-certificate.pem").read_text())
    fingerprint = hashlib.sha256(cert).hexdigest()
    check("jar verified." in run(JDK/"jarsigner", "-verify", aab), "Invalid bundle signature")
    signer = run(JDK/"keytool", "-printcert", "-jarfile", aab).replace(":", "").lower()
    check(fingerprint in signer, "Unexpected AAB certificate")
    sig = run(TOOLS/"apksigner", "verify", "--verbose", "--print-certs", apk)
    check(fingerprint in sig, "Unexpected APK certificate")
    run(TOOLS/"zipalign", "-c", "-P", "16", "4", apk)
    classpath = (ROOT/"build/bundletool-classpath.txt").read_text()
    tool = [JDK/"java", "-cp", classpath, "com.android.tools.build.bundletool.BundleToolMain"]
    bundle = f"--bundle={aab}"
    run(*tool, "validate", bundle)
    cfg = json.loads(run(*tool, "dump", "config", bundle))
    check(cfg["optimizations"]["uncompressNativeLibraries"]["alignment"] == "PAGE_ALIGNMENT_16K",
          "Incorrect 16 KB bundle alignment")
    manifest = ET.fromstring(run(*tool, "dump", "manifest", bundle))
    attr = "{http://schemas.android.com/apk/res/android}"
    version = manifest.get(attr+"versionName")
    code = manifest.get(attr+"versionCode")
    check(manifest.get("package") == "app.dotkip" and aab.stem == f"Dotkip-{version}-{code}", "Wrong app/version")
    check(manifest.find("application").get(attr+"debuggable", "false") == "false", "Debuggable")
    check(manifest.find("uses-sdk").get(attr+"targetSdkVersion") == "37", "Unexpected target")
    permissions = {tag.get(attr+"name") for tag in manifest if tag.tag.startswith("uses-permission")}
    check(permissions == {"android.permission.CAMERA", "app.dotkip.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"},
          f"Review permissions: {permissions}")
    # Component discovery runs at startup. Missing constructors break every scan
    # even though debug tests, lint and bundletool validation can all pass.
    registrars = {n.get(attr+"name").split(":", 1)[1] for n in manifest.iter("meta-data")
                  if n.get(attr+"name", "").startswith("com.google.firebase.components:com.google.mlkit.")}
    check(any(r.endswith(".BarcodeRegistrar") for r in registrars), "Missing ML Kit barcode component")
    with zipfile.ZipFile(aab) as bundle_file, zipfile.ZipFile(apk) as installed:
        dex = {p for p in installed.namelist() if p.endswith(".dex")}
        check(dex and {"base/dex/"+p for p in dex} == {p for p in bundle_file.namelist() if p.endswith(".dex")}
              and all(installed.read(p) == bundle_file.read("base/dex/"+p) for p in dex),
              "The APK and bundle must contain the same optimized code")
    for registrar in sorted(registrars):
        code = run(SDK/"cmdline-tools/latest/bin/apkanalyzer", "dex", "code", "--class", registrar, apk)
        check(any(line.startswith(".method public ") and " <init>()V" in line for line in code.splitlines()),
              f"Missing public constructor for {registrar}. Check the R8 configuration.")
    print(f"Matched DEX files and verified {len(registrars)} ML Kit component constructors")
    for file in [aab, apk]:
        with zipfile.ZipFile(file) as contents:
            names = contents.namelist()
            check(any(n.endswith("assets/ThirdPartyNotices.txt") for n in names), "Missing licenses")
            if file == aab:
                signed = contents.read("META-INF/MANIFEST.MF").replace(b"\r\n ", b"").decode()
                covered = {l[6:] for l in signed.splitlines() if l.startswith("Name: ")}
                check(all(n in covered or n.startswith("META-INF/") or n.endswith("/") for n in names),
                      "Unsigned bundle entries")
            native = [n for n in names if n.endswith(".so") and ("arm64-v8a/" in n or "x86_64/" in n)]
            check(native, "Missing native libraries")
            for name in native:
                check_segments(contents.read(name), name)
            print(f"{file.name}: signature, metadata and 16 KB checks passed for {len(native)} native libraries")
    print("Upload certificate SHA-256", fingerprint)


if __name__ == "__main__":
    verify(Path(sys.argv[1]) if len(sys.argv) > 1 else DEST)
