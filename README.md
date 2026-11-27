# POC-Get — Radio PoC Hardware Diagnostic & Server Pusher

**Nama APK:** `POC-Get`  
**Package ID:** `id.web.irgun.pocget`  
**Pembuat:** `irgun.web.id`  
**Kompatibilitas OS:** Android 5.0 Lollipop (`minSdkVersion 21`) s/d Android 12 (`targetSdkVersion 31`, serta berjalan mulus di Android 13/14 via backward compatibility)  
**Ukuran APK:** Ultra-ringan (< 80 KB setelah kompilasi, 0 library pihak ketiga berat, hemat RAM untuk perangkat Radio PoC dengan RAM 512 MB – 2 GB)

---

## Fitur Utama

1. **Tombol `SCAN PERANGKAT (BACA HARDWARE)`**:
   Mencatat secara rinci seluruh komponen hardware perangkat Radio PoC dalam satu kali klik:
   - **Identitas Board & OS**: Manufacturer, Brand, Model, Codename, Board, Hardware Platform (`ro.board.platform` seperti MediaTek MT6737/MT6739, Qualcomm MSM8909/QM215, Unisoc), Bootloader, Baseband Radio (`gsm.version.baseband`), RIL Implementation, Serial Hardware, Kernel Linux, Build Fingerprint, dan Security Patch.
   - **CPU, Frekuensi Per-Core & Suhu Thermal**: Jumlah core fisik, `/proc/cpuinfo`, kecepatan clock *real-time* (`scaling_cur_freq`, `min`, `max`), Governor, serta pembacaan seluruh sensor suhu `/sys/class/thermal/thermal_zone*`.
   - **Memori RAM & Flash Storage**: Total RAM, RAM tersedia, status *Low Memory*, kapasitas partisi `/data`, partisi `/system`, serta deteksi kartu MicroSD eksternal.
   - **Baterai & Manajemen Daya**: Persentase baterai, tegangan (`mV`), arus listrik *real-time* (`uA`), suhu baterai (`°C`), kesehatan baterai, dan deteksi sumber daya (AC Cradle Dock / USB / Baterai).
   - **Modem Seluler, SIM Card & Sinyal Radio PoC**: Tipe modem (GSM/LTE/CDMA), Operator MCC/MNC, status Dual-SIM, jenis jaringan data (2G/3G/4G LTE), IMEI/Device ID (otomatis menyesuaikan izin Android 5–12), dan kekuatan sinyal *Cell Tower*.
   - **Konektivitas & Jaringan**: Wi-Fi SSID, BSSID, RSSI (`dBm`), kecepatan link, frekuensi band (2.4/5 GHz), daftar *network interface* (`wlan0`, `rmnet_data0`, `eth0`) beserta alamat IPv4, MAC Address, MTU, Bluetooth (Handmic/BLE PTT), dan NFC Patrol.
   - **Subsistem Audio Radio PoC**: Volume Voice Call/PoC, Volume Speaker Media, status Speakerphone Loud, Mute Mikrofon, Bluetooth SCO Handmic, *native sample rate* (`Hz`), dan daftar *audio endpoints*.
   - **Tombol Fisik Radio PoC (PTT, SOS, Knob Channel)**: Deteksi *Input Bus* (`/dev/input`), pemetaan keycode khusus Radio PoC (F1–F4, Media Record, Headset Hook, Custom OEM Keycode 260–290), serta perekam *KeyCode* & *ScanCode* tombol fisik terakhir yang ditekan.
   - **Layar, GNSS/GPS, Kamera & Sensor Fisik**: Resolusi piksel, DPI, Refresh Rate, status modul GPS hardware, daftar kamera (termasuk *Bodycam* & lampu senter LED), daftar lengkap sensor fisik beserta konsumsi dayanya (`mA`), dan daftar fitur hardware Android + tabel `/proc/mounts`.

2. **Kolom `Alamat Server / Direktori Tujuan`**:
   - Mendukung protokol `HTTP` maupun `HTTPS` (`usesCleartextTraffic="true"` sudah diaktifkan untuk server lokal/intranet maupun domain publik seperti `https://irgun.web.id/poc-logs/upload.php`).
   - Menyimpan alamat server secara otomatis di `SharedPreferences` agar tidak perlu diketik ulang setiap kali aplikasi dibuka.

3. **Tombol `PUSH (KIRIM FILE KE SERVER)`**:
   - Mengirimkan file laporan `.json` dan `.txt` hasil scan ke direktori server menggunakan `multipart/form-data` beserta header identifikasi `X-POC-Creator: irgun.web.id`, `X-POC-Device-ID`, dan `X-POC-Device-Model`.

---

## Cara Memasang Skrip Penerima di Server Anda (`irgun.web.id`)

Di dalam folder `server-receiver/`, tersedia 2 pilihan skrip penerima:

### Opsi A: Hosting Web / cPanel / Nginx / Apache (PHP)
1. Unggah file `server-receiver/upload.php` ke direktori server Anda, misalnya di `public_html/poc-logs/upload.php`.
2. Masukkan URL `https://irgun.web.id/poc-logs/upload.php` pada kolom **Alamat Server** di aplikasi **POC-Get**.
3. Setiap kali tombol **PUSH** ditekan, file laporan JSON dan TXT akan otomatis tersimpan di dalam folder `public_html/poc-logs/reports/`.

### Opsi B: VPS Linux Standalone (Python 3)
Jalankan perintah berikut di server VPS Anda:
```bash
python3 server-receiver/server_receiver.py --port 8080 --dir ./reports
```
Lalu masukkan `http://IP-SERVER-ANDA:8080` pada kolom **Alamat Server** di aplikasi **POC-Get**.

---

## Cara Build File `POC-Get.apk`

1. **Menggunakan Android Studio / Command Line SDK**:
   Buka folder proyek ini di Android Studio atau jalankan:
   ```bash
   ./gradlew assembleDebug
   ```
   File APK akan tersedia di `app/build/outputs/apk/debug/POC-Get-v1.0.0-debug.apk`.

2. **Menggunakan GitHub Actions (Otomatis Tanpa Install Android Studio)**:
   Push repositori ini ke GitHub Anda. Workflow `.github/workflows/build-apk.yml` akan otomatis mengompilasi APK dan menyediakannya di tab **Actions -> Artifacts (`POC-Get-APK-irgun.web.id`)**.
