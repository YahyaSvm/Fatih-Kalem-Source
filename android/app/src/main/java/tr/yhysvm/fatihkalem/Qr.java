package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.Paint;

import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.List;

/**
 * Bağımlılıksız QR kod üretici (ISO/IEC 18004, model 2), qr.py.
 *
 * Bayt kipi, M hata düzeltme seviyesi, sürüm 1-10 (en çok 213 bayt). Ders
 * paylaşım bağlantısını QR olarak göstermek için.
 */
public final class Qr {
    private Qr() {
    }

    // Sürüm -> blok başına ECC, [(blok sayısı, blok başına veri)]
    private static final int[] M_ECC = {0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26};
    private static final int[][][] M_GROUPS = {
            null,
            {{1, 16}},
            {{1, 28}},
            {{1, 44}},
            {{2, 32}},
            {{2, 43}},
            {{4, 27}},
            {{4, 31}},
            {{2, 38}, {2, 39}},
            {{3, 36}, {2, 37}},
            {{4, 43}, {1, 44}},
    };
    private static final int[][] ALIGN = {
            null, {}, {6, 18}, {6, 22}, {6, 26}, {6, 30}, {6, 34},
            {6, 22, 38}, {6, 24, 42}, {6, 26, 46}, {6, 28, 50},
    };
    private static final int[] REMAINDER = {0, 0, 7, 7, 7, 7, 7, 0, 0, 0, 0};

    // -------------------------------------------------------- Reed-Solomon
    private static final int[] EXP = new int[512];
    private static final int[] LOG = new int[256];

    static {
        int x = 1;
        for (int i = 0; i < 255; i++) {
            EXP[i] = x;
            LOG[x] = i;
            x <<= 1;
            if ((x & 0x100) != 0) x ^= 0x11D;
        }
        for (int i = 255; i < 512; i++) EXP[i] = EXP[i - 255];
    }

    private static int gmul(int a, int b) {
        if (a == 0 || b == 0) return 0;
        return EXP[LOG[a] + LOG[b]];
    }

    private static int[] rsGenerator(int degree) {
        int[] g = {1};
        for (int i = 0; i < degree; i++) {
            int[] ng = new int[g.length + 1];
            for (int j = 0; j < g.length; j++) {
                ng[j] ^= g[j];
                ng[j + 1] ^= gmul(g[j], EXP[i]);
            }
            g = ng;
        }
        return g;
    }

    private static int[] rsRemainder(int[] data, int degree) {
        int[] gen = rsGenerator(degree);
        int[] res = new int[data.length + degree];
        System.arraycopy(data, 0, res, 0, data.length);
        for (int i = 0; i < data.length; i++) {
            int coef = res[i];
            if (coef != 0) {
                for (int j = 1; j < gen.length; j++) res[i + j] ^= gmul(gen[j], coef);
            }
        }
        int[] out = new int[degree];
        System.arraycopy(res, data.length, out, 0, degree);
        return out;
    }

    // ---------------------------------------------------------------- veri
    private static int capacity(int version) {
        int sum = 0;
        for (int[] g : M_GROUPS[version]) sum += g[0] * g[1];
        return sum;
    }

    private static int chooseVersion(int nbytes) {
        for (int v = 1; v <= 10; v++) {
            int countBits = v < 10 ? 8 : 16;
            int bits = 4 + countBits + 8 * nbytes;
            if ((bits + 7) / 8 <= capacity(v)) return v;
        }
        throw new IllegalArgumentException("QR için metin çok uzun (en çok ~210 bayt)");
    }

    private static final class Bits {
        final List<Integer> b = new ArrayList<Integer>();

        void put(int value, int n) {
            for (int i = n - 1; i >= 0; i--) b.add((value >> i) & 1);
        }
    }

