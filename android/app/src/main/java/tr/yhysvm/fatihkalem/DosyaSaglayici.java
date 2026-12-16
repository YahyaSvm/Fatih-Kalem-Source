package tr.yhysvm.fatihkalem;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Locale;

/**
 * Dışa aktarılan dosyaları (PNG, PDF, .fkalem) başka uygulamalara salt okunur
 * veren küçük sağlayıcı (AndroidX FileProvider yerine). API 24+ file:// adresleri
 * yasak olduğundan content://tr.yhysvm.fatihkalem.dosyalar/<göreli yol> kullanılır.
 * Yalnızca dışa aktarma kökü (getExternalFilesDir(null)) altındaki dosyalar verilir.
 */
public final class DosyaSaglayici extends ContentProvider {
    public static final String AUTHORITY = "tr.yhysvm.fatihkalem.dosyalar";

    /** Lesson.init ile aynı kök. */
    static File root(Context ctx) {
        File ext = null;
        try {
            ext = ctx.getExternalFilesDir(null);
        } catch (RuntimeException ignored) {
        }
        return ext != null ? ext : ctx.getFilesDir();
    }

    public static Uri uriFor(Context ctx, File f) {
        String rootPath;
        String path;
        try {
            rootPath = root(ctx).getCanonicalPath();
            path = f.getCanonicalPath();
        } catch (IOException e) {
            throw new IllegalArgumentException(e);
        }
        if (!path.startsWith(rootPath + File.separator)) {
            throw new IllegalArgumentException("Dışa aktarma klasöründe değil: " + f);
        }
        Uri.Builder b = new Uri.Builder().scheme("content").authority(AUTHORITY);
        for (String part : path.substring(rootPath.length() + 1).split("/")) {
            if (!part.isEmpty()) b.appendPath(part);
        }
        return b.build();
    }

    private File fileFor(Uri uri) throws FileNotFoundException {
        Context ctx = getContext();
        if (ctx == null) throw new FileNotFoundException("bağlam yok");
        try {
            File root = root(ctx).getCanonicalFile();
            File f = root;
            for (String part : uri.getPathSegments()) f = new File(f, part);
            f = f.getCanonicalFile();
            if (!f.getPath().startsWith(root.getPath() + File.separator) || !f.isFile()) {
                throw new FileNotFoundException(uri.toString());
            }
            return f;
        } catch (IOException e) {
            throw new FileNotFoundException(uri.toString());
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
                        String sortOrder) {
        File f;
        try {
            f = fileFor(uri);
        } catch (FileNotFoundException e) {
            return null;
        }
        if (projection == null) {
            projection = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        }
        String[] cols = new String[projection.length];
        Object[] vals = new Object[projection.length];
        int n = 0;
        for (String col : projection) {
            if (OpenableColumns.DISPLAY_NAME.equals(col)) {
                cols[n] = col;
                vals[n++] = f.getName();
            } else if (OpenableColumns.SIZE.equals(col)) {
                cols[n] = col;
                vals[n++] = f.length();
            }
        }
        String[] c2 = new String[n];
        Object[] v2 = new Object[n];
        System.arraycopy(cols, 0, c2, 0, n);
        System.arraycopy(vals, 0, v2, 0, n);
        MatrixCursor cursor = new MatrixCursor(c2, 1);
        cursor.addRow(v2);
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null) return "application/octet-stream";
        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return mime != null ? mime : "application/octet-stream";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && !mode.equals("r")) throw new SecurityException("salt okunur");
        return ParcelFileDescriptor.open(fileFor(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("salt okunur");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("salt okunur");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("salt okunur");
    }
}
