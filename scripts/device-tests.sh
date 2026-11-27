#!/usr/bin/env bash
# Runs the on-device tests against local Firebase emulators. Nothing live is touched.
#
# Needs: an Android device or emulator connected (check with `adb devices`), Node, and Java 21 or
# newer for the Firebase emulators. If your default Java is older, set FIREBASE_JAVA_HOME to a
# newer one, for example Android Studio's bundled JDK.
#
# Screenshots of the screens are left in
#   app/build/outputs/connected_android_test_additional_output/
set -euo pipefail
cd "$(dirname "$0")/.."

ADB="${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools/adb"
GRADLE_JAVA_HOME="${JAVA_HOME:-}"

# Make the emulators on this machine reachable from the device as 127.0.0.1.
"$ADB" reverse tcp:8080 tcp:8080
"$ADB" reverse tcp:9099 tcp:9099
trap '"$ADB" reverse --remove tcp:8080 || true; "$ADB" reverse --remove tcp:9099 || true' EXIT

if [ -n "${FIREBASE_JAVA_HOME:-}" ]; then
  export JAVA_HOME="$FIREBASE_JAVA_HOME"
  export PATH="$FIREBASE_JAVA_HOME/bin:$PATH"
fi

# Gradle keeps using the Java it would normally use, not the newer one the emulators need.
npx -y firebase-tools@latest emulators:exec --only auth,firestore --project tsundoku-coach-app \
  "env JAVA_HOME='$GRADLE_JAVA_HOME' ./gradlew --console=plain connectedDebugAndroidTest $*"
