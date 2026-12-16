package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.util.ArrayList;
import java.util.List;

/** Lazer işaretçi: iz 1,2 saniyede söner, sahneye eklenmez. */
public class LaserTrail {
    public static final double LIFE = 1.2;

    /** {x, y, zaman} */
    public List<double[]> points = new ArrayList<double[]>();

    public void add(double x, double y) {
        points.add(new double[]{x, y, TimerWidget.monotonic()});
    }

    /** Eskiyen noktaları atar; iz kaldıysa true. */
    public boolean prune() {
        double now = TimerWidget.monotonic();
        List<double[]> keep = new ArrayList<double[]>(points.size());
        for (double[] p : points) if (now - p[2] < LIFE) keep.add(p);
        points = keep;
        return !points.isEmpty();
    }

    /** (x0, y0, x1, y1) ya da boşsa null. */
    public float[] bbox() {
        if (points.isEmpty()) return null;
        double x0 = Double.POSITIVE_INFINITY, y0 = Double.POSITIVE_INFINITY;
        double x1 = Double.NEGATIVE_INFINITY, y1 = Double.NEGATIVE_INFINITY;
        for (double[] p : points) {
            x0 = Math.min(x0, p[0]);
            y0 = Math.min(y0, p[1]);
            x1 = Math.max(x1, p[0]);
            y1 = Math.max(y1, p[1]);
        }
        return new float[]{(float) (x0 - 20), (float) (y0 - 20), (float) (x1 + 20),
                (float) (y1 + 20)};
    }

    public void draw(Canvas c) {
        double now = TimerWidget.monotonic();
        List<double[]> pts = points;
        Paint glow = Tools.strokePaint(0, 16);
        glow.setStrokeCap(Paint.Cap.ROUND);
        Paint core = Tools.strokePaint(0, 5);
        core.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i + 1 < pts.size(); i++) {
            double[] a = pts.get(i), b = pts.get(i + 1);
            if (b[2] - a[2] > 0.25) continue;      // ayrı vuruşlar
            double life = Math.max(0.0, 1.0 - (now - b[2]) / LIFE);
            glow.setColor(Tools.argb(0.25 * life, 1, 0.1, 0.1));
            c.drawLine((float) a[0], (float) a[1], (float) b[0], (float) b[1], glow);
            core.setColor(Tools.argb(0.9 * life, 1, 0.2, 0.2));
            c.drawLine((float) a[0], (float) a[1], (float) b[0], (float) b[1], core);
        }
        if (!pts.isEmpty()) {
            double[] p = pts.get(pts.size() - 1);
            double life = Math.max(0.0, 1.0 - (now - p[2]) / LIFE);
            c.drawCircle((float) p[0], (float) p[1], 9,
                    Tools.fillPaint(Tools.argb(life, 1, 0.15, 0.15)));
        }
    }
}
