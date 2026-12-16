package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;

import java.util.Arrays;
import java.util.List;

/** 20 cm cetvel. */
public class Ruler extends Instrument {
    public static final double LENGTH = 20 * Tools.CM + 40;
    public static final double WIDTH = 2.2 * Tools.CM;

    public Ruler(double cx, double cy) {
        super(cx, cy);
    }

    @Override
    public String kind() {
        return "ruler";
    }

    @Override
    public List<double[]> localShape() {
        double l = LENGTH / 2.0, w = WIDTH / 2.0;
        return Arrays.asList(new double[]{-l, -w}, new double[]{l, -w}, new double[]{l, w},
                new double[]{-l, w});
    }

    @Override
    public boolean containsLocal(double lx, double ly) {
        return Math.abs(lx) <= LENGTH / 2.0 && Math.abs(ly) <= WIDTH / 2.0;
    }

    @Override
    public double[] rotateHandle() {
        return new double[]{LENGTH / 2.0 + Tools.HANDLE + 4, 0};
    }

    @Override
    public double[] closePos() {
        return new double[]{-LENGTH / 2.0 - Tools.HANDLE - 4, 0};
    }

    @Override
    public List<float[]> snapEdges() {
        double l = LENGTH / 2.0, w = WIDTH / 2.0;
        return Arrays.asList(edge(-l, -w, l, -w), edge(-l, w, l, w));
    }

    @Override
    public void draw(Canvas c) {
        beginLocal(c);
        body(c);
        double l = LENGTH / 2.0, w = WIDTH / 2.0;
        double x0 = -l + 20;
        int color = Tools.argb(0.95, 0.1, 0.2, 0.35);
        Paint line = Tools.strokePaint(color, 1);
        Paint text = Tools.textPaint(color, 11, false);
        Rect ext = new Rect();
        Path ticks = new Path();
        for (int mm = 0; mm <= 200; mm++) {
            float x = (float) (x0 + mm * Tools.CM / 10.0);
            int h = mm % 10 == 0 ? 14 : (mm % 5 == 0 ? 9 : 5);
            ticks.moveTo(x, (float) -w);
            ticks.lineTo(x, (float) (-w + h));
            if (mm % 10 == 0) {
                String label = String.valueOf(mm / 10);
                text.getTextBounds(label, 0, label.length(), ext);
                c.drawText(label, x - ext.width() / 2f - ext.left, (float) (-w + 28), text);
            }
        }
        c.drawPath(ticks, line);
        c.restore();
        drawHandles(c);
    }
}
