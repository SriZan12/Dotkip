"""Build an unsigned device archive, verify it, or export an IPA with an installed profile."""
import argparse
import datetime
import hashlib
import os
from pathlib import Path
import plistlib
import re
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
DEST = ROOT/"build/deployment/ios"
APP_ID = "app.dotkip"
ARCHIVE = DEST/"Dotkip.xcarchive"


def check(condition, reason):
    if not condition:
        raise SystemExit(reason)


def profile_info(path):
    """Allow only an unexpired App Store profile matching this app and an installed identity."""
    check(path.is_file(), "Install the exact Dotkip App Store profile and pass its file path.")
    profile = plistlib.loads(subprocess.check_output(["security", "cms", "-D", "-i", path]))
    team, = profile["TeamIdentifier"]
    rights = profile["Entitlements"]
    check("iOS" in profile["Platform"] and profile["ExpirationDate"] > datetime.datetime.utcnow(),
          "Profile expired or wrong platform")
    check(rights.get("application-identifier") in {p+"."+APP_ID for p in profile["ApplicationIdentifierPrefix"]}
          and rights.get("com.apple.developer.team-identifier") == team, "Profile does not cover Dotkip")
    check(not profile.get("ProvisionsAllDevices") and "ProvisionedDevices" not in profile
          and not rights.get("get-task-allow") and rights.get("beta-reports-active"),
          "An App Store distribution profile is required")
    identities = subprocess.check_output(["security", "find-identity", "-v", "-p", "codesigning"], text=True)
    # Apple's identity selector uses a SHA-1 fingerprint to identify the certificate.
    matches = [hashlib.sha1(cert).hexdigest().upper() for cert in profile["DeveloperCertificates"]
               if hashlib.sha1(cert).hexdigest().upper() in identities]
    check(matches, "Install the distribution certificate with its matching private key")
    uuid = profile["UUID"]
    check(re.fullmatch(r"[A-Fa-f0-9-]{36}", uuid) and re.fullmatch(r"[A-Z0-9]{10}", team),
          "Invalid provisioning metadata")
    return team, uuid, matches[0]


def verify(archive, signed=False):
    props = plistlib.loads((archive/"Info.plist").read_bytes())["ApplicationProperties"]
    app = archive/"Products/Applications/Dotkip.app"
    info = plistlib.loads((app/"Info.plist").read_bytes())
    privacy = plistlib.loads((app/"PrivacyInfo.xcprivacy").read_bytes())
    for field in ("CFBundleIdentifier", "CFBundleShortVersionString", "CFBundleVersion"):
        check(props[field] == info[field], "Archive metadata mismatch")
    check(props["CFBundleIdentifier"] == APP_ID and props["Architectures"] == ["arm64"],
          "Unexpected bundle ID or device architecture")
    check(info["DTPlatformName"] == "iphoneos" and set(info["UIDeviceFamily"]) == {1, 2},
          "Build for iPhone and iPad devices")
    check(info["NSCameraUsageDescription"] and info["NSPhotoLibraryAddUsageDescription"]
          and info["ITSAppUsesNonExemptEncryption"] is False, "Review permissions and encryption")
    check(not privacy["NSPrivacyTracking"] and not privacy["NSPrivacyCollectedDataTypes"]
          and privacy["NSPrivacyAccessedAPITypes"], "Review privacy manifest")
    for resource in ["Assets.car", "AppIcon60x60@2x.png", "AppIcon76x76@2x~ipad.png",
                     "ThirdPartyNotices.txt", "compose-resources"]:
        check((app/resource).exists(), f"Missing {resource}")

    def uuid(path):
        return subprocess.check_output(["xcrun", "dwarfdump", "--uuid", path], text=True).split()[1]

    binary_id = uuid(app/"Dotkip")
    check(binary_id == uuid(archive/"dSYMs/Dotkip.app.dSYM"), "Mismatched app symbols")
    if signed:
        check(props["Team"] and props["SigningIdentity"], "Missing distribution signature")
        subprocess.run(["codesign", "--verify", "--deep", "--strict", app], check=True)
    print(APP_ID, info["CFBundleShortVersionString"], info["CFBundleVersion"],
          info["DTSDKName"], "arm64 device archive, matching dSYM", binary_id,
          "signed" if props.get("SigningIdentity") else "UNSIGNED")


def build(profile):
    archive = DEST/"Dotkip-Distribution.xcarchive" if profile else ARCHIVE
    settings = ["CODE_SIGNING_ALLOWED=NO"]
    if profile:
        team, uuid, cert = profile_info(profile)
        settings = ["CODE_SIGN_STYLE=Manual", f"DEVELOPMENT_TEAM={team}", f"CODE_SIGN_IDENTITY={cert}",
                    f"PROVISIONING_PROFILE_SPECIFIER={uuid}"]
    subprocess.run(["xcodebuild", "-project", "iosApp/Dotkip.xcodeproj", "-scheme", "Dotkip",
                    "-configuration", "Release", "-destination", "generic/platform=iOS",
                    "-derivedDataPath", ".work/DerivedData", "-archivePath", archive,
                    *settings, "archive"], cwd=ROOT, check=True)
    verify(archive, bool(profile))
    if profile:
        options = dict(method="app-store-connect", destination="export", teamID=team,
                       signingStyle="manual", signingCertificate=cert, provisioningProfiles={APP_ID: uuid},
                       manageAppVersionAndBuildNumber=False, uploadSymbols=True)
        with tempfile.NamedTemporaryFile(suffix=".plist") as config:
            config.write(plistlib.dumps(options))
            config.flush()
            subprocess.run(["xcodebuild", "-exportArchive", "-archivePath", archive,
                            "-exportPath", DEST/"export", "-exportOptionsPlist", config.name], check=True)
        check((DEST/"export/Dotkip.ipa").is_file(), "Missing distribution IPA")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_mutually_exclusive_group(required=True)
    modes.add_argument("--archive", action="store_true", help="Build without signing")
    modes.add_argument("--verify", action="store_true", help="Inspect the unsigned archive")
    modes.add_argument("--profile", type=Path, help="Export using an installed App Store profile")
    args = parser.parse_args()
    os.environ.setdefault("JAVA_HOME", "/Applications/Android Studio.app/Contents/jbr/Contents/Home")
    DEST.mkdir(parents=True, exist_ok=True)
    if args.verify:
        verify(ARCHIVE)
    else:
        build(args.profile)
