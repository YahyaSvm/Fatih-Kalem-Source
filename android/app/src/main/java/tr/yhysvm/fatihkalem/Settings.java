package tr.yhysvm.fatihkalem;

import android.content.Context;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ayar dosyası (config.py Settings sınıfı).
 *
 * Değer türleri: Boolean, Integer, Double, String, List&lt;String&gt;.
 * Arka plan iş parçacıklarından da (güncelleme denetimi) kullanıldığı için
 * yöntemler eşzamanlıdır.
 */
public final class Settings {
    private static final String TAG = "FatihKalem";

    public final File path;
    public final File systemPath;
    private final Map<String, Object> values = new LinkedHashMap<String, Object>();

    /** Uygulama ayarları: getFilesDir()/ayarlar.json + dış klasördeki sistem varsayılanları. */
    public static Settings create(Context ctx) {
        return new Settings(new File(Config.configDir(ctx), Config.SETTINGS_FILENAME),
                Config.systemDefaultsPath(ctx));
    }

    /** systemPath null olabilir (sistem varsayılanı yok). */
    public Settings(File path, File systemPath) {
        this.path = path;
        this.systemPath = systemPath;
        load();
    }

    // ------------------------------------------------------------- okuma

    private static boolean sameType(Object value, Object def) {
        if (def instanceof Boolean) return value instanceof Boolean;
        if (def instanceof Double) return value instanceof Long || value instanceof Integer
                || value instanceof Double;
        if (def instanceof Integer) {
            if (!(value instanceof Long || value instanceof Integer)) return false;
            long l = ((Number) value).longValue();
            return l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE;
        }
        if (def instanceof String) return value instanceof String;
        if (def instanceof List) return value instanceof List;
        return false;
    }

    private static void merge(Map<String, Object> target, Map<String, Object> data) {
        for (Map.Entry<String, Object> e : Config.DEFAULTS.entrySet()) {
            String key = e.getKey();
            Object def = e.getValue();
            if (!data.containsKey(key)) continue;
            Object v = data.get(key);
            if (v == null || !sameType(v, def)) continue;
            if (def instanceof Double) v = ((Number) v).doubleValue();
            else if (def instanceof Integer) v = ((Number) v).intValue();
            else if (def instanceof List) v = new ArrayList<Object>((List<?>) v);
            target.put(key, v);
        }
        // 2.3 ve öncesi: "MenuScale" (varsayılanı 1.0 ve her kayıtta yazılırdı).
        // Yalnızca elle değiştirilmiş değer taşınır; 1.0 olanlar otomatiğe geçer.
        Object old = data.get("MenuScale");
        if (!data.containsKey("MenuSize") && old instanceof Number
                && ((Number) old).doubleValue() != 1.0) {
            target.put("MenuSize", ((Number) old).doubleValue());
        }
    }

