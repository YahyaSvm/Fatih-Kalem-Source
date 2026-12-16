package tr.yhysvm.fatihkalem;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Çizgi işlemleri: yumuşatma, şekil tanıma ve kesikli / noktalı / oklu kalem (recognize.py). */
public final class Recognize {
    private Recognize() {}

    public static final String LINE = "line", ELLIPSE = "ellipse", POLYGON = "polygon";

    /**
     * Tanınan şekil. kind LINE: points = [p0, p1]; POLYGON: points = köşeler;
     * ELLIPSE: cx, cy, rx, ry.
     */
    public static final class Shape {
        public final String kind;
        public final List<Pt> points;
        public final float cx, cy, rx, ry;

        Shape(String kind, List<Pt> points) {
            this.kind = kind;
            this.points = points;
            cx = cy = rx = ry = 0f;
        }

        Shape(float cx, float cy, float rx, float ry) {
            this.kind = ELLIPSE;
            this.points = null;
            this.cx = cx;
            this.cy = cy;
            this.rx = rx;
            this.ry = ry;
        }
    }

    public static double pathLength(List<Pt> pts) {
        double s = 0;
        for (int i = 1; i < pts.size(); i++) {
            Pt a = pts.get(i - 1), b = pts.get(i);
            s += Math.hypot(b.x - a.x, b.y - a.y);
        }
        return s;
    }

    // ---------------------------------------------------------- yumuşatma --

    public static List<Pt> smooth(List<Pt> points) {
        return smooth(points, 2);
    }

    /** Chaikin köşe kesme; uçlar korunur, titrek el yazısı düzelir. */
    public static List<Pt> smooth(List<Pt> points, int passes) {
        List<Pt> pts = new ArrayList<Pt>(points);
        if (pts.size() < 4) return pts;
        // Önce seyrelt (2 px aralıklı noktalar fazla titrer)
        List<Pt> thin = new ArrayList<Pt>();
        thin.add(pts.get(0));
        for (int i = 1; i < pts.size() - 1; i++) {
            Pt p = pts.get(i), l = thin.get(thin.size() - 1);
            if (Math.hypot(p.x - l.x, p.y - l.y) >= 4.0) thin.add(p);
        }
        thin.add(pts.get(pts.size() - 1));
        pts = thin;
        for (int k = 0; k < passes; k++) {
            if (pts.size() < 3) break;
            List<Pt> out = new ArrayList<Pt>(pts.size() * 2 + 2);
            out.add(pts.get(0));
            for (int i = 0; i < pts.size() - 1; i++) {
                Pt a = pts.get(i), b = pts.get(i + 1);
                out.add(new Pt(0.75 * a.x + 0.25 * b.x, 0.75 * a.y + 0.25 * b.y, 0.75 * a.p + 0.25 * b.p));
                out.add(new Pt(0.25 * a.x + 0.75 * b.x, 0.25 * a.y + 0.75 * b.y, 0.25 * a.p + 0.75 * b.p));
            }
            out.add(pts.get(pts.size() - 1));
            pts = out;
        }
        return Ink.densify(pts);
    }

    // ------------------------------------------------------- şekil tanıma --

    static double perpDist(Pt p, Pt a, Pt b) {
        double dx = b.x - a.x, dy = b.y - a.y;
        double n = Math.hypot(dx, dy);
        if (n < 1e-9) return Math.hypot(p.x - a.x, p.y - a.y);
        return Math.abs(dy * p.x - dx * p.y + (double) b.x * a.y - (double) b.y * a.x) / n;
    }

    static List<Pt> rdp(List<Pt> pts, double eps) {
        if (pts.size() < 3) return new ArrayList<Pt>(pts);
        Pt a = pts.get(0), b = pts.get(pts.size() - 1);
        int idx = 0;
        double dmax = 0.0;
        for (int i = 1; i < pts.size() - 1; i++) {
            double d = perpDist(pts.get(i), a, b);
            if (d > dmax) {
                idx = i;
                dmax = d;
            }
        }
        if (dmax > eps) {
            List<Pt> left = rdp(pts.subList(0, idx + 1), eps);
            List<Pt> right = rdp(pts.subList(idx, pts.size()), eps);
            List<Pt> out = new ArrayList<Pt>(left.subList(0, left.size() - 1));
            out.addAll(right);
            return out;
        }
        return new ArrayList<Pt>(Arrays.asList(a, b));
    }

    static List<Pt> mergeCloseCorners(List<Pt> corners, double minDist) {
        List<Pt> out = new ArrayList<Pt>();
        for (Pt c : corners) {
            if (out.isEmpty()) {
                out.add(c);
                continue;
            }
            Pt l = out.get(out.size() - 1);
            if (Math.hypot(c.x - l.x, c.y - l.y) >= minDist) out.add(c);
        }
        if (out.size() > 2) {
            Pt f = out.get(0), l = out.get(out.size() - 1);
            if (Math.hypot(f.x - l.x, f.y - l.y) < minDist) out.remove(out.size() - 1);
        }
        return out;
    }

