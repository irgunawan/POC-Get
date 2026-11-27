package id.web.irgun.pocget;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * ServerPusher - Pengirim File Laporan Hardware ke Direktori Server
 * Kompatibel dengan Android 5.0 (API 21) hingga Android 12 (API 31+).
 * Mengirimkan multipart/form-data (file JSON + TXT + metadata device) ke server tujuan.
 * Dibuat oleh irgun.web.id
 */
public class ServerPusher {

    public static class PushResponse {
        public boolean success;
        public int httpCode;
        public String serverReply;
        public String targetUrl;
    }

    public static PushResponse pushReportToServer(
            String rawServerUrl,
            File jsonFile,
            File txtFile,
            HardwareScanner.ScanResult scanResult) {

        PushResponse res = new PushResponse();
        String endpoint = normalizeServerUrl(rawServerUrl);
        res.targetUrl = endpoint;

        String boundary = "----POCGetBoundary" + System.currentTimeMillis();
        String LINE_FEED = "\n";
        HttpURLConnection conn = null;

        try {
            URL url = new URL(endpoint);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setUseCaches(false);
            conn.setDoOutput(true);
            conn.setDoInput(true);
            conn.setRequestMethod("POST");
            conn.setRequestProperty("User-Agent", "POC-Get/1.0.0 (Android; irgun.web.id)");
            conn.setRequestProperty("X-POC-Creator", "irgun.web.id");
            conn.setRequestProperty("X-POC-Device-ID", scanResult.deviceId);
            conn.setRequestProperty("X-POC-Device-Model", scanResult.modelName);
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

            DataOutputStream out = new DataOutputStream(conn.getOutputStream());

            // Form Field: creator
            writeFormField(out, boundary, "creator", "irgun.web.id");
            writeFormField(out, boundary, "app_name", "POC-Get");
            writeFormField(out, boundary, "device_id", scanResult.deviceId);
            writeFormField(out, boundary, "device_model", scanResult.modelName);
            writeFormField(out, boundary, "timestamp", scanResult.timestampIso);
            writeFormField(out, boundary, "json_payload", scanResult.jsonContent);

            // File 1: JSON Hardware Report (field name: "file" & "report_json")
            if (jsonFile != null && jsonFile.exists()) {
                writeFilePart(out, boundary, "file", jsonFile, "application/json");
            }

            // File 2: TXT Hardware Summary (field name: "report_txt")
            if (txtFile != null && txtFile.exists()) {
                writeFilePart(out, boundary, "report_txt", txtFile, "text/plain");
            }

            out.writeBytes("--" + boundary + "--" + LINE_FEED);
            out.flush();
            out.close();

            res.httpCode = conn.getResponseCode();
            InputStream is = (res.httpCode >= 200 && res.httpCode < 400)
                    ? conn.getInputStream() : conn.getErrorStream();

            StringBuilder replySb = new StringBuilder();
            if (is != null) {
                BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
                String line;
                while ((line = br.readLine()) != null) {
                    replySb.append(line).append("\n");
                }
                br.close();
            }

            res.serverReply = replySb.toString().trim();
            res.success = (res.httpCode >= 200 && res.httpCode < 300);

        } catch (Exception e) {
            res.success = false;
            res.httpCode = -1;
            res.serverReply = "Koneksi Gagal: " + e.getClass().getSimpleName() + " - " + e.getMessage();
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
        return res;
    }

    private static String normalizeServerUrl(String url) {
        if (url == null) return "";
        String clean = url.trim();
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            clean = "http://" + clean;
        }
        return clean;
    }

    private static void writeFormField(DataOutputStream out, String boundary, String name, String value) throws Exception {
        String LINE_FEED = "\n";
        out.writeBytes("--" + boundary + LINE_FEED);
        out.writeBytes("Content-Disposition: form-data; name=\"" + name + "\"" + LINE_FEED);
        out.writeBytes("Content-Type: text/plain; charset=UTF-8" + LINE_FEED);
        out.writeBytes(LINE_FEED);
        out.write((value != null ? value : "").getBytes("UTF-8"));
        out.writeBytes(LINE_FEED);
    }

    private static void writeFilePart(DataOutputStream out, String boundary, String fieldName, File uploadFile, String mimeType) throws Exception {
        String LINE_FEED = "\n";
        String fileName = uploadFile.getName();
        out.writeBytes("--" + boundary + LINE_FEED);
        out.writeBytes("Content-Disposition: form-data; name=\"" + fieldName + "\"; filename=\"" + fileName + "\"" + LINE_FEED);
        out.writeBytes("Content-Type: " + mimeType + LINE_FEED);
        out.writeBytes(LINE_FEED);

        FileInputStream fis = new FileInputStream(uploadFile);
        byte[] buffer = new byte[4096];
        int bytesRead;
        while ((bytesRead = fis.read(buffer)) != -1) {
            out.write(buffer, 0, bytesRead);
        }
        fis.close();
        out.writeBytes(LINE_FEED);
    }
}
