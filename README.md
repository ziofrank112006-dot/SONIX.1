# SONIX

SONIX is an Android-native, offline-first phone and voice assistant.

## Implemented in the current source
- Kotlin + Jetpack Compose Android application with SONIX dark/cyan interface.
- Android default-dialer role request and ACTION_DIAL entry point.
- Local contacts, name/number search, favorites and recent-call history (with Android permissions).
- T9 keypad search: entering keypad digits can find contacts by name or number.
- Voice call commands with an explicit spoken confirmation before dialing.
- On-device Android speech recognition when the device provides an offline recognizer.
- Piper-based Italian Serena High speech synthesis assets are downloaded during CI builds and packaged into the APK.
- Local Android Italian TTS fallback, but only when an installed voice reports that it does not require network access.
- In-call UI for incoming, active and held calls; explicit answer/reject, hold/resume, hang up and supported audio routes.
- Android CallStyle notifications with answer/reject for incoming calls and hang-up for ongoing calls.
- Local suspicious-number hint based on repeated calls; it never blocks calls automatically.

## Important limitations / remaining work
- WhatsApp incoming-call recognition is implemented through Android Notification Access: SONIX reads only WhatsApp call notifications and announces the caller name when it is present. It does not answer or reject WhatsApp calls. Notification Access must be enabled by the user in Android Settings; recognition depends on the caller details exposed by WhatsApp notifications.\n- The exact translucent right-side second-call overlay is not implemented; Android call notifications and the in-call screen are used instead.
- A voicemail flow that plays a greeting to the caller and records their message is not implemented. Android's public in-call APIs do not provide unrestricted access to inject audio into a cellular call or record both sides; this needs a supported carrier/voicemail integration or a different approved telephony design.
- Wake-button / hardware-key activation needs device-specific integration and testing.
- Spam identification is currently a conservative local heuristic, not a verified spam database.
- The offline speech recognizer depends on an offline Italian recognition service being available on the phone.
- The project has not yet been validated through real incoming/outgoing call tests on the target Nothing Phone 3a.

## Build
GitHub Actions installs the Android native build dependencies, fetches the Piper engine and Serena High Italian voice assets, then runs `gradle assembleDebug`. The resulting debug APK is published as the `SONIX-debug-apk` workflow artifact.

The application must remain within the agreed 2.5 GB maximum. Check the actual artifact size for each release build.
