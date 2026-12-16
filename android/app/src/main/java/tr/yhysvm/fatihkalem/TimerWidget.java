package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Geri sayım sayacı ve kronometre. */
public class TimerWidget extends Overlay {
    public static final double W = 330.0, H = 190.0;

    /** Düğme: "close" (daire: x, y, r) ya da dikdörtgen (x, y, w, h, etiket). */
    public static final class Button {
        public final String key;
        public final double x, y, w, h, r;
        public final String label;

        Button(String key, double x, double y, double w, double h, double r, String label) {
            this.key = key;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.r = r;
            this.label = label;
        }
    }

    public double x, y;
    public boolean stopwatch = false;
    public double duration = 5 * 60.0;
    public double elapsed = 0.0;
    /** Başlama anı (monotonic saniye) ya da durmuşsa null. */
    public Double startedAt = null;
    public boolean finished = false;

    public TimerWidget(double x, double y) {
        this.x = x;
        this.y = y;
    }

    @Override
    public String kind() {
        return "timer";
    }

    /** time.monotonic() karşılığı (saniye). */
    static double monotonic() {
        return System.nanoTime() / 1e9;
    }

    // ---- zaman
    public double nowElapsed() {
        if (startedAt == null) return elapsed;
        return elapsed + monotonic() - startedAt;
    }

    public double remaining() {
        return Math.max(0.0, duration - nowElapsed());
    }

    public boolean running() {
        return startedAt != null;
    }

    /** Pencere düzenli çağırır; süre dolduysa true (çağıran bip çalar: Tools.beep(3, 400)). */
    public boolean tick() {
        if (!stopwatch && running() && remaining() <= 0) {
            elapsed = duration;
            startedAt = null;
            finished = true;
            return true;
        }
        return false;
    }

    public void toggle() {
        if (running()) {
            elapsed = nowElapsed();
            startedAt = null;
        } else {
            if (!stopwatch && remaining() <= 0) elapsed = 0.0;
            finished = false;
            startedAt = monotonic();
        }
    }

    public void reset() {
        elapsed = 0.0;
        startedAt = null;
        finished = false;
    }

    // ---- düzen
    public List<Button> buttons() {
        List<Button> out = new ArrayList<Button>();
        out.add(new Button("close", x + W - 18, y + 18, 0, 0, 14, null));
        double bw = 62.0, bh = 34.0, gap = 8.0;
        double row = y + H - bh - 12;
        String[] keys = {"mode", "toggle", "reset"};
        String[] labels = {
                !stopwatch ? I18n.t("Kronometre") : I18n.t("Sayaç"),
                running() ? I18n.t("Durdur") : I18n.t("Başlat"),
                I18n.t("Sıfırla")};
        double[] widths = {104.0, 92.0, 92.0};
        double cx = x + 12;
        for (int i = 0; i < 3; i++) {
            out.add(new Button(keys[i], cx, row, widths[i], bh, 0, labels[i]));
            cx += widths[i] + gap;
        }
        if (!stopwatch) {
            cx = x + 12;
            for (int mins : new int[]{1, 3, 5, 10}) {
                out.add(new Button("preset:" + mins, cx, y + 92, bw, 28, 0, mins + " dk"));
                cx += bw + gap;
            }
        }
        return out;
    }

    @Override
    public boolean hit(double px, double py) {
        return x - 6 <= px && px <= x + W + 6 && y - 6 <= py && py <= y + H + 6;
    }

    @Override
    public void press(double px, double py) {
        for (Button b : buttons()) {
            if ("close".equals(b.key)) {
                if (Math.hypot(px - b.x, py - b.y) <= Tools.HANDLE) {
                    closed = true;
                    return;
                }
                continue;
            }
            if (b.x <= px && px <= b.x + b.w && b.y <= py && py <= b.y + b.h) {
                if ("mode".equals(b.key)) {
                    stopwatch = !stopwatch;
                    reset();
                } else if ("toggle".equals(b.key)) {
                    toggle();
                } else if ("reset".equals(b.key)) {
                    reset();
                } else if (b.key.startsWith("preset:")) {
                    duration = Integer.parseInt(b.key.substring(7)) * 60.0;
                    reset();
                }
                return;
            }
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
        return new float[]{(float) (x - 10), (float) (y - 10), (float) (x + W + 10),
                (float) (y + H + 10)};
    }

    @Override
    public void draw(Canvas c) {
        boolean flash = finished && ((long) (monotonic() * 2)) % 2 == 0;
        float fx = (float) x, fy = (float) y, fw = (float) W, fh = (float) H;
        float r = 14;
        Path box = new Path();
        box.arcTo(new RectF(fx + fw - 2 * r, fy, fx + fw, fy + 2 * r), -90, 90, true);
        box.arcTo(new RectF(fx + fw - 2 * r, fy + fh - 2 * r, fx + fw, fy + fh), 0, 90);
        box.arcTo(new RectF(fx, fy + fh - 2 * r, fx + 2 * r, fy + fh), 90, 90);
        box.arcTo(new RectF(fx, fy, fx + 2 * r, fy + 2 * r), 180, 90);
        box.close();
        c.drawPath(box, Tools.fillPaint(flash ? Tools.argb(0.95, 0.85, 0.1, 0.1)
                : Tools.argb(0.96, 1, 1, 1)));
        c.drawPath(box, Tools.strokePaint(Tools.ORANGE, 2.5f));

        double secs = stopwatch ? nowElapsed() : remaining();
        String text;
        if (stopwatch) {
            int s = (int) secs;
            text = String.format(Locale.US, "%02d:%02d.%d", s / 60, s % 60,
                    ((long) (secs * 10)) % 10);
        } else {
            int s = (int) Math.ceil(secs);
            text = String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
        }
        int dark = Styles.rgb(0.2, 0.2, 0.25);
        Paint big = Tools.textPaint(flash ? 0xFFFFFFFF : dark, 52, true);
        Rect ext = new Rect();
        big.getTextBounds(text, 0, text.length(), ext);
        c.drawText(text, (fw - ext.width()) / 2f + fx - ext.left, fy + 70, big);
        String title = stopwatch ? I18n.t("Kronometre")
                : (finished ? I18n.t("Süre doldu!") : I18n.t("Sayaç"));
        c.drawText(title, fx + 14, fy + 20, Tools.textPaint(flash ? 0xFFFFFFFF : dark, 12, true));

        Paint border = Tools.strokePaint(Tools.argb(0.8, 0.5, 0.5, 0.55), 1);
        for (Button b : buttons()) {
            if ("close".equals(b.key)) {
                Tools.closeButton(c, b.x, b.y, b.r);
                continue;
            }
            boolean active = b.key.startsWith("preset:")
                    && Integer.parseInt(b.key.substring(7)) * 60 == duration;
            float bx = (float) b.x, by = (float) b.y, bw = (float) b.w, bh = (float) b.h;
            c.drawRect(bx, by, bx + bw, by + bh,
                    Tools.fillPaint(active ? Tools.ORANGE : Styles.rgb(0.93, 0.93, 0.95)));
            c.drawRect(bx, by, bx + bw, by + bh, border);
            Paint lp = Tools.textPaint(active ? 0xFFFFFFFF : dark, 14, false);
            lp.getTextBounds(b.label, 0, b.label.length(), ext);
            c.drawText(b.label, bx + (bw - ext.width()) / 2f - ext.left,
                    by + (bh + ext.height()) / 2f, lp);
        }
    }
}
