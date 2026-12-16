package tr.yhysvm.fatihkalem;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.util.Log;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Sistem dosya seçicisini açan görünmez etkinlik (kaplama servisinden
 * startActivityForResult yapılamadığı için). Seçilen içerik hedef klasöre
 * kopyalanır, dosya geri çağrıyla bildirilir (vazgeçilirse null).
 */
public final class PickActivity extends Activity {
    public interface Callback {
        void onPicked(File file);
    }

    private static final String EXTRA_MIME = "mime";
    private static final String EXTRA_DIR = "dir";
    private static Callback pending;

    /** mime: "image/*" gibi; dir: kopyanın konacağı klasör. */
    public static void pick(Context ctx, String mime, File dir, Callback cb) {
        pending = cb;
        Intent i = new Intent(ctx, PickActivity.class);
        i.putExtra(EXTRA_MIME, mime);
        i.putExtra(EXTRA_DIR, dir.getAbsolutePath());
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) return;
        Intent get = new Intent(Intent.ACTION_GET_CONTENT);
        String mime = getIntent().getStringExtra(EXTRA_MIME);
        get.setType(mime == null ? "*/*" : mime);
        get.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(get, null), 1);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, I18n.t("Dosya seçici bulunamadı"), Toast.LENGTH_LONG).show();
            finishWith(null);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        File out = null;
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            try {
                out = copy(data.getData(), new File(getIntent().getStringExtra(EXTRA_DIR)));
            } catch (Exception e) {
                Log.e(Kalem.TAG, "Dosya kopyalanamadı", e);
                Toast.makeText(this, I18n.f("Dosya açılamadı: %s", e.getMessage()),
                        Toast.LENGTH_LONG).show();
            }
        }
        finishWith(out);
    }

    private void finishWith(File f) {
        Callback cb = pending;
        pending = null;
        if (cb != null) cb.onPicked(f);
        finish();
    }

    private String displayName(Uri uri) {
        String name = null;
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME},
                    null, null, null);
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        if (name == null) name = uri.getLastPathSegment();
        if (name == null || name.isEmpty()) name = "dosya-" + System.currentTimeMillis();
        return name.replace('/', '_').replace('\\', '_');
    }

    private File copy(Uri uri, File dir) throws Exception {
        if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
            File f = new File(uri.getPath());
            if (f.isFile()) return f;
        }
        dir.mkdirs();
        String name = displayName(uri);
        File out = new File(dir, name);
        int n = 2;
        while (out.exists()) {
            int dot = name.lastIndexOf('.');
            String stem = dot > 0 ? name.substring(0, dot) : name;
            String ext = dot > 0 ? name.substring(dot) : "";
            out = new File(dir, stem + " (" + n++ + ")" + ext);
        }
        InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) throw new java.io.IOException("açılamadı");
        OutputStream os = new FileOutputStream(out);
        try {
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0) os.write(buf, 0, r);
        } finally {
            in.close();
            os.close();
        }
        return out;
    }
}
