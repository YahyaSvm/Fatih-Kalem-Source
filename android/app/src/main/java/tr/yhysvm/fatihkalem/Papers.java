package tr.yhysvm.fatihkalem;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Arka plan sayfaları (çizgili, kareli, milimetrik ...), papers.py.
 *
 * Sayfalar ilk açılışta ekran çözünürlüğünde üretilir; kullanıcı aynı
 * klasöre kendi resimlerini de koyabilir.
 */
public final class Papers {
    private Papers() {
    }

    public static final String PAPERS_DIRNAME = "Arka Plan Sayfaları";
    public static final String LIBRARY_DIRNAME = "Görseller";
    static final String STAMP_NAME = ".boyut";

    /** Sayfa adları (PAGES sırasıyla). */
    public static final String[] PAGE_NAMES = {
            "01 Beyaz Sayfa.png",
            "02 Çizgili Sayfa.png",
            "03 Kareli Sayfa.png",
            "04 Milimetrik Sayfa.png",
            "05 Noktalı Sayfa.png",
            "06 Yeşil Tahta.png",
            "07 Siyah Tahta.png",
            "08 Dört Çizgili Defter.png",
            "09 Müzik Portesi.png",
            "10 Koordinat Düzlemi.png",
            "11 Sayı Doğrusu.png",
            "12 İzometrik Kâğıt.png",
    };

    public static File papersDir(Context ctx) {
        return new File(Config.dataHome(ctx), PAPERS_DIRNAME);
    }

    /**
     * Kütüphane görsellerinin aranacağı klasörler (var olanlar): veri
     * klasöründeki ve (kullanıcının dosya koyabileceği) dış klasördeki "Görseller".
     */
    public static List<File> libraryDirs(Context ctx) {
        List<File> dirs = new ArrayList<File>();
        dirs.add(new File(Config.dataHome(ctx), LIBRARY_DIRNAME));
        try {
            File ext = ctx.getExternalFilesDir(null);
            if (ext != null) dirs.add(new File(ext, LIBRARY_DIRNAME));
        } catch (RuntimeException e) {
            // dış depolama yok
        }
        List<File> out = new ArrayList<File>();
        for (File d : dirs) {
            if (d.isDirectory()) out.add(d);
        }
        return out;
    }

    /** Bir sayfayı dosyaya yazan iş (testlerde sahtesi verilir). */
    interface PageWriter {
        void write(File path, int index, int w, int h) throws IOException;
    }

    private static final Object LOCK = new Object();

    /**
     * Eksik sayfaları üretir, klasör yolunu döndürür.
     *
     * Çözünürlük değişince yalnızca programın kendi ürettiği (kullanıcının
     * değiştirmediği) sayfalar yeniden çizilir; kullanıcının aynı ada koyduğu
     * görseller korunur. İş parçacığı güvenlidir (arka planda çalıştırın).
     */
    public static File ensurePapers(Context ctx, int width, int height) {
        File lib = new File(Config.dataHome(ctx), LIBRARY_DIRNAME);
        lib.mkdirs();
        return ensure(papersDir(ctx), width, height, new PageWriter() {
            @Override
            public void write(File path, int index, int w, int h) throws IOException {
                writePng(path, index, w, h);
            }
        });
    }

