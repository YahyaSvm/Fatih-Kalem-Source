package tr.yhysvm.fatihkalem;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ayarlar penceresi (settings_window.py).
 *
 * Orijinaldeki ayar bölümlerinin aynısı: Başlangıç Kalemi, Başlangıç Konumu,
 * Sık Kullanılanlar, Hızlı Erişim, Kapatma Onayı, Otomatik Başlatma, Görünüm,
 * Gelişmiş ve Hakkında. Dokunmatik tahtada rahat kullanılsın diye düğmeler büyük.
 *
 * Kalem çalışan hizmetin (KalemService) içinde olduğundan ayar değişince ona
 * "tr.yhysvm.fatihkalem.AYARLAR" yayını gönderilir; "islem" eki ne olduğunu söyler:
 * ayarlar (settings_changed), favoriler (favourites_changed), hepsi (ikisi birden,
 * içe aktarma), kalemi_kaydet (save_current_pen), konumu_kaydet (save_current_position).
 * Hizmet yayını alınca ayar dosyasını yeniden okumalıdır (Settings.load()).
 */
public class SettingsActivity extends Activity {
    public static final String ACTION = "tr.yhysvm.fatihkalem.AYARLAR";
    public static final String EXTRA_ISLEM = "islem";
    public static final String ISLEM_AYARLAR = "ayarlar";
    public static final String ISLEM_FAVORILER = "favoriler";
    public static final String ISLEM_HEPSI = "hepsi";
    public static final String ISLEM_KALEMI_KAYDET = "kalemi_kaydet";
    public static final String ISLEM_KONUMU_KAYDET = "konumu_kaydet";

    private static final String EXPORT_NAME = "fatih-kalem-ayarlar.json";
    private static final int REQ_EXPORT = 41;
    private static final int REQ_IMPORT = 42;

    private static final int TEXT_COLOR = 0xFF525252;
    private static final int LINK_COLOR = 0xFF0066CC;
    private static final int BYLINE_COLOR = 0xFF6E6E6E;
    private static final int SELECTED_COLOR = 0xFFCCE0FF;
    private static final String BYLINE_TEXT = "By YhySvm";

    private static final String[] PAGE_TITLES = {"Başlangıç Kalemi", "Başlangıç Konumu",
            "Sık Kullanılanlar", "Hızlı Erişim", "Kapatma Onayı", "Otomatik Başlatma",
            "Görünüm", "Gelişmiş", "Hakkında"};

    private static final Map<String, String> FAV_TITLES = new HashMap<String, String>();
    private static final Map<String, String> COLOR_TITLES = new HashMap<String, String>();

    static {
        String[] f = {"Undo", "Geri Al", "Redo", "Yinele", "Curtain", "Perde",
                "Library", "Kütüphane", "Background", "Arka Plan Sayfası", "Line", "Çizgi",
                "DashLine", "Kesikli Çizgi", "Arrow", "Ok", "Rectangle", "Dikdörtgen",
                "Ellipse", "Elips", "Triangle", "Üçgen"};
        for (int i = 0; i < f.length; i += 2) FAV_TITLES.put(f[i], f[i + 1]);
        String[] c = {"Red", "Kırmızı", "Blue", "Mavi", "Green", "Yeşil", "Orange", "Turuncu",
                "Yellow", "Sarı", "Black", "Siyah", "White", "Beyaz",
                "ColorFul", "Renk Kartelası", "NoPen", "Kalemsiz"};
        for (int i = 0; i < c.length; i += 2) COLOR_TITLES.put(c[i], c[i + 1]);
    }

