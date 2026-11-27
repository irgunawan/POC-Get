package id.web.irgun.pocget;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.UriMatcher;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Provider sederhana untuk memberi installer akses ke APK hasil unduhan OTA.
 * Framework-only: tidak memakai android.support FileProvider.
 */
public class ApkProvider extends ContentProvider {

    public static final String AUTHORITY = "id.web.irgun.pocget.apk";
    private static final int APK_FILE = 1;
    private static final UriMatcher MATCHER = new UriMatcher(UriMatcher.NO_MATCH);

    static {
        MATCHER.addURI(AUTHORITY, "*", APK_FILE);
    }

    public static Uri contentUri(String fileName) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(fileName)
                .build();
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (MATCHER.match(uri) != APK_FILE) {
            throw new FileNotFoundException("Unknown URI: " + uri);
        }
        String name = uri.getLastPathSegment();
        if (name == null || !name.equals(OtaUpdater.FILE_NAME)) {
            throw new FileNotFoundException("Unknown APK: " + name);
        }
        File file = OtaUpdater.downloadedFile(getContext());
        if (!file.exists()) {
            throw new FileNotFoundException("APK belum terunduh: " + file.getAbsolutePath());
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        return 0;
    }
}
