#!/usr/bin/env bash
# Build, sign and (optionally) install Hyper120.  Usage: tools/build.sh [--install]
# Needs JDK 17+ and the Android SDK (ANDROID_HOME, or sdk.dir in local.properties).
set -euo pipefail
cd "$(dirname "$0")/.."
SDK="${ANDROID_HOME:-${ANDROID_SDK:-${LOCALAPPDATA:-$HOME}/Android/Sdk}}"
BT="$SDK/build-tools/36.0.0"
EXE=""; [[ -f "$BT/zipalign.exe" ]] && EXE=".exe"
SIGN="$BT/apksigner"; [[ -f "$BT/apksigner.bat" ]] && SIGN="$BT/apksigner.bat"

PY=python; "$PY" -c "" 2>/dev/null || PY=python3   # Linux often has only python3; on Windows that name can be a Store link
"$PY" tools/sync_games.py   # data/*.json -> res/raw, web, README
./gradlew assembleGithubRelease --console=plain -q
mkdir -p build
"$BT/zipalign$EXE" -f 4 "$(ls build/gradle/outputs/apk/github/release/*.apk | head -1)" build/aligned.apk
# With the release key: sign with rotation (legacy key -> release key) so installs signed with the
# old key keep updating. Without it: a local debug key.
KEYDIR="${HYPER120_KEYS:-$HOME/.hyper120-signing}"
command -v cygpath >/dev/null && KEYDIR="$(cygpath -m "$KEYDIR")"   # Java on Windows needs C:/ paths
if [[ -f "$KEYDIR/release.jks" && -f "$KEYDIR/lineage.bin" ]]; then
  "$SIGN" sign --ks "$KEYDIR/legacy-debug.jks" --ks-pass pass:android --key-pass pass:android \
    --next-signer --ks "$KEYDIR/release.jks" --ks-pass "file:$KEYDIR/release.pass" \
    --lineage "$KEYDIR/lineage.bin" --out build/Hyper120.apk build/aligned.apk
  echo "signed with release key (rotation from legacy key)"
else
  [[ -f build/debug.jks ]] || keytool -genkeypair -keystore build/debug.jks -storepass android -keypass android \
    -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Hyper120 debug" 2>/dev/null
  "$SIGN" sign --ks build/debug.jks --ks-pass pass:android --key-pass pass:android \
    --out build/Hyper120.apk build/aligned.apk
  echo "signed with a local debug key"
fi
echo "built build/Hyper120.apk"
if [[ "${1:-}" == "--install" ]]; then
  "$SDK/platform-tools/adb$EXE" install -r build/Hyper120.apk
fi