    /** Sık kullanılan komutun okunur adı (fav_title). */
    public static String favTitle(String tag) {
        String t = FAV_TITLES.get(tag);
        if (t != null) return t;
        if (tag.startsWith("Eraser")) return "Silgi " + tag.substring(6);
        if (tag.startsWith("Size")) return "Kalınlık " + tag.substring(4);
        for (int style = 0; style < Styles.STYLE_NAMES.length; style++) {
            String name = Styles.STYLE_NAMES[style];
            if (tag.startsWith(name)) {
                String rest = tag.substring(name.length());
                String col = COLOR_TITLES.get(rest);
                return Styles.STYLE_TITLES[style] + " - " + (col != null ? col : rest);
            }
        }
        return tag;
    }

    private Settings s;
    private final Handler handler = new Handler();
    private int page = 0;
    private LinearLayout tabs;
    private ScrollView content;
    private final List<Button> tabButtons = new ArrayList<Button>();

    // Başlangıç Kalemi
    private TextView penInfo;
    private View penSwatch;
    // Başlangıç Konumu
    private View miniScreen;
    // Sık Kullanılanlar
    private final List<String> favs = new ArrayList<String>();
    private int favSelected = -1;
    private LinearLayout favList;

    // ------------------------------------------------------------ yaşam döngüsü
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Res.init(this);
        s = Settings.create(this);
        I18n.setLanguage(s.getString("Language"));
        Styles.setColorblind(s.getBool("ColorBlindPalette"));
        if (state != null) page = state.getInt("sayfa", 0);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Hizmet bu arada ayarları değiştirmiş olabilir (kalem, konum, sık kullanılanlar)
        s.load();
        refreshAll();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("sayfa", page);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // ------------------------------------------------------------ yardımcı
    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics()));
    }

    private void notifyService(String islem) {
        sendBroadcast(new Intent(ACTION).setPackage(getPackageName())
                .putExtra(EXTRA_ISLEM, islem));
    }

    /** Ayarı yazar (önce dosyadaki güncel hâli okunur ki hizmetin yazdıkları kaybolmasın). */
    private void put(String key, Object value) {
        s.load();
        s.set(key, value);
        s.save();
    }

    private LinearLayout newPage() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(24);
        p.setPadding(pad, pad, pad, pad);
        return p;
    }

    private void add(LinearLayout parent, View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        parent.addView(v, lp);
    }

    private TextView label(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(TEXT_COLOR);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        t.setMaxWidth(dp(640));
        return t;
    }

    private TextView title(String text) {
        TextView t = label(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String text, final Runnable callback) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        b.setMinWidth(dp(280));
        b.setMinHeight(dp(60));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                callback.run();
            }
        });
        return b;
    }

    private Switch check(String text, final String key, final CompoundButton.OnCheckedChangeListener after) {
        Switch sw = new Switch(this);
        sw.setText(text);
        sw.setTextColor(TEXT_COLOR);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        sw.setMinHeight(dp(60));
        sw.setMinWidth(dp(560));
        sw.setChecked(s.getBool(key));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean on) {
                put(key, on);
                notifyService(ISLEM_AYARLAR);
                if (after != null) after.onCheckedChanged(b, on);
            }
        });
        return sw;
    }

    private void message(String text) {
        new AlertDialog.Builder(this).setMessage(text)
                .setPositiveButton(I18n.t("Tamam"), null).show();
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            message(url);
        }
    }

    // ------------------------------------------------------------ iskelet
    private void build() {
        setTitle(I18n.t("Ayarlar"));
        tabButtons.clear();
        DisplayMetrics dm = getResources().getDisplayMetrics();
        boolean wide = dm.widthPixels / dm.density >= 720;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.WHITE);

        tabs = new LinearLayout(this);
        tabs.setOrientation(wide ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        for (int i = 0; i < PAGE_TITLES.length; i++) {
            final int idx = i;
            Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
            b.setText(I18n.t(PAGE_TITLES[i]));
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            b.setTextColor(TEXT_COLOR);
            b.setAllCaps(false);
            b.setGravity(wide ? (Gravity.START | Gravity.CENTER_VERTICAL) : Gravity.CENTER);
            b.setMinHeight(dp(60));
            b.setPadding(dp(16), 0, dp(16), 0);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showPage(idx);
                }
            });
            tabButtons.add(b);
            tabs.addView(b, new LinearLayout.LayoutParams(
                    wide ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        View sep = new View(this);
        sep.setBackgroundColor(0xFFD0D0D0);
        if (wide) {
            ScrollView side = new ScrollView(this);
            side.addView(tabs);
            root.addView(side, new LinearLayout.LayoutParams(dp(260),
                    ViewGroup.LayoutParams.MATCH_PARENT));
            root.addView(sep, new LinearLayout.LayoutParams(dp(1), ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            HorizontalScrollView top = new HorizontalScrollView(this);
            top.addView(tabs);
            root.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(sep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        }
        content = new ScrollView(this);
        root.addView(content, new LinearLayout.LayoutParams(
                wide ? 0 : ViewGroup.LayoutParams.MATCH_PARENT,
                wide ? ViewGroup.LayoutParams.MATCH_PARENT : 0, 1f));
        setContentView(root);
        showPage(page);
    }

    private void showPage(int idx) {
        page = Math.max(0, Math.min(PAGE_TITLES.length - 1, idx));
        for (int i = 0; i < tabButtons.size(); i++) {
            Button b = tabButtons.get(i);
            b.setBackgroundColor(i == page ? SELECTED_COLOR : Color.TRANSPARENT);
            b.setTypeface(i == page ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        penInfo = null;
        penSwatch = null;
        miniScreen = null;
        favList = null;
        View v;
        switch (page) {
            case 0: v = pagePen(); break;
            case 1: v = pagePosition(); break;
            case 2: v = pageFavourites(); break;
            case 3: v = pageSpeed(); break;
            case 4: v = pageClose(); break;
            case 5: v = pageAutostart(); break;
            case 6: v = pageAppearance(); break;
            case 7: v = pageAdvanced(); break;
            default: v = pageAbout(); break;
        }
        content.removeAllViews();
        content.addView(v);
        content.scrollTo(0, 0);
    }

    private void refreshAll() {
        refreshPen();
        if (miniScreen != null) miniScreen.invalidate();
        if (favList != null) loadFavs();
    }

    // -------------------------------------------------------- Başlangıç Kalemi
    private View pagePen() {
        LinearLayout p = newPage();
        add(p, title(I18n.t("Program açıldığında kullanılacak kalem")));
        penInfo = label("");
        add(p, penInfo);
        penSwatch = new View(this) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            protected void onDraw(Canvas c) {
                int style = s.getInt("PenStyle"), no = s.getInt("ColorNo");
                int rgb = Styles.colorFor(style, no, Config.hexToRgb(s.getString("InkColor")));
                float k = getWidth() / 48f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(rgb);
                c.drawCircle(24 * k, 24 * k, 18 * k, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, k));
                paint.setColor(0xFF808080);
                c.drawCircle(24 * k, 24 * k, 18 * k, paint);
            }
        };
        add(p, penSwatch);
        penSwatch.getLayoutParams().width = dp(64);
        penSwatch.getLayoutParams().height = dp(64);
        add(p, button(I18n.t("Geçerli Kalemi Kaydet"), new Runnable() {
            @Override
            public void run() {
                notifyService(ISLEM_KALEMI_KAYDET);
                reloadLater();
            }
        }));
        add(p, button(I18n.t("Varsayılan"), new Runnable() {
            @Override
            public void run() {
                s.load();
                for (String key : new String[]{"PenStyle", "ColorNo", "InkSize", "InkColor"}) {
                    s.set(key, Config.DEFAULTS.get(key));
                }
                s.save();
                refreshPen();
            }
        }));
        refreshPen();
        return p;
    }

    /** Hizmet kaydını yapınca ayarları yeniden okur. */
    private void reloadLater() {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                s.load();
                refreshAll();
            }
        }, 500);
    }

    private void refreshPen() {
        if (penInfo == null) return;
        int style = s.getInt("PenStyle");
        String st = style >= 0 && style < Styles.STYLE_TITLES.length ? Styles.STYLE_TITLES[style] : "?";
        penInfo.setText(I18n.f("Kalem tipi : %s\nBoyut : %d\nRenk :", st, s.getInt("InkSize")));
        if (penSwatch != null) penSwatch.invalidate();
    }

    // ------------------------------------------------------- Başlangıç Konumu
    @SuppressWarnings("deprecation")
    private int[] screenSize() {
        DisplayMetrics m = new DisplayMetrics();
        Display d = ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay();
        if (Build.VERSION.SDK_INT >= 17) d.getRealMetrics(m);
        else d.getMetrics(m);
        return new int[]{m.widthPixels, m.heightPixels};
    }

    private View pagePosition() {
        LinearLayout p = newPage();
        add(p, title(I18n.t("Program açıldığında menünün duracağı yer")));
        miniScreen = new View(this) {
            private final Paint paint = new Paint();

            @Override
            protected void onDraw(Canvas c) {
                float k = getWidth() / 192f;
                c.save();
                c.scale(k, k);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Styles.rgb(0.93, 0.93, 0.95));
                c.drawRect(0, 0, 192, 108, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1f / k);
                paint.setColor(Styles.rgb(0.6, 0.6, 0.6));
                c.drawRect(0.5f, 0.5f, 191.5f, 107.5f, paint);
                int[] wh = screenSize();
                double left, top;
                if (s.getBool("isStartupPositionDefault")) {
                    left = 8;
                    top = (wh[1] - (223 + 42 * s.getList("Favourites").size())) / 3.0;
                } else {
                    left = s.getInt("Left");
                    top = s.getInt("Top");
                }
                float x = (float) (1 + left * 192.0 / Math.max(1, wh[0]));
                float y = (float) (1 + top * 108.0 / Math.max(1, wh[1]));
                c.clipRect(0, 0, 192, 108);
                Res.paint(c, "minimainmenu", x, y);
                c.restore();
            }
        };
        add(p, miniScreen);
        miniScreen.getLayoutParams().width = dp(192 * 1.5f);
        miniScreen.getLayoutParams().height = dp(108 * 1.5f);
        add(p, button(I18n.t("Geçerli Konumu Kaydet"), new Runnable() {
            @Override
            public void run() {
                notifyService(ISLEM_KONUMU_KAYDET);
                reloadLater();
            }
        }));
        add(p, button(I18n.t("Varsayılan"), new Runnable() {
            @Override
            public void run() {
                s.load();
                s.set("isStartupPositionDefault", true);
                s.set("Left", 0);
                s.set("Top", 0);
                s.save();
                miniScreen.invalidate();
            }
        }));
        return p;
    }

    // ------------------------------------------------------ Sık Kullanılanlar
    private View pageFavourites() {
        LinearLayout p = newPage();
        add(p, label(I18n.t("Sık kullandığınız komutları ana menüye eklemek için üzerine uzun basın "
                + "(farede sağ tıklayın). Komutu ana menüden kaldırmak için üzerine uzun basın.")));
        favList = new LinearLayout(this);
        favList.setOrientation(LinearLayout.VERTICAL);
        favList.setBackgroundColor(0xFFF4F4F4);
        favList.setMinimumHeight(dp(180));
        favList.setMinimumWidth(dp(420));
        add(p, favList);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"Yukarı", "Aşağı", "Kaldır"};
        Runnable[] cbs = {new Runnable() {
            @Override
            public void run() {
                moveFav(-1);
            }
        }, new Runnable() {
            @Override
            public void run() {
                moveFav(1);
            }
        }, new Runnable() {
            @Override
            public void run() {
                removeFav();
            }
        }};
        for (int i = 0; i < names.length; i++) {
            Button b = button(I18n.t(names[i]), cbs[i]);
            b.setMinWidth(dp(130));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            row.addView(b, lp);
        }
        add(p, row);
        add(p, button(I18n.t("Geçerli Sıralamayı Kaydet"), new Runnable() {
            @Override
            public void run() {
                saveFavs();
            }
        }));
        add(p, button(I18n.t("Varsayılan"), new Runnable() {
            @Override
            public void run() {
                put("Favourites", new ArrayList<String>());
                notifyService(ISLEM_FAVORILER);
                loadFavs();
            }
        }));
        loadFavs();
        return p;
    }

    private void loadFavs() {
        favs.clear();
        favs.addAll(s.getList("Favourites"));
        favSelected = -1;
        fillFavList();
    }

    private void fillFavList() {
        if (favList == null) return;
        favList.removeAllViews();
        for (int i = 0; i < favs.size(); i++) {
            final int idx = i;
            String tag = favs.get(i);
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setMinimumHeight(dp(56));
            r.setPadding(dp(10), dp(4), dp(10), dp(4));
            r.setBackgroundColor(i == favSelected ? SELECTED_COLOR : Color.TRANSPARENT);
            ImageView img = new ImageView(this);
            Bitmap bmp = Res.image("fav" + tag);
            if (bmp != null) img.setImageBitmap(bmp);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            r.addView(img, new LinearLayout.LayoutParams(dp(40), dp(40)));
            TextView t = label(favTitle(tag));
            t.setPadding(dp(14), 0, 0, 0);
            r.addView(t);
            r.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    favSelected = idx;
                    fillFavList();
                }
            });
            favList.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    private void moveFav(int delta) {
        int i = favSelected;
        if (i < 0 || i >= favs.size()) return;
        int j = i + delta;
        if (j >= 0 && j < favs.size()) {
            String a = favs.get(i);
            favs.set(i, favs.get(j));
            favs.set(j, a);
            favSelected = j;
            fillFavList();
        }
    }

    private void removeFav() {
        int i = favSelected;
        if (i >= 0 && i < favs.size()) {
            favs.remove(i);
            favSelected = -1;
            fillFavList();
            saveFavs();
        }
    }

    private void saveFavs() {
        List<String> l = new ArrayList<String>(favs);
        while (l.size() > Config.MAX_FAVOURITES) l.remove(l.size() - 1);
        put("Favourites", l);
        notifyService(ISLEM_FAVORILER);
    }

    // ----------------------------------------------------------- Hızlı Erişim
    private View pageSpeed() {
        LinearLayout p = newPage();
        LinearLayout pics = new LinearLayout(this);
        pics.setOrientation(LinearLayout.HORIZONTAL);
        for (String name : new String[]{"settingsgestureellipse", "settingsgesturehand2finger"}) {
            Bitmap b = Res.image(name);
            if (b == null) continue;
            ImageView img = new ImageView(this);
            img.setImageBitmap(b);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(16);
            pics.addView(img, lp);
        }
        add(p, pics);
        final Switch shortSw = check(I18n.t("Kısa çekince programı yanıma getir."),
                "isShortGestureEnabled", null);
        shortSw.setEnabled(s.getBool("isGestureEnabled"));
        add(p, check(I18n.t("Çift parmakla çekince hızlı erişim menüsünü aç."), "isGestureEnabled",
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean on) {
                        shortSw.setEnabled(on);
                    }
                }));
        add(p, shortSw);
        ((LinearLayout.LayoutParams) shortSw.getLayoutParams()).leftMargin = dp(24);
        add(p, check(I18n.t("Ekran alt kenarlarında çağırma oklarını göster."), "isSideArrowsEnabled", null));
        add(p, label(I18n.t("Fare ile: sağ tuşa basılı tutup sola (kırmızı), sağa (mavi), yukarı (siyah) "
                + "ya da aşağı (silgi) çekin.")));
        return p;
    }

    // ---------------------------------------------------------- Kapatma Onayı
    private View pageClose() {
        LinearLayout p = newPage();
        add(p, check(I18n.t("Programı kapatırken onay iste."), "isCloseConfirmationEnabled", null));
        return p;
    }

    // ------------------------------------------------------ Otomatik Başlatma
    private View pageAutostart() {
        // Android: ön yükleme yok; açılışta başlatmayı BootReceiver bu ayara bakarak yapar
        LinearLayout p = newPage();
        Switch sw = new Switch(this);
        sw.setText(I18n.t("Açılışta başlat"));
        sw.setTextColor(TEXT_COLOR);
        sw.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        sw.setMinHeight(dp(60));
        sw.setMinWidth(dp(560));
        sw.setChecked(s.getBool("AutoStart"));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean on) {
                s.load();
                s.set("AutoStart", on);
                s.set("PreLoad", false);
                s.save();
            }
        });
        add(p, sw);
        return p;
    }

    // ------------------------------------------------------------- Görünüm
    private static final class AyarAdapter extends ArrayAdapter<String> {
        private final int pad;

        AyarAdapter(Context ctx, List<String> items, int pad) {
            super(ctx, android.R.layout.simple_spinner_item, items);
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            this.pad = pad;
        }

        private View style(View v) {
            if (v instanceof TextView) {
                TextView t = (TextView) v;
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
                t.setMinHeight(pad * 4);
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setPadding(pad, 0, pad, 0);
            }
            return v;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            return style(super.getView(position, convertView, parent));
        }

        @Override
        public View getDropDownView(int position, View convertView, ViewGroup parent) {
            return style(super.getDropDownView(position, convertView, parent));
        }
    }

    private View combo(String title, Object[] values, String[] texts, final String key) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView lbl = label(title);
        row.addView(lbl, new LinearLayout.LayoutParams(dp(200), ViewGroup.LayoutParams.WRAP_CONTENT));
        final Spinner sp = new Spinner(this);
        List<String> items = new ArrayList<String>();
        for (String t : texts) items.add(t);
        sp.setAdapter(new AyarAdapter(this, items, dp(14)));
        final Object[] vals = values;
        Object current = s.get(key);
        int sel = 0;
        for (int i = 0; i < vals.length; i++) {
            if (vals[i].equals(current)) sel = i;
        }
        sp.setSelection(sel, false);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                Object v = vals[position];
                if (v.equals(s.get(key))) return;
                put(key, v);
                notifyService(ISLEM_AYARLAR);
                if ("Language".equals(key)) {
                    // Arayüz yeni dille yeniden kurulur
                    I18n.setLanguage((String) v);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            build();
                        }
                    });
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        row.addView(sp, new LinearLayout.LayoutParams(dp(360), ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private View pageAppearance() {
        LinearLayout p = newPage();
        add(p, combo(I18n.t("Dil"), new Object[]{"auto", "tr", "en"},
                new String[]{I18n.t("Otomatik"), "Türkçe", "English"}, "Language"));
        Object[] sizes = new Object[Config.MENU_SIZES.length + 1];
        String[] sizeNames = new String[sizes.length];
        sizes[0] = 0.0;
        sizeNames[0] = String.format(Locale.ROOT, I18n.t("Otomatik (şu an %%%d)"),
                Math.round(Kalem.autoMenuSize(this) * 100));
        for (int i = 0; i < Config.MENU_SIZES.length; i++) {
            sizes[i + 1] = Config.MENU_SIZES[i];
            sizeNames[i + 1] = "%" + Math.round(Config.MENU_SIZES[i] * 100);
        }
        add(p, combo(I18n.t("Menü boyutu"), sizes, sizeNames, "MenuSize"));
        add(p, combo(I18n.t("Alt menüler"), new Object[]{"auto", "left", "right"},
                new String[]{I18n.t("Otomatik (yer varsa sağda)"), I18n.t("Her zaman solda (sol el)"),
                        I18n.t("Her zaman sağda")}, "SubmenuSide"));
        // "Ekran" (çoklu ekran) seçeneği Android'de yok
        add(p, check(I18n.t("Renk körlüğüne uygun renkler"), "ColorBlindPalette",
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton b, boolean on) {
                        Styles.setColorblind(on);
                    }
                }));
        return p;
    }

    // ------------------------------------------------------------ Gelişmiş
    private View pageAdvanced() {
        LinearLayout p = newPage();
        add(p, check(I18n.t("El yazısını yumuşat"), "SmoothInk", null));
        add(p, check(I18n.t("Elle çizilen şekilleri düzelt (şekil tanıma)"), "ShapeRecognition", null));
        add(p, check(I18n.t("Dersi her dakika otomatik kaydet"), "Autosave", null));
        add(p, check(I18n.t("Güncellemeleri denetle"), "CheckUpdates", null));
        add(p, button(I18n.t("Ayarları dışa aktar"), new Runnable() {
            @Override
            public void run() {
                exportSettings();
            }
        }));
        add(p, button(I18n.t("Ayarları içe aktar"), new Runnable() {
            @Override
            public void run() {
                importSettings();
            }
        }));
        add(p, button(I18n.t("Hata raporu oluştur"), new Runnable() {
            @Override
            public void run() {
                bugReport();
            }
        }));
        return p;
    }

    /** API 19 altında kullanılan sabit dosya. */
    private File fixedFile() {
        File dir = null;
        try {
            dir = getExternalFilesDir(null);
        } catch (RuntimeException e) {
            dir = null;
        }
        if (dir == null) dir = getFilesDir();
        dir.mkdirs();
        return new File(dir, EXPORT_NAME);
    }

    private void exportSettings() {
        if (Build.VERSION.SDK_INT >= 19) {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            i.putExtra(Intent.EXTRA_TITLE, EXPORT_NAME);
            try {
                startActivityForResult(i, REQ_EXPORT);
                return;
            } catch (ActivityNotFoundException e) {
                // belge seçici yok: sabit dosyaya yaz
            }
        }
        File f = fixedFile();
        try {
            s.load();
            s.exportTo(f);
            message(I18n.f("Kaydedildi: %s", f.getPath()));
        } catch (IOException e) {
            message(I18n.f("Kaydedilemedi: %s", e.getMessage()));
        }
    }

    private void importSettings() {
        if (Build.VERSION.SDK_INT >= 19) {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            try {
                startActivityForResult(i, REQ_IMPORT);
                return;
            } catch (ActivityNotFoundException e) {
                // belge seçici yok: sabit dosyadan oku
            }
        }
        File f = fixedFile();
        if (!f.isFile()) {
            message(I18n.f("Açılamadı: %s", f.getPath()) + "\n\n" + I18n.t(
                    "Ayar dosyasını bu adla bu klasöre koyup yeniden deneyin."));
            return;
        }
        doImport(f);
    }

    private void doImport(File f) {
        try {
            s.importFrom(f);
        } catch (RuntimeException e) {
            message(I18n.f("Açılamadı: %s", e.getMessage()));
            return;
        }
        I18n.setLanguage(s.getString("Language"));
        Styles.setColorblind(s.getBool("ColorBlindPalette"));
        notifyService(ISLEM_HEPSI);
        build();
        message(I18n.t("Ayarlar içe aktarıldı. Bazı ayarlar yeniden başlatınca uygulanır."));
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            try {
                in.close();
            } finally {
                out.close();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        File tmp = new File(getCacheDir(), "ayar-aktar.json");
        if (requestCode == REQ_EXPORT) {
            try {
                s.load();
                s.exportTo(tmp);
                OutputStream os = getContentResolver().openOutputStream(uri, "wt");
                if (os == null) throw new IOException(uri.toString());
                copy(new FileInputStream(tmp), os);
                message(I18n.f("Kaydedildi: %s", uri.getLastPathSegment()));
            } catch (IOException e) {
                message(I18n.f("Kaydedilemedi: %s", e.getMessage()));
            } catch (RuntimeException e) {
                message(I18n.f("Kaydedilemedi: %s", e.getMessage()));
            } finally {
                tmp.delete();
            }
        } else if (requestCode == REQ_IMPORT) {
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                if (in == null) throw new IOException(uri.toString());
                copy(in, new FileOutputStream(tmp));
            } catch (IOException e) {
                message(I18n.f("Açılamadı: %s", e.getMessage()));
                tmp.delete();
                return;
            } catch (RuntimeException e) {
                message(I18n.f("Açılamadı: %s", e.getMessage()));
                tmp.delete();
                return;
            }
            doImport(tmp);
            tmp.delete();
        }
    }

    private void bugReport() {
        final String[] r;
        try {
            r = Diagnostics.writeReport(this);
        } catch (IOException e) {
            message(I18n.f("Kaydedilemedi: %s", e.getMessage()));
            return;
        }
        new AlertDialog.Builder(this)
                .setMessage(I18n.f("Hata raporu kaydedildi:\n%s\n\nGitHub'da yeni bir kayıt açılıyor; "
                        + "dosyayı oraya ekleyin.", r[0]))
                .setPositiveButton(I18n.t("Tamam"), new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        openUrl(r[1]);
                    }
                })
                .show();
    }

    // --------------------------------------------------------------- Hakkında
    private View pageAbout() {
        LinearLayout p = newPage();
        Bitmap logo = Res.image("fatihpenlogo_wide");
        if (logo != null) {
            ImageView img = new ImageView(this);
            img.setImageBitmap(logo);
            img.setAdjustViewBounds(true);
            img.setMaxWidth(dp(560));
            add(p, img);
        }
        String[] v = Update.VERSION.split("\\.");
        String shortVersion = v.length >= 2 ? v[0] + "." + v[1] : Update.VERSION;   // 2.0.0 -> 2.0
        add(p, title(Update.APP_NAME + " " + shortVersion));
        add(p, label("Fatih Kalem'in yeni sürümü. Pardus (ETAP dahil), Linux ve Windows için "
                + "baştan elden geçirildi: dokunmatik tahtada iki parmak jestleri, kalem "
                + "basıncı, HiDPI ekran desteği, yeni arka plan sayfaları ve daha kararlı "
                + "geri al / yinele."));
        add(p, title(I18n.f("Geliştiren: %s (%s)", Update.AUTHOR_NAME, Update.PORT_AUTHOR)));

        String[][] links = {
                {Update.GITHUB_URL, I18n.t("Proje sayfası (GitHub)")},
                {Update.GITHUB_URL + "/releases", I18n.t("Yeni sürümler")},
                {Update.GITHUB_URL + "/issues", I18n.t("Hata bildir")},
                {Update.GITHUB_PROFILE, "GitHub: @YahyaSvm"}};
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = null;
        for (int i = 0; i < links.length; i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(row);
            }
            final String url = links[i][0];
            Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
            b.setText(links[i][1]);
            b.setAllCaps(false);
            b.setTextColor(LINK_COLOR);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setMinHeight(dp(56));
            b.setPadding(dp(8), 0, dp(18), 0);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    openUrl(url);
                }
            });
            row.addView(b, new LinearLayout.LayoutParams(dp(280), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        add(p, grid);
        TextView by = label(BYLINE_TEXT);
        by.setTextColor(BYLINE_COLOR);
        by.setTypeface(Typeface.DEFAULT_BOLD);
        add(p, by);

        StringBuilder info = new StringBuilder();
        for (String line : Diagnostics.systemInfo(this)) {
            if (info.length() > 0) info.append('\n');
            info.append(line);
        }
        add(p, label(info.toString()));
        add(p, label("İlk Fatih Kalem (1.0): Hasan Yunus ATEŞ, MEB YEĞİTEK."));
        return p;
    }
}
