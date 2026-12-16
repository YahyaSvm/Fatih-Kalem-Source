package tr.yhysvm.fatihkalem;

import java.util.ArrayList;
import java.util.List;

/**
 * Mürekkep çizgisi. Sahneye girdikten sonra değiştirilemez kabul edilir;
 * yalnızca canlı (çizilmekte olan) çizgiye addPoints ile nokta eklenir.
 */
public final class Stroke {
    public final List<Pt> points;     // (x, y, basınç 0..1)
    public final int color;           // ARGB
    public final float width;
    public final float height;
    public final String tip;          // Ink.TIP_ELLIPSE / Ink.TIP_RECT
    public final float rotation;      // derece
    public final boolean highlighter;

    private float[] bbox;
    private Pt[] polyCache;

    public Stroke(List<Pt> points, int color, float width, float height) {
        this(points, color, width, height, Ink.TIP_ELLIPSE, 0f, false);
    }

    public Stroke(List<Pt> points, int color, float width, float height, String tip) {
        this(points, color, width, height, tip, 0f, false);
    }

    public Stroke(List<Pt> points, int color, float width, float height, String tip,
                  float rotation, boolean highlighter) {
        this.points = points instanceof ArrayList ? points : new ArrayList<Pt>(points);
        this.color = color;
        this.width = width;
        this.height = height;
        this.tip = tip;
        this.rotation = rotation;
        this.highlighter = highlighter;
    }

    /** Kalem özellikleriyle (Styles.penAttributes) yeni çizgi. */
    public Stroke(List<Pt> points, int color, Styles.PenAttrs a) {
        this(points, color, a.width, a.height, a.tip, a.rotation, a.highlighter);
    }

    public Stroke copyWithPoints(List<Pt> pts) {
        return new Stroke(pts, color, width, height, tip, rotation, highlighter);
    }

    /** Canlı çizgiye nokta ekler (Python: points.extend + _bbox = None). */
    public void addPoints(List<Pt> pts) {
        points.addAll(pts);
        bbox = null;
    }

    public void addPoint(Pt p) {
        points.add(p);
        bbox = null;
    }

    public void invalidateBbox() {
        bbox = null;
    }

    /** Ucu çevreleyen dairenin yarıçapı (basınç en fazla 2 kat). */
    public float radius() {
        return (float) (0.5 * Math.hypot(width, height));
    }

    /** (x0, y0, x1, y1); dönen diziyi değiştirmeyin. */
    public float[] bbox() {
        if (bbox == null) {
            float x0 = Float.POSITIVE_INFINITY, y0 = Float.POSITIVE_INFINITY;
            float x1 = Float.NEGATIVE_INFINITY, y1 = Float.NEGATIVE_INFINITY;
            for (int i = 0, n = points.size(); i < n; i++) {
                Pt p = points.get(i);
                if (p.x < x0) x0 = p.x;
                if (p.x > x1) x1 = p.x;
                if (p.y < y0) y0 = p.y;
                if (p.y > y1) y1 = p.y;
            }
            float r = radius() * 2f + 1f;
            bbox = new float[]{x0 - r, y0 - r, x1 + r, y1 + r};
        }
        return bbox;
    }

    /** Ucun merkez etrafındaki çokgen hali (basınç=0.5 için). */
    public Pt[] tipPolygon() {
        if (polyCache == null) {
            polyCache = Ink.tipPolygon(tip, width, height, rotation);
        }
        return polyCache;
    }
}
