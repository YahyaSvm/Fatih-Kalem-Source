package tr.yhysvm.fatihkalem;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Kalem tipleri, renkler, kalınlıklar ve şekil geometrisi (styles.py).
 * Değerler orijinal programdaki ChangeColor / ChangeInkSize / ChangePenImage /
 * DrawArrow / DrawDashLine metotlarından birebir alınmıştır.
 * Renkler ARGB int'tir (opak).
 */
public final class Styles {
    private Styles() {}

    // PenStyleEnum
    public static final int MARKER = 0, STYLOGRAPH = 1, HIGHLIGHTER = 2;

    // DrawStateEnum
    public static final int PEN = 0, ERASER = 1, LINE = 3, DASHLINE = 4, ARROW = 5,
            RECTANGLE = 6, ELLIPSE = 7, TRIANGLE = 8, NOPEN = 9, CURTAIN = 10;
    public static final int[] SHAPES = {LINE, DASHLINE, ARROW, RECTANGLE, ELLIPSE, TRIANGLE};
    // 2.1 ile gelen araç kipleri
    public static final int SELECT = 11, TEXT = 12, LASER = 13, VANISH = 14, FILL = 15;
    public static final int[] TOOL_STATES = {SELECT, TEXT, LASER, VANISH, FILL};

    /** İndeks: kalem tipi (MARKER, STYLOGRAPH, HIGHLIGHTER). */
    public static final String[] STYLE_NAMES = {"Marker", "Stylograph", "Highlighter"};
    public static final String[] STYLE_TITLES = {"Keçeli Kalem", "Dolma Kalem", "Fosforlu Kalem"};

    // ColorNo: 1 kırmızı, 2 mavi, 3 yeşil, 4 turuncu/sarı, 5 siyah, 6 beyaz,
    // 7 renk kartelasından seçilen. İndeks 0 kullanılmaz.
    public static final String[] COLOR_NAMES = {null, "Red", "Blue", "Green", "Orange", "Black",
            "White", "Colorful"};
    public static final String[] COLOR_TITLES = {null, "Kırmızı", "Mavi", "Yeşil", "Turuncu",
            "Siyah", "Beyaz", "Özel"};

    public static boolean isShape(int state) {
        for (int s : SHAPES) if (s == state) return true;
        return false;
    }

    public static boolean isToolState(int state) {
        for (int s : TOOL_STATES) if (s == state) return true;
        return false;
    }

    // ------------------------------------------------------------- renkler --

    /** 0..1 kanallardan opak ARGB. */
    public static int rgb(double r, double g, double b) {
        return 0xFF000000 | (ch(r) << 16) | (ch(g) << 8) | ch(b);
    }

