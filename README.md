# Dotkip

For the signed Android release, iOS device archive, store materials and signing requirements, see the [deployment guide](DEPLOYMENT.md). Release tools use Python 3 on macOS, Xcode and the Android SDK command-line tools.

An offline QR generator and reader for Android and iOS. Create a code from text, a web address or Wi-Fi details. Save a PNG through the system file picker or share it. Scan live or choose a screenshot. Results stay on screen until you choose what to do.

To scan a code you just saved, go to **Scan → Choose image**. On Android, select the saved PNG in the photo picker. On iOS, select **Browse Files** and open it from the folder you chose in **Save PNG**. Use **Photo Library** for screenshots and photos.

The offline privacy policy is available at the bottom of **Create**. QR images preserve their contents in readable form, including a Wi-Fi password when supplied.

## Running the project

Tested on Apple Silicon with macOS 27.2.1, Android Studio's bundled JBR 25.0.4.1, Gradle 9.7.1, AGP 9.4.1, Kotlin 2.5.0, Compose Multiplatform and Material 3 1.13.0, Lifecycle 2.11.0, and Coroutines 1.11.0. The Android SDK needs platform 37.1 and build tools 37.0.0. Minimum Android API 26, target 37. The Apple app requires iOS 18.5 or later and an arm64 simulator or device. This minimum matches the linked ICU object in the Compose framework. Tested with Xcode 27.3 and iOS simulator runtime 26.5. Xcode is newer than the 27.0 entry in the [Kotlin compatibility table](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html). Recheck the table before upgrading.

Open the project root in Android Studio. Select the Android app configuration, or run the following from this directory on macOS. Set the SDK and JDK paths for your installation. The first build needs network access for dependencies. Installed apps can generate and scan offline.

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
./gradlew :androidApp:assembleDebug :androidApp:bundleRelease
adb install -r androidApp/build/outputs/apk/debug/androidApp-debug.apk
adb shell am start -n app.dotkip/.MainActivity
```

For iOS open `iosApp/Dotkip.xcodeproj` in Xcode. Choose scheme Dotkip and an installed simulator. The build phase runs `:shared:embedAndSignAppleFrameworkForXcode` and copies the shared resources. CocoaPods is unnecessary. To reproduce the simulator and unsigned device builds, run the following from the root with the environment above. Substitute an installed simulator name or ID if needed.

```sh
xcrun simctl list devices available
xcodebuild -project iosApp/Dotkip.xcodeproj -scheme Dotkip -configuration Debug \
  -destination 'platform=iOS Simulator,name=iPhone 17 Pro,OS=26.5' \
  -derivedDataPath .work/DerivedData -parallel-testing-enabled NO test
xcodebuild -project iosApp/Dotkip.xcodeproj -scheme Dotkip -configuration Release \
  -destination 'generic/platform=iOS' -derivedDataPath .work/DerivedData \
  CODE_SIGNING_ALLOWED=NO build
