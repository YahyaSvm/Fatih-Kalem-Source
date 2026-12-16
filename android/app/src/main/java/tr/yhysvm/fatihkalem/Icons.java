package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;

/**
 * Araçlar menüsünün simgeleri (icons.py). Görsel simgeler (images/arac-*.png)
 * kullanılır; görsel yoksa basit bir daire çizilir.
 * TODO: icons.py'deki vektör çizimlerin (_draw) tamamı taşınmadı; tüm araçların
 * görseli olduğundan şu an kullanılmıyor.
 */
public final class Icons {
    private Icons() {}

    static final int DARK = Styles.rgb(0.22, 0.24, 0.28);

    static String imageName(String name) {
        return "arac-" + name.replace(":", "-");
    }

    /** Önce görsel simgeyi dener; yoksa vektör (yedek) çizer. */
    public static void drawIcon(Canvas c, String name, float cx, float cy, float size) {
        String img = imageName(name);
        if (Res.hasImage(img)) {
            float s = size * 1.18f;      // görsellerde kenar boşluğu var
            Res.paint(c, img, cx - s / 2f, cy - s / 2f, 1f, s, s);
            return;
        }
        c.save();
        c.translate(cx, cy);
        float k = size / 34f;
        c.scale(k, k);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(DARK);
        p.setStrokeWidth(2);
        c.drawCircle(0, 0, 10, p);
        c.restore();
    }

    /** Ana menüdeki 42x42 düğme alanına simge çizer. */
    @SuppressWarnings("deprecation")
    public static void drawButton(Canvas c, String name, float x, float y, float size, float alpha) {
        int count = c.save();
        if (alpha < 1f) {
            int a = Math.round(alpha * 255);
            if (Build.VERSION.SDK_INT >= 21) c.saveLayerAlpha(x, y, x + size, y + size, a);
            else c.saveLayerAlpha(x, y, x + size, y + size, a, Canvas.ALL_SAVE_FLAG);
        }
        drawIcon(c, name, x + size / 2f, y + size / 2f, size * 0.85f);
        c.restoreToCount(count);
    }
}
