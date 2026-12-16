package tr.yhysvm.fatihkalem;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Görsellerin (orijinal programın PNG kaynakları) bulunması ve önbelleği (resources.py). */
public final class Res {
    private Res() {}

    private static final String TAG = "FatihKalem";
    private static AssetManager assets;
    private static Set<String> names;
    private static final Map<String, Bitmap> cache = new HashMap<String, Bitmap>();
    private static final Paint PAINT = new Paint(Paint.FILTER_BITMAP_FLAG);

    /** Uygulama başlarken bir kez çağrılır. */
    public static synchronized void init(Context context) {
        assets = context.getApplicationContext().getAssets();
        names = new HashSet<String>();
        try {
            String[] list = assets.list("images");
            if (list != null) {
                for (String n : list) names.add(n);
            }
        } catch (IOException e) {
            Log.w(TAG, "images listelenemedi", e);
        }
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.US);
    }

    /** Küçük harfli dosya adıyla (uzantısız) bitmap; bulunamazsa null. */
    public static synchronized Bitmap image(String name) {
        String k = key(name);
        Bitmap b = cache.get(k);
        if (b == null && assets != null) {
            InputStream in = null;
            try {
                in = assets.open("images/" + k + ".png");
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inScaled = false;
                b = BitmapFactory.decodeStream(in, null, o);
                if (b != null) cache.put(k, b);
            } catch (IOException e) {
                Log.w(TAG, "görsel yok: " + k);
            } finally {
                if (in != null) {
                    try {
                        in.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        }
        return b;
    }

    public static synchronized boolean hasImage(String name) {
        return names != null && names.contains(key(name) + ".png");
    }

    public static void paint(Canvas c, String name, float x, float y) {
        paint(c, name, x, y, 1f);
    }

    public static void paint(Canvas c, String name, float x, float y, float alpha) {
        Bitmap b = image(name);
        if (b == null) return;
        paint(c, name, x, y, alpha, b.getWidth(), b.getHeight());
    }

    /** Görseli (x, y)'ye, w x h boyutunda çizer. */
    public static void paint(Canvas c, String name, float x, float y, float alpha, float w, float h) {
        Bitmap b = image(name);
        if (b == null) return;
        synchronized (PAINT) {
            PAINT.setAlpha(alpha >= 1f ? 255 : Math.max(0, Math.round(alpha * 255f)));
            if (w == b.getWidth() && h == b.getHeight()) {
                c.drawBitmap(b, x, y, PAINT);
            } else {
                c.drawBitmap(b, null, new RectF(x, y, x + w, y + h), PAINT);
            }
        }
    }
}