    /** 0..255 kanallardan opak ARGB. */
    public static int rgb255(int r, int g, int b) {
        return 0xFF000000 | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    private static int ch(double c) {
        long v = Math.round(c * 255.0);
        return (int) Math.max(0, Math.min(255, v));
    }

    public static double red(int color) {
        return ((color >> 16) & 0xFF) / 255.0;
    }

    public static double green(int color) {
        return ((color >> 8) & 0xFF) / 255.0;
    }

    public static double blue(int color) {
        return (color & 0xFF) / 255.0;
    }

    /** (r, g, b) 0..1 */
    public static double[] toRgb(int color) {
        return new double[]{red(color), green(color), blue(color)};
    }

    /** config.hex_to_rgb: "#RRGGBB" ya da orijinal "#AARRGGBB"; bozuksa varsayılan mavi. */
    public static int hexToRgb(String text) {
        int fallback = rgb(0.0, 0.0, 157 / 255.0);
        if (text == null) return fallback;
        int i = 0;
        while (i < text.length() && text.charAt(i) == '#') i++;
        String t = text.substring(i);
        if (t.length() == 8) t = t.substring(2);   // #AARRGGBB (orijinal biçim)
        if (t.length() < 6) return fallback;
        try {
            int r = Integer.parseInt(t.substring(0, 2), 16);
            int g = Integer.parseInt(t.substring(2, 4), 16);
            int b = Integer.parseInt(t.substring(4, 6), 16);
            if (t.charAt(0) == '-' || t.charAt(2) == '-' || t.charAt(4) == '-') return fallback;
            return rgb255(r, g, b);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public static String rgbToHex(int color) {
        return String.format(java.util.Locale.US, "#%02X%02X%02X", (color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF);
    }

    private static int[] row(int[]... c) {
        int[] out = new int[c.length + 1];
        for (int i = 0; i < c.length; i++) out[i + 1] = rgb255(c[i][0], c[i][1], c[i][2]);
        return out;
    }

    /** PALETTE[stil][renkNo 1..6] */
    public static final int[][] PALETTE = {
            row(new int[]{255, 0, 0}, new int[]{0, 0, 255}, new int[]{0, 110, 0},
                    new int[]{255, 115, 0}, new int[]{0, 0, 0}, new int[]{255, 255, 255}),
            row(new int[]{230, 27, 27}, new int[]{0, 0, 157}, new int[]{0, 110, 0},
                    new int[]{255, 152, 0}, new int[]{20, 20, 20}, new int[]{255, 255, 255}),
            row(new int[]{255, 0, 255}, new int[]{1, 255, 255}, new int[]{0, 255, 1},
                    new int[]{255, 255, 1}, new int[]{0, 0, 0}, new int[]{255, 255, 255}),
    };

    /** Renk körlüğüne uygun palet (Okabe-Ito); renk numaraları aynı kalır. */
    public static final int[][] PALETTE_CB = {
            row(new int[]{213, 94, 0}, new int[]{0, 114, 178}, new int[]{0, 158, 115},
                    new int[]{230, 159, 0}, new int[]{0, 0, 0}, new int[]{255, 255, 255}),
            row(new int[]{213, 94, 0}, new int[]{0, 114, 178}, new int[]{0, 158, 115},
                    new int[]{230, 159, 0}, new int[]{20, 20, 20}, new int[]{255, 255, 255}),
            row(new int[]{204, 121, 167}, new int[]{86, 180, 233}, new int[]{0, 158, 115},
                    new int[]{240, 228, 66}, new int[]{0, 0, 0}, new int[]{255, 255, 255}),
    };

    private static volatile boolean useCb = false;

    public static void setColorblind(boolean enabled) {
        useCb = enabled;
    }

    public static boolean isColorblind() {
        return useCb;
    }

    /** INK_SIZES[stil][boyut 1..6] = {genişlik, yükseklik} */
    public static final float[][][] INK_SIZES = {
            {null, {1, 1}, {2, 2}, {3, 3}, {5, 5}, {10, 10}, {22, 22}},
            {null, {0.75f, 2.25f}, {1.25f, 3.75f}, {1.75f, 6}, {2.25f, 9}, {5, 20}, {8, 35}},
            {null, {5, 10}, {8, 16}, {11, 22}, {14, 28}, {20, 40}, {30, 60}},
    };
    /** SHAPE_SIZES[boyut 1..6] */
    public static final int[] SHAPE_SIZES = {0, 1, 2, 3, 5, 10, 22};

    /** Renk kartelası (ColorSelector.png, 4 sütun x 6 satır), {r, g, b} 0..255. */
    public static final int[][][] CARTELA = {
            {{94, 124, 139}, {136, 196, 64}, {28, 230, 0}, {246, 64, 44}},
            {{157, 157, 157}, {204, 221, 30}, {70, 175, 74}, {235, 20, 96}},
            {{88, 89, 91}, {255, 236, 22}, {0, 150, 135}, {156, 26, 177}},
            {{122, 85, 71}, {255, 193, 0}, {0, 187, 213}, {96, 0, 128}},
            {{142, 86, 46}, {255, 152, 0}, {16, 147, 245}, {102, 51, 185}},
            {{255, 85, 5}, {230, 27, 27}, {0, 77, 230}, {61, 77, 183}},
    };

    public static int cartelaColor(int row, int col) {
        int[] c = CARTELA[row][col];
        return rgb255(c[0], c[1], c[2]);
    }

    /** Silgi boyutları (SubMenuEraser): ERASER_SIZES[1..4] = {genişlik, yükseklik} */
    public static final int[][] ERASER_SIZES = {null, {20, 32}, {50, 83}, {100, 160}, {180, 288}};
    public static final int[] GESTURE_ERASER = {62, 103};

    /** pen_attributes dönüşü: (genişlik, yükseklik, uç, döndürme, fosforlu). */
    public static final class PenAttrs {
        public final float width, height;
        public final String tip;
        public final float rotation;
        public final boolean highlighter;

        public PenAttrs(float width, float height, String tip, float rotation, boolean highlighter) {
            this.width = width;
            this.height = height;
            this.tip = tip;
            this.rotation = rotation;
            this.highlighter = highlighter;
        }
    }

    public static PenAttrs penAttributes(int style, int inkSize) {
        float[] wh = INK_SIZES[style][inkSize];
        if (style == HIGHLIGHTER) return new PenAttrs(wh[0], wh[1], Ink.TIP_RECT, 0f, true);
        if (style == STYLOGRAPH) return new PenAttrs(wh[0], wh[1], Ink.TIP_ELLIPSE, 45f, false);
        return new PenAttrs(wh[0], wh[1], Ink.TIP_ELLIPSE, 0f, false);
    }

    /** customRgb null olabilir. */
    public static int colorFor(int style, int colorNo, Integer customRgb) {
        if (colorNo == 7 && customRgb != null) return customRgb;
        int[][] pal = useCb ? PALETTE_CB : PALETTE;
        if (colorNo >= 1 && colorNo <= 6) return pal[style][colorNo];
        return pal[style][2];
    }

    public static String penImageName(int style, int colorNo) {
        return penImageName(style, colorNo, false);
    }

    /** Ana menüdeki kalem düğmesinin görseli (ChangePenImage). */
    public static String penImageName(int style, int colorNo, boolean nopen) {
        if (nopen) return STYLE_NAMES[style] + "NoPen";
        if (style == HIGHLIGHTER && colorNo == 4) return "HighlighterOrange";
        String c = colorNo >= 1 && colorNo <= 7 ? COLOR_NAMES[colorNo] : "Blue";
        return STYLE_NAMES[style] + c;
    }

    // ------------------------------------------------------------ şekiller --

    private static Stroke shapeStroke(List<Pt> points, int color, float size) {
        return shapeStroke(points, color, size, Ink.TIP_ELLIPSE);
    }

    private static Stroke shapeStroke(List<Pt> points, int color, float size, String tip) {
        List<Pt> pts = new ArrayList<Pt>(points.size());
        for (Pt p : points) pts.add(new Pt(p.x, p.y, 0.5f));
        return new Stroke(Ink.densify(pts), color, size, size, tip);
    }

    private static List<Stroke> one(Stroke s) {
        List<Stroke> out = new ArrayList<Stroke>(1);
        out.add(s);
        return out;
    }

    public static List<Stroke> line(Pt p0, Pt p1, int color, float size) {
        return one(shapeStroke(Arrays.asList(p0, p1), color, size));
    }

    /** DrawArrow: ok başı açısı ve uzunluğu kalınlığa göre değişir. */
    public static List<Stroke> arrow(Pt p0, Pt p1, int color, float size) {
        double ang, length;
        if (size == 1f) { ang = 25; length = 14; }
        else if (size == 2f) { ang = 23; length = 17; }
        else if (size == 3f) { ang = 24; length = 20; }
        else if (size == 5f) { ang = 25; length = 30; }
        else if (size == 10f) { ang = 30; length = 40; }
        else if (size == 22f) { ang = 35; length = 70; }
        else { ang = 25; length = 30; }
        double x0 = p0.x, y0 = p0.y, x1 = p1.x, y1 = p1.y;
        if (Math.hypot(x1 - x0, y1 - y0) < 1.0) return new ArrayList<Stroke>();   // sıfır uzunluklu ok çizilmez
        double theta = Math.atan2(y1 - y0, x1 - x0);
        List<Pt> pts = new ArrayList<Pt>();
        pts.add(p0);
        pts.add(p1);
        for (int sign = 1; sign >= -1; sign -= 2) {
            double a = theta + Math.PI - sign * Math.toRadians(ang);
            pts.add(new Pt(x1 + length * Math.cos(a), y1 + length * Math.sin(a)));
            pts.add(p1);
        }
        return one(shapeStroke(pts, color, size));
    }

    /** DrawDashLine: çizgi kalınlığına göre değişen uzunlukta parçalar. */
    public static List<Stroke> dashLine(Pt p0, Pt p1, int color, float size) {
        double dash;
        if (size == 1f) dash = 5;
        else if (size == 2f) dash = 10;
        else if (size == 3f) dash = 15;
        else if (size == 5f) dash = 20;
        else if (size == 10f) dash = 25;
        else if (size == 22f) dash = 35;
        else dash = 15;
        double x0 = p0.x, y0 = p0.y, x1 = p1.x, y1 = p1.y;
        double length = Math.hypot(x1 - x0, y1 - y0);
        List<Stroke> out = new ArrayList<Stroke>();
        if (length < 1) return out;
        double ux = (x1 - x0) / length, uy = (y1 - y0) / length;
        // Parça sayısı, çizgi bir parçayla başlayıp bir parçayla bitecek şekilde
        // seçilir; parça boyu buna göre hafifçe esnetilir.
        int n = Math.max(1, (int) pyRound((length + dash) / (2.0 * dash)));
        double seg = length / (2 * n - 1);
        for (int i = 0; i < n; i++) {
            double a = 2 * i * seg;
            double b = Math.min(length, a + seg);
            out.add(shapeStroke(Arrays.asList(new Pt(x0 + ux * a, y0 + uy * a),
                    new Pt(x0 + ux * b, y0 + uy * b)), color, size));
        }
        return out;
    }

    /** Python round(): yarımlar çifte yuvarlanır. */
    static double pyRound(double v) {
        return Math.rint(v);
    }

    public static List<Stroke> rectangle(Pt p0, Pt p1, int color, float size) {
        float x0 = p0.x, y0 = p0.y, x1 = p1.x, y1 = p1.y;
        List<Pt> pts = Arrays.asList(new Pt(x0, y0), new Pt(x1, y0), new Pt(x1, y1),
                new Pt(x0, y1), new Pt(x0, y0));
        return one(shapeStroke(pts, color, size, Ink.TIP_RECT));
    }

    public static List<Stroke> ellipse(Pt p0, Pt p1, int color, float size) {
        double cx = (p0.x + p1.x) / 2.0, cy = (p0.y + p1.y) / 2.0;
        double rx = Math.abs(p1.x - p0.x) / 2.0, ry = Math.abs(p1.y - p0.y) / 2.0;
        int n = Math.max(24, (int) ((rx + ry) / 2));
        List<Pt> pts = new ArrayList<Pt>(n + 1);
        for (int i = 0; i <= n; i++) {
            pts.add(new Pt(cx + rx * Math.cos(2 * Math.PI * i / n), cy + ry * Math.sin(2 * Math.PI * i / n)));
        }
        return one(shapeStroke(pts, color, size));
    }

    /** p2 null ise yalnızca ilk kenar. */
    public static List<Stroke> triangle(Pt p0, Pt p1, Pt p2, int color, float size) {
        if (p2 == null) return one(shapeStroke(Arrays.asList(p0, p1), color, size));
        return one(shapeStroke(Arrays.asList(p0, p1, p2, p0), color, size));
    }

    /** SHAPE_BUILDERS içinde mi (LINE, DASHLINE, ARROW, RECTANGLE, ELLIPSE). */
    public static boolean hasShapeBuilder(int state) {
        return state == LINE || state == DASHLINE || state == ARROW || state == RECTANGLE
                || state == ELLIPSE;
    }

    /** SHAPE_BUILDERS[state](p0, p1, color, size) */
    public static List<Stroke> buildShape(int state, Pt p0, Pt p1, int color, float size) {
        switch (state) {
            case LINE: return line(p0, p1, color, size);
            case DASHLINE: return dashLine(p0, p1, color, size);
            case ARROW: return arrow(p0, p1, color, size);
            case RECTANGLE: return rectangle(p0, p1, color, size);
            case ELLIPSE: return ellipse(p0, p1, color, size);
            default: throw new IllegalArgumentException("şekil yok: " + state);
        }
    }
}