    /** Damga mantığı (android.graphics'ten bağımsız; birim testli). */
    @SuppressWarnings("unchecked")
    static File ensure(File d, int width, int height, PageWriter writer) {
        synchronized (LOCK) {
            d.mkdirs();
            File stamp = new File(d, STAMP_NAME);
            String size = width + "x" + height;
            Object infoSize = null;
            Object infoFiles = null;
            String raw = null;
            try {
                raw = Settings.readText(stamp).trim();
            } catch (IOException e) {
                raw = null;
            }
            if (raw != null) {
                Object info;
                try {
                    info = MiniJson.parse(raw);
                } catch (RuntimeException e) {
                    info = null;
                }
                if (info instanceof Map) {
                    infoSize = ((Map<String, Object>) info).get("size");
                    infoFiles = ((Map<String, Object>) info).get("files");
                } else {
                    infoSize = raw;       // eski biçim: yalnızca boyut
                    infoFiles = new LinkedHashMap<String, Object>();
                }
            }
            Map<String, Object> generated = infoFiles instanceof Map
                    ? new LinkedHashMap<String, Object>((Map<String, Object>) infoFiles)
                    : new LinkedHashMap<String, Object>();
            boolean same = size.equals(infoSize);
            // Python'da sözlük döngüde dolduğu için eski biçimde yalnızca ilk sayfa
            // yenileniyordu; kayıt durumu döngüden önce alınır.
            boolean recorded = !generated.isEmpty();
            boolean ok = true;
            for (int i = 0; i < PAGE_NAMES.length; i++) {
                String name = PAGE_NAMES[i];
                File path = new File(d, name);
                boolean exists = path.exists();
                if (exists && same) continue;
                if (exists && recorded) {
                    Object g = generated.get(name);
                    boolean mine = g instanceof Number && path.exists()
                            && ((Number) g).longValue() == path.lastModified();
                    if (!mine) continue;          // kullanıcı değiştirmiş: dokunma
                }
                try {
                    writer.write(path, i, width, height);
                    generated.put(name, path.lastModified());
                } catch (IOException e) {
                    ok = false;
                } catch (RuntimeException e) {
                    ok = false;
                } catch (OutOfMemoryError e) {
                    ok = false;
                }
            }
            if (ok) {
                Map<String, Object> out = new LinkedHashMap<String, Object>();
                out.put("size", size);
                out.put("files", generated);
                try {
                    OutputStream os = new FileOutputStream(stamp);
                    try {
                        os.write(MiniJson.write(out, -1).getBytes("UTF-8"));
                    } finally {
                        os.close();
                    }
                } catch (IOException e) {
                    // önemli değil
                }
            }
            return d;
        }
    }

