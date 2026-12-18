# Dotkip 1.0.0 · release handoff

See [DEPLOYMENT.md](DEPLOYMENT.md) for the current distribution candidates, signing, store materials and remaining submission steps. The original QA history below describes development builds. The final evidence is in `build/deployment/verification.json`.

The final release adds in-app privacy information, preserves the ML Kit constructors used by the optimized Android scanner, and applies each edit to the latest draft so rapid Wi-Fi input keeps both fields. The signed Android candidate is in `build/deployment/android/`. The unsigned iOS device archive with matching symbols is in `build/deployment/ios/`.

## Handoff

The local [handoff directory](build/handoff) contains the packaged source, debug APK, unsigned AAB, simulator ZIP, unsigned device ZIP and SHA-256 checksums. To check the downloads, run `cd build/handoff && shasum -a 256 -c SHA256SUMS` from the original workspace. The ZIP for iOS devices contains an unsigned .app bundle, not a distributable IPA. Both iOS archives contain arm64 binaries. Install the simulator build with the following commands from the original project root after booting an arm64 simulator.

```sh
ditto -x -k build/handoff/Dotkip-simulator.zip .work/SimulatorInstall
xcrun simctl install booted .work/SimulatorInstall/Dotkip.app
xcrun simctl launch booted app.dotkip
```

## Build outputs

| Output | Path from the project root | Use |
|---|---|---|
| Android debug APK | `androidApp/build/outputs/apk/debug/androidApp-debug.apk` | Install locally for testing |
| Android release bundle | `androidApp/build/outputs/bundle/release/androidApp-release.aab` | Optimized with R8, unsigned |
| R8 map | `androidApp/build/outputs/mapping/release/mapping.txt` | Preserve alongside the final signed build |
| iOS Simulator | `.work/DerivedData/Build/Products/Debug-iphonesimulator/Dotkip.app` | ARM64 simulator only |
| iOS device Release | `build/deployment/ios/Dotkip.xcarchive/Products/Applications/Dotkip.app` | Unsigned ARM64 device build. Requires signing to install |
| Checks | `shared/build/test-results`, both modules' `build/outputs/androidTest-results`, `androidApp/build/reports`, `.work/DerivedData/Logs/Test` | Local generated reports |

Builds and machine settings are ignored by source control. Use the [README](README.md) to regenerate the artifacts.

## Checks performed

The [initial automated test results](docs/qa/passed.json) were extracted from Gradle reports and Xcode test logs. The initial iPhone checks used an iPhone 17e simulator after a simulator shell failure on the 17 Pro. The original Xcode tests also passed on an iPad mini (A17 Pro) simulator. See the [iPhone](docs/qa/iphone-create.png) and [iPad](docs/qa/ipad-create.png) screenshots.

- All eight Android host tests passed. The seven shared tests also passed on the iOS simulator. ZXing independently decoded nine payloads, including 582 emoji and a 2,331-byte text sample.
- On Android 15 and iOS 26.5, tested empty forms, five malformed links, missing and invalid passwords, a valid 64-digit hexadecimal key, and open and protected networks at either side of the 32-byte name limit. Invalid inputs disabled both export actions. Correcting an oversized message restored the preview and export.
- Both readers rejected an ordinary screenshot and read two QR images with exact payload matches. One contained punctuation, spaces, a line break, Nepali, a combining mark and emoji. The other contained 2,331 lowercase x characters. Verified scrolling and access to the result actions. Android required a half-size retry for the dense image. Neither device attempted to join a network.
- Android 15 API 35 arm64 emulator. Device tests passed for image reading and UI flows, including camera denial, Wi-Fi and clearing. Android lint reported no issues. Both debug APK and release AAB built.
- On the emulator a PNG saved through the native file dialog successfully decoded through the photo picker with camera access denied. A separate ZXing fixture shown to the emulated back camera produced the expected URL in airplane mode. The browser stayed closed. This checks the live frame pipeline with simulated imagery.
- The Android 15 emulator and iPhone 17e simulator each generated, saved and rescanned three PNGs through Dotkip. Multiline text, a URL with two query parameters and WPA credentials containing a colon all matched exactly. ZXing independently decoded the six files, and each pair of exports was byte-for-byte identical. The iPhone used **Browse Files** to read its exports. The **Photo Library** path and cancelling the Files picker were also verified.
- Verified sharing the generated PNG, copying the scan result and sharing the scan result for each of Text, Link and Wi-Fi on Android 15 and iOS 26.5. All 18 local transfers matched. Android used a separate share receiver. On iOS, a second app pasted the system share sheet’s Copy output and the direct clipboard values. ZXing decoded all six transferred PNGs. Cold-launch cleanup removed two interrupted iOS exports and preserved the saved files.
- Inspected Android light/dark rendering, a narrow 850 × 1600 window at 1.45 font scale, and landscape. See [Create](docs/qa/android-create.png), [Wi-Fi](docs/qa/android-wifi.png), and [camera result](docs/qa/android-scan.png).
- Apple device and simulator Kotlin targets compiled. Xcode produced a Release device app with code signing disabled. The six original Xcode checks passed on the iPhone 17e. The seven Xcode checks in that display run passed on the iPhone 17 Pro Max, including landscape layout, invalid link handling, export cleanup, the create and scan flow, and rotated and blank Core Image fixtures. An additional gallery UI check on that simulator verified the imported payload, landscape result actions and Scan again. Vision reported an unavailable inference context during the initial simulator run. The app now uses a Core Image fallback on Vision errors.

