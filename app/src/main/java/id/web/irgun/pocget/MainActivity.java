package id.web.irgun.pocget;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * MainActivity - POC-Get (Android 5.0 Lollipop s/d Android 12)
 * Ringan, mencatat kondisi detail seluruh hardware Radio PoC,
 * dan mengirimkan file laporan ke direktori server pengguna.
 *
 * Pembuat: irgun.web.id
 */
public class MainActivity extends Activity {

    private static final String PREFS_NAME = "POCGetPrefs";
    private static final String KEY_SERVER_URL = "server_url";
    private static final String OTA_PREFS = "POCGetOta";
    private static final String KEY_LAST_DOWNLOAD = "last_download_id";
    private static final String OTA_CHANNEL_ID = "pocget_ota";
    private static final int REQ_PERMISSIONS = 101;

    private Button btnScanPush;
    private Button btnOta;
    private Button btnInstall;
    private EditText etServerUrl;
    private TextView tvBadgeStatus;
    private TextView tvFileInfo;
    private TextView tvHardwareOutput;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final HardwareScanner.LastKeyInfo lastKeyInfo = new HardwareScanner.LastKeyInfo();

    private HardwareScanner.ScanResult latestScanResult = null;
    private File savedJsonFile = null;
    private File savedTxtFile = null;
    private BroadcastReceiver otaReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        final Thread.UncaughtExceptionHandler previousHandler =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                try {
                    ReportSaver.saveCrash(getApplicationContext(), error);
                } catch (Throwable ignored) {
                }
                if (previousHandler != null) {
                    previousHandler.uncaughtException(thread, error);
                } else {
                    android.os.Process.killProcess(android.os.Process.myPid());
                    System.exit(1);
                }
            }
        });

        btnScanPush = findViewById(R.id.btnScanPush);
        btnOta = findViewById(R.id.btnOta);
        btnInstall = findViewById(R.id.btnInstall);
        etServerUrl = findViewById(R.id.etServerUrl);
        tvBadgeStatus = findViewById(R.id.tvBadgeStatus);
        tvFileInfo = findViewById(R.id.tvFileInfo);
        tvHardwareOutput = findViewById(R.id.tvHardwareOutput);

        // Load saved server URL
        final SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String defaultUrl = Build.VERSION.SDK_INT <= 22
                ? "http://irgun.web.id/poc-logs/upload.php"
                : "https://irgun.web.id/poc-logs/upload.php";
        String savedUrl = prefs.getString(KEY_SERVER_URL, defaultUrl);
        etServerUrl.setText(savedUrl);

        requestRuntimePermissionsIfNeeded();

        btnScanPush.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String serverUrl = etServerUrl.getText().toString().trim();
                if (serverUrl.isEmpty()) {
                    Toast.makeText(MainActivity.this, "Masukkan alamat server terlebih dahulu!", Toast.LENGTH_SHORT).show();
                    etServerUrl.requestFocus();
                    return;
                }
                prefs.edit().putString(KEY_SERVER_URL, serverUrl).apply();
                startScanAndPush(serverUrl);
            }
        });

        btnOta.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startOtaUpdate();
            }
        });

        btnInstall.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                installDownloadedApk(true);
            }
        });

        if (OtaUpdater.downloadedFile(this).exists()) {
            btnInstall.setVisibility(View.VISIBLE);
            tvFileInfo.setText("Ada APK update yang belum dipasang. Tekan PASANG UNDUHAN TERAKHIR.");
        }

        registerOtaReceiver();
    }

    @Override
    protected void onDestroy() {
        if (otaReceiver != null) {
            unregisterReceiver(otaReceiver);
            otaReceiver = null;
        }
        super.onDestroy();
    }

    /**
     * Menangkap tekanan tombol fisik Radio PoC (PTT, SOS, F1-F4, Channel Knob)
     * agar teknisi dapat memverifikasi fungsi tombol fisik di laporan hardware.
     */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        lastKeyInfo.keyCode = keyCode;
        lastKeyInfo.scanCode = event.getScanCode();
        lastKeyInfo.keyName = KeyEvent.keyCodeToString(keyCode);

        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return super.onKeyDown(keyCode, event);
        }

        tvFileInfo.setText("Tombol Fisik Terdeteksi: " + lastKeyInfo.keyName
                + " (KeyCode=" + keyCode + ", ScanCode=" + event.getScanCode() + ")");
        return super.onKeyDown(keyCode, event);
    }

    private void requestRuntimePermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT >= 23) {
            String[] perms = new String[]{
                Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            };
            List<String> needed = new ArrayList<>();
            for (String p : perms) {
                if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                    needed.add(p);
                }
            }
            if (Build.VERSION.SDK_INT <= 28) {
                if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED) {
                    needed.add(Manifest.permission.WRITE_EXTERNAL_STORAGE);
                }
            }
            if (Build.VERSION.SDK_INT >= 31) {
                if (checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != PackageManager.PERMISSION_GRANTED) {
                    needed.add("android.permission.BLUETOOTH_CONNECT");
                }
            }
            if (Build.VERSION.SDK_INT >= 33) {
                if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                    needed.add("android.permission.POST_NOTIFICATIONS");
                }
            }
            if (!needed.isEmpty()) {
                requestPermissions(needed.toArray(new String[0]), REQ_PERMISSIONS);
            }
        }
    }

    private void startScanAndPush(final String serverUrl) {
        btnScanPush.setEnabled(false);
        tvBadgeStatus.setText("SCAN");
        tvBadgeStatus.setTextColor(Color.parseColor("#FBBF24"));
        tvFileInfo.setText("Memindai hardware lalu mengirim ke server...");

        new Thread(new Runnable() {
            @Override
            public void run() {
                final HardwareScanner.ScanResult res = HardwareScanner.scanAllHardware(getApplicationContext(), lastKeyInfo);
                File outDir = new File(getExternalFilesDir(null), "poc_reports");
                if (!outDir.exists()) outDir.mkdirs();

                final File jsonF = new File(outDir, res.fileNameJson);
                final File txtF = new File(outDir, res.fileNameTxt);

                writeBytesToFile(jsonF, res.jsonContent);
                writeBytesToFile(txtF, res.textReport);

                final String dlJson = ReportSaver.saveToDownloads(
                        getApplicationContext(), jsonF, res.fileNameJson);
                final String dlTxt = ReportSaver.saveToDownloads(
                        getApplicationContext(), txtF, res.fileNameTxt);

                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        latestScanResult = res;
                        savedJsonFile = jsonF;
                        savedTxtFile = txtF;
                        tvBadgeStatus.setText("SCANNED");
                        tvBadgeStatus.setTextColor(Color.parseColor("#34D399"));
                        String lokasi = dlJson != null ? dlJson
                                : (dlTxt != null ? dlTxt : "internal (izin storage ditolak)");
                        tvFileInfo.setText("Scan: " + res.fileNameJson + " ("
                                + (jsonF.length() / 1024) + " KB) | Download: " + lokasi + " | mengirim...");
                        tvHardwareOutput.setText(res.textReport);
                        startPushToServer(serverUrl);
                    }
                });
            }
        }).start();
    }

    private void startPushToServer(final String serverUrl) {
        if (latestScanResult == null || savedJsonFile == null) {
            btnScanPush.setEnabled(true);
            Toast.makeText(this, "Scan belum berhasil. Tekan SCAN + PUSH.", Toast.LENGTH_SHORT).show();
            return;
        }

        tvBadgeStatus.setText("PUSHING");
        tvBadgeStatus.setTextColor(Color.parseColor("#60A5FA"));
        tvFileInfo.setText("Mengirim " + savedJsonFile.getName() + " ke " + serverUrl + " ...");

        new Thread(new Runnable() {
            @Override
            public void run() {
                final ServerPusher.PushResponse pushRes = ServerPusher.pushReportToServer(
                        serverUrl, savedJsonFile, savedTxtFile, latestScanResult);

                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        btnScanPush.setEnabled(true);

                        if (pushRes.success) {
                            tvBadgeStatus.setText("PUSH OK");
                            tvBadgeStatus.setTextColor(Color.parseColor("#34D399"));
                            tvFileInfo.setText("Berhasil dikirim (HTTP " + pushRes.httpCode + ") -> " + pushRes.targetUrl);
                            String logAppend = "\n\n[HASIL PUSH SERVER - BERHASIL]\n"
                                    + "Target Endpoint : " + pushRes.targetUrl + "\n"
                                    + "HTTP Status     : " + pushRes.httpCode + "\n"
                                    + "Respons Server  : " + pushRes.serverReply + "\n";
                            tvHardwareOutput.setText(latestScanResult.textReport + logAppend);
                            Toast.makeText(MainActivity.this, "Data berhasil dikirim ke server!", Toast.LENGTH_LONG).show();
                        } else {
                            tvBadgeStatus.setText("PUSH ERR");
                            tvBadgeStatus.setTextColor(Color.parseColor("#F87171"));
                            tvFileInfo.setText("Gagal Push (HTTP " + pushRes.httpCode + "): " + pushRes.serverReply);
                            String logAppend = "\n\n[HASIL PUSH SERVER - GAGAL]\n"
                                    + "Target Endpoint : " + pushRes.targetUrl + "\n"
                                    + "HTTP Status     : " + pushRes.httpCode + "\n"
                                    + "Detail Error    : " + pushRes.serverReply + "\n";
                            tvHardwareOutput.setText(latestScanResult.textReport + logAppend);
                            Toast.makeText(MainActivity.this, "Gagal mengirim ke server. Periksa alamat URL.", Toast.LENGTH_LONG).show();
                        }

                        String detail = "Target  : " + pushRes.targetUrl + "\n"
                                + "HTTP    : " + pushRes.httpCode + "\n"
                                + "Hasil   : " + (pushRes.success ? "BERHASIL" : "GAGAL") + "\n"
                                + "Respons : " + pushRes.serverReply + "\n";
                        String detailPath = ReportSaver.saveText(getApplicationContext(),
                                "POC-Get-push-" + System.currentTimeMillis() + ".txt", detail);
                        if (detailPath != null && !pushRes.success) {
                            tvFileInfo.setText(tvFileInfo.getText() + " | detail di Download");
                        }
                    }
                });
            }
        }).start();
    }

    private void startOtaUpdate() {
        btnOta.setEnabled(false);
        tvBadgeStatus.setText("CEK OTA");
        tvBadgeStatus.setTextColor(Color.parseColor("#60A5FA"));
        tvFileInfo.setText("Mengecek versi terbaru di OTA irgun.web.id ...");

        new Thread(new Runnable() {
            @Override
            public void run() {
                final OtaUpdater.UpdateInfo info = OtaUpdater.check(installedVersionCode());
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        btnOta.setEnabled(true);
                        if (info == null) {
                            tvBadgeStatus.setText("OTA ERR");
                            tvBadgeStatus.setTextColor(Color.parseColor("#F87171"));
                            tvFileInfo.setText("Gagal menghubungi server OTA. Periksa koneksi internet.");
                            Toast.makeText(MainActivity.this, "Gagal cek OTA.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (!info.available) {
                            tvBadgeStatus.setText("UP TO DATE");
                            tvBadgeStatus.setTextColor(Color.parseColor("#34D399"));
                            tvFileInfo.setText("Versi terbaru sudah terpasang: v" + info.versionName
                                    + " (code " + info.version + ")");
                            Toast.makeText(MainActivity.this, "Sudah versi terbaru.", Toast.LENGTH_SHORT).show();
                            return;
                        }

                        long downloadId = OtaUpdater.enqueue(MainActivity.this, info);
                        if (downloadId < 0) {
                            tvBadgeStatus.setText("OTA ERR");
                            tvBadgeStatus.setTextColor(Color.parseColor("#F87171"));
                            tvFileInfo.setText("Gagal memulai unduhan OTA.");
                            return;
                        }

                        getSharedPreferences(OTA_PREFS, MODE_PRIVATE)
                                .edit().putLong(KEY_LAST_DOWNLOAD, downloadId).apply();
                        tvBadgeStatus.setText("DOWNLOAD");
                        tvBadgeStatus.setTextColor(Color.parseColor("#FBBF24"));
                        tvFileInfo.setText("Mengunduh POC-Get v" + info.versionName
                                + " (" + info.version + ") dari OTA ...");
                        Toast.makeText(MainActivity.this, "Update v" + info.versionName + " sedang diunduh.", Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private int installedVersionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Exception ignored) {
            return 100;
        }
    }

    private void registerOtaReceiver() {
        otaReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                long downloadId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L);
                SharedPreferences prefs = getSharedPreferences(OTA_PREFS, MODE_PRIVATE);
                long expected = prefs.getLong(KEY_LAST_DOWNLOAD, -1L);
                if (expected == -1L || downloadId != expected) {
                    return;
                }
                prefs.edit().putLong(KEY_LAST_DOWNLOAD, -1L).apply();

                File apk = OtaUpdater.downloadedFile(context);
                if (!apk.exists()) {
                    tvBadgeStatus.setText("OTA ERR");
                    tvFileInfo.setText("File update tidak ditemukan setelah unduhan.");
                    return;
                }

                if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                    Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName()));
                    settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(settings);
                    Toast.makeText(context, "Izinkan pemasangan APK dari aplikasi ini, lalu ketuk UPDATE OTA lagi.", Toast.LENGTH_LONG).show();
                    return;
                }

                MainActivity.this.mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        btnInstall.setVisibility(View.VISIBLE);
                        tvBadgeStatus.setText("SIAP PASANG");
                        tvBadgeStatus.setTextColor(Color.parseColor("#F472B6"));
                        tvFileInfo.setText("Update terunduh. Tekan PASANG UNDUHAN TERAKHIR.");
                    }
                });
                installDownloadedApk(false);
            }
        };
        registerReceiver(otaReceiver, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE));
    }

    private void installDownloadedApk(boolean fromButton) {
        File apk = OtaUpdater.downloadedFile(this);
        if (!apk.exists()) {
            Toast.makeText(this, "APK update tidak ditemukan.", Toast.LENGTH_LONG).show();
            return;
        }

        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName()));
            settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(settings);
            Toast.makeText(this, "Izinkan POC-Get memasang APK, lalu tekan PASANG UNDUHAN TERAKHIR.", Toast.LENGTH_LONG).show();
            return;
        }

        Uri uri = ApkProvider.contentUri(OtaUpdater.FILE_NAME);
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(uri, "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        for (ResolveInfo ri : getPackageManager().queryIntentActivities(install, 0)) {
            grantUriPermission(ri.activityInfo.packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }

        if (fromButton || Build.VERSION.SDK_INT < 26) {
            try {
                startActivity(install);
                return;
            } catch (Throwable ignored) {
            }
        }
        showInstallNotification(this, install);
    }

    private void showInstallNotification(Context context, Intent installIntent) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(OTA_CHANNEL_ID,
                    "POC-Get OTA", NotificationManager.IMPORTANCE_HIGH);
            manager.createNotificationChannel(channel);
        }

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pending = PendingIntent.getActivity(context, 77, installIntent, flags);

        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            builder = new Notification.Builder(context, OTA_CHANNEL_ID);
        } else {
            builder = new Notification.Builder(context);
        }
        Notification notification = builder
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("POC-Get siap dipasang")
                .setContentText("Ketuk untuk memasang update OTA")
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build();
        manager.notify(77, notification);
    }

    private void writeBytesToFile(File file, String content) {
        FileOutputStream fos = null;
        try {
            fos = new FileOutputStream(file);
            fos.write(content.getBytes("UTF-8"));
            fos.flush();
        } catch (Exception ignored) {
        } finally {
            try { if (fos != null) fos.close(); } catch (Exception ignored) {}
        }
    }
}
