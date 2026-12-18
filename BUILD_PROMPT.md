# Build Dotkip for Android and iOS

Act as the senior Kotlin Multiplatform engineer, mobile product designer, and release engineer responsible for shipping this app. Build a complete, working QR code generator and reader in this workspace for Android and iOS. Implement, run, inspect, and fix it in one pass. A plan, mockup, or collection of snippets is insufficient.

The product promise is simple. I can open the app, type or paste something, and share a scannable QR code in seconds. I can also read someone else's QR code, see exactly what it contains, and decide what to do next. Both core flows must work offline from first launch.

## 1. Start with evidence

Inspect the repository, local instructions, installed SDKs, JDK, Gradle, Xcode, and available devices. Scaffold a new project if empty. Preserve existing work. Verify current stable, mutually compatible versions against official Kotlin, Android, and Apple documentation and actual published artifacts. Pin dependencies, include the Gradle wrapper, and document the tested toolchain and minimum OS versions. Use a current KMP project layout with thin Android and iOS hosts and a shared KMP library.

Briefly compare credible QR encoders on target support, license, maintenance, Unicode fidelity, matrix access, and testability. Check the actual APIs before coding. Review current Compose guidance and both platforms' navigation and accessibility conventions. Record key decisions and source links in the README. Proceed directly to implementation, resolving routine choices yourself.

## 2. Make two flows excellent

- **Create** is the default. Offer Text, Link, and Wi-Fi, with Text selected. Show one relevant form at a time. Allow plain text and pasted URLs immediately. Preserve text exactly, including Unicode, spaces, and line breaks. Validate HTTP(S) links locally. For Wi-Fi, support open and WPA/WPA2 personal networks, correctly escape special characters, mask passwords by default, and explain that anyone scanning the code can read the credentials.
- Show a live preview after a short debounce. Clear stale previews immediately when input changes. Disable export until the visible QR matches the current input. Provide clear inline errors, Clear, Save PNG, and Share actions. Use the native file-save and share interfaces. Handle cancellation and failures honestly.
- **Scan** reads standard QR codes from the camera or a selected image, including screenshots made elsewhere. Request camera access only when needed. The system photo picker must work even if camera access is denied. Support a torch where available. Handle permission denial, Settings recovery, unavailable cameras, interruptions, no code found in an image, and multiple codes without silently choosing an unintended result.
- Pause after one successful scan. Show the full, selectable decoded value, Copy, Share, and Scan again. Treat content as untrusted. Only offer Open in browser for a parsed HTTP(S) URL with a valid host and no deceptive credentials. Show the destination before an explicit tap. Never automatically open a link, connect to Wi-Fi, execute a command, or send data. Handle unsupported binary payloads gracefully.

## 3. Share the right code

Use Kotlin Multiplatform and Compose Multiplatform with Jetpack Compose APIs and Material 3 for the shared UI. Keep native integration small and idiomatic.

- In `commonMain`, keep payload formatting, validation, QR matrix generation, scan interpretation, and screen state testable without UI or platform objects. Separate presentation, business rules, and adapters. Use constructor injection and small interfaces where dependencies cross a boundary. Avoid empty repositories, pass-through use cases, or a module per class.
- Use shared AndroidX ViewModels where screen state warrants them, immutable `UiState`, read-only `StateFlow`, lifecycle-aware collection, and unidirectional data flow. Route composables own effects and wire state to stateless screen composables. Hoist state to the lowest owner that needs it. Keep focus and purely visual state local. Keep cameras, activities, and view controllers out of ViewModels. Use structured coroutines, cancel obsolete work, and guard against late callbacks.
- Keep camera sessions, permission requests, photo picking, clipboard access, file export, sharing, and browser launching behind platform integrations. No backend, login, ads, app analytics, or persistent history. Never log payloads, passwords, or frames. Clean up temporary files safely after sharing. Review third-party SDK data practices before making privacy claims.

## 4. Prioritize QR reliability

- Start by evaluating QRose's Compose-independent `qrose-encoder-matrix` behind a `QrEncoder` interface. Prefer a verified common Kotlin encoder that returns a module matrix. Switch if compatibility or independent decode tests fail. Use a proven implementation of QR Model 2 with automatic version selection, appropriate mask selection, UTF-8 support, and error correction M by default. Let actual encoded capacity determine overflow.
- Render the preview and exported PNG from the same matrix. Use solid black square modules on opaque white in both themes, a clear four-module quiet zone on every side, whole-pixel scaling, and no interpolation, rounded modules, logos, or cropping. Export a lossless PNG at least 1024 pixels wide, sized to an integer multiple of the total module count including margins. Never export a screenshot. Keep encoding, decoding, and PNG work off the UI thread.
- On Android prefer CameraX with bundled ML Kit Barcode Scanning restricted to QR. Respect frame rotation, keep only the latest frame, and close every ImageProxy on all completion paths. On iOS prefer AVFoundation QR metadata capture for live scanning and Vision for still images. Configure and start capture off the main thread. Honor image orientation. Release camera resources on backgrounding or leaving Scan and prevent duplicate callbacks on resume.

