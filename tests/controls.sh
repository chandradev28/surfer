#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/build-tools/35.0.0:$PATH"
jarfile="$ANDROID_HOME/platforms/android-35/android.jar"
mkdir -p build/probe/{classes,dex}
javac -encoding UTF-8 -source 17 -target 17 -cp "$jarfile:build/app.jar:build/deps/*" -d build/probe/classes tests/{ControlTest,Notes}.java
jar cf build/probe/tests.jar -C build/probe/classes .
d8 --min-api 29 --lib "$jarfile" --classpath build/app.jar --output build/probe/dex build/probe/tests.jar
cp tests/controls.xml build/probe/AndroidManifest.xml
aapt2 link -o build/probe/tests.apk -I "$jarfile" --manifest build/probe/AndroidManifest.xml -A tests/audio
jar uf build/probe/tests.apk -C build/probe/dex .
apksigner sign --ks build/ci.p12 --ks-pass env:SURFER_PASS build/probe/tests.apk
[[ "${GITHUB_ACTIONS:-}" == true ]] || exit 1
sudo setfacl -m "u:$(id -un):rw" /dev/kvm || sudo chmod 666 /dev/kvm
system="system-images;android-34;default;x86_64"
sdkmanager "$system" emulator >/dev/null
export ANDROID_USER_HOME="$RUNNER_TEMP/surfer-android"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
echo no | avdmanager create avd -n surfer -k "$system" -p "$ANDROID_AVD_HOME/surfer.avd" --force
test -f "$ANDROID_AVD_HOME/surfer.avd/config.ini"
printf 'avd.ini.encoding=UTF-8\npath=%s/surfer.avd\ntarget=android-34\n' "$ANDROID_AVD_HOME" > "$ANDROID_AVD_HOME/surfer.ini"
emulator -list-avds | grep -x surfer
adb start-server
emulator -avd surfer -no-window -no-snapshot -no-audio -no-boot-anim -gpu swiftshader -accel on >build/emu.log 2>&1 &
pid=$!
trap 'tail -35 build/emu.log; timeout 10 adb emu kill || true' EXIT
sleep 4
kill -0 "$pid"
timeout 180 bash -c 'until [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d "\r")" = 1 ]]; do sleep 2; done'
adb shell input keyevent 82
adb install -g build/Surfer.apk
adb install -g build/probe/tests.apk
timeout 100 adb shell am instrument -w org.surfer.probe/org.surfer.island.ControlTest | tee build/probe/results.txt
adb logcat -d -s SurferTest AndroidRuntime
grep -q 'controls=PASS' build/probe/results.txt
