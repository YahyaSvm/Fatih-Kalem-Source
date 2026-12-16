package tr.yhysvm.fatihkalem;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;

/** Tam ekran tuval: sahne, canlı çizgi, araç katmanları, jest görselleri. */
@SuppressLint("ViewConstructor")
public final class KalemView extends View {
    private final Kalem k;
    private final TouchRouter router;
    private final int[] loc = new int[2];
    private Runnable onOrigin;

    public KalemView(Context context, Kalem k) {
        super(context);
        this.k = k;
        this.router = new TouchRouter(k);
        // API 18 altında donanım tuvali clipPath / kesikli çizgi desteklemez (büyüteç, seçim, pergel)
        if (android.os.Build.VERSION.SDK_INT < 18) setLayerType(LAYER_TYPE_SOFTWARE, null);
    }

    /** Tuvalin ekrandaki yeri değişince çağrılır (menü pencereleri yeniden yerleşir). */
    void setOnOriginChanged(Runnable r) {
        onOrigin = r;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        // Android, üst katman pencerelerini klavye açılınca kısaltır; genişlik aynıyken
        // yalnızca yükseklik azalıyorsa sayfa boyutu ve menü yeri değişmesin.
        if (w > 0 && h > 0 && !(w == k.W && h < k.H)) k.fitToMonitor(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        getLocationOnScreen(loc);
        if (loc[0] != k.originX || loc[1] != k.originY) {
            k.originX = loc[0];
            k.originY = loc[1];
            if (onOrigin != null) onOrigin.run();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        k.drawCanvas(canvas);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float ox = e.getRawX() - e.getX() - k.originX;
        float oy = e.getRawY() - e.getY() - k.originY;
        return router.onTouchEvent(e, ox, oy);
    }
}
