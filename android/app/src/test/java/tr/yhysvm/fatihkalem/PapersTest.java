package tr.yhysvm.fatihkalem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Arka plan sayfalarının damga mantığı (yalnızca programın ürettikleri yenilenir). */
public class PapersTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private final List<String> written = new ArrayList<String>();

    private final Papers.PageWriter fake = new Papers.PageWriter() {
        @Override
        public void write(File path, int index, int w, int h) throws IOException {
            FileOutputStream os = new FileOutputStream(path);
            os.write((w + "x" + h + " " + index).getBytes("UTF-8"));
            os.close();
            written.add(path.getName());
        }
    };

    private static String read(File f) throws IOException {
        return Settings.readText(f);
    }

    @Test
    public void stampLogic() throws Exception {
        File d = new File(tmp.getRoot(), Papers.PAPERS_DIRNAME);
        Papers.ensure(d, 1920, 1080, fake);
        assertEquals(12, written.size());
        @SuppressWarnings("unchecked")
        Map<String, Object> info = (Map<String, Object>) MiniJson.parse(read(new File(d, ".boyut")));
        assertEquals("1920x1080", info.get("size"));
        assertEquals(12, ((Map<?, ?>) info.get("files")).size());

        // aynı boyut: hiçbir şey yeniden çizilmez
        written.clear();
        Papers.ensure(d, 1920, 1080, fake);
        assertEquals(0, written.size());

        // kullanıcı bir sayfayı değiştirdi, biri silindi
        File user = new File(d, Papers.PAGE_NAMES[1]);
        FileOutputStream os = new FileOutputStream(user);
        os.write("kullanıcı".getBytes("UTF-8"));
        os.close();
        assertTrue(user.setLastModified(user.lastModified() - 60000));
        assertTrue(new File(d, Papers.PAGE_NAMES[2]).delete());

        // boyut değişti: kullanıcınınki korunur, diğerleri yenilenir
        written.clear();
        Papers.ensure(d, 1280, 800, fake);
        assertEquals(11, written.size());
        assertEquals("kullanıcı", read(user));
        assertEquals("1280x800 0", read(new File(d, Papers.PAGE_NAMES[0])));
        assertEquals("1280x800 2", read(new File(d, Papers.PAGE_NAMES[2])));
    }

    @Test
    public void oldStampFormatRegeneratesAll() throws Exception {
        File d = new File(tmp.getRoot(), "p");
        Papers.ensure(d, 100, 100, fake);
        FileOutputStream os = new FileOutputStream(new File(d, ".boyut"));
        os.write("100x100".getBytes("UTF-8"));
        os.close();
        written.clear();
        Papers.ensure(d, 100, 100, fake);      // eski biçim, aynı boyut
        assertEquals(0, written.size());
        Papers.ensure(d, 200, 100, fake);      // eski biçim, farklı boyut: hepsi
        assertEquals(12, written.size());
    }

    @Test
    public void failureKeepsOldStamp() throws Exception {
        File d = new File(tmp.getRoot(), "q");
        Papers.ensure(d, 10, 10, new Papers.PageWriter() {
            @Override
            public void write(File path, int index, int w, int h) throws IOException {
                throw new IOException("disk dolu");
            }
        });
        assertTrue(!new File(d, ".boyut").exists());
    }
}
