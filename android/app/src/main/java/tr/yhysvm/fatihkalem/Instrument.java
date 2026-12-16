package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.ArrayList;
import java.util.List;

/** Taşınabilir / döndürülebilir ölçme aracı (yerel koordinat sistemi). */
public abstract class Instrument extends Overlay {
    public double cx, cy;
    public double angle = 0.0;     // radyan

    protected Instrument(double cx, double cy) {
        this.cx = cx;
        this.cy = cy;
    }

    public double[] toLocal(double x, double y) {
        return Tools.rot(x - cx, y - cy, -angle);
    }

    public double[] toWorld(double lx, double ly) {
        double[] p = Tools.rot(lx, ly, angle);
        return new double[]{p[0] + cx, p[1] + cy};
    }

    /** Yerel köşeler (kapalı çokgen). */
    public abstract List<double[]> localShape();

    public abstract double[] rotateHandle();

    public abstract double[] closePos();

    public abstract boolean containsLocal(double lx, double ly);

    /** İki yerel noktadan dünya kenarı. */
    protected float[] edge(double ax, double ay, double bx, double by) {
        double[] a = toWorld(ax, ay), b = toWorld(bx, by);
        return new float[]{(float) a[0], (float) a[1], (float) b[0], (float) b[1]};
    }

    @Override
    public boolean hit(double x, double y) {
        double[] l = toLocal(x, y);
        for (double[] h : new double[][]{rotateHandle(), closePos()}) {
            if (Math.hypot(l[0] - h[0], l[1] - h[1]) <= Tools.HANDLE + 4) return true;
        }
        return containsLocal(l[0], l[1]);
    }

    @Override
    public void press(double x, double y) {
        double[] l = toLocal(x, y);
        double[] c = closePos();
        if (Math.hypot(l[0] - c[0], l[1] - c[1]) <= Tools.HANDLE) {
            closed = true;
            return;
        }
        double[] h = rotateHandle();
        if (Math.hypot(l[0] - h[0], l[1] - h[1]) <= Tools.HANDLE + 4) {
            mode = "rotate";
            grab = new double[]{Math.atan2(y - cy, x - cx), angle};
        } else {
            mode = "move";
            grab = new double[]{x - cx, y - cy};
        }
    }

    @Override
    public void move(double x, double y) {
        if ("move".equals(mode)) {
            cx = x - grab[0];
            cy = y - grab[1];
        } else if ("rotate".equals(mode)) {
            double a = grab[1] + Math.atan2(y - cy, x - cx) - grab[0];
            // 15 dereceye yakınsa oraya otur (düz açılar kolay tutturulsun)
            double deg = Math.toDegrees(a);
            double near = Math.rint(deg / 15.0) * 15.0;
            if (Math.abs(deg - near) < 2.0) a = Math.toRadians(near);
            angle = a;
        }
    }

    @Override
    public void release(double x, double y) {
        mode = null;
    }

    @Override
    public float[] bbox() {
        List<double[]> pts = new ArrayList<double[]>();
        for (double[] p : localShape()) pts.add(toWorld(p[0], p[1]));
        double[] rh = rotateHandle(), cp = closePos();
        pts.add(toWorld(rh[0], rh[1]));
        pts.add(toWorld(cp[0], cp[1]));
        double x0 = Double.POSITIVE_INFINITY, y0 = Double.POSITIVE_INFINITY;
        double x1 = Double.NEGATIVE_INFINITY, y1 = Double.NEGATIVE_INFINITY;
        for (double[] p : pts) {
            x0 = Math.min(x0, p[0]);
            y0 = Math.min(y0, p[1]);
            x1 = Math.max(x1, p[0]);
            y1 = Math.max(y1, p[1]);
        }
        double m = Tools.HANDLE + 6;
        return new float[]{(float) (x0 - m), (float) (y0 - m), (float) (x1 + m), (float) (y1 + m)};
    }

    protected Path shapePath() {
        List<double[]> pts = localShape();
        Path path = new Path();
        path.moveTo((float) pts.get(0)[0], (float) pts.get(0)[1]);
        for (int i = 1; i < pts.size(); i++) {
            path.lineTo((float) pts.get(i)[0], (float) pts.get(i)[1]);
        }
        path.close();
        return path;
    }

    /** Yarı saydam gövde (yerel koordinatlarda çağrılır). */
    protected void body(Canvas c) {
        Path path = shapePath();
        c.drawPath(path, Tools.fillPaint(Tools.argb(0.72, 0.93, 0.97, 1.0)));
        c.drawPath(path, Tools.strokePaint(Tools.argb(0.9, 0.1, 0.35, 0.65), 1.5f));
    }

    /** Yerel çizimi başlatır: translate + rotate (save ile). */
    protected void beginLocal(Canvas c) {
        c.save();
        c.translate((float) cx, (float) cy);
        c.rotate((float) Math.toDegrees(angle));
    }

    /** Döndürme tutamağı, kapatma düğmesi ve açı göstergesi (Ruler._draw_handles). */
    protected void drawHandles(Canvas c) {
        double[] rh = rotateHandle();
        double[] h = toWorld(rh[0], rh[1]);
        Tools.handle(c, h[0], h[1], "rotate");
        double[] cp = closePos();
        double[] cw = toWorld(cp[0], cp[1]);
        Tools.closeButton(c, cw[0], cw[1]);
        // Açı göstergesi
        double deg = Math.toDegrees(angle) % 360;
        if (deg < 0) deg += 360;      // Python % gibi
        Paint p = Tools.textPaint(Tools.argb(0.9, 0.1, 0.2, 0.35), 13, true);
        c.drawText(Math.round(deg) + "°", (float) (h[0] + Tools.HANDLE), (float) (h[1] + 5), p);
    }
}
