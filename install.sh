#!/bin/bash
# Compile Karam TV et l'installe sur la Mi TV via adb Wi-Fi.
# Usage : ./install.sh [IP_TV]
set -e

TV_IP="${1:-192.168.0.195}"
cd "$(dirname "$0")"

if [ ! -f local.properties ]; then
  SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/android-sdk}}"
  echo "sdk.dir=$SDK" > local.properties
  echo "→ local.properties créé avec sdk.dir=$SDK (corrige-le si besoin)"
fi

echo "→ Compilation…"
gradle assembleDebug

APK=app/build/outputs/apk/debug/app-debug.apk
echo "→ Connexion à la TV $TV_IP…"
adb connect "$TV_IP:5555"
adb -s "$TV_IP:5555" install -r "$APK"
adb -s "$TV_IP:5555" shell am start -n com.karam.tv/.MainActivity
echo "✓ Karam TV installée et lancée"
