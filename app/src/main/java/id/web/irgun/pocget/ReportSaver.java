package id.web.irgun.pocget;

import android.Manifest;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * Menyalin laporan ke folder Download/POC-Get yang terlihat di file manager.
 * - Android 10+ (SDK 29+): MediaStore.Downloads, tanpa izin storage.
 * - Android 5-9 (SDK <=28): tulis langsung ke direktori Download publik,
 *   memerlukan WRITE_EXTERNAL_STORAGE yang diminta saat aplikasi start.
 */
public final class ReportSaver {

    public static final String SUBFOLDER = "POC-Get";

    private ReportSaver() {
    }

    /** Returns a human-readable location, or null if it could not be saved. */
    public static String saveToDownloads(Context ctx, File source, String displayName) {
        if (source == null || !source.exists()) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= 29) {
            return saveViaMediaStore(ctx, source, displayName);
        }
        return saveLegacy(ctx, source, displayName);
    }

    /** Menyimpan teks hasil push ke Download/POC-Get agar bisa dilaporkan. */
    public static String saveText(Context ctx, String name, String content) {
        try {
            File dir = new File(ctx.getExternalFilesDir(null), "push");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            File file = new File(dir, name);
            FileOutputStream out = new FileOutputStream(file);
            out.write(content.getBytes("UTF-8"));
            out.flush();
            out.close();
            return saveToDownloads(ctx, file, name);
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Menulis stack trace ke internal dan Download/POC-Get agar bisa dikirim pengguna. */
    public static String saveCrash(Context ctx, Throwable error) {
        try {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            error.printStackTrace(pw);
            pw.flush();

            File dir = new File(ctx.getExternalFilesDir(null), "crash");
            if (!dir.exists()) {
                dir.mkdirs();
            }
            File file = new File(dir, "POC-Get-crash-"
                    + System.currentTimeMillis() + ".txt");
            FileOutputStream out = new FileOutputStream(file);
            out.write(sw.toString().getBytes("UTF-8"));
            out.flush();
            out.close();
            return saveToDownloads(ctx, file, file.getName());
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String saveViaMediaStore(Context ctx, File source, String displayName) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Downloads.DISPLAY_NAME, displayName);
        values.put(MediaStore.Downloads.MIME_TYPE,
                displayName.toLowerCase().endsWith(".json") ? "application/json" : "text/plain");
        values.put(MediaStore.Downloads.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/" + SUBFOLDER);

        Uri uri = null;
        try {
            uri = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                return null;
            }
            OutputStream out = ctx.getContentResolver().openOutputStream(uri);
            if (out == null) {
                return null;
            }
            copy(source, out);
            return "Download/" + SUBFOLDER + "/" + displayName;
        } catch (Exception e) {
            if (uri != null) {
                try {
                    ctx.getContentResolver().delete(uri, null, null);
                } catch (Exception ignored) {
                }
            }
            return null;
        }
    }

    private static String saveLegacy(Context ctx, File source, String displayName) {
        // checkSelfPermission() hanya ada sejak API 23; ZL10 memakai Android 5.1 (API 22).
        boolean granted = ctx.getPackageManager().checkPermission(
                Manifest.permission.WRITE_EXTERNAL_STORAGE, ctx.getPackageName())
                == PackageManager.PERMISSION_GRANTED;
        if (!granted) {
            return "IZIN_STORAGE";
        }
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), SUBFOLDER);
            if (!dir.exists() && !dir.mkdirs()) {
                return null;
            }
            File target = new File(dir, displayName);
            FileOutputStream out = new FileOutputStream(target);
            copy(source, out);
            return target.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    private static void copy(File source, OutputStream out) throws Exception {
        InputStream in = new FileInputStream(source);
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            out.flush();
        } finally {
            try {
                in.close();
            } catch (Exception ignored) {
            }
            try {
                out.close();
            } catch (Exception ignored) {
            }
        }
    }
}
