package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Mürekkep modeli: çizgilerin çizimi (ink.py).
 *
 * Orijinal WPF InkCanvas davranışı örnek alınmıştır:
 *  - Keçeli kalem: yuvarlak uç, genişlik = yükseklik.
 *  - Dolma kalem: elips uç, 45 derece döndürülmüş (kaligrafi).
 *  - Fosforlu kalem: dikdörtgen uç, yarı saydam, diğer mürekkebin altında
 *    çizilir ve üst üste binince koyulaşmaz.
 * Geometri kısmı (densify, tipPolygon, convexHull...) android.graphics
 * kullanmaz; birim testlerinde çalışır.
 */
public final class Ink {
    private Ink() {}

    public static final String TIP_ELLIPSE = "ellipse";
    public static final String TIP_RECT = "rect";

    // Yeni çizgilerde noktalar arası en büyük mesafe (px).
    public static final float MAX_POINT_SPACING = 2.0f;

    // ------------------------------------------------------------ geometri --

    public static Pt[] tipPolygon(String tip, float width, float height, float rotation) {
        double w2 = width / 2.0, h2 = height / 2.0;
        double[] xs, ys;
        if (TIP_RECT.equals(tip)) {
            xs = new double[]{-w2, w2, w2, -w2};
            ys = new double[]{-h2, -h2, h2, h2};
        } else {
            int n = 20;
            xs = new double[n];
            ys = new double[n];
            for (int i = 0; i < n; i++) {
                xs[i] = w2 * Math.cos(2 * Math.PI * i / n);
                ys[i] = h2 * Math.sin(2 * Math.PI * i / n);
            }
        }
        Pt[] out = new Pt[xs.length];
        if (rotation != 0f) {
            double a = Math.toRadians(rotation);
            double ca = Math.cos(a), sa = Math.sin(a);
            for (int i = 0; i < xs.length; i++) {
                out[i] = new Pt(xs[i] * ca - ys[i] * sa, xs[i] * sa + ys[i] * ca);
            }
        } else {
            for (int i = 0; i < xs.length; i++) out[i] = new Pt(xs[i], ys[i]);
        }
        return out;
    }

    /** WPF: basınç 0.5 iken nominal kalınlık. Fare her zaman 0.5 verir. */
    public static float pressureFactor(float p) {
        return Math.max(0.35f, Math.min(1.6f, p / 0.5f));
    }

    public static List<Pt> densify(List<Pt> points) {
        return densify(points, MAX_POINT_SPACING);
    }

    /** İki nokta arası `spacing`'den uzunsa araya nokta ekler. */
    public static List<Pt> densify(List<Pt> points, float spacing) {
        int size = points.size();
        if (size < 2) return new ArrayList<Pt>(points);
        ArrayList<Pt> out = new ArrayList<Pt>(size * 2);
        out.add(points.get(0));
        for (int k = 1; k < size; k++) {
            Pt q = points.get(k);
            Pt p = out.get(out.size() - 1);
            double d = Math.hypot(q.x - p.x, q.y - p.y);
            if (d > spacing) {
                int n = (int) Math.floor(d / spacing);
                for (int i = 1; i <= n; i++) {
                    double t = (double) i / (n + 1);
                    out.add(new Pt(p.x + (q.x - p.x) * t, p.y + (q.y - p.y) * t,
                            p.p + (q.p - p.p) * t));
                }
            }
            out.add(q);
        }
        return out;
    }

    private static final Comparator<float[]> XY_ORDER = new Comparator<float[]>() {
        @Override
        public int compare(float[] a, float[] b) {
            int c = Float.compare(a[0], b[0]);
            return c != 0 ? c : Float.compare(a[1], b[1]);
        }
    };

    private static double cross(float[] o, float[] a, float[] b) {
        return (double) (a[0] - o[0]) * (b[1] - o[1]) - (double) (a[1] - o[1]) * (b[0] - o[0]);
    }

    /** Dışbükey zarf (monotone chain), saat yönü tersine (y aşağı ise görsel olarak saat yönü). */
    static float[][] convexHull(float[][] in) {
        float[][] pts = in.clone();
        Arrays.sort(pts, XY_ORDER);
        // tekrarları at (Python: sorted(set(pts)))
        int m = 0;
        for (int i = 0; i < pts.length; i++) {
            if (m == 0 || pts[i][0] != pts[m - 1][0] || pts[i][1] != pts[m - 1][1]) pts[m++] = pts[i];
        }
        if (m <= 2) return Arrays.copyOf(pts, m);
        float[][] hull = new float[2 * m][];
        int k = 0;
        for (int i = 0; i < m; i++) {
            while (k >= 2 && cross(hull[k - 2], hull[k - 1], pts[i]) <= 0) k--;
            hull[k++] = pts[i];
        }
        int lower = k + 1;
        for (int i = m - 2; i >= 0; i--) {
            while (k >= lower && cross(hull[k - 2], hull[k - 1], pts[i]) <= 0) k--;
            hull[k++] = pts[i];
        }
        return Arrays.copyOf(hull, k - 1);
    }

