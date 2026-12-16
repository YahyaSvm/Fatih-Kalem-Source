package tr.yhysvm.fatihkalem;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.RandomAccessFile;
import java.io.StringWriter;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Günlük (log) dosyası ve tek tıkla hata raporu, diagnostics.py. */
public final class Diagnostics {
    private Diagnostics() {
    }

    public static final String TAG = "FatihKalem";
    private static volatile File logFile;

    /** ~/.cache/fatih-kalem karşılığı: getCacheDir(). */
    public static File logDir(Context ctx) {
        File d = ctx.getCacheDir();
        d.mkdirs();
        return d;
    }

    public static File logPath(Context ctx) {
        return new File(logDir(ctx), "fatih-kalem.log");
    }

    /**
     * Günlük dosyasını hazırlar (512 KB'yi aşınca .1 olarak döndürür) ve
     * yakalanmamış hataları dosyaya yazan işleyiciyi kurar. Uygulama
     * başlarken bir kez çağrılır.
     */
    public static synchronized void setupLogging(Context ctx) {
        File path = logPath(ctx);
        try {
            if (path.exists() && path.length() > 512 * 1024) {
                File old = new File(path.getPath() + ".1");
                old.delete();
                path.renameTo(old);
            }
        } catch (RuntimeException e) {
            // önemli değil
        }
        boolean first = logFile == null;
        logFile = path;
        info("Fatih Kalem " + Update.VERSION + " başladı (Android " + Build.VERSION.RELEASE
                + ", API " + Build.VERSION.SDK_INT + ")");
        if (!first) return;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    error("Yakalanmamış hata (" + t.getName() + ")", e);
                } catch (Throwable ignored) {
                    // günlük yazılamadı
                }
                if (prev != null) prev.uncaughtException(t, e);
            }
        });
    }

    public static void info(String msg) {
        Log.i(TAG, msg);
        append("INFO", msg, null);
    }

    public static void warn(String msg) {
        Log.w(TAG, msg);
        append("WARNING", msg, null);
    }

    public static void error(String msg, Throwable t) {
        Log.e(TAG, msg, t);
        append("ERROR", msg, t);
    }

    private static synchronized void append(String level, String msg, Throwable t) {
        File f = logFile;
        if (f == null) return;
        StringBuilder b = new StringBuilder();
        b.append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss,SSS", Locale.US).format(new Date()))
                .append(' ').append(level).append(" fatih-kalem: ").append(msg).append('\n');
        if (t != null) {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            b.append(sw.toString());
        }
        try {
            OutputStream os = new FileOutputStream(f, true);
            try {
                os.write(b.toString().getBytes("UTF-8"));
            } finally {
                os.close();
            }
        } catch (IOException e) {
            // günlük yazılamadı
        }
    }

    /** Ekranın üzerinde çizim izni (SYSTEM_ALERT_WINDOW). */
    public static boolean canDrawOverlays(Context ctx) {
        if (Build.VERSION.SDK_INT >= 23) {
            return android.provider.Settings.canDrawOverlays(ctx);
        }
        return ctx.checkCallingOrSelfPermission("android.permission.SYSTEM_ALERT_WINDOW")
                == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressWarnings("deprecation")
    public static List<String> systemInfo(Context ctx) {
        List<String> lines = new ArrayList<String>();
        lines.add("Fatih Kalem: " + Update.VERSION);
        lines.add("Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        lines.add("Cihaz: " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")");
        if (Build.VERSION.SDK_INT >= 21 && Build.SUPPORTED_ABIS != null) {
            lines.add("İşlemci: " + join(Build.SUPPORTED_ABIS));
        } else {
            lines.add("İşlemci: " + Build.CPU_ABI);
        }
        try {
            WindowManager wm = (WindowManager) ctx.getSystemService(Context.WINDOW_SERVICE);
            Display d = wm.getDefaultDisplay();
            DisplayMetrics m = new DisplayMetrics();
            if (Build.VERSION.SDK_INT >= 17) d.getRealMetrics(m);
            else d.getMetrics(m);
            lines.add("Ekran: " + m.widthPixels + "x" + m.heightPixels + ", " + m.densityDpi
                    + " dpi (ölçek " + m.density + ")");
        } catch (RuntimeException e) {
            lines.add("Ekran: ?");
        }
        boolean overlay;
        try {
            overlay = canDrawOverlays(ctx);
        } catch (RuntimeException e) {
            overlay = false;
        }
        lines.add("Diğer uygulamaların üzerinde gösterme izni: " + (overlay ? "var" : "yok"));
        lines.add("Dil: " + Locale.getDefault() + ", arayüz: " + I18n.language());
        return lines;
    }

    private static String join(String[] a) {
        StringBuilder b = new StringBuilder();
        for (String s : a) {
            if (b.length() > 0) b.append(", ");
            b.append(s);
        }
        return b.toString();
    }

    private static String readTail(File f, int max) {
        try {
            RandomAccessFile r = new RandomAccessFile(f, "r");
            try {
                long len = r.length();
                long start = Math.max(0, len - max * 2L);
                r.seek(start);
                byte[] buf = new byte[(int) (len - start)];
                r.readFully(buf);
                String s = new String(buf, "UTF-8");
                return s.length() > max ? s.substring(s.length() - max) : s;
            } finally {
                r.close();
            }
        } catch (IOException e) {
            return "(günlük yok)";
        }
    }

    /**
     * Raporu kullanıcının erişebildiği klasöre (getExternalFilesDir, yoksa
     * getFilesDir) yazar; {dosya yolu, GitHub yeni kayıt adresi} döndürür.
     */
    public static String[] writeReport(Context ctx) throws IOException {
        List<String> info = systemInfo(ctx);
        String logTail = readTail(logPath(ctx), 20000);
        File dir = null;
        try {
            dir = ctx.getExternalFilesDir(null);
        } catch (RuntimeException e) {
            dir = null;
        }
        if (dir == null) dir = ctx.getFilesDir();
        dir.mkdirs();
        String fname = new SimpleDateFormat("'fatih-kalem-hata-raporu-'yyyyMMdd-HHmm'.txt'", Locale.US)
                .format(new Date());
        File path = new File(dir, fname);
        String infoText = joinLines(info);
        OutputStream os = new FileOutputStream(path);
        try {
            os.write((infoText + "\n\n--- Günlük ---\n" + logTail).getBytes("UTF-8"));
        } finally {
            os.close();
        }
        String body = "**Sorun:**\n\n\n**Nasıl oluştu:**\n\n\n**Sistem:**\n```\n" + infoText
                + "\n```\n(Ayrıntılı günlük için `" + path.getName() + "` dosyasını ekleyin.)";
        String url = Update.GITHUB_URL + "/issues/new?title=" + enc("Hata: ") + "&body=" + enc(body);
        return new String[]{path.getPath(), url};
    }

    private static String joinLines(List<String> l) {
        StringBuilder b = new StringBuilder();
        for (String s : l) {
            if (b.length() > 0) b.append('\n');
            b.append(s);
        }
        return b.toString();
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Günlüğün tamamını okur (yoksa boş). */
    public static String readLog(Context ctx) {
        File f = logPath(ctx);
        try {
            FileInputStream in = new FileInputStream(f);
            try {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return new String(out.toByteArray(), "UTF-8");
            } finally {
                in.close();
            }
        } catch (IOException e) {
            return "";
        }
    }
}
