#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/build/apktool"
BASE_APK="${1:-$ROOT/build/base/GameAssistant-base.apk}"
OUT_APK="$ROOT/build/out/GhostBoost-debug.apk"

mkdir -p "$ROOT/build/base" "$ROOT/build/out"

if [ ! -f "$BASE_APK" ]; then
  echo "Base APK missing: $BASE_APK" >&2
  exit 1
fi

# Install vendor framework if provided (Oppo/ColorOS id 127)
FW="${2:-$ROOT/build/base/oplus-framework-res.apk}"
if [ -f "$FW" ]; then
  apktool if "$FW" || true
fi
# Also install framework-res from standard location if present
if [ -f "${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}/platforms/android-34/android.jar" ]; then
  : # standard framework handled by apktool
fi

rm -rf "$WORK"
apktool d -f "$BASE_APK" -o "$WORK"

# Phase 2: no-op import (later phases apply patches here)
# Patches hook:
if [ -d "$ROOT/patches" ]; then
  if [ -f "$ROOT/patches/apply.sh" ]; then
    bash "$ROOT/patches/apply.sh" "$WORK"
  fi
fi

apktool b "$WORK" -o "$ROOT/build/out/base-unsigned.apk"

# Debug sign
KEYSTORE="$ROOT/build/debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v -keystore "$KEYSTORE" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=GhostBoost,O=GhostBoost,C=US"
fi

APKSIGNER="$(find "${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}/build-tools" -name apksigner | sort -V | tail -n1)"
ZIPALIGN="$(find "${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}/build-tools" -name zipalign | sort -V | tail -n1)"

"$ZIPALIGN" -f -p 4 "$ROOT/build/out/base-unsigned.apk" "$ROOT/build/out/base-aligned.apk"
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android --out "$OUT_APK" "$ROOT/build/out/base-aligned.apk"
"$APKSIGNER" verify --print-certs "$OUT_APK" || true
echo "Built: $OUT_APK"
