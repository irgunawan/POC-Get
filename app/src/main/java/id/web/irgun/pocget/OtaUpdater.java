package id.web.irgun.pocget;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pemeriksa OTA ringan untuk POC-Get.
 * Membaca katalog publik https://ota.irgun.web.id/check.php tanpa dependency eksternal.
 */
public final class OtaUpdater {

    public static final String PACKAGE_NAME = "id.web.irgun.pocget";
    public static final String CHECK_URL = "https://ota.irgun.web.id/check.php?pkg=" + PACKAGE_NAME;
    public static final String FILE_NAME = "POC-Get-update.apk";

    private OtaUpdater() {
    }

    public static final class UpdateInfo {
        public int version;
        public String versionName;
        public String url;
        public String sha256;
        public boolean available;
    }

    public static UpdateInfo check(int installedVersion) {
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(CHECK_URL + "&t=" + System.currentTimeMillis()).openConnection();
            con.setRequestMethod("GET");
            con.setConnectTimeout(10000);
            con.setReadTimeout(10000);
            con.setUseCaches(false);
            con.setInstanceFollowRedirects(true);

            if (con.getResponseCode() != 200) {
                return null;
            }

            StringBuilder sb = new StringBuilder();
            BufferedReader reader = new BufferedReader(new InputStreamReader(con.getInputStream(), "UTF-8"));
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();
            String json = sb.toString();

            int start = json.indexOf("\"" + PACKAGE_NAME + "\":{");
            if (start < 0) {
                return null;
            }
            int end = json.indexOf('}', start);
            if (end < 0) {
                return null;
            }
            String obj = json.substring(start, end + 1);

            UpdateInfo info = new UpdateInfo();
            info.version = intValue(obj, "\"version\":(\\d+)");
            info.versionName = stringValue(obj, "\"version_name\":\"([^\"]+)\"");
            info.url = stringValue(obj, "\"url\":\"([^\"]+)\"");
            info.sha256 = stringValue(obj, "\"sha256\":\"([^\"]+)\"");
            info.available = info.version > installedVersion && info.url != null && !info.url.isEmpty();
            return info;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (con != null) {
                con.disconnect();
            }
        }
    }

    private static int intValue(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {
            }
        }
        return -1;
    }

    private static String stringValue(String text, String regex) {
        Matcher m = Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    public static long enqueue(Context ctx, UpdateInfo info) {
        File old = downloadedFile(ctx);
        if (old.exists()) {
            old.delete();
        }

        DownloadManager dm = (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null || info == null || info.url == null) {
            return -1L;
        }

        DownloadManager.Request req = new DownloadManager.Request(Uri.parse(info.url));
        req.setTitle("POC-Get Update " + info.versionName);
        req.setDescription("Mengunduh versi terbaru dari OTA irgun.web.id");
        req.setMimeType("application/vnd.android.package-archive");
        req.setDestinationInExternalFilesDir(ctx, Environment.DIRECTORY_DOWNLOADS, FILE_NAME);
        req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        req.setAllowedOverRoaming(true);
        return dm.enqueue(req);
    }

    public static java.io.File downloadedFile(Context ctx) {
        return new java.io.File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), FILE_NAME);
    }
}
