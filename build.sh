#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
TOOLS="$SDK/build-tools/35.0.0"
ANDROID_JAR="$SDK/platforms/android-36/android.jar"
APK=TmCampusPurify-4.8.apk

rm -rf build
mkdir -p build/stubs build/classes build/dex

javac -encoding utf-8 --release 17 -d build/stubs $(find stubs -name '*.java')
javac -encoding utf-8 --release 17 -Xlint:deprecation -d build/classes \
    -classpath "$ANDROID_JAR:build/stubs" $(find src -name '*.java')
"$TOOLS/d8" --release --min-api 28 --lib "$ANDROID_JAR" --classpath build/stubs \
    --output build/dex $(find build/classes -name '*.class')

"$TOOLS/aapt2" compile --dir res -o build/res.zip
"$TOOLS/aapt2" link -o build/unsigned.apk -I "$ANDROID_JAR" \
    --manifest AndroidManifest.xml -A assets build/res.zip
(cd build/dex && zip -q ../unsigned.apk classes*.dex)
"$TOOLS/zipalign" -f -p 4 build/unsigned.apk build/aligned.apk

# 本地自签名；保留 sign.keystore 才能覆盖安装后续版本
[ -f sign.keystore ] || keytool -genkeypair -keystore sign.keystore -storepass android \
    -keypass android -alias purify -keyalg RSA -keysize 2048 -validity 10000 -dname CN=TmCampusPurify
"$TOOLS/apksigner" sign --ks sign.keystore --ks-pass pass:android --out "$APK" build/aligned.apk
rm -f "$APK.idsig"
echo "built $APK"
