package unleashed.android.launcher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.regex.Pattern;

/** Read-only provider exclusively for verified update APKs, never game/save/editor files. */
public final class UpdateFileProvider extends ContentProvider {
    static final String MIME = "application/vnd.android.package-archive";
    private static final Pattern NAME = Pattern.compile("verified-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.apk");

    static File directory(Context context) { return new File(context.getCacheDir(), "launcher-updates"); }

    static Uri uri(Context c, File file) {
        if (!NAME.matcher(file.getName()).matches()) throw new IllegalArgumentException("Not a verified update file");
        return new Uri.Builder().scheme("content").authority(c.getPackageName() + ".updates")
                .appendPath(file.getName()).build();
    }

    private File file(Uri uri) throws FileNotFoundException {
        Context ctx = getContext();
        String name = uri.getLastPathSegment();
        if (ctx == null || !"content".equals(uri.getScheme())
                || !(ctx.getPackageName() + ".updates").equals(uri.getAuthority())
                || uri.getQuery() != null || uri.getFragment() != null || uri.getPathSegments().size() != 1
                || name == null || !NAME.matcher(name).matches()) throw new FileNotFoundException("Invalid update URI");
        try {
            File dir = directory(ctx).getCanonicalFile();
            // Do not follow a redirected root or a symlinked file outside the scoped cache directory.
            if (!dir.equals(new File(ctx.getCacheDir().getCanonicalFile(), "launcher-updates")))
                throw new FileNotFoundException("Invalid update cache");
            File f = new File(dir, name);
            if (!f.equals(f.getCanonicalFile()) || !f.isFile()) throw new FileNotFoundException("Update unavailable");
            return f;
        } catch (IOException e) {
            throw new FileNotFoundException("Update unavailable");
        }
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new SecurityException("Read-only provider");
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        File f;
        try { f = file(uri); }
        catch (FileNotFoundException e) { return null; }
        String[] columns = projection == null
                ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        MatrixCursor cursor = new MatrixCursor(columns);
        Object[] values = new Object[columns.length];
        for (int i = 0; i < columns.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) values[i] = "launcher-update.apk";
            else if (OpenableColumns.SIZE.equals(columns[i])) values[i] = f.length();
        }
        cursor.addRow(values);
        return cursor;
    }

    @Override public String getType(Uri uri) {
        try { file(uri); return MIME; }
        catch (FileNotFoundException e) { return null; }
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