    private static void writePng(File path, int index, int w, int h) throws IOException {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        try {
            Canvas c = new Canvas(bmp);
            draw(c, index, w, h);
            OutputStream os = new FileOutputStream(path);
            try {
                if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, os)) {
                    throw new IOException("PNG yazılamadı: " + path);
                }
            } finally {
                os.close();
            }
        } finally {
            bmp.recycle();
        }
    }

    /** index numaralı sayfayı (PAGE_NAMES sırası) tuvale çizer. */
    public static void draw(Canvas c, int index, int w, int h) {
        switch (index) {
            case 0: white(c, w, h); break;
            case 1: lined(c, w, h); break;
            case 2: grid(c, w, h); break;
            case 3: millimetric(c, w, h); break;
            case 4: dotted(c, w, h); break;
            case 5: board(c, w, h); break;
            case 6: black(c, w, h); break;
            case 7: fourLines(c, w, h); break;
            case 8: music(c, w, h); break;
            case 9: coordinate(c, w, h); break;
            case 10: numberLine(c, w, h); break;
            default: isometric(c, w, h); break;
        }
    }

    // ------------------------------------------------------------ çizim

    private static int rgb(double r, double g, double b) {
        return rgba(r, g, b, 1.0);
    }

    private static int rgba(double r, double g, double b, double a) {
        return ((int) Math.round(a * 255) << 24) | ((int) Math.round(r * 255) << 16)
                | ((int) Math.round(g * 255) << 8) | (int) Math.round(b * 255);
    }

    private static Paint stroke(int color, float width) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(color);
        p.setStrokeWidth(width);
        return p;
    }

    private static Paint fill(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        return p;
    }

    private static Paint text(int color, float size) {
        Paint p = fill(color);
        p.setTypeface(Typeface.SANS_SERIF);
        p.setTextSize(size);
        return p;
    }

    private static void white(Canvas c, int w, int h) {
        c.drawColor(0xFFFFFFFF);
    }

    private static void lined(Canvas c, int w, int h) {
        white(c, w, h);
        int step = Math.max(32, h / 24);
        Path path = new Path();
        for (int y = step * 2; y < h; y += step) {
            path.moveTo(0, y + 0.5f);
            path.lineTo(w, y + 0.5f);
        }
        c.drawPath(path, stroke(rgb(0.55, 0.72, 0.9), 1.5f));
        c.drawLine(step * 3 + 0.5f, 0, step * 3 + 0.5f, h, stroke(rgb(0.92, 0.45, 0.45), 1.5f));
    }

    private static void grid(Canvas c, int w, int h) {
        white(c, w, h);
        int step = Math.max(30, h / 27);
        Path path = new Path();
        for (int x = 0; x < w; x += step) {
            path.moveTo(x + 0.5f, 0);
            path.lineTo(x + 0.5f, h);
        }
        for (int y = 0; y < h; y += step) {
            path.moveTo(0, y + 0.5f);
            path.lineTo(w, y + 0.5f);
        }
        c.drawPath(path, stroke(rgb(0.6, 0.75, 0.9), 1));
    }

    private static void millimetric(Canvas c, int w, int h) {
        white(c, w, h);
        int mm = Math.max(4, h / 216);
        float[] widths = {0.6f, 1.0f, 1.6f};
        double[] alphas = {0.35, 0.6, 0.9};
        int[] everys = {1, 5, 10};
        for (int i = 0; i < 3; i++) {
            int stepPx = mm * everys[i];
            Path path = new Path();
            for (int x = 0; x < w; x += stepPx) {
                path.moveTo(x + 0.5f, 0);
                path.lineTo(x + 0.5f, h);
            }
            for (int y = 0; y < h; y += stepPx) {
                path.moveTo(0, y + 0.5f);
                path.lineTo(w, y + 0.5f);
            }
            c.drawPath(path, stroke(rgba(0.95, 0.55, 0.25, alphas[i]), widths[i]));
        }
    }

    private static void dotted(Canvas c, int w, int h) {
        white(c, w, h);
        int step = Math.max(30, h / 27);
        Paint p = fill(rgb(0.45, 0.55, 0.7));
        for (int x = step; x < w; x += step) {
            for (int y = step; y < h; y += step) c.drawCircle(x, y, 1.6f, p);
        }
    }

    private static void board(Canvas c, int w, int h) {
        c.drawColor(rgb(0.12, 0.30, 0.22));
    }

    private static void black(Canvas c, int w, int h) {
        c.drawColor(rgb(0.08, 0.08, 0.1));
    }

    /** İlkokul dört çizgili defter (yazı satırları). */
    private static void fourLines(Canvas c, int w, int h) {
        white(c, w, h);
        int band = Math.max(80, h / 11);
        int gap = band / 3;
        int blue = rgb(0.55, 0.72, 0.9), red = rgb(0.85, 0.5, 0.5);
        int[] colors = {blue, red, red, blue};
        float[] widths = {1.4f, 1.0f, 1.0f, 1.4f};
        int y = band;
        while (y + band < h) {
            for (int i = 0; i < 4; i++) {
                Paint p = stroke(colors[i], widths[i]);
                int yy = y + i * gap;
                if (i == 1 || i == 2) p.setPathEffect(new DashPathEffect(new float[]{6, 5}, 0));
                Path path = new Path();
                path.moveTo(0, yy + 0.5f);
                path.lineTo(w, yy + 0.5f);
                c.drawPath(path, p);
            }
            y += band + gap * 2;
        }
    }

    /** Müzik portesi (beşli çizgi grupları). */
    private static void music(Canvas c, int w, int h) {
        white(c, w, h);
        int step = Math.max(14, h / 75);
        int group = step * 4;
        int y = step * 6;
        Paint p = stroke(rgb(0.25, 0.25, 0.3), 1.3f);
        while (y + group < h - step * 2) {
            Path path = new Path();
            for (int i = 0; i < 5; i++) {
                path.moveTo(w * 0.04f, y + i * step + 0.5f);
                path.lineTo(w * 0.96f, y + i * step + 0.5f);
            }
            c.drawPath(path, p);
            y += group + step * 5;
        }
    }

    /** Koordinat düzlemi: kareli zemin, x / y eksenleri ve sayılar. */
    private static void coordinate(Canvas c, int w, int h) {
        grid(c, w, h);
        int step = Math.max(30, h / 27);
        int cx = (w / 2) / step * step;
        int cy = (h / 2) / step * step;
        int col = rgb(0.15, 0.15, 0.2);
        Paint p = stroke(col, 2.2f);
        Path axes = new Path();
        axes.moveTo(0, cy + 0.5f);
        axes.lineTo(w, cy + 0.5f);
        axes.moveTo(cx + 0.5f, 0);
        axes.lineTo(cx + 0.5f, h);
        c.drawPath(axes, p);
        int[][] heads = {{w - 16, cy - 8, w, cy}, {w - 16, cy + 8, w, cy},
                {cx - 8, 16, cx, 0}, {cx + 8, 16, cx, 0}};
        Path arrows = new Path();
        for (int[] a : heads) {
            arrows.moveTo(a[0], a[1]);
            arrows.lineTo(a[2], a[3]);
        }
        c.drawPath(arrows, p);
        Paint t = text(col, (float) Math.max(12, step * 0.42));
        for (int k = -(cx / step) + 1; k < (w - cx) / step; k++) {
            if (k != 0) c.drawText(String.valueOf(k), cx + k * step - 5, cy + step * 0.6f, t);
        }
        for (int k = -(cy / step) + 1; k < (h - cy) / step; k++) {
            if (k != 0) c.drawText(String.valueOf(-k), cx + 6, cy + k * step + 5, t);
        }
        c.drawText("x", w - 22, cy - 12, t);
        c.drawText("y", cx + 12, 22, t);
    }

    /** Sayı doğrusu (-10 ... 10). */
    private static void numberLine(Canvas c, int w, int h) {
        white(c, w, h);
        int y = h / 2;
        float left = w * 0.05f, right = w * 0.95f;
        float unit = (right - left) / 20.0f;
        int col = rgb(0.15, 0.15, 0.2);
        Paint p = stroke(col, 3);
        c.drawLine(left - 20, y, right + 20, y, p);
        for (int sx = -1; sx <= 1; sx += 2) {
            float x = sx > 0 ? right + 20 : left - 20;
            Path a = new Path();
            a.moveTo(x - sx * 16, y - 10);
            a.lineTo(x, y);
            a.lineTo(x - sx * 16, y + 10);
            c.drawPath(a, p);
        }
        Paint t = text(col, Math.max(18, h / 45));
        Rect ext = new Rect();
        for (int k = -10; k <= 10; k++) {
            float x = left + (k + 10) * unit;
            Paint tick = stroke(col, k == 0 ? 2.5f : 1.6f);
            int len = k % 5 == 0 ? 18 : 11;
            c.drawLine(x, y - len, x, y + len, tick);
            String label = String.valueOf(k);
            t.getTextBounds(label, 0, label.length(), ext);
            c.drawText(label, x - ext.width() / 2f - ext.left, y + 48, t);
        }
    }

    /** İzometrik (üçgen) nokta kâğıdı: geometri ve hacim çizimleri için. */
    private static void isometric(Canvas c, int w, int h) {
        white(c, w, h);
        int step = Math.max(36, h / 24);
        double dy = step * 0.866;
        Paint p = fill(rgb(0.4, 0.5, 0.65));
        int row = 0;
        double y = dy / 2;
        while (y < h) {
            double x = row % 2 != 0 ? step / 2.0 : 0;
            while (x < w) {
                c.drawCircle((float) x, (float) y, 2.0f, p);
                x += step;
            }
            y += dy;
            row++;
        }
    }
}
