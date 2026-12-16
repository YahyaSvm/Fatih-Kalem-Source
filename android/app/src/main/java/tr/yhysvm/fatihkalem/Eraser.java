package tr.yhysvm.fatihkalem;

import java.util.ArrayList;
import java.util.List;

/**
 * Döndürülmüş dikdörtgen silgi (orijinalde açı 170 derece). Çizgilerin
 * yalnızca değdiği kısmını siler (InkCanvasEditingMode.EraseByPoint).
 */
public final class Eraser {
    public final float width;
    public final float height;
    public final double angle;    // radyan
    private final double ca, sa;

    /** erase() sonucu: (yeni_liste, değişti_mi, kirli_bölge). */
    public static final class Result {
        public final List<Stroke> strokes;
        public final boolean changed;
        public final float[] dirty;   // (x0, y0, x1, y1) ya da null

        Result(List<Stroke> strokes, boolean changed, float[] dirty) {
            this.strokes = strokes;
            this.changed = changed;
            this.dirty = dirty;
        }
    }

    public Eraser(float width, float height) {
        this(width, height, 170f);
    }

    public Eraser(float width, float height, float angleDeg) {
        this.width = width;
        this.height = height;
        this.angle = Math.toRadians(angleDeg);
        this.ca = Math.cos(angle);
        this.sa = Math.sin(angle);
    }

    public List<Pt> outline(float cx, float cy) {
        double w2 = width / 2.0, h2 = height / 2.0;
        double[][] c = {{-w2, -h2}, {w2, -h2}, {w2, h2}, {-w2, h2}};
        List<Pt> pts = new ArrayList<Pt>(4);
        for (double[] q : c) {
            pts.add(new Pt(cx + q[0] * ca - q[1] * sa, cy + q[0] * sa + q[1] * ca));
        }
        return pts;
    }

    public boolean contains(float cx, float cy, float x, float y) {
        return contains(cx, cy, x, y, 0f);
    }

    public boolean contains(float cx, float cy, float x, float y, float margin) {
        double dx = x - cx, dy = y - cy;
        // Ters döndürüp eksen hizalı dikdörtgende test et.
        double lx = dx * ca + dy * sa;
        double ly = -dx * sa + dy * ca;
        return Math.abs(lx) <= width / 2.0 + margin && Math.abs(ly) <= height / 2.0 + margin;
    }

    public float reach() {
        return (float) (0.5 * Math.hypot(width, height));
    }

    /** Silgiyi `centers` boyunca geçirir. */
    public Result erase(List<Stroke> strokes, List<Pt> centers) {
        float reach = reach();
        float ex0 = Float.POSITIVE_INFINITY, ey0 = Float.POSITIVE_INFINITY;
        float ex1 = Float.NEGATIVE_INFINITY, ey1 = Float.NEGATIVE_INFINITY;
        for (Pt c : centers) {
            ex0 = Math.min(ex0, c.x);
            ey0 = Math.min(ey0, c.y);
            ex1 = Math.max(ex1, c.x);
            ey1 = Math.max(ey1, c.y);
        }
        ex0 -= reach;
        ey0 -= reach;
        ex1 += reach;
        ey1 += reach;

        List<Stroke> out = new ArrayList<Stroke>(strokes.size() + 4);
        boolean changed = false;
        float[] dirty = null;
        int nc = centers.size();
        float[] nearX = new float[nc], nearY = new float[nc];
        for (Stroke s : strokes) {
            float[] bb = s.bbox();
            float x0 = bb[0], y0 = bb[1], x1 = bb[2], y1 = bb[3];
            if (x1 < ex0 || y1 < ey0 || x0 > ex1 || y0 > ey1) {
                out.add(s);
                continue;
            }
            float margin = Math.min(s.width, s.height) / 2f;
            float r = reach + margin;
            // Yalnızca bu çizginin yakınından geçen silgi merkezleri.
            int nn = 0;
            float nx0 = Float.POSITIVE_INFINITY, ny0 = Float.POSITIVE_INFINITY;
            float nx1 = Float.NEGATIVE_INFINITY, ny1 = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < nc; i++) {
                Pt c = centers.get(i);
                if (x0 - r <= c.x && c.x <= x1 + r && y0 - r <= c.y && c.y <= y1 + r) {
                    nearX[nn] = c.x;
                    nearY[nn] = c.y;
                    nn++;
                    nx0 = Math.min(nx0, c.x);
                    nx1 = Math.max(nx1, c.x);
                    ny0 = Math.min(ny0, c.y);
                    ny1 = Math.max(ny1, c.y);
                }
            }
            if (nn == 0) {
                out.add(s);
                continue;
            }
            nx0 -= r;
            nx1 += r;
            ny0 -= r;
            ny1 += r;
            List<Pt> pts = s.points;
            int np = pts.size();
            boolean[] keep = new boolean[np];
            boolean all = true;
            for (int k = 0; k < np; k++) {
                Pt p = pts.get(k);
                float px = p.x, py = p.y;
                boolean hit = false;
                if (nx0 <= px && px <= nx1 && ny0 <= py && py <= ny1) {   // hızlı eleme
                    for (int i = 0; i < nn; i++) {
                        float cx = nearX[i], cy = nearY[i];
                        if (Math.abs(px - cx) <= r && Math.abs(py - cy) <= r
                                && contains(cx, cy, px, py, margin)) {
                            hit = true;
                            break;
                        }
                    }
                }
                keep[k] = !hit;
                if (hit) all = false;
            }
            if (all) {
                out.add(s);
                continue;
            }
            changed = true;
            dirty = Ink.union(dirty, s.bbox());
            ArrayList<Pt> run = new ArrayList<Pt>();
            for (int k = 0; k < np; k++) {
                if (keep[k]) {
                    run.add(pts.get(k));
                } else if (!run.isEmpty()) {
                    out.add(s.copyWithPoints(run));
                    run = new ArrayList<Pt>();
                }
            }
            if (!run.isEmpty()) out.add(s.copyWithPoints(run));
        }
        return new Result(out, changed, dirty);
    }
}