### Offline performance and repeated use

- Both debug test processes generated and decoded 480 unique local PNGs each with 480 exact matches per platform. Timings exclude the first ten warm-up cycles, disk writes, UI automation and preview debounce. Median time to generate a PNG and read a local file was 5.6 ms and 17.4 ms on the Android 15 emulator, and 11.0 ms and 16.1 ms on the iPhone 17e simulator. Each read used the platform image reader. Hardware timing and sustained camera use need separate checks.
- Android airplane mode was enabled with Wi-Fi and mobile data disabled. The emulator reported no default network. A test-only URLProtocol in the iOS process returned the offline error for HTTP and HTTPS. Only the control request reached the blocker. This left the Mac and system pickers connected.
- Across matched 120-cycle Android instrumentation runs, the highest sampled proportional set size fell from about 371 MiB to 252 MiB. During cycles 50–480 of the longer test, Android PSS ranged from 79.2 to 84.3 MiB. The iOS test process physical footprint ranged from 35.7 to 41.1 MiB over those cycles. These metrics count memory differently and samples can miss brief peaks.
- Separate UI checks generated 12 previews on Android and six on iOS. Each app scanned six local images and survived three background returns in the same process. Both native reader regression tests recovered from four corrupt files among 24 valid imports. Test-only blockers and timers were removed before rebuilding the apps.

### Display verification

- Tested light and dark themes, keyboards, rotation and larger text on Android 15 and iOS 26.5. Android display sizes included 840 × 1680, 960 × 1920, 1080 × 2400 and 1800 × 2560 pixels at 420 dpi. Checked system font scales of 1.0, 1.45 and 2.0. The original emulator settings were restored.
- Checked the iPhone 17e at the largest accessibility text size, iPhone 17 Pro Max in both orientations and iPad mini in both orientations with enlarged text. The 17e simulator stayed in portrait when asked to rotate. Verified the actual landscape dimensions on the Pro Max and iPad mini. iOS used the camera-unavailable screen and real system pickers.
- Verified 14 full-resolution preview screenshots independently with ZXing. Each yielded the original “Dotkip Test” payload. Android’s simulated camera frame, torch control and image chooser fit together in landscape. Enlarged labels stack when necessary. At the largest text sizes, short screens still require scrolling.

### Camera verification

The [camera test report](build/handoff/Camera-checks.html) includes permission, torch and scan result screenshots.

- On Android 15, checked initial and repeat denial, one-time and while-in-use grants, image import while denied and recovery after granting permission in Settings. The camera service reported the torch changing from off to on and back. Going Home and leaving Scan both released the camera. Returning showed the preview with the torch off.
- An isolated emulator fed QR images to the Android back camera. CameraX and ML Kit returned the expected link, text and Wi-Fi data. The scanner paused after each result. Scan again also worked when the same Wi-Fi code stayed in view.
- On iPhone 17e simulator, AVFoundation reported no camera. Verified retry, no torch control, file import and Scan again for three codes. A separate test build supplied simulated camera events for permission recovery, torch state, backgrounding, duplicate callbacks and repeated scans. Those checks do not exercise real AVFoundation capture or the iOS permission prompt. Physical-device testing remains required before release.

## Signing and distribution

No developer account, signing secret or provisioning profile is embedded. No app registration, upload, or publication has been performed.

