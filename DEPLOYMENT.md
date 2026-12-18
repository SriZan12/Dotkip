# Dotkip 1.0.0 · build 1

The Android release candidate is signed locally. The iOS device archive is unsigned and cannot be installed or uploaded until a distribution profile covers the app. Both targets use the provisional identifier `app.dotkip`. No store record, identifier registration, upload or publication has been made.

## Contents

The deployment ZIP mirrors `build/deployment/` with the iOS archive stored as a ZIP to preserve permissions. Run `shasum -a 256 -c SHA256SUMS` in the extracted directory. These files are private release materials. Only the website files and approved store assets belong on a public website or listing.

| File | Purpose |
|---|---|
| `android/Dotkip-1.0.0-1.aab` | Signed Google Play upload candidate |
| `android/Dotkip-1.0.0-1.apk` | Signed local QA build. Different certificate from debug and potentially from Play-installed copies |
| `android/upload-certificate.pem` | Public upload certificate |
| `android/Dotkip-1.0.0-1-mapping.txt.gz` | R8 crash symbol map. Retain for this exact release |
| `ios/Dotkip-unsigned.xcarchive.zip` | Xcode device archive with dSYM. Rebuild with the profile before App Store distribution |
| `store/` | English store copy, phone and tablet captures, Google Play artwork and static web drafts |
| `verification.json` | Local build and test evidence, certificate digest and artifact identities |

## Before reserving a listing

1. Confirm legal rights to Dotkip, the store name and both identifiers in your accounts. If the identifier changes, update the application ID, Xcode target and test identifiers, signing and verification scripts, provider authorities, and QA commands. Rebuild, retest and re-sign. Do not upload a package with a temporary ID.
2. Confirm the release version. Subsequent builds need a new Android `versionCode` in `androidApp/build.gradle.kts` and Apple `CURRENT_PROJECT_VERSION` in both app configurations. Keep `versionName` and `MARKETING_VERSION` aligned. Preserve each shipped build's signed output, dSYM, mapping and checksums separately before building another version.
3. Supply a publisher and a monitored public email using the command below. Publish the resulting two files together on a public HTTPS site with no login or region restrictions. Verify both URLs on a phone. Use the privacy URL on both stores, the support URL on Apple, and the same developer contact on both listings. Only the generated `website` directory is intended for hosting. The current `website-draft` pages have a visible draft label.

```sh
python3 tools/release/store.py --publisher "$PUBLIC_PUBLISHER" --email "$PUBLIC_SUPPORT_EMAIL"
```

The app presents its offline policy at the bottom of Create. The web generator reads the same shared strings. Review the public and app policies for consistency with the publisher's real support, retention and deletion practices. The draft assumes no developer collection of QR content. See [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/#privacy) and [Google Play user data requirements](https://support.google.com/googleplay/android-developer/answer/10144311).

## Android

A new, local RSA 4096 upload key was created for this first release candidate. It has never been registered with Google. If the Play application already exists, compare this public SHA-256 digest with the **upload** certificate in Play Console before proceeding. An existing application requires its registered upload key.

```text
a2539876e1f279592130649e15c9df716b46cf34c6aa627a1464aff1feaeaeea
```

**Back up the key before enrolling.** The private PKCS#12 file is in `~/Library/Application Support/Dotkip/Signing/upload.p12`. Its alias is `dotkip-upload`. Keychain Access holds a separate generic password labelled “Dotkip Play upload” under service `app.dotkip.play-upload`, account `dotkip-upload`. Store encrypted recovery copies of both items under publisher control, separately from the source and release archives. Verify restoration on a trusted machine by comparing the exported public fingerprint. Never send the keystore or password through chat or a store listing. The `--init-key` option creates a new identity only for a new unpublished app. Do not run it for updates or to replace a lost key.

### Rebuild locally on macOS

Use the SDK, JDK and Python 3 described in the README. Keep the credentials outside the checkout. Gradle produces unsigned artifacts, then the local script signs and validates both using the existing key. The init script makes the Android plugin's own bundletool available to the verifier. The Gradle classpath file is machine-specific and must be regenerated after moving the project.

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew -I tools/release/bundletool.init.gradle :androidApp:bundletoolClasspath \
  :shared:testAndroidHostTest :shared:iosSimulatorArm64Test :androidApp:lintRelease \
  :androidApp:assembleRelease :androidApp:bundleRelease
