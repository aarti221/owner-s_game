#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/build/apktool"
BASE_ZIP="${1:-$ROOT/build/base/gameassistant_res_base.zip}"
OUT_APK="$ROOT/build/out/GhostBoost-debug.apk"

mkdir -p "$ROOT/build/base" "$ROOT/build/out"

if [ ! -f "$BASE_ZIP" ]; then
  echo "Base project zip missing: $BASE_ZIP" >&2
  exit 1
fi

rm -rf "$WORK"
mkdir -p "$WORK"
unzip -q "$BASE_ZIP" -d "$ROOT/build"
# zip contains gameassistant_res/
if [ -d "$ROOT/build/gameassistant_res" ]; then
  rm -rf "$WORK"
  mv "$ROOT/build/gameassistant_res" "$WORK"
fi

# Patch hook: aapt2-invalid '$' resource names, cross-package manifest refs,
# and (from phase 3) signature protectionLevel / OPPO permission gate removal.
if [ -f "$ROOT/patches/apply.sh" ]; then
  bash "$ROOT/patches/apply.sh" "$WORK"
fi

# Phase 6: install new UI shell resources (ghostboost_main / ghostboost_onboarding layouts)
if [ -d "$ROOT/newres" ]; then
  cp -r "$ROOT/newres/." "$WORK/res/"
fi

# Phase 6: install pre-compiled new activity dex as classes13.dex
# (Android only loads classes*.dex from an APK; a custom-named .dex is ignored)
if [ -d "$ROOT/newdex" ]; then
  cp "$ROOT/newdex/ghostboost_ui.dex" "$WORK/classes13.dex"
fi

AAPT2=""
if [ -n "${ANDROID_SDK_ROOT:-}" ]; then
  AAPT2="$(find "$ANDROID_SDK_ROOT/build-tools" -name aapt2 2>/dev/null | sort -V | tail -n1 || true)"
fi
if [ -n "$AAPT2" ]; then
  apktool b "$WORK" -o "$ROOT/build/out/base-unsigned.apk" --use-aapt2 -a "$AAPT2"
else
  apktool b "$WORK" -o "$ROOT/build/out/base-unsigned.apk"
fi

# apktool 2.10 (used by CI) drops everything decoded into unknown/ (META-INF/
# services, kotlin_module metadata, DebugProbesKt.bin, multidex marker ...).
# Without META-INF/services/kotlinx.coroutines.internal.MainDispatcherFactory
# Dispatchers.Main fails and GameSpaceApplication crashes on cold start, so
# restore any unknown/ file missing from the built APK before signing.
if [ -d "$WORK/unknown" ]; then
  python3 - "$ROOT/build/out/base-unsigned.apk" "$WORK/unknown" <<'PY'
import os, sys, zipfile
apk, unknown = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(apk, "a", zipfile.ZIP_DEFLATED) as z:
    have = set(z.namelist())
    added = 0
    for root, _, files in os.walk(unknown):
        for name in files:
            full = os.path.join(root, name)
            rel = os.path.relpath(full, unknown).replace(os.sep, "/")
            if rel in have:
                continue
            z.write(full, rel)
            added += 1
print("restored unknown/ files: %d" % added)
PY
fi

# Debug sign (stable committed keystore so updates install over previous builds;
# a fresh key per CI run would fail with signature mismatch on update)
KEYSTORE="$ROOT/signing/ghostboost-debug.jks"
if [ ! -f "$KEYSTORE" ]; then
  KEYSTORE="$ROOT/build/debug.keystore"
fi
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v -keystore "$KEYSTORE" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=GhostBoost,O=GhostBoost,C=US"
fi

APKSIGNER="$(find "${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}/build-tools" -name apksigner | sort -V | tail -n1)"
ZIPALIGN="$(find "${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}/build-tools" -name zipalign | sort -V | tail -n1)"

"$ZIPALIGN" -f -p 4 "$ROOT/build/out/base-unsigned.apk" "$ROOT/build/out/base-aligned.apk"
"$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android --out "$OUT_APK" "$ROOT/build/out/base-aligned.apk"
"$APKSIGNER" verify --print-certs "$OUT_APK" || true
echo "Built: $OUT_APK"
