#!/usr/bin/env bash
# Patch hook applied to the apktool-decoded base project (argument 1 = work dir).
set -euo pipefail
WORK="$1"
export WORK

python3 - <<'PYFIX'
import os, re, sys

work = os.environ["WORK"]
resdir = os.path.join(work, "res")

# 1) Rename aapt2-invalid resource files whose names start with '$'
ren = {}
if os.path.isdir(resdir):
    for root, dirs, files in os.walk(resdir):
        for f in files:
            if f.startswith('$'):
                nf = 'd_' + f[1:]
                os.rename(os.path.join(root, f), os.path.join(root, nf))
                ren[f.rsplit('.', 1)[0]] = nf.rsplit('.', 1)[0]

if ren:
    for root, dirs, files in os.walk(resdir):
        for f in files:
            if not f.endswith('.xml'):
                continue
            p = os.path.join(root, f)
            try:
                t = open(p, encoding='utf-8', errors='ignore').read()
            except Exception:
                continue
            nt = t
            for k, v in ren.items():
                nt = nt.replace('name="' + k + '"', 'name="' + v + '"')
                for frag in ('@drawable/', '@anim/', '@color/', '@xml/', '@mipmap/', '@layout/'):
                    nt = nt.replace(frag + k, frag + v)
            if nt != t:
                open(p, 'w', encoding='utf-8').write(nt)

# 2) Fix broken cross-package resource refs in AndroidManifest.xml (oplus wx_engine)
mf = os.path.join(work, 'AndroidManifest.xml')
if os.path.isfile(mf):
    t = open(mf, encoding='utf-8', errors='ignore').read()
    t = re.sub(r'android:theme="@[^"]*wx_engine:style/[^"]*"', 'android:theme="@android:style/Theme.Translucent.NoTitleBar"', t)
    t = t.replace('@com.oplus.games.wx_engine:', '@android:')
    open(mf, 'w', encoding='utf-8').write(t)

# 3) Phase 3: relax signature protectionLevel and remove OPPO/OPLUS-only
#    permission gates from the manifest (base APK is re-signed by Ghost Boost).
if os.path.isfile(mf):
    t = open(mf, encoding='utf-8', errors='ignore').read()
    # remove android:permission="..." attributes that reference vendor custom permissions
    t = re.sub(r'\s+android:permission="[^"]*(?:oppo|oplus)\.[^"]*"', '', t)
    # remove <uses-permission> entries for vendor custom permissions
    t = re.sub(r'<uses-permission android:name="[^"]*(?:oppo|oplus)\.[^"]*"\s*/>', '', t)
    # remove <permission> definitions for vendor custom permissions
    t = re.sub(r'<permission android:name="[^"]*(?:oppo|oplus)\.[^"]*"[^>]*/>', '', t)
    # relax signature protection level
    t = t.replace(' android:protectionLevel="signature"', '')
    open(mf, 'w', encoding='utf-8').write(t)

print('patched work dir:', work)
PYFIX
