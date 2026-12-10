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

# 4) Phase 4: stub code-level OPPO permission gate strings in the decoded dex.
#    Vendor permission names ("oppo.", "oplus.") are replaced with same-length
#    placeholders so no code path can match the OPPO gates anymore.
import glob, hashlib, struct, zlib
stubbed = 0
for df in glob.glob(os.path.join(work, '**', '*.dex'), recursive=True) + glob.glob(os.path.join(work, '*.dex')):
    if not os.path.isfile(df):
        continue
    b = open(df, 'rb').read()
    nb = b.replace(b'oppo.', b'xxxx.').replace(b'oplus.', b'xxxxx.')
    if nb != b:
        # Recompute dex header signature (SHA-1 over bytes[32:]) and checksum
        # (Adler-32 over bytes[12:], signature included) - ART rejects dex
        # files whose header checksum does not match the content.
        data = bytearray(nb)
        data[12:32] = hashlib.sha1(bytes(data[32:])).digest()
        checksum = zlib.adler32(bytes(data[12:])) & 0xffffffff
        struct.pack_into('<I', data, 8, checksum)
        open(df, 'wb').write(bytes(data))
        stubbed += 1
print('stubbed dex files:', stubbed)

# 5) Phase 5: rebrand the base app to Ghost Boost.
#    - manifest package id -> com.ghostboost
#    - visible "Game Assistant" strings -> "Ghost Boost"
if os.path.isfile(mf):
    t = open(mf, encoding='utf-8', errors='ignore').read()
    t = t.replace('package="com.oplus.games"', 'package="com.ghostboost"')
    open(mf, 'w', encoding='utf-8').write(t)
for root, dirs, files in os.walk(resdir):
    base = os.path.basename(root)
    if base != 'res' and not base.startswith('values'):
        dirs[:] = []
        continue
    for f in files:
        if not f.endswith('.xml'):
            continue
        p = os.path.join(root, f)
        t = open(p, encoding='utf-8', errors='ignore').read()
        nt = t.replace('Game Assistant', 'Ghost Boost').replace('GameAssistant', 'Ghost Boost').replace('game assistant', 'Ghost Boost')
        if nt != t:
            open(p, 'w', encoding='utf-8').write(nt)

# 6) Phase 6: register the new Ghost Boost shell activities (no Dock nav).
#    Remove the base launcher intent (if any) and add the new activities,
#    with the onboarding as launcher.
if os.path.isfile(mf):
    t = open(mf, encoding='utf-8', errors='ignore').read()
    t = re.sub(r'\s*<intent>\s*<action android:name="android.intent.action.MAIN"/>\s*<category android:name="android.intent.category.LAUNCHER"/>\s*</intent>', '', t)
    new_acts = ('<activity android:exported="false" android:name="com.ghostboost.ui.GhostBoostMain"/>\n'
                '    <activity android:exported="true" android:name="com.ghostboost.ui.GhostBoostOnboarding">\n'
                '        <intent-filter>\n'
                '            <action android:name="android.intent.action.MAIN"/>\n'
                '            <category android:name="android.intent.category.LAUNCHER"/>\n'
                '        </intent-filter>\n'
                '    </activity>')
    if '</application>' not in t:
        raise RuntimeError('no </application> in ' + mf)
    t = t.replace('</application>', new_acts + '\n    </application>')
    open(mf, 'w', encoding='utf-8').write(t)

# 8) Phase 8: register the overlay service (auto-attached on game launch).
if os.path.isfile(mf):
    t = open(mf, encoding='utf-8', errors='ignore').read()
    svc = '<service android:exported="false" android:name="com.ghostboost.ui.GhostBoostOverlayService"/>'
    if 'GhostBoostOverlayService' not in t:
        t = t.replace('</application>', svc + '\n    </application>')
        open(mf, 'w', encoding='utf-8').write(t)

# 14) Fix install failure + Ghost Boost logo.
#    The base app's provider authorities (com.oplus.games.*) collide with the
#    preinstalled original Game Assistant on Oppo/realme devices:
#    INSTALL_FAILED_CONFLICTING_PROVIDER. Namespace every authority under
#    com.ghostboost so the renamed app can install alongside the original.
#    Also point all launcher icons at the new Ghost Boost ghost icon.
def _unique_authorities(m):
    tokens = m.group(1).split(';')
    out = []
    for tok in tokens:
        tok = tok.strip()
        if not tok:
            continue
        if tok == 'com.ghostboost' or tok.startswith('com.ghostboost.'):
            out.append(tok)
        else:
            out.append('com.ghostboost.' + tok)
    return 'android:authorities="' + ';'.join(out) + '"'

if os.path.isfile(mf):
    t = open(mf, encoding='utf-8', errors='ignore').read()
    t = re.sub(r'android:authorities="([^"]*)"', _unique_authorities, t)
    t = t.replace('@drawable/app_icon_application', '@drawable/ghostboost_icon')
    t = t.replace('@drawable/app_icon_space_speed_up', '@drawable/ghostboost_icon')
    t = t.replace('@drawable/gc_gs_icon_assistant_space', '@drawable/ghostboost_icon')
    open(mf, 'w', encoding='utf-8').write(t)

print('patched work dir:', work)
PYFIX