    static String readText(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            String s = new String(out.toByteArray(), "UTF-8");
            if (!s.isEmpty() && s.charAt(0) == 0xFEFF) s = s.substring(1);
            return s;
        } finally {
            in.close();
        }
    }

    /** Dosyayı okur; sözlük değilse ya da bozuksa boş sözlük. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> read(File f) {
        if (f == null) return new LinkedHashMap<String, Object>();
        try {
            Object data = MiniJson.parse(readText(f));
            if (data instanceof Map) return (Map<String, Object>) data;
        } catch (IOException e) {
            // yok / okunamıyor
        } catch (RuntimeException e) {
            // bozuk JSON
        } catch (StackOverflowError e) {
            // aşırı iç içe
        }
        return new LinkedHashMap<String, Object>();
    }

    private static Map<String, Object> copyDefaults() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Object> e : Config.DEFAULTS.entrySet()) {
            Object v = e.getValue();
            if (v instanceof List) v = new ArrayList<Object>((List<?>) v);
            m.put(e.getKey(), v);
        }
        return m;
    }

    public synchronized void load() {
        values.clear();
        values.putAll(copyDefaults());
        if (systemPath != null) merge(values, read(systemPath));
        merge(values, read(path));
        validate();
    }

    private static List<Object> strings(Object list, int limit, boolean colors) {
        List<Object> out = new ArrayList<Object>();
        if (!(list instanceof List)) return out;
        for (Object o : (List<?>) list) {
            if (out.size() >= limit) break;
            if (o instanceof String && (!colors || ((String) o).startsWith("#"))) out.add(o);
        }
        return out;
    }

    private void validate() {
        Map<String, Object> v = values;
        v.put("Favourites", strings(v.get("Favourites"), Config.MAX_FAVOURITES, false));
        String[] keys = {"PenStyle", "ColorNo", "InkSize"};
        int[] lo = {0, 1, 1};
        int[] hi = {2, 7, 6};
        for (int k = 0; k < keys.length; k++) {
            int x = (Integer) v.get(keys[k]);
            if (x < lo[k] || x > hi[k]) v.put(keys[k], Config.DEFAULTS.get(keys[k]));
        }
        String lang = (String) v.get("Language");
        if (!("auto".equals(lang) || "tr".equals(lang) || "en".equals(lang))) v.put("Language", "auto");
        String side = (String) v.get("SubmenuSide");
        if (!("auto".equals(side) || "left".equals(side) || "right".equals(side))) {
            v.put("SubmenuSide", "auto");
        }
        double size = (Double) v.get("MenuSize");
        if (size != 0.0) v.put("MenuSize", Math.min(Config.MENU_SIZE_MAX, Math.max(1.0, size)));
        v.put("RecentColors", strings(v.get("RecentColors"), Config.MAX_RECENT_COLORS, true));
        v.put("CustomPalette", strings(v.get("CustomPalette"), Config.MAX_CUSTOM_PALETTE, true));
    }

    // ---------------------------------------------------- dışa / içe aktar

    public synchronized void exportTo(File out) throws IOException {
        OutputStream os = new FileOutputStream(out);
        try {
            os.write(MiniJson.write(values, 2).getBytes("UTF-8"));
        } finally {
            os.close();
        }
    }

    /** Geçersiz dosyada IllegalArgumentException("geçersiz ayar dosyası"). */
    public synchronized void importFrom(File in) {
        Map<String, Object> data = read(in);
        if (data.isEmpty()) throw new IllegalArgumentException("geçersiz ayar dosyası");
        merge(values, data);
        validate();
        save();
    }

    /** Rengi son kullanılanların başına ekler (en çok 5). */
    @SuppressWarnings("unchecked")
    public synchronized void addRecentColor(int color) {
        String h = Config.rgbToHex(color);
        List<Object> lst = new ArrayList<Object>();
        lst.add(h);
        for (Object c : (List<Object>) values.get("RecentColors")) {
            if (!h.equals(c)) lst.add(c);
        }
        while (lst.size() > Config.MAX_RECENT_COLORS) lst.remove(lst.size() - 1);
        values.put("RecentColors", lst);
    }

    /**
     * Atomik yazar. Başarısızlık programı düşürmez; false döner ve günlüğe
     * yazılır (klasör yazılamaz, disk dolu vb.).
     */
    public synchronized boolean save() {
        File tmp = null;
        try {
            File dir = path.getAbsoluteFile().getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
                throw new IOException("klasör oluşturulamadı: " + dir);
            }
            tmp = File.createTempFile(".ayarlar-", "", dir);
            FileOutputStream os = new FileOutputStream(tmp);
            try {
                os.write(MiniJson.write(values, 2).getBytes("UTF-8"));
                os.flush();
                try {
                    os.getFD().sync();
                } catch (IOException e) {
                    // bazı dosya sistemleri desteklemez
                }
            } finally {
                os.close();
            }
            if (!tmp.renameTo(path)) {
                // Windows (JVM testleri): hedef varken taşıma başarısız olur
                if (!path.delete() || !tmp.renameTo(path)) {
                    throw new IOException("taşınamadı: " + path);
                }
            }
            tmp = null;
            return true;
        } catch (IOException e) {
            logError("Ayarlar kaydedilemedi", e);
            return false;
        } catch (RuntimeException e) {
            logError("Ayarlar kaydedilemedi", e);
            return false;
        } finally {
            if (tmp != null) tmp.delete();
        }
    }

    private static void logError(String msg, Throwable t) {
        try {
            Log.e(TAG, msg, t);
        } catch (RuntimeException e) {
            // JVM testi: android.util.Log yok
            System.err.println(msg + ": " + t);
        }
    }

    // ------------------------------------------------------------ erişim

    /** Python settings[key]. Bilinmeyen anahtarda null. */
    public synchronized Object get(String key) {
        return values.get(key);
    }

    /** Python settings[key] = value. Listeler kopyalanır. */
    public synchronized void set(String key, Object value) {
        if (value instanceof List) value = new ArrayList<Object>((List<?>) value);
        values.put(key, value);
    }

    public synchronized int getInt(String key) {
        Object v = values.get(key);
        return v instanceof Number ? ((Number) v).intValue() : 0;
    }

    public synchronized double getDouble(String key) {
        Object v = values.get(key);
        return v instanceof Number ? ((Number) v).doubleValue() : 0.0;
    }

    public synchronized float getFloat(String key) {
        return (float) getDouble(key);
    }

    public synchronized boolean getBool(String key) {
        Object v = values.get(key);
        return v instanceof Boolean && (Boolean) v;
    }

    public synchronized String getString(String key) {
        Object v = values.get(key);
        return v == null ? "" : v.toString();
    }

    /** Liste ayarının (yalnızca metin öğeleri) kopyası. */
    public synchronized List<String> getList(String key) {
        List<String> out = new ArrayList<String>();
        Object v = values.get(key);
        if (v instanceof List) {
            for (Object o : (List<?>) v) {
                if (o instanceof String) out.add((String) o);
            }
        }
        return out;
    }

    /** Tüm değerlerin kopyası. */
    public synchronized Map<String, Object> values() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Object> e : values.entrySet()) {
            Object v = e.getValue();
            if (v instanceof List) v = new ArrayList<Object>((List<?>) v);
            m.put(e.getKey(), v);
        }
        return m;
    }
}