    private static int[] codewords(byte[] data, int version) {
        int countBits = version < 10 ? 8 : 16;
        Bits bits = new Bits();
        bits.put(4, 4);
        bits.put(data.length, countBits);
        for (byte x : data) bits.put(x & 0xFF, 8);
        int cap = capacity(version);
        bits.put(0, Math.min(4, cap * 8 - bits.b.size()));
        while (bits.b.size() % 8 != 0) bits.b.add(0);
        List<Integer> cws = new ArrayList<Integer>();
        for (int i = 0; i < bits.b.size(); i += 8) {
            int v = 0;
            for (int k = 0; k < 8; k++) v = (v << 1) | bits.b.get(i + k);
            cws.add(v);
        }
        int pad = 0xEC;
        while (cws.size() < cap) {
            cws.add(pad);
            pad = pad == 0xEC ? 0x11 : 0xEC;
        }

        int ecc = M_ECC[version];
        List<int[]> blocks = new ArrayList<int[]>();
        List<int[]> eccs = new ArrayList<int[]>();
        int pos = 0;
        int maxLen = 0;
        for (int[] g : M_GROUPS[version]) {
            for (int k = 0; k < g[0]; k++) {
                int[] blk = new int[g[1]];
                for (int j = 0; j < g[1]; j++) blk[j] = cws.get(pos + j);
                pos += g[1];
                blocks.add(blk);
                eccs.add(rsRemainder(blk, ecc));
                maxLen = Math.max(maxLen, blk.length);
            }
        }
        List<Integer> out = new ArrayList<Integer>();
        for (int i = 0; i < maxLen; i++) {
            for (int[] b : blocks) {
                if (i < b.length) out.add(b[i]);
            }
        }
        for (int i = 0; i < ecc; i++) {
            for (int[] e : eccs) out.add(e[i]);
        }
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) r[i] = out.get(i);
        return r;
    }

    // -------------------------------------------------------------- matris
    private static final class Matrix {
        final int v;
        final int n;
        final boolean[][] m;
        final boolean[][] reserved;

        Matrix(int version) {
            v = version;
            n = 17 + 4 * version;
            m = new boolean[n][n];
            reserved = new boolean[n][n];
        }

        void set(int r, int c, boolean val) {
            m[r][c] = val;
            reserved[r][c] = true;
        }

        void finder(int r, int c) {
            for (int dr = -1; dr < 8; dr++) {
                for (int dc = -1; dc < 8; dc++) {
                    int rr = r + dr, cc = c + dc;
                    if (rr >= 0 && rr < n && cc >= 0 && cc < n) {
                        boolean inside = dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6;
                        boolean on = inside && (dr == 0 || dr == 6 || dc == 0 || dc == 6
                                || (dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4));
                        set(rr, cc, on);
                    }
                }
            }
        }

        void functionPatterns() {
            finder(0, 0);
            finder(0, n - 7);
            finder(n - 7, 0);
            for (int i = 8; i < n - 8; i++) {
                set(6, i, i % 2 == 0);
                set(i, 6, i % 2 == 0);
            }
            int[] pos = ALIGN[v];
            int last = pos.length - 1;
            for (int i = 0; i < pos.length; i++) {
                for (int j = 0; j < pos.length; j++) {
                    // Yalnızca bulucu desenlerin olduğu üç köşe atlanır
                    if ((i == 0 && j == 0) || (i == 0 && j == last) || (i == last && j == 0)) continue;
                    int r = pos[i], c = pos[j];
                    for (int dr = -2; dr <= 2; dr++) {
                        for (int dc = -2; dc <= 2; dc++) {
                            set(r + dr, c + dc, Math.max(Math.abs(dr), Math.abs(dc)) != 1);
                        }
                    }
                }
            }
            // biçim bilgisi alanlarını ayır
            for (int i = 0; i < 9; i++) {
                if (!reserved[8][i]) set(8, i, false);
                if (!reserved[i][8]) set(i, 8, false);
            }
            for (int i = 0; i < 8; i++) {
                set(8, n - 1 - i, false);
                set(n - 1 - i, 8, false);
            }
            set(n - 8, 8, true);          // karanlık modül
            if (v >= 7) {
                int bits = versionBits(v);
                for (int i = 0; i < 18; i++) {
                    boolean b = ((bits >> i) & 1) != 0;
                    int a = n - 11 + i % 3, c = i / 3;
                    set(a, c, b);
                    set(c, a, b);
                }
            }
        }

        void placeData(int[] cws) {
            int total = cws.length * 8 + REMAINDER[v];
            int[] bits = new int[total];
            int k = 0;
            for (int cw : cws) {
                for (int i = 7; i >= 0; i--) bits[k++] = (cw >> i) & 1;
            }
            int i = 0;
            boolean upward = true;
            int col = n - 1;
            while (col > 0) {
                if (col == 6) col--;
                for (int s = 0; s < n; s++) {
                    int r = upward ? n - 1 - s : s;
                    for (int c = col; c >= col - 1; c--) {
                        if (!reserved[r][c]) {
                            m[r][c] = i < bits.length && bits[i] != 0;
                            i++;
                        }
                    }
                }
                upward = !upward;
                col -= 2;
            }
        }
    }

    private static int versionBits(int version) {
        int rem = version;
        for (int k = 0; k < 12; k++) rem = (rem << 1) ^ ((rem >> 11) * 0x1F25);
        return (version << 12) | rem;
    }

    private static int formatBits(int mask) {
        int data = mask;                  // M seviyesi = 00
        int rem = data;
        for (int k = 0; k < 10; k++) rem = (rem << 1) ^ ((rem >> 9) * 0x537);
        return ((data << 10) | rem) ^ 0x5412;
    }

    private static boolean mask(int mask, int r, int c) {
        switch (mask) {
            case 0: return (r + c) % 2 == 0;
            case 1: return r % 2 == 0;
            case 2: return c % 3 == 0;
            case 3: return (r + c) % 3 == 0;
            case 4: return (r / 2 + c / 3) % 2 == 0;
            case 5: return (r * c) % 2 + (r * c) % 3 == 0;
            case 6: return ((r * c) % 2 + (r * c) % 3) % 2 == 0;
            default: return ((r + c) % 2 + (r * c) % 3) % 2 == 0;
        }
    }

    private static boolean[][] apply(Matrix base, int maskNo) {
        int n = base.n;
        boolean[][] m = new boolean[n][];
        for (int r = 0; r < n; r++) m[r] = base.m[r].clone();
        for (int r = 0; r < n; r++) {
            for (int c = 0; c < n; c++) {
                if (!base.reserved[r][c] && mask(maskNo, r, c)) m[r][c] = !m[r][c];
            }
        }
        int bits = formatBits(maskNo);
        for (int i = 0; i < 15; i++) {
            boolean b = ((bits >> i) & 1) != 0;
            // sol üst
            if (i < 6) m[i][8] = b;
            else if (i < 8) m[i + 1][8] = b;
            else m[8][i >= 9 ? 14 - i : 7] = b;
            // sağ üst / sol alt
            if (i < 8) m[8][n - 1 - i] = b;
            else m[n - 15 + i][8] = b;
        }
        m[n - 8][8] = true;
        return m;
    }

    private static int countPattern(boolean[] line, int[] pat) {
        int count = 0;
        for (int s = 0; s + pat.length <= line.length; s++) {
            boolean ok = true;
            for (int k = 0; k < pat.length; k++) {
                if (line[s + k] != (pat[k] == 1)) {
                    ok = false;
                    break;
                }
            }
            if (ok) count++;
        }
        return count;
    }

    private static final int[] PAT1 = {1, 0, 1, 1, 1, 0, 1, 0, 0, 0, 0};
    private static final int[] PAT2 = {0, 0, 0, 0, 1, 0, 1, 1, 1, 0, 1};

    static int penalty(boolean[][] m) {
        int n = m.length;
        int score = 0;
        for (int dir = 0; dir < 2; dir++) {
            for (int a = 0; a < n; a++) {
                boolean[] line = new boolean[n];
                for (int b = 0; b < n; b++) line[b] = dir == 0 ? m[a][b] : m[b][a];
                int run = 0;
                Boolean prev = null;
                for (boolean v : line) {
                    if (prev != null && v == prev) {
                        run++;
                    } else {
                        if (run >= 5) score += run - 2;
                        run = 1;
                        prev = v;
                    }
                }
                if (run >= 5) score += run - 2;
                score += 40 * (countPattern(line, PAT1) + countPattern(line, PAT2));
            }
        }
        for (int r = 0; r < n - 1; r++) {
            for (int c = 0; c < n - 1; c++) {
                boolean v = m[r][c];
                if (v == m[r][c + 1] && v == m[r + 1][c] && v == m[r + 1][c + 1]) score += 3;
            }
        }
        int dark = 0;
        for (boolean[] row : m) {
            for (boolean v : row) {
                if (v) dark++;
            }
        }
        int k = Math.abs(dark * 20 - n * n * 10) / (n * n);
        score += k * 10;
        return score;
    }

    /** Metni QR matrisine çevirir: [satır][sütun], true = siyah. */
    public static boolean[][] encode(String text) {
        return encode(text, -1);
    }

    /** mask &lt; 0 ise en düşük cezalı maske seçilir. Çok uzunsa IllegalArgumentException. */
    public static boolean[][] encode(String text, int mask) {
        byte[] data;
        try {
            data = text.getBytes("UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
        int version = chooseVersion(data.length);
        Matrix base = new Matrix(version);
        base.functionPatterns();
        base.placeData(codewords(data, version));
        boolean[][] best = null;
        int bestP = 0;
        int from = mask < 0 ? 0 : mask, to = mask < 0 ? 7 : mask;
        for (int k = from; k <= to; k++) {
            boolean[][] m = apply(base, k);
            int p = penalty(m);
            if (best == null || p < bestP) {
                best = m;
                bestP = p;
            }
        }
        return best;
    }

    /** QR'ı (sessiz bölge dahil) kare alana çizer. */
    public static void draw(Canvas c, boolean[][] matrix, float x, float y, float size) {
        int n = matrix.length;
        int quiet = 4;
        float cell = size / (float) (n + 2 * quiet);
        Paint p = new Paint();
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        c.drawRect(x, y, x + size, y + size, p);
        p.setColor(0xFF000000);
        for (int r = 0; r < n; r++) {
            for (int col = 0; col < n; col++) {
                if (matrix[r][col]) {
                    float l = x + (col + quiet) * cell, t = y + (r + quiet) * cell;
                    c.drawRect(l, t, l + cell + 0.3f, t + cell + 0.3f, p);
                }
            }
        }
    }
}
