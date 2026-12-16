package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 180 derecelik iletki; merkezi (cx, cy), düz kenarı yerel x ekseni. */
public class Protractor extends Instrument {
    public static final double R = 7.5 * Tools.CM;

    public Protractor(double cx, double cy) {
        super(cx, cy);
    }

    @Override
    public String kind() {
        return "protractor";
    }

    @Override
    public List<double[]> localShape() {
        int n = 60;
        List<double[]> pts = new ArrayList<double[]>(n + 1);
        for (int i = 0; i <= n; i++) {
            double a = Math.PI + Math.PI * i / n;
            pts.add(new double[]{R * Math.cos(a), R * Math.sin(a)});
        }
        return pts;
    }

    @Override
    public boolean containsLocal(double lx, double ly) {
        return ly <= 4 && Math.hypot(lx, ly) <= R;
    }

    @Override
    public double[] rotateHandle() {
        return new double[]{R + Tools.HANDLE + 4, 0};
    }

    @Override
    public double[] closePos() {
        return new double[]{-R - Tools.HANDLE - 4, 0};
    }

    @Override
    public List<float[]> snapEdges() {
        return Collections.singletonList(edge(-R, 0, R, 0));
    }

    @Override
    public void draw(Canvas c) {
        beginLocal(c);
        body(c);
        int color = Tools.argb(0.95, 0.1, 0.2, 0.35);
        Paint line = Tools.strokePaint(color, 1);
        Paint text = Tools.textPaint(color, 10, false);
        Rect ext = new Rect();
        Path ticks = new Path();
        for (int d = 0; d <= 180; d++) {
            double a = Math.PI + Math.toRadians(d);
            int h = d % 10 == 0 ? 16 : (d % 5 == 0 ? 10 : 5);
            ticks.moveTo((float) (R * Math.cos(a)), (float) (R * Math.sin(a)));
            ticks.lineTo((float) ((R - h) * Math.cos(a)), (float) ((R - h) * Math.sin(a)));
            if (d % 10 == 0) {
                String[] labels = {String.valueOf(d), String.valueOf(180 - d)};
                double[] radii = {R - 28, R - 44};
                for (int k = 0; k < 2; k++) {
                    text.getTextBounds(labels[k], 0, labels[k].length(), ext);
                    c.drawText(labels[k], (float) (radii[k] * Math.cos(a) - ext.width() / 2.0),
                            (float) (radii[k] * Math.sin(a) + ext.height() / 2.0), text);
                }
            }
        }
        c.drawPath(ticks, line);
        c.drawCircle(0, 0, 4, Tools.fillPaint(color));
        c.drawLine((float) -R, 0, (float) R, 0, line);
        c.restore();
        drawHandles(c);
    }
}
