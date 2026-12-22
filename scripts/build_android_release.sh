#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ANDROID_DIR="$ROOT_DIR/android"
OUTPUT_DIR="$ROOT_DIR/output"
KEYSTORE_PATH="$HOME/Keystores/balance-release.jks"
KEY_ALIAS="balance"
FINAL_APK="$OUTPUT_DIR/balance-android-release.apk"

if [ -z "${JAVA_HOME:-}" ] && [ -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]; then
    export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
fi

if [ -z "${ANDROID_HOME:-}" ] && [ -d "$HOME/Library/Android/sdk" ]; then
    export ANDROID_HOME="$HOME/Library/Android/sdk"
fi

if [ -z "${ANDROID_HOME:-}" ] || [ ! -d "$ANDROID_HOME/build-tools" ]; then
    echo "Error: ANDROID_HOME/build-tools not found." >&2
    exit 1
fi

BUILD_TOOLS_DIR="$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
if [ -z "$BUILD_TOOLS_DIR" ]; then
    echo "Error: No Android SDK build-tools version found under $ANDROID_HOME/build-tools." >&2
    exit 1
fi

ZIPALIGN="$BUILD_TOOLS_DIR/zipalign"
APKSIGNER="$BUILD_TOOLS_DIR/apksigner"

if [ ! -x "$ZIPALIGN" ] || [ ! -x "$APKSIGNER" ]; then
    echo "Error: zipalign or apksigner not found/executable in $BUILD_TOOLS_DIR." >&2
    exit 1
fi

if [ ! -f "$KEYSTORE_PATH" ]; then
    echo "Error: KeyStore not found at $KEYSTORE_PATH." >&2
    exit 1
fi

TEMP_DIR="$(mktemp -d)"
cleanup() {
    unset KS_PASS KEY_PASS
    rm -rf "$TEMP_DIR"
}
trap cleanup EXIT

read -r -s -p "Enter KeyStore password for $KEYSTORE_PATH: " KS_PASS
echo
if [ -z "$KS_PASS" ]; then
    echo "Error: KeyStore password cannot be empty." >&2
    exit 1
fi

read -r -s -p "Enter key password for alias '$KEY_ALIAS' (press Enter to reuse KeyStore password): " KEY_PASS
echo
if [ -z "$KEY_PASS" ]; then
    KEY_PASS="$KS_PASS"
fi

mkdir -p "$OUTPUT_DIR"
rm -f "$OUTPUT_DIR/balance-android-release-unsigned.apk"

RELEASE_APK_DIR="$ANDROID_DIR/app/build/outputs/apk/release"
UNSIGNED_APK="$RELEASE_APK_DIR/app-release-unsigned.apk"
rm -f "$UNSIGNED_APK"

echo ">>> Building Android Release APK using gradlew..."
cd "$ANDROID_DIR"
./gradlew :app:assembleRelease --no-daemon

if [ ! -f "$UNSIGNED_APK" ]; then
    echo "Error: Expected unsigned Release APK not found at $UNSIGNED_APK." >&2
    exit 1
fi

ALIGNED_APK="$TEMP_DIR/aligned.apk"
SIGNED_APK="$TEMP_DIR/signed.apk"

echo ">>> Aligning APK with $(basename "$BUILD_TOOLS_DIR")/zipalign..."
"$ZIPALIGN" -p -f 4 "$UNSIGNED_APK" "$ALIGNED_APK"

echo ">>> Signing APK with $(basename "$BUILD_TOOLS_DIR")/apksigner..."
export KS_PASS KEY_PASS
"$APKSIGNER" sign \
    --ks "$KEYSTORE_PATH" \
    --ks-key-alias "$KEY_ALIAS" \
    --ks-pass env:KS_PASS \
    --key-pass env:KEY_PASS \
    --out "$SIGNED_APK" \
    "$ALIGNED_APK"
unset KS_PASS KEY_PASS

echo ">>> Verifying APK signature..."
"$APKSIGNER" verify --verbose "$SIGNED_APK"

cp "$SIGNED_APK" "$FINAL_APK"
echo ">>> Done (signed & verified): $FINAL_APK"