    static boolean isRound(Stroke s) {
        return TIP_ELLIPSE.equals(s.tip) && Math.abs(s.width - s.height) < 0.01f;
    }

    static boolean uniformPressure(List<Pt> pts, int from) {
        float first = pts.get(from).p;
        for (int i = from, n = pts.size(); i < n; i++) {
            if (Math.abs(pts.get(i).p - first) >= 0.02f) return false;
        }
        return true;
    }

    /** İki kutunun birleşimi; a null olabilir. (x0, y0, x1, y1) */
    public static float[] union(float[] a, float[] b) {
        if (a == null) return b;
        if (b == null) return a;
        return new float[]{Math.min(a[0], b[0]), Math.min(a[1], b[1]),
                Math.max(a[2], b[2]), Math.max(a[3], b[3])};
    }

    /** Hızlı silgi hareketinde boşluk kalmaması için ara noktalar. p0 null olabilir. */
    public static List<Pt> interpolateCenters(Pt p0, Pt p1) {
        return interpolateCenters(p0, p1, 4.0f);
    }

    public static List<Pt> interpolateCenters(Pt p0, Pt p1, float step) {
        ArrayList<Pt> out = new ArrayList<Pt>();
        if (p0 == null) {
            out.add(p1);
            return out;
        }
        double d = Math.hypot(p1.x - p0.x, p1.y - p0.y);
        int n = Math.max(1, (int) Math.floor(d / step));
        for (int i = 1; i <= n; i++) {
            out.add(new Pt(p0.x + (p1.x - p0.x) * (double) i / n,
                    p0.y + (p1.y - p0.y) * (double) i / n));
        }
        return out;
    }

    // --------------------------------------------------------------- çizim --

