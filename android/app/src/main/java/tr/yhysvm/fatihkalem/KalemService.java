package tr.yhysvm.fatihkalem;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Ön plan servisi (app.py): iki kaplama penceresinin (tuval + menü) sahibi.
 * Tek örnek: servis zaten çalışıyorsa yeni pencere açılmaz.
 */
public final class KalemService extends Service implements Kalem.Host {
    static final String TAG = "FatihKalem";
    public static final String ACTION_STOP = "tr.yhysvm.fatihkalem.KAPAT";
    public static final String ACTION_SHOW = "tr.yhysvm.fatihkalem.GOSTER";
    /** SettingsActivity'nin yayını; "islem" ekiyle. */
    public static final String ACTION_SETTINGS = "tr.yhysvm.fatihkalem.AYARLAR";
    static final String CHANNEL = "kalem";
    private static final int NOTIF_ID = 1;

    static volatile KalemService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private Settings settings;
    Kalem kalem;

    private KalemView canvas;
    private WindowManager.LayoutParams canvasParams;
    private boolean canvasAdded = false;
    private MenuView menu;
    private WindowManager.LayoutParams menuParams;
    private final MenuView[] arrows = new MenuView[2];
    private final WindowManager.LayoutParams[] arrowParams = new WindowManager.LayoutParams[2];
    private final List<MenuView> catchers = new ArrayList<MenuView>();
    private final List<WindowManager.LayoutParams> catcherParams = new ArrayList<WindowManager.LayoutParams>();
    /** Küçük pencerelerde istenen yer ile gerçek ekran yeri arasındaki fark. */
    private int fixX = 0, fixY = 0;
    private boolean destroyed = false;
    /** Ekran görüntüsü alınırken tüm pencereler gizli. */
    private boolean captureHidden = false;
    private Notification notification;

