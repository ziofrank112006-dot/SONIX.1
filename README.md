# SONIX

SONIX is an Android-native, offline-first voice and phone assistant.

## Foundation committed
- Kotlin + Jetpack Compose Android application.
- Italian Android text-to-speech test.
- Dark / cyan SONIX home screen.
- Android permissions declared as a foundation for phone features.
- GitHub Actions workflow for a debug APK build.

## Offline roadmap
- Offline Italian speech recognition using a bundled/downloadable acoustic model.
- Local Italian text-to-speech voice where available.
- On-device language model using a quantized model downloaded separately in the app.
- Offline contacts, call history and phone functions, subject to Android permissions and default-dialer role.

Large AI model files will not be committed to this repository. SONIX will download them separately after checking available storage, RAM and device compatibility.

## Build
Requires JDK 17 and Android SDK 36. Run `gradle assembleDebug`.
