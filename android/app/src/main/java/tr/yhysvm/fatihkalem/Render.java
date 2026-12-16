package tr.yhysvm.fatihkalem;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;

import java.util.List;

/** Sahne çizimi: ekran, PNG ve PDF dışa aktarımı aynı kodu kullanır (render.py). */
public final class Render {
    private Render() {}

    /** Görsel yükleyici (pencere önbelleği yerine). Yüklenemezse null. */
    public interface ImageLoader {
        Bitmap load(String path);
    }

    private static Paint textPaint(TextItem item) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(Typeface.SANS_SERIF);
        p.setTextSize(item.size);
        return p;
    }

    private static float lineHeight(Paint p) {
        Paint.FontMetrics fm = p.getFontMetrics();
        return fm.descent - fm.ascent + fm.leading;
    }

    /** (genişlik, yükseklik) piksel. */
    public static float[] textSize(TextItem item) {
        Paint p = textPaint(item);
        String[] lines = item.text.split("\n", -1);
        float w = 0;
        for (String l : lines) w = Math.max(w, p.measureText(l));
        float h = lines.length * lineHeight(p);
        return new float[]{(float) Math.ceil(w), (float) Math.ceil(h)};
    }

    /** (x0, y0, x1, y1) */
    public static float[] textBbox(TextItem item) {
        float[] wh = textSize(item);
        return new float[]{item.x, item.y, item.x + wh[0], item.y + wh[1]};
    }

    public static void drawText(Canvas c, TextItem item) {
        Paint p = textPaint(item);
        p.setColor(item.color | 0xFF000000);
        float lh = lineHeight(p);
        float ascent = p.getFontMetrics().ascent;
        String[] lines = item.text.split("\n", -1);
        for (int i = 0; i < lines.length; i++) {
            c.drawText(lines[i], item.x, item.y + i * lh - ascent, p);
        }
    }

    public static void drawFill(Canvas c, FillItem item) {
        List<Pt> pts = item.points;
        if (pts.size() < 3) return;
        Path path = new Path();
        path.moveTo(pts.get(0).x, pts.get(0).y);
        for (int i = 1; i < pts.size(); i++) path.lineTo(pts.get(i).x, pts.get(i).y);
        path.close();
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor((item.color & 0xFFFFFF) | (alpha255(item.alpha) << 24));
        c.drawPath(path, p);
    }

    static int alpha255(float a) {
        return Math.max(0, Math.min(255, Math.round(a * 255f)));
    }

    /** Perde: ekranın tamamı örtülür, rect (x, y, w, h) açık kalır. */
    public static void drawCurtain(Canvas c, float[] rect, float W, float H, boolean placed) {
        Path path = new Path();
        path.setFillType(Path.FillType.EVEN_ODD);
        path.addRect(0, 0, W, H, Path.Direction.CW);
        float x = rect[0], y = rect[1], w = rect[2], h = rect[3];
        if (w > 0 && h > 0) path.addRect(x, y, x + w, y + h, Path.Direction.CW);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(placed ? 0xFFFFFFFF : 0x33000000);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(0xFF0000FF);
        p.setStrokeWidth(0.5f);
        c.drawPath(path, p);
    }

    public static void paintPicture(Canvas c, Bitmap bmp, float x, float y, float w, float h) {
        paintPicture(c, bmp, x, y, w, h, 0f, 1f);
    }

    public static void paintPicture(Canvas c, Bitmap bmp, float x, float y, float w, float h,
                                    float angle, float alpha) {
        if (bmp == null) return;
        int bw = bmp.getWidth(), bh = bmp.getHeight();
        if (bw <= 0 || bh <= 0) return;
        c.save();
        c.translate(x + w / 2f, y + h / 2f);
        c.rotate(angle);
        c.translate(-w / 2f, -h / 2f);
        c.scale(w / bw, h / bh);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        if (alpha < 1f) p.setAlpha(alpha255(alpha));
        c.drawBitmap(bmp, 0, 0, p);
        c.restore();
    }

    public static void renderScene(Canvas c, Scene scene, float W, float H, ImageLoader pictures) {
        renderScene(c, scene, W, H, pictures, null);
    }

    /**
     * Katmanlar (alttan üste): arka plan sayfası, perde, kütüphane görselleri,
     * dolgular, mürekkep, metinler. clip: (x, y, w, h) ya da null.
     * Python'daki gibi kırpma çağıranın save/restore'u içinde kalır.
     */
    public static void renderScene(Canvas c, Scene scene, float W, float H, ImageLoader pictures,
                                   float[] clip) {
        if (clip != null) c.clipRect(clip[0], clip[1], clip[0] + clip[2], clip[1] + clip[3]);
        if (!scene.backgrounds.isEmpty()) {
            Bitmap bmp = pictures.load(scene.backgrounds.get(scene.backgrounds.size() - 1));
            if (bmp != null) paintPicture(c, bmp, 0, 0, W, H);
        }
        if (scene.hasCurtain()) drawCurtain(c, scene.curtain(), W, H, true);
        for (LibraryItem item : scene.library) {
            paintPicture(c, pictures.load(item.path), item.x, item.y, item.width, item.height,
                    item.angle, 1f);
        }
        for (FillItem f : scene.fills) drawFill(c, f);
        Ink.renderStrokes(c, scene.strokes, clip);
        for (TextItem t : scene.texts) drawText(c, t);
    }
}
