package id.web.irgun.pocget;

import android.Manifest;
import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
    private static final int REQ_PERMISSIONS = 101;

    private Button btnScan;
    private Button btnPush;
    private EditText etServerUrl;
    private TextView tvBadgeStatus;
    private TextView tvFileInfo;
    private TextView tvHardwareOutput;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final HardwareScanner.LastKeyInfo lastKeyInfo = new HardwareScanner.LastKeyInfo();

    private HardwareScanner.ScanResult latestScanResult = null;
    private File savedJsonFile = null;
    private File savedTxtFile = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        btnScan = findViewById(R.id.btnScan);
        btnPush = findViewById(R.id.btnPush);
        etServerUrl = findViewById(R.id.etServerUrl);
        tvBadgeStatus = findViewById(R.id.tvBadgeStatus);
        tvFileInfo = findViewById(R.id.tvFileInfo);
        tvHardwareOutput = findViewById(R.id.tvHardwareOutput);

        // Load saved server URL
        final SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String savedUrl = prefs.getString(KEY_SERVER_URL, "https://irgun.web.id/poc-logs/upload.php");
        etServerUrl.setText(savedUrl);

        requestRuntimePermissionsIfNeeded();

        btnScan.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startHardwareScan();
            }
        });

        btnPush.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String serverUrl = etServerUrl.getText().toString().trim();
                if (serverUrl.isEmpty()) {
                    Toast.makeText(MainActivity.this, "Masukkan alamat server terlebih dahulu!", Toast.LENGTH_SHORT).show();
                    etServerUrl.requestFocus();
                    return;
                }
                prefs.edit().putString(KEY_SERVER_URL, serverUrl).apply();
                startPushToServer(serverUrl);
            }
        });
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
            if (Build.VERSION.SDK_INT >= 31) {
                if (checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != PackageManager.PERMISSION_GRANTED) {
                    needed.add("android.permission.BLUETOOTH_CONNECT");
                }
            }
            if (!needed.isEmpty()) {
                requestPermissions(needed.toArray(new String[0]), REQ_PERMISSIONS);
            }
        }
    }

    private void startHardwareScan() {
        btnScan.setEnabled(false);
        btnPush.setEnabled(false);
        tvBadgeStatus.setText("SCANNING");
        tvBadgeStatus.setTextColor(Color.parseColor("#FBBF24"));
        tvFileInfo.setText("Memindai seluruh modul hardware Radio PoC...");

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

                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        latestScanResult = res;
                        savedJsonFile = jsonF;
                        savedTxtFile = txtF;

                        btnScan.setEnabled(true);
                        btnPush.setEnabled(true);
                        tvBadgeStatus.setText("SCANNED");
                        tvBadgeStatus.setTextColor(Color.parseColor("#34D399"));
                        tvFileInfo.setText("File Siap: " + res.fileNameJson + " (" + (jsonF.length() / 1024) + " KB)");
                        tvHardwareOutput.setText(res.textReport);
                        Toast.makeText(MainActivity.this, "Scan Hardware Selesai! Siap di-Push ke Server.", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    private void startPushToServer(final String serverUrl) {
        if (latestScanResult == null || savedJsonFile == null) {
            Toast.makeText(this, "Silakan klik SCAN terlebih dahulu!", Toast.LENGTH_SHORT).show();
            return;
        }

        btnScan.setEnabled(false);
        btnPush.setEnabled(false);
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
                        btnScan.setEnabled(true);
                        btnPush.setEnabled(true);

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
                    }
                });
            }
        }).start();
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
