#!/bin/bash
# Gradleを使わず、Android SDKのツールだけでAPKを作ります。
# 必要: JDK 11以上 (JAVA_HOME)、Android SDK (ANDROID_HOME) の build-tools と platform
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
: "${JAVA_HOME:=/Applications/Android Studio.app/Contents/jre/Contents/Home}"
export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"
BT="$SDK/build-tools/${BUILD_TOOLS:-31.0.0}"
JAR="$SDK/platforms/${PLATFORM:-android-31}/android.jar"
KS="${KEYSTORE:-$HOME/.android/debug.keystore}"
KS_PASS="${KEYSTORE_PASS:-android}"

rm -rf build && mkdir -p build/{gen,classes,dex}
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java build/gen -o build/base.apk build/res.zip
javac -encoding utf-8 --release 8 -classpath "$JAR" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --release --min-api 26 --lib "$JAR" --output build/dex $(find build/classes -name '*.class')
(cd build/dex && zip -q ../base.apk classes.dex)
"$BT/zipalign" -f 4 build/base.apk build/aligned.apk
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$KS_PASS" --out build/yohaku.apk build/aligned.apk
"$BT/apksigner" verify build/yohaku.apk
ls -l build/yohaku.apk
