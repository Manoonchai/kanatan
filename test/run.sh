#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
export PATH="$sdk/build-tools/35.0.0:$sdk/platform-tools:$PATH"
jar="$sdk/platforms/android-35/android.jar"
./build.sh
mkdir -p build/instrument
javac --release 8 -Xlint:-options -cp "$jar:build/classes" -d build/instrument test/HardwareTest.java
d8 --lib "$jar" --classpath build/classes --min-api 24 --output build/instrument build/instrument/org/manoonchai/kanatan/*.class
aapt2 link -I "$jar" --manifest test/AndroidManifest.xml -o build/test.apk
zip -qj build/test.apk build/instrument/classes.dex
apksigner sign --ks debug.keystore --ks-pass pass:android build/test.apk
adb install --no-incremental -r Kanatan.apk
adb install --no-incremental -r build/test.apk
adb shell am instrument -w org.manoonchai.kanatan.test/org.manoonchai.kanatan.HardwareTest | tee build/result.txt
grep -q 'result=PASS' build/result.txt
