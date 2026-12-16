package tr.yhysvm.fatihkalem;

import android.os.Build;
import android.view.MotionEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * MotionEvent -> Kalem pointer_down/move/up, ikincil (sağ tık), jestler
 * (window.py _on_touch / _on_button_press / _on_motion). Her pencerenin kendi
 * yönlendiricisi vardır; koordinatlar tuval koordinatlarına çevrilir.
 */
final class TouchRouter {
    private final Kalem k;
    /** {pointerId, rol}: rol primary | gesture | secondary | ignored */
    private final List<Object[]> touches = new ArrayList<Object[]>();

    private static final int BUTTON_STYLUS_SECONDARY = 64;   // API 23

    TouchRouter(Kalem k) {
        this.k = k;
    }

    private String role(int id) {
        for (Object[] t : touches) if ((Integer) t[0] == id) return (String) t[1];
        return null;
    }

    private void remove(int id) {
        for (int i = touches.size() - 1; i >= 0; i--) {
            if ((Integer) touches.get(i)[0] == id) touches.remove(i);
        }
    }

    private static boolean penTool(int tool) {
        return tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER;
    }

    /** Basınç yalnızca kalemde güvenilir; yoksa 0.5. */
    private static float pressure(MotionEvent e, int i) {
        if (penTool(e.getToolType(i))) {
            float p = e.getPressure(i);
            if (p > 0) return Math.max(0.05f, Math.min(1f, p));
        }
        return 0.5f;
    }

    private static float histPressure(MotionEvent e, int i, int h) {
        if (penTool(e.getToolType(i))) {
            float p = e.getHistoricalPressure(i, h);
            if (p > 0) return Math.max(0.05f, Math.min(1f, p));
        }
        return 0.5f;
    }

    /**
     * ox, oy: olay koordinatlarına eklenince tuval koordinatı veren kayma
     * (pencere kökeni - tuval kökeni).
     */
    boolean onTouchEvent(MotionEvent e, float ox, float oy) {
        int action = e.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                touches.clear();
                down(e, 0, ox, oy);
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                down(e, e.getActionIndex(), ox, oy);
                break;
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) {
                    String r = role(e.getPointerId(i));
                    if ("primary".equals(r) && k.gesture == null) {
                        for (int h = 0; h < e.getHistorySize(); h++) {
                            k.pointerMove(e.getHistoricalX(i, h) + ox, e.getHistoricalY(i, h) + oy,
                                    histPressure(e, i, h));
                        }
                        k.pointerMove(e.getX(i) + ox, e.getY(i) + oy, pressure(e, i));
                    } else if ("gesture".equals(r) || "secondary".equals(r)) {
                        k.gestureMove(e.getX(i) + ox, e.getY(i) + oy);
                    }
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                up(e, e.getActionIndex(), ox, oy, false);
                break;
            case MotionEvent.ACTION_UP:
                up(e, e.getActionIndex(), ox, oy, false);
                touches.clear();
                break;
            case MotionEvent.ACTION_CANCEL:
                for (int i = 0; i < e.getPointerCount(); i++) up(e, i, ox, oy, true);
                touches.clear();
                break;
            default:
                break;
        }
        return true;
    }

    private void down(MotionEvent e, int i, float ox, float oy) {
        int id = e.getPointerId(i);
        float x = e.getX(i) + ox, y = e.getY(i) + oy;
        int tool = e.getToolType(i);
        int buttons = e.getButtonState();
        if (tool == MotionEvent.TOOL_TYPE_MOUSE && (buttons & MotionEvent.BUTTON_SECONDARY) != 0
                && (buttons & MotionEvent.BUTTON_PRIMARY) == 0) {
            // Fare sağ tuşu: jest / sık kullanılana ekleme
            touches.add(new Object[]{id, "secondary"});
            k.secondaryDown(x, y);
            return;
        }
        if (touches.isEmpty()) {
            touches.add(new Object[]{id, "primary"});
            int eraserButtons = MotionEvent.BUTTON_SECONDARY
                    | (Build.VERSION.SDK_INT >= 23 ? BUTTON_STYLUS_SECONDARY : 0);
            boolean eraserTip = tool == MotionEvent.TOOL_TYPE_ERASER
                    || (tool == MotionEvent.TOOL_TYPE_STYLUS && (buttons & eraserButtons) != 0);
            k.pointerDown(x, y, pressure(e, i), eraserTip);
        } else if (role(id) == null) {
            if (k.gesture == null && k.gestureEnabled && !k.minimized
                    && k.drawState != Styles.NOPEN) {
                touches.add(new Object[]{id, "gesture"});
                k.cancelLive();     // ilk parmağın çizgisi iptal
                k.gestureDown(x, y);
            } else {
                touches.add(new Object[]{id, "ignored"});
            }
        }
    }

    private void up(MotionEvent e, int i, float ox, float oy, boolean cancel) {
        int id = e.getPointerId(i);
        float x = e.getX(i) + ox, y = e.getY(i) + oy;
        String r = role(id);
        remove(id);
        if ("primary".equals(r)) {
            if (cancel) {
                k.abortPrimary(x, y);
                k.cancelLive();
            } else if (k.gesture == null) {
                k.pointerUp(x, y);
            } else {
                k.abortPrimary(x, y);
            }
        } else if ("gesture".equals(r)) {
            if (cancel) k.gestureCancel();
            else k.gestureUp();
        } else if ("secondary".equals(r)) {
            if (cancel) k.gestureCancel();
            else k.secondaryUp(x, y);
        }
    }
}