python3 tools/release/android.py
python3 tools/release/verify_android.py
```

The verifier checks signatures against the public certificate, bundletool validity, target API 37, permissions, identical APK and AAB DEX, ML Kit constructor retention, third-party notices, ZIP alignment, and each 64-bit native library's load segments. A self-signed upload certificate warning from jarsigner is expected. Keep R8 enabled. Removing the small rule in `androidApp/proguard-rules.pro` breaks ML Kit discovery in this release toolchain.

Use the [Play signing workflow](https://developer.android.com/studio/publish/app-signing) to enroll the app, keeping the upload key separate from Google's app signing key. Submit only the signed AAB for internal testing after authorization. Review the Play-generated splits and pre-launch results. Confirm actual installation, upgrade behavior and QR reader operation on a 16 KB device. Local checks cover the [target SDK](https://developer.android.com/google/play/requirements/target-sdk) and [16 KB packaging](https://developer.android.com/guide/practices/page-sizes) but do not replace a Play-delivered installation.

## Apple

The archive targets arm64, iOS 18.5 and later, iPhone and iPad, and uses the iOS 27.3 SDK. An Apple Distribution identity is present locally. No installed App Store provisioning profile covers `app.dotkip`. No unrelated developer team or profile was selected.

1. Confirm the team and explicit App ID in the Apple Developer account. Create or obtain a matching [App Store Connect distribution profile](https://developer.apple.com/help/account/provisioning-profiles/create-an-app-store-provisioning-profile/) with the appropriate certificate. Install it and the corresponding private key in the signing environment.
2. Run the local commands below from the project root. The profile argument requires a path to the installed profile. The script checks the app ID, team, expiration, distribution type and matching signing identity before building. It does not use automatic registration or upload.
3. Open the signed `Dotkip-Distribution.xcarchive` in Xcode Organizer. Validate the archive and review the generated privacy report. The manual export path is `build/deployment/ios/export/Dotkip.ipa`. This path is untested until a matching profile is installed. Preserve the signed archive's own dSYM.
4. After authorization, upload the signed build to App Store Connect and test it on TestFlight. Check [Apple's submission requirements](https://developer.apple.com/support/upcoming-requirements/) on upload day.

```sh
python3 tools/release/ios.py --archive
python3 tools/release/ios.py --verify
python3 tools/release/ios.py --profile "$INSTALLED_DOTKIP_APP_STORE_PROFILE"
```

## Store declarations and QA

- Suggested categories are Tools on Google Play and Utilities on Apple. No login, ads, in-app purchases or account creation. Complete ratings, content rights, distribution territories, pricing, audience and applicable business verification in each account.
- QR generation, camera processing and image decoding run locally. The Android package has no Internet or network-state permission. Review Google's [ML Kit disclosure guidance](https://developers.google.com/ml-kit/android-data-disclosure) against the final binary before answering Data safety. Review Apple privacy declarations against the signed app and its dependencies. Confirm that the [non-exempt encryption flag](https://developer.apple.com/documentation/bundleresources/information-property-list/itsappusesnonexemptencryption) can remain false for this offline QR utility. Wi-Fi QR codes store the supplied password in readable form.
- Use the supplied authentic captures with fictional data. Play includes a 512 × 512 icon, a 1024 × 500 feature graphic and four 1080 × 1920 phone captures. Apple includes three 1320 × 2868 phone and three 2064 × 2752 iPad captures. [Play specifications](https://support.google.com/googleplay/android-developer/answer/9866151) and [Apple specifications](https://developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications/) apply. To regenerate the artwork use `swift tools/release/graphics.swift`. The iOS UI test `testStoreScreens` saves screenshots as XCTest attachments.
- Physical acceptance is outstanding. Test install, upgrade, airplane-mode launch, live focus, torch, background and resume, denial recovery, first use without a network, and scanning each platform's display and exports from the other. Test cancellation, large photos, saved-file recovery, clipboard and share targets, VoiceOver and TalkBack. Confirm scan results never automatically open a link or join a network. See RELEASE.md in the source package for the extended checklist.
