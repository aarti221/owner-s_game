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

rm -rf "$WORK" "$ROOT/build/apktool"
mkdir -p "$WORK"
unzip -q "$BASE_ZIP" -d "$ROOT/build"
# zip contains gameassistant_res/
if [ -d "$ROOT/build/gameassistant_res" ]; then
  rm -rf "$WORK"
  mv "$ROOT/build/gameassistant_res" "$WORK"
fi

# Fix aapt2-incompatible '$' resource names from decoded base
export WORK
python3 - <<'PYFIX'
import os
work = os.environ["WORK"]
ren = {}
for root,dirs,files in os.walk(os.path.join(work,"res")):
    for f in files:
        if f.startswith('$'):
            nf = 'd_' + f[1:]
            os.rename(os.path.join(root,f), os.path.join(root,nf))
            ren[f.rsplit('.',1)[0]] = nf.rsplit('.',1)[0]
if ren:
    # update all xml references
    for root,dirs,files in os.walk(os.path.join(work,"res")):
        for f in files:
            if not f.endswith('.xml'): continue
            p=os.path.join(root,f)
            try: t=open(p,encoding='utf-8',errors='ignore').read()
            except: continue
            nt=t
            for k,v in ren.items():
                nt=nt.replace('name="'+k+'"','name="'+v+'"')
                nt=nt.replace('@drawable/'+k,'@drawable/'+v)
                nt=nt.replace('@anim/'+k,'@anim/'+v)
                nt=nt.replace('@color/'+k,'@color/'+v)
                nt=nt.replace('@xml/'+k,'@xml/'+v)
                nt=nt.replace('@mipmap/'+k,'@mipmap/'+v)
            if nt!=t: open(p,'w',encoding='utf-8').write(nt)
print('renamed',len(ren),'$ resources')
PYFIX

# Fix broken cross-package resource refs in manifest (oplus wx_engine)
python3 - <<'PYMAN'
import os,re
work=os.environ["WORK"]
mf=os.path.join(work,'AndroidManifest.xml')
t=open(mf,encoding='utf-8',errors='ignore').read()
# replace cross-package theme refs like @com.oplus.games.wx_engine:style/...
t=re.sub(r'android:theme="@[^\"]*wx_engine:style/[^\"]*"', 'android:theme="@android:style/Theme.Translucent.NoTitleBar"', t)
# generic cross-package refs to missing wx_engine
t=t.replace('@com.oplus.games.wx_engine:', '@android:')
open(mf,'w',encoding='utf-8').write(t)
print('manifest patched')
PYMAN

# Patches hook (later phases)
if [ -f "$ROOT/patches/apply.sh" ]; then
  bash "$ROOT/patches/apply.sh" "$WORK"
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
