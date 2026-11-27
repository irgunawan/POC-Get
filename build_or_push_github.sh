#!/usr/bin/env bash
# ==============================================================================
# Skrip Build Lokal / Push GitHub Actions untuk POC-Get (by irgun.web.id)
# Mendukung Android 5.0 (API 21) s/d Android 12 (API 31+)
# ==============================================================================
set -e

echo "======================================================"
echo "   POC-Get Builder - Dibuat oleh irgun.web.id         "
echo "======================================================"

if [ -n "$ANDROID_HOME" ] || [ -n "$ANDROID_SDK_ROOT" ]; then
    echo "[+] Android SDK terdeteksi. Memulai kompilasi APK lokal..."
    if [ ! -f "./gradlew" ]; then
        gradle wrapper
    fi
    chmod +x ./gradlew
    ./gradlew assembleDebug
    echo "[+] Selesai! File APK tersedia di: app/build/outputs/apk/debug/"
else
    echo "[!] ANDROID_HOME tidak ditemukan di mesin lokal ini."
    echo "[*] Anda dapat mem-push folder ini ke GitHub agar GitHub Actions otomatis membuatkan file POC-Get.apk:"
    echo "    git init && git add . && git commit -m 'Initial commit POC-Get by irgun.web.id'"
    echo "    git branch -M main"
    echo "    git remote add origin https://github.com/<username>/POC-Get.git"
    echo "    git push -u origin main"
fi
