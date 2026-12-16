package tr.yhysvm.fatihkalem;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * En küçük PDF yazıcı: her sayfa tek bir JPEG resimdir (DCTDecode).
 *
 * android.graphics.pdf API 19+ olduğu için kullanılmaz. lesson.export_pdf
 * gibi sayfa boyutu piksel = punto alınır (genişlik x yükseklik pt).
 * Bellek için sayfalar tek tek eklenebilir:
 * <pre>
 *   PdfWriter w = new PdfWriter(file);
 *   w.addPage(bitmap, W, H);   // her sayfa için, sonra bitmap.recycle()
 *   w.close();
 * </pre>
 */
public final class PdfWriter implements Closeable {
    public static final int DEFAULT_QUALITY = 92;

    private final OutputStream out;
    private long pos;
    private final List<Long> offsets = new ArrayList<Long>();   // nesne no - 1
    private final List<Integer> pageObjs = new ArrayList<Integer>();
    private final String title;
    private boolean closed;

    // 1: katalog, 2: sayfalar, 3: bilgi; sayfalar 4'ten başlar
    private static final int CATALOG = 1, PAGES = 2, INFO = 3;

    public PdfWriter(File file) throws IOException {
        this(new FileOutputStream(file), "Fatih Kalem dersi");
    }

    public PdfWriter(OutputStream os, String title) throws IOException {
        this.out = new BufferedOutputStream(os, 65536);
        this.title = title;
        for (int i = 0; i < 3; i++) offsets.add(-1L);
        raw("%PDF-1.4\n%âãÏÓ\n");
    }

    /** Sayfayı JPEG olarak ekler; saydam alanlar beyaz olur. */
    public void addPage(Bitmap page, float widthPt, float heightPt, int quality) throws IOException {
        Bitmap src = page;
        Bitmap tmp = null;
        if (page.hasAlpha()) {
            tmp = Bitmap.createBitmap(page.getWidth(), page.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(tmp);
            c.drawColor(0xFFFFFFFF);
            c.drawBitmap(page, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
            src = tmp;
        }
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        try {
            if (!src.compress(Bitmap.CompressFormat.JPEG, quality, jpeg)) {
                throw new IOException("JPEG sıkıştırılamadı");
            }
        } finally {
            if (tmp != null) tmp.recycle();
        }
        addJpegPage(jpeg.toByteArray(), page.getWidth(), page.getHeight(), widthPt, heightPt);
    }

    public void addPage(Bitmap page, float widthPt, float heightPt) throws IOException {
        addPage(page, widthPt, heightPt, DEFAULT_QUALITY);
    }

    /** Hazır JPEG verisiyle (RGB) sayfa ekler. */
    public void addJpegPage(byte[] jpeg, int pxWidth, int pxHeight, float widthPt, float heightPt)
            throws IOException {
        if (closed) throw new IOException("PDF kapalı");
        int page = offsets.size() + 1;
        int contents = page + 1;
        int image = page + 2;
        String w = num(widthPt), h = num(heightPt);
        beginObj(page);
        raw("<< /Type /Page /Parent " + PAGES + " 0 R /MediaBox [0 0 " + w + " " + h + "]"
                + " /Resources << /XObject << /Im0 " + image + " 0 R >> /ProcSet [/PDF /ImageC] >>"
                + " /Contents " + contents + " 0 R >>\nendobj\n");
        byte[] cs = ("q " + w + " 0 0 " + h + " 0 0 cm /Im0 Do Q\n").getBytes("ISO-8859-1");
        beginObj(contents);
        raw("<< /Length " + cs.length + " >>\nstream\n");
        bytes(cs);
        raw("\nendstream\nendobj\n");
        beginObj(image);
        raw("<< /Type /XObject /Subtype /Image /Width " + pxWidth + " /Height " + pxHeight
                + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length "
                + jpeg.length + " >>\nstream\n");
        bytes(jpeg);
        raw("\nendstream\nendobj\n");
        pageObjs.add(page);
    }

    public int pageCount() {
        return pageObjs.size();
    }

    /** Katalog, sayfa ağacı, xref ve trailer'ı yazıp dosyayı kapatır. */
    @Override
    public void close() throws IOException {
        if (closed) return;
        closed = true;
        try {
            beginObj(CATALOG);
            raw("<< /Type /Catalog /Pages " + PAGES + " 0 R >>\nendobj\n");
            StringBuilder kids = new StringBuilder();
            for (int p : pageObjs) {
                if (kids.length() > 0) kids.append(' ');
                kids.append(p).append(" 0 R");
            }
            beginObj(PAGES);
            raw("<< /Type /Pages /Kids [" + kids + "] /Count " + pageObjs.size() + " >>\nendobj\n");
            beginObj(INFO);
            raw("<< /Creator " + pdfString("Fatih Kalem") + " /Producer " + pdfString("Fatih Kalem")
                    + " /Title " + pdfString(title) + " >>\nendobj\n");
            long xref = pos;
            int size = offsets.size() + 1;
            StringBuilder b = new StringBuilder();
            b.append("xref\n0 ").append(size).append('\n');
            b.append("0000000000 65535 f \n");
            for (long off : offsets) b.append(String.format(Locale.US, "%010d 00000 n \n", off));
            b.append("trailer\n<< /Size ").append(size).append(" /Root ").append(CATALOG)
                    .append(" 0 R /Info ").append(INFO).append(" 0 R >>\nstartxref\n")
                    .append(xref).append("\n%%EOF\n");
            raw(b.toString());
            out.flush();
        } finally {
            out.close();
        }
    }

    /** Kolaylık: tüm sayfaları tek seferde yazar. */
    public static void write(File out, List<Bitmap> pages, float pageWidthPt, float pageHeightPt)
            throws IOException {
        PdfWriter w = new PdfWriter(out);
        try {
            for (Bitmap b : pages) w.addPage(b, pageWidthPt, pageHeightPt);
        } finally {
            w.close();
        }
    }

    // ------------------------------------------------------------ yardımcı

    private void beginObj(int no) throws IOException {
        while (offsets.size() < no) offsets.add(-1L);
        offsets.set(no - 1, pos);
        raw(no + " 0 obj\n");
    }

    private void raw(String s) throws IOException {
        bytes(s.getBytes("ISO-8859-1"));
    }

    private void bytes(byte[] b) throws IOException {
        out.write(b);
        pos += b.length;
    }

    static String num(float v) {
        String s = String.format(Locale.US, "%.4f", v);
        if (s.indexOf('.') >= 0) {
            int e = s.length();
            while (s.charAt(e - 1) == '0') e--;
            if (s.charAt(e - 1) == '.') e--;
            s = s.substring(0, e);
        }
        return "-0".equals(s) ? "0" : s;
    }

    /** ASCII ise (metin), değilse UTF-16BE onaltılık <FEFF...>. */
    static String pdfString(String s) {
        boolean ascii = true;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 32 || c > 126) {
                ascii = false;
                break;
            }
        }
        if (ascii) {
            return "(" + s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)") + ")";
        }
        StringBuilder b = new StringBuilder("<FEFF");
        for (int i = 0; i < s.length(); i++) b.append(String.format("%04X", (int) s.charAt(i)));
        return b.append('>').toString();
    }
}
