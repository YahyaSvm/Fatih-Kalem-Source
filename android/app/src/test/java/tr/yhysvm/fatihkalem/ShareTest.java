package tr.yhysvm.fatihkalem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;

/** Paylaşım sunucusu: doğru dosyayı verir, başka yollara 404. */
public class ShareTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static String get(int port, String path) throws Exception {
        Socket s = new Socket("127.0.0.1", port);
        try {
            s.setSoTimeout(5000);
            OutputStream out = s.getOutputStream();
            out.write(("GET " + path + " HTTP/1.1\r\nHost: x\r\n\r\n").getBytes("ISO-8859-1"));
            out.flush();
            InputStream in = s.getInputStream();
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            return new String(b.toByteArray(), "UTF-8");
        } finally {
            s.close();
        }
    }

    @Test
    public void servesFile() throws Exception {
        File f = new File(tmp.getRoot(), "Ders 2026-12-16 Çizim.pdf");
        FileOutputStream os = new FileOutputStream(f);
        os.write("%PDF-deneme".getBytes("UTF-8"));
        os.close();
        FileShare share = new FileShare(f);
        share.start(0);
        try {
            int port = share.port();
            assertTrue(port > 0);
            String r = get(port, "/" + Share.quote(f.getName()));
            assertTrue(r, r.startsWith("HTTP/1.0 200 OK\r\n"));
            assertTrue(r.contains("Content-Type: application/pdf\r\n"));
            assertTrue(r.contains("Content-Length: 11\r\n"));
            assertTrue(r.contains("filename*=UTF-8''Ders%202026-12-16%20%C3%87izim.pdf"));
            assertTrue(r.endsWith("\r\n\r\n%PDF-deneme"));
            assertTrue(get(port, "/").startsWith("HTTP/1.0 200 OK"));
            assertTrue(get(port, "/baska.pdf").startsWith("HTTP/1.0 404"));
            String url = share.url();
            if (url != null) assertTrue(url.endsWith(":" + port + "/Ders%202026-12-16%20%C3%87izim.pdf"));
        } finally {
            share.stop();
        }
        assertFalse(share.isRunning());
        assertEquals(null, share.url());
    }
}
