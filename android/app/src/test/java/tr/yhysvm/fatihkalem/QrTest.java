package tr.yhysvm.fatihkalem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.security.MessageDigest;

/** test_features.py QR testleri + Python qr.py çıktısıyla birebir karşılaştırma. */
public class QrTest {
    private static String sha(boolean[][] m) throws Exception {
        StringBuilder b = new StringBuilder();
        for (boolean[] row : m) {
            for (boolean v : row) b.append(v ? '1' : '0');
        }
        byte[] d = MessageDigest.getInstance("SHA-256").digest(b.toString().getBytes("UTF-8"));
        StringBuilder h = new StringBuilder();
        for (byte x : d) h.append(String.format("%02x", x & 0xFF));
        return h.toString();
    }

    private static String repeat(String s, int n) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) b.append(s);
        return b.toString();
    }

    @Test
    public void structure() {
        boolean[][] m = Qr.encode("http://192.168.1.20:8000/Ders.pdf");
        int n = m.length;
        assertEquals(0, (n - 17) % 4);
        int[][] corners = {{0, 0}, {0, n - 7}, {n - 7, 0}};
        for (int[] rc : corners) {
            int r0 = rc[0], c0 = rc[1];
            for (int i = 0; i < 7; i++) {
                assertTrue(m[r0][c0 + i]);
                assertTrue(m[r0 + 6][c0 + i]);
            }
            assertFalse(m[r0 + 1][c0 + 1]);
            assertTrue(m[r0 + 3][c0 + 3]);
        }
        for (int i = 8; i < n - 8; i++) assertEquals(i % 2 == 0, m[6][i]);
    }

    @Test
    public void tooLong() {
        try {
            Qr.encode(repeat("x", 400));
            fail();
        } catch (IllegalArgumentException e) {
            // beklenen
        }
    }

    /** Python qr.encode çıktısının SHA-256 özetleri (sürüm 1, 3, 7, 9, 10). */
    @Test
    public void matchesPython() throws Exception {
        String[] texts = {
                "abc",
                "http://192.168.1.20:8000/Ders.pdf",
                "http://192.168.100.200:54321/" + repeat("Ders%202026-12-16%20", 4) + ".pdf",
                repeat("ğüşİöç", 5) + repeat("x", 100),
                repeat("y", 213),
        };
        int[] sizes = {21, 29, 45, 53, 57};
        String[] hashes = {
                "9c98978a088141d5281b56c9878a39eeb0ef94a191a75521ad05a0ef65ffaac0",
                "6a13ad700c28a59a6038237d8a8da4e3a885ee31ff92fb9fd352a65a866e43ab",
                "da0246e521bbbdc1c45e14b94d36b373c4c4ee4267c4417202b4b334f3b564ec",
                "467f97262ad74543c251bff951ea1d9f0a2ec4cd9e835499b89f27a1eb7f3cad",
                "f07f0416270dd37315827d403714b1d41a1947a9269885f2f21ff44af8a0838c",
        };
        for (int i = 0; i < texts.length; i++) {
            boolean[][] m = Qr.encode(texts[i]);
            assertEquals(sizes[i], m.length);
            assertEquals(texts[i], hashes[i], sha(m));
        }
        assertEquals("c076becfe1d594c9934df4f50510032f15542ba112cd0eb5c0a310261986c44c",
                sha(Qr.encode("abc", 3)));
    }
}