1. Confirm ownership of the name, bundle ID and Android application ID. Both currently use `app.dotkip`. Keep the Android source namespace when changing the application ID. Update the main Xcode target and test bundle IDs as appropriate. The visible name lives in shared strings, Android `res/values/theme.xml` and Apple `Info.plist`.
2. Use the existing upload key with the [local signing and validation commands](DEPLOYMENT.md#android). Retain the R8 mapping, increment versionCode for subsequent releases, and verify a Play-generated install in internal testing.
3. In Xcode select the Dotkip app target, set the team and approved bundle ID under Signing & Capabilities, and choose an iOS device destination. Product → Archive creates a signed archive when credentials and provisioning are configured. Validate in Organizer. Increment the build number for subsequent uploads and run TestFlight QA before distribution.
4. Review the final dependency licenses, signing, privacy declarations and current store requirements. Prepare a public privacy policy and support URL. The entries below are draft metadata. No store approval or name availability is implied.

## Store copy

**Title** · Dotkip: QR Generator & Scanner  
**Apple subtitle** · Create, save and read offline  
**Google Play short description** · Make QR codes for links, text and Wi-Fi. Scan with your camera or a photo.  
**Apple keyword candidates** · reader,maker,wifi,link,text,photo,screenshot,png,share,camera

Create a QR code as you type. Share a link, a message or your guest Wi-Fi details, or save a crisp PNG for printing. Scan with the camera or choose a screenshot. Review the result before copying, sharing or opening a web address. Generation and decoding work offline. No account or scan history.

Suggested screenshot captions

1. Turn text and links into QR codes.
2. Share guest Wi-Fi without typing the password twice.
3. Scan a screenshot and check the link before opening it.

The title is 30 characters. The subtitle fits Apple's 30-character limit and the short description fits Google's 80-character limit. See [Apple product pages](https://developer.apple.com/app-store/product-page/), [Google Play metadata](https://support.google.com/googleplay/android-developer/answer/9898842) and [listing guidance](https://support.google.com/googleplay/android-developer/answer/13393723). A public search found no obvious exact-match QR app called Dotkip. This search does not establish trademark rights or reserve a listing.

## Data and permissions

The app stores no scan history, uses no app analytics, and has no backend. Camera access is requested in Scan. The system picker grants access to the selected image. A cloud-only photo or external destination can require connectivity. Generated files and clipboard data leave the app only after user actions. A saved QR or screenshot reveals its contents, including Wi-Fi passwords. Clear the form after sharing sensitive data.

Android uses the bundled ML Kit model. The release manifest removes INTERNET and ACCESS_NETWORK_STATE contributed by dependencies. The app runs without those permissions. Recheck the merged manifest and [ML Kit SDK disclosure guidance](https://developers.google.com/ml-kit/android-data-disclosure) and [terms](https://developers.google.com/ml-kit/terms) for each release. Google documents SDK diagnostics and metrics separately from on-device image processing. Android share files are scoped to the cache through FileProvider. Entries older than a day are cleaned at startup to allow delayed reads. Native file pickers and share targets handle subsequent storage.

On iOS, camera metadata and Vision/Core Image results are processed locally. Dotkip removes its temporary PNG after the native sheet returns. On the next cold launch it also checks for interrupted exports in its private temporary directory. Saved copies in Files and Photos remain under the user’s control. The compiled app references stat, fstat and mach_absolute_time. The included privacy manifest follows [JetBrains guidance for Compose](https://kotlinlang.org/docs/multiplatform/multiplatform-privacy-manifest.html). Review the final signed archive's privacy report against [Apple's required-reason rules](https://developer.apple.com/documentation/bundleresources/describing-use-of-required-reason-api) and complete both stores' declarations for the actual distributed binaries.

## Remaining physical-device QA

- Clean-install the signed builds, start in airplane mode and cross-scan each platform's screen and saved PNG with the other platform and stock readers. Include Unicode, dense data and escaped Wi-Fi names.
- Test actual focus, glare, low light, torch availability, multiple nearby codes, rotation, camera denial and Settings recovery. Background and resume each scanner. Confirm the camera stops on exit.
- Check native file save, cancellation, unavailable destinations, a large rotated photo, clipboard, share completion and browser handoff. Verify that credential-bearing and non-HTTP links never offer a browser action.
- Test TalkBack and VoiceOver, dynamic text, dark mode, reduced motion, landscape, small phones and a tablet. Confirm controls remain reachable with the keyboard raised.
