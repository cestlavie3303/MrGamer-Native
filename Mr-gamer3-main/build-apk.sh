#!/usr/bin/env bash
#
# build-apk.sh — Build the Mr.Gamer APK on this machine.
#
# WHY THIS SCRIPT EXISTS
# ----------------------
# The project lives on Android's shared storage (/sdcard, /mnt/sdcard), which is
# mounted WITHOUT execute permission and does not allow symlinks. Native build
# tools (Rollup, esbuild, aapt2, gradle) cannot run from there. This script:
#   1. Copies the source into an exec-capable workspace (/root/mrgamer3-build).
#   2. Builds the web app (npm run build) inside the workspace.
#   3. Syncs it into the Android project (npx cap sync android).
#   4. Builds the debug APK (gradlew assembleDebug).
#   5. Copies the finished APK (and the web build) back into this folder.
#
# REQUIREMENTS (already installed on this machine)
# ------------------------------------------------
#   - Node.js 22+  at /root/node-v22.23.2-linux-arm64
#   - Java 21 (Termux openjdk)  at /data/data/com.termux/files/usr/lib/jvm/java-21-openjdk
#   - Android SDK  at /root/Android/Sdk  (platforms;android-36, build-tools;36.0.0, platform-tools)
#   - arm64 aapt2  at /root/termux-aapt2/... (Google's aapt2 is x86_64-only; see android/gradle.properties)
#
set -euo pipefail

# ---------------------------------------------------------------- config
PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
WORKSPACE="/root/mrgamer3-build"
NODE_BIN="/root/node-v22.23.2-linux-arm64/bin"
JAVA_HOME="/data/data/com.termux/files/usr/lib/jvm/java-21-openjdk"
ANDROID_SDK="/root/Android/Sdk"
AAPT2_OVERRIDE="/root/termux-aapt2/data/data/com.termux/files/usr/bin/aapt2"
APK_DEST="android/app/build/outputs/apk/debug/app-debug.apk"

export PATH="$NODE_BIN:$PATH"
export JAVA_HOME ANDROID_HOME="$ANDROID_SDK" ANDROID_SDK_ROOT="$ANDROID_SDK"

# ---------------------------------------------------------------- 1. sync source
echo "==> Syncing project source to workspace ($WORKSPACE)..."
mkdir -p "$WORKSPACE"
tar --exclude=./node_modules \
    --exclude=./dist \
    --exclude=./android/app/build \
    --exclude=./android/build \
    --exclude=./android/.gradle \
    --exclude=./android/.kotlin \
    --exclude=./android/.idea \
    --exclude=./bun.lock \
    -cf - . | (cd "$WORKSPACE" && tar -xf -)

# ---------------------------------------------------------------- 2. dependencies
if [ ! -d "$WORKSPACE/node_modules" ]; then
  echo "==> Installing npm dependencies (first run)..."
  (cd "$WORKSPACE" && npm install)
fi

# arm64 aapt2 override (idempotent)
if ! grep -q "aapt2FromMavenOverride" "$WORKSPACE/android/gradle.properties" 2>/dev/null; then
  cat >> "$WORKSPACE/android/gradle.properties" << EOF

# arm64-native aapt2 (this machine is aarch64; Google's build-tools aapt2 is x86_64-only)
android.aapt2FromMavenOverride=$AAPT2_OVERRIDE
EOF
fi

# ---------------------------------------------------------------- 3. web build
echo "==> Building web app (npm run build)..."
(cd "$WORKSPACE" && npm run build)

# ---------------------------------------------------------------- 4. capacitor sync
echo "==> Syncing web assets into the Android project (cap sync android)..."
(cd "$WORKSPACE" && npx cap sync android)

# ---------------------------------------------------------------- 5. android build
echo "==> Building debug APK (gradlew assembleDebug)..."
(cd "$WORKSPACE/android" && sh gradlew assembleDebug)

# ---------------------------------------------------------------- 6. copy results back
echo "==> Copying APK + web build back to project..."
cp "$WORKSPACE/android/app/build/outputs/apk/debug/app-debug.apk" "$PROJECT_DIR/android/app/build/outputs/apk/debug/" 2>/dev/null || {
  mkdir -p "$PROJECT_DIR/android/app/build/outputs/apk/debug"
  cp "$WORKSPACE/android/app/build/outputs/apk/debug/app-debug.apk" "$PROJECT_DIR/android/app/build/outputs/apk/debug/"
}
rm -rf "$PROJECT_DIR/dist"
cp -r "$WORKSPACE/dist" "$PROJECT_DIR/dist"

echo
echo "✅ Done! APK saved to:"
echo "   $PROJECT_DIR/$APK_DEST"
