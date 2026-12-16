package tr.yhysvm.fatihkalem;

import android.app.AlertDialog;
import android.app.Dialog;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * 2.1 araçları: Araçlar menüsündeki tüm komutlar (features.py FeaturesMixin).
 *
 * Python'da KalemWindow bu sınıftan türer; burada Kalem'e başvuru tutar.
 * Seçme, metin, lazer, kaybolan mürekkep, dolgu, ölçme araçları, spot ışığı,
 * büyüteç, sayaç, kura, ekran görüntüsü, sayfalar, kaydetme / açma / dışa
 * aktarma, paylaşım ve renk paleti burada bulunur.
 */
public class Features {
    static final String TAG = Kalem.TAG;

    public static final double VANISH_HOLD = 2.0;     // kaybolan mürekkep bu süre tam görünür
    public static final double VANISH_FADE = 1.5;     // sonra bu sürede söner
    static final long AUTOSAVE_MS = 60000;

    public final Kalem k;

    // ---- durum (Python _init_features) ----
    public String strokeMode = "normal";        // normal | dash | dot | arrow
    public final List<Overlay> overlays = new ArrayList<Overlay>();
    public Overlay activeOverlay = null;

    // Ölçme araçları 96 dpi'lik tahtaya göre tasarlandı (1 cm = 37.8 px). Yoğun
    // ekranlarda aynı fiziksel boyutta görünsünler diye araçlar kendi
    // koordinatlarında çalışır; ekran koordinatı = araç koordinatı * toolScale.
    private float toolScale() { return Math.max(1f, k.density); }
    private float[] toScreen(float[] b) {
        if (b == null) return null;
        float s = toolScale();
        float[] o = new float[b.length];
        for (int i = 0; i < b.length; i++) o[i] = b[i] * s;
        return o;
    }
    public float[] snapEdge = null;             // {ax, ay, bx, by} ya da null
    public final LaserTrail laser = new LaserTrail();
    final List<Vanish> vanishing = new ArrayList<Vanish>();
    private Runnable anim = null;
    /** Seçili nesneler (Stroke / TextItem / FillItem). */
    public List<Object> selection = new ArrayList<Object>();
    public String selMode = null;               // lasso | move | scale
    public List<Pt> lasso = null;
    private float[] selGrab = null;
    private Scene selBefore = null;
    private List<Object> selOrig = new ArrayList<Object>();
    public FileShare shareServer = null;
    private Dialog shareDialog = null;
    public Bitmap screenSnapshot = null;
    private final Set<String> pickedLots = new HashSet<String>();
    public boolean dirty = false;               // Python _dirty
    private boolean autosaveBusy = false;
    private boolean autosaveWarned = false;
    private boolean capturing = false;
    private boolean timerTap = false;
    private float tapX, tapY;
    private boolean stopped = false;
    private final Random random = new Random();
    private final Runnable autosaveTick;

    static final class Vanish {
        final Stroke s;
        final double end;

        Vanish(Stroke s, double end) {
            this.s = s;
            this.end = end;
        }
    }

    public Features(Kalem k) {
        this.k = k;
        autosaveTick = new Runnable() {
            @Override
            public void run() {
                if (stopped) return;
                if (Features.this.k.settings.getBool("Autosave") && dirty) autosaveNow(true);
                Features.this.k.handler.postDelayed(this, AUTOSAVE_MS);
            }
        };
        k.handler.postDelayed(autosaveTick, AUTOSAVE_MS);
    }

    /** Servis kapanırken zamanlayıcıları durdurur (Android'e özgü). */
    public void stop() {
        stopped = true;
        k.handler.removeCallbacks(autosaveTick);
        if (anim != null) {
            k.handler.removeCallbacks(anim);
            anim = null;
        }
        if (shareServer != null) {
            shareServer.stop();
            shareServer = null;
        }
        if (shareDialog != null) {
            try {
                shareDialog.dismiss();
            } catch (RuntimeException ignored) {
            }
            shareDialog = null;
        }
    }

