package tr.yhysvm.fatihkalem;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Sürüm karşılaştırma, çeviri, URL kodlama, JSON. */
public class UtilTest {
    @Test
    public void versionCompare() {
        assertTrue(Update.isNewer("v2.1.0", "2.0.0"));
        assertFalse(Update.isNewer("v2.0.0", "2.0.0"));
        assertTrue(Update.isNewer("2.10", "2.9.9"));
        assertArrayEquals(new int[]{3, 0, 0}, Update.parseVersion("v3"));
        assertArrayEquals(new int[]{2, 1, 0}, Update.parseVersion(" V2.1.0-beta "));
        assertEquals("https://api.github.com/repos/YahyaSvm/Fatih-Kalem-Source/releases/latest", Update.API);
    }

    @Test
    public void parseRelease() throws Exception {
        String[] r = Update.parseRelease("{\"tag_name\": \"v2.3.0\", \"html_url\": \"https://x/y\"}");
        assertEquals("v2.3.0", r[0]);
        assertEquals("https://x/y", r[1]);
        r = Update.parseRelease("{}");
        assertEquals("", r[0]);
        assertEquals(Update.GITHUB_URL + "/releases", r[1]);
    }

    @Test
    public void i18n() {
        I18n.setLanguage("en");
        assertEquals("Ruler", I18n.t("Cetvel"));
        assertEquals("Bilinmeyen metin", I18n.t("Bilinmeyen metin"));
        assertEquals("Page 2 / 5", I18n.f("Sayfa %d / %d", 2, 5));
        I18n.setLanguage("tr");
        assertEquals("Cetvel", I18n.t("Cetvel"));
        I18n.setLanguage("xx");
        assertEquals("tr", I18n.language());
    }

    @Test
    public void quoteUnquote() {
        assertEquals("Ders%202026-12-16.pdf", Share.quote("Ders 2026-12-16.pdf"));
        assertEquals("%C3%87izim.pdf", Share.quote("Çizim.pdf"));
        assertEquals("Çizim a+b.pdf", Share.unquote("%C3%87izim%20a+b.pdf"));
        assertEquals("%zz", Share.unquote("%zz"));
    }

    @Test
    public void json() {
        Object v = MiniJson.parse(" {\"a\": [1, 2.5, true, null, \"\\u00e7\\n\"], \"b\": {}} ");
        assertEquals("{\"a\": [1, 2.5, true, null, \"ç\\n\"], \"b\": {}}", MiniJson.write(v, -1));
        assertEquals("{\n  \"a\": [\n    1\n  ]\n}", MiniJson.write(MiniJson.parse("{\"a\":[1]}"), 2));
        String[] bad = {"", "{", "[1,]", "{\"a\" 1}", "tru", "\"x", "1 2"};
        for (String b : bad) {
            try {
                MiniJson.parse(b);
                throw new AssertionError(b);
            } catch (IllegalArgumentException e) {
                // beklenen
            }
        }
    }
}
