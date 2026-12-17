#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}
export PATH="$sdk/build-tools/35.0.0:$PATH"
jar="$sdk/platforms/android-35/android.jar"
rm -rf build
mkdir -p build/test build/classes build/assets
javac -d build/test src/{Kcm,Kanata,Chord}.java test/{LayoutTest,ConfigTest,ChordTest}.java
java -cp build/test org.manoonchai.kanatan.ConfigTest
java -cp build/test org.manoonchai.kanatan.LayoutTest
cp assets/* build/assets/
java -cp build/test org.manoonchai.kanatan.ChordTest
aapt2 compile --dir res -o build/res.zip
aapt2 link -I "$jar" --manifest AndroidManifest.xml -A build/assets -o build/base.apk build/res.zip
javac --release 8 -Xlint:-options -cp "$jar" -d build/classes src/{Layouts,Kcm,Kanata,Config,Chord,Bubble,KeyboardService,PhysicalKeys,Setup}.java
d8 --lib "$jar" --min-api 24 --output build build/classes/org/manoonchai/kanatan/*.class
zip -qj build/base.apk build/classes.dex
zipalign -f 4 build/base.apk build/aligned.apk
if [[ ! -f debug.keystore ]]; then
  keytool -genkeypair -keystore debug.keystore -storepass android -keypass android -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Kanatan Debug"
fi
apksigner sign --ks debug.keystore --ks-pass pass:android --out Kanatan.apk build/aligned.apk
apksigner verify Kanatan.apk