    static float[] union(float[] a, float[] b) {
        if (a == null) return b;
        if (b == null) return a;
        return new float[]{Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[2], b[2]),
                Math.max(a[3], b[3])};
    }

    private int dp(float v) {
        return Math.round(v * k.density);
    }

    // ------------------------------------------------------- etkin araçlar
    public Set<String> activeTools() {
        Set<String> out = new HashSet<String>();
        out.add("stroke:" + strokeMode);
        if (k.settings.getBool("ShapeRecognition")) out.add("recognize");
        int s = k.drawState;
        if (s == Styles.SELECT) out.add("select");
        else if (s == Styles.TEXT) out.add("text");
        else if (s == Styles.LASER) out.add("laser");
        else if (s == Styles.VANISH) out.add("vanish");
        else if (s == Styles.FILL) out.add("fill");
        for (Overlay ov : overlays) out.add(ov.kind());
        if (shareServer != null) out.add("share");
        return out;
    }

    // ===================================================== Araçlar komutları
    public void performTool(String name) {
        if (name.startsWith("stroke:")) {
            strokeMode = name.split(":")[1];
            k.collapseSubmenus();
            if (k.drawState != Styles.PEN && k.drawState != Styles.VANISH) k.activatePen();
            k.queueDraw();
            return;
        }
        if (name.startsWith("recent:") || name.startsWith("palette:")) {
            swatchClicked(name);
            return;
        }
        Runnable fn = handlerFor(name);
        if (fn == null) return;
        boolean keepOpen = name.startsWith("page:");
        if (!keepOpen) k.collapseSubmenus();
        fn.run();
        k.queueDraw();
    }

    private Runnable handlerFor(final String name) {
        final String[] overlayKinds = {"ruler", "setsquare", "protractor", "compass", "spotlight",
                "magnifier", "timer"};
        for (final String kind : overlayKinds) {
            if (kind.equals(name)) {
                return new Runnable() {
                    @Override
                    public void run() {
                        toggleOverlay(kind);
                    }
                };
            }
        }
        final int state;
        if (name.equals("select")) state = Styles.SELECT;
        else if (name.equals("text")) state = Styles.TEXT;
        else if (name.equals("laser")) state = Styles.LASER;
        else if (name.equals("vanish")) state = Styles.VANISH;
        else if (name.equals("fill")) state = Styles.FILL;
        else state = -1;
        if (state >= 0) {
            return new Runnable() {
                @Override
                public void run() {
                    setToolState(state);
                }
            };
        }
        if (!Arrays.asList("recognize", "lots", "screenshot", "clear", "png", "pdf", "save",
                "open", "share", "page:prev", "page:next", "page:new", "page:delete").contains(name)) {
            return null;
        }
        return new Runnable() {
            @Override
            public void run() {
                if (name.equals("recognize")) toggleRecognition();
                else if (name.equals("lots")) showLotsDialog();
                else if (name.equals("screenshot")) screenshotToPage();
                else if (name.equals("clear")) clearPageConfirm();
                else if (name.equals("png")) exportPngDialog();
                else if (name.equals("pdf")) exportPdfDialog();
                else if (name.equals("save")) saveLessonDialog();
                else if (name.equals("open")) openLessonDialog();
                else if (name.equals("share")) toggleShare();
                else if (name.equals("page:prev")) goPage(k.book.index - 1);
                else if (name.equals("page:next")) goPage(k.book.index + 1);
                else if (name.equals("page:new")) newPage();
                else if (name.equals("page:delete")) deletePageConfirm();
            }
        };
    }

    private void setToolState(int state) {
        if (k.drawState == state) {
            k.activatePen();
            return;
        }
        k.cancelTriangle();
        k.placeLibraryItem();
        clearSelection();
        k.drawState = state;
        k.updateInputShape();
        k.queueDraw();
    }

    private void toggleRecognition() {
        k.settings.set("ShapeRecognition", !k.settings.getBool("ShapeRecognition"));
        k.settings.save();
    }

    // =========================================================== animasyon
    private void ensureAnim() {
        if (anim != null || stopped) return;
        anim = new Runnable() {
            @Override
            public void run() {
                if (stopped) {
                    anim = null;
                    return;
                }
                boolean busy = false;
                if (!laser.points.isEmpty()) {
                    float[] bb = laser.bbox();
                    busy = laser.prune();
                    k.queueBbox(bb);
                }
                if (!vanishing.isEmpty()) {
                    double now = TimerWidget.monotonic();
                    float[] d = null;
                    for (int i = vanishing.size() - 1; i >= 0; i--) {
                        Vanish v = vanishing.get(i);
                        d = union(d, v.s.bbox());
                        if (now >= v.end) vanishing.remove(i);
                    }
                    k.queueBbox(pad(d, 4));
                    busy = busy || !vanishing.isEmpty();
                }
                for (Overlay ov : new ArrayList<Overlay>(overlays)) {
                    if (ov instanceof TimerWidget) {
                        TimerWidget tw = (TimerWidget) ov;
                        if (tw.tick()) timerFinished();
                        if (tw.running() || tw.finished) {
                            k.queueBbox(toScreen(tw.bbox()));
                            busy = true;
                        }
                    }
                }
                if (!busy) {
                    anim = null;
                    k.updateInputShape();     // tuval gizlenebilir
                    return;
                }
                k.handler.postDelayed(this, 40);
            }
        };
        k.handler.postDelayed(anim, 40);
    }

    private static float[] pad(float[] b, float p) {
        if (b == null) return null;
        return new float[]{b[0] - p, b[1] - p, b[2] + p, b[3] + p};
    }

    private void timerFinished() {
        Tools.beep(3, 400);
    }

    // ======================================================= çizim kalıbı
    /** {x, y}: kalem çizgisinin başlangıcı (cetvel kenarına yapışma). */
    public float[] snapStart(float x, float y) {
        float s = toolScale();
        snapEdge = !overlays.isEmpty() ? Tools.snapPoint(x / s, y / s, overlays) : null;
        if (snapEdge != null) return toScreen(Tools.projectOn(snapEdge, x / s, y / s));
        return new float[]{x, y};
    }

    public float[] snapped(float x, float y) {
        float s = toolScale();
        if (snapEdge != null) return toScreen(Tools.projectOn(snapEdge, x / s, y / s));
        return new float[]{x, y};
    }

    /** Bitmiş kalem çizgisine ayarları uygular; eklenecek çizgileri döndürür. */
    public List<Stroke> finishStroke(Stroke s) {
        if (snapEdge == null) {
            if (k.settings.getBool("ShapeRecognition")) {
                List<Stroke> shaped = Recognize.recognizedStrokes(s);
                if (shaped != null && !shaped.isEmpty()) s = shaped.get(0);
            } else if (k.settings.getBool("SmoothInk") && !s.highlighter) {
                s = s.copyWithPoints(Recognize.smooth(s.points));
            }
        }
        snapEdge = null;
        List<Stroke> out;
        if (strokeMode.equals("dash")) out = Recognize.dashed(s);
        else if (strokeMode.equals("dot")) out = Recognize.dotted(s);
        else if (strokeMode.equals("arrow")) out = Recognize.withArrow(s);
        else out = Collections.singletonList(s);
        List<Stroke> result = new ArrayList<Stroke>();
        for (Stroke part : out) result.addAll(Recognize.chunk(part));
        return result;
    }

    public void markDirty() {
        dirty = true;
    }

    // ======================================================== kaybolan / lazer
    public void addVanishing(Stroke stroke) {
        vanishing.add(new Vanish(stroke, TimerWidget.monotonic() + VANISH_HOLD + VANISH_FADE));
        ensureAnim();
    }

    @SuppressWarnings("deprecation")
    public void drawVanishing(Canvas c) {
        if (vanishing.isEmpty()) return;
        double now = TimerWidget.monotonic();
        for (Vanish v : vanishing) {
            double left = v.end - now;
            double alpha = left > VANISH_FADE ? 1.0 : Math.max(0.0, left / VANISH_FADE);
            int a = (int) Math.round(alpha * 255);
            if (a <= 0) continue;
            float[] bb = pad(v.s.bbox(), 4);
            RectF r = new RectF(bb[0], bb[1], bb[2], bb[3]);
            int count;
            if (Build.VERSION.SDK_INT >= 21) count = c.saveLayerAlpha(r, a);
            else count = c.saveLayerAlpha(r, a, Canvas.ALL_SAVE_FLAG);
            Ink.renderStroke(c, v.s);
            c.restoreToCount(count);
        }
    }

    public void laserPoint(float x, float y) {
        laser.add(x, y);
        k.queueBbox(laser.bbox());
        ensureAnim();
    }

    /** Python: if self.laser.points: self.laser.draw(cr) */
    public void drawLaser(Canvas c) {
        if (!laser.points.isEmpty()) laser.draw(c);
    }

    // ================================================================ seçim
    public void clearSelection() {
        if (!selection.isEmpty() || lasso != null) {
            selection = new ArrayList<Object>();
            lasso = null;
            selMode = null;
            k.queueDraw();
        }
    }

    static float[] itemBbox(Object item) {
        if (item instanceof TextItem) return Render.textBbox((TextItem) item);
        if (item instanceof Stroke) return ((Stroke) item).bbox();
        if (item instanceof FillItem) return ((FillItem) item).bbox();
        return null;
    }

    public float[] selectionBbox() {
        float[] bb = null;
        for (Object it : selection) bb = union(bb, itemBbox(it));
        return bb;
    }

    /** {kutu x0, y0, x1, y1, ölçek x, y, sil x, y, kopyala x, y} ya da null. */
    private float[] selHandles() {
        float[] bb = selectionBbox();
        if (bb == null) return null;
        float x0 = bb[0], y0 = bb[1], x1 = bb[2], y1 = bb[3];
        float pad = 10;
        return new float[]{x0 - pad, y0 - pad, x1 + pad, y1 + pad,
                x1 + pad, y1 + pad,
                x1 + pad, y0 - pad,
                x0 - pad, y0 - pad};
    }

    public void selectPress(float x, float y) {
        float[] h = selHandles();
        if (h != null) {
            if (Math.hypot(x - h[6], y - h[7]) <= Tools.HANDLE) {
                deleteSelection();
                return;
            }
            if (Math.hypot(x - h[8], y - h[9]) <= Tools.HANDLE) {
                duplicateSelection();
                return;
            }
            float sx = h[4], sy = h[5];
            float bx0 = h[0], by0 = h[1], bx1 = h[2], by1 = h[3];
            if (Math.hypot(x - sx, y - sy) <= Tools.HANDLE + 4) {
                selMode = "scale";
                selGrab = new float[]{bx0 + 10, by0 + 10,
                        (float) Math.max(1.0, Math.hypot(sx - bx0, sy - by0)), x, y};
                selBefore = k.history().scene;
                selOrig = new ArrayList<Object>(selection);
                return;
            }
            if (bx0 <= x && x <= bx1 && by0 <= y && y <= by1) {
                selMode = "move";
                selGrab = new float[]{x, y};
                selBefore = k.history().scene;
                selOrig = new ArrayList<Object>(selection);
                return;
            }
        }
        selection = new ArrayList<Object>();
        selMode = "lasso";
        lasso = new ArrayList<Pt>();
        lasso.add(new Pt(x, y));
        k.queueDraw();
    }

    public void selectMove(float x, float y) {
        if ("lasso".equals(selMode)) {
            lasso.add(new Pt(x, y));
            float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
            for (Pt p : lasso) {
                x0 = Math.min(x0, p.x);
                y0 = Math.min(y0, p.y);
                x1 = Math.max(x1, p.x);
                y1 = Math.max(y1, p.y);
            }
            k.queueBbox(new float[]{x0 - 4, y0 - 4, x1 + 4, y1 + 4});
        } else if ("move".equals(selMode) || "scale".equals(selMode)) {
            if ("move".equals(selMode)) {
                applyTransform(x - selGrab[0], y - selGrab[1], 1f, null);
            } else {
                float ox = selGrab[0], oy = selGrab[1], d0 = selGrab[2];
                float d = (float) Math.max(10.0, Math.hypot(x - ox, y - oy));
                applyTransform(0f, 0f, d / d0, new Pt(ox, oy));
            }
        }
    }

    private Object transformItem(Object it, float dx, float dy, float scale, Pt origin) {
        if (it instanceof Stroke) {
            Stroke s = (Stroke) it;
            List<Pt> pts = new ArrayList<Pt>(s.points.size());
            if (origin == null) {
                for (Pt p : s.points) pts.add(new Pt(p.x + dx, p.y + dy, p.p));
            } else {
                float ox = origin.x, oy = origin.y;
                for (Pt p : s.points) {
                    pts.add(new Pt(ox + (p.x - ox) * scale, oy + (p.y - oy) * scale, p.p));
                }
            }
            return s.copyWithPoints(scale > 1.05f ? Ink.densify(pts) : pts);
        }
        if (it instanceof TextItem) return ((TextItem) it).moved(dx, dy, scale, origin);
        if (it instanceof FillItem) return ((FillItem) it).moved(dx, dy, scale, origin);
        return it;
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> repl(List<T> seq, Map<Object, Object> mapping) {
        List<T> out = new ArrayList<T>(seq.size());
        for (T i : seq) {
            Object m = mapping.get(i);
            out.add(m != null ? (T) m : i);
        }
        return out;
    }

    private void applyTransform(float dx, float dy, float scale, Pt origin) {
        Scene before = selBefore;
        float[] oldBb = selectionBbox();
        Map<Object, Object> mapping = new IdentityHashMap<Object, Object>();
        List<Object> moved = new ArrayList<Object>();
        for (Object it : selOrig) {
            Object t = transformItem(it, dx, dy, scale, origin);
            mapping.put(it, t);
            moved.add(t);
        }
        Scene nw = before.withStrokes(repl(before.strokes, mapping))
                .withTexts(repl(before.texts, mapping))
                .withFills(repl(before.fills, mapping));
        k.history().setWithoutHistory(nw);
        selection = moved;
        float[] d = union(oldBb, selectionBbox());
        if (d != null) d = pad(d, 40);
        k.rebuildBase(d);
        k.queueBbox(d);
    }

    public void selectRelease(float x, float y) {
        if ("lasso".equals(selMode)) {
            List<Pt> poly = lasso != null ? lasso : new ArrayList<Pt>();
            lasso = null;
            selMode = null;
            if (poly.size() < 3) {
                k.queueDraw();
                return;
            }
            Scene sc = k.history().scene;
            List<Object> chosen = new ArrayList<Object>();
            for (Stroke s : sc.strokes) {
                int n = 0, inside = 0;
                for (int i = 0; i < s.points.size(); i += 3) {
                    n++;
                    Pt p = s.points.get(i);
                    if (Scene.pointInPolygon(p.x, p.y, poly)) inside++;
                }
                if (inside >= Math.max(1.0, 0.6 * n)) chosen.add(s);
            }
            for (TextItem t : sc.texts) {
                float[] b = Render.textBbox(t);
                if (Scene.pointInPolygon((b[0] + b[2]) / 2, (b[1] + b[3]) / 2, poly)) chosen.add(t);
            }
            for (FillItem f : sc.fills) {
                float[] b = f.bbox();
                if (Scene.pointInPolygon((b[0] + b[2]) / 2, (b[1] + b[3]) / 2, poly)) chosen.add(f);
            }
            selection = chosen;
            k.queueDraw();
        } else if ("move".equals(selMode) || "scale".equals(selMode)) {
            Scene after = k.history().scene;
            if (after != selBefore) {
                k.history().setWithoutHistory(selBefore);
                k.history().commit(after);
                markDirty();
            }
            selMode = null;
            selBefore = null;
            k.sceneChanged();
        }
    }

    private static Set<Object> identitySet(List<Object> items) {
        Set<Object> ids = Collections.newSetFromMap(new IdentityHashMap<Object, Boolean>());
        ids.addAll(items);
        return ids;
    }

    private void deleteSelection() {
        Set<Object> ids = identitySet(selection);
        Scene sc = k.history().scene;
        List<Stroke> strokes = new ArrayList<Stroke>();
        for (Stroke s : sc.strokes) if (!ids.contains(s)) strokes.add(s);
        List<TextItem> texts = new ArrayList<TextItem>();
        for (TextItem t : sc.texts) if (!ids.contains(t)) texts.add(t);
        List<FillItem> fills = new ArrayList<FillItem>();
        for (FillItem f : sc.fills) if (!ids.contains(f)) fills.add(f);
        k.history().commit(sc.withStrokes(strokes).withTexts(texts).withFills(fills));
        markDirty();
        selection = new ArrayList<Object>();
        k.sceneChanged();
    }

    private void duplicateSelection() {
        List<Object> copies = new ArrayList<Object>();
        for (Object it : selection) copies.add(transformItem(it, 30, 30, 1f, null));
        Scene sc = k.history().scene;
        List<Stroke> strokes = new ArrayList<Stroke>(sc.strokes);
        List<TextItem> texts = new ArrayList<TextItem>(sc.texts);
        List<FillItem> fills = new ArrayList<FillItem>(sc.fills);
        for (Object c : copies) {
            if (c instanceof Stroke) strokes.add((Stroke) c);
            else if (c instanceof TextItem) texts.add((TextItem) c);
            else if (c instanceof FillItem) fills.add((FillItem) c);
        }
        k.history().commit(sc.withStrokes(strokes).withTexts(texts).withFills(fills));
        markDirty();
        selection = copies;
        k.sceneChanged();
    }

    public void drawSelection(Canvas c) {
        int blue = Tools.argb(0.9, 0.12, 0.47, 0.85);
        if (lasso != null && lasso.size() > 1) {
            Path p = new Path();
            p.moveTo(lasso.get(0).x, lasso.get(0).y);
            for (int i = 1; i < lasso.size(); i++) p.lineTo(lasso.get(i).x, lasso.get(i).y);
            Paint line = Tools.strokePaint(blue, 1.5f);
            line.setPathEffect(new DashPathEffect(new float[]{6, 4}, 0));
            c.drawPath(p, line);
        }
        float[] h = selHandles();
        if (h == null) return;
        float x0 = h[0], y0 = h[1], x1 = h[2], y1 = h[3];
        c.drawRect(x0, y0, x1, y1, Tools.fillPaint(Tools.argb(0.08, 0.12, 0.47, 0.85)));
        Paint line = Tools.strokePaint(blue, 1.5f);
        line.setPathEffect(new DashPathEffect(new float[]{6, 4}, 0));
        c.drawRect(x0, y0, x1, y1, line);
        Tools.handle(c, h[4], h[5], "radius");
        Tools.closeButton(c, h[6], h[7]);
        // kopyala düğmesi
        float cx = h[8], cy = h[9];
        c.drawCircle(cx, cy, 14, Tools.fillPaint(Tools.argb(0.95, 0.12, 0.47, 0.85)));
        Paint w = Tools.strokePaint(0xFFFFFFFF, 2);
        c.drawRect(cx - 6, cy - 4, cx - 6 + 8, cy - 4 + 9, w);
        c.drawRect(cx - 2, cy - 7, cx - 2 + 8, cy - 7 + 9, w);
    }

    // ================================================================ metin
    public void textPress(float x, float y) {
        Scene sc = k.history().scene;
        for (int i = sc.texts.size() - 1; i >= 0; i--) {
            TextItem t = sc.texts.get(i);
            float[] b = Render.textBbox(t);
            if (b[0] - 6 <= x && x <= b[2] + 6 && b[1] - 6 <= y && y <= b[3] + 6) {
                showTextDialog(x, y, t);
                return;
            }
        }
        showTextDialog(x, y, null);
    }

    static String rstrip(String s) {
        int end = s.length();
        while (end > 0 && Character.isWhitespace(s.charAt(end - 1))) end--;
        return s.substring(0, end);
    }

    public void showTextDialog(final float x, final float y, final TextItem existing) {
        AlertDialog.Builder b = k.dialogBuilder();
        Context ctx = b.getContext();
        b.setTitle(I18n.t("Metin yazın"));
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(12);
        box.setPadding(pad, pad, pad, pad);
        final EditText view = new EditText(ctx);
        view.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        view.setSingleLine(false);
        view.setMinLines(3);
        view.setGravity(Gravity.TOP | Gravity.LEFT);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        view.setText(existing != null ? existing.text : "");
        view.setSelection(view.getText().length());
        box.addView(view, new LinearLayout.LayoutParams(dp(480), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView lbl = new TextView(ctx);
        lbl.setText(I18n.t("Yazı boyutu"));
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        lbl.setPadding(0, 0, dp(12), 0);
        row.addView(lbl);
        final float startSize = existing != null ? existing.size : textSizeDefault();
        final NumberPicker size = numberPicker(ctx, 12, 160, 2, startSize);
        final boolean[] sizeChanged = {false};
        size.setOnValueChangedListener(new NumberPicker.OnValueChangeListener() {
            @Override
            public void onValueChange(NumberPicker picker, int oldVal, int newVal) {
                sizeChanged[0] = true;
            }
        });
        row.addView(size);
        box.addView(row);
        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(box);
        b.setView(scroll);
        b.setNegativeButton(I18n.t("Vazgeç"), null);
        if (existing != null) {
            b.setNeutralButton(I18n.t("Sil"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    Scene sc = k.history().scene;
                    List<TextItem> texts = new ArrayList<TextItem>();
                    for (TextItem t : sc.texts) if (t != existing) texts.add(t);
                    k.history().commit(sc.withTexts(texts));
                    markDirty();
                    k.sceneChanged();
                }
            });
        }
        final Runnable ok = new Runnable() {
            @Override
            public void run() {
                String text = rstrip(view.getText().toString());
                float sz = sizeChanged[0] ? 12 + 2 * size.getValue() : startSize;
                if (text.isEmpty()) return;
                Scene sc = k.history().scene;
                int color = existing != null ? existing.color : k.inkRgb();
                TextItem item = new TextItem(text, existing != null ? existing.x : x,
                        existing != null ? existing.y : y, sz, color);
                List<TextItem> texts = new ArrayList<TextItem>();
                for (TextItem t : sc.texts) if (t != existing) texts.add(t);
                texts.add(item);
                k.history().commit(sc.withTexts(texts));
                markDirty();
                k.sceneChanged();
            }
        };
        b.setPositiveButton(existing == null ? I18n.t("Ekle") : I18n.t("Kaydet"),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        ok.run();
                    }
                });
        final AlertDialog dlg = b.create();
        view.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent ev) {
                // Ctrl+Enter: ekle
                if ((keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER)
                        && ev.isCtrlPressed()) {
                    if (ev.getAction() == KeyEvent.ACTION_UP) {
                        ok.run();
                        dlg.dismiss();
                    }
                    return true;
                }
                return false;
            }
        });
        if (dlg.getWindow() != null) {
            dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        k.showDialog(dlg);
        view.requestFocus();
    }

    /** lo..hi (step adımla) seçici; değer = lo + step * getValue(). */
    private static NumberPicker numberPicker(Context ctx, int lo, int hi, int step, float value) {
        NumberPicker np = new NumberPicker(ctx);
        int n = (hi - lo) / step + 1;
        String[] shown = new String[n];
        for (int i = 0; i < n; i++) shown[i] = String.valueOf(lo + i * step);
        np.setMinValue(0);
        np.setMaxValue(n - 1);
        np.setDisplayedValues(shown);
        np.setWrapSelectorWheel(false);
        np.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        int idx = Math.round((value - lo) / step);
        np.setValue(Math.max(0, Math.min(n - 1, idx)));
        return np;
    }

    private int textSizeDefault() {
        int[] sizes = {32, 20, 26, 32, 40, 52, 72};
        return k.inkSize >= 1 && k.inkSize <= 6 ? sizes[k.inkSize] : 32;
    }

    // ================================================================ dolgu
    public void fillAt(float x, float y) {
        Scene sc = k.history().scene;
        double bestArea = 0;
        List<Pt> best = null;
        for (Stroke s : sc.strokes) {
            List<Pt> pts = s.points;
            if (pts.size() < 6) continue;
            double length = Recognize.pathLength(pts);
            Pt a = pts.get(0), z = pts.get(pts.size() - 1);
            double gap = Math.hypot(a.x - z.x, a.y - z.y);
            if (gap > Math.max(24.0, 0.15 * length)) continue;
            List<Pt> poly = new ArrayList<Pt>();
            for (int i = 0; i < pts.size(); i += 2) poly.add(new Pt(pts.get(i).x, pts.get(i).y));
            if (Scene.pointInPolygon(x, y, poly)) {
                double area = Scene.polygonArea(poly);
                if (best == null || area < bestArea) {
                    bestArea = area;
                    best = poly;
                }
            }
        }
        if (best == null) {
            Tools.beep();
            return;
        }
        FillItem item = new FillItem(best, k.inkRgb(), 0.45f);
        List<FillItem> fills = new ArrayList<FillItem>(sc.fills);
        fills.add(item);
        k.history().commit(sc.withFills(fills));
        markDirty();
        k.sceneChanged(item.bbox());
    }

    // ======================================================== ölçme araçları
    private void toggleOverlay(String kind) {
        for (Overlay ov : overlays) {
            if (ov.kind().equals(kind)) {
                overlays.remove(ov);
                if (ov == activeOverlay) activeOverlay = null;
                overlaysChanged();
                return;
            }
        }
        if (k.drawState == Styles.NOPEN || k.minimized) k.activatePen();
        final float ts = toolScale();
        float cx = k.W / 2f / ts, cy = k.H / 2f / ts;
        Overlay ov;
        if (kind.equals("ruler")) {
            ov = new Ruler(cx, cy);
        } else if (kind.equals("setsquare")) {
            ov = new SetSquare(cx - 150, cy - 150);
        } else if (kind.equals("protractor")) {
            ov = new Protractor(cx, cy + 120);
        } else if (kind.equals("compass")) {
            Compass c = new Compass(cx, cy);
            c.onArc = new Compass.ArcListener() {
                @Override
                public void onArc(List<Pt> points, boolean done) {
                    compassArc(points, done);
                }
            };
            ov = c;
        } else if (kind.equals("spotlight")) {
            ov = new Spotlight(k.W / ts, k.H / ts);
        } else if (kind.equals("magnifier")) {
            // Android'de diğer uygulamaların görüntüsü izinsiz alınamaz:
            // büyüteç çizimleri (ve varsa son ekran görüntüsünü) büyütür.
            Magnifier m = new Magnifier(cx, cy, new Magnifier.Source() {
                @Override
                public Bitmap[] layers() {
                    return new Bitmap[]{screenSnapshot, k.base};
                }
            });
            m.sourceScale = ts;
            ov = m;
        } else if (kind.equals("timer")) {
            ov = new TimerWidget(k.W / ts - 360, 40);
        } else {
            return;
        }
        overlays.add(ov);
        overlaysChanged();
        if (kind.equals("timer")) ensureAnim();
    }

    private void overlaysChanged() {
        k.updateInputShape();
        k.queueDraw();
    }

    private void compassArc(List<Pt> points, boolean done) {
        Styles.PenAttrs a = Styles.penAttributes(k.penStyle, k.inkSize);
        List<Pt> pts = new ArrayList<Pt>(points.size());
        float s = toolScale();
        for (Pt p : points) pts.add(new Pt(p.x * s, p.y * s, 0.5f));
        Stroke stroke = new Stroke(Ink.densify(pts), k.inkRgb(), a);
        float[] old = k.previewBbox();
        if (done) {
            k.preview = new ArrayList<Stroke>();
            k.commitShapes(Collections.singletonList(stroke));
            markDirty();
        } else {
            List<Stroke> pv = new ArrayList<Stroke>();
            pv.add(stroke);
            k.preview = pv;
            k.queueBbox(old);
            k.queueBbox(k.previewBbox());
        }
    }

    public boolean overlayPress(float sx, float sy) {
        float x = sx / toolScale(), y = sy / toolScale();
        boolean penLike = k.drawState == Styles.PEN || k.drawState == Styles.VANISH;
        for (int i = overlays.size() - 1; i >= 0; i--) {
            Overlay ov = overlays.get(i);
            if (penLike && ov.inEdgeZone(x, y)) return false;     // kenara yakın: cetvel boyunca çizim
            if (ov.hit(x, y)) {
                activeOverlay = ov;
                ov.press(x, y);
                // Sayacın boş yerine dokunma: süre ayarı (Android'e özgü)
                timerTap = ov instanceof TimerWidget && "move".equals(ov.mode);
                tapX = sx;
                tapY = sy;
                afterOverlayEvent(ov);
                return true;
            }
        }
        return false;
    }

    public void overlayMove(float sx, float sy) {
        Overlay ov = activeOverlay;
        if (ov == null) return;
        if (Math.hypot(sx - tapX, sy - tapY) > 12 * k.density) timerTap = false;
        float[] old = toScreen(ov.bbox());
        ov.move(sx / toolScale(), sy / toolScale());
        k.queueBbox(union(old, toScreen(ov.bbox())));
    }

    public void overlayRelease(float x, float y) {
        Overlay ov = activeOverlay;
        activeOverlay = null;
        if (ov != null) {
            ov.release(x / toolScale(), y / toolScale());
            afterOverlayEvent(ov);
            if (timerTap && ov instanceof TimerWidget && !ov.closed) {
                TimerWidget tw = (TimerWidget) ov;
                if (!tw.stopwatch && !tw.running()) showTimerDialog(tw);
            }
        }
        timerTap = false;
    }

    private void afterOverlayEvent(Overlay ov) {
        if (ov.closed) {
            overlays.remove(ov);
            activeOverlay = null;
            overlaysChanged();
        } else {
            k.queueBbox(toScreen(ov.bbox()));
            if (ov instanceof TimerWidget) ensureAnim();
            // El / kalemsiz modda dokunma pencereleri aracı izlesin
            if (!k.wantsFullInput()) k.updateInputShape();
        }
    }

    /** El / kalemsiz modda dokunma alması gereken alanlar: (x, y, w, h). */
    public List<float[]> overlayInputRects() {
        List<float[]> out = new ArrayList<float[]>();
        for (Overlay ov : overlays) {
            float[] b = toScreen(ov.bbox());
            out.add(new float[]{b[0], b[1], b[2] - b[0], b[3] - b[1]});
        }
        return out;
    }

    public void drawOverlays(Canvas c, boolean top) {
        float s = toolScale();
        c.save();
        c.scale(s, s);
        for (Overlay ov : overlays) {
            if ((ov instanceof Spotlight) == top) ov.draw(c);
        }
        c.restore();
    }

    /** Sayaç süresi (dakika : saniye). Python'da yok; dokunmatik için eklendi. */
    private void showTimerDialog(final TimerWidget tw) {
        AlertDialog.Builder b = k.dialogBuilder();
        Context ctx = b.getContext();
        b.setTitle(I18n.t("Sayaç süresi"));
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        int pad = dp(16);
        row.setPadding(pad, pad, pad, pad);
        int total = (int) Math.round(tw.duration);
        final NumberPicker min = numberPicker(ctx, 0, 180, 1, total / 60);
        final NumberPicker sec = numberPicker(ctx, 0, 59, 1, total % 60);
        sec.setWrapSelectorWheel(true);
        row.addView(min);
        TextView l1 = new TextView(ctx);
        l1.setText(" " + I18n.t("dk") + "   ");
        l1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        row.addView(l1);
        row.addView(sec);
        TextView l2 = new TextView(ctx);
        l2.setText(" " + I18n.t("sn"));
        l2.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        row.addView(l2);
        b.setView(row);
        b.setNegativeButton(I18n.t("Vazgeç"), null);
        b.setPositiveButton(I18n.t("Tamam"), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                int s = min.getValue() * 60 + sec.getValue();
                if (s <= 0) return;
                tw.duration = s;
                tw.reset();
                k.queueBbox(toScreen(tw.bbox()));
            }
        });
        k.showDialog(b.create());
    }

    // ================================================== ekran görüntüsü
    /** Yakalanan görüntü tamamen siyah mı? (örneklemeyle, hızlı) */
    static boolean looksBlank(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight();
        long n = (long) w * h;
        long step = Math.max(1, n / 4096);
        for (long i = 0; i < n; i += step) {
            int px = b.getPixel((int) (i % w), (int) (i / w));
            if ((px & 0xFFFFFF) != 0) return false;
        }
        return true;
    }

    private KalemService service() {
        return k.host instanceof KalemService ? (KalemService) k.host : null;
    }

    /** Ekranın görüntüsünü alıp arka plan sayfası yapar (üzerine yazılır). */
    public void screenshotToPage() {
        if (Build.VERSION.SDK_INT < 21) {
            showMessage(I18n.t("Ekran görüntüsü almak için Android 5.0 ya da üstü gerekir."), true);
            return;
        }
        if (capturing) return;
        if (k.drawState == Styles.NOPEN) k.activatePen();
        final KalemService svc = service();
        capturing = true;
        // Pencereyi kısa süre gizleyip alttaki ekranı yakala (izin penceresi de görünsün)
        if (svc != null) svc.setCaptureHidden(true);
        ScreenCaptureActivity.request(k.context, new ScreenCaptureActivity.Callback() {
            @Override
            public void onResult(final int resultCode, final Intent data) {
                k.handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (data == null) {      // vazgeçildi
                            capturing = false;
                            if (svc != null) svc.setCaptureHidden(false);
                            return;
                        }
                        if (svc != null) svc.setProjectionForeground(true);
                        ScreenCapture.capture(k.context, resultCode, data, k.handler,
                                new ScreenCapture.Done() {
                                    @Override
                                    public void onBitmap(Bitmap full) {
                                        if (svc != null) {
                                            svc.setProjectionForeground(false);
                                            svc.setCaptureHidden(false);
                                        }
                                        capturing = false;
                                        captured(full);
                                    }
                                });
                    }
                });
            }
        });
    }

    /** Tam ekran görüntüsünü tuval alanına kırpar, kaydeder ve sayfa yapar. */
    private void captured(final Bitmap full) {
        if (full == null) {
            Tools.beep();
            showMessage(I18n.t("Ekran görüntüsü alınamadı."), true);
            return;
        }
        final int ox = k.originX, oy = k.originY, w = k.W, h = k.H;
        final File d = new File(Config.dataHome(k.context), "Ekran Görüntüleri");
        new Thread(new Runnable() {
            @Override
            public void run() {
                Bitmap surf = null;
                String error = null;
                File path = null;
                try {
                    surf = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    Canvas c = new Canvas(surf);
                    c.drawColor(0xFF000000);
                    c.drawBitmap(full, -ox, -oy, null);
                    full.recycle();
                    if (looksBlank(surf)) {
                        surf.recycle();
                        surf = null;
                    } else {
                        d.mkdirs();
                        String base = new SimpleDateFormat("'Ekran' yyyy-MM-dd HH.mm.ss", Locale.US)
                                .format(new Date());
                        path = new File(d, base + ".png");
                        int n = 2;
                        while (path.exists()) {      // aynı saniyede ikinci görüntü
                            path = new File(d, base + " (" + n + ").png");
                            n++;
                        }
                        java.io.FileOutputStream out = new java.io.FileOutputStream(path);
                        try {
                            if (!surf.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                                throw new java.io.IOException("PNG");
                            }
                        } finally {
                            out.close();
                        }
                    }
                } catch (Throwable e) {
                    Log.e(TAG, "Ekran görüntüsü kaydedilemedi", e);
                    error = String.valueOf(e.getMessage());
                }
                final Bitmap shot = surf;
                final File saved = path;
                final String err = error;
                k.handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (err != null) {
                            showMessage(I18n.f("Kaydedilemedi: %s", err), true);
                            return;
                        }
                        if (shot == null || saved == null) {
                            Tools.beep();
                            showMessage(I18n.t("Ekran görüntüsü alınamadı."), true);
                            return;
                        }
                        screenSnapshot = shot;     // büyüteç de kullanır
                        Scene sc = k.history().scene;
                        List<String> bgs = new ArrayList<String>(sc.backgrounds);
                        bgs.add(saved.getAbsolutePath());
                        k.history().commit(sc.withBackgrounds(bgs));
                        markDirty();
                        k.sceneChanged();
                    }
                });
            }
        }, "ekran-goruntusu").start();
    }

    // ========================================================== temizleme
    private void confirm(String title, String text, String okLabel, final Runnable onOk) {
        AlertDialog.Builder b = k.dialogBuilder();
        b.setTitle(title);
        b.setMessage(text);
        b.setNegativeButton(I18n.t("Vazgeç"), null);
        b.setPositiveButton(okLabel != null ? okLabel : I18n.t("Sil"),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        onOk.run();
                    }
                });
        k.showDialog(b.create());
    }

    public void clearPageConfirm() {
        if (k.history().scene.isEmpty()) return;
        confirm(I18n.t("Tüm çizimler silinsin mi?"),
                I18n.t("Bu sayfadaki her şey silinir. Geri al ile geri getirebilirsiniz."), null,
                new Runnable() {
                    @Override
                    public void run() {
                        clearSelection();
                        k.history().commit(new Scene());
                        markDirty();
                        k.sceneChanged();
                    }
                });
    }

    // ============================================================ sayfalar
    public void pageSwitched() {
        k.cancelTriangle();
        clearSelection();
        k.base = null;
        k.sceneChanged();
    }

    public void goPage(int index) {
        k.placeLibraryItem();
        if (k.book.go(index)) pageSwitched();
    }

    public void newPage() {
        k.placeLibraryItem();
        if (k.book.newPage()) {
            markDirty();
            pageSwitched();
        }
    }

    public void deletePageConfirm() {
        Runnable del = new Runnable() {
            @Override
            public void run() {
                k.book.deletePage();
                markDirty();
                pageSwitched();
            }
        };
        if (!k.history().scene.isEmpty()) {
            confirm(I18n.t("Bu sayfa silinsin mi?"),
                    I18n.t("Bu sayfadaki her şey silinir. Geri al ile geri getirebilirsiniz."), null,
                    del);
            return;
        }
        del.run();
    }

    // ====================================================== renk paleti
    public void rememberColor(int rgb) {
        k.settings.addRecentColor(rgb);
        k.settings.save();
    }

    private void swatchClicked(String name) {
        if (name.equals("palette:add")) {
            String h = Config.rgbToHex(k.inkRgb());
            List<String> pal = new ArrayList<String>();
            for (String c : k.settings.getList("CustomPalette")) if (!c.equals(h)) pal.add(c);
            pal.add(h);
            while (pal.size() > 4) pal.remove(0);
            k.settings.set("CustomPalette", pal);
            k.settings.save();
            k.queueDraw();
            return;
        }
        String[] parts = name.split(":");
        List<String> lst = k.settings.getList(parts[0].equals("recent") ? "RecentColors" : "CustomPalette");
        int idx = Integer.parseInt(parts[1]);
        if (idx >= lst.size()) return;
        k.customRgb = Config.hexToRgb(lst.get(idx));
        k.colorNo = 7;
        k.collapseSubmenus();
        int s = k.drawState;
        if (!Styles.isShape(s) && s != Styles.VANISH && s != Styles.TEXT && s != Styles.FILL) {
            k.activatePen();
        }
        k.queueDraw();
    }

    public void removePaletteColor(String name) {
        String[] parts = name.split(":");
        String key = parts[0].equals("recent") ? "RecentColors" : "CustomPalette";
        List<String> lst = new ArrayList<String>(k.settings.getList(key));
        int idx = Integer.parseInt(parts[1]);
        if (idx < lst.size()) {
            lst.remove(idx);
            k.settings.set(key, lst);
            k.settings.save();
            k.queueDraw();
        }
    }

    // ================================================= bildirimler / dosyalar
    private void showMessage(String text, boolean error) {
        if (error) Log.e(TAG, text);
        AlertDialog.Builder b = k.dialogBuilder();
        b.setMessage(text);
        b.setPositiveButton(I18n.t("Tamam"), null);
        final AlertDialog d = b.create();
        k.showDialog(d);
        if (!error) {
            k.handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (d.isShowing()) d.dismiss();
                    } catch (RuntimeException ignored) {
                    }
                }
            }, 4000);
        }
    }

    /** "Kaydedildi: yol" ve Aç / Paylaş düğmeleri (mime null: yalnızca paylaş). */
    private void notifySaved(final File out, final String mime) {
        AlertDialog.Builder b = k.dialogBuilder();
        b.setMessage(I18n.f("Kaydedildi: %s", out.getPath()));
        b.setPositiveButton(I18n.t("Tamam"), null);
        if (mime != null) {
            b.setNeutralButton(I18n.t("Aç"), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    Intent i = new Intent(Intent.ACTION_VIEW);
                    i.setDataAndType(DosyaSaglayici.uriFor(k.context, out), mime);
                    startExternal(i, null);
                }
            });
        }
        b.setNegativeButton(I18n.t("Paylaş"), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                Uri uri = DosyaSaglayici.uriFor(k.context, out);
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType(mime != null ? mime : "application/octet-stream");
                i.putExtra(Intent.EXTRA_STREAM, uri);
                if (Build.VERSION.SDK_INT >= 16) {
                    i.setClipData(android.content.ClipData.newRawUri(out.getName(), uri));
                }
                startExternal(i, I18n.t("Paylaş"));
            }
        });
        k.showDialog(b.create());
    }

    /** Başka uygulama açar; kaplama üstte kalmasın diye kalemsiz moda geçilir. */
    private void startExternal(Intent i, String chooserTitle) {
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        Intent start = chooserTitle != null ? Intent.createChooser(i, chooserTitle) : i;
        start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            k.context.startActivity(start);
            if (!k.minimized && k.drawState != Styles.NOPEN) k.setNopen();
        } catch (ActivityNotFoundException e) {
            showMessage(I18n.t("Bu dosyayı açabilecek bir uygulama bulunamadı."), true);
        } catch (RuntimeException e) {
            Log.e(TAG, "Etkinlik açılamadı", e);
            showMessage(I18n.f("Dosya açılamadı: %s", e.getMessage()), true);
        }
    }

    /** Arka plan iş parçacıkları için ayrı (küçük LRU) görsel yükleyici. */
    static Render.ImageLoader threadLoader() {
        final Map<String, Bitmap> cache = new LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Bitmap> e) {
                return size() > 6;
            }
        };
        return new Render.ImageLoader() {
            @Override
            public Bitmap load(String path) {
                if (path == null) return null;
                if (cache.containsKey(path)) return cache.get(path);
                Bitmap b = null;
                try {
                    b = Kalem.decodeImage(path, 2048);
                } catch (Throwable e) {
                    Log.w(TAG, "görsel yüklenemedi: " + path, e);
                }
                cache.put(path, b);
                return b;
            }
        };
    }

    /** Klasörde olmayan bir ad: "ad.ext", "ad (2).ext", ... */
    static File uniqueFile(File dir, String name) {
        File f = new File(dir, name);
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        int n = 2;
        while (f.exists()) f = new File(dir, stem + " (" + n++ + ")" + ext);
        return f;
    }

    interface Job {
        File run() throws Exception;
    }

    interface JobDone {
        void ok(File out);
    }

    /** İşi arka planda yapar; sonucu ana iş parçacığında bildirir. */
    private void background(final String name, final Job job, final JobDone done) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                File out = null;
                Throwable err = null;
                try {
                    out = job.run();
                } catch (Throwable e) {
                    Log.e(TAG, name + " başarısız", e);
                    err = e;
                }
                final File o = out;
                final Throwable er = err;
                k.handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (stopped) return;
                        if (er != null) {
                            String msg = er.getMessage() != null ? er.getMessage() : er.toString();
                            showMessage(I18n.f("Kaydedilemedi: %s", msg), true);
                            done.ok(null);
                        } else {
                            done.ok(o);
                        }
                    }
                });
            }
        }, name).start();
    }

    public void exportPngDialog() {
        final Scene scene = k.history().scene;
        final int w = k.W, h = k.H;
        background("png", new Job() {
            @Override
            public File run() throws Exception {
                File path = uniqueFile(Lesson.exportHome(), Lesson.defaultName(".png"));
                return Lesson.exportPng(path, scene, w, h, threadLoader());
            }
        }, new JobDone() {
            @Override
            public void ok(File out) {
                if (out != null) notifySaved(out, "image/png");
            }
        });
    }

    private List<Scene> scenes() {
        List<Scene> out = new ArrayList<Scene>();
        for (History hst : k.book.pages) out.add(hst.scene);
        return out;
    }

    public void exportPdfDialog() {
        final List<Scene> scenes = scenes();
        final int w = k.W, h = k.H;
        background("pdf", new Job() {
            @Override
            public File run() throws Exception {
                File path = uniqueFile(Lesson.lessonsDir(), Lesson.defaultName(".pdf"));
                return Lesson.exportPdf(path, scenes, w, h, threadLoader());
            }
        }, new JobDone() {
            @Override
            public void ok(File out) {
                if (out != null) notifySaved(out, "application/pdf");
            }
        });
    }

    /** Dosya adından geçersiz karakterleri atar. */
    static String cleanName(String name) {
        String n = name.trim().replace('/', '_').replace('\\', '_').replace(':', '_');
        while (n.startsWith(".")) n = n.substring(1);
        return n;
    }

    public void saveLessonDialog() {
        AlertDialog.Builder b = k.dialogBuilder();
        Context ctx = b.getContext();
        b.setTitle(I18n.t("Dersi kaydet"));
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        box.setPadding(pad, pad, pad, 0);
        final EditText name = new EditText(ctx);
        name.setSingleLine(true);
        name.setInputType(InputType.TYPE_CLASS_TEXT);
        String def = Lesson.defaultName("");
        name.setText(def);
        name.setSelection(def.length());
        box.addView(name, new LinearLayout.LayoutParams(dp(420), ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView where = new TextView(ctx);
        where.setText(Lesson.lessonsDir().getPath());
        where.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        box.addView(where);
        b.setView(box);
        b.setNegativeButton(I18n.t("Vazgeç"), null);
        b.setPositiveButton(I18n.t("Kaydet"), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                String n = cleanName(name.getText().toString());
                if (n.isEmpty()) n = Lesson.defaultName("");
                if (!n.toLowerCase(Locale.ROOT).endsWith(Lesson.EXTENSION)) n += Lesson.EXTENSION;
                final File path = new File(Lesson.lessonsDir(), n);
                if (path.exists()) {
                    confirm(I18n.t("Dersi kaydet"),
                            I18n.f("\"%s\" zaten var. Üzerine yazılsın mı?", path.getName()),
                            I18n.t("Kaydet"), new Runnable() {
                                @Override
                                public void run() {
                                    saveLesson(path);
                                }
                            });
                } else {
                    saveLesson(path);
                }
            }
        });
        AlertDialog dlg = b.create();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        k.showDialog(dlg);
        name.requestFocus();
    }

    private void saveLesson(final File path) {
        k.placeLibraryItem();
        final Lesson.Snapshot snap = Lesson.snapshot(k.book);
        final Book book = k.book;
        final int w = k.W, h = k.H;
        dirty = false;
        background("ders-kaydet", new Job() {
            @Override
            public File run() throws Exception {
                return Lesson.saveLesson(path, snap, w, h);
            }
        }, new JobDone() {
            @Override
            public void ok(File out) {
                if (out == null) {
                    if (book == k.book) dirty = true;
                    return;
                }
                notifySaved(out, null);
            }
        });
    }

    public void openLessonDialog() {
        final List<File> files = new ArrayList<File>();
        for (File d : new File[]{Lesson.lessonsDir(), Lesson.autosaveDir()}) {
            File[] list = d.listFiles();
            if (list == null) continue;
            for (File f : list) {
                if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(Lesson.EXTENSION)) {
                    files.add(f);
                }
            }
        }
        final Map<File, Long> mtimes = new java.util.HashMap<File, Long>();
        for (File f : files) mtimes.put(f, f.lastModified());
        Collections.sort(files, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return mtimes.get(b).compareTo(mtimes.get(a));    // en yeni başta
            }
        });
        String[] names = new String[files.size() + 1];
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        for (int i = 0; i < files.size(); i++) {
            String n = files.get(i).getName();
            n = n.substring(0, n.length() - Lesson.EXTENSION.length());
            String when = fmt.format(new Date(mtimes.get(files.get(i))));
            names[i] = n.contains(when.replace(':', '.')) ? n : n + "  (" + when + ")";
        }
        names[files.size()] = I18n.t("Diğer...");
        AlertDialog.Builder b = k.dialogBuilder();
        b.setTitle(I18n.t("Ders aç"));
        b.setItems(names, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                if (which < files.size()) {
                    openLesson(files.get(which).getAbsolutePath());
                    return;
                }
                if (!k.minimized && k.drawState != Styles.NOPEN) k.setNopen();
                PickActivity.pick(k.context, "*/*", Lesson.lessonsDir(), new PickActivity.Callback() {
                    @Override
                    public void onPicked(final File f) {
                        k.handler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (f != null) openLesson(f.getAbsolutePath());
                            }
                        });
                    }
                });
            }
        });
        b.setNegativeButton(I18n.t("Vazgeç"), null);
        k.showDialog(b.create());
    }

    public void openLesson(final String path) {
        if (dirty && !k.settings.getBool("Autosave") && !k.book.isEmpty()) {
            confirm(I18n.t("Ders aç"),
                    I18n.t("Tahtadaki kaydedilmemiş çizimler kapanacak. Devam edilsin mi?"),
                    I18n.t("Aç"), new Runnable() {
                        @Override
                        public void run() {
                            loadLesson(path);
                        }
                    });
            return;
        }
        loadLesson(path);
    }

    private void loadLesson(final String path) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                Lesson.Loaded loaded = null;
                String err = null;
                try {
                    loaded = Lesson.loadLesson(new File(path));
                } catch (Throwable e) {
                    Log.e(TAG, "Ders açılamadı: " + path, e);
                    err = e.getMessage() != null ? e.getMessage() : e.toString();
                }
                final Lesson.Loaded l = loaded;
                final String er = err;
                k.handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (stopped) return;
                        if (l == null) {
                            showMessage(I18n.f("Açılamadı: %s", er), true);
                            return;
                        }
                        lessonLoaded(l.book);
                    }
                });
            }
        }, "ders-ac").start();
    }

    private void lessonLoaded(Book book) {
        k.placeLibraryItem();
        if (!k.book.isEmpty()) {
            // Mevcut tahta kaybolmasın: diske kaydedilir ve Geri Al ile
            // (temizlemede olduğu gibi) geri getirilebilir.
            if (k.settings.getBool("Autosave")) autosaveNow();
            k.clearedBook = k.book;
            k.unclearedBook = null;
        }
        k.book = book;
        if (k.minimized) k.toggleMinimized();
        pageSwitched();
    }

    // ============================================================ paylaşım
    public void toggleShare() {
        if (shareServer != null) {
            closeShare();
            return;
        }
        if (Share.localIp() == null) {
            showMessage(I18n.t("Ağ bağlantısı bulunamadı."), true);
            return;
        }
        final List<Scene> scenes = scenes();
        final int w = k.W, h = k.H;
        final File d = new File(k.context.getCacheDir(), "paylasim");
        final FileShare[] server = {null};
        final String[] url = {null};
        background("paylasim", new Job() {
            @Override
            public File run() throws Exception {
                d.mkdirs();
                File path = new File(d, new SimpleDateFormat("'Ders' yyyy-MM-dd'.pdf'", Locale.US)
                        .format(new Date()));
                Lesson.exportPdf(path, scenes, w, h, threadLoader());
                FileShare fs = new FileShare(path);
                try {
                    url[0] = fs.start();
                    if (url[0] == null) throw new java.io.IOException(I18n.t("Paylaşım başlatılamadı."));
                } catch (Exception e) {
                    fs.stop();
                    throw e;
                }
                server[0] = fs;
                return path;
            }
        }, new JobDone() {
            @Override
            public void ok(File out) {
                if (out == null || server[0] == null) return;
                if (shareServer != null) shareServer.stop();
                shareServer = server[0];
                showShareDialog(url[0]);
                k.queueDraw();
            }
        });
    }

    private void closeShare() {
        if (shareServer != null) {
            shareServer.stop();
            shareServer = null;
        }
        Dialog d = shareDialog;
        shareDialog = null;
        if (d != null) {
            try {
                d.dismiss();
            } catch (RuntimeException ignored) {
            }
        }
        k.queueDraw();
    }

    private void showShareDialog(String url) {
        final boolean[][] matrix = Qr.encode(url);
        AlertDialog.Builder b = k.dialogBuilder();
        Context ctx = b.getContext();
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = dp(18);
        box.setPadding(pad, pad, pad, pad);
        TextView title = new TextView(ctx);
        title.setText(I18n.t("Telefonunuzla QR kodu okutun"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        box.addView(title);
        View area = new View(ctx) {
            @Override
            protected void onDraw(Canvas c) {
                Qr.draw(c, matrix, 0, 0, Math.min(getWidth(), getHeight()));
            }
        };
        int side = Math.min(dp(300), (int) (Math.min(k.W, k.H) * 0.55f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(side, side);
        lp.topMargin = dp(10);
        lp.bottomMargin = dp(10);
        box.addView(area, lp);
        TextView lbl = new TextView(ctx);
        lbl.setText(I18n.t("Aynı ağdaki cihazlar bu adresten indirebilir:"));
        lbl.setGravity(Gravity.CENTER);
        box.addView(lbl);
        TextView link = new TextView(ctx);
        link.setText(url);
        link.setTypeface(Typeface.MONOSPACE);
        link.setGravity(Gravity.CENTER);
        if (Build.VERSION.SDK_INT >= 11) link.setTextIsSelectable(true);
        box.addView(link);
        Button stop = new Button(ctx);
        stop.setText(I18n.t("Paylaşımı durdur"));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        slp.topMargin = dp(10);
        box.addView(stop, slp);
        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(box);
        b.setView(scroll);
        b.setTitle(I18n.t("Paylaş"));
        final AlertDialog d = b.create();
        d.setCanceledOnTouchOutside(false);
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeShare();
            }
        });
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface di) {
                if (shareDialog == d) closeShare();
            }
        });
        shareDialog = d;
        k.showDialog(d);
    }

    // ================================================================ kura
    public void showLotsDialog() {
        AlertDialog.Builder b = k.dialogBuilder();
        Context ctx = b.getContext();
        b.setTitle(I18n.t("Kura çek"));
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(14);
        box.setPadding(pad, pad, pad, pad);
        TextView l1 = new TextView(ctx);
        l1.setText(I18n.t("Öğrenci listesi (her satıra bir isim)"));
        box.addView(l1);
        final EditText view = new EditText(ctx);
        view.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        view.setSingleLine(false);
        view.setGravity(Gravity.TOP | Gravity.LEFT);
        view.setMinLines(4);
        view.setMaxLines(8);
        view.setVerticalScrollBarEnabled(true);
        view.setText(k.settings.getString("StudentList"));
        box.addView(view, new LinearLayout.LayoutParams(dp(460), ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView l2 = new TextView(ctx);
        l2.setText(I18n.t("ya da numara aralığı"));
        l2.setPadding(0, 0, dp(8), 0);
        row.addView(l2);
        final EditText rng = new EditText(ctx);
        rng.setSingleLine(true);
        rng.setInputType(InputType.TYPE_CLASS_PHONE);
        rng.setText(k.settings.getString("LotRange"));
        row.addView(rng, new LinearLayout.LayoutParams(dp(120), ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(row);
        final CheckBox noRepeat = new CheckBox(ctx);
        noRepeat.setText(I18n.t("Seçilenleri tekrar seçme"));
        noRepeat.setChecked(true);
        box.addView(noRepeat);
        final TextView result = new TextView(ctx);
        result.setGravity(Gravity.CENTER);
        result.setTextSize(TypedValue.COMPLEX_UNIT_SP, 48);
        result.setTypeface(Typeface.DEFAULT_BOLD);
        result.setSingleLine(true);
        box.addView(result, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(110)));
        Button btn = new Button(ctx);
        btn.setText(I18n.t("Çek"));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        box.addView(btn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56)));
        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(box);
        b.setView(scroll);
        b.setPositiveButton(I18n.t("Kapat"), null);
        final AlertDialog dlg = b.create();
        dlg.setCanceledOnTouchOutside(false);
        final Runnable[] spinner = {null};

        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                k.settings.set("StudentList", view.getText().toString());
                k.settings.set("LotRange", rng.getText().toString());
                k.settings.save();
                List<String> pool = lotCandidates(view.getText().toString(), rng.getText().toString());
                if (noRepeat.isChecked()) {
                    List<String> left = new ArrayList<String>();
                    for (String c : pool) if (!pickedLots.contains(c)) left.add(c);
                    if (left.isEmpty()) {
                        pickedLots.clear();
                        left = pool;
                    }
                    pool = left;
                }
                if (pool.isEmpty()) return;
                final List<String> fpool = pool;
                final String winner = pool.get(random.nextInt(pool.size()));
                pickedLots.add(winner);
                final int[] steps = {0};
                if (spinner[0] != null) k.handler.removeCallbacks(spinner[0]);   // art arda basışlar üst üste binmesin
                spinner[0] = new Runnable() {
                    @Override
                    public void run() {
                        steps[0]++;
                        if (steps[0] >= 14) {
                            spinner[0] = null;
                            showLot(result, winner, true);
                            return;
                        }
                        showLot(result, fpool.get(random.nextInt(fpool.size())), false);
                        k.handler.postDelayed(this, 70);
                    }
                };
                k.handler.postDelayed(spinner[0], 70);
            }
        });
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                if (spinner[0] != null) {
                    k.handler.removeCallbacks(spinner[0]);
                    spinner[0] = null;
                }
            }
        });
        if (dlg.getWindow() != null) {
            dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        k.showDialog(dlg);
    }

    private static void showLot(TextView result, String text, boolean fin) {
        result.setTextColor(fin ? 0xFFF05A28 : 0xFF525252);
        result.setText(text);
    }

    /** Öğrenci listesi; boşsa "a-b" numara aralığı (en çok 1000 sayı). */
    static List<String> lotCandidates(String students, String range) {
        List<String> names = new ArrayList<String>();
        for (String n : students.split("\\r?\\n|\\r")) {
            String s = n.trim();
            if (!s.isEmpty()) names.add(s);
        }
        if (!names.isEmpty()) return names;
        String text = range.replace(" ", "");
        String[] parts = text.split("-", -1);
        List<String> out = new ArrayList<String>();
        if (parts.length != 2) return out;
        try {
            int a = Integer.parseInt(parts[0].trim()), b = Integer.parseInt(parts[1].trim());
            if (a > b) {
                int t = a;
                a = b;
                b = t;
            }
            for (int i = a; i <= Math.min(b, a + 999); i++) out.add(String.valueOf(i));
        } catch (NumberFormatException e) {
            return new ArrayList<String>();
        }
        return out;
    }

    // ======================================================= otomatik kayıt
    public void autosaveNow() {
        autosaveNow(false);
    }

    /**
     * Dersi otomatik kayıt klasörüne yazar.
     *
     * background=true (60 sn'lik zamanlayıcı) yazmayı ayrı iş parçacığında
     * yapar; çizim takılmaz. Temizleme/çıkışta eşzamanlı yazılır.
     * Sahneler değiştirilemez olduğundan anlık görüntü güvenle paylaşılır.
     */
    public void autosaveNow(boolean background) {
        if (background && autosaveBusy) return;
        final Book book = k.book;
        final Lesson.Snapshot snap = Lesson.snapshot(book);
        final String name = book.autosaveName;
        final int width = k.W, height = k.H;
        dirty = false;        // bundan sonraki değişiklikler tekrar işaretler
        if (!background) {
            Lesson.Saved r = null;
            Throwable err = null;
            try {
                r = Lesson.autosave(snap, width, height, 30, name);
            } catch (Throwable e) {      // disk dolu, salt okunur vb.
                Log.e(TAG, "Otomatik kayıt başarısız", e);
                err = e;
            }
            autosaveDone(book, r, err);
            return;
        }
        autosaveBusy = true;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                Lesson.Saved r = null;
                Throwable err = null;
                try {
                    r = Lesson.autosave(snap, width, height, 30, name);
                } catch (Throwable e) {
                    Log.e(TAG, "Otomatik kayıt başarısız", e);
                    err = e;
                }
                final Lesson.Saved fr = r;
                final Throwable fe = err;
                k.handler.post(new Runnable() {
                    @Override
                    public void run() {
                        autosaveDone(book, fr, fe);
                    }
                });
            }
        }, "otomatik-kayit");
        t.setDaemon(true);
        t.start();
    }

    private void autosaveDone(Book book, Lesson.Saved result, Throwable error) {
        autosaveBusy = false;
        if (result != null) book.autosaveName = result.name;
        if (error != null) {
            if (book == k.book) dirty = true;
            if (!autosaveWarned && !stopped) {
                autosaveWarned = true;
                showMessage(I18n.f("Otomatik kayıt yapılamadı: %s",
                        error.getMessage() != null ? error.getMessage() : error.toString()), true);
            }
        } else {
            autosaveWarned = false;
        }
    }

    // ============================================================ güncelleme
    public void newVersionAvailable(final String tag, final String url) {
        postUpdateNotification(tag, url);
        AlertDialog.Builder b = k.dialogBuilder();
        b.setTitle("Fatih Kalem");
        b.setMessage(I18n.f("Yeni bir sürüm var: %s", tag));
        b.setNegativeButton(I18n.t("Kapat"), null);
        b.setNeutralButton(I18n.t("Bu sürümü atla"), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                k.settings.set("DismissedVersion", tag);
                k.settings.save();
                cancelUpdateNotification();
            }
        });
        b.setPositiveButton(I18n.t("İndirme sayfasını aç"), new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    k.context.startActivity(i);
                    if (!k.minimized && k.drawState != Styles.NOPEN) k.setNopen();
                    cancelUpdateNotification();
                } catch (RuntimeException e) {      // tarayıcı yok
                    Log.w(TAG, "show_uri: " + e);
                    showMessage(I18n.f("Bağlantı açılamadı: %s", url), true);
                }
            }
        });
        k.showDialog(b.create());
    }

    static final int UPDATE_NOTIF_ID = 2;

    @SuppressWarnings("deprecation")
    private void postUpdateNotification(String tag, String url) {
        try {
            NotificationManager nm = (NotificationManager) k.context.getSystemService(
                    Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            int piFlags = Build.VERSION.SDK_INT >= 23 ? 0x04000000 /* FLAG_IMMUTABLE */ : 0;
            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent pi = PendingIntent.getActivity(k.context, 3, view, piFlags);
            Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(k.context, KalemService.CHANNEL)
                    : new Notification.Builder(k.context);
            nb.setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("Fatih Kalem")
                    .setContentText(I18n.f("Yeni bir sürüm var: %s", tag))
                    .setContentIntent(pi)
                    .setAutoCancel(true);
            nm.notify(UPDATE_NOTIF_ID, Build.VERSION.SDK_INT >= 16 ? nb.build() : nb.getNotification());
        } catch (RuntimeException e) {
            Log.w(TAG, "güncelleme bildirimi gösterilemedi", e);
        }
    }

    private void cancelUpdateNotification() {
        try {
            NotificationManager nm = (NotificationManager) k.context.getSystemService(
                    Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(UPDATE_NOTIF_ID);
        } catch (RuntimeException ignored) {
        }
    }
}