    /** Kalemin opak çizimi için hazır Paint (renk çizgiden). */
    public static Paint newPaint() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    }

    public static void drawSegments(Canvas c, Stroke stroke, int startIndex) {
        Paint p = newPaint();
        p.setColor(stroke.color | 0xFF000000);
        drawSegments(c, stroke, startIndex, p);
    }

    /**
     * Çizginin `startIndex`'ten itibaren olan kısmını opak olarak çizer.
     * Renk/saydamlık çağıranın verdiği paint'tedir (stil, kalınlık burada ayarlanır).
     * Canlı çizimde yalnızca yeni eklenen parçalar için çağrılır.
     */
    public static void drawSegments(Canvas c, Stroke stroke, int startIndex, Paint paint) {
        List<Pt> pts = stroke.points;
        int n = pts.size();
        if (n == 0) return;
        int i0 = Math.max(0, Math.min(startIndex - 1, n - 1));
        int count = n - i0;
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);

        if (isRound(stroke)) {
            Pt s0 = pts.get(i0);
            if (uniformPressure(pts, i0)) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(0.5f, stroke.width * pressureFactor(s0.p)));
                Path path = new Path();
                path.moveTo(s0.x, s0.y);
                if (count == 1) path.lineTo(s0.x + 0.01f, s0.y);
                for (int i = i0 + 1; i < n; i++) {
                    Pt q = pts.get(i);
                    path.lineTo(q.x, q.y);
                }
                c.drawPath(path, paint);
                return;
            }
            if (count == 1) {
                float r = stroke.width * pressureFactor(s0.p) / 2f;
                paint.setStyle(Paint.Style.FILL);
                c.drawCircle(s0.x, s0.y, Math.max(0.25f, r), paint);
                return;
            }
            paint.setStyle(Paint.Style.STROKE);
            for (int i = i0; i < n - 1; i++) {
                Pt a = pts.get(i), b = pts.get(i + 1);
                paint.setStrokeWidth(Math.max(0.5f, stroke.width * pressureFactor((a.p + b.p) / 2f)));
                c.drawLine(a.x, a.y, b.x, b.y, paint);
            }
            return;
        }

        // Elips/dikdörtgen uç.
        Pt[] poly = stroke.tipPolygon();
        if (count == 1) {
            Pt s0 = pts.get(i0);
            float f = pressureFactor(s0.p);
            Path path = new Path();
            path.moveTo(s0.x + poly[0].x * f, s0.y + poly[0].y * f);
            for (int k = 1; k < poly.length; k++) path.lineTo(s0.x + poly[k].x * f, s0.y + poly[k].y * f);
            path.close();
            paint.setStyle(Paint.Style.FILL);
            c.drawPath(path, paint);
            return;
        }

        if (TIP_ELLIPSE.equals(stroke.tip) && uniformPressure(pts, i0) && !isHardware(c)) {
            // Hızlı yol (dolma kalem, sabit basınç): dönüşüm elips uca göre
            // ayarlanıp yol birim kalınlıkta yuvarlak kalemle TEK seferde
            // çizilir. Kalem şekli dönüşümle birlikte hesaplandığından sonuç
            // elips ucun Minkowski toplamıyla aynıdır. Yol cihaz
            // koordinatlarından ters dönüşümle kullanıcı uzayına taşınır.
            float f = pressureFactor(pts.get(i0).p);
            float sx = Math.max(0.25f, stroke.width * f);
            float sy = Math.max(0.25f, stroke.height * f);
            double a = -Math.toRadians(stroke.rotation);
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            Path path = new Path();
            for (int i = i0; i < n; i++) {
                Pt q = pts.get(i);
                float ux = (q.x * ca - q.y * sa) / sx;
                float uy = (q.x * sa + q.y * ca) / sy;
                if (i == i0) path.moveTo(ux, uy);
                else path.lineTo(ux, uy);
            }
            c.save();
            if (stroke.rotation != 0f) c.rotate(stroke.rotation);
            c.scale(sx, sy);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f);
            c.drawPath(path, paint);
            c.restore();
            return;
        }

        // Genel yol: her parça için ucun iki ucundaki kopyalarının dışbükey
        // zarfı (Minkowski toplamı). Zarflar aynı yönde olduğundan hepsi tek
        // yola eklenip WINDING kuralıyla tek seferde birleşik doldurulur.
        Path path = new Path();
        path.setFillType(Path.FillType.WINDING);
        int np = poly.length;
        float[][] buf = new float[2 * np][];
        for (int k = 0; k < 2 * np; k++) buf[k] = new float[2];
        for (int i = i0; i < n - 1; i++) {
            Pt a = pts.get(i), b = pts.get(i + 1);
            float fa = pressureFactor(a.p), fb = pressureFactor(b.p);
            for (int k = 0; k < np; k++) {
                buf[k][0] = a.x + poly[k].x * fa;
                buf[k][1] = a.y + poly[k].y * fa;
                buf[np + k][0] = b.x + poly[k].x * fb;
                buf[np + k][1] = b.y + poly[k].y * fb;
            }
            float[][] hull = convexHull(buf);
            if (hull.length < 3) continue;
            path.moveTo(hull[0][0], hull[0][1]);
            for (int k = 1; k < hull.length; k++) path.lineTo(hull[k][0], hull[k][1]);
            path.close();
        }
        paint.setStyle(Paint.Style.FILL);
        c.drawPath(path, paint);
    }

    /*
     * Donanım hızlandırmalı tuvalde (HWUI) birim kalınlıklı yolun büyük
     * ölçekle çizimi bulanık olabildiğinden orada zarf yolu kullanılır.
     */
    private static boolean isHardware(Canvas c) {
        return Build.VERSION.SDK_INT >= 11 && c.isHardwareAccelerated();
    }

    public static void renderStroke(Canvas c, Stroke stroke) {
        renderStroke(c, stroke, newPaint());
    }

    @SuppressWarnings("deprecation")
    public static void renderStroke(Canvas c, Stroke stroke, Paint paint) {
        paint.setColor(stroke.color | 0xFF000000);
        if (stroke.highlighter) {
            // push_group + paint_with_alpha(0.5): kendi üstüne binince koyulaşmaz
            float[] bb = stroke.bbox();
            RectF r = new RectF(bb[0], bb[1], bb[2], bb[3]);
            if (Build.VERSION.SDK_INT >= 21) c.saveLayerAlpha(r, 128);
            else c.saveLayerAlpha(r, 128, Canvas.ALL_SAVE_FLAG);
            drawSegments(c, stroke, 0, paint);
            c.restore();
        } else {
            drawSegments(c, stroke, 0, paint);
        }
    }

    public static void renderStrokes(Canvas c, List<Stroke> strokes) {
        renderStrokes(c, strokes, null);
    }

    /** Fosforlu kalemler alta, diğerleri üste çizilir (WPF gibi). clip: (x, y, w, h) ya da null. */
    public static void renderStrokes(Canvas c, List<Stroke> strokes, float[] clip) {
        Paint paint = newPaint();
        for (int i = 0, n = strokes.size(); i < n; i++) {
            Stroke s = strokes.get(i);
            if (s.highlighter && visible(s, clip)) renderStroke(c, s, paint);
        }
        for (int i = 0, n = strokes.size(); i < n; i++) {
            Stroke s = strokes.get(i);
            if (!s.highlighter && visible(s, clip)) renderStroke(c, s, paint);
        }
    }

    static boolean visible(Stroke s, float[] clip) {
        if (clip == null) return true;
        float[] b = s.bbox();
        float cx = clip[0], cy = clip[1], cw = clip[2], ch = clip[3];
        return !(b[2] < cx || b[3] < cy || b[0] > cx + cw || b[1] > cy + ch);
    }
}
