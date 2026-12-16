package tr.yhysvm.fatihkalem;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Ders dosyaları (.fkalem), PNG / PDF dışa aktarma ve otomatik kayıt (lesson.py).
 *
 * .fkalem dosyası bir ZIP arşividir:
 *     ders.json          sayfalar, çizgiler, metinler, dolgular, görseller
 *     gorseller/&lt;özet&gt;   kullanılan arka plan ve kütüphane görselleri
 * Böylece ders başka bir tahtada (USB bellekle) aynen açılabilir. Biçim
 * Pardus sürümüyle aynıdır: renkler (r, g, b) 0..1 ondalık sayılardır.
 */
public final class Lesson {
    private Lesson() {}

    public static final int FORMAT_VERSION = 1;
    public static final String EXTENSION = ".fkalem";

    // Kötü niyetli / bozuk dosyalara karşı sınırlar.
    public static final long MAX_JSON_BYTES = 64L * 1024 * 1024;
    public static final long MAX_IMAGE_BYTES = 64L * 1024 * 1024;
    public static final long MAX_TOTAL_IMAGE_BYTES = 512L * 1024 * 1024;
    public static final double MAX_COORD = 1e6;

    private static final Charset UTF8 = Charset.forName("UTF-8");

    private static volatile File dataHome;
    private static volatile File exportHome;

    /** data_home = getFilesDir(); kullanıcıya görünen dersler getExternalFilesDir(null). */
    public static void init(Context ctx) {
        File ext = null;
        try {
            ext = ctx.getExternalFilesDir(null);
        } catch (RuntimeException e) {
            // dış depolama yok
        }
        init(Config.dataHome(ctx), ext != null ? ext : ctx.getFilesDir());
    }

    /** Testler ve özel kurulumlar için. */
    public static void init(File data, File exports) {
        dataHome = data;
        exportHome = exports;
    }

    private static File mk(File base, String name) {
        if (base == null) throw new IllegalStateException("Lesson.init çağrılmadı");
        File d = new File(base, name);
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }

    /** Kaydedilen dersler (ve PDF): dış dosyalar/Dersler. */
    public static File lessonsDir() {
        return mk(exportHome, "Dersler");
    }

    /** Dışa aktarma kökü (getExternalFilesDir(null)). */
    public static File exportHome() {
        if (exportHome == null) throw new IllegalStateException("Lesson.init çağrılmadı");
        return exportHome;
    }

    public static File autosaveDir() {
        return mk(dataHome, "Otomatik Kayıt");
    }

    static File imagesCache() {
        return mk(dataHome, "ders-gorselleri");
    }

    // ------------------------------------------------------------ serileştirme --

    /** Kitabın değişmez anlık görüntüsü (başka iş parçacığına güvenle verilebilir). */
    public static final class Snapshot {
        public final List<Scene> scenes;
        public final int index;

        public Snapshot(List<Scene> scenes, int index) {
            this.scenes = Collections.unmodifiableList(new ArrayList<Scene>(scenes));
            this.index = index;
        }
    }

    /** loadLesson sonucu: kitap ve kaydedildiği ekran boyutu. */
    public static final class Loaded {
        public final Book book;
        public final int width, height;

        Loaded(Book book, int width, int height) {
            this.book = book;
            this.width = width;
            this.height = height;
        }
    }

    /** autosave sonucu: (yol, ad). */
    public static final class Saved {
        public final File path;
        public final String name;

        Saved(File path, String name) {
            this.path = path;
            this.name = name;
        }
    }

    public static Snapshot snapshot(Book book) {
        List<Scene> scenes = new ArrayList<Scene>(book.pages.size());
        for (History h : book.pages) scenes.add(h.scene);
        return new Snapshot(scenes, book.index);
    }

    private static double round(double v, int digits) {
        double m = Math.pow(10, digits);
        return Math.rint(v * m) / m;
    }

    /** float'ı kısa ondalık gösterimle (Python float gibi) yazdırmak için. */
    private static Double fl(float f) {
        return Double.valueOf(Float.toString(f));
    }

    private static List<Object> color(int c, int digits) {
        List<Object> out = new ArrayList<Object>(3);
        for (double v : Styles.toRgb(c)) out.add(digits >= 0 ? round(v, digits) : v);
        return out;
    }

