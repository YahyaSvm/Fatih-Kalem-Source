package tr.yhysvm.fatihkalem;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;

/**
 * Küçük, her zaman dokunulabilir kaplama penceresi: menü (Toolbar + açık alt
 * menü), yan oklar ya da (el / kalemsiz modda) araç katmanlarının dokunma alanı.
 * Olaylar tuval koordinatlarına çevrilip Kalem'e verilir; menü sürüklenirken
 * pencere yer değiştirdiği için ham ekran koordinatları kullanılır.
 */
@SuppressLint("ViewConstructor")
public final class MenuView extends View {
    public static final int MENU = 0, ARROW_LEFT = 1, ARROW_RIGHT = 2, CATCHER = 3;

    private final Kalem k;
    public final int kind;
    private final TouchRouter router;
    private final int[] loc = new int[2];
    /** Pencerenin istenen yeri (tuval koordinatlarında: x, y, w, h). */
    final float[] rect = new float[4];
    private Runnable onLaidOut;

    public MenuView(Context context, Kalem k, int kind) {
        super(context);
        this.k = k;
        this.kind = kind;
        this.router = new TouchRouter(k);
    }

    void setOnLaidOut(Runnable r) {
        onLaidOut = r;
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (onLaidOut != null) onLaidOut.run();
    }

    /** Görünümün ekrandaki yeri. */
    int[] screenLocation() {
        getLocationOnScreen(loc);
        return loc;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (kind == CATCHER) return;
        getLocationOnScreen(loc);
        float dx = loc[0] - k.originX, dy = loc[1] - k.originY;
        c.save();
        c.translate(-dx, -dy);
        if (kind == MENU) {
            k.drawMenu(c, new float[]{dx, dy, dx + getWidth(), dy + getHeight()});
        } else {
            k.drawSideArrow(c, kind == ARROW_LEFT ? 0 : 1);
        }
        c.restore();
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float ox = e.getRawX() - e.getX() - k.originX;
        float oy = e.getRawY() - e.getY() - k.originY;
        return router.onTouchEvent(e, ox, oy);
    }
}
