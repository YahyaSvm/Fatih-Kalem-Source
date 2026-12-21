package tr.yhysvm.fatihkalem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** test_core.py / test_features.py ayar testleri. */
public class SettingsTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static void writeText(File f, String s) throws IOException {
        FileOutputStream os = new FileOutputStream(f);
        os.write(s.getBytes("UTF-8"));
        os.close();
    }

    @Test
    public void roundtripAndValidation() throws IOException {
        File path = new File(tmp.getRoot(), "ayarlar.json");
        Settings s = new Settings(path, null);
        assertEquals(1, s.getInt("PenStyle"));
        assertEquals(2, s.getInt("ColorNo"));
        assertEquals(3, s.getInt("InkSize"));
        s.set("Favourites", Arrays.asList("MarkerRed", "Undo"));
        s.set("InkSize", 6);
        assertTrue(s.save());
        Settings s2 = new Settings(path, null);
        assertEquals(Arrays.asList("MarkerRed", "Undo"), s2.getList("Favourites"));
        assertEquals(6, s2.getInt("InkSize"));
        writeText(path, "{\"InkSize\": 99, \"PenStyle\": \"bozuk\"}");
        Settings s3 = new Settings(path, null);
        assertEquals(3, s3.getInt("InkSize"));
        assertEquals(1, s3.getInt("PenStyle"));
    }

    @Test
    public void survivesCorruptFile() throws IOException {
        File path = new File(tmp.getRoot(), "ayarlar.json");
        writeText(path, "{ bozuk json");
        assertEquals(2, new Settings(path, null).getInt("ColorNo"));
    }

    @Test
    public void typesAndRanges() throws IOException {
        File path = new File(tmp.getRoot(), "ayarlar.json");
        writeText(path, "{\"MenuScale\": 5, \"LastUpdateCheck\": 12, \"Left\": 1.5, \"AutoStart\": 1,"
                + " \"Language\": \"de\", \"SubmenuSide\": \"left\", \"ColorNo\": 0,"
                + " \"RecentColors\": [\"#FF0000\", 5, \"kırmızı\", \"#00FF00\"], \"Bilinmeyen\": 1}");
        Settings s = new Settings(path, null);
        assertEquals(3.0, s.getDouble("MenuSize"), 0);    // eski ad taşınır, sınırlanır
        assertEquals(12.0, (Double) s.get("LastUpdateCheck"), 0);
        assertEquals(0, s.getInt("Left"));                // ondalık int alana girmez
        assertFalse(s.getBool("AutoStart"));              // 1 bool değildir
        assertEquals("auto", s.getString("Language"));
        assertEquals("left", s.getString("SubmenuSide"));
        assertEquals(2, s.getInt("ColorNo"));
        assertEquals(Arrays.asList("#FF0000", "#00FF00"), s.getList("RecentColors"));
        assertEquals(null, s.get("Bilinmeyen"));
    }

    @Test
    public void colorHex() {
        assertEquals("#00009D", Config.rgbToHex(Config.hexToRgb("#FF00009D")));   // orijinal #AARRGGBB
        assertEquals("#123456", Config.rgbToHex(Config.hexToRgb("#123456")));
        assertEquals(0xFF00009D, Config.hexToRgb("bozuk"));
        assertEquals(0xFF00009D, Config.hexToRgb(""));
    }

    @Test
    public void systemDefaultsAndUserOverride() throws IOException {
        File sys = new File(tmp.getRoot(), "sistem.json");
        writeText(sys, "{\"InkSize\": 5, \"MenuScale\": 1.5, \"Language\": \"en\"}");
        File user = new File(tmp.getRoot(), "kullanici.json");
        writeText(user, "{\"InkSize\": 2}");
        Settings s = new Settings(user, sys);
        assertEquals(2, s.getInt("InkSize"));
        assertEquals(1.5, s.getDouble("MenuSize"), 0);
        assertEquals("en", s.getString("Language"));
    }

    @Test
    public void exportImport() throws IOException {
        Settings s = new Settings(new File(tmp.getRoot(), "a.json"), null);
        s.set("Favourites", Arrays.asList("Tool:ruler"));
        File out = new File(tmp.getRoot(), "disari.json");
        s.exportTo(out);
        Settings s2 = new Settings(new File(tmp.getRoot(), "b.json"), null);
        s2.importFrom(out);
        assertEquals(Arrays.asList("Tool:ruler"), s2.getList("Favourites"));
        assertTrue(new File(tmp.getRoot(), "b.json").exists());
        File bad = new File(tmp.getRoot(), "bozuk.json");
        writeText(bad, "[]");
        try {
            s2.importFrom(bad);
            fail();
        } catch (IllegalArgumentException e) {
            // beklenen
        }
    }

    @Test
    public void recentColorsLimit() {
        Settings s = new Settings(new File(tmp.getRoot(), "a.json"), null);
        for (int i = 0; i < 10; i++) s.addRecentColor(Config.rgb(i / 10.0, 0, 0));
        List<String> l = s.getList("RecentColors");
        assertEquals(5, l.size());
        assertEquals("#E60000", l.get(0));
    }

    @Test
    public void menuSizeAutoAndMigration() throws IOException {
        assertEquals(1.0, Config.autoMenuSize(1080, 0), 0);
        assertEquals(1.5, Config.autoMenuSize(1440, 0), 0);
        assertEquals(2.0, Config.autoMenuSize(2160, 0), 0);
        assertEquals(1.5, Config.autoMenuSize(1080, 1650), 0);   // 75 inç tahta
        assertEquals(1.0, Config.autoMenuSize(1080, 9999), 0);   // bozuk değer
        File path = new File(tmp.getRoot(), "eski.json");
        writeText(path, "{\"MenuScale\": 1.0}");
        assertEquals(0.0, new Settings(path, null).getDouble("MenuSize"), 0);
        writeText(path, "{\"MenuScale\": 2.0}");
        assertEquals(2.0, new Settings(path, null).getDouble("MenuSize"), 0);
    }

    @Test
    public void savedFileIsPythonCompatibleJson() throws IOException {
        File path = new File(tmp.getRoot(), "ayarlar.json");
        Settings s = new Settings(path, null);
        s.set("StudentList", "Ali \"Veli\"\nAyşe");
        assertTrue(s.save());
        @SuppressWarnings("unchecked")
        Map<String, Object> m = (Map<String, Object>) MiniJson.parse(Settings.readText(path));
        assertEquals("Ali \"Veli\"\nAyşe", m.get("StudentList"));
        assertEquals(0.0, m.get("MenuSize"));
        assertEquals(1L, m.get("PenStyle"));
        assertEquals(Config.DEFAULTS.size(), m.size());
        // geçici dosya kalmamalı
        assertEquals(1, tmp.getRoot().listFiles().length);
    }
}
