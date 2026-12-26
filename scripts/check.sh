#!/bin/sh
# Local verification for the Android reader and cross-platform library.
set -eu
cd "$(dirname "$0")/.."

if [ -z "${JAVA_HOME:-}" ] && [ -x /opt/homebrew/opt/openjdk@21/bin/java ]; then
    export JAVA_HOME=/opt/homebrew/opt/openjdk@21
fi
if [ -z "${ANDROID_HOME:-}" ]; then
    if [ -n "${ANDROID_SDK_ROOT:-}" ]; then
        export ANDROID_HOME="$ANDROID_SDK_ROOT"
    elif [ -d /opt/homebrew/share/android-commandlinetools/platforms ]; then
        export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
    elif [ -d "$HOME/Library/Android/sdk/platforms" ]; then
        export ANDROID_HOME="$HOME/Library/Android/sdk"
    fi
fi
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK root}"

python3 -B -m unittest discover -s tools -p 'test_*.py'
./gradlew "$@" :library:jvmTest :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
debug=app/build/outputs/apk/debug/app-debug.apk
release=app/build/outputs/apk/release/app-release-unsigned.apk
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify "$debug"
python3 scripts/verify_apk.py "$debug" "$release"
