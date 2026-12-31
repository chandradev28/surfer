param([string]$Device='emulator-5574')
Set-Location $PSScriptRoot/..
$ErrorActionPreference='Stop'
if(!(Test-Path "$env:JAVA_HOME/bin/javac.exe")){$env:JAVA_HOME="$env:USERPROFILE/.gradle/jdks/eclipse_adoptium-17-amd64-windows.2"}
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{"$env:LOCALAPPDATA/Android/Sdk"}
$env:Path="$env:JAVA_HOME/bin;$sdk/build-tools/35.0.0;$sdk/platform-tools;$env:Path"
$jar="$sdk/platforms/android-35/android.jar"
New-Item -Type Directory -Force build/test/assets,build/test/dex | Out-Null
Copy-Item ../voice.pcm build/test/assets/
aapt2 link -o build/test/unsigned.apk -I $jar --manifest tests/manifest.xml -A build/test/assets
javac -encoding UTF-8 -classpath "$jar;build/classes" -d build/test tests/Probe.java
d8 --min-api 29 --lib $jar --output build/test/dex build/test/org/surfer/island/Probe.class
jar uf build/test/unsigned.apk -C build/test/dex .
apksigner sign --ks ../surfer.p12 --ks-pass file:../surfer.pw --out build/test.apk build/test/unsigned.apk
adb -s $Device install -r build/test.apk
adb -s $Device shell am instrument -w org.surfer.probe/org.surfer.island.Probe
adb -s $Device uninstall org.surfer.probe
