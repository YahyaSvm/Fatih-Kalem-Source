package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.Path;

import java.util.Arrays;
import java.util.List;

/** 45-45-90 gönye. */
public class SetSquare extends Instrument {
    public static final double LEG = 12 * Tools.CM;

    public SetSquare(double cx, double cy) {
        super(cx, cy);
    }

    @Override
    public String kind() {
        return "setsquare";
    }

    @Override
    public List<double[]> localShape() {
        double s = LEG;
        return Arrays.asList(new double[]{0, 0}, new double[]{s, 0}, new double[]{0, s});
    }

    @Override
    public boolean containsLocal(double lx, double ly) {
        return lx >= 0 && ly >= 0 && lx + ly <= LEG;
    }

    @Override
    public double[] rotateHandle() {
        return new double[]{LEG + Tools.HANDLE + 4, 0};
    }

    @Override
    public double[] closePos() {
        return new double[]{-Tools.HANDLE - 4, -Tools.HANDLE - 4};
    }

    @Override
    public List<float[]> snapEdges() {
        double s = LEG;
        return Arrays.asList(edge(0, 0, s, 0), edge(0, 0, 0, s), edge(s, 0, 0, s));
    }

    @Override
    public void draw(Canvas c) {
        beginLocal(c);
        body(c);
        Path ticks = new Path();
        int n = (int) (LEG / Tools.CM * 10);
        for (int mm = 0; mm <= n; mm++) {
            float d = (float) (mm * Tools.CM / 10.0);
            int h = mm % 10 == 0 ? 12 : (mm % 5 == 0 ? 8 : 4);
            ticks.moveTo(d, 0);
            ticks.lineTo(d, h);
            ticks.moveTo(0, d);
            ticks.lineTo(h, d);
        }
        c.drawPath(ticks, Tools.strokePaint(Tools.argb(0.95, 0.1, 0.2, 0.35), 1));
        // iç boşluk
        float s = (float) LEG;
        Path hole = new Path();
        hole.moveTo(0.25f * s, 0.2f * s);
        hole.lineTo(0.55f * s, 0.2f * s);
        hole.lineTo(0.25f * s, 0.5f * s);
        hole.close();
        c.drawPath(hole, Tools.strokePaint(Tools.argb(0.6, 0.1, 0.35, 0.65), 1));
        c.restore();
        drawHandles(c);
    }
}