## 5. Design a quiet, fast utility

Use a compact Create / Scan switch, a clear title, neutral surfaces, one restrained accent, readable typography, and consistent spacing. Lead with the input, then the centered QR preview, then the actions. In the empty state, use a brief helpful hint in place of a fake QR. Let the camera fill the scanning area with an unobtrusive framing guide and reachable controls. Keep transitions short and respect reduced motion. Avoid onboarding, decorative dashboards, gradients, oversized cards, and unnecessary animation.

Respect safe areas, the keyboard, Android back behavior, and iOS dismissal conventions. Support light and dark themes, large fonts, screen readers, accessible contrast, and generous touch targets. Use shared string resources. Check small screens, landscape, and larger displays. Inspect rendered screens on both platforms where possible and correct clipping, awkward spacing, and layout jumps.

## 6. Prove the app works

1. Run shared unit tests for payload escaping, exact text preservation, capacity boundaries, link safety, invalid input, rapid edits, duplicate scans, and recovery from errors.
2. Decode actual exported PNGs with an independent decoder and compare exact payloads. Include `Hello नमस्ते 👋`, multiline text, URL query parameters, Wi-Fi credentials with punctuation, and a near-capacity case. Verify the quiet zone and crisp module scaling. Test image import with independently generated QR fixtures, rotated images, and a photo without a QR.
3. Test the main UI flows and permission states. Run Android tests, lint, debug build, and release bundle build. Compile Kotlin for iOS device and simulator, build the Xcode app for an installed simulator, and run available iOS tests. Launch both apps wherever possible. Fix failures and rerun affected checks. Use real devices when available to scan each platform's output on the other, including in airplane mode.
4. Deliver all source files, build configuration, manifests, permission descriptions, original app icons, launch assets, tests, and a README with exact commands, artifact paths, signing instructions, privacy disclosure considerations, and a short physical-device QA checklist. No feature stubs, placeholder buttons, embedded credentials, or fabricated test results.

## 7. Prepare the release handoff

Use **Dotkip** as the working brand and **Dotkip: QR Generator & Scanner** as the proposed store title. Check for obvious name conflicts and verify current store metadata limits. Write a concise App Store subtitle, Google Play short description, natural search terms, and three screenshot captions based on shipped features. Flag unresolved naming and identifier decisions. Keep the display name easy to change.

Finish with a compact report of what works, exact checks passed or failed, build artifact locations, and outstanding release steps. Clearly distinguish a compiled build, emulator testing, real-device testing, and a signed release. If tooling, devices, or signing credentials are unavailable, complete every independent task and identify the exact remaining checks. Do not publish, register identifiers, or upload builds without explicit approval.

## Primary references to verify before building

- [KMP project structure and AGP compatibility](https://kotlinlang.org/docs/multiplatform/multiplatform-project-agp-9-migration.html), [Multiplatform ViewModel](https://kotlinlang.org/docs/multiplatform/compose-viewmodel.html), [Compose UI architecture](https://developer.android.com/develop/ui/compose/architecture), [Compose accessibility](https://kotlinlang.org/docs/multiplatform/compose-accessibility.html)
- [QRose encoder API](https://github.com/alexzhirkevich/qrose#encoders), [QRose on Maven Central](https://central.sonatype.com/artifact/io.github.alexzhirkevich/qrose-encoder-matrix), [alternative Kotlin encoder](https://github.com/goquati/qr), [DENSO WAVE sizing guidance](https://www.qrcode.com/en/howto/code.html)
- [CameraX analysis](https://developer.android.com/media/camera/camerax/analyze), [ML Kit barcode scanning](https://developers.google.com/ml-kit/vision/barcode-scanning/android), [ML Kit data disclosures](https://developers.google.com/ml-kit/android-data-disclosure), [Apple AVFoundation](https://developer.apple.com/documentation/avfoundation/avcapturemetadataoutput), [Apple Vision](https://developer.apple.com/documentation/vision/vndetectbarcodesrequest)
- [Apple App Store product page](https://developer.apple.com/app-store/product-page/), [Google Play metadata](https://support.google.com/googleplay/android-developer/answer/9898842?hl=en)
