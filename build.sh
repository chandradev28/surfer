#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
export PATH="$ANDROID_HOME/build-tools/35.0.0:$PATH"
jarfile="$ANDROID_HOME/platforms/android-35/android.jar"
ndk="$ANDROID_HOME/ndk/28.2.13676358/toolchains/llvm/prebuilt/linux-x86_64/bin"
mkdir -p build/{deps,classes,dex,lib}
for cpu in aarch64 x86_64; do
  abi="$cpu"
  if [[ "$cpu" = aarch64 ]]; then abi=arm64-v8a; fi
  mkdir -p "build/lib/$abi"
  cargo build --manifest-path tinyasr/Cargo.toml --features c-api --release --target "$cpu-linux-android"
  "$ndk/clang" "--target=${cpu}-linux-android29" -shared -fPIC -O2 -Itinyasr/include bridge.c \
    "tinyasr/target/$cpu-linux-android/release/libtinyasr.a" -o "build/lib/$abi/libsurfer.so" \
    -llog -lm -ldl -latomic -Wl,-z,max-page-size=16384,--gc-sections,--exclude-libs,ALL,-s,--no-undefined
done
for file in com/squareup/okhttp3/okhttp/4.12.0/okhttp-4.12.0.jar com/squareup/okio/okio-jvm/3.6.0/okio-jvm-3.6.0.jar org/jetbrains/kotlin/kotlin-stdlib/1.9.24/kotlin-stdlib-1.9.24.jar; do
  curl -fsSL --retry 3 "https://repo.maven.apache.org/maven2/$file" -o "build/deps/$(basename "$file")"
done
sha256sum -c checksums.txt
aapt2 compile --dir res -o build/res.zip
aapt2 link -o build/unsigned.apk -I "$jarfile" --manifest AndroidManifest.xml -A assets build/res.zip
javac -encoding UTF-8 -source 17 -target 17 -classpath "$jarfile:build/deps/*" -d build/classes src/*.java
jar cf build/app.jar -C build/classes .
d8 --release --min-api 29 --lib "$jarfile" --output build/dex build/app.jar build/deps/*.jar
jar uf build/unsigned.apk -C build/dex . -C build lib
zipalign -f -p 4 build/unsigned.apk build/aligned.apk
export SURFER_PASS="$(openssl rand -hex 24)"
keytool -genkeypair -keystore build/ci.p12 -storepass:env SURFER_PASS -keypass:env SURFER_PASS -alias surfer -keyalg RSA -keysize 3072 -validity 3650 -dname "CN=Surfer CI Test"
apksigner sign --ks build/ci.p12 --ks-pass env:SURFER_PASS --out build/Surfer.apk build/aligned.apk
apksigner verify --verbose --print-certs build/Surfer.apk
cd build
sha256sum Surfer.apk | tee SHA256SUMS

cd ..
if [[ "${RUN_CONTROL_TESTS:-}" == 1 ]]; then bash tests/controls.sh; fi
