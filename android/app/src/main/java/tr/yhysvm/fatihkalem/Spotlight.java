package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.Path;

/** Ekranı karartıp yalnızca bir daireyi aydınlatır. */
public class Spotlight extends Overlay {
    public double W, H;
    public double x, y, r;

    public Spotlight(double W, double H) {
        this.W = W;
        this.H = H;
        this.x = W / 2.0;
        this.y = H / 2.0;
        this.r = Math.min(W, H) / 5.0;
    }

    @Override
    public String kind() {
        return "spotlight";
    }

    @Override
    public boolean takesInputEverywhere() {
        return true;
    }

    public double[] closePos() {
        double a = Math.toRadians(-45);
        return new double[]{x + (r + 26) * Math.cos(a), y + (r + 26) * Math.sin(a)};
    }

    public double[] resizePos() {
        double a = Math.toRadians(45);
        return new double[]{x + r * Math.cos(a), y + r * Math.sin(a)};
    }

    @Override
    public boolean hit(double x, double y) {
        return true;
    }

    @Override
    public void press(double px, double py) {
        double[] c = closePos();
        if (Math.hypot(px - c[0], py - c[1]) <= Tools.HANDLE) {
            closed = true;
            return;
        }
        double[] rp = resizePos();
        if (Math.hypot(px - rp[0], py - rp[1]) <= Tools.HANDLE + 4) {
            mode = "resize";
        } else {
            mode = "move";
            grab = new double[]{px - x, py - y};
        }
    }

    @Override
    public void move(double px, double py) {
        if ("move".equals(mode)) {
            x = px - grab[0];
            y = py - grab[1];
        } else if ("resize".equals(mode)) {
            r = Math.max(50.0, Math.hypot(px - x, py - y));
        }
    }

    @Override
    public void release(double px, double py) {
        mode = null;
    }

    @Override
    public float[] bbox() {
        return new float[]{0, 0, (float) W, (float) H};
    }

    @Override
    public void draw(Canvas c) {
        Path path = new Path();
        path.setFillType(Path.FillType.EVEN_ODD);
        path.addRect(0, 0, (float) W, (float) H, Path.Direction.CW);
        path.addCircle((float) x, (float) y, (float) r, Path.Direction.CW);
        c.drawPath(path, Tools.fillPaint(Tools.argb(0.82, 0, 0, 0)));
        c.drawCircle((float) x, (float) y, (float) r,
                Tools.strokePaint(Tools.argb(0.6, 1, 1, 0.8), 3));
        double[] rp = resizePos();
        Tools.handle(c, rp[0], rp[1], "radius");
        double[] cp = closePos();
        Tools.closeButton(c, cp[0], cp[1]);
    }
}
