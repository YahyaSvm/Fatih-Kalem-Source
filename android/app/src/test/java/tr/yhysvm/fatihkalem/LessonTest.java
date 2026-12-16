package tr.yhysvm.fatihkalem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** linux/tests/test_features.py: ders dosyası ve otomatik kayıt. */
public class LessonTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Before
    public void setUp() throws IOException {
        Lesson.init(tmp.newFolder("data"), tmp.newFolder("disari"));
    }

    static Stroke strokeOf(float x0, float y0, float x1, float y1) {
        return CoreTest.lineStroke(x0, y0, x1, y1);
    }

    private static String readEntry(ZipFile z, String name) throws IOException {
        InputStream in = z.getInputStream(z.getEntry(name));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    @Test
    public void roundtripWithImage() throws Exception {
        File img = tmp.newFile("resim.png");
        FileOutputStream fo = new FileOutputStream(img);
        fo.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4});
        fo.close();
        Book b = new Book();
        Scene sc = new Scene(
                Collections.singletonList(strokeOf(10, 10, 100, 40)),
                Collections.singletonList(img.getPath()),
                Collections.singletonList(new LibraryItem(img.getPath(), 1, 2, 30, 40, 15)),
                new float[]{1, 2, 3, 4},
                Collections.singletonList(new TextItem("Merhaba ÇĞİÖŞÜ", 5, 6, 30,
                        Styles.rgb(1, 0, 0))),
                Collections.singletonList(new FillItem(Arrays.asList(new Pt(0, 0), new Pt(20, 0),
                        new Pt(20, 20)), Styles.rgb(0, 1, 0))));
        b.current().commit(sc);
        b.newPage();
        File path = Lesson.saveLesson(new File(tmp.getRoot(), "ders"), b, 800, 600);
        assertTrue(path.getName().endsWith(".fkalem"));
        ZipFile z = new ZipFile(path);
        List<String> names = new ArrayList<String>();
        for (ZipEntry e : Collections.list(z.entries())) names.add(e.getName());
        Map<?, ?> data = (Map<?, ?>) MiniJson.parse(readEntry(z, "ders.json"));
        z.close();
        assertTrue(names.contains("ders.json"));
        int images = 0;
        for (String n : names) if (n.startsWith("gorseller/")) images++;
        assertEquals(1, images);      // aynı görsel bir kez yazılır
        assertEquals(2, ((List<?>) data.get("pages")).size());
        assertEquals(1L, data.get("format"));

        Lesson.Loaded l = Lesson.loadLesson(path);
        assertEquals(800, l.width);
        assertEquals(600, l.height);
        assertEquals(2, l.book.size());
        assertEquals(1, l.book.index);
        Scene s2 = l.book.pages.get(0).scene;
        assertEquals("Merhaba ÇĞİÖŞÜ", s2.texts.get(0).text);
        assertEquals(Styles.rgb(1, 0, 0), s2.texts.get(0).color);
        assertEquals(1, s2.strokes.size());
        assertEquals(sc.strokes.get(0).points.size(), s2.strokes.get(0).points.size());
        assertEquals(Styles.rgb(0, 0, 1), s2.strokes.get(0).color);
        assertEquals(1, s2.fills.size());
        assertEquals(Styles.rgb(0, 1, 0), s2.fills.get(0).color);
        assertEquals(0.45f, s2.fills.get(0).alpha, 1e-6);
        assertTrue(Arrays.equals(new float[]{1, 2, 3, 4}, s2.curtain()));
        assertTrue(new File(s2.backgrounds.get(0)).exists());
        assertEquals(15f, s2.library.get(0).angle, 0f);
        assertEquals(s2.backgrounds.get(0), s2.library.get(0).path);
        assertTrue(l.book.pages.get(1).scene.isEmpty());
    }

    private File write(String json, String... images) throws IOException {
        File path = new File(tmp.getRoot(), "bozuk.fkalem");
        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(path));
        z.putNextEntry(new ZipEntry("ders.json"));
        z.write(json.getBytes("UTF-8"));
        z.closeEntry();
        for (String name : images) {
            z.putNextEntry(new ZipEntry(name));
            z.write(new byte[]{1, 2, 3});
            z.closeEntry();
        }
        z.close();
        return path;
    }

    /** Pardus sürümünün yazdığı biçimdeki dosya açılır. */
    @Test
    public void opensPythonWrittenLesson() throws Exception {
        String json = "{\"format\": 1, \"program\": \"Fatih Kalem\", \"width\": 1366, "
                + "\"height\": 768, \"current\": 0, \"pages\": [{\"strokes\": [{\"p\": "
                + "[[1.0, 2.0, 0.5], [3.5, 4.0, 0.62]], \"c\": [0.0, 0.0, 0.6157], \"w\": 3, "
                + "\"h\": 3, \"t\": \"ellipse\", \"r\": 0, \"hl\": false}], \"texts\": [{\"text\": "
                + "\"Ş\", \"x\": 5, \"y\": 6.5, \"size\": 30, \"color\": [1, 0, 0]}], \"fills\": [], "
                + "\"backgrounds\": [\"gorseller/abc.png\", null], \"library\": [{\"path\": "
                + "\"gorseller/abc.png\", \"x\": 1, \"y\": 2, \"w\": 30, \"h\": 40, \"a\": 15}], "
                + "\"curtain\": null}]}";
        Lesson.Loaded l = Lesson.loadLesson(write(json, "gorseller/abc.png"));
        assertEquals(1366, l.width);
        Scene s = l.book.current().scene;
        Stroke st = s.strokes.get(0);
        assertEquals(0xFF00009D, st.color);
        assertEquals(0.62f, st.points.get(1).p, 1e-6);
        assertEquals(Ink.TIP_ELLIPSE, st.tip);
        assertEquals(1, s.backgrounds.size());
        assertTrue(s.backgrounds.get(0).endsWith(".png"));
        assertFalse(s.backgrounds.get(0).contains("abc"));   // ad içerikten türetilir
        assertNull(s.curtain());
        assertEquals(6.5f, s.texts.get(0).y, 0f);
    }

    @Test
    public void rejectsBadData() throws Exception {
        // boş çizgi ve boş dolgu sessizce atlanır
        Lesson.Loaded l = Lesson.loadLesson(write("{\"format\": 1, \"pages\": [{\"strokes\": "
                + "[{\"p\": [], \"c\": [0, 0, 0], \"w\": 2, \"h\": 2}], \"fills\": [{\"points\": [], "
                + "\"color\": [0, 0, 0]}], \"library\": []}]}"));
        assertTrue(l.book.pages.get(0).scene.isEmpty());
        // boyutlar sınırlanır
        l = Lesson.loadLesson(write("{\"pages\": [{\"strokes\": [{\"p\": [[1e9, -1e9, 7]], "
                + "\"c\": [2, -1, 0.5], \"w\": 9999}]}], \"current\": 50}"));
        Stroke st = l.book.current().scene.strokes.get(0);
        assertEquals(1e6f, st.points.get(0).x, 0f);
        assertEquals(-1e6f, st.points.get(0).y, 0f);
        assertEquals(1f, st.points.get(0).p, 0f);
        assertEquals(500f, st.width, 0f);
        assertEquals(500f, st.height, 0f);
        assertEquals(Styles.rgb(1, 0, 0.5), st.color);
        assertEquals(0, l.book.index);
        // bozuk renk / nokta açılışta temiz hata verir
        String[] bad = {
                "{\"strokes\": [{\"p\": [[1, 2, 0.5]], \"c\": [0, 0]}]}",
                "{\"strokes\": [{\"p\": [[1]], \"c\": [0, 0, 0]}]}",
                "{\"strokes\": \"x\"}",
                "{\"strokes\": [{\"p\": [[true, 2]], \"c\": [0, 0, 0]}]}",
                "{\"curtain\": [1, 2, 3]}",
                "{\"texts\": [{\"text\": \"a\", \"x\": \"b\", \"y\": 0, \"color\": [0, 0, 0]}]}",
                "5",
        };
        for (String page : bad) {
            try {
                Lesson.loadLesson(write("{\"format\": 1, \"pages\": [" + page + "]}"));
                fail("hata bekleniyordu: " + page);
            } catch (LessonError expected) {
                // beklenen
            }
        }
        String[] badFiles = {"{\"format\": 1, \"pages\": \"sayfa\"}", "[1]", "{bozuk", ""};
        for (String json : badFiles) {
            try {
                Lesson.loadLesson(write(json));
                fail("hata bekleniyordu: " + json);
            } catch (LessonError expected) {
                // beklenen
            }
        }
        // zip olmayan dosya
        File notZip = tmp.newFile("zip-degil.fkalem");
        FileOutputStream fo = new FileOutputStream(notZip);
        fo.write("merhaba".getBytes("UTF-8"));
        fo.close();
        try {
            Lesson.loadLesson(notZip);
            fail("hata bekleniyordu");
        } catch (LessonError expected) {
            // beklenen
        }
    }

    @Test
    public void autosaveKeepsLatest() throws Exception {
        Book b = new Book();
        assertNull(Lesson.autosave(b, 10, 10));      // boş ders kaydedilmez
        b.current().commit(b.current().scene.withStrokes(
                Collections.singletonList(strokeOf(0, 0, 5, 5))));
        Lesson.Saved s1 = Lesson.autosave(b, 10, 10);
        assertNotNull(s1);
        assertTrue(s1.path.exists());
        assertTrue(s1.name.startsWith("Otomatik ") && s1.name.endsWith(".fkalem"));
        // aynı ders aynı dosyaya yazılır
        Lesson.Saved s2 = Lesson.autosave(b, 10, 10, 30, s1.name);
        assertEquals(s1.path, s2.path);
        assertEquals(s1.name, s2.name);
        // yeni ders (aynı dakikada bile) eskisinin üzerine yazmaz
        Book b2 = new Book();
        b2.current().commit(b2.current().scene.withStrokes(
                Collections.singletonList(strokeOf(1, 1, 9, 9))));
        Lesson.Saved s3 = Lesson.autosave(b2, 10, 10);
        assertNotEquals(s1.name, s3.name);
        assertTrue(s1.path.exists() && s3.path.exists());
    }

    @Test
    public void autosavePrunesOldest() throws Exception {
        Book b = new Book();
        b.current().commit(b.current().scene.withStrokes(
                Collections.singletonList(strokeOf(0, 0, 5, 5))));
        File d = Lesson.autosaveDir();
        for (int i = 0; i < 3; i++) {
            File old = new File(d, "eski" + i + ".fkalem");
            assertTrue(old.createNewFile());
            assertTrue(old.setLastModified(1000000000000L + i * 1000L));
        }
        Lesson.Saved s = Lesson.autosave(b, 10, 10, 2, null);
        assertFalse(new File(d, "eski0.fkalem").exists());
        assertFalse(new File(d, "eski1.fkalem").exists());
        assertTrue(new File(d, "eski2.fkalem").exists());
        assertTrue(s.path.exists());
    }

    @Test
    public void pruneImageCacheRemovesOldFiles() throws Exception {
        File cache = Lesson.imagesCache();
        File old = new File(cache, "eski.png");
        File fresh = new File(cache, "yeni.png");
        assertTrue(old.createNewFile() && fresh.createNewFile());
        assertTrue(old.setLastModified(System.currentTimeMillis() - 200L * 86400000L));
        Lesson.pruneImageCache();
        assertFalse(old.exists());
        assertTrue(fresh.exists());
    }

    @Test
    public void defaultNameAndSplitExt() {
        assertTrue(Lesson.defaultName(".pdf").matches("Ders \\d{4}-\\d\\d-\\d\\d \\d\\d\\.\\d\\d\\.pdf"));
        assertEquals(".png", Lesson.splitExt("/a/b.c/resim.png"));
        assertEquals("", Lesson.splitExt("/a/b.c/resim"));
        assertEquals("", Lesson.splitExt("/a/.gizli"));
        assertEquals(".JPG", Lesson.splitExt("x.JPG"));
    }
}
