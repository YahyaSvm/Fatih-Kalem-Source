package tr.yhysvm.fatihkalem;

import android.os.SystemClock;

/** Menünün sürtünmeli kayması (tmrAcceleration / tmrSideArrows). */
public final class Mover {
    public double vx, vy;          // px/ms
    public final double decay;     // ms başına çarpan
    private long last;

    public Mover(double vx, double vy, double decay) {
        this.vx = vx;
        this.vy = vy;
        this.decay = decay;
        this.last = SystemClock.uptimeMillis();
    }

    /** Bir adım ilerletir; hâlâ hareket ediyorsa true. */
    public boolean step(Toolbar toolbar, float width, float height) {
        long now = SystemClock.uptimeMillis();
        double dt = Math.min(50.0, now - last);
        last = now;
        double k = Math.pow(decay, dt);
        vx *= k;
        vy *= k;
        float[] b = toolbar.borderPos();
        double bx = b[0] + vx * dt;
        double by = b[1] + vy * dt;
        float bw = toolbar.borderWidth(), bh = toolbar.borderHeight();
        if (bx < 0) {
            bx = 0;
            vx = Math.abs(vx);
        } else if (bx + bw > width) {
            bx = width - bw;
            vx = -Math.abs(vx);
        }
        if (by < 0) {
            by = 0;
            vy = Math.abs(vy);
        } else if (by + bh > height) {
            by = height - bh;
            vy = -Math.abs(vy);
        }
        toolbar.setBorderPos((float) bx, (float) by);
        return Math.abs(vx) > 0.01 || Math.abs(vy) > 0.01;
    }
}
