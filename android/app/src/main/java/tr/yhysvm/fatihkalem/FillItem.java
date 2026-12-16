package tr.yhysvm.fatihkalem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Kapalı bir bölgenin boya kovasıyla doldurulmuş hali (değiştirilemez). */
public final class FillItem {
    public final List<Pt> points;
    public final int color;      // ARGB (opak)
    public final float alpha;

    public FillItem(List<Pt> points, int color) {
        this(points, color, 0.45f);
    }

    public FillItem(List<Pt> points, int color, float alpha) {
        this.points = Collections.unmodifiableList(new ArrayList<Pt>(points));
        this.color = color;
        this.alpha = alpha;
    }

    public FillItem moved(float dx, float dy) {
        return moved(dx, dy, 1f, null);
    }

    public FillItem moved(float dx, float dy, float scale, Pt origin) {
        List<Pt> out = new ArrayList<Pt>(points.size());
        if (origin == null) {
            for (Pt p : points) out.add(new Pt(p.x + dx, p.y + dy));
        } else {
            float ox = origin.x, oy = origin.y;
            for (Pt p : points) {
                out.add(new Pt(ox + (p.x - ox) * scale + dx, oy + (p.y - oy) * scale + dy));
            }
        }
        return new FillItem(out, color, alpha);
    }

    /** (x0, y0, x1, y1) */
    public float[] bbox() {
        float x0 = Float.POSITIVE_INFINITY, y0 = Float.POSITIVE_INFINITY;
        float x1 = Float.NEGATIVE_INFINITY, y1 = Float.NEGATIVE_INFINITY;
        for (Pt p : points) {
            x0 = Math.min(x0, p.x);
            y0 = Math.min(y0, p.y);
            x1 = Math.max(x1, p.x);
            y1 = Math.max(y1, p.y);
        }
        return new float[]{x0, y0, x1, y1};
    }
}
