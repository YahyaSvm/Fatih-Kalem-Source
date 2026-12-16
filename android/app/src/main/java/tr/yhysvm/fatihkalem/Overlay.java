package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;

import java.util.Collections;
import java.util.List;

/** Ekran üstü araç katmanı (tools.Overlay). */
public abstract class Overlay {
    public static final double EDGE_ZONE = 18.0;

    /** Python: mode ("move", "rotate", "draw", "radius", "resize" ya da null). */
    public String mode = null;
    /** Sürükleme başlangıç verisi (moda göre). */
    protected double[] grab = null;
    public boolean closed = false;

    public String kind() {
        return "overlay";
    }

    /** Spot ışığı tüm ekranı kaplar. */
    public boolean takesInputEverywhere() {
        return false;
    }

    public abstract void draw(Canvas c);

    public abstract boolean hit(double x, double y);

    public abstract void press(double x, double y);

    public abstract void move(double x, double y);

    public abstract void release(double x, double y);

    /** (x0, y0, x1, y1) */
    public float[] bbox() {
        return new float[]{0, 0, 0, 0};
    }

    /** Kalemin yapışacağı kenarlar: [{ax, ay, bx, by}]. */
    public List<float[]> snapEdges() {
        return Collections.emptyList();
    }

    /** Nokta bir kenara (içeriden ya da dışarıdan) çok yakın mı? */
    public boolean inEdgeZone(double x, double y) {
        for (float[] edge : snapEdges()) {
            double[] q = Tools.project(x, y, edge);
            if (q[2] <= EDGE_ZONE && 0.0 < q[3] && q[3] < 1.0) return true;
        }
        return false;
    }
}
