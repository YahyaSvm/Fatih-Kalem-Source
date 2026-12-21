package tr.yhysvm.fatihkalem;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.media.ExifInterface;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Window;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Fatih Kalem ana denetleyicisi (window.py KalemWindow'un GTK dışındaki her şeyi).
 *
 *  * El modu (küçültülmüş): yalnızca küçük menü görünür, dokunmalar alttaki
 *    uygulamalara geçer (tuval penceresi FLAG_NOT_TOUCHABLE).
 *  * Kalem modu: dokunma/kalem/fare ile çizim, silgi, şekiller, perde,
 *    kütüphane görselleri ve arka plan sayfaları.
 *  * Kalemsiz mod (NoPen): çizimler ekranda kalır ama dokunmalar geçer.
 *
 * Koordinatlar tuval penceresine göredir (piksel). Pencereler KalemService'te.
 */
public final class Kalem {
    static final String TAG = "FatihKalem";

    public static final int LONG_PRESS_MS = 650;
    public static final float GESTURE_RADIUS = 125f;
    public static final int TICK_MS = 15;

    /** Pencereleri yöneten taraf (KalemService). */
    public interface Host {
        /** Tüm görünümleri yeniden çiz (Python queue_draw). */
        void queueDraw();

        /** Tuvalin bir bölgesini yeniden çiz (queue_draw_area). */
        void queueDrawArea(int x, int y, int w, int h);

        /** Dokunma alanları / pencereler değişti (_update_input_shape). */
        void updateInputShape();

        /** Pencereleri kapat, servisi durdur. */
        void quit();

        /** Kaplama pencere türü (TYPE_APPLICATION_OVERLAY / TYPE_PHONE). */
        int overlayType();
    }

    /** Seçilen görselin yolu (vazgeçilirse null). */
    public interface PathCallback {
        void onPath(String path);
    }

    public final Context context;
    public final Settings settings;
    public final Host host;
    public final Handler handler = new Handler(Looper.getMainLooper());
    public final float density;       // max(1, displayMetrics.density)

    public Book book = new Book();                // çok sayfalı tahta
    public Book clearedBook = null;   // el moduna geçerken temizlenen ders (Geri Al)
    public Book unclearedBook = null; // Geri Al'dan sonra Yinele için

    // ---- durum (orijinal alan adları yorumda) ----
    public int penStyle;              // PenStyle
    public int activeTab;             // ActiveTab
    public int colorNo;               // ColorNo
    public int customRgb;
    public int inkSize;               // InkSize
    public int drawState = Styles.PEN;        // DrawState
    public int stateBefore = Styles.PEN;      // DrawStateBeforeAction
    public Eraser eraser;
    public int eraserNo = 2;
    public boolean minimized = true;          // isMinimized
    public String shownSubmenu = null;        // ShownSubMenu
    public boolean submenuLeft = false;       // isLeftSubMenu
    public List<String> favourites;
    public boolean gestureEnabled;
    public float menuScale;                   // MenuSize (0 ise otomatik) x yoğunluk
    public String submenuSide;
    public int W = 1, H = 1;
    /** Tuval penceresinin ekrandaki sol üst köşesi. */
    public int originX = 0, originY = 0;

    public final Toolbar toolbar;
    public Mover mover = null;

    // Etkileşim durumu
    public Stroke live = null;        // çizilmekte olan Stroke
    public int liveDrawn = 0;
    public List<Stroke> preview = new ArrayList<Stroke>();   // şekil önizleme çizgileri
    public Pt pStart = null;
    public Pt[] triangle = null;      // [p1, p2] ikinci adımda
    public float[] curtainSel = null; // perde seçimi (x0, y0, x1, y1)
    public boolean erasing = false;
    public Scene eraseBefore = null;
    public Pt lastEraserPt = null;
    public Pt eraserCursor = null;
    public LibraryItem libItem = null;        // düzenlenen kütüphane görseli
    LibOrig libOrig = null;                   // yeniden seçildiyse (sıra, ilk hâli)
    public String libMode = null;             // 'move' | 'resize' | 'rotate'
    double[] libGrab = null;
    public Gesture gesture = null;
    GestureAnim gestureAnim = null;
    private Runnable gestureFade = null;
    Drag drag = null;                         // menü sürükleme
    PressTarget pressTarget = null;
    private Runnable longPress = null;
    public boolean longPressFired = false;
    final Map<String, Long> sideHiddenUntil = new LinkedHashMap<String, Long>();
    private boolean eraserTipRestore = false;
    private long lastSideClick = 0;
    public boolean firstRun = true;
    public Float fading = null;
    public final boolean composited = true;   // Android kaplamaları her zaman saydam

    public Bitmap base = null;        // sahne önbelleği
    Bitmap liveSurface = null;
    private final LinkedHashMap<String, Bitmap> imageCache =
            new LinkedHashMap<String, Bitmap>(16, 0.75f, true);   // yol -> görsel (LRU)
    private static final Bitmap MISSING = Bitmap.createBitmap(1, 1, Bitmap.Config.ALPHA_8);
    private final long cacheLimit;
    private Runnable moverTick = null;

    public final Features features;

    public final Render.ImageLoader loader = new Render.ImageLoader() {
        @Override
        public Bitmap load(String path) {
            return loadPicture(path);
        }
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    // ------------------------------------------------------- küçük kayıtlar
    public static final class Gesture {
        public float sx, sy, px, py;
        public String shown;     // baskın yön
        public float dist;
        public String dir;       // tamamlanan yön ya da null
        public float opacity;
    }

    static final class GestureAnim {
        final String name;
        final float x, y;
        final long t0;

        GestureAnim(String name, float x, float y, long t0) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.t0 = t0;
        }
    }

    static final class Drag {
        float dx, dy;
        final List<float[]> hist = new ArrayList<float[]>();   // {t ms, x, y}
    }

    static final class PressTarget {
        final String kind;      // side | button | submenu | overlay | canvas
        final String name;
        final float x, y;

        PressTarget(String kind, String name, float x, float y) {
            this.kind = kind;
            this.name = name;
            this.x = x;
            this.y = y;
        }
    }

    static final class LibOrig {
        final int index;
        final LibraryItem original;
        final Scene scene;

        LibOrig(int index, LibraryItem original, Scene scene) {
            this.index = index;
            this.original = original;
            this.scene = scene;
        }
    }

    // ================================================================ kurulum
    public Kalem(Context context, Settings settings, Host host) {
        this.context = context;
        this.settings = settings;
        this.host = host;
        this.density = Math.max(1f, context.getResources().getDisplayMetrics().density);
        penStyle = clampInt(settings.getInt("PenStyle"), 0, 2);
        activeTab = penStyle;
        colorNo = clampInt(settings.getInt("ColorNo"), 1, 7);
        customRgb = Config.hexToRgb(settings.getString("InkColor"));
        inkSize = clampInt(settings.getInt("InkSize"), 1, 6);
        int[] es = Styles.ERASER_SIZES[2];
        eraser = new Eraser(es[0], es[1]);
        favourites = new ArrayList<String>(settings.getList("Favourites"));
        gestureEnabled = settings.getBool("isGestureEnabled");
        menuScale = menuSize() * density;
        submenuSide = settings.getString("SubmenuSide");
        Styles.setColorblind(settings.getBool("ColorBlindPalette"));
        sideHiddenUntil.put("left", 0L);
        sideHiddenUntil.put("right", 0L);
        long max = Runtime.getRuntime().maxMemory();
        cacheLimit = Math.min(200L * 1024 * 1024, Math.max(8L * 1024 * 1024, max / 4));
        toolbar = new Toolbar(this);
        features = new Features(this);
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** Geçerli sayfanın geri al / yinele geçmişi. */
    public History history() {
        return book.current();
    }

    /** Tuval boyutu değişti (SetWindowSize / _fit_to_monitor). */
    public void fitToMonitor(int w, int h) {
        boolean first = W <= 1;
        W = Math.max(1, w);
        H = Math.max(1, h);
        base = null;
        liveSurface = null;
        if (first) {
            afterRealize();
        }
        toolbar.clamp(W, H);
        host.updateInputShape();
        queueDraw();
    }

    private void afterRealize() {
        placeToolbarAtStart();
        final int w = W, h = H;
        // Sayfa şablonları eski cihazlarda açılışı yavaşlatmasın
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Papers.ensurePapers(context, w, h);
                    Lesson.pruneImageCache();
                } catch (Throwable e) {
                    Log.e(TAG, "Sayfa şablonları üretilemedi", e);
                }
            }
        }, "sayfalar");
        t.setDaemon(true);
        t.start();
    }

    private void placeToolbarAtStart() {
        if (settings.getBool("isStartupPositionDefault")) {
            float h = menuScale * Toolbar.expandedHeight(favourites.size());
            toolbar.setBorderPos(8, (H - h) / 3f);
        } else {
            toolbar.setBorderPos(settings.getInt("Left"), settings.getInt("Top"));
        }
        toolbar.clamp(W, H);
    }

    /** Bildirimdeki "Göster": menüyü başlangıç yerine getirir. */
    public void showMenu() {
        cancelMover();
        placeToolbarAtStart();
        host.updateInputShape();
        queueDraw();
    }

    // ============================================================ yardımcılar
    public void queueDraw() {
        host.queueDraw();
    }

    public void queueDrawArea(float x, float y, float w, float h) {
        host.queueDrawArea((int) x, (int) y, (int) w, (int) h);
    }

    void updateInputShape() {
        host.updateInputShape();
    }

    public int inkRgb() {
        return Styles.colorFor(penStyle, colorNo, customRgb);
    }

    public String penButtonImage() {
        return Styles.penImageName(penStyle, colorNo, drawState == Styles.NOPEN);
    }

    public String tickTarget() {
        if (drawState == Styles.PEN) return "pen";
        if (drawState == Styles.ERASER) return "eraser";
        if (Styles.isShape(drawState)) return "shape";
        if (Styles.isToolState(drawState)) return "tools";
        return null;
    }

    public String favImage(String tag) {
        if (tag.equals("Undo") && !canUndo()) return "favgrayedundo";
        if (tag.equals("Redo") && !canRedo()) return "favgrayedredo";
        String name = "fav" + tag;
        return Res.hasImage(name) ? name : "favline";
    }

    public Set<String> activeTools() {
        return features.activeTools();
    }

    /** Ekranın tamamı dokunma almalı mı? (yoksa dokunmalar geçer) */
    public boolean wantsFullInput() {
        if (minimized) return false;
        if (drawState == Styles.NOPEN) {
            if (curtainSel != null || libItem != null || gesture != null) return true;
            for (Overlay o : features.overlays) if (o.takesInputEverywhere()) return true;
            return false;
        }
        return true;
    }

    /** Tuval penceresinde gösterilecek bir şey var mı? (yoksa gizlenir) */
    public boolean canvasVisible() {
        return !minimized || !history().scene.isEmpty() || !features.overlays.isEmpty()
                || fading != null || gestureAnim != null || libItem != null || live != null;
    }

    /** Yan oklar: {side, x, y, w, h}; side 0 sol, 1 sağ. */
    public List<float[]> sideArrowRects() {
        List<float[]> out = new ArrayList<float[]>();
        if (!settings.getBool("isSideArrowsEnabled")) return out;
        long now = SystemClock.uptimeMillis();
        float aw = 40 * density, ah = 43 * density;
        if (now >= sideHiddenUntil.get("left")) out.add(new float[]{0, 0, H - ah, aw, ah});
        if (now >= sideHiddenUntil.get("right")) out.add(new float[]{1, W - aw, H - ah, aw, ah});
        return out;
    }

    /** Menü penceresinin kapladığı alan (x, y, w, h); Toolbar.bounds birleşimi. */
    public float[] menuRect() {
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (float[] r : toolbar.bounds()) {
            x0 = Math.min(x0, r[0]);
            y0 = Math.min(y0, r[1]);
            x1 = Math.max(x1, r[0] + r[2]);
            y1 = Math.max(y1, r[1] + r[3]);
        }
        return new float[]{x0, y0, x1 - x0, y1 - y0};
    }

    // ========================================================== sahne çizimi
    /** Görsel yükleyici (LRU önbellekli). Yüklenemezse null. */
    public Bitmap loadPicture(String path) {
        if (path == null) return null;
        Bitmap b = imageCache.get(path);
        if (b == MISSING) return null;      // yüklenemeyeni her çizimde yeniden deneme
        if (b != null) return b;
        try {
            b = decodeImage(path, 2048);
        } catch (Throwable e) {
            Log.w(TAG, "görsel yüklenemedi: " + path, e);
            b = null;
        }
        if (b == null) {
            imageCache.put(path, MISSING);
            return null;
        }
        imageCache.put(path, b);
        trimImageCache();
        return b;
    }

    /** Görseli (EXIF yönüyle) en çok maxSide piksel olacak şekilde çözer. */
    static Bitmap decodeImage(String path, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        if (o.outWidth <= 0 || o.outHeight <= 0) return null;
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / sample > maxSide) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        Bitmap b = BitmapFactory.decodeFile(path, o2);
        if (b == null) return null;
        int deg = 0;
        String low = path.toLowerCase(Locale.US);
        if (low.endsWith(".jpg") || low.endsWith(".jpeg")) {
            try {
                int or = new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL);
                if (or == ExifInterface.ORIENTATION_ROTATE_90) deg = 90;
                else if (or == ExifInterface.ORIENTATION_ROTATE_180) deg = 180;
                else if (or == ExifInterface.ORIENTATION_ROTATE_270) deg = 270;
            } catch (Exception ignored) {
            }
        }
        if (deg != 0) {
            Matrix m = new Matrix();
            m.postRotate(deg);
            Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
            if (r != b) b.recycle();
            b = r;
        }
        return b;
    }

    /** Bellek sınırını aşınca en uzun süredir kullanılmayanları at. */
    private void trimImageCache() {
        long total = 0;
        for (Bitmap v : imageCache.values()) total += size(v);
        Iterator<Map.Entry<String, Bitmap>> it = imageCache.entrySet().iterator();
        while (total > cacheLimit && imageCache.size() > 1 && it.hasNext()) {
            Map.Entry<String, Bitmap> e = it.next();
            total -= size(e.getValue());
            it.remove();
        }
    }

    private static long size(Bitmap v) {
        return v == MISSING ? 0 : (long) v.getRowBytes() * v.getHeight();
    }

    private void paintLibraryItem(Canvas c, LibraryItem item, float alpha) {
        Bitmap b = loadPicture(item.path);
        if (b == null) return;
        Render.paintPicture(c, b, item.x, item.y, item.width, item.height, item.angle, alpha);
    }

    void renderScene(Canvas c, float[] clip) {
        Render.renderScene(c, history().scene, W, H, loader, clip);
    }

    private Bitmap surface() {
        return Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    }

    void rebuildBase(float[] dirty) {
        if (base == null || base.getWidth() != W || base.getHeight() != H) {
            base = surface();
            dirty = null;
        }
        Canvas c = new Canvas(base);
        float[] clip = null;
        if (dirty != null) {
            float x0 = dirty[0], y0 = dirty[1], x1 = dirty[2], y1 = dirty[3];
            clip = new float[]{(float) Math.floor(x0) - 2, (float) Math.floor(y0) - 2,
                    (float) Math.ceil(x1 - x0) + 4, (float) Math.ceil(y1 - y0) + 4};
            c.clipRect(clip[0], clip[1], clip[0] + clip[2], clip[1] + clip[3]);
        }
        c.drawColor(0, PorterDuff.Mode.CLEAR);
        renderScene(c, clip);
    }

    public void sceneChanged() {
        sceneChanged(null);
    }

    public void sceneChanged(float[] dirty) {
        features.dirty = true;
        rebuildBase(dirty);
        updateInputShape();       // tuvalin görünürlüğü değişebilir
        queueDraw();
    }

    // ================================================================ draw
    /** Tuval penceresinin çizimi (_on_draw; menü ve yan oklar kendi pencerelerinde). */
    @SuppressWarnings("deprecation")
    public void drawCanvas(Canvas cr) {
        if (base == null) rebuildBase(null);
        cr.drawColor(0, PorterDuff.Mode.CLEAR);
        int count = cr.save();
        if (fading != null) {
            int a = Math.round(Math.max(0f, fading) * 255);
            if (Build.VERSION.SDK_INT >= 21) cr.saveLayerAlpha(0, 0, W, H, a);
            else cr.saveLayerAlpha(0, 0, W, H, a, Canvas.ALL_SAVE_FLAG);
        }
        bmpPaint.setAlpha(255);
        cr.drawBitmap(base, 0, 0, bmpPaint);

        if (curtainSel != null) {
            float x0 = curtainSel[0], y0 = curtainSel[1], x1 = curtainSel[2], y1 = curtainSel[3];
            Render.drawCurtain(cr, new float[]{Math.min(x0, x1), Math.min(y0, y1),
                    Math.abs(x1 - x0), Math.abs(y1 - y0)}, W, H, false);
        }

        if (live != null && liveSurface != null) {
            bmpPaint.setAlpha(live.highlighter ? 128 : 255);
            cr.drawBitmap(liveSurface, 0, 0, bmpPaint);
            bmpPaint.setAlpha(255);
        }
        if (!preview.isEmpty()) Ink.renderStrokes(cr, preview);

        features.drawVanishing(cr);

        if (libItem != null) drawLibraryEditor(cr);

        if (!features.overlays.isEmpty()) features.drawOverlays(cr, false);
        features.drawSelection(cr);
        features.drawLaser(cr);

        if (gesture != null) drawGesture(cr);
        if (gestureAnim != null) drawGestureAnim(cr);

        if (erasing && eraserCursor != null) {
            List<Pt> pts = eraser.outline(eraserCursor.x, eraserCursor.y);
            Path p = new Path();
            p.moveTo(pts.get(0).x, pts.get(0).y);
            for (int i = 1; i < pts.size(); i++) p.lineTo(pts.get(i).x, pts.get(i).y);
            p.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Tools.argb(0.55, 1, 1, 1));
            cr.drawPath(p, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(Tools.argb(0.9, 0.3, 0.3, 0.3));
            paint.setStrokeWidth(1);
            cr.drawPath(p, paint);
        }

        if (!features.overlays.isEmpty()) features.drawOverlays(cr, true);

        if (!minimized && drawState != Styles.NOPEN) {
            paint.setStyle(Paint.Style.STROKE);       // rectFrame
            paint.setColor(Toolbar.FRAME_BLUE);
            paint.setStrokeWidth(6);
            cr.drawRect(3, 3, W - 3, H - 3, paint);
        }
        cr.restoreToCount(count);
    }

    /** Menü penceresinin çizimi (canvas tuval koordinatlarına çevrilmiş olmalı). */
    @SuppressWarnings("deprecation")
    public void drawMenu(Canvas c, float[] clip) {
        int count = c.save();
        if (fading != null) {
            int a = Math.round(Math.max(0f, fading) * 255);
            if (Build.VERSION.SDK_INT >= 21) c.saveLayerAlpha(clip[0], clip[1], clip[2], clip[3], a);
            else c.saveLayerAlpha(clip[0], clip[1], clip[2], clip[3], a, Canvas.ALL_SAVE_FLAG);
        }
        toolbar.draw(c);
        c.restoreToCount(count);
    }

    /** Yan ok penceresinin çizimi. */
    public void drawSideArrow(Canvas c, int side) {
        for (float[] r : sideArrowRects()) {
            if ((int) r[0] == side) {
                Res.paint(c, side == 0 ? "sidearrowleft" : "sidearrowright", r[1], r[2],
                        fading != null ? Math.max(0f, fading) : 1f, r[3], r[4]);
            }
        }
    }

    private void drawLibraryEditor(Canvas c) {
        LibraryItem it = libItem;
        paintLibraryItem(c, it, 1f);
        Pt ctr = it.center();
        c.save();
        c.translate(ctr.x, ctr.y);
        c.rotate(it.angle);
        c.translate(-it.width / 2f, -it.height / 2f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(Styles.rgb255(0xDC, 0x14, 0x3C));
        paint.setStrokeWidth(3);
        c.drawRect(-25, -25, it.width + 25, it.height + 25, paint);
        Res.paint(c, "rotateicon", -50, -50);
        Res.paint(c, "resizeicon", it.width, it.height);
        c.restore();
    }

    /** Sol / yukarı / sağ hareketlerinin {renk, renkNo} ve görselleri. */
    private Object[] gestureTarget(String dir) {
        if (penStyle == Styles.HIGHLIGHTER) {
            if (dir.equals("left")) return new Object[]{Styles.rgb(1, 0, 1), "gesturehighlighterred", 1};
            if (dir.equals("up")) return new Object[]{Styles.rgb(1, 1, 1 / 255.0), "gesturehighlighteryellow", 4};
            return new Object[]{Styles.rgb(1 / 255.0, 1, 1), "gesturehighlighterblue", 2};
        }
        if (penStyle == Styles.STYLOGRAPH) {
            if (dir.equals("left")) return new Object[]{Styles.rgb(230 / 255.0, 27 / 255.0, 27 / 255.0), "gesturestylographred", 1};
            if (dir.equals("up")) return new Object[]{Styles.rgb(20 / 255.0, 20 / 255.0, 20 / 255.0), "gesturestylographblack", 5};
            return new Object[]{Styles.rgb(0, 0, 157 / 255.0), "gesturestylographblue", 2};
        }
        if (dir.equals("left")) return new Object[]{Styles.rgb(1, 0, 0), "gesturemarkerred", 1};
        if (dir.equals("up")) return new Object[]{Styles.rgb(20 / 255.0, 20 / 255.0, 20 / 255.0), "gesturemarkerblack", 5};
        return new Object[]{Styles.rgb(0, 0, 1), "gesturemarkerblue", 2};
    }

    /** GestureMove: baskın yön, uzaklık (en çok 125) ve saydamlık. */
    static void gestureEval(Gesture g) {
        float dx = g.px - g.sx, dy = g.py - g.sy;
        String direction;
        float dist;
        if (Math.abs(dx) > Math.abs(dy)) {
            if (dx > 0) { direction = "right"; dist = dx; } else { direction = "left"; dist = -dx; }
        } else {
            if (dy > 0) { direction = "down"; dist = dy; } else { direction = "up"; dist = -dy; }
        }
        dist = Math.min(GESTURE_RADIUS, Math.max(0f, dist));
        g.shown = direction;
        g.dist = dist;
        g.dir = dist >= GESTURE_RADIUS ? direction : null;
        g.opacity = (float) (0.85 * Math.pow(dist / GESTURE_RADIUS, 2));
    }

    @SuppressWarnings("deprecation")
    private void drawGesture(Canvas c) {
        Gesture g = gesture;
        float sx = g.sx, sy = g.sy;
        if (g.opacity <= 0f) return;
        int a = Math.round(g.opacity * 255);
        float r0 = GESTURE_RADIUS + 10;
        int count;
        if (Build.VERSION.SDK_INT >= 21) count = c.saveLayerAlpha(sx - r0, sy - r0, sx + r0, sy + r0, a);
        else count = c.saveLayerAlpha(sx - r0, sy - r0, sx + r0, sy + r0, a, Canvas.ALL_SAVE_FLAG);
        float angle;
        if (g.shown.equals("right")) angle = 0;
        else if (g.shown.equals("down")) angle = 90;
        else if (g.shown.equals("left")) angle = 180;
        else angle = -90;
        int color = g.shown.equals("down") ? Toolbar.FRAME_BLUE : (Integer) gestureTarget(g.shown)[0];
        Path wedge = new Path();
        wedge.moveTo(sx, sy);
        wedge.arcTo(new RectF(sx - g.dist, sy - g.dist, sx + g.dist, sy + g.dist), angle - 45, 90);
        wedge.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        c.drawPath(wedge, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(Toolbar.ORANGE);
        paint.setStrokeWidth(2);
        c.drawCircle(sx, sy, GESTURE_RADIUS - 1, paint);
        float ox = sx - 125, oy = sy - 125;
        Res.paint(c, (String) gestureTarget("left")[1], ox + 10, oy + 93);
        Res.paint(c, (String) gestureTarget("up")[1], ox + 93, oy + 10);
        Res.paint(c, (String) gestureTarget("right")[1], ox + 177, oy + 93);
        Res.paint(c, "gestureeraser", ox + 93, oy + 177);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Toolbar.ORANGE);
        c.drawCircle(sx, sy, 25, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xFFFFFFFF);
        paint.setStrokeWidth(2);
        c.drawCircle(sx, sy, 25, paint);
        c.restoreToCount(count);
    }

    private void drawGestureAnim(Canvas c) {
        GestureAnim ga = gestureAnim;
        float a = 1f - (SystemClock.uptimeMillis() - ga.t0) / 1250f;
        if (a <= 0) {
            gestureAnim = null;
            return;
        }
        Res.paint(c, ga.name, ga.x, ga.y, a);
    }

    // ------------------------------------------------------- birincil basış
    public void pointerDown(float x, float y, float pressure, boolean eraserTip) {
        cancelMover();
        // Önceki basılı tutma bu basışı etkilemesin
        longPressFired = false;
        String hit = toolbar.hitButton(x, y);
        Toolbar.SubHit sub = toolbar.hitSubmenu(x, y);
        String side = sideArrowAt(x, y);
        if (side != null) {
            pressTarget = new PressTarget("side", side, 0, 0);
            return;
        }
        if (hit != null) {
            pressTarget = new PressTarget("button", hit, 0, 0);
            toolbar.pressed = hit;
            if (hit.equals("titlebar")) {
                startDrag(x, y);
            } else if (hit.startsWith("fav:")) {
                startLongPress(new PressTarget("fav", hit.substring(4), 0, 0));
            }
            queueDraw();
            return;
        }
        if (sub != null) {
            pressTarget = new PressTarget("submenu", sub.name, sub.x, sub.y);
            startLongPress(pressTarget);
            return;
        }
        if (!features.overlays.isEmpty() && features.overlayPress(x, y)) {
            if (shownSubmenu != null) collapseSubmenus();
            pressTarget = new PressTarget("overlay", null, 0, 0);
            return;
        }
        if (minimized) {
            pressTarget = null;
            return;
        }
        pressTarget = new PressTarget("canvas", null, 0, 0);

        if (shownSubmenu != null) collapseSubmenus();
        if (libItem != null) {
            if (libraryPress(x, y)) return;
            placeLibraryItem();
            pressTarget = null;
            return;
        }
        int state = drawState;
        if (eraserTip && (state == Styles.PEN || Styles.isShape(state))) {
            stateBefore = state;
            state = Styles.ERASER;
            eraserTipRestore = true;
        }
        if (state == Styles.PEN || state == Styles.VANISH) {
            beginStroke(x, y, pressure);
        } else if (state == Styles.LASER) {
            features.laserPoint(x, y);
        } else if (state == Styles.SELECT) {
            features.selectPress(x, y);
        } else if (state == Styles.TEXT) {
            pressTarget = null;
            features.textPress(x, y);
        } else if (state == Styles.FILL) {
            pressTarget = null;
            features.fillAt(x, y);
        } else if (state == Styles.ERASER) {
            beginErase(x, y);
        } else if (Styles.isShape(state)) {
            pStart = new Pt(x, y);
        } else if (state == Styles.CURTAIN) {
            curtainSel = new float[]{x, y, x, y};
            queueDraw();
        }
    }

    public void pointerMove(float x, float y, float pressure) {
        if (drag != null) {
            dragMove(x, y);
            return;
        }
        if (pressTarget != null && (pressTarget.kind.equals("button")
                || pressTarget.kind.equals("submenu") || pressTarget.kind.equals("side"))) {
            return;
        }
        if (libMode != null) {
            libraryMove(x, y);
            return;
        }
        if (pressTarget != null && pressTarget.kind.equals("overlay")) {
            features.overlayMove(x, y);
            return;
        }
        if (drawState == Styles.LASER && pressTarget != null) {
            features.laserPoint(x, y);
            return;
        }
        if (drawState == Styles.SELECT && features.selMode != null) {
            features.selectMove(x, y);
            return;
        }
        if (live != null) {
            extendStroke(x, y, pressure);
        } else if (erasing) {
            eraseTo(x, y);
        } else if (curtainSel != null) {
            curtainSel = new float[]{curtainSel[0], curtainSel[1], x, y};
            queueDraw();
        } else if (pStart != null || triangle != null) {
            updateShapePreview(x, y);
        }
    }

    public void pointerUp(float x, float y) {
        PressTarget target = pressTarget;
        resetPress();
        if (drag != null) {
            endDrag();
            return;
        }
        if (target == null) return;
        if (target.kind.equals("side")) {
            if (target.name.equals(sideArrowAt(x, y))) sideArrowClicked(target.name);
            return;
        }
        if (target.kind.equals("button")) {
            if (longPressFired) return;
            if (target.name.equals(toolbar.hitButton(x, y))) buttonClicked(target.name);
            return;
        }
        if (target.kind.equals("submenu")) {
            if (longPressFired) return;
            Toolbar.SubHit sub = toolbar.hitSubmenu(x, y);
            if (sub != null && sub.name.equals(target.name)) submenuClicked(sub.name, sub.x, sub.y);
            return;
        }
        if (target.kind.equals("overlay")) {
            features.overlayRelease(x, y);
            return;
        }
        // tuval
        if (drawState == Styles.SELECT && features.selMode != null) {
            features.selectRelease(x, y);
            return;
        }
        if (libMode != null) {
            libMode = null;
            libGrab = null;
            queueDraw();
            return;
        }
        if (live != null) {
            endStroke();
        } else if (erasing) {
            endErase();
        } else if (curtainSel != null) {
            placeCurtain();
        } else if (Styles.isShape(drawState)) {
            shapeReleased(x, y);
        }
        if (eraserTipRestore) {
            eraserTipRestore = false;
            drawState = stateBefore;
            updateInputShape();
            queueDraw();
        }
    }

    /** Jest sürerken ilk parmak kalktı: yarım kalan etkileşimleri kapat. */
    public void abortPrimary(float x, float y) {
        resetPress();
        pressTarget = null;
        if (drag != null) {
            drag = null;
            updateInputShape();
        }
        if (libMode != null) {
            libMode = null;
            libGrab = null;
        }
        if (curtainSel != null) curtainSel = null;
        if (drawState == Styles.SELECT && features.selMode != null) features.selectRelease(x, y);
        queueDraw();
    }

    private void resetPress() {
        if (longPress != null) {
            handler.removeCallbacks(longPress);
            longPress = null;
        }
        if (toolbar.pressed != null) {
            toolbar.pressed = null;
            queueDraw();
        }
    }

    private void startLongPress(final PressTarget what) {
        longPressFired = false;
        if (longPress != null) handler.removeCallbacks(longPress);
        longPress = new Runnable() {
            @Override
            public void run() {
                longPress = null;
                longPressFired = true;
                longPressed(what);
            }
        };
        handler.postDelayed(longPress, LONG_PRESS_MS);
    }

    // ---------------------------------------------------- ikincil (sağ tık)
    public void secondaryDown(float x, float y) {
        if (minimized) return;
        Toolbar.SubHit sub = toolbar.hitSubmenu(x, y);
        if (sub != null) {
            longPressed(new PressTarget("submenu", sub.name, sub.x, sub.y));
            return;
        }
        String hit = toolbar.hitButton(x, y);
        if (hit != null && hit.startsWith("fav:")) {
            longPressed(new PressTarget("fav", hit.substring(4), 0, 0));
            return;
        }
        if (toolbar.contains(x, y)) return;
        if (gestureEnabled && drawState != Styles.NOPEN) gestureDown(x, y);
    }

    /** Önce jesti bitir, sonra (çekmeden bırakıldıysa) tıklanan görseli düzenlemeye al. */
    public void secondaryUp(float x, float y) {
        boolean moved = false;
        if (gesture != null) {
            moved = gesture.dist > 10f;
            gestureUp();
        }
        if (minimized || moved) return;
        String hit = toolbar.hitButton(x, y);
        if (hit == null && toolbar.hitSubmenu(x, y) == null) reselectLibrary(x, y);
    }

    // ================================================================ çizim
    private void beginStroke(float x, float y, float pressure) {
        float[] p = features.snapStart(x, y);
        x = p[0];
        y = p[1];
        Styles.PenAttrs a = Styles.penAttributes(penStyle, inkSize);
        List<Pt> pts = new ArrayList<Pt>();
        pts.add(new Pt(x, y, pressure));
        live = new Stroke(pts, inkRgb(), a);
        liveDrawn = 0;
        if (liveSurface == null || liveSurface.getWidth() != W || liveSurface.getHeight() != H) {
            liveSurface = surface();
        }
        new Canvas(liveSurface).drawColor(0, PorterDuff.Mode.CLEAR);
        drawLiveTail();
        updateInputShape();
    }

    private void extendStroke(float x, float y, float pressure) {
        float[] p = features.snapped(x, y);
        x = p[0];
        y = p[1];
        Pt last = live.points.get(live.points.size() - 1);
        if (Math.abs(last.x - x) < 0.5f && Math.abs(last.y - y) < 0.5f) return;
        List<Pt> d = Ink.densify(Arrays.asList(last, new Pt(x, y, pressure)));
        live.addPoints(d.subList(1, d.size()));
        drawLiveTail();
    }

    private void drawLiveTail() {
        Stroke s = live;
        Canvas c = new Canvas(liveSurface);
        int start = liveDrawn;
        Ink.drawSegments(c, s, start);
        List<Pt> pts = s.points.subList(Math.max(0, start - 1), s.points.size());
        float r = s.radius() * 2 + 3;
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (Pt p : pts) {
            x0 = Math.min(x0, p.x);
            y0 = Math.min(y0, p.y);
            x1 = Math.max(x1, p.x);
            y1 = Math.max(y1, p.y);
        }
        x0 -= r;
        y0 -= r;
        x1 += r;
        y1 += r;
        liveDrawn = s.points.size();
        queueDrawArea(x0, y0, x1 - x0 + 1, y1 - y0 + 1);
    }

    private void endStroke() {
        Stroke s = live;
        live = null;
        if (drawState == Styles.VANISH) {
            features.snapEdge = null;
            features.addVanishing(s);
            queueBbox(s.bbox());
            return;
        }
        List<Stroke> strokes = features.finishStroke(s);
        unclearedBook = null;       // yeni çizim: temizlemeyi yineleme yok
        Scene sc = history().scene;
        history().commit(sc.plusStrokes(strokes));
        float[] dirty = s.bbox();
        for (Stroke part : strokes) dirty = Ink.union(dirty, part.bbox());
        sceneChanged(dirty);
    }

    public void cancelLive() {
        if (live != null) {
            float[] bb = live.bbox();
            live = null;
            queueDrawArea(bb[0], bb[1], bb[2] - bb[0] + 1, bb[3] - bb[1] + 1);
        }
        preview = new ArrayList<Stroke>();
        pStart = null;
        if (erasing) endErase();
    }

    // --------------------------------------------------------------- silgi
    private void beginErase(float x, float y) {
        erasing = true;
        eraseBefore = history().scene;
        lastEraserPt = null;
        eraseTo(x, y);
    }

    private void eraseTo(float x, float y) {
        Pt pt = new Pt(x, y);
        List<Pt> centers = Ink.interpolateCenters(lastEraserPt, pt);
        lastEraserPt = pt;
        Pt oldCursor = eraserCursor;
        eraserCursor = pt;
        Scene sc = history().scene;
        Eraser.Result res = eraser.erase(sc.strokes, centers);
        boolean changed = res.changed;
        float[] dirty = res.dirty;
        List<TextItem> texts = sc.texts;
        if (!texts.isEmpty()) {
            List<TextItem> keep = new ArrayList<TextItem>();
            for (TextItem t : texts) {
                float[] b = Render.textBbox(t);
                boolean hitText = false;
                for (Pt c : centers) {
                    if (b[0] <= c.x && c.x <= b[2] && b[1] <= c.y && c.y <= b[3]) {
                        hitText = true;
                        break;
                    }
                }
                if (hitText) {
                    changed = true;
                    dirty = Ink.union(dirty, b);
                } else {
                    keep.add(t);
                }
            }
            texts = keep;
        }
        if (changed) {
            history().setWithoutHistory(sc.withStrokes(res.strokes).withTexts(texts));
            rebuildBase(dirty);
        }
        float r = eraser.reach() + 4;
        for (Pt c : new Pt[]{oldCursor, pt}) {
            if (c != null) queueDrawArea(c.x - r, c.y - r, 2 * r + 1, 2 * r + 1);
        }
        if (dirty != null) queueDrawArea(dirty[0], dirty[1], dirty[2] - dirty[0] + 1, dirty[3] - dirty[1] + 1);
    }

    private void endErase() {
        erasing = false;
        Scene after = history().scene;
        if (after != eraseBefore && eraseBefore != null) {
            unclearedBook = null;
            history().setWithoutHistory(eraseBefore);
            history().commit(after);
            features.dirty = true;
        }
        eraseBefore = null;
        eraserCursor = null;
        lastEraserPt = null;
        updateInputShape();
        queueDraw();
    }

    // ------------------------------------------------------------- şekiller
    private float shapeSize() {
        return Styles.SHAPE_SIZES[inkSize];
    }

    private void updateShapePreview(float x, float y) {
        int color = inkRgb();
        float size = shapeSize();
        float[] old = previewBbox();
        Pt p = new Pt(x, y);
        if (drawState == Styles.TRIANGLE) {
            if (triangle != null) {
                preview = Styles.triangle(triangle[0], triangle[1], p, color, size);
            } else if (pStart != null) {
                preview = Styles.triangle(pStart, p, null, color, size);
            }
        } else if (pStart != null && Styles.hasShapeBuilder(drawState)) {
            preview = Styles.buildShape(drawState, pStart, p, color, size);
        }
        queueBbox(old);
        queueBbox(previewBbox());
    }

    public float[] previewBbox() {
        if (preview.isEmpty()) return null;
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (Stroke s : preview) {
            float[] b = s.bbox();
            x0 = Math.min(x0, b[0]);
            y0 = Math.min(y0, b[1]);
            x1 = Math.max(x1, b[2]);
            y1 = Math.max(y1, b[3]);
        }
        return new float[]{x0 - 80, y0 - 80, x1 + 80, y1 + 80};
    }

    public void queueBbox(float[] bb) {
        if (bb != null) queueDrawArea(bb[0], bb[1], bb[2] - bb[0] + 1, bb[3] - bb[1] + 1);
    }

    private void shapeReleased(float x, float y) {
        if (drawState == Styles.TRIANGLE) {
            if (triangle == null && pStart != null) {
                // İlk kenar çizildi; üçüncü köşe için ikinci adım.
                if (Math.hypot(x - pStart.x, y - pStart.y) > 3) {
                    triangle = new Pt[]{pStart, new Pt(x, y)};
                    pStart = null;
                    return;
                }
                pStart = null;
                preview = new ArrayList<Stroke>();
                queueDraw();
                return;
            }
            if (triangle != null) {
                List<Stroke> strokes = Styles.triangle(triangle[0], triangle[1], new Pt(x, y),
                        inkRgb(), shapeSize());
                triangle = null;
                commitShapes(strokes);
            }
            return;
        }
        if (pStart == null) return;
        List<Stroke> strokes = new ArrayList<Stroke>();
        if (Math.hypot(x - pStart.x, y - pStart.y) > 2 && Styles.hasShapeBuilder(drawState)) {
            strokes = Styles.buildShape(drawState, pStart, new Pt(x, y), inkRgb(), shapeSize());
        }
        pStart = null;
        commitShapes(strokes);
    }

    public void commitShapes(List<Stroke> strokes) {
        preview = new ArrayList<Stroke>();
        if (!strokes.isEmpty()) {
            unclearedBook = null;
            Scene sc = history().scene;
            history().commit(sc.plusStrokes(strokes));
            float[] bb = null;
            for (Stroke s : strokes) bb = Ink.union(bb, s.bbox());
            sceneChanged(bb);
        } else {
            queueDraw();
        }
    }

    public void cancelTriangle() {
        if (triangle != null || !preview.isEmpty()) {
            triangle = null;
            preview = new ArrayList<Stroke>();
            pStart = null;
            queueDraw();
        }
    }

    // ----------------------------------------------------------------- perde
    /** ShowCurtainSelection: perde varsa kaldırır, yoksa seçim başlatır. */
    public void showCurtainSelection() {
        collapseSubmenus();
        if (history().scene.hasCurtain()) {
            removeCurtain();
            return;
        }
        if (drawState != Styles.CURTAIN) stateBefore = drawState;
        drawState = Styles.CURTAIN;
        updateInputShape();
        queueDraw();
    }

    private void placeCurtain() {
        float x0 = curtainSel[0], y0 = curtainSel[1], x1 = curtainSel[2], y1 = curtainSel[3];
        curtainSel = null;
        float[] rect = {Math.min(x0, x1), Math.min(y0, y1), Math.abs(x1 - x0), Math.abs(y1 - y0)};
        drawState = stateBefore != Styles.CURTAIN ? stateBefore : Styles.PEN;
        Scene sc = history().scene;
        history().commit(sc.withCurtain(rect));
        updateInputShape();
        sceneChanged();
    }

    public void removeCurtain() {
        Scene sc = history().scene;
        if (sc.hasCurtain()) {
            history().commit(sc.withCurtain(null));
            sceneChanged();
        }
    }

    // ------------------------------------------------ kütüphane / arka plan
    static boolean isImageFile(String name) {
        String n = name.toLowerCase(Locale.US);
        for (String ext : new String[]{".png", ".jpg", ".jpeg", ".gif", ".bmp", ".webp"}) {
            if (n.endsWith(ext)) return true;
        }
        return false;
    }

    /**
     * Görsel seçtirir (GTK dosya seçicisi yerine): klasördeki ve sayfa /
     * kütüphane klasörlerindeki görseller listelenir; "Diğer..." sistem
     * seçicisini (PickActivity) açar. Sonuç ana iş parçacığında döner.
     */
    public void chooseImage(String title, File folder, final PathCallback cb) {
        List<File> dirs = new ArrayList<File>();
        if (folder != null) dirs.add(folder);
        dirs.add(Papers.papersDir(context));
        dirs.addAll(Papers.libraryDirs(context));
        final List<File> files = new ArrayList<File>();
        List<String> seen = new ArrayList<String>();
        for (File d : dirs) {
            String key = d.getAbsolutePath();
            if (seen.contains(key)) continue;
            seen.add(key);
            File[] list = d.listFiles();
            if (list == null) continue;
            Arrays.sort(list);
            for (File f : list) {
                if (f.isFile() && isImageFile(f.getName())) files.add(f);
            }
        }
        String[] names = new String[files.size() + 1];
        for (int i = 0; i < files.size(); i++) {
            String n = files.get(i).getName();
            int dot = n.lastIndexOf('.');
            names[i] = dot > 0 ? n.substring(0, dot) : n;
        }
        names[files.size()] = I18n.t("Diğer...");
        AlertDialog.Builder b = dialogBuilder();
        b.setTitle(title);
        b.setItems(names, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                if (which < files.size()) {
                    picked(files.get(which).getAbsolutePath(), cb);
                } else {
                    PickActivity.pick(context, "image/*",
                            new File(Config.dataHome(context), Papers.LIBRARY_DIRNAME),
                            new PickActivity.Callback() {
                                @Override
                                public void onPicked(final File f) {
                                    handler.post(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (f != null) picked(f.getAbsolutePath(), cb);
                                        }
                                    });
                                }
                            });
                }
            }
        });
        b.setNegativeButton(I18n.t("Vazgeç"), null);
        showDialog(b.create());
    }

    private void picked(String path, PathCallback cb) {
        settings.set("LastBrowsedPath", path);
        settings.save();
        cb.onPath(path);
    }

    public void activateBackground() {
        collapseSubmenus();
        placeLibraryItem();
        final int w = W, h = H;
        new Thread(new Runnable() {
            @Override
            public void run() {
                File folder;
                try {
                    folder = Papers.ensurePapers(context, w, h);
                } catch (Throwable e) {
                    Log.e(TAG, "Sayfa şablonları üretilemedi", e);
                    folder = Papers.papersDir(context);
                }
                final File f = folder;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        chooseImage(I18n.t("Arka Plan Sayfası Seç"), f, new PathCallback() {
                            @Override
                            public void onPath(String path) {
                                if (path == null || loadPicture(path) == null) return;
                                Scene sc = history().scene;
                                List<String> bgs = new ArrayList<String>(sc.backgrounds);
                                bgs.add(path);
                                history().commit(sc.withBackgrounds(bgs).withCurtain(null));
                                sceneChanged();
                            }
                        });
                    }
                });
            }
        }, "sayfalar").start();
    }

    public void activateLibrary() {
        collapseSubmenus();
        placeLibraryItem();
        List<File> dirs = Papers.libraryDirs(context);
        File folder = !dirs.isEmpty() ? dirs.get(0)
                : Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
        chooseImage(I18n.t("Görsel Seç"), folder, new PathCallback() {
            @Override
            public void onPath(String path) {
                if (path == null) return;
                Bitmap b = loadPicture(path);
                if (b == null) return;
                float iw = b.getWidth(), ih = b.getHeight();
                float w, h;
                if (iw >= ih) {
                    w = 200f;
                    h = 200f * ih / iw;
                } else {
                    w = 200f * iw / ih;
                    h = 200f;
                }
                libItem = new LibraryItem(path, (W - w) / 2f, (H - h) / 2f, w, h);
                updateInputShape();
                queueDraw();
            }
        });
    }

    private float[] toItemLocal(float x, float y) {
        LibraryItem it = libItem;
        Pt c = it.center();
        double a = -Math.toRadians(it.angle);
        double dx = x - c.x, dy = y - c.y;
        double lx = dx * Math.cos(a) - dy * Math.sin(a) + it.width / 2.0;
        double ly = dx * Math.sin(a) + dy * Math.cos(a) + it.height / 2.0;
        return new float[]{(float) lx, (float) ly};
    }

    private boolean libraryPress(float x, float y) {
        LibraryItem it = libItem;
        float[] l = toItemLocal(x, y);
        float lx = l[0], ly = l[1];
        Pt c = it.center();
        if (-50 <= lx && lx <= 0 && -50 <= ly && ly <= 0) {
            libMode = "rotate";
            libGrab = new double[]{Math.atan2(y - c.y, x - c.x), it.angle};
            return true;
        }
        if (it.width <= lx && lx <= it.width + 50 && it.height <= ly && ly <= it.height + 50) {
            libMode = "resize";
            libGrab = new double[]{Math.hypot(x - c.x, y - c.y), it.width, it.height};
            return true;
        }
        if (-25 <= lx && lx <= it.width + 25 && -25 <= ly && ly <= it.height + 25) {
            libMode = "move";
            libGrab = new double[]{x - it.x, y - it.y};
            return true;
        }
        return false;
    }

    private void libraryMove(float x, float y) {
        LibraryItem it = libItem;
        if (it == null) return;
        Pt c = it.center();
        if ("move".equals(libMode)) {
            it.x = (float) (x - libGrab[0]);
            it.y = (float) (y - libGrab[1]);
        } else if ("rotate".equals(libMode)) {
            it.angle = (float) (libGrab[1] + Math.toDegrees(Math.atan2(y - c.y, x - c.x) - libGrab[0]));
        } else if ("resize".equals(libMode)) {
            double s = Math.max(0.1, Math.hypot(x - c.x, y - c.y) / Math.max(1.0, libGrab[0]));
            float nw = (float) Math.max(30.0, libGrab[1] * s), nh = (float) Math.max(30.0, libGrab[2] * s);
            it.x = c.x - nw / 2f;
            it.y = c.y - nh / 2f;
            it.width = nw;
            it.height = nh;
        }
        queueDraw();
    }

    /** PlaceLibraryImageToBack: görseli mürekkebin altına sabitler. */
    public void placeLibraryItem() {
        if (libItem == null) return;
        LibraryItem item = libItem;
        LibOrig orig = libOrig;
        libItem = null;
        libMode = null;
        libOrig = null;
        if (orig != null && history().scene == orig.scene) {
            // Yeniden seçilen görsel: çıkarma adımını geri sar, tek adımda yerinde güncelle
            history().rollback();
            if (!item.sameGeometry(orig.original)) {
                Scene sc = history().scene;
                List<LibraryItem> lib = new ArrayList<LibraryItem>(sc.library);
                lib.set(orig.index, item);
                history().commit(sc.withLibrary(lib));
            }
        } else {
            Scene sc = history().scene;
            List<LibraryItem> lib = new ArrayList<LibraryItem>(sc.library);
            lib.add(item);
            history().commit(sc.withLibrary(lib));
        }
        updateInputShape();
        sceneChanged();
    }

    /** Geri Al: düzenlenen görseli eski hâline/yerine döndür. */
    public boolean discardLibraryEdit() {
        if (libItem == null) return false;
        LibOrig orig = libOrig;
        if (orig != null && history().scene != orig.scene) {
            // Arada başka değişiklik olmuş: görseli kaybetme, yerleştir.
            placeLibraryItem();
            return false;
        }
        libItem = null;
        libMode = null;
        libOrig = null;
        if (orig != null && history().scene == orig.scene) history().rollback();
        updateInputShape();
        sceneChanged();
        return true;
    }

    public boolean reselectLibrary(float x, float y) {
        Scene sc = history().scene;
        for (int i = sc.library.size() - 1; i >= 0; i--) {
            if (sc.library.get(i).contains(x, y)) {
                placeLibraryItem();
                sc = history().scene;
                LibraryItem item = sc.library.get(i).copy();
                List<LibraryItem> lib = new ArrayList<LibraryItem>(sc.library);
                lib.remove(i);
                history().commit(sc.withLibrary(lib));
                libItem = item;
                libOrig = new LibOrig(i, item.copy(), history().scene);
                updateInputShape();
                sceneChanged();
                return true;
            }
        }
        return false;
    }

    // =============================================================== jestler
    public void gestureDown(float x, float y) {
        if (shownSubmenu != null) collapseSubmenus();
        Gesture g = new Gesture();
        g.sx = g.px = x;
        g.sy = g.py = y;
        gestureEval(g);
        gesture = g;
        updateInputShape();
        queueDraw();
    }

    public void gestureMove(float x, float y) {
        if (gesture == null) return;
        gesture.px = x;
        gesture.py = y;
        gestureEval(gesture);
        queueDrawArea(gesture.sx - 130, gesture.sy - 130, 260, 260);
    }

    /** Jest iptal (ACTION_CANCEL): hiçbir şey yapmadan kapat. */
    public void gestureCancel() {
        if (gesture != null) {
            gesture = null;
            updateInputShape();
            queueDraw();
        }
    }

    public void gestureUp() {
        Gesture g = gesture;
        gesture = null;
        queueDraw();
        if (g == null) return;
        float sx = g.sx, sy = g.sy;
        String direction = g.dir;
        if (direction == null) {
            // Kısa çekme: menüyü parmağın yanına getir.
            if (settings.getBool("isShortGestureEnabled") && g.opacity > 0.05f) {
                float bh = toolbar.borderHeight();
                float tx = sx + toolbar.borderWidth() / 2f;
                float ty = sy - bh / 2f;
                float[] b = toolbar.borderPos();
                startMover(4.9 * (tx - b[0]) / 1920.0, 4.9 * (ty - b[1]) / 1920.0, 0.9976);
            }
            updateInputShape();
            return;
        }
        float[] animPos;
        if (direction.equals("left")) animPos = new float[]{sx - 115, sy - 32};
        else if (direction.equals("up")) animPos = new float[]{sx - 32, sy - 115};
        else if (direction.equals("right")) animPos = new float[]{sx + 52, sy - 32};
        else animPos = new float[]{sx - 32, sy + 52};
        String name;
        if (direction.equals("down")) {
            if (drawState != Styles.ERASER) {
                stateBefore = drawState;
                activateEraser(Styles.GESTURE_ERASER[0], Styles.GESTURE_ERASER[1], -1);
            } else {
                returnFromEraser();
            }
            name = "gestureeraser";
        } else {
            Object[] t = gestureTarget(direction);
            changeColor((Integer) t[2]);
            if (drawState == Styles.ERASER) {
                returnFromEraser();
            } else if (!Styles.isShape(drawState)) {
                activatePen();
            }
            name = (String) t[1];
        }
        gestureAnim = new GestureAnim(name, animPos[0], animPos[1], SystemClock.uptimeMillis());
        updateInputShape();
        if (gestureFade != null) return;      // bir solma zamanlayıcısı zaten çalışıyor
        gestureFade = new Runnable() {
            @Override
            public void run() {
                GestureAnim anim = gestureAnim;
                if (anim != null && SystemClock.uptimeMillis() - anim.t0 > 3000) {
                    gestureAnim = null;   // çizim hiç gelmese de dur
                }
                if (anim != null && SystemClock.uptimeMillis() - anim.t0 > 1250) gestureAnim = null;
                queueDraw();
                if (gestureAnim == null) {
                    gestureFade = null;
                    updateInputShape();
                    return;
                }
                handler.postDelayed(this, 40);
            }
        };
        handler.postDelayed(gestureFade, 40);
    }

    private void returnFromEraser() {
        if (Styles.isShape(stateBefore)) activateShape(stateBefore);
        else activatePen();
    }

    // =========================================================== menü işleri
    private void startDrag(float x, float y) {
        drag = new Drag();
        drag.dx = x - toolbar.x;
        drag.dy = y - toolbar.y;
        drag.hist.add(new float[]{SystemClock.uptimeMillis(), toolbar.x, toolbar.y});
        collapseSubmenus();
    }

    private void dragMove(float x, float y) {
        toolbar.x = x - drag.dx;
        toolbar.y = y - drag.dy;
        toolbar.clamp(W, H);
        List<float[]> hist = drag.hist;
        hist.add(new float[]{SystemClock.uptimeMillis(), toolbar.x, toolbar.y});
        if (hist.size() > 12) hist.remove(0);
        updateInputShape();
        queueDraw();
    }

    private void endDrag() {
        List<float[]> hist = drag.hist;
        drag = null;
        long now = SystemClock.uptimeMillis();
        List<float[]> recent = new ArrayList<float[]>();
        for (float[] h : hist) if (now - (long) h[0] <= 100) recent.add(h);
        if (recent.size() >= 2) {
            float[] a = recent.get(0), b = recent.get(recent.size() - 1);
            double dt = Math.max(1.0, b[0] - a[0]);
            double vx = (b[1] - a[1]) / dt, vy = (b[2] - a[2]) / dt;
            if (Math.abs(vx) >= 0.1 || Math.abs(vy) >= 0.1) startMover(vx, vy, 0.998);
        }
        updateInputShape();
    }

    private void startMover(double vx, double vy, double decay) {
        cancelMover();
        mover = new Mover(vx, vy, decay);
        moverTick = new Runnable() {
            @Override
            public void run() {
                boolean alive = mover != null && mover.step(toolbar, W, H);
                queueDraw();
                updateInputShape();       // kayarken de tıklanabilir/görünür kalsın
                if (!alive) {
                    mover = null;
                    moverTick = null;
                    return;
                }
                handler.postDelayed(this, TICK_MS);
            }
        };
        handler.postDelayed(moverTick, TICK_MS);
    }

    private void cancelMover() {
        if (moverTick != null) {
            handler.removeCallbacks(moverTick);
            moverTick = null;
        }
        mover = null;
    }

    private String sideArrowAt(float x, float y) {
        for (float[] r : sideArrowRects()) {
            if (r[1] <= x && x < r[1] + r[3] && r[2] <= y && y < r[2] + r[4]) {
                return r[0] == 0 ? "left" : "right";
            }
        }
        return null;
    }

    public void sideArrowClicked(String side) {
        long now = SystemClock.uptimeMillis();
        if (now - lastSideClick < 1000) {
            // Çift dokunma: oku bir süre gizle.
            sideHiddenUntil.put(side, now + 5000);
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    updateInputShape();
                    queueDraw();
                }
            }, 5100);
            lastSideClick = 0;
            updateInputShape();
            queueDraw();
            return;
        }
        lastSideClick = now;
        float bx = toolbar.borderPos()[0];
        float target = side.equals("left") ? 0f : W - toolbar.borderWidth();
        startMover(4.9 * (target - bx) / 1920.0, 0.0, 0.9976);
    }

    public void collapseSubmenus() {
        if (shownSubmenu != null) {
            shownSubmenu = null;
            updateInputShape();
            queueDraw();
        }
    }

    void showSubmenu(String name) {
        submenuLeft = toolbar.chooseSide(W, name);
        shownSubmenu = name;
        updateInputShape();
        queueDraw();
    }

    /** imgHandAndPen: el modu <-> kalem modu. */
    public void toggleMinimized() {
        if (minimized) {
            minimized = false;
            if (drawState == Styles.NOPEN || drawState == Styles.CURTAIN) drawState = Styles.PEN;
            activatePen();
            toolbar.clamp(W, H);
            float[] b = toolbar.borderPos();
            float bh = toolbar.borderHeight();
            if (b[1] + bh + 10 > H) toolbar.setBorderPos(b[0], Math.max(0, H - bh - 10));
        } else {
            cancelTriangle();
            collapseSubmenus();
            placeLibraryItem();
            gesture = null;
            curtainSel = null;
            features.clearSelection();
            Iterator<Overlay> it = features.overlays.iterator();
            while (it.hasNext()) {
                if (!"timer".equals(it.next().kind())) it.remove();
            }
            if (!firstRun && !book.isEmpty()) {
                // ClearCanvas: temizlenen ders (tüm sayfalarıyla) bellekte tutulur;
                // kalem tekrar açılınca Geri Al ile geri gelir. Ayrıca diske kaydedilir.
                features.autosaveNow();
                clearedBook = book;
                unclearedBook = null;
                book = new Book();
                base = null;
            }
            minimized = true;
            sceneChanged();
        }
        firstRun = false;
        updateInputShape();
        queueDraw();
    }

    public void buttonClicked(String name) {
        if (name.equals("handpen")) {
            toggleMinimized();
        } else if (name.equals("titlebar")) {
            // sürükleme
        } else if (name.equals("pen")) {
            cancelTriangle();
            if ("pen".equals(shownSubmenu)) {
                collapseSubmenus();
                return;
            }
            collapseSubmenus();
            if (drawState != Styles.NOPEN) activatePen();
            activeTab = penStyle;
            showSubmenu("pen");
        } else if (name.equals("eraser") || name.equals("shape")) {
            cancelTriangle();
            if (name.equals(shownSubmenu)) {
                collapseSubmenus();
                return;
            }
            showSubmenu(name);
        } else if (name.equals("tools")) {
            cancelTriangle();
            if ("tools".equals(shownSubmenu)) {
                collapseSubmenus();
                return;
            }
            collapseSubmenus();
            showSubmenu("tools");
        } else if (name.equals("settings")) {
            collapseSubmenus();
            openSettings();
        } else if (name.equals("close")) {
            cancelTriangle();
            if (!settings.getBool("isCloseConfirmationEnabled")) {
                quitApp();
                return;
            }
            if ("close".equals(shownSubmenu)) collapseSubmenus();
            else showSubmenu("close");
        } else if (name.startsWith("fav:")) {
            int idx = Integer.parseInt(name.substring(4));
            if (idx < favourites.size()) runFavourite(favourites.get(idx));
        }
    }

    public void submenuClicked(String name, float x, float y) {
        if (name.equals("tools")) {
            Toolbar.Action action = Toolbar.toolsSubmenuAction(toolbar, x, y);
            if (action != null) features.performTool(action.kind);
            return;
        }
        Toolbar.Action action = Toolbar.submenuAction(name, x, y);
        if (action == null) return;
        perform(name, action, false);
    }

    public void perform(String submenu, Toolbar.Action action) {
        perform(submenu, action, false);
    }

    public void perform(String submenu, Toolbar.Action action, boolean fromFav) {
        String kind = action.kind;
        int val = action.val;
        if (submenu.equals("pen")) {
            if (kind.equals("tab")) {
                activeTab = val;
                if (penStyle != val || drawState != Styles.PEN) {
                    penStyle = val;
                    changeColor(colorNo);
                    activatePen();
                }
                queueDraw();
                return;
            }
            penStyle = activeTab;
            if (kind.equals("color")) {
                changeColor(val);
                activatePen();
            } else if (kind.equals("colorful")) {
                collapseSubmenus();
                showSubmenu("color");
                return;
            } else if (kind.equals("nopen")) {
                setNopen();
            } else if (kind.equals("size")) {
                inkSize = val;
                if (!Styles.isShape(drawState) && drawState != Styles.NOPEN) activatePen();
                if (fromFav) {
                    queueDraw();
                    return;
                }
                if (activeTab == penStyle && shownSubmenu != null) {
                    queueDraw();
                    return;
                }
            }
            collapseSubmenus();
        } else if (submenu.equals("eraser")) {
            if (kind.equals("undo")) {
                undo();
            } else if (kind.equals("redo")) {
                redo();
            } else if (kind.equals("curtain")) {
                showCurtainSelection();
            } else if (kind.equals("eraser")) {
                int[] es = Styles.ERASER_SIZES[val];
                activateEraser(es[0], es[1], val);
                collapseSubmenus();
            }
        } else if (submenu.equals("shape")) {
            if (drawState == Styles.NOPEN) activatePen();
            if (kind.equals("shape")) activateShape(val);
            else if (kind.equals("library")) activateLibrary();
            else if (kind.equals("background")) activateBackground();
        } else if (submenu.equals("color")) {
            if (kind.equals("cartela")) {
                customRgb = val;
                features.rememberColor(customRgb);
                penStyle = activeTab;
                colorNo = 7;
                activatePen();
                collapseSubmenus();
            }
        } else if (submenu.equals("close")) {
            if (kind.equals("quit")) quitApp();
        }
    }

    // ------------------------------------------------------ sık kullanılanlar
    private void longPressed(PressTarget what) {
        if (what.kind.equals("fav")) {
            int idx = Integer.parseInt(what.name);
            if (idx < favourites.size()) {
                favourites.remove(idx);
                settings.set("Favourites", new ArrayList<String>(favourites));
                settings.save();
                toolbar.pressed = null;
                updateInputShape();
                queueDraw();
            }
            return;
        }
        String name = what.name;
        float x = what.x, y = what.y;
        Toolbar.Action action;
        if (name.equals("tools")) {
            action = Toolbar.toolsSubmenuAction(toolbar, x, y);
            if (action != null) {
                String k0 = action.kind.split(":")[0];
                if ((k0.equals("recent") || k0.equals("palette")) && !action.kind.equals("palette:add")) {
                    features.removePaletteColor(action.kind);
                    return;
                }
            }
        } else {
            action = Toolbar.submenuAction(name, x, y);
        }
        if (action == null) return;
        String tag = Toolbar.favouriteTagFor(name, action, activeTab);
        if (tag == null || favourites.contains(tag) || favourites.size() >= Config.MAX_FAVOURITES) return;
        float bh = menuScale * Toolbar.expandedHeight(favourites.size() + 1);
        if (bh > H) return;
        favourites.add(tag);
        settings.set("Favourites", new ArrayList<String>(favourites));
        settings.save();
        toolbar.clamp(W, H);
        updateInputShape();
        queueDraw();
    }

    public void runFavourite(String tag) {
        collapseSubmenus();
        if (tag.startsWith("Tool:")) {
            features.performTool(tag.substring(5));
            return;
        }
        if (tag.equals("Undo") || tag.equals("Redo") || tag.equals("Curtain")) {
            perform("eraser", new Toolbar.Action(tag.toLowerCase(Locale.US)), true);
            return;
        }
        if (tag.startsWith("Eraser")) {
            perform("eraser", new Toolbar.Action("eraser", Integer.parseInt(tag.substring(6))), true);
            return;
        }
        if (tag.startsWith("Size")) {
            activeTab = penStyle;
            perform("pen", new Toolbar.Action("size", Integer.parseInt(tag.substring(4))), true);
            return;
        }
        if (tag.equals("Library") || tag.equals("Background")) {
            perform("shape", new Toolbar.Action(tag.toLowerCase(Locale.US)), true);
            return;
        }
        String[] shapeTags = {"Line", "DashLine", "Arrow", "Rectangle", "Ellipse", "Triangle"};
        int[] shapes = {Styles.LINE, Styles.DASHLINE, Styles.ARROW, Styles.RECTANGLE,
                Styles.ELLIPSE, Styles.TRIANGLE};
        for (int i = 0; i < shapeTags.length; i++) {
            if (tag.equals(shapeTags[i])) {
                perform("shape", new Toolbar.Action("shape", shapes[i]), true);
                return;
            }
        }
        for (int style = 0; style < Styles.STYLE_NAMES.length; style++) {
            String sname = Styles.STYLE_NAMES[style];
            if (tag.startsWith(sname)) {
                String rest = tag.substring(sname.length());
                activeTab = style;
                penStyle = style;
                if (rest.equals("NoPen")) {
                    perform("pen", new Toolbar.Action("nopen"), true);
                } else if (rest.equals("ColorFul")) {
                    showSubmenu("color");
                } else {
                    if (rest.equals("Yellow")) rest = "Orange";
                    int no = 2;
                    for (int c = 1; c < Styles.COLOR_NAMES.length; c++) {
                        if (rest.equals(Styles.COLOR_NAMES[c])) {
                            no = c;
                            break;
                        }
                    }
                    perform("pen", new Toolbar.Action("color", no), true);
                }
                return;
            }
        }
    }

    // ------------------------------------------------------- durum değişimi
    public void changeColor(int no) {
        colorNo = no;
        queueDraw();
    }

    /** ActivatePen */
    public void activatePen() {
        placeLibraryItem();
        features.clearSelection();
        drawState = Styles.PEN;
        stateBefore = Styles.PEN;
        updateInputShape();
        queueDraw();
    }

    public void setNopen() {
        cancelTriangle();
        drawState = Styles.NOPEN;
        collapseSubmenus();
        updateInputShape();
        queueDraw();
    }

    /** number < 0: Python number=None */
    public void activateEraser(float w, float h, int number) {
        if (drawState == Styles.NOPEN) activatePen();
        cancelTriangle();
        eraser = new Eraser(w, h);
        if (number >= 0) eraserNo = number;
        drawState = Styles.ERASER;
        updateInputShape();
        queueDraw();
    }

    public void activateShape(int shape) {
        cancelTriangle();
        drawState = shape;
        triangle = null;
        collapseSubmenus();
        updateInputShape();
        queueDraw();
    }

    /** El moduna geçerken temizlenen ders geri getirilebilir mi? */
    private boolean canRestoreCleared() {
        return clearedBook != null && book.size() == 1 && !history().canUndo()
                && history().scene.isEmpty();
    }

    public boolean canUndo() {
        return history().canUndo() || canRestoreCleared();
    }

    public boolean canRedo() {
        return history().canRedo() || unclearedBook != null;
    }

    public void undo() {
        cancelTriangle();
        features.clearSelection();
        if (discardLibraryEdit()) {
            queueDraw();
            return;
        }
        if (history().undo()) {
            sceneChanged();
        } else if (canRestoreCleared()) {
            // Temizlemeyi geri al: önceki dersin tüm sayfaları geri gelir
            unclearedBook = book;
            book = clearedBook;
            clearedBook = null;
            features.pageSwitched();
        }
        queueDraw();
    }

    public void redo() {
        cancelTriangle();
        features.clearSelection();
        if (history().redo()) {
            sceneChanged();
        } else if (unclearedBook != null && !history().canRedo()) {
            // Temizlemeyi yinele
            clearedBook = book;
            book = unclearedBook;
            unclearedBook = null;
            features.pageSwitched();
        }
        queueDraw();
    }

    // -------------------------------------------------------------- ayarlar
    public void openSettings() {
        // Android: kaplama etkinliklerin üstündedir; ayarlar kullanılabilsin diye
        // kalemsiz moda geçilir (çizimler kalır, dokunmalar alttaki pencereye geçer).
        if (!minimized && drawState != Styles.NOPEN) setNopen();
        try {
            Intent i = new Intent().setClassName(context, "tr.yhysvm.fatihkalem.SettingsActivity");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(i);
        } catch (Exception e) {
            Log.e(TAG, "Ayarlar açılamadı", e);
            Toast.makeText(context, I18n.t("Ayarlar açılamadı"), Toast.LENGTH_SHORT).show();
        }
    }

    public void saveCurrentPen() {
        settings.set("PenStyle", penStyle);
        settings.set("ColorNo", colorNo);
        settings.set("InkSize", inkSize);
        settings.set("InkColor", Config.rgbToHex(customRgb));
        settings.save();
    }

    public void saveCurrentPosition() {
        settings.set("isStartupPositionDefault", false);
        float[] b = toolbar.borderPos();
        settings.set("Left", Math.round(b[0]));
        settings.set("Top", Math.round(b[1]));
        settings.save();
    }

    public void favouritesChanged() {
        favourites = new ArrayList<String>(settings.getList("Favourites"));
        toolbar.clamp(W, H);
        updateInputShape();
        queueDraw();
    }

    /** Ekrana göre önerilen menü boyutu (Ayarlar > Görünüm > Otomatik). */
    public static float autoMenuSize(Context c) {
        android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
        float density = Math.max(1f, dm.density);
        int lo = Math.min(dm.widthPixels, dm.heightPixels);
        int hi = Math.max(dm.widthPixels, dm.heightPixels);
        double widthMm = dm.xdpi > 0 ? hi / dm.xdpi * 25.4 : 0;
        return (float) Config.autoMenuSize(lo / density, widthMm);
    }

    /** MenuSize; 0 ise otomatik. */
    public float menuSize() {
        double size = settings.getDouble("MenuSize");
        return size > 0 ? (float) size : autoMenuSize(context);
    }

    public void settingsChanged() {
        gestureEnabled = settings.getBool("isGestureEnabled");
        float[] b = toolbar.borderPos();
        menuScale = menuSize() * density;
        toolbar.setBorderPos(b[0], b[1]);
        submenuSide = settings.getString("SubmenuSide");
        Styles.setColorblind(settings.getBool("ColorBlindPalette"));
        I18n.setLanguage(settings.getString("Language"));
        toolbar.clamp(W, H);
        rebuildBase(null);          // renk körü paleti eski çizgileri etkilemez ama sayfa yenilensin
        updateInputShape();
        queueDraw();
    }

    // ---------------------------------------------------------- iletişim kutuları
    /** Kaplama üstünde açılabilen iletişim kutusu kurucusu. */
    public AlertDialog.Builder dialogBuilder() {
        return new AlertDialog.Builder(context, AlertDialog.THEME_DEVICE_DEFAULT_LIGHT);
    }

    /** Pencere türünü kaplama türüne ayarlayıp gösterir. */
    public void showDialog(Dialog d) {
        Window w = d.getWindow();
        if (w != null) w.setType(host.overlayType());
        try {
            d.show();
        } catch (RuntimeException e) {
            Log.e(TAG, "İletişim kutusu gösterilemedi", e);
        }
    }

    // ---------------------------------------------------------------- çıkış
    /** CloseMe: 200 ms'de solarak kapanır. */
    public void quitApp() {
        if (fading != null) return;
        if (features.dirty && settings.getBool("Autosave")) features.autosaveNow();
        if (features.shareServer != null) {
            features.shareServer.stop();
            features.shareServer = null;
        }
        fading = 1f;
        final long t0 = SystemClock.uptimeMillis();
        handler.post(new Runnable() {
            @Override
            public void run() {
                fading = 1f - (SystemClock.uptimeMillis() - t0) / 200f;
                queueDraw();
                if (fading <= 0) {
                    host.quit();
                    return;
                }
                handler.postDelayed(this, TICK_MS);
            }
        });
    }

    /** Servis kapanırken: zamanlayıcıları durdur. */
    public void destroy() {
        handler.removeCallbacksAndMessages(null);
        features.stop();
    }
}
