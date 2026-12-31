param([switch]$Native,[switch]$NativeOnly)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
if(!(Test-Path "$env:JAVA_HOME/bin/javac.exe")){$env:JAVA_HOME="$env:USERPROFILE/.gradle/jdks/eclipse_adoptium-17-amd64-windows.2"}
$sdk=if($env:ANDROID_HOME){$env:ANDROID_HOME}else{"$env:LOCALAPPDATA/Android/Sdk"}
$env:Path="$env:JAVA_HOME/bin;$sdk/build-tools/35.0.0;$env:Path"
$jar="$sdk/platforms/android-35/android.jar"
$ndk="$sdk/ndk/28.2.13676358/toolchains/llvm/prebuilt/windows-x86_64/bin"
function Check-Build { if($LASTEXITCODE){throw "Build failed $LASTEXITCODE"} }
New-Item -ItemType Directory -Force build,build/lib,build/dex,build/classes,build/deps | Out-Null
foreach($pair in @('aarch64:arm64-v8a','x86_64:x86_64')){
 $t,$abi=$pair.Split(':')
 $lib="build/lib/$abi/libsurfer.so"
 if($Native -or !(Test-Path $lib)){
 New-Item -ItemType Directory -Force "build/lib/$abi" | Out-Null
 cargo build --manifest-path tinyasr/Cargo.toml --features c-api --release --target "$t-linux-android"; Check-Build
 & "$ndk/clang.exe" "--target=$t-linux-android29" -shared -fPIC -O2 -Itinyasr/include bridge.c "tinyasr/target/$t-linux-android/release/libtinyasr.a" -o $lib -llog -lm -ldl -latomic '-Wl,-z,max-page-size=16384,--gc-sections,--exclude-libs,ALL,-s,--no-undefined'; Check-Build
 }
}
if($NativeOnly){return}
foreach($spec in 'com.squareup.okhttp3/okhttp/4.12.0','com.squareup.okio/okio-jvm/3.6.0','org.jetbrains.kotlin/kotlin-stdlib/1.9.24'){
 $group,$artifact,$v=$spec.Split('/')
 $name="$artifact-$v.jar"
 if(!(Test-Path "build/deps/$name")){
 $cached=Get-ChildItem "$env:USERPROFILE/.gradle/caches/modules-2/files-2.1/$spec" -Filter $name -Recurse -ErrorAction SilentlyContinue | Select-Object -First 1
 if($cached){Copy-Item $cached.FullName build/deps}else{Invoke-WebRequest "https://repo.maven.apache.org/maven2/$($group.Replace('.','/'))/$artifact/$v/$name" -OutFile "build/deps/$name"}
 }
}
aapt2 compile --dir res -o build/res.zip;Check-Build
aapt2 link -o build/unsigned.apk -I $jar --manifest AndroidManifest.xml -A assets build/res.zip;Check-Build
$sources=(Get-ChildItem src/*.java).FullName
javac -source 17 -target 17 -encoding UTF-8 -classpath "$jar;build/deps/*" -d build/classes $sources;Check-Build
jar cf build/app.jar -C build/classes .;Check-Build
$deps=(Get-ChildItem build/deps/*.jar).FullName
d8 --release --min-api 29 --lib $jar --output build/dex build/app.jar $deps;Check-Build
jar uf build/unsigned.apk -C build/dex . -C build lib;Check-Build
zipalign -f -p 4 build/unsigned.apk build/aligned.apk;Check-Build
$key=Join-Path $PSScriptRoot '../surfer.p12'
if(!(Test-Path $key)){
 $pw=[guid]::NewGuid().ToString('N')
 Set-Content ../surfer.pw $pw -Encoding ascii
 keytool -genkeypair -keystore $key -storepass $pw -keypass $pw -alias surfer -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Surfer Local Build";Check-Build
}
apksigner sign --ks $key --ks-pass file:../surfer.pw --out build/Surfer.apk build/aligned.apk;Check-Build
apksigner verify --verbose build/Surfer.apk;Check-Build
Get-Item build/Surfer.apk | Select-Object Name,Length

