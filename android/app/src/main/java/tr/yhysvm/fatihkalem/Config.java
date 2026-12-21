package tr.yhysvm.fatihkalem;

import android.content.Context;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Kullanıcı ayarları (orijinaldeki My.Settings karşılığı), config.py.
 *
 * Ayarlar getFilesDir()/ayarlar.json dosyasında tutulur. Dosya her kayıtta
 * önce geçici dosyaya yazılıp sonra taşınır. Okul / BT yöneticisinin
 * varsayılanları getExternalFilesDir(null)/ayarlar.json dosyasından okunur.
 */
public final class Config {
    private Config() {
    }

    /** Varsayılanlar (Python DEFAULTS ile aynı sıra ve türler). */
    public static final Map<String, Object> DEFAULTS;

    static {
        Map<String, Object> d = new LinkedHashMap<String, Object>();
        d.put("PenStyle", 1);                 // 0 keçeli, 1 dolma, 2 fosforlu
        d.put("ColorNo", 2);
        d.put("InkSize", 3);
        d.put("InkColor", "#00009D");         // ColorNo 7 iken kullanılan özel renk
        d.put("isStartupPositionDefault", true);
        d.put("Left", 0);
        d.put("Top", 0);
        d.put("AutoStart", false);
        d.put("PreLoad", false);
        d.put("isSideArrowsEnabled", true);
        d.put("isShortGestureEnabled", true);
        d.put("isCloseConfirmationEnabled", false);
        d.put("isGestureEnabled", true);
        d.put("Favourites", Collections.unmodifiableList(new ArrayList<String>()));  // en fazla 20
        d.put("LastBrowsedPath", "");
        // --- 2.1 ile gelenler
        d.put("Language", "auto");            // auto | tr | en
        d.put("MenuSize", 0.0);               // 0 otomatik; 1.0 ... 3.0 (eski adı MenuScale)
        d.put("SubmenuSide", "auto");         // auto | left | right
        d.put("ColorBlindPalette", false);
        d.put("SmoothInk", false);
        d.put("ShapeRecognition", false);
        d.put("Monitor", -1);                 // -1 birincil, -2 tüm ekranlar, 0.. ekran no
        d.put("CheckUpdates", true);
        d.put("LastUpdateCheck", 0.0);
        d.put("DismissedVersion", "");
        d.put("Autosave", true);
        d.put("RecentColors", Collections.unmodifiableList(new ArrayList<String>()));   // en yeni başta
        d.put("CustomPalette", Collections.unmodifiableList(new ArrayList<String>()));  // kayıtlı renkler
        d.put("StudentList", "");
        d.put("LotRange", "1-30");
        DEFAULTS = Collections.unmodifiableMap(d);
    }

    public static final int MAX_FAVOURITES = 20;
    public static final int MAX_RECENT_COLORS = 5;
    public static final int MAX_CUSTOM_PALETTE = 4;

    public static final double[] MENU_SIZES = {1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0};
    public static final double MENU_SIZE_MAX = 3.0;

    /**
     * Otomatik menü boyutu: yüksek çözünürlüklü ya da büyük (akıllı tahta)
     * ekranlarda menü büyür. height mantıksal piksel (dp), widthMm fiziksel
     * genişlik (bilinmiyorsa 0). Pardus sürümüyle aynı kural.
     */
    public static double autoMenuSize(double height, double widthMm) {
        double size = 1.0;
        if (height >= 2000) size = 2.0;
        else if (height >= 1400) size = 1.5;
        // 45 inç ve üzeri ekranlar tahtadır; saçma (4 m üstü) değerler yok sayılır.
        if (widthMm >= 1000 && widthMm <= 4000) size = Math.max(size, 1.5);
        return size;
    }

    public static final String SETTINGS_FILENAME = "ayarlar.json";

    /** Varsayılan özel renk (#00009D), hexToRgb'nin hata dönüşü. */
    public static final int DEFAULT_INK = 0xFF00009D;

    /** Ayar klasörü (~/.config/fatih-kalem karşılığı). */
    public static File configDir(Context ctx) {
        return ctx.getFilesDir();
    }

    /** Veri klasörü (~/.local/share/fatih-kalem karşılığı). */
    public static File dataHome(Context ctx) {
        return ctx.getFilesDir();
    }

    /**
     * Sistem varsayılanları dosyası (/etc/fatih-kalem/ayarlar.json karşılığı):
     * getExternalFilesDir(null)/ayarlar.json. Okul önceden yükleyebilir.
     * Dış depolama yoksa null.
     */
    public static File systemDefaultsPath(Context ctx) {
        File ext = null;
        try {
            ext = ctx.getExternalFilesDir(null);
        } catch (RuntimeException e) {
            // dış depolama yok
        }
        return ext == null ? null : new File(ext, SETTINGS_FILENAME);
    }

    /**
     * "#RRGGBB" ya da orijinal "#AARRGGBB" metnini opak ARGB renge çevirir.
     * Geçersizse #00009D döner (Python hex_to_rgb gibi).
     */
    public static int hexToRgb(String text) {
        if (text == null) return DEFAULT_INK;
        int k = 0;
        while (k < text.length() && text.charAt(k) == '#') k++;
        text = text.substring(k);
        if (text.length() == 8) text = text.substring(2);   // #AARRGGBB (orijinal biçim)
        int[] c = new int[3];
        try {
            for (int j = 0; j < 3; j++) {
                int a = j * 2;
                if (a >= text.length()) return DEFAULT_INK;
                String part = text.substring(a, Math.min(a + 2, text.length())).trim();
                if (part.isEmpty() || part.startsWith("-")) return DEFAULT_INK;
                if (part.startsWith("+")) part = part.substring(1);
                if (part.isEmpty()) return DEFAULT_INK;
                c[j] = Integer.parseInt(part, 16);
            }
        } catch (NumberFormatException e) {
            return DEFAULT_INK;
        }
        return 0xFF000000 | (c[0] << 16) | (c[1] << 8) | c[2];
    }

    /** ARGB rengi "#RRGGBB" metnine çevirir (saydamlık yok sayılır). */
    public static String rgbToHex(int color) {
        return String.format("#%02X%02X%02X", (color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF);
    }

    /**
     * 0..1 aralığındaki r, g, b'den opak ARGB renk. Yuvarlama Python
     * round() gibidir (yarımda çifte), böylece rgb_to_hex ile aynı sonucu verir.
     */
    public static int rgb(double r, double g, double b) {
        return 0xFF000000 | (channel(r) << 16) | (channel(g) << 8) | channel(b);
    }

    private static int channel(double v) {
        int c = (int) Math.rint(v * 255);
        return c < 0 ? 0 : (c > 255 ? 255 : c);
    }
}
