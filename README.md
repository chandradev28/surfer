# Surfer 0.2

Android voice control for Android 10+ on ARM64 and x86-64. TinyASR handles English speech on the phone. Both modes use the same Android Accessibility controller. Gemini Live adds optional screen reasoning.

## Install

Open Actions → Build Surfer APK → a successful main run → Artifacts → Surfer-Android. Extract the ZIP and install Surfer.apk. Each CI build uses a fresh disposable signing key. Uninstall the previous test build first if signatures differ. This deletes local preferences and the saved API key. No key is needed for local commands.

1. Grant microphone access and notifications. Open **Phone controls** and enable **Surfer controls** in Accessibility. The app can inspect and interact with other apps. Enable this only on a build you trust. Android may restrict sensitive settings for sideloaded apps.
2. Check **Detected apps** for the launcher names Android exposes in this profile. **Notes app** lets you choose an exact app for “Open Notes”. Finish the notes app’s first-run setup manually.
3. Start **On device**, wait for Listening in the notification, then speak. Pause between requests. There is no wake word. Other voices can also cause actions. End the session when finished.
4. Use **Pause** or **End** in the notification. “Cancel” drops upcoming steps. “Stop” ends the session. Resume from the notification. OxygenOS controls which notifications appear as Fluid Cloud cards.

## Try these commands

| Say | Action |
| --- | --- |
| Open WhatsApp / Open the Notes app | Find a launcher entry and check the foreground app |
| Scroll down / Swipe down | Move down the page / move a finger down towards earlier content |
| Tap Search / Click on New note | Look for a visible label, description, hint or resource name |
| Tap Note and then type buy milk | Focus a field, enter text and read it back for verification |
| Type tomorrow | Append to the focused field |
| Take a note buy milk | Open Notes, look for a create button and enter text in the editor |
| Go back / Home / Recent apps | Android navigation |

Typing uses Android’s editable controls. Some custom editors, games, unlabeled buttons, secure windows and embedded web views expose insufficient information. Verify drafts yourself. Saving depends on the notes app. The controller declines ambiguous matches and filters common sensitive controls. These filters are imperfect. Keep payments, account management and private content outside sessions. A delivered gesture or accepted click does not prove an app completed the task.

## Live mode and privacy

Add your Google AI Studio key in the app. The default model is gemini-live-1. Local keystore encryption cannot protect a key on a compromised phone. Never put keys in GitHub. Live usage may cost money.

Android asks what to capture. During Live, Google receives screen frames at up to about one per second. Unmatched requests go as text. Accessibility tool responses can include short visible labels and the foreground package across apps, even when video capture covers only one app. The microphone audio stays local. Pause stops microphone input, screen sharing continues. End stops both. The app does not save recordings or frames.

For tasks beyond direct commands, Live can request navigation or app launches, inspect the current controls and propose a tap or draft. Review the notification and say “Confirm” or “Cancel” within 15 seconds. Actions expire after one minute or ten calls. Wait until spoken answers finish before giving another command. If Live disconnects, local controls continue. Start another session to reconnect.

## Implementation and tests

Inspired by [BUADive](https://github.com/AliSharjeell/BUADive), Surfer separates local commands from model decisions. Commands.java parses direct requests. Apps.java queries launcher activities. Control.java uses Accessibility actions and gesture fallbacks. Session.java sequences steps and cancels stale work. Cloud.java handles Gemini Live, screen capture, audio output and tools.

On Linux with the SDK, JDK 17, Rust and Android targets installed, run bash build.sh from a clean checkout. CI boots a disposable Android 14 emulator, installs a separate Notes test app and checks visible changes. The PCM files under tests/audio are synthesized English speech for testing only. CI exercises direct routing with the Live flag on. No Google credentials or remote model are involved.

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

