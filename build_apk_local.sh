#!/usr/bin/env bash
set -euo pipefail

echo "=== StridePulse Local APK Builder ==="
if ! command -v java >/dev/null 2>&1; then
  echo "Error: JDK 17+ not found. Install via Homebrew: brew install openjdk@17"
  exit 1
fi

if command -v gradle >/dev/null 2>&1; then
  GRADLE_CMD="gradle"
elif [ -x "./gradlew" ]; then
  GRADLE_CMD="./gradlew"
else
  echo "Gradle not found locally. Installing via Homebrew..."
  if command -v brew >/dev/null 2>&1; then
    brew install gradle
    GRADLE_CMD="gradle"
  else
    echo "Please install Gradle 8.7+ or open this folder in Android Studio."
    exit 1
  fi
fi

echo "[1/3] Running JUnit4 unit tests..."
$GRADLE_CMD testDebugUnitTest --no-daemon

echo "[2/3] Compiling Debug APK (ready to sideload directly onto Android)..."
$GRADLE_CMD assembleDebug --no-daemon

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$APK_PATH" ]; then
  echo "[3/3] SUCCESS! Your tested APK is ready at:"
  echo "      $(pwd)/$APK_PATH"
  echo "Install via ADB: adb install -r $APK_PATH"
else
  echo "Build completed, check app/build/outputs/apk/ for output."
fi
