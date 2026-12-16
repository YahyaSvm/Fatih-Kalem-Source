package tr.yhysvm.fatihkalem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** PDF yapısı: xref konumları nesnelere denk gelir, sayfa sayısı doğru. */
public class PdfWriterTest {
    @Test
    public void structure() throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        PdfWriter w = new PdfWriter(bos, "Fatih Kalem dersi");
        byte[] fakeJpeg = {(byte) 0xFF, (byte) 0xD8, 1, 2, 3, (byte) 0xFF, (byte) 0xD9};
        w.addJpegPage(fakeJpeg, 1920, 1080, 1920, 1080);
        w.addJpegPage(fakeJpeg, 1920, 1080, 1920.5f, 1080);
        assertEquals(2, w.pageCount());
        w.close();
        String pdf = new String(bos.toByteArray(), "ISO-8859-1");
        assertTrue(pdf.startsWith("%PDF-1.4\n"));
        assertTrue(pdf.endsWith("%%EOF\n"));
        assertTrue(pdf.contains("/Type /Pages /Kids [4 0 R 7 0 R] /Count 2"));
        assertTrue(pdf.contains("/MediaBox [0 0 1920 1080]"));
        assertTrue(pdf.contains("/MediaBox [0 0 1920.5 1080]"));
        assertTrue(pdf.contains("/Filter /DCTDecode /Length 7"));
        int sx = pdf.lastIndexOf("startxref\n") + 10;
        int xref = Integer.parseInt(pdf.substring(sx, pdf.indexOf('\n', sx)));
        assertTrue(pdf.startsWith("xref\n0 10\n", xref));
        Matcher m = Pattern.compile("(\\d{10}) 00000 n \n").matcher(pdf.substring(xref));
        int obj = 1;
        while (m.find()) {
            int off = Integer.parseInt(m.group(1));
            assertTrue("nesne " + obj, pdf.startsWith(obj + " 0 obj\n", off));
            obj++;
        }
        assertEquals(10, obj);
    }

    @Test
    public void helpers() {
        assertEquals("12", PdfWriter.num(12f));
        assertEquals("0.5", PdfWriter.num(0.5f));
        assertEquals("(a\\(b\\))", PdfWriter.pdfString("a(b)"));
        assertEquals("<FEFF00C7>", PdfWriter.pdfString("Ç"));
    }
}
