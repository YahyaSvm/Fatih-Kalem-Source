package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.List;

/**
 * Ekran üstü ders araçları için ortak yardımcılar (tools.py modül düzeyi).
 *
 * Her araç bir "katman"dır (Overlay): çizilir, dokunmayı yakalayabilir,
 * taşınır, döndürülür ve (x) ile kapatılır.
 *   - Cetvel, Gönye, İletki: kenarlarına yakın başlayan kalem çizgileri o
 *     kenara yapışır (düz çizgi).
 *   - Pergel: merkez, yarıçap tutamağı ve kalem tutamağı.
 *   - Spot ışığı, Büyüteç, Sayaç / Kronometre.
 * Kenarlar float[]{ax, ay, bx, by}, kutular float[]{x0, y0, x1, y1}.
 */
public final class Tools {
    private Tools() {}

    public static final double CM = 37.8;          // 96 dpi'de 1 cm
    public static final double HANDLE = 22;        // tutamak yarıçapı (dokunmatik için büyük)
    public static final int ORANGE = Styles.rgb(0xF0 / 255.0, 0x5A / 255.0, 0x28 / 255.0);

    /** (x, y) noktasını a radyan döndürür. */
    public static double[] rot(double x, double y, double a) {
        double ca = Math.cos(a), sa = Math.sin(a);
        return new double[]{x * ca - y * sa, x * sa + y * ca};
    }

    /** 0..1 kanallardan ARGB (saydamlıklı). */
    public static int argb(double a, double r, double g, double b) {
        int al = (int) Math.max(0, Math.min(255, Math.round(a * 255.0)));
        return (Styles.rgb(r, g, b) & 0xFFFFFF) | (al << 24);
    }

    static Paint fillPaint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        return p;
    }

    static Paint strokePaint(int color, float width) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(color);
        p.setStrokeWidth(width);
        return p;
    }

    static Paint textPaint(int color, float size, boolean bold) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setTextSize(size);
        p.setTypeface(bold ? Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                : Typeface.SANS_SERIF);
        return p;
    }

    static RectF circle(double x, double y, double r) {
        return new RectF((float) (x - r), (float) (y - r), (float) (x + r), (float) (y + r));
    }

    public static void closeButton(Canvas c, double x, double y) {
        closeButton(c, x, y, 14);
    }

    public static void closeButton(Canvas c, double x, double y, double r) {
        c.drawCircle((float) x, (float) y, (float) r, fillPaint(argb(0.92, 0.85, 0.15, 0.15)));
        Paint p = strokePaint(0xFFFFFFFF, 2.5f);
        float d = (float) (r * 0.45);
        float fx = (float) x, fy = (float) y;
        c.drawLine(fx - d, fy - d, fx + d, fy + d, p);
        c.drawLine(fx + d, fy - d, fx - d, fy + d, p);
    }

    /** icon: "rotate", "pen" ya da başka (yarıçap okları). */
    public static void handle(Canvas c, double x, double y, String icon) {
        float fx = (float) x, fy = (float) y;
        c.drawCircle(fx, fy, (float) (HANDLE * 0.8), fillPaint(argb(0.95, 1, 1, 1)));
        Paint p = strokePaint(ORANGE, 2.5f);
        c.drawCircle(fx, fy, (float) (HANDLE * 0.8), p);
        if ("rotate".equals(icon)) {
            double r = HANDLE * 0.42;
            Path path = new Path();
            path.addArc(circle(x, y, r), (float) Math.toDegrees(-0.4),
                    (float) Math.toDegrees(4.2 + 0.4));
            c.drawPath(path, p);
            float ex = (float) (x + r * Math.cos(4.2)), ey = (float) (y + r * Math.sin(4.2));
            Path tip = new Path();
            tip.moveTo(ex - 5, ey - 1);
            tip.lineTo(ex, ey);
            tip.lineTo(ex + 1, ey - 6);
            c.drawPath(tip, p);
        } else if ("pen".equals(icon)) {
            c.drawLine(fx - 7, fy + 7, fx + 7, fy - 7, p);
            c.drawCircle(fx - 7, fy + 7, 2.5f, fillPaint(ORANGE));
        } else {   // yarıçap
            Path path = new Path();
            path.moveTo(fx - 8, fy);
            path.lineTo(fx + 8, fy);
            path.moveTo(fx - 4, fy - 4);
            path.lineTo(fx - 8, fy);
            path.lineTo(fx - 4, fy + 4);
            path.moveTo(fx + 4, fy - 4);
            path.lineTo(fx + 8, fy);
            path.lineTo(fx + 4, fy + 4);
            c.drawPath(path, p);
        }
    }

    /** P'nin AB doğru parçasına izdüşümü ve uzaklığı: {qx, qy, uzaklık, t}. */
    public static double[] project(double px, double py, double ax, double ay, double bx,
                                   double by) {
        double dx = bx - ax, dy = by - ay;
        double l2 = dx * dx + dy * dy;
        if (l2 == 0) l2 = 1e-9;
        double t = Math.max(0.0, Math.min(1.0, ((px - ax) * dx + (py - ay) * dy) / l2));
        double qx = ax + t * dx, qy = ay + t * dy;
        return new double[]{qx, qy, Math.hypot(px - qx, py - qy), t};
    }

    static double[] project(double px, double py, float[] e) {
        return project(px, py, e[0], e[1], e[2], e[3]);
    }

    public static float[] snapPoint(double x, double y, List<? extends Overlay> overlays) {
        return snapPoint(x, y, overlays, 28.0);
    }

    /** (x, y) bir aracın kenarına yakınsa o kenarı döndürür, yoksa null. */
    public static float[] snapPoint(double x, double y, List<? extends Overlay> overlays,
                                    double threshold) {
        double bestD = 0;
        float[] best = null;
        for (Overlay ov : overlays) {
            for (float[] edge : ov.snapEdges()) {
                double d = project(x, y, edge)[2];
                if (d <= threshold && (best == null || d < bestD)) {
                    bestD = d;
                    best = edge;
                }
            }
        }
        return best;
    }

    /** {qx, qy} */
    public static float[] projectOn(float[] edge, double x, double y) {
        double[] q = project(x, y, edge);
        return new float[]{(float) q[0], (float) q[1]};
    }

    // ----------------------------------------------------------------- ses --

    /** Gdk display.beep() karşılığı; ses yoksa sessizce geçer. */
    public static void beep() {
        beep(1, 0);
    }

    /** times kez, aralarında gapMs bekleyerek bip (sayaç bitince 3 x 400 ms). */
    public static void beep(int times, long gapMs) {
        final ToneGenerator tg;
        try {
            tg = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80);
        } catch (RuntimeException e) {
            Log.w("FatihKalem", "bip çalınamadı", e);
            return;
        }
        Looper looper = Looper.getMainLooper();
        if (looper == null) {
            tg.release();
            return;
        }
        Handler h = new Handler(looper);
        for (int i = 0; i < times; i++) {
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        tg.startTone(ToneGenerator.TONE_PROP_BEEP, 150);
                    } catch (RuntimeException e) {
                        // ses aygıtı meşgul
                    }
                }
            }, i * gapMs);
        }
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                tg.release();
            }
        }, Math.max(0, times - 1) * gapMs + 400);
    }
}
