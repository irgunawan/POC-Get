package id.web.irgun.pocget;

import android.app.ActivityManager;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.FeatureInfo;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.location.LocationManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.nfc.NfcAdapter;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.CellInfo;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.WindowManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileFilter;
import java.io.FileReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Pattern;

/**
 * HardwareScanner - Pencatat Kondisi Detail Seluruh Hardware Radio PoC
 * Mendukung Android 5.0 (API 21) hingga Android 12 (API 31+).
 * Dibuat oleh irgun.web.id
 */
public class HardwareScanner {

    public static class ScanResult {
        public String deviceId;
        public String modelName;
        public String timestampIso;
        public String fileNameJson;
        public String fileNameTxt;
        public String jsonContent;
        public String textReport;
    }

    public static ScanResult scanAllHardware(Context context, LastKeyInfo lastKeyInfo) {
        ScanResult result = new ScanResult();
        long startTime = SystemClock.elapsedRealtime();

        SimpleDateFormat sdfIso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US);
        SimpleDateFormat sdfFile = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US);
        Date now = new Date();
        result.timestampIso = sdfIso.format(now);

        String androidId = "unknown";
        try {
            androidId = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
        } catch (Exception ignored) {}
        result.deviceId = (androidId != null && !androidId.isEmpty()) ? androidId : "POCDEV";

        String cleanModel = Build.MODEL != null ? Build.MODEL.replaceAll("[^a-zA-Z0-9_-]", "_") : "PoC_Radio";
        String stamp = sdfFile.format(now);
        result.modelName = Build.MODEL;
        result.fileNameJson = "POC-Get_" + cleanModel + "_" + result.deviceId + "_" + stamp + ".json";
        result.fileNameTxt = "POC-Get_" + cleanModel + "_" + result.deviceId + "_" + stamp + ".txt";

        JSONObject root = new JSONObject();
        StringBuilder txt = new StringBuilder();

        txt.append("================================================================\n");
        txt.append("                  LAPORAN HARDWARE RADIO PoC                    \n");
        txt.append("           Aplikasi : POC-Get v1.0.0 (by irgun.web.id)          \n");
        txt.append("================================================================\n");
        txt.append("Waktu Scan    : ").append(result.timestampIso).append("\n");
        txt.append("Nama File     : ").append(result.fileNameJson).append("\n");
        txt.append("Android ID    : ").append(result.deviceId).append("\n");
        txt.append("================================================================\n\n");

        try {
            // Metadata Aplikasi
            JSONObject meta = new JSONObject();
            meta.put("app_name", "POC-Get");
            meta.put("app_version", "1.0.0");
            meta.put("creator", "irgun.web.id");
            meta.put("package", "id.web.irgun.pocget");
            meta.put("scan_timestamp", result.timestampIso);
            meta.put("timezone", TimeZone.getDefault().getID());
            meta.put("android_id", result.deviceId);
            root.put("meta", meta);

            // 1. IDENTITAS SISTEM, BOARD & OS (BUILD + SYSTEM PROPERTIES)
            JSONObject sysObj = collectSystemAndBuild(txt);
            root.put("system_build", sysObj);

            // 2. CPU, SoC, FREKUENSI & THERMAL ZONES
            JSONObject cpuObj = collectCpuAndThermal(txt);
            root.put("cpu_soc_thermal", cpuObj);

            // 3. MEMORI RAM & PENYIMPANAN (INTERNAL + SD CARD)
            JSONObject memObj = collectMemoryAndStorage(context, txt);
            root.put("memory_storage", memObj);

            // 4. BATERAI & MANAJEMEN DAYA
            JSONObject batObj = collectBatteryInfo(context, txt);
            root.put("battery_power", batObj);

            // 5. MODEM SELULER, SIM, IMEI & RADIO BASEBAND (Khusus Radio PoC)
            JSONObject cellObj = collectCellularAndRadio(context, txt);
            root.put("cellular_modem_sim", cellObj);

            // 6. JARINGAN WI-FI, IP ADDRESS, BLUETOOTH & NFC
            JSONObject netObj = collectConnectivity(context, txt);
            root.put("connectivity_interfaces", netObj);

            // 7. AUDIO ROUTING, SPEAKER, MIC & PTT AUDIO PROFILE
            JSONObject audioObj = collectAudioHardware(context, txt);
            root.put("audio_subsystem", audioObj);

            // 8. TOMBOL FISIK RADIO PoC (PTT, SOS, KNOB CHANNEL, KEYPAD, GPIO INPUT)
            JSONObject inputObj = collectInputAndPttButtons(lastKeyInfo, txt);
            root.put("input_ptt_keys", inputObj);

            // 9. LAYAR / DISPLAY (Termasuk Radio PoC Layar Kecil / Non-Touch)
            JSONObject dispObj = collectDisplayInfo(context, txt);
            root.put("display_screen", dispObj);

            // 10. GNSS / GPS & LOKASI HARDWARE
            JSONObject gnssObj = collectGnssLocation(context, txt);
            root.put("gnss_location", gnssObj);

            // 11. KAMERA & SENSOR FISIK
            JSONObject sensorCamObj = collectSensorsAndCameras(context, txt);
            root.put("sensors_cameras", sensorCamObj);

            // 12. FITUR HARDWARE ANDROID & PARTISI MOUNT
            JSONObject featObj = collectFeaturesAndMounts(context, txt);
            root.put("hardware_features_mounts", featObj);

            long durationMs = SystemClock.elapsedRealtime() - startTime;
            meta.put("scan_duration_ms", durationMs);

            txt.append("================================================================\n");
            txt.append("Scan selesai dalam ").append(durationMs).append(" ms | POC-Get by irgun.web.id\n");
            txt.append("================================================================\n");

            result.jsonContent = root.toString(2);
        } catch (Exception e) {
            txt.append("\n[ERROR SCAN]: ").append(e.getMessage()).append("\n");
            result.jsonContent = "{\"error\":\"" + e.getMessage() + "\"}";
        }

        result.textReport = txt.toString();
        return result;
    }

    private static JSONObject collectSystemAndBuild(StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[1. IDENTITAS PERANGKAT, BOARD & OS ANDROID]\n");

        putAndLog(o, txt, "manufacturer", Build.MANUFACTURER, "Manufacturer");
        putAndLog(o, txt, "brand", Build.BRAND, "Brand");
        putAndLog(o, txt, "model", Build.MODEL, "Model");
        putAndLog(o, txt, "device", Build.DEVICE, "Device Codename");
        putAndLog(o, txt, "product", Build.PRODUCT, "Product");
        putAndLog(o, txt, "board", Build.BOARD, "Board");
        putAndLog(o, txt, "hardware", Build.HARDWARE, "Hardware Platform");
        putAndLog(o, txt, "bootloader", Build.BOOTLOADER, "Bootloader");
        putAndLog(o, txt, "radio_baseband", Build.getRadioVersion(), "Baseband / Radio Firmware");

        String abis = (Build.VERSION.SDK_INT >= 21 && Build.SUPPORTED_ABIS != null)
                ? Arrays.toString(Build.SUPPORTED_ABIS) : Build.CPU_ABI;
        putAndLog(o, txt, "supported_abis", abis, "Arsitektur CPU (ABI)");

        putAndLog(o, txt, "android_release", Build.VERSION.RELEASE, "Versi Android");
        putAndLog(o, txt, "sdk_int", Build.VERSION.SDK_INT, "API Level (SDK)");
        if (Build.VERSION.SDK_INT >= 23) {
            putAndLog(o, txt, "security_patch", Build.VERSION.SECURITY_PATCH, "Security Patch");
        }
        putAndLog(o, txt, "build_id", Build.ID, "Build ID");
        putAndLog(o, txt, "build_display", Build.DISPLAY, "Build Display");
        putAndLog(o, txt, "fingerprint", Build.FINGERPRINT, "Build Fingerprint");
        putAndLog(o, txt, "build_type", Build.TYPE, "Build Type");
        putAndLog(o, txt, "build_tags", Build.TAGS, "Build Tags");

        String kernel = System.getProperty("os.version", "unknown") + " (" + readFirstLine("/proc/version") + ")";
        putAndLog(o, txt, "kernel_version", kernel, "Kernel Linux");

        long uptimeSec = SystemClock.elapsedRealtime() / 1000;
        putAndLog(o, txt, "uptime_seconds", uptimeSec, "Uptime Sistem (detik)");

        // SystemProperties khusus Radio PoC (MTK / Qualcomm / Spreadtrum / Boxchip)
        String socPlatform = getSystemProperty("ro.board.platform", "");
        String gsmBaseband = getSystemProperty("gsm.version.baseband", "");
        String rilImpl = getSystemProperty("gsm.version.ril-impl", "");
        String serialProp = getSystemProperty("ro.serialno", "");
        putAndLog(o, txt, "ro_board_platform", socPlatform, "SoC Platform (ro.board.platform)");
        putAndLog(o, txt, "gsm_version_baseband", gsmBaseband, "GSM Baseband Prop");
        putAndLog(o, txt, "gsm_ril_impl", rilImpl, "RIL Implementation");
        if (!serialProp.isEmpty()) {
            putAndLog(o, txt, "ro_serialno", serialProp, "Hardware Serial (ro.serialno)");
        }
        txt.append("\n");
        return o;
    }

    private static JSONObject collectCpuAndThermal(StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[2. PROSESOR (CPU), FREKUENSI CORE & SENSOR SUHU THERMAL]\n");

        int cores = getNumCores();
        putAndLog(o, txt, "core_count", cores, "Jumlah Core Fisik");

        String cpuInfoRaw = readTextFile("/proc/cpuinfo", 60);
        o.put("proc_cpuinfo_excerpt", cpuInfoRaw);

        String hardwareLine = "";
        for (String line : cpuInfoRaw.split("\n")) {
            if (line.toLowerCase(Locale.US).contains("hardware") || line.toLowerCase(Locale.US).contains("model name") || line.toLowerCase(Locale.US).contains("processor")) {
                hardwareLine += line.trim() + " | ";
            }
        }
        putAndLog(o, txt, "cpu_summary", hardwareLine, "Ringkasan /proc/cpuinfo");

        JSONArray coreArray = new JSONArray();
        for (int i = 0; i < cores; i++) {
            String base = "/sys/devices/system/cpu/cpu" + i + "/cpufreq/";
            String cur = readFirstLine(base + "scaling_cur_freq");
            String min = readFirstLine(base + "cpuinfo_min_freq");
            String max = readFirstLine(base + "cpuinfo_max_freq");
            String gov = readFirstLine(base + "scaling_governor");

            JSONObject c = new JSONObject();
            c.put("core", i);
            c.put("cur_khz", cur);
            c.put("min_khz", min);
            c.put("max_khz", max);
            c.put("governor", gov);
            coreArray.put(c);

            txt.append("  - CPU Core #").append(i)
               .append(": Cur=").append(formatKhz(cur))
               .append(", Range=[").append(formatKhz(min)).append(" - ").append(formatKhz(max)).append("]")
               .append(", Gov=").append(gov.isEmpty() ? "N/A" : gov).append("\n");
        }
        o.put("cores", coreArray);

        // Thermal Zones
        JSONArray thermals = new JSONArray();
        File thermalDir = new File("/sys/class/thermal");
        if (thermalDir.exists() && thermalDir.isDirectory()) {
            File[] zones = thermalDir.listFiles();
            if (zones != null) {
                for (File z : zones) {
                    if (z.getName().startsWith("thermal_zone")) {
                        String type = readFirstLine(new File(z, "type").getAbsolutePath());
                        String tempRaw = readFirstLine(new File(z, "temp").getAbsolutePath());
                        if (!tempRaw.isEmpty()) {
                            double tempC = parseTemperatureC(tempRaw);
                            if (tempC > -40 && tempC < 150) {
                                JSONObject t = new JSONObject();
                                t.put("zone", z.getName());
                                t.put("type", type);
                                t.put("temp_c", tempC);
                                thermals.put(t);
                                txt.append("  - Thermal ").append(z.getName()).append(" (").append(type).append("): ")
                                   .append(String.format(Locale.US, "%.1f °C", tempC)).append("\n");
                            }
                        }
                    }
                }
            }
        }
        o.put("thermal_zones", thermals);
        txt.append("\n");
        return o;
    }

    private static JSONObject collectMemoryAndStorage(Context context, StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[3. MEMORI RAM & PENYIMPANAN FLASH / SDCARD]\n");

        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        if (am != null) {
            am.getMemoryInfo(mi);
            long totalMb = mi.totalMem / (1024 * 1024);
            long availMb = mi.availMem / (1024 * 1024);
            long usedMb = totalMb - availMb;
            putAndLog(o, txt, "ram_total_mb", totalMb, "Total RAM (MB)");
            putAndLog(o, txt, "ram_used_mb", usedMb, "RAM Terpakai (MB)");
            putAndLog(o, txt, "ram_available_mb", availMb, "RAM Tersedia (MB)");
            putAndLog(o, txt, "ram_low_memory_flag", mi.lowMemory, "Status Low Memory");
        }

        // Internal Storage (/data)
        File dataDir = Environment.getDataDirectory();
        StatFs statData = new StatFs(dataDir.getPath());
        long blockSize = statData.getBlockSizeLong();
        long totalBlocks = statData.getBlockCountLong();
        long availBlocks = statData.getAvailableBlocksLong();
        long totalInternalMb = (totalBlocks * blockSize) / (1024 * 1024);
        long freeInternalMb = (availBlocks * blockSize) / (1024 * 1024);

        putAndLog(o, txt, "internal_total_mb", totalInternalMb, "Internal Flash Total (MB)");
        putAndLog(o, txt, "internal_free_mb", freeInternalMb, "Internal Flash Kosong (MB)");

        // System Partition (/system)
        try {
            File rootDir = Environment.getRootDirectory();
            StatFs statSys = new StatFs(rootDir.getPath());
            long sysTotalMb = (statSys.getBlockCountLong() * statSys.getBlockSizeLong()) / (1024 * 1024);
            long sysFreeMb = (statSys.getAvailableBlocksLong() * statSys.getBlockSizeLong()) / (1024 * 1024);
            putAndLog(o, txt, "system_partition_total_mb", sysTotalMb, "Partisi /system Total (MB)");
            putAndLog(o, txt, "system_partition_free_mb", sysFreeMb, "Partisi /system Kosong (MB)");
        } catch (Exception ignored) {}

        // External / Removable Storage check
        JSONArray extVolumes = new JSONArray();
        if (Build.VERSION.SDK_INT >= 19) {
            File[] extDirs = context.getExternalFilesDirs(null);
            if (extDirs != null) {
                for (int i = 0; i < extDirs.length; i++) {
                    File f = extDirs[i];
                    if (f != null && f.exists()) {
                        StatFs sf = new StatFs(f.getPath());
                        long totMb = (sf.getBlockCountLong() * sf.getBlockSizeLong()) / (1024 * 1024);
                        long avlMb = (sf.getAvailableBlocksLong() * sf.getBlockSizeLong()) / (1024 * 1024);
                        boolean removable = (i > 0) || Environment.isExternalStorageRemovable(f);
                        JSONObject vol = new JSONObject();
                        vol.put("index", i);
                        vol.put("path", f.getAbsolutePath());
                        vol.put("removable_sdcard", removable);
                        vol.put("total_mb", totMb);
                        vol.put("free_mb", avlMb);
                        extVolumes.put(vol);
                        txt.append("  - Storage Volume #").append(i)
                           .append(removable ? " (MicroSD Eksternal)" : " (Emulated)")
                           .append(": ").append(avlMb).append(" MB kosong dari ").append(totMb).append(" MB\n");
                    }
                }
            }
        }
        o.put("storage_volumes", extVolumes);
        txt.append("\n");
        return o;
    }

    private static JSONObject collectBatteryInfo(Context context, StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[4. BATERAI & MANAJEMEN DAYA RADIO PoC]\n");

        IntentFilter ifilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent bIntent = context.registerReceiver(null, ifilter);
        if (bIntent != null) {
            int level = bIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = bIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            int pct = (level >= 0 && scale > 0) ? (level * 100 / scale) : -1;
            int status = bIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            int plugged = bIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1);
            int health = bIntent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1);
            int voltageMv = bIntent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1);
            int tempTenths = bIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
            String tech = bIntent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);

            String statusStr = "Unknown";
            if (status == BatteryManager.BATTERY_STATUS_CHARGING) statusStr = "Charging";
            else if (status == BatteryManager.BATTERY_STATUS_DISCHARGING) statusStr = "Discharging";
            else if (status == BatteryManager.BATTERY_STATUS_FULL) statusStr = "Full (100%)";
            else if (status == BatteryManager.BATTERY_STATUS_NOT_CHARGING) statusStr = "Not Charging";

            String plugStr = "Battery (Unplugged)";
            if (plugged == BatteryManager.BATTERY_PLUGGED_AC) plugStr = "AC Charger / Cradle Dock";
            else if (plugged == BatteryManager.BATTERY_PLUGGED_USB) plugStr = "USB Port";
            else if (plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS) plugStr = "Wireless";

            String healthStr = "Unknown";
            if (health == BatteryManager.BATTERY_HEALTH_GOOD) healthStr = "Good (Sehat)";
            else if (health == BatteryManager.BATTERY_HEALTH_OVERHEAT) healthStr = "Overheat (Panas)";
            else if (health == BatteryManager.BATTERY_HEALTH_DEAD) healthStr = "Dead (Rusak)";
            else if (health == BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE) healthStr = "Over Voltage";

            putAndLog(o, txt, "level_percent", pct + "%", "Kapasitas Baterai");
            putAndLog(o, txt, "status", statusStr, "Status Daya");
            putAndLog(o, txt, "power_source", plugStr, "Sumber Listrik");
            putAndLog(o, txt, "health", healthStr, "Kesehatan Baterai");
            putAndLog(o, txt, "voltage_mv", voltageMv + " mV", "Tegangan Baterai");
            putAndLog(o, txt, "temperature_c", (tempTenths / 10.0) + " °C", "Suhu Baterai");
            putAndLog(o, txt, "technology", tech != null ? tech : "Li-ion", "Kimia Baterai");
        }

        if (Build.VERSION.SDK_INT >= 21) {
            BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
            if (bm != null) {
                int currentNowUa = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                int chargeCounterUah = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
                putAndLog(o, txt, "current_now_ua", currentNowUa, "Arus Listrik Saat Ini (uA)");
                putAndLog(o, txt, "charge_counter_uah", chargeCounterUah, "Charge Counter (uAh)");
            }
        }
        txt.append("\n");
        return o;
    }

    private static JSONObject collectCellularAndRadio(Context context, StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[5. MODEM SELULER, SIM CARD & TELEMETRI RADIO PoC]\n");

        TelephonyManager tm = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
        if (tm != null) {
            String phoneType = "NONE";
            int pt = tm.getPhoneType();
            if (pt == TelephonyManager.PHONE_TYPE_GSM) phoneType = "GSM / LTE";
            else if (pt == TelephonyManager.PHONE_TYPE_CDMA) phoneType = "CDMA";
            else if (pt == TelephonyManager.PHONE_TYPE_SIP) phoneType = "SIP";

            putAndLog(o, txt, "phone_type", phoneType, "Tipe Modem Radio");
            putAndLog(o, txt, "network_operator_name", tm.getNetworkOperatorName(), "Operator Seluler");
            putAndLog(o, txt, "network_operator_mcc_mnc", tm.getNetworkOperator(), "MCC/MNC Operator");
            putAndLog(o, txt, "sim_operator_name", tm.getSimOperatorName(), "Provider Kartu SIM");
            putAndLog(o, txt, "sim_country_iso", tm.getSimCountryIso(), "Negara SIM (ISO)");

            int simState = tm.getSimState();
            String simStateStr = "Unknown (" + simState + ")";
            if (simState == TelephonyManager.SIM_STATE_READY) simStateStr = "READY (Kartu SIM Aktif)";
            else if (simState == TelephonyManager.SIM_STATE_ABSENT) simStateStr = "ABSENT (Tidak Ada SIM)";
            else if (simState == TelephonyManager.SIM_STATE_PIN_REQUIRED) simStateStr = "PIN_REQUIRED";
            putAndLog(o, txt, "sim_state", simStateStr, "Status Slot SIM Utama");

            if (Build.VERSION.SDK_INT >= 23) {
                putAndLog(o, txt, "sim_slot_count", tm.getPhoneCount(), "Jumlah Slot SIM Modem");
            }

            // Network Type (Safe across Android 5 - 12)
            String netTypeStr = "Unknown";
            try {
                int nt = (Build.VERSION.SDK_INT >= 24) ? tm.getDataNetworkType() : tm.getNetworkType();
                netTypeStr = networkTypeToString(nt);
            } catch (SecurityException se) {
                netTypeStr = "Permission Required (READ_PHONE_STATE)";
            }
            putAndLog(o, txt, "data_network_type", netTypeStr, "Jaringan Data Seluler");

            // IMEI / MEID reading (Android 5 - 9 direct if permitted; Android 10+ graceful fallback)
            String imeiInfo = "Restricted on Android 10+ (Non-System App)";
            try {
                if (Build.VERSION.SDK_INT >= 26 && Build.VERSION.SDK_INT < 29) {
                    String imei = tm.getImei();
                    if (imei != null) imeiInfo = imei;
                } else if (Build.VERSION.SDK_INT < 26) {
                    @SuppressWarnings("deprecation")
                    String devId = tm.getDeviceId();
                    if (devId != null) imeiInfo = devId;
                }
            } catch (SecurityException se) {
                imeiInfo = "Izin READ_PHONE_STATE belum diberikan";
            } catch (Exception ignored) {}
            putAndLog(o, txt, "imei_meid", imeiInfo, "IMEI / Device ID Modem");

            // Active SIM Subscriptions (Dual SIM PoC Radio info)
            if (Build.VERSION.SDK_INT >= 22) {
                try {
                    SubscriptionManager sm = (SubscriptionManager) context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
                    if (sm != null) {
                        List<SubscriptionInfo> subs = sm.getActiveSubscriptionInfoList();
                        JSONArray subArr = new JSONArray();
                        if (subs != null) {
                            for (SubscriptionInfo si : subs) {
                                JSONObject so = new JSONObject();
                                so.put("slot_index", si.getSimSlotIndex());
                                so.put("carrier_name", si.getCarrierName());
                                so.put("display_name", si.getDisplayName());
                                so.put("mcc", si.getMcc());
                                so.put("mnc", si.getMnc());
                                subArr.put(so);
                                txt.append("  - SIM Slot #").append(si.getSimSlotIndex())
                                   .append(": ").append(si.getCarrierName())
                                   .append(" (MCC:").append(si.getMcc()).append("/MNC:").append(si.getMnc()).append(")\n");
                            }
                        }
                        o.put("active_subscriptions", subArr);
                    }
                } catch (SecurityException ignored) {}
            }

            // Cell Signal Strength via getAllCellInfo
            try {
                List<CellInfo> cells = tm.getAllCellInfo();
                if (cells != null && !cells.isEmpty()) {
                    putAndLog(o, txt, "registered_cell_count", cells.size(), "Jumlah Cell Tower Terdeteksi");
                    putAndLog(o, txt, "primary_cell_summary", cells.get(0).toString(), "Detail Sinyal Seluler Utama");
                }
            } catch (SecurityException ignored) {}
        }
        txt.append("\n");
        return o;
    }

    private static JSONObject collectConnectivity(Context context, StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[6. KONEKTIVITAS WI-FI, IP INTERFACE, BLUETOOTH & NFC]\n");

        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm != null) {
            NetworkInfo activeNet = cm.getActiveNetworkInfo();
            boolean isConnected = activeNet != null && activeNet.isConnected();
            String activeType = activeNet != null ? activeNet.getTypeName() + " (" + activeNet.getSubtypeName() + ")" : "Disconnected";
            putAndLog(o, txt, "active_network", activeType, "Koneksi Aktif");
            putAndLog(o, txt, "is_connected", isConnected, "Status Internet");
        }

        // Wi-Fi Details
        WifiManager wm = (WifiManager) context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
            putAndLog(o, txt, "wifi_enabled", wm.isWifiEnabled(), "Modul Wi-Fi Aktif");
            try {
                WifiInfo wi = wm.getConnectionInfo();
                if (wi != null) {
                    putAndLog(o, txt, "wifi_ssid", wi.getSSID(), "Wi-Fi SSID");
                    putAndLog(o, txt, "wifi_bssid", wi.getBSSID(), "Wi-Fi BSSID");
                    putAndLog(o, txt, "wifi_rssi_dbm", wi.getRssi() + " dBm", "Kuat Sinyal Wi-Fi (RSSI)");
                    putAndLog(o, txt, "wifi_link_speed_mbps", wi.getLinkSpeed() + " Mbps", "Kecepatan Link Wi-Fi");
                    if (Build.VERSION.SDK_INT >= 21) {
                        putAndLog(o, txt, "wifi_frequency_mhz", wi.getFrequency() + " MHz", "Frekuensi Band Wi-Fi");
                    }
                }
            } catch (Exception ignored) {}
        }

        // Network Interfaces (wlan0, rmnet_data0, eth0, tun0)
        JSONArray netIfaces = new JSONArray();
        try {
            Enumeration<NetworkInterface> nets = NetworkInterface.getNetworkInterfaces();
            if (nets != null) {
                for (NetworkInterface nif : Collections.list(nets)) {
                    if (!nif.isUp()) continue;
                    JSONObject nObj = new JSONObject();
                    nObj.put("name", nif.getName());
                    nObj.put("mtu", nif.getMTU());
                    byte[] macBytes = nif.getHardwareAddress();
                    if (macBytes != null) {
                        StringBuilder macSb = new StringBuilder();
                        for (int i = 0; i < macBytes.length; i++) {
                            macSb.append(String.format("%02X%s", macBytes[i], (i < macBytes.length - 1) ? ":" : ""));
                        }
                        nObj.put("mac", macSb.toString());
                    }
                    JSONArray ips = new JSONArray();
                    for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                        if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) {
                            ips.put(addr.getHostAddress());
                        }
                    }
                    nObj.put("ipv4", ips);
                    netIfaces.put(nObj);
                    txt.append("  - Interface ").append(nif.getName())
                       .append(" (MTU ").append(nif.getMTU()).append("): IPv4=").append(ips.toString()).append("\n");
                }
            }
        } catch (Exception ignored) {}
        o.put("network_interfaces", netIfaces);

        // Bluetooth (Penting untuk Handmic / Wireless PTT Button)
        try {
            BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
            if (bt != null) {
                putAndLog(o, txt, "bluetooth_supported", true, "Modul Bluetooth");
                putAndLog(o, txt, "bluetooth_enabled", bt.isEnabled(), "Status Bluetooth");
            } else {
                putAndLog(o, txt, "bluetooth_supported", false, "Modul Bluetooth");
            }
        } catch (SecurityException se) {
            putAndLog(o, txt, "bluetooth_status", "Permission BLUETOOTH_CONNECT needed on Android 12", "Modul Bluetooth");
        }

        // NFC (Sering dipakai untuk Patrol Check-in di Radio PoC)
        NfcAdapter nfc = NfcAdapter.getDefaultAdapter(context);
        putAndLog(o, txt, "nfc_supported", nfc != null, "Modul NFC Patrol");
        if (nfc != null) {
            putAndLog(o, txt, "nfc_enabled", nfc.isEnabled(), "Status NFC");
        }

        txt.append("\n");
        return o;
    }

    private static JSONObject collectAudioHardware(Context context, StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[7. SUBSISTEM AUDIO, SPEAKER & PROFIL VOICE PoC]\n");

        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            int maxVoice = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL);
            int curVoice = am.getStreamVolume(AudioManager.STREAM_VOICE_CALL);
            int maxMusic = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int curMusic = am.getStreamVolume(AudioManager.STREAM_MUSIC);

            putAndLog(o, txt, "voice_call_volume", curVoice + " / " + maxVoice, "Volume Voice Call / PoC");
            putAndLog(o, txt, "media_music_volume", curMusic + " / " + maxMusic, "Volume Speaker Media");
            putAndLog(o, txt, "speakerphone_on", am.isSpeakerphoneOn(), "Speakerphone Loud Aktif");
            putAndLog(o, txt, "microphone_muted", am.isMicrophoneMute(), "Status Mute Mikrofon");
            putAndLog(o, txt, "bluetooth_sco_on", am.isBluetoothScoOn(), "Bluetooth Handmic SCO");

            String sampleRate = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE);
            String framesPerBuf = am.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER);
            putAndLog(o, txt, "native_sample_rate_hz", sampleRate != null ? sampleRate : "48000", "Sample Rate Audio Native");
            putAndLog(o, txt, "frames_per_buffer", framesPerBuf != null ? framesPerBuf : "256", "Audio Frames Per Buffer");

            if (Build.VERSION.SDK_INT >= 23) {
                AudioDeviceInfo[] devs = am.getDevices(AudioManager.GET_DEVICES_ALL);
                JSONArray audioDevs = new JSONArray();
                for (AudioDeviceInfo ad : devs) {
                    JSONObject ao = new JSONObject();
                    ao.put("id", ad.getId());
                    ao.put("product_name", ad.getProductName().toString());
                    ao.put("type", ad.getType());
                    ao.put("is_source_input", ad.isSource());
                    ao.put("is_sink_output", ad.isSink());
                    audioDevs.put(ao);
                }
                o.put("audio_endpoints", audioDevs);
                putAndLog(o, txt, "audio_endpoint_count", devs.length, "Jumlah Endpoint Audio Terpasang");
            }
        }
        txt.append("\n");
        return o;
    }

    public static class LastKeyInfo {
        public int keyCode = -1;
        public int scanCode = -1;
        public String keyName = "Belum ditekan";
    }

    private static JSONObject collectInputAndPttButtons(LastKeyInfo lastKey, StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[8. TOMBOL FISIK RADIO PoC (PTT, SOS, KNOB & INPUT GPIO)]\n");

        if (lastKey != null && lastKey.keyCode != -1) {
            putAndLog(o, txt, "last_pressed_keycode", lastKey.keyCode, "KeyCode Tombol Terakhir");
            putAndLog(o, txt, "last_pressed_scancode", lastKey.scanCode, "ScanCode Hardware Terakhir");
            putAndLog(o, txt, "last_pressed_name", lastKey.keyName, "Nama Tombol Terakhir");
        }

        int[] commonPttKeyCodes = new int[]{
            KeyEvent.KEYCODE_F1, KeyEvent.KEYCODE_F2, KeyEvent.KEYCODE_F3, KeyEvent.KEYCODE_F4,
            KeyEvent.KEYCODE_MEDIA_RECORD, KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_CAMERA,
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
            260, 261, 265, 280, 285, 290 // Custom OEM PoC PTT KeyCodes (Inrico/Hytera/Boxchip/Zello)
        };
        JSONArray keyCheckArr = new JSONArray();
        for (int kc : commonPttKeyCodes) {
            boolean exists = KeyCharacterMap.deviceHasKey(kc);
            if (exists) {
                JSONObject ko = new JSONObject();
                ko.put("keycode", kc);
                ko.put("label", KeyEvent.keyCodeToString(kc));
                keyCheckArr.put(ko);
            }
        }
        o.put("detected_hardware_keys", keyCheckArr);
        putAndLog(o, txt, "detected_special_keys_count", keyCheckArr.length(), "Jumlah Keymap Tombol Fisik/PTT");

        int[] devIds = InputDevice.getDeviceIds();
        JSONArray inDevs = new JSONArray();
        for (int id : devIds) {
            InputDevice idev = InputDevice.getDevice(id);
            if (idev != null) {
                JSONObject io = new JSONObject();
                io.put("id", id);
                io.put("name", idev.getName());
                io.put("descriptor", idev.getDescriptor());
                io.put("sources", idev.getSources());
                if (Build.VERSION.SDK_INT >= 19) {
                    io.put("vendor_id", idev.getVendorId());
                    io.put("product_id", idev.getProductId());
                }
                inDevs.put(io);
                txt.append("  - Input Bus #").append(id).append(": ").append(idev.getName()).append("\n");
            }
        }
        o.put("input_devices", inDevs);
        txt.append("\n");
        return o;
    }

    private static JSONObject collectDisplayInfo(Context context, StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[9. LAYAR / DISPLAY PANEL]\n");

        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        if (wm != null) {
            Display disp = wm.getDefaultDisplay();
            DisplayMetrics dm = new DisplayMetrics();
            disp.getRealMetrics(dm);

            putAndLog(o, txt, "resolution_px", dm.widthPixels + " x " + dm.heightPixels, "Resolusi Layar (Pixel)");
            putAndLog(o, txt, "density_dpi", dm.densityDpi + " dpi (x" + dm.density + ")", "Kerapatan Pixel (DPI)");
            putAndLog(o, txt, "refresh_rate_hz", String.format(Locale.US, "%.1f Hz", disp.getRefreshRate()), "Refresh Rate");
        }
        txt.append("\n");
        return o;
    }

    private static JSONObject collectGnssLocation(Context context, StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[10. MODUL GNSS / GPS & LOKASI]\n");

        LocationManager lm = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (lm != null) {
            List<String> providers = lm.getAllProviders();
            putAndLog(o, txt, "gnss_providers", providers != null ? providers.toString() : "[]", "Provider Lokasi Tersedia");
            putAndLog(o, txt, "gps_enabled", lm.isProviderEnabled(LocationManager.GPS_PROVIDER), "Status Modul GPS Hardware");
            putAndLog(o, txt, "network_location_enabled", lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER), "Status Network Location");
        }
        txt.append("\n");
        return o;
    }

    private static JSONObject collectSensorsAndCameras(Context context, StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[11. KAMERA & DAFTAR SENSOR HARDWARE]\n");

        // Camera check (Camera2 API on Android 5.0+)
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                CameraManager cm = (CameraManager) context.getSystemService(Context.CAMERA_SERVICE);
                if (cm != null) {
                    String[] camIds = cm.getCameraIdList();
                    putAndLog(o, txt, "camera_count", camIds.length, "Jumlah Modul Kamera");
                    JSONArray camArr = new JSONArray();
                    for (String cid : camIds) {
                        CameraCharacteristics cc = cm.getCameraCharacteristics(cid);
                        Integer facing = cc.get(CameraCharacteristics.LENS_FACING);
                        Boolean flash = cc.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                        String facingStr = (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) ? "Front" : "Back/Bodycam";
                        JSONObject co = new JSONObject();
                        co.put("id", cid);
                        co.put("facing", facingStr);
                        co.put("flash_led", flash != null && flash);
                        camArr.put(co);
                        txt.append("  - Kamera #").append(cid).append(": ").append(facingStr)
                           .append(", Flash/Senter LED=").append(flash != null && flash).append("\n");
                    }
                    o.put("cameras", camArr);
                }
            } catch (Exception ignored) {}
        }

        SensorManager sm = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        if (sm != null) {
            List<Sensor> sensors = sm.getSensorList(Sensor.TYPE_ALL);
            putAndLog(o, txt, "sensor_count", sensors.size(), "Total Sensor Fisik Terdeteksi");
            JSONArray sArr = new JSONArray();
            for (Sensor s : sensors) {
                JSONObject so = new JSONObject();
                so.put("name", s.getName());
                so.put("vendor", s.getVendor());
                so.put("type", s.getType());
                so.put("power_ma", s.getPower());
                so.put("max_range", s.getMaximumRange());
                sArr.put(so);
                txt.append("  - Sensor: ").append(s.getName())
                   .append(" (Vendor: ").append(s.getVendor())
                   .append(", Daya: ").append(s.getPower()).append(" mA)\n");
            }
            o.put("sensors", sArr);
        }
        txt.append("\n");
        return o;
    }

    private static JSONObject collectFeaturesAndMounts(Context context, StringBuilder txt) throws Exception {
        JSONObject o = new JSONObject();
        txt.append("[12. KAPABILITAS HARDWARE ANDROID & PARTISI KERNEL]\n");

        PackageManager pm = context.getPackageManager();
        FeatureInfo[] features = pm.getSystemAvailableFeatures();
        JSONArray fArr = new JSONArray();
        if (features != null) {
            for (FeatureInfo fi : features) {
                if (fi.name != null) {
                    fArr.put(fi.name);
                }
            }
        }
        o.put("system_features", fArr);
        putAndLog(o, txt, "feature_count", fArr.length(), "Total Fitur Sistem Android");

        String mounts = readTextFile("/proc/mounts", 35);
        o.put("proc_mounts_excerpt", mounts);
        txt.append("  - Tabel Partisi (/proc/mounts): ").append(mounts.split("\n").length).append(" baris tercatat di JSON.\n\n");
        return o;
    }

    // --- Helper Methods ---

    private static void putAndLog(JSONObject obj, StringBuilder txt, String key, Object val, String label) {
        try {
            obj.put(key, val != null ? val : "N/A");
        } catch (Exception ignored) {}
        txt.append(String.format(Locale.US, "%-28s : %s\n", label, val != null ? val.toString() : "N/A"));
    }

    private static int getNumCores() {
        try {
            File dir = new File("/sys/devices/system/cpu/");
            File[] files = dir.listFiles(new FileFilter() {
                @Override
                public boolean accept(File pathname) {
                    return Pattern.matches("cpu[0-9]+", pathname.getName());
                }
            });
            return files != null ? files.length : Runtime.getRuntime().availableProcessors();
        } catch (Exception e) {
            return Runtime.getRuntime().availableProcessors();
        }
    }

    private static String readFirstLine(String path) {
        BufferedReader br = null;
        try {
            File f = new File(path);
            if (!f.exists() || !f.canRead()) return "";
            br = new BufferedReader(new FileReader(f));
            String line = br.readLine();
            return line != null ? line.trim() : "";
        } catch (Exception e) {
            return "";
        } finally {
            try { if (br != null) br.close(); } catch (Exception ignored) {}
        }
    }

    private static String readTextFile(String path, int maxLines) {
        StringBuilder sb = new StringBuilder();
        BufferedReader br = null;
        try {
            File f = new File(path);
            if (!f.exists() || !f.canRead()) return "";
            br = new BufferedReader(new FileReader(f));
            String line;
            int count = 0;
            while ((line = br.readLine()) != null && count < maxLines) {
                sb.append(line).append("\n");
                count++;
            }
        } catch (Exception ignored) {
        } finally {
            try { if (br != null) br.close(); } catch (Exception ignored) {}
        }
        return sb.toString().trim();
    }

    private static String formatKhz(String khzStr) {
        try {
            long khz = Long.parseLong(khzStr.trim());
            return (khz / 1000) + " MHz";
        } catch (Exception e) {
            return "N/A";
        }
    }

    private static double parseTemperatureC(String raw) {
        try {
            double v = Double.parseDouble(raw.trim());
            if (v > 1000) return v / 1000.0;
            if (v > 200) return v / 10.0;
            return v;
        } catch (Exception e) {
            return -999;
        }
    }

    private static String getSystemProperty(String key, String def) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Method get = sp.getMethod("get", String.class, String.class);
            return (String) get.invoke(null, key, def);
        } catch (Exception e) {
            return def;
        }
    }

    private static String networkTypeToString(int type) {
        switch (type) {
            case TelephonyManager.NETWORK_TYPE_GPRS: return "2G GPRS";
            case TelephonyManager.NETWORK_TYPE_EDGE: return "2G EDGE";
            case TelephonyManager.NETWORK_TYPE_UMTS: return "3G UMTS";
            case TelephonyManager.NETWORK_TYPE_HSDPA: return "3.5G HSDPA";
            case TelephonyManager.NETWORK_TYPE_HSUPA: return "3.5G HSUPA";
            case TelephonyManager.NETWORK_TYPE_HSPA: return "3G HSPA";
            case TelephonyManager.NETWORK_TYPE_HSPAP: return "3.75G HSPA+";
            case TelephonyManager.NETWORK_TYPE_LTE: return "4G LTE";
            case 20: return "5G NR";
            default: return "Cellular (" + type + ")";
        }
    }
}