    static double segDist(Pt p, Pt a, Pt b) {
        double dx = b.x - a.x, dy = b.y - a.y;
        double l2 = dx * dx + dy * dy;
        if (l2 == 0) l2 = 1e-9;
        double t = Math.max(0.0, Math.min(1.0, ((p.x - a.x) * dx + (p.y - a.y) * dy) / l2));
        return Math.hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy));
    }

    /** El çizimini tanır; tanınmazsa null. */
    public static Shape recognize(List<Pt> points) {
        List<Pt> pts = new ArrayList<Pt>(points.size());
        for (Pt p : points) pts.add(new Pt(p.x, p.y));
        if (pts.size() < 5) return null;
        double length = pathLength(pts);
        if (length < 40) return null;
        Pt start = pts.get(0), end = pts.get(pts.size() - 1);
        double gap = Math.hypot(end.x - start.x, end.y - start.y);

        // Çizgi: tüm noktalar uç noktaları birleştiren doğruya yakın
        if (gap > 0.8 * length) {
            double dev = 0;
            for (Pt p : pts) dev = Math.max(dev, perpDist(p, start, end));
            if (dev < Math.max(6.0, 0.05 * length)) return new Shape(LINE, Arrays.asList(start, end));
            return null;
        }
        if (gap > 0.25 * length) return null;    // açık eğri: tanınmaz

        float x0 = Float.POSITIVE_INFINITY, y0 = Float.POSITIVE_INFINITY;
        float x1 = Float.NEGATIVE_INFINITY, y1 = Float.NEGATIVE_INFINITY;
        for (Pt p : pts) {
            x0 = Math.min(x0, p.x);
            x1 = Math.max(x1, p.x);
            y0 = Math.min(y0, p.y);
            y1 = Math.max(y1, p.y);
        }
        double w = x1 - x0, h = y1 - y0;
        if (w < 20 || h < 20) return null;

        // Çokgen: köşeleri bul
        double eps = 0.045 * length;
        List<Pt> closed = new ArrayList<Pt>(pts);
        closed.add(pts.get(0));
        List<Pt> simplified = rdp(closed, eps);
        List<Pt> corners = mergeCloseCorners(simplified.subList(0, simplified.size() - 1),
                0.12 * Math.min(w, h) + 8);

        // Elips: merkeze uzaklık normalize edilince ~1
        double cx = (x0 + x1) / 2.0, cy = (y0 + y1) / 2.0, rx = w / 2.0, ry = h / 2.0;
        double ellErr = 0;
        for (Pt p : pts) {
            double ex = (p.x - cx) / rx, ey = (p.y - cy) / ry;
            ellErr += Math.abs(ex * ex + ey * ey - 1.0);
        }
        ellErr /= pts.size();

        // Çokgen uyumu: noktaların köşeleri birleştiren kenarlara ortalama uzaklığı
        double polyErr = -1;
        int nc = corners.size();
        if (nc == 3 || nc == 4) {
            double total = 0.0;
            for (Pt p : pts) {
                double best = Double.POSITIVE_INFINITY;
                for (int i = 0; i < nc; i++) {
                    best = Math.min(best, segDist(p, corners.get(i), corners.get((i + 1) % nc)));
                }
                total += best;
            }
            polyErr = total / pts.size() / (0.5 * (w + h));
        }

        if (polyErr >= 0 && polyErr < 0.035) {
            if (nc == 3) return new Shape(POLYGON, new ArrayList<Pt>(corners));
            // Neredeyse eksenlere paralel dikdörtgen ise düzgün dikdörtgen yap
            boolean axis = true;
            for (int i = 0; i < nc; i++) {
                Pt a = corners.get(i), b = corners.get((i + 1) % nc);
                double ang = pyMod(Math.abs(Math.toDegrees(Math.atan2(b.y - a.y, b.x - a.x))), 90);
                if (12 < ang && ang < 78) axis = false;
            }
            if (axis) {
                return new Shape(POLYGON, Arrays.asList(new Pt(x0, y0), new Pt(x1, y0),
                        new Pt(x1, y1), new Pt(x0, y1)));
            }
            return new Shape(POLYGON, new ArrayList<Pt>(corners));
        }
        if (ellErr < 0.25) return new Shape((float) cx, (float) cy, (float) rx, (float) ry);
        return null;
    }

    private static double pyMod(double a, double m) {
        double r = a % m;
        return r < 0 ? r + m : r;
    }

    /** Tanınırsa çizginin yerini alacak düzgün çizgileri döndürür; yoksa null. */
    public static List<Stroke> recognizedStrokes(Stroke stroke) {
        Shape shape = recognize(stroke.points);
        if (shape == null) return null;
        List<Pt> pts;
        if (LINE.equals(shape.kind)) {
            pts = shape.points;
        } else if (POLYGON.equals(shape.kind)) {
            pts = new ArrayList<Pt>(shape.points);
            pts.add(shape.points.get(0));
        } else {
            int n = Math.max(36, (int) ((shape.rx + shape.ry) / 3));
            pts = new ArrayList<Pt>(n + 1);
            for (int i = 0; i <= n; i++) {
                pts.add(new Pt(shape.cx + shape.rx * Math.cos(2 * Math.PI * i / n),
                        shape.cy + shape.ry * Math.sin(2 * Math.PI * i / n)));
            }
        }
        List<Pt> withP = new ArrayList<Pt>(pts.size());
        for (Pt q : pts) withP.add(new Pt(q.x, q.y, 0.5f));
        List<Stroke> out = new ArrayList<Stroke>(1);
        out.add(stroke.copyWithPoints(Ink.densify(withP)));
        return out;
    }

    // -------------------------------------------- kesikli / noktalı / oklu --

    /** Çizgiyi uzunluk boyunca açık/kapalı aralıklara böler. */
    public static List<Stroke> splitPattern(Stroke stroke, double on, double off) {
        List<Pt> pts = Ink.densify(stroke.points, 1.0f);
        List<Stroke> out = new ArrayList<Stroke>();
        if (pts.isEmpty()) {
            out.add(stroke);
            return out;
        }
        List<Pt> run = new ArrayList<Pt>();
        run.add(pts.get(0));
        double pos = 0.0;
        boolean drawing = true;
        for (int i = 0; i < pts.size() - 1; i++) {
            Pt a = pts.get(i), b = pts.get(i + 1);
            pos += Math.hypot(b.x - a.x, b.y - a.y);
            double limit = drawing ? on : off;
            if (pos >= limit) {
                if (drawing) {
                    run.add(b);
                    out.add(stroke.copyWithPoints(run));
                }
                run = new ArrayList<Pt>();
                run.add(b);
                pos = 0.0;
                drawing = !drawing;
            } else if (drawing) {
                run.add(b);
            }
        }
        if (drawing && run.size() > 1) out.add(stroke.copyWithPoints(run));
        if (out.isEmpty()) out.add(stroke);
        return out;
    }

    public static List<Stroke> dashed(Stroke stroke) {
        double w = Math.max(stroke.width, stroke.height);
        double on = Math.max(12.0, 4.0 * w);
        return splitPattern(stroke, on, on * 0.8);
    }

    public static List<Stroke> dotted(Stroke stroke) {
        double w = Math.max(stroke.width, stroke.height);
        return splitPattern(stroke, Math.max(0.6, w * 0.15), Math.max(6.0, 2.2 * w));
    }

    /** Serbest çizginin sonuna ok başı ekler. */
    public static List<Stroke> withArrow(Stroke stroke) {
        List<Pt> pts = stroke.points;
        List<Stroke> out = new ArrayList<Stroke>(2);
        out.add(stroke);
        if (pts.size() < 2) return out;
        Pt end = pts.get(pts.size() - 1);
        // Son ~20 px'lik bölümden yönü al
        Pt back = pts.get(0);
        double acc = 0.0;
        for (int i = pts.size() - 1; i >= 1; i--) {
            Pt b = pts.get(i), a = pts.get(i - 1);
            acc += Math.hypot(b.x - a.x, b.y - a.y);
            back = a;
            if (acc > 20) break;
        }
        if (Math.hypot(end.x - back.x, end.y - back.y) < 1.0) return out;   // yön yok
        double theta = Math.atan2(end.y - back.y, end.x - back.x);
        double w = Math.max(stroke.width, stroke.height);
        double length = Math.max(16.0, 4.5 * w);
        Pt[] head = new Pt[2];
        int k = 0;
        for (int sign = 1; sign >= -1; sign -= 2) {
            double a = theta + Math.PI - sign * Math.toRadians(28);
            head[k++] = new Pt(end.x + length * Math.cos(a), end.y + length * Math.sin(a), end.p);
        }
        Stroke headStroke = new Stroke(Ink.densify(Arrays.asList(head[0], end, head[1])),
                stroke.color, stroke.width, stroke.height, stroke.tip, stroke.rotation,
                stroke.highlighter);
        out.add(headStroke);
        return out;
    }

    public static List<Stroke> chunk(Stroke stroke) {
        return chunk(stroke, 1500);
    }

    /** Çok uzun çizgileri parçalar: silgi ve çizim hızlanır. */
    public static List<Stroke> chunk(Stroke stroke, int maxPoints) {
        List<Pt> pts = stroke.points;
        List<Stroke> out = new ArrayList<Stroke>();
        if (pts.size() <= maxPoints || stroke.highlighter) {
            // Fosforlu kalem tek parça kalır: parçalar ayrı yarı saydam
            // katmanlarda çizildiğinden birleşim yerleri koyulaşırdı.
            out.add(stroke);
            return out;
        }
        for (int i = 0; i < pts.size() - 1; i += maxPoints) {
            int j = Math.min(pts.size(), i + maxPoints + 1);
            if (j - i > 1) out.add(stroke.copyWithPoints(new ArrayList<Pt>(pts.subList(i, j))));
        }
        return out;
    }
}