```

## Testing

```sh
./gradlew :shared:testAndroidHostTest :shared:iosSimulatorArm64Test
./gradlew :shared:compileKotlinIosArm64 :shared:compileKotlinIosSimulatorArm64
./gradlew :androidApp:lintDebug
# Use a clean English Android 15 emulator with camera access initially undecided.
./gradlew :androidApp:connectedDebugAndroidTest :shared:connectedAndroidDeviceTest
```

The host suite loads exported files through ImageIO, checks **every pixel** against the expected module grid, and reads the images using ZXing Core 3.5.4, a test-only dependency. Nine payloads cover combining marks, Nepali text, emoji sequences, whitespace, escaped Wi-Fi names and passwords, query strings, 582 rocket emoji and 2,331 lowercase bytes. Shared tests also cover higher numeric capacity, validation, superseded work, failures, permission recovery, and duplicate results. Emulator tests send fresh ZXing fixtures to the actual Android reader. The Xcode unit test generates its own fixtures with Core Image. Both native readers additionally see rotated and blank images. Android and iOS UI tests also check that an invalid edit clears a valid preview and disables both export actions.

If ML Kit finds no code in an imported image at least 1,024 pixels on its longer side, Android retries once at half size. This recovers sharp, dense codes missed at full resolution. The first successful result is kept. Live camera frames are unaffected. Both apps keep long scan results selectable in a scrollable area above the actions.

### Repeated imports and offline checks

The Android device and iOS unit suites reuse the same temporary path for 24 changing payloads and four corrupt images. Both verify recovery on the next valid file. Android serializes still-image imports on a shared I/O worker and releases private bitmaps after ML Kit finishes. The shared PNG writer fills one final byte buffer directly from the packed pixel rows.

To verify offline behavior, start with locally available files. Run in airplane mode with Wi-Fi off, generate a code, save it locally, scan it back and compare the entire result. Repeat after backgrounding. On the iOS simulator, an HTTP failure injected into a test process covers a narrower case than airplane mode on a physical iPhone. Opening a web page, retrieving cloud-only photos and delivery by third-party share targets can require a connection.

### Display regression checks

On an English phone, create a code with the keyboard visible, dismiss the keyboard, rotate the screen and confirm that the draft, preview and actions survive. The Android LayoutTest and the iOS landscape UI test cover this flow. The iOS test checks the actual window size and reports a skip if the simulator never rotates. Use a rotation-capable destination such as the iPhone 17 Pro Max to exercise the landscape assertions.

Repeat with the system dark theme, large text, a narrow display and a tablet. Verify the full camera guide or camera fallback, Choose image, result selection, Copy, Share and Scan again. With a large font and short viewport, scroll down to reach the lower controls.

## Implementation decisions

- [Android's KMP library plugin](https://developer.android.com/kotlin/multiplatform/plugin) separates the Android application from `shared`. The iOS app embeds a static framework. Both hosts present the same Compose screens. See [KMP project migration](https://kotlinlang.org/docs/multiplatform/multiplatform-project-agp-9-migration.html).
- In `shared/src/commonMain/kotlin/app/dotkip`, `Payload.kt` parses requests and defines link policy. `Qr.kt` adapts the encoder. `Png.kt` writes portable 1-bit PNGs using uncompressed DEFLATE blocks. `DotkipModel.kt` owns immutable screen state and debounced encoding. A generation token rejects stale camera and picker callbacks. No database, network repository or DI container is needed.
- The shared [ViewModel](https://kotlinlang.org/docs/multiplatform/compose-viewmodel.html) receives actions and exposes StateFlow. The route collects it with lifecycle awareness. Screen composables render state, keep visual-only state local and invoke callbacks. The two tabs share one destination. Android Back leaves a result before leaving Scan. iOS pickers and share sheets use native dismissal. The layout scrolls in compact windows, caps the content width on tablets, accommodates the keyboard and uses semantic controls. See [Compose data flow](https://developer.android.com/develop/ui/compose/architecture), [accessible Compose](https://kotlinlang.org/docs/multiplatform/compose-accessibility.html), and [Apple accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility).
- The shared Compose layout uses the available safe width and window aspect ratio. A wide landscape window places the form and preview side by side. A width of 840 dp also enables two panes in portrait. Shorter screens reduce the preview while retaining whole-pixel modules. Button pairs measure the actual content width and stack when labels would wrap. The page can still scroll with the keyboard open.
- `SystemActions.kt` separates platform services from the model. Android uses [CameraX](https://developer.android.com/media/camera/camerax/analyze) 1.7.0, [bundled ML Kit](https://developers.google.com/ml-kit/vision/barcode-scanning/android) 17.3.0 and [Photo Picker](https://developer.android.com/training/data-storage/shared/photopicker). Latest-frame backpressure bounds work. Frames close after processing. The preview is disposed when no longer resumed. Swift implements the host interface through [UIKit interop](https://kotlinlang.org/docs/multiplatform/compose-uikit-integration.html), [AVFoundation](https://developer.apple.com/documentation/avfoundation/avcapturemetadataoutput) and [Vision](https://developer.apple.com/documentation/vision/vndetectbarcodesrequest). ImageIO applies orientation and downsamples. A Core Image QR detector handles Vision failures such as a missing inference context on simulators.

### Encoder selection

| Candidate | Published source reviewed | Decision |
|---|---|---|
| [QRose](https://github.com/alexzhirkevich/qrose#encoders) | [1.3.1](https://central.sonatype.com/artifact/io.github.alexzhirkevich/qrose-encoder-matrix), MIT, Kotlin matrix API, Android and Apple targets | More release history. Its QR factory takes a specific mask and defaults to pattern 000. Explicit UTF-8 ECI and automatic mask scoring are easier to control with the other candidate. |
| [Goquati QR](https://github.com/goquati/qr) | [0.3.0](https://central.sonatype.com/artifact/io.github.goquati/qr), MIT, Kotlin/JVM and native Apple variants | Selected. Direct module lookup, automatic mask scoring, version selection and explicit ECI. Smaller pre-1.0 release history warrants the adapter and independent round-trip tests. |

Use standard QR Model 2 at error correction M. The encoder can raise correction when it costs no extra modules. It chooses numeric, alphanumeric or byte mode, with ECI 26 for non-ASCII text. An absolute numeric ceiling guards extreme input. The actual encoder decides format-specific capacity. Each renderer reads the same matrix, including the [four-module quiet zone](https://www.qrcode.com/en/howto/code.html). Exports round up to a whole scale above 1023 pixels. Dark mode never recolors the QR.

Text is preserved including whitespace. Link mode accepts a conservative HTTP(S) subset with DNS-style ASCII labels, unambiguous IPv4 or bracketed IPv6. Use punycode for internationalized hostnames, or Text to preserve other formats. Scanned addresses with ambiguous authorities, credentials or non-web schemes stay inert. Syntax validation cannot verify a site's trustworthiness. Binary content that cannot be represented as readable text is unsupported.

Wi-Fi network names can use up to [32 UTF-8 bytes](https://android.googlesource.com/platform/packages/modules/Wifi/+/refs/heads/main/service/java/com/android/server/wifi/WifiConfigurationUtil.java) before QR escaping. Dotkip rejects blank names and control characters. For interoperability, WPA/WPA2 Personal accepts [printable ASCII passphrases](https://developer.android.com/reference/android/net/wifi/WifiNetworkSpecifier.Builder#setWpa2Passphrase(java.lang.String)) of 8–63 characters or a [64-digit hexadecimal key](https://android.googlesource.com/platform/external/wpa_supplicant_8/+/master/wpa_supplicant/wpa_supplicant.conf). Some readers only support passphrases. Validation checks the format locally and never attempts to join a network. Anyone with a Wi-Fi QR image can read its credentials.

See [release notes and QA](RELEASE.md) for artifact paths, store copy, privacy and signing.
