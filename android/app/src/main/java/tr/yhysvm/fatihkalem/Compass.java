package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Pergel: merkez + yarıçap; kalem tutamağı çevrildikçe yay çizer. */
public class Compass extends Overlay {
    /** Pencere atar: (noktalar, bitti mi). */
    public interface ArcListener {
        void onArc(List<Pt> points, boolean done);
    }

    public double cx, cy;
    public double r;
    public double a = 0.0;
    public List<Pt> arcPoints = null;
    public ArcListener onArc = null;
    private double grabAngle;

    public Compass(double cx, double cy) {
        this(cx, cy, 150);
    }

    public Compass(double cx, double cy, double radius) {
        this.cx = cx;
        this.cy = cy;
        this.r = radius;
    }

    @Override
    public String kind() {
        return "compass";
    }

    public double[] penPos() {
        return new double[]{cx + r * Math.cos(a), cy + r * Math.sin(a)};
    }

    public double[] radiusPos() {
        double b = a + Math.toRadians(30);
        return new double[]{cx + r * 0.55 * Math.cos(b), cy + r * 0.55 * Math.sin(b)};
    }

    public double[] closePos() {
        return new double[]{cx - 34, cy - 34};
    }

    @Override
    public boolean hit(double x, double y) {
        for (double[] p : new double[][]{penPos(), radiusPos(), {cx, cy}, closePos()}) {
            if (Math.hypot(x - p[0], y - p[1]) <= Tools.HANDLE + 6) return true;
        }
        return false;
    }

    @Override
    public void press(double x, double y) {
        double[] c = closePos();
        if (Math.hypot(x - c[0], y - c[1]) <= Tools.HANDLE) {
            closed = true;
            return;
        }
        double[] p = penPos();
        double[] rp = radiusPos();
        if (Math.hypot(x - p[0], y - p[1]) <= Tools.HANDLE + 6) {
            mode = "draw";
            arcPoints = new ArrayList<Pt>();
            arcPoints.add(new Pt(p[0], p[1]));
            grabAngle = a;
        } else if (Math.hypot(x - rp[0], y - rp[1]) <= Tools.HANDLE + 6) {
            mode = "radius";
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
        } else if ("radius".equals(mode)) {
            // Tutamak yarıçapın %55'inde durur
            r = Math.max(20.0, Math.hypot(x - cx, y - cy) / 0.55);
            a = Math.atan2(y - cy, x - cx) - Math.toRadians(30);
        } else if ("draw".equals(mode)) {
            double target = Math.atan2(y - cy, x - cx);
            // Açıyı sürekli tut (±π sıçramasını önle)
            while (target - a > Math.PI) target -= 2 * Math.PI;
            while (target - a < -Math.PI) target += 2 * Math.PI;
            int steps = Math.max(1, (int) (Math.abs(target - a) * r / 3.0));
            for (int i = 1; i <= steps; i++) {
                double ang = a + (target - a) * i / steps;
                arcPoints.add(new Pt(cx + r * Math.cos(ang), cy + r * Math.sin(ang)));
            }
            a = target;
            if (onArc != null) onArc.onArc(arcPoints, false);
        }
    }

    @Override
    public void release(double x, double y) {
        if ("draw".equals(mode) && onArc != null && arcPoints != null && arcPoints.size() > 2) {
            onArc.onArc(arcPoints, true);
        }
        arcPoints = null;
        mode = null;
    }

    @Override
    public float[] bbox() {
        double m = Tools.HANDLE + 40;
        return new float[]{(float) (cx - r - m), (float) (cy - r - m), (float) (cx + r + m),
                (float) (cy + r + m)};
    }

    @Override
    public void draw(Canvas c) {
        double[] p = penPos();
        double px = p[0], py = p[1];
        Paint dash = Tools.strokePaint(Tools.argb(0.35, 0.1, 0.35, 0.65), 1.5f);
        dash.setPathEffect(new DashPathEffect(new float[]{6, 6}, 0));
        c.drawCircle((float) cx, (float) cy, (float) r, dash);
        // kollar
        double tx = cx + (px - cx) / 2.0 - (py - cy) * 0.35;
        double ty = cy + (py - cy) / 2.0 + (px - cx) * 0.35;
        Paint arm = Tools.strokePaint(Tools.argb(0.9, 0.3, 0.3, 0.35), 6);
        arm.setStrokeCap(Paint.Cap.ROUND);
        arm.setStrokeJoin(Paint.Join.MITER);
        Path path = new Path();
        path.moveTo((float) cx, (float) cy);
        path.lineTo((float) tx, (float) ty);
        path.lineTo((float) px, (float) py);
        c.drawPath(path, arm);
        c.drawCircle((float) tx, (float) ty, 8, Tools.fillPaint(Tools.ORANGE));
        c.drawCircle((float) cx, (float) cy, 6, Tools.fillPaint(Styles.rgb(0.15, 0.15, 0.15)));
        Tools.handle(c, px, py, "pen");
        double[] rp = radiusPos();
        Tools.handle(c, rp[0], rp[1], "radius");
        double[] cp = closePos();
        Tools.closeButton(c, cp[0], cp[1]);
        Paint text = Tools.textPaint(Tools.argb(0.9, 0.1, 0.2, 0.35), 13, false);
        c.drawText(String.format(Locale.US, "r = %.1f cm", r / Tools.CM),
                (float) (rp[0] + Tools.HANDLE), (float) (rp[1] - Tools.HANDLE), text);
    }
}
