package tr.yhysvm.fatihkalem;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

/** Büyüteç: kaynak görüntülerden (ekran görüntüsü + çizimler) yakınlaştırır. */
public class Magnifier extends Overlay {
    /** Araç koordinatları ekran pikselinin kaç katı (Features.toolScale). */
    public float sourceScale = 1f;

    public static final double ZOOM = 2.5;

    /** Alttan üste katmanlar (null olanlar atlanır); ekran koordinatlarında. */
    public interface Source {
        Bitmap[] layers();
    }

    public double x, y;
    public double r = 170.0;
    public Source source;

    public Magnifier(double x, double y, Source source) {
        this.x = x;
        this.y = y;
        this.source = source;
    }

    /** Sabit katmanlarla (ör. taban katman bitmap'i). */
    public Magnifier(double x, double y, Bitmap... layers) {
        this(x, y, (Source) null);
        setBitmaps(layers);
    }

    public void setBitmaps(final Bitmap... layers) {
        source = new Source() {
            @Override
            public Bitmap[] layers() {
                return layers;
            }
        };
    }

    @Override
    public String kind() {
        return "magnifier";
    }

    public double[] closePos() {
        double a = Math.toRadians(-45);
        return new double[]{x + (r + 22) * Math.cos(a), y + (r + 22) * Math.sin(a)};
    }

    @Override
    public boolean hit(double px, double py) {
        double[] c = closePos();
        return Math.hypot(px - x, py - y) <= r + 8 || Math.hypot(px - c[0], py - c[1]) <= Tools.HANDLE;
    }

    @Override
    public void press(double px, double py) {
        double[] c = closePos();
        if (Math.hypot(px - c[0], py - c[1]) <= Tools.HANDLE) {
            closed = true;
            return;
        }
        mode = "move";
        grab = new double[]{px - x, py - y};
    }

    @Override
    public void move(double px, double py) {
        if ("move".equals(mode)) {
            x = px - grab[0];
            y = py - grab[1];
        }
    }

    @Override
    public void release(double px, double py) {
        mode = null;
    }

    @Override
    public float[] bbox() {
        double m = r + 40;
        return new float[]{(float) (x - m), (float) (y - m), (float) (x + m), (float) (y + m)};
    }

    @Override
    public void draw(Canvas c) {
        float fx = (float) x, fy = (float) y, fr = (float) r;
        c.save();
        Path clip = new Path();
        clip.addCircle(fx, fy, fr, Path.Direction.CW);
        c.clipPath(clip);
        c.drawColor(0xFFFFFFFF);
        c.scale((float) ZOOM, (float) ZOOM, fx, fy);
        Bitmap[] layers = source != null ? source.layers() : null;
        if (layers != null) {
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
            c.scale(1f / sourceScale, 1f / sourceScale);
            for (Bitmap b : layers) {
                if (b != null && !b.isRecycled()) c.drawBitmap(b, 0, 0, p);
            }
        }
        c.restore();
        c.drawCircle(fx, fy, fr, Tools.strokePaint(Styles.rgb(0.25, 0.25, 0.3), 7));
        double a = Math.toRadians(135);
        Paint grip = Tools.strokePaint(Styles.rgb(0.25, 0.25, 0.3), 16);
        grip.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine((float) (x + (r + 3) * Math.cos(a)), (float) (y + (r + 3) * Math.sin(a)),
                (float) (x + (r + 70) * Math.cos(a)), (float) (y + (r + 70) * Math.sin(a)), grip);
        double[] cp = closePos();
        Tools.closeButton(c, cp[0], cp[1]);
    }
}