    private static Map<String, Object> strokeDict(Stroke s) {
        List<Object> pts = new ArrayList<Object>(s.points.size());
        for (Pt p : s.points) {
            pts.add(Arrays.<Object>asList(round(p.x, 1), round(p.y, 1), round(p.p, 2)));
        }
        Map<String, Object> d = new LinkedHashMap<String, Object>();
        d.put("p", pts);
        d.put("c", color(s.color, 4));
        d.put("w", fl(s.width));
        d.put("h", fl(s.height));
        d.put("t", s.tip);
        d.put("r", fl(s.rotation));
        d.put("hl", s.highlighter);
        return d;
    }

    private interface ImageRef {
        String ref(String src);
    }

    private static Map<String, Object> sceneDict(Scene scene, ImageRef imageRef) {
        Map<String, Object> d = new LinkedHashMap<String, Object>();
        List<Object> strokes = new ArrayList<Object>();
        for (Stroke s : scene.strokes) strokes.add(strokeDict(s));
        d.put("strokes", strokes);
        List<Object> texts = new ArrayList<Object>();
        for (TextItem t : scene.texts) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("text", t.text);
            m.put("x", fl(t.x));
            m.put("y", fl(t.y));
            m.put("size", fl(t.size));
            m.put("color", color(t.color, -1));
            texts.add(m);
        }
        d.put("texts", texts);
        List<Object> fills = new ArrayList<Object>();
        for (FillItem f : scene.fills) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            List<Object> pts = new ArrayList<Object>();
            for (Pt p : f.points) pts.add(Arrays.<Object>asList(fl(p.x), fl(p.y)));
            m.put("points", pts);
            m.put("color", color(f.color, -1));
            m.put("alpha", fl(f.alpha));
            fills.add(m);
        }
        d.put("fills", fills);
        List<Object> bgs = new ArrayList<Object>();
        for (String p : scene.backgrounds) bgs.add(imageRef.ref(p));
        d.put("backgrounds", bgs);
        List<Object> lib = new ArrayList<Object>();
        for (LibraryItem i : scene.library) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("path", imageRef.ref(i.path));
            m.put("x", fl(i.x));
            m.put("y", fl(i.y));
            m.put("w", fl(i.width));
            m.put("h", fl(i.height));
            m.put("a", fl(i.angle));
            lib.add(m);
        }
        d.put("library", lib);
        float[] c = scene.curtain();
        d.put("curtain", c == null ? null
                : Arrays.<Object>asList(fl(c[0]), fl(c[1]), fl(c[2]), fl(c[3])));
        return d;
    }

    // ------------------------------------------------------------- doğrulama --

    private static Object get(Map<?, ?> d, String key, Object def) {
        return d.containsKey(key) ? d.get(key) : def;
    }

    /** Python bool(v). */
    private static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof Number) return ((Number) v).doubleValue() != 0;
        if (v instanceof String) return !((String) v).isEmpty();
        if (v instanceof List) return !((List<?>) v).isEmpty();
        if (v instanceof Map) return !((Map<?, ?>) v).isEmpty();
        return true;
    }

    private static double num(Object v) throws LessonError {
        return num(v, null, -MAX_COORD, MAX_COORD);
    }

    private static double num(Object v, Double def, double lo, double hi) throws LessonError {
        if (v instanceof Boolean || !(v instanceof Number)
                || Double.isNaN(((Number) v).doubleValue())) {
            if (def == null) throw new LessonError("sayı bekleniyordu");
            return def;
        }
        return Math.min(hi, Math.max(lo, ((Number) v).doubleValue()));
    }

    private static int colorFrom(Object v) throws LessonError {
        if (!(v instanceof List) || ((List<?>) v).size() < 3) throw new LessonError("renk bozuk");
        List<?> l = (List<?>) v;
        return Styles.rgb(num(l.get(0), 0.0, 0.0, 1.0), num(l.get(1), 0.0, 0.0, 1.0),
                num(l.get(2), 0.0, 0.0, 1.0));
    }

    private static Pt point(Object p, boolean withPressure) throws LessonError {
        if (!(p instanceof List) || ((List<?>) p).size() < 2) throw new LessonError("nokta bozuk");
        List<?> l = (List<?>) p;
        double x = num(l.get(0)), y = num(l.get(1));
        if (!withPressure) return new Pt(x, y);
        double pr = l.size() > 2 ? num(l.get(2), 0.5, 0.0, 1.0) : 0.5;
        return new Pt(x, y, pr);
    }

    private static List<?> list(Object v) throws LessonError {
        if (!(v instanceof List)) throw new LessonError("liste bekleniyordu");
        return (List<?>) v;
    }

    private static Stroke strokeFrom(Map<?, ?> d) throws LessonError {
        List<Pt> pts = new ArrayList<Pt>();
        for (Object p : list(get(d, "p", Collections.emptyList()))) pts.add(point(p, true));
        if (pts.isEmpty()) return null;
        double w = num(d.get("w"), 2.0, 0.5, 500.0);
        double h = num(d.get("h"), w, 0.5, 500.0);
        Object tip = get(d, "t", Ink.TIP_ELLIPSE);
        String t = Ink.TIP_RECT.equals(tip) ? Ink.TIP_RECT : Ink.TIP_ELLIPSE;
        return new Stroke(pts, colorFrom(d.get("c")), (float) w, (float) h, t,
                (float) num(d.get("r"), 0.0, -360.0, 360.0), truthy(get(d, "hl", false)));
    }

    private static TextItem textFrom(Map<?, ?> t) throws LessonError {
        Object text = t.get("text");
        if (!(text instanceof String) || ((String) text).isEmpty()) return null;
        return new TextItem((String) text, (float) num(t.get("x")), (float) num(t.get("y")),
                (float) num(t.get("size"), 32.0, 4.0, 1000.0), colorFrom(t.get("color")));
    }

    private static FillItem fillFrom(Map<?, ?> f) throws LessonError {
        List<Pt> pts = new ArrayList<Pt>();
        for (Object p : list(get(f, "points", Collections.emptyList()))) pts.add(point(p, false));
        if (pts.size() < 3) return null;
        return new FillItem(pts, colorFrom(f.get("color")),
                (float) num(f.get("alpha"), 0.45, 0.0, 1.0));
    }

    private interface ImagePath {
        String path(Object ref);
    }

    private static LibraryItem libraryFrom(Map<?, ?> i, ImagePath imagePath) throws LessonError {
        String path = imagePath.path(i.get("path"));
        if (path == null || path.isEmpty()) return null;
        return new LibraryItem(path, (float) num(i.get("x")), (float) num(i.get("y")),
                (float) num(i.get("w"), 100.0, 1.0, MAX_COORD),
                (float) num(i.get("h"), 100.0, 1.0, MAX_COORD),
                (float) num(i.get("a"), 0.0, -3600.0, 3600.0));
    }

    private interface Maker<T> {
        T make(Map<?, ?> raw) throws LessonError;
    }

    private static <T> List<T> items(Map<?, ?> d, String key, Maker<T> make) throws LessonError {
        Object seq = get(d, key, Collections.emptyList());
        if (!(seq instanceof List)) throw new LessonError("'" + key + "' liste değil");
        List<T> out = new ArrayList<T>();
        for (Object raw : (List<?>) seq) {
            if (!(raw instanceof Map)) throw new LessonError("'" + key + "' öğesi bozuk");
            T item = make.make((Map<?, ?>) raw);
            if (item != null) out.add(item);
        }
        return out;
    }

    /**
     * Sözlükten sahne kurar; tüm değerleri doğrular (bozuk dosya açılışta
     * temiz bir hata verir, sonradan çizim/silgi/otomatik kayıtta değil).
     */
    private static Scene sceneFrom(Object o, final ImagePath imagePath) throws LessonError {
        if (!(o instanceof Map)) throw new LessonError("sayfa bozuk");
        Map<?, ?> d = (Map<?, ?>) o;
        Object c = d.get("curtain");
        float[] curtain = null;
        if (truthy(c)) {
            if (!(c instanceof List) || ((List<?>) c).size() != 4) {
                throw new LessonError("perde bozuk");
            }
            List<?> l = (List<?>) c;
            curtain = new float[4];
            for (int k = 0; k < 4; k++) curtain[k] = (float) num(l.get(k));
        }
        Object backgrounds = get(d, "backgrounds", Collections.emptyList());
        if (!(backgrounds instanceof List)) throw new LessonError("arka planlar bozuk");
        List<Stroke> strokes = items(d, "strokes", new Maker<Stroke>() {
            @Override
            public Stroke make(Map<?, ?> raw) throws LessonError {
                return strokeFrom(raw);
            }
        });
        List<TextItem> texts = items(d, "texts", new Maker<TextItem>() {
            @Override
            public TextItem make(Map<?, ?> raw) throws LessonError {
                return textFrom(raw);
            }
        });
        List<FillItem> fills = items(d, "fills", new Maker<FillItem>() {
            @Override
            public FillItem make(Map<?, ?> raw) throws LessonError {
                return fillFrom(raw);
            }
        });
        List<String> bgs = new ArrayList<String>();
        for (Object b : (List<?>) backgrounds) {
            String p = imagePath.path(b);
            if (p != null && !p.isEmpty()) bgs.add(p);
        }
        List<LibraryItem> library = items(d, "library", new Maker<LibraryItem>() {
            @Override
            public LibraryItem make(Map<?, ?> raw) throws LessonError {
                return libraryFrom(raw, imagePath);
            }
        });
        return new Scene(strokes, bgs, library, curtain, texts, fills);
    }

    // ------------------------------------------------------------------ özet --

    // Aynı görselin özeti her otomatik kayıtta yeniden hesaplanmasın.
    private static final Map<String, String> digestCache = new HashMap<String, String>();

    private static MessageDigest sha1() {
        try {
            return MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex16(byte[] d) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 8; i++) b.append(String.format(Locale.ROOT, "%02x", d[i] & 0xFF));
        return b.toString();
    }

    static String fileDigest(File src) throws IOException {
        if (!src.isFile()) throw new IOException("yok: " + src);
        String key = src.getPath() + "\u0000" + src.lastModified() + "\u0000" + src.length();
        synchronized (digestCache) {
            String d = digestCache.get(key);
            if (d != null) return d;
        }
        MessageDigest h = sha1();
        InputStream in = new FileInputStream(src);
        try {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) h.update(buf, 0, n);
        } finally {
            in.close();
        }
        String digest = hex16(h.digest());
        synchronized (digestCache) {
            if (digestCache.size() > 512) digestCache.clear();
            digestCache.put(key, digest);
        }
        return digest;
    }

    private static final Set<String> COMPRESSED = new HashSet<String>(
            Arrays.asList(".png", ".jpg", ".jpeg", ".gif", ".webp"));

    /** Python os.path.splitext(...)[1] */
    static String splitExt(String path) {
        int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf(File.separatorChar));
        String base = path.substring(slash + 1);
        int dot = base.lastIndexOf('.');
        if (dot <= 0) return "";
        int lead = 0;
        while (lead < base.length() && base.charAt(lead) == '.') lead++;
        if (dot < lead) return "";
        return base.substring(dot);
    }

    /** tmp'yi target'ın yerine koyar (Android/Linux'ta atomik). */
    private static void replace(File tmp, File target) throws IOException {
        if (tmp.renameTo(target)) return;
        // Windows JVM (testler): hedef varsa renameTo başarısız olur
        if (target.exists() && target.delete() && tmp.renameTo(target)) return;
        throw new IOException("yeniden adlandırılamadı: " + target);
    }

    private static void copy(File src, OutputStream out) throws IOException {
        InputStream in = new FileInputStream(src);
        try {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } finally {
            in.close();
        }
    }

    private static long crc(File src) throws IOException {
        CRC32 c = new CRC32();
        InputStream in = new FileInputStream(src);
        try {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) c.update(buf, 0, n);
        } finally {
            in.close();
        }
        return c.getValue();
    }

    // ----------------------------------------------------------------- kayıt --

    public static File saveLesson(File path, Book book, int width, int height) throws IOException {
        return saveLesson(path, snapshot(book), width, height);
    }

    public static File saveLesson(File path, Snapshot snap, int width, int height)
            throws IOException {
        if (!path.getName().endsWith(EXTENSION)) {
            path = new File(path.getPath() + EXTENSION);
        }
        final Map<String, String> images = new LinkedHashMap<String, String>();
        ImageRef imageRef = new ImageRef() {
            @Override
            public String ref(String src) {
                if (images.containsKey(src)) return images.get(src);
                String digest;
                try {
                    digest = src == null ? null : fileDigest(new File(src));
                } catch (IOException e) {
                    digest = null;
                }
                if (digest == null) {
                    images.put(src, null);
                    return null;
                }
                String ext = splitExt(src).toLowerCase(Locale.ROOT);
                String name = "gorseller/" + digest + (ext.isEmpty() ? ".png" : ext);
                images.put(src, name);
                return name;
            }
        };
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("format", FORMAT_VERSION);
        data.put("program", "Fatih Kalem");
        data.put("width", width);
        data.put("height", height);
        data.put("current", snap.index);
        List<Object> pages = new ArrayList<Object>();
        for (Scene s : snap.scenes) pages.add(sceneDict(s, imageRef));
        data.put("pages", pages);

        File dir = path.getAbsoluteFile().getParentFile();
        if (dir != null && !dir.isDirectory()) dir.mkdirs();
        File tmp = File.createTempFile("tmp", EXTENSION, dir);
        try {
            ZipOutputStream z = new ZipOutputStream(new FileOutputStream(tmp));
            try {
                z.setMethod(ZipOutputStream.DEFLATED);
                z.putNextEntry(new ZipEntry("ders.json"));
                z.write(MiniJson.write(data, -1).getBytes(UTF8));
                z.closeEntry();
                Set<String> written = new HashSet<String>();
                for (Map.Entry<String, String> e : images.entrySet()) {
                    String name = e.getValue();
                    if (name == null || written.contains(name)) continue;   // aynı içerik iki yoldan
                    written.add(name);
                    File src = new File(e.getKey());
                    ZipEntry ze = new ZipEntry(name);
                    if (COMPRESSED.contains(splitExt(name))) {
                        ze.setMethod(ZipEntry.STORED);
                        ze.setSize(src.length());
                        ze.setCompressedSize(src.length());
                        ze.setCrc(crc(src));
                    }
                    z.putNextEntry(ze);
                    copy(src, z);
                    z.closeEntry();
                }
            } finally {
                z.close();
            }
            replace(tmp, path);
        } finally {
            if (tmp.exists()) tmp.delete();
        }
        return path;
    }

    // ----------------------------------------------------------------- açma --

    /**
     * Görseli içeriğinin özetiyle adlandırıp önbelleğe atomik olarak yazar.
     * Ad dosyadaki addan değil içerikten türetilir: böylece hazırlanmış bir
     * dosya başka derslerin görsellerinin yerine geçemez.
     */
    private static String extractImage(ZipFile z, ZipEntry info, File cache, long[] budget)
            throws IOException, LessonError {
        long declared = info.getSize();
        if (declared > MAX_IMAGE_BYTES || declared > budget[0]) {
            throw new LessonError("görsel çok büyük");
        }
        String ext = splitExt(info.getName()).toLowerCase(Locale.ROOT);
        boolean ok = ext.length() > 1 && ext.length() <= 6;
        for (int k = 1; ok && k < ext.length(); k++) {
            ok = Character.isLetterOrDigit(ext.charAt(k));
        }
        if (!ok) ext = ".png";
        File tmp = File.createTempFile(".parca-", null, cache);
        try {
            MessageDigest h = sha1();
            long size = 0;
            InputStream src = z.getInputStream(info);
            try {
                OutputStream dst = new FileOutputStream(tmp);
                try {
                    byte[] buf = new byte[1 << 16];
                    int n;
                    while ((n = src.read(buf)) > 0) {
                        size += n;
                        if (size > MAX_IMAGE_BYTES) throw new LessonError("görsel çok büyük");
                        h.update(buf, 0, n);
                        dst.write(buf, 0, n);
                    }
                } finally {
                    dst.close();
                }
            } finally {
                src.close();
            }
            budget[0] -= size;
            File target = new File(cache, hex16(h.digest()) + ext);
            if (target.exists()) {
                target.setLastModified(System.currentTimeMillis());   // kullanıldı: silinmesin
            } else {
                replace(tmp, target);
            }
            return target.getPath();
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }

    public static void pruneImageCache() {
        pruneImageCache(180);
    }

    /** Uzun süredir hiçbir dersin kullanmadığı görselleri siler. */
    public static void pruneImageCache(int maxAgeDays) {
        File cache = imagesCache();
        long limit = System.currentTimeMillis() - maxAgeDays * 86400000L;
        File[] files = cache.listFiles();
        if (files == null) return;
        for (File f : files) {
            long m = f.lastModified();
            if (m != 0 && m < limit) f.delete();
        }
    }

    private static byte[] readLimited(InputStream in, long limit) throws IOException, LessonError {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[1 << 16];
        int n;
        long total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > limit) throw new LessonError("ders.json çok büyük");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static int intOr0(Object v) {
        if (v instanceof Boolean) return ((Boolean) v) ? 1 : 0;   // Python: bool bir int'tir
        if (v instanceof Long || v instanceof Integer) {
            long l = ((Number) v).longValue();
            return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, l));
        }
        return 0;
    }

    /** Kitap ve (genişlik, yükseklik). Bozuk dosyada LessonError. */
    public static Loaded loadLesson(File path) throws IOException, LessonError {
        File cache = imagesCache();
        Object parsed;
        final Map<String, String> extracted = new HashMap<String, String>();
        try {
            ZipFile z = new ZipFile(path);
            try {
                ZipEntry info = z.getEntry("ders.json");
                if (info == null) throw new LessonError("ders.json yok");
                if (info.getSize() > MAX_JSON_BYTES) throw new LessonError("ders.json çok büyük");
                byte[] raw;
                InputStream in = z.getInputStream(info);
                try {
                    raw = readLimited(in, MAX_JSON_BYTES);
                } finally {
                    in.close();
                }
                String text;
                try {
                    text = UTF8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT)
                            .decode(ByteBuffer.wrap(raw)).toString();
                } catch (CharacterCodingException e) {
                    throw new LessonError("ders.json UTF-8 değil", e);
                }
                try {
                    parsed = MiniJson.parse(text);
                } catch (IllegalArgumentException e) {
                    throw new LessonError(String.valueOf(e.getMessage()), e);
                } catch (StackOverflowError e) {
                    throw new LessonError("ders.json bozuk");
                }
                if (!(parsed instanceof Map)) throw new LessonError("ders.json bozuk");
                long[] budget = {MAX_TOTAL_IMAGE_BYTES};
                Enumeration<? extends ZipEntry> en = z.entries();
                while (en.hasMoreElements()) {
                    ZipEntry zi = en.nextElement();
                    String name = zi.getName();
                    if (name.startsWith("gorseller/") && !name.endsWith("/")
                            && !extracted.containsKey(name)) {
                        extracted.put(name, extractImage(z, zi, cache, budget));
                    }
                }
            } finally {
                z.close();
            }
        } catch (ZipException e) {
            throw new LessonError(String.valueOf(e.getMessage()), e);
        }

        ImagePath imagePath = new ImagePath() {
            @Override
            public String path(Object ref) {
                return ref instanceof String ? extracted.get(ref) : null;
            }
        };
        Map<?, ?> data = (Map<?, ?>) parsed;
        Object pages = get(data, "pages", Collections.emptyList());
        if (!(pages instanceof List)) throw new LessonError("sayfalar bozuk");
        Book book = new Book();
        book.pages = new ArrayList<History>();
        List<?> pl = (List<?>) pages;
        for (int k = 0; k < pl.size() && k < Book.MAX_PAGES; k++) {
            History h = new History();
            h.scene = sceneFrom(pl.get(k), imagePath);
            book.pages.add(h);
        }
        if (book.pages.isEmpty()) book.pages.add(new History());
        Object cur = get(data, "current", 0L);
        long current = (cur instanceof Long || cur instanceof Integer) ? ((Number) cur).longValue() : 0;
        book.index = (int) Math.min(Math.max(0, current), book.pages.size() - 1);
        return new Loaded(book, intOr0(get(data, "width", 0L)), intOr0(get(data, "height", 0L)));
    }

    // ----------------------------------------------------------- dışa aktarma --

    private static void renderPage(Bitmap bmp, Scene scene, int width, int height,
                                   Render.ImageLoader pictures, Integer background) {
        bmp.eraseColor(background != null ? background : 0);
        Canvas c = new Canvas(bmp);
        c.save();
        Render.renderScene(c, scene, width, height, pictures);
        c.restore();
    }

    public static File exportPng(File path, Scene scene, int width, int height,
                                 Render.ImageLoader pictures) throws IOException {
        return exportPng(path, scene, width, height, pictures, 0xFFFFFFFF);
    }

    /** background null: saydam. */
    public static File exportPng(File path, Scene scene, int width, int height,
                                 Render.ImageLoader pictures, Integer background)
            throws IOException {
        if (!path.getName().toLowerCase(Locale.ROOT).endsWith(".png")) {
            path = new File(path.getPath() + ".png");
        }
        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        try {
            renderPage(bmp, scene, width, height, pictures, background);
            OutputStream out = new FileOutputStream(path);
            try {
                if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    throw new IOException("PNG yazılamadı");
                }
            } finally {
                out.close();
            }
        } finally {
            bmp.recycle();
        }
        return path;
    }

    public static File exportPdf(File path, List<Scene> scenes, int width, int height,
                                 Render.ImageLoader pictures) throws IOException {
        return exportPdf(path, scenes, width, height, pictures, 0xFFFFFFFF);
    }

    /** Her sahne bir PDF sayfası olur (piksel = punto). Sayfalar JPEG resimdir. */
    public static File exportPdf(File path, List<Scene> scenes, int width, int height,
                                 Render.ImageLoader pictures, Integer background)
            throws IOException {
        if (!path.getName().toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            path = new File(path.getPath() + ".pdf");
        }
        Bitmap bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        PdfWriter w = new PdfWriter(path);
        try {
            for (Scene scene : scenes) {
                renderPage(bmp, scene, width, height, pictures, background);
                w.addPage(bmp, width, height);
            }
        } finally {
            w.close();
            bmp.recycle();
        }
        return path;
    }

    public static String defaultName(String ext) {
        return new SimpleDateFormat("'Ders' yyyy-MM-dd HH.mm", Locale.US).format(new Date()) + ext;
    }

    public static Saved autosave(Book book, int width, int height) throws IOException {
        return autosave(snapshot(book), width, height, 30, null);
    }

    public static Saved autosave(Book book, int width, int height, int keep, String name)
            throws IOException {
        return autosave(snapshot(book), width, height, keep, name);
    }

    /**
     * Otomatik kayıt klasörüne yazar. Her ders kendi dosyasına yazılır
     * (name): aynı dakikada başlayan yeni bir ders eskisinin üzerine yazamaz.
     * Ad verilmezse saniyeli, benzersiz bir ad üretilir. En yeni keep dosya
     * tutulur. Dönüş: (yol, ad) ya da ders boşsa null.
     */
    public static Saved autosave(Snapshot snap, int width, int height, int keep, String name)
            throws IOException {
        boolean empty = true;
        for (Scene s : snap.scenes) {
            if (!s.isEmpty()) {
                empty = false;
                break;
            }
        }
        if (empty) return null;
        File d = autosaveDir();
        if (name == null || name.isEmpty()) {
            String base = new SimpleDateFormat("'Otomatik' yyyy-MM-dd HH.mm.ss", Locale.US)
                    .format(new Date());
            name = base + EXTENSION;
            int n = 2;
            while (new File(d, name).exists()) {
                name = base + " (" + n + ")" + EXTENSION;
                n++;
            }
        }
        File path = new File(d, name);
        saveLesson(path, snap, width, height);
        File[] all = d.listFiles();
        if (all == null) all = new File[0];
        List<File> files = new ArrayList<File>();
        for (File f : all) if (f.getName().endsWith(EXTENSION)) files.add(f);
        final Map<File, Long> mtimes = new HashMap<File, Long>();
        for (File f : files) mtimes.put(f, f.lastModified());
        Collections.sort(files, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return mtimes.get(a).compareTo(mtimes.get(b));
            }
        });
        // Python files[:-keep]
        int drop = keep > 0 ? Math.max(0, files.size() - keep)
                : (keep == 0 ? 0 : Math.min(files.size(), -keep));
        for (int i = 0; i < drop; i++) {
            File old = files.get(i);
            if (old.getName().equals(name)) continue;
            old.delete();
        }
        return new Saved(path, name);
    }
}
