#!/usr/bin/env bash
# Builds StickRanger.apk with the bare Android SDK tools (no Gradle).
#
# Needs: a JDK (17+) and an Android SDK with platforms;android-34 and
# build-tools;34.0.0. The SDK is found from ANDROID_HOME / ANDROID_SDK_ROOT.
#
# Signing: by default every build is signed with the shared key committed in
# signing/shared.jks, so any build (local or GitHub) installs as an update over
# any other. Set KEYSTORE, KEYSTORE_PASS and KEY_ALIAS to use a different key.
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}}"
BT="$SDK/build-tools/${BUILD_TOOLS:-34.0.0}"
AJ="$SDK/platforms/android-34/android.jar"
[ -x "$BT/aapt2" ] || { echo "build-tools not found at $BT (set ANDROID_HOME)"; exit 1; }
[ -f "$AJ" ] || { echo "android-34 platform not found at $AJ"; exit 1; }

VERSION_CODE="${VERSION_CODE:-12}"
VERSION_NAME="${VERSION_NAME:-12.0}"

rm -rf build && mkdir -p build/gen build/classes build/dex
"$BT/aapt2" compile --dir res -o build/res.zip
"$BT/aapt2" link -o build/base.apk -I "$AJ" --manifest AndroidManifest.xml -R build/res.zip --java build/gen \
    --min-sdk-version 26 --target-sdk-version 34 --version-code "$VERSION_CODE" --version-name "$VERSION_NAME"

# Java 8 bytecode: build-tools 34's d8 trips on some newer class-file attributes.
javac -Xlint:-options -source 8 -target 8 -classpath "$AJ" -d build/classes $(find src build/gen -name '*.java')
"$BT/d8" --lib "$AJ" --min-api 26 --output build/dex $(find build/classes -name '*.class')

cp build/base.apk build/unsigned.apk
(cd build/dex && zip -q ../unsigned.apk classes.dex)
"$BT/zipalign" -f 4 build/unsigned.apk build/aligned.apk

if [ -n "${KEYSTORE:-}" ]; then
    KS="$KEYSTORE"; PASS="${KEYSTORE_PASS:?set KEYSTORE_PASS}"; ALIAS="${KEY_ALIAS:-stick}"
else
    # The shared key. It's public on purpose: this is a personal hobby app, and
    # one key for every build means updates always install over each other.
    KS="signing/shared.jks"; PASS="stickpass"; ALIAS="stick"
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$PASS" --ks-key-alias "$ALIAS" --out StickRanger.apk build/aligned.apk
"$BT/apksigner" verify StickRanger.apk
ls -la StickRanger.apk
