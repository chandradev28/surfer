# Surfer 0.1

Speak with your phone

## GitHub Actions

Open Actions → Build Surfer APK → a successful main run → Artifacts → Surfer-Android. Extract the ZIP and install Surfer.apk. Each CI build uses a fresh disposable signing key. Uninstall an earlier build first if its signature differs. Uninstalling clears local data. Never enter your Gemini key in GitHub. The workflow builds without one.

On Linux with the Android SDK, JDK 17, Rust and both Android targets installed, run bash build.sh from a clean checkout. Use build.ps1 on Windows for persistent local signing.

Android 10+ voice island for ARM64 and x86-64. Native Android Java UI, a Rust TinyASR library linked via JNI and a direct Gemini Live WebSocket adapter. No root, sign-in server or built-in API key. This is an independent prototype inspired by BUADive's local command path, interruption handling and checks before dispatch. It does not embed its desktop automation code.

## Use

Install Surfer.apk. Open Surfer, grant microphone and display-over-other-apps access. In Phone controls, enable Surfer controls if you want navigation, scrolling or interaction with visible controls. Android may restrict Accessibility for sideloaded apps. Review the source and permissions before enabling it. You can revoke access in system Settings. The service ignores accessibility events and queries visible controls on supported commands.

Start On device. Tap the island to expand, drag vertically, tap the square to end. Speak English commands individually. Try Open Settings, Open Maps, Go home, Recent apps, Go back, Scroll down, Scroll up, Mute or Stop. Use the displayed launcher name. Stop or Cancel ends the whole session. Unmute by tapping. System permissions, installed apps and device restrictions affect results.

For Gemini Live, enter a personal Google AI Studio API key and a BidiGenerateContent Live model ID. The default is gemini-live-1. Key material is encrypted with Android Keystore and stored in private preferences. A personal key on a client can still be extracted on compromised devices. Do not ship shared keys. This client connects to Google directly and does not use a token server.

During an approved Live session Google receives mic audio, screen frames at up to about 1 fps and tool results. Network use, provider data terms, pricing and quota apply. Prefer sharing a single app. Mute stops audio input only. End stops screen capture too. The app does not write recordings or screen frames to disk. Avoid private screens, sensitive messages and credentials. No automatic reconnect. Start a fresh session after disconnect or orientation changes. Android can blank protected windows.

Gemini can ask for navigation, app launch, scrolling, exact-label taps or short drafts into focused empty fields. Review the target and action before approving. Approval is required for taps and drafts. Reject unexpected actions. This is not a security boundary against all misleading screen content. Multi-step completion relies on visual feedback and can be incorrect. A requested action only means dispatch. No unattended operation. There is no offline visual reasoning or general offline chat.

## Build from source on Windows

Use PowerShell 7, JDK 17, Rust stable (edition 2024), Android SDK platform 35, Build Tools 35.0.0 and NDK 28.2.13676358. Set JAVA_HOME and ANDROID_HOME. TinyASR is vendored in this repository. Model files and upstream source are included.

    rustup target add aarch64-linux-android x86_64-linux-android
    cd surfer
    ./build.ps1 -Native

The script uses Maven Central or the local Gradle cache for OkHttp, Okio and Kotlin stdlib. Output is build/Surfer.apk. Keep the generated ../surfer.p12 and ../surfer.pw private for signing updates. A new key cannot update a differently signed build. Do not commit secrets. For the optional engine smoke test install the APK on a disposable emulator and place a 16 kHz mono signed little-endian PCM English test clip in ../voice.pcm. Run ./tests/test.ps1 -Device emulator-5574 with the correct serial.

## Credits

- BUADive design reference at 41921bade7799797083c48477cfa0d583509f861, https://github.com/AliSharjeell/BUADive (MIT)
- TinyASR source and en-ru-uk.tzf.gz at c2e03f26442ab2e4b9e14c3919a85eede2f86d84, https://github.com/dkaraush/tinyasr (Apache 2.0). See tinyasr/README.md for training data credits.
- Silero VAD, https://github.com/snakers4/silero-vad (MIT)
- OkHttp 4.12.0, Okio JVM 3.6.0 (Square) and Kotlin stdlib 1.9.24 (JetBrains), Apache 2.0. See assets for license texts.
- Gemini Live is a separate proprietary API. https://ai.google.dev/api/live