    private final BroadcastReceiver settingsReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            onSettingsBroadcast(intent);
        }
    };

    public static boolean isRunning() {
        return instance != null;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        Diagnostics.setupLogging(this);
        Res.init(this);
        Lesson.init(this);
        settings = Settings.create(this);
        I18n.setLanguage(settings.getString("Language"));
        startInForeground();
        if (!Diagnostics.canDrawOverlays(this)) {
            Toast.makeText(this, I18n.t("Ekranın üzerinde çizim izni yok."), Toast.LENGTH_LONG).show();
            stopSelf();
            return;
        }
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        kalem = new Kalem(this, settings, this);
        try {
            createWindows();
        } catch (RuntimeException e) {
            Log.e(TAG, "Kaplama penceresi açılamadı", e);
            Toast.makeText(this, I18n.t("Ekranın üzerinde çizim izni yok."), Toast.LENGTH_LONG).show();
            stopSelf();
            return;
        }
        IntentFilter f = new IntentFilter(ACTION_SETTINGS);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(settingsReceiver, f, 4 /* RECEIVER_NOT_EXPORTED */);
        } else {
            registerReceiver(settingsReceiver, f);
        }
        // Güncelleme denetimi (açılıştan 15 sn sonra)
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (destroyed) return;
                Update.checkAsync(settings, new Update.Listener() {
                    @Override
                    public void onNew(final String tag, final String url) {
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (!destroyed && kalem != null) {
                                    kalem.features.newVersionAvailable(tag, url);
                                }
                            }
                        });
                    }
                });
            }
        }, 15000);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (kalem != null) {
            if (ACTION_STOP.equals(action)) {
                kalem.quitApp();
            } else if (ACTION_SHOW.equals(action)) {
                kalem.showMenu();
            }
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        try {
            unregisterReceiver(settingsReceiver);
        } catch (RuntimeException ignored) {
        }
        if (kalem != null) {
            // Tahta kapatılırken dersi kaydet (Python: sonlandırma sinyali)
            if (kalem.fading == null) {
                try {
                    kalem.features.autosaveNow();
                } catch (RuntimeException e) {
                    Log.e(TAG, "Otomatik kayıt başarısız", e);
                }
            }
            kalem.destroy();
        }
        removeAll();
        handler.removeCallbacksAndMessages(null);
        instance = null;
        super.onDestroy();
    }

    // ------------------------------------------------------------ bildirim
    @SuppressWarnings("deprecation")
    private void startInForeground() {
        int piFlags = Build.VERSION.SDK_INT >= 23 ? 0x04000000 /* FLAG_IMMUTABLE */ : 0;
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, KalemService.class).setAction(ACTION_STOP), piFlags);
        PendingIntent show = PendingIntent.getService(this, 2,
                new Intent(this, KalemService.class).setAction(ACTION_SHOW), piFlags);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Fatih Kalem",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
            b = new Notification.Builder(this, CHANNEL);
        } else {
            b = new Notification.Builder(this);
        }
        b.setSmallIcon(android.R.drawable.ic_menu_edit)
                .setContentTitle("Fatih Kalem")
                .setContentText(I18n.t("Ekran kalemi açık"))
                .setContentIntent(show)
                .setOngoing(true);
        Notification n;
        if (Build.VERSION.SDK_INT >= 16) {
            b.addAction(android.R.drawable.ic_menu_view, I18n.t("Göster"), show);
            b.addAction(android.R.drawable.ic_menu_close_clear_cancel, I18n.t("Kapat"), stop);
            n = b.build();
        } else {
            n = b.getNotification();
        }
        notification = n;
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, FGS_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private static final int FGS_SPECIAL_USE = 0x40000000;
    private static final int FGS_MEDIA_PROJECTION = 0x20;

    /**
     * Android 14+: ekran yakalama yalnızca ön plan türü mediaProjection iken
     * yapılabilir; bu tür de ancak kullanıcı izin verdikten sonra istenebilir.
     * (API 29-33'te tür bildirgeden gelir.)
     */
    public void setProjectionForeground(boolean on) {
        if (Build.VERSION.SDK_INT < 34 || notification == null || destroyed) return;
        try {
            startForeground(NOTIF_ID, notification,
                    on ? FGS_SPECIAL_USE | FGS_MEDIA_PROJECTION : FGS_SPECIAL_USE);
        } catch (RuntimeException e) {
            Log.w(TAG, "ön plan türü değiştirilemedi", e);
        }
    }

    private void setTouchable(View v, WindowManager.LayoutParams p, boolean touchable) {
        int f = touchable ? p.flags & ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                : p.flags | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if (f == p.flags) return;
        p.flags = f;
        try {
            wm.updateViewLayout(v, p);
        } catch (RuntimeException e) {
            Log.w(TAG, "pencere güncellenemedi", e);
        }
    }

    /** Ekran görüntüsü için tüm pencereleri gizler / geri getirir. */
    public void setCaptureHidden(boolean hidden) {
        if (captureHidden == hidden) return;
        captureHidden = hidden;
        int vis = hidden ? View.INVISIBLE : View.VISIBLE;
        if (menu != null) {
            menu.setVisibility(vis);
            setTouchable(menu, menuParams, !hidden);
        }
        for (int i = 0; i < 2; i++) {
            if (arrows[i] != null) {
                arrows[i].setVisibility(vis);
                setTouchable(arrows[i], arrowParams[i], !hidden);
            }
        }
        if (hidden && canvas != null) canvas.setVisibility(View.INVISIBLE);
        updateInputShape();
    }

    // ------------------------------------------------------------ ayarlar
    private void onSettingsBroadcast(Intent intent) {
        if (kalem == null) return;
        // Etkinlik aynı dosyaya yazdı: önce yeniden oku (yoksa bizim save() üzerine yazar)
        settings.load();
        String op = intent.getStringExtra("islem");
        if (op == null) op = "hepsi";
        if (op.equals("ayarlar")) {
            kalem.settingsChanged();
        } else if (op.equals("favoriler")) {
            kalem.favouritesChanged();
        } else if (op.equals("kalemi_kaydet")) {
            kalem.saveCurrentPen();
        } else if (op.equals("konumu_kaydet")) {
            kalem.saveCurrentPosition();
        } else {
            kalem.settingsChanged();
            kalem.favouritesChanged();
        }
    }

    // ------------------------------------------------------------ pencereler
    @Override
    @SuppressWarnings("deprecation")
    public int overlayType() {
        return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private static final int FLAG_HW = 0x01000000;

    private WindowManager.LayoutParams params(int w, int h, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h, overlayType(),
                flags, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.setTitle("Fatih Kalem");
        // Metin / kura kutularındaki klavye tuvali küçültmesin (menü yer değiştirmesin)
        p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
        return p;
    }

    private int canvasFlags(boolean touchable) {
        int f = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_SPLIT_TOUCH | FLAG_HW;
        if (!touchable) f |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        return f;
    }

    private WindowManager.LayoutParams smallParams() {
        WindowManager.LayoutParams p = params(1, 1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_SPLIT_TOUCH
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | FLAG_HW);
        if (Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0);
        if (Build.VERSION.SDK_INT >= 28) {
            p.layoutInDisplayCutoutMode = 1;   // LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        return p;
    }

    private void createWindows() {
        canvas = new KalemView(this, kalem);
        canvas.setOnOriginChanged(new Runnable() {
            @Override
            public void run() {
                updateInputShape();
            }
        });
        canvasParams = params(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT, canvasFlags(false));
        canvas.setVisibility(View.INVISIBLE);
        wm.addView(canvas, canvasParams);
        canvasAdded = true;

        menu = new MenuView(this, kalem, MenuView.MENU);
        menuParams = smallParams();
        menu.setOnLaidOut(new Runnable() {
            @Override
            public void run() {
                checkFix(menu, menuParams);
            }
        });
        wm.addView(menu, menuParams);
        updateInputShape();
    }

    /** Menü penceresi istenen yere oturmadıysa (sistem çubukları vb.) farkı düzelt. */
    private void checkFix(MenuView v, WindowManager.LayoutParams p) {
        int[] loc = v.screenLocation();
        int fx = loc[0] - p.x, fy = loc[1] - p.y;
        if (fx != fixX || fy != fixY) {
            fixX = fx;
            fixY = fy;
            handler.post(new Runnable() {
                @Override
                public void run() {
                    updateInputShape();
                }
            });
        }
    }

    /** Küçük pencereyi tuval koordinatlarındaki (x, y, w, h) alana taşır. */
    private void place(MenuView v, WindowManager.LayoutParams p, float[] r) {
        int x0 = (int) Math.floor(r[0]), y0 = (int) Math.floor(r[1]);
        int w = Math.max(1, (int) Math.ceil(r[0] + r[2]) - x0);
        int h = Math.max(1, (int) Math.ceil(r[1] + r[3]) - y0);
        int px = kalem.originX + x0 - fixX, py = kalem.originY + y0 - fixY;
        v.rect[0] = x0;
        v.rect[1] = y0;
        v.rect[2] = w;
        v.rect[3] = h;
        if (p.x != px || p.y != py || p.width != w || p.height != h) {
            p.x = px;
            p.y = py;
            p.width = w;
            p.height = h;
            try {
                wm.updateViewLayout(v, p);
            } catch (RuntimeException e) {
                Log.w(TAG, "pencere taşınamadı", e);
            }
        }
        v.invalidate();
    }

    private MenuView addSmall(int kind, WindowManager.LayoutParams p) {
        MenuView v = new MenuView(this, kalem, kind);
        wm.addView(v, p);
        return v;
    }

    private void removeView(View v) {
        if (v == null) return;
        try {
            wm.removeView(v);
        } catch (RuntimeException ignored) {
        }
    }

    private void removeAll() {
        if (wm == null) return;
        if (canvasAdded) removeView(canvas);
        canvasAdded = false;
        removeView(menu);
        menu = null;
        for (int i = 0; i < 2; i++) {
            removeView(arrows[i]);
            arrows[i] = null;
        }
        for (MenuView v : catchers) removeView(v);
        catchers.clear();
        catcherParams.clear();
    }

    // ------------------------------------------------------------ Kalem.Host
    @Override
    public void queueDraw() {
        if (destroyed) return;
        if (canvas != null) canvas.invalidate();
        if (menu != null) menu.invalidate();
        for (MenuView a : arrows) if (a != null) a.invalidate();
    }

    @Override
    public void queueDrawArea(int x, int y, int w, int h) {
        if (destroyed || canvas == null) return;
        canvas.invalidate(x, y, x + w, y + h);
    }

    /** _update_input_shape: tuvalin dokunulabilirliği ve küçük pencerelerin yerleri. */
    @Override
    public void updateInputShape() {
        if (destroyed || canvas == null || menu == null || kalem == null) return;
        boolean full = kalem.wantsFullInput() && !captureHidden;
        boolean visible = kalem.canvasVisible();
        int flags = canvasFlags(full);
        float alpha = 1f;
        if (!full && Build.VERSION.SDK_INT >= 31) {
            // Android 12+: dokunmaları geçiren kaplama en çok 0.8 opak olabilir
            alpha = 0.8f;
        }
        if (canvasParams.flags != flags || canvasParams.alpha != alpha) {
            canvasParams.flags = flags;
            canvasParams.alpha = alpha;
            try {
                wm.updateViewLayout(canvas, canvasParams);
            } catch (RuntimeException e) {
                Log.w(TAG, "tuval güncellenemedi", e);
            }
        }
        int vis = visible && !captureHidden ? View.VISIBLE : View.INVISIBLE;
        if (canvas.getVisibility() != vis) canvas.setVisibility(vis);

        place(menu, menuParams, kalem.menuRect());

        // Yan oklar
        boolean[] seen = new boolean[2];
        for (float[] r : kalem.sideArrowRects()) {
            int side = (int) r[0];
            seen[side] = true;
            if (arrows[side] == null) {
                arrowParams[side] = smallParams();
                arrows[side] = addSmall(side == 0 ? MenuView.ARROW_LEFT : MenuView.ARROW_RIGHT,
                        arrowParams[side]);
                if (captureHidden) arrows[side].setVisibility(View.INVISIBLE);
            }
            place(arrows[side], arrowParams[side], new float[]{r[1], r[2], r[3], r[4]});
        }
        for (int i = 0; i < 2; i++) {
            if (!seen[i] && arrows[i] != null) {
                removeView(arrows[i]);
                arrows[i] = null;
            }
        }

        // Araç katmanlarının dokunma alanları (el / kalemsiz modda)
        List<float[]> rects = full || captureHidden ? new ArrayList<float[]>()
                : kalem.features.overlayInputRects();
        while (catchers.size() > rects.size()) {
            removeView(catchers.remove(catchers.size() - 1));
            catcherParams.remove(catcherParams.size() - 1);
        }
        while (catchers.size() < rects.size()) {
            WindowManager.LayoutParams p = smallParams();
            catcherParams.add(p);
            catchers.add(addSmall(MenuView.CATCHER, p));
        }
        for (int i = 0; i < rects.size(); i++) place(catchers.get(i), catcherParams.get(i), rects.get(i));
    }

    @Override
    public void quit() {
        stopSelf();
    }
}
