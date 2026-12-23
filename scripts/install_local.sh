#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PLATFORM=all
CONFIGURATION=all
IOS_UDID=""
ANDROID_SERIAL=""

usage() {
    cat <<'EOF'
Usage: scripts/install_local.sh [--platform ios|android|all] [--configuration debug|release|all]
                                [--ios-udid UDID] [--android-serial SERIAL]

Defaults: both platforms and both configurations. iOS installs to a booted simulator.
Android Release uses scripts/build_android_release.sh and prompts for signing passwords.
Debug and Release have separate app identifiers and can coexist.
EOF
}

while (($#)); do
    case "$1" in
        --platform|-p) [[ $# -ge 2 ]] || { usage >&2; exit 2; }; PLATFORM="$2"; shift 2 ;;
        --configuration|-c) [[ $# -ge 2 ]] || { usage >&2; exit 2; }; CONFIGURATION="$2"; shift 2 ;;
        --ios-udid) [[ $# -ge 2 ]] || { usage >&2; exit 2; }; IOS_UDID="$2"; shift 2 ;;
        --android-serial) [[ $# -ge 2 ]] || { usage >&2; exit 2; }; ANDROID_SERIAL="$2"; shift 2 ;;
        --help|-h) usage; exit 0 ;;
        *) echo "Unknown argument: $1" >&2; usage >&2; exit 2 ;;
    esac
done

case "$PLATFORM" in ios|android|all) ;; *) echo "Invalid platform: $PLATFORM" >&2; exit 2 ;; esac
case "$CONFIGURATION" in debug|release|all) ;; *) echo "Invalid configuration: $CONFIGURATION" >&2; exit 2 ;; esac

if [[ "$PLATFORM" == ios || "$PLATFORM" == all ]]; then
    if [[ -z "${DEVELOPER_DIR:-}" && -d /Applications/Xcode.app/Contents/Developer ]]; then
        export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer
    fi
    command -v xcrun >/dev/null || { echo "xcrun is required for iOS." >&2; exit 1; }
    command -v xcodebuild >/dev/null || { echo "xcodebuild is required for iOS." >&2; exit 1; }
    if [[ -z "$IOS_UDID" ]]; then
        booted=()
        while IFS= read -r udid; do booted+=("$udid"); done < <(xcrun simctl list devices booted | sed -nE 's/.*\(([A-F0-9-]{36})\) \(Booted\).*/\1/p')
        if ((${#booted[@]} != 1)); then
            echo "Expected one booted iOS simulator; found ${#booted[@]}. Use --ios-udid." >&2
            exit 1
        fi
        IOS_UDID="${booted[0]}"
    fi
    xcrun simctl getenv "$IOS_UDID" HOME >/dev/null || { echo "iOS simulator $IOS_UDID is not booted." >&2; exit 1; }
fi

if [[ "$PLATFORM" == android || "$PLATFORM" == all ]]; then
    if [[ -z "${JAVA_HOME:-}" && -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]]; then
        export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
    fi
    if [[ -z "${ANDROID_HOME:-}" && -d "$HOME/Library/Android/sdk" ]]; then
        export ANDROID_HOME="$HOME/Library/Android/sdk"
    fi
    if ! command -v adb >/dev/null; then
        [[ -x "${ANDROID_HOME:-}/platform-tools/adb" ]] || { echo "adb is required for Android." >&2; exit 1; }
        ADB="${ANDROID_HOME}/platform-tools/adb"
    else
        ADB="$(command -v adb)"
    fi
    if [[ -z "$ANDROID_SERIAL" ]]; then
        devices=()
        while IFS= read -r serial; do devices+=("$serial"); done < <("$ADB" devices | awk 'NR > 1 && $2 == "device" {print $1}')
        if ((${#devices[@]} != 1)); then
            echo "Expected one connected Android device; found ${#devices[@]}. Use --android-serial." >&2
            exit 1
        fi
        ANDROID_SERIAL="${devices[0]}"
    fi
    "$ADB" -s "$ANDROID_SERIAL" get-state | grep -qx device || { echo "Android device $ANDROID_SERIAL is unavailable." >&2; exit 1; }
fi

install_ios() {
    local config="$1" app_path bundle_id derived="$ROOT_DIR/ios/build/local-install"
    echo ">>> Building iOS $config for simulator $IOS_UDID"
    xcodebuild -project "$ROOT_DIR/ios/Balance.xcodeproj" -scheme Balance \
        -configuration "$config" -destination "platform=iOS Simulator,id=$IOS_UDID" \
        -derivedDataPath "$derived" CODE_SIGNING_ALLOWED=NO build
    app_path="$derived/Build/Products/$config-iphonesimulator/Balance.app"
    [[ -d "$app_path" ]] || { echo "Missing app: $app_path" >&2; exit 1; }
    bundle_id=$([[ "$config" == Debug ]] && echo date.shiverlight.balance.debug || echo date.shiverlight.balance)
    xcrun simctl install "$IOS_UDID" "$app_path"
    echo ">>> Installed iOS $config ($bundle_id)"
}

install_android() {
    local config="$1" apk
    if [[ "$config" == Debug ]]; then
        echo ">>> Building Android Debug"
        (cd "$ROOT_DIR/android" && ./gradlew :app:assembleDebug)
        apk="$ROOT_DIR/android/app/build/outputs/apk/debug/app-debug.apk"
    else
        echo ">>> Building and signing Android Release"
        "$ROOT_DIR/scripts/build_android_release.sh"
        apk="$ROOT_DIR/output/balance-android-release.apk"
    fi
    [[ -f "$apk" ]] || { echo "Missing APK: $apk" >&2; exit 1; }
    "$ADB" -s "$ANDROID_SERIAL" install -r "$apk"
    echo ">>> Installed Android $config on $ANDROID_SERIAL"
}

for config in Debug Release; do
    if [[ "$CONFIGURATION" == debug && "$config" != Debug ]]; then continue; fi
    if [[ "$CONFIGURATION" == release && "$config" != Release ]]; then continue; fi
    if [[ "$PLATFORM" == ios || "$PLATFORM" == all ]]; then install_ios "$config"; fi
    if [[ "$PLATFORM" == android || "$PLATFORM" == all ]]; then install_android "$config"; fi
done
