#!/usr/bin/env python3
"""Validasi build POC-Get terhadap profil hardware asli dari poc-log server."""
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PROFILE = os.path.join(ROOT, 'hardware-profiles.json')
GRADLE = os.path.join(ROOT, 'app', 'build.gradle')
KEYSTORE = os.path.join(ROOT, 'app', 'pocget.jks')

errors = []
warns = []

with open(PROFILE) as fh:
    prof = json.load(fh)

gradle = open(GRADLE).read()
contract = prof['build_contract']


def gradle_int(key):
    m = re.search(key + r'\s+(\d+)', gradle)
    return int(m.group(1)) if m else None


min_sdk = gradle_int('minSdk')
target_sdk = gradle_int('targetSdk')
compile_sdk = gradle_int('compileSdk')

devices = prof['devices']
min_device_sdk = min(d['sdk_int'] for d in devices)
min_width_dp = min(d['width_dp'] for d in devices)

if min_sdk is None or min_sdk > min_device_sdk:
    errors.append(f'minSdk {min_sdk} > SDK perangkat terendah {min_device_sdk}')
if target_sdk is None:
    errors.append('targetSdk tidak ditemukan di build.gradle')
elif target_sdk < min_device_sdk:
    errors.append(f'targetSdk {target_sdk} < SDK perangkat terendah {min_device_sdk}')
if compile_sdk is None or target_sdk is None:
    errors.append('compileSdk/targetSdk tidak ditemukan di build.gradle')
elif compile_sdk < target_sdk:
    errors.append(f'compileSdk {compile_sdk} < targetSdk {target_sdk}')

jni = os.path.join(ROOT, 'app', 'src', 'main', 'jniLibs')
if os.path.isdir(jni) or 'externalNativeBuild' in gradle:
    errors.append('Build memakai native library; P50 Pro hanya mendukung armeabi-v7a/armeabi')

if min_width_dp < contract['smallest_width_dp']:
    errors.append(f'Profil terkecil {min_width_dp}dp di bawah kontrak {contract["smallest_width_dp"]}dp')

small_layout = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'layout-small', 'activity_main.xml')
if min_width_dp <= 220 and not os.path.isfile(small_layout):
    errors.append('Perangkat <=220dp tapi res/layout-small/activity_main.xml tidak ada')

if 'signingConfig signingConfigs.release' not in gradle:
    errors.append('Release tidak memakai signingConfig.release (update OTA akan konflik tanda tangan)')
if not os.path.isfile(KEYSTORE):
    errors.append('app/pocget.jks tidak ada')

# Peringatan bila teks/button memakai sp terlalu besar untuk layar terkecil.
layout = os.path.join(ROOT, 'app', 'src', 'main', 'res', 'layout', 'activity_main.xml')
if os.path.isfile(layout):
    xml = open(layout).read()
    sizes = [float(x) for x in re.findall(r'android:textSize="(\d+(?:\.\d+)?)sp"', xml)]
    if sizes and max(sizes) > 14 and min_width_dp <= 320:
        warns.append(f'textSize terbesar {max(sizes)}sp pada perangkat {min_width_dp}dp — cek keterbacaan')

print('Hardware profile:', ', '.join(d['model'] for d in devices))
print(f'minSdk={min_sdk} targetSdk={target_sdk} compileSdk={compile_sdk} '
      f'| smallest={min_width_dp}dp | native={bool(os.path.isdir(jni) or "externalNativeBuild" in gradle)}')
for w in warns:
    print('WARN:', w)
for e in errors:
    print('ERROR:', e)
if errors:
    sys.exit(1)
print('Hardware compatibility: OK')
