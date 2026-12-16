package tr.yhysvm.fatihkalem;

import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ana menü (araç çubuğu) ve alt menülerin yerleşimi, çizimi ve tıklama
 * bölgeleri (toolbar.py).
 *
 * Kalem, silgi ve şekiller menülerinin koordinatları ve görselleri ilk Fatih
 * Kalem'deki değerlerle birebir aynıdır. Tüm yerleşim "yerel" koordinatlarda
 * tanımlıdır; menü boyutu (MenuScale x ekran yoğunluğu) çizimi ve dokunma
 * bölgelerini birlikte ölçekler.
 */
public final class Toolbar {
    public static final int BORDER_X = 177, BORDER_Y = 10, BORDER_W = 46;
    public static final int BTN_X = 179;
    public static final int MINIMIZED_HEIGHT = 76;
    public static final int BYLINE_HEIGHT = 16;
    public static final String BYLINE_TEXT = "By YhySvm";
    public static final int ORANGE = Styles.rgb(0xF0 / 255.0, 0x5A / 255.0, 0x28 / 255.0);
    public static final int FRAME_BLUE = Styles.rgb(0x1E / 255.0, 0x90 / 255.0, 0xFF / 255.0);

    public static final int TOOLS_Y = 210;        // Araçlar düğmesi (şekillerin altında)
    public static final int FIRST_FAV_Y = 252;    // ilk sık kullanılan öğe

    public static final int SUBMENU_ROOM = 470;   // sağda bu kadar yer yoksa alt menü sola açılır

    /** SIZE_SELECTION[1..6] = {x, y} */
    public static final int[][] SIZE_SELECTION = {null, {16, 113}, {32, 112}, {50, 110},
            {70, 108}, {94, 106}, {121, 105}};

    // ------------------------------------------------- Araçlar alt menüsü düzeni
    public static final int TOOLS_COLS = 5;
    public static final int TOOLS_CELL_W = 64, TOOLS_CELL_H = 62;
    public static final int TOOLS_PAD = 12;
    public static final int TOOLS_ARROW = 12;
    public static final String[][] TOOLS_ROWS = {
            {"stroke:normal", "stroke:dash", "stroke:dot", "stroke:arrow", "recognize"},
            {"select", "text", "laser", "vanish", "fill"},
            {"ruler", "setsquare", "protractor", "compass", "spotlight"},
            {"magnifier", "timer", "lots", "screenshot", "clear"},
            {"png", "pdf", "save", "open", "share"},
            {"page:prev", "page:label", "page:next", "page:new", "page:delete"},
    };
    public static final int SWATCH_ROW_H = 44;
    public static final int TOOLS_W = TOOLS_PAD * 2 + TOOLS_COLS * TOOLS_CELL_W + TOOLS_ARROW;
    public static final int SWATCH_TOP = 22;      // 'Son renkler' başlığı için boşluk
    public static final int TOOLS_H = TOOLS_PAD * 2 + TOOLS_ROWS.length * TOOLS_CELL_H
            + SWATCH_TOP + 2 * SWATCH_ROW_H;

    public static final Map<String, String> TOOL_LABELS = new HashMap<String, String>();

    /** Alt menü adı -> (sağ x, sol x, y, genişlik, yükseklik) */
    public static final Map<String, int[]> SUBMENUS = new HashMap<String, int[]>();

    static {
        String[] l = {
                "stroke:normal", "Normal", "stroke:dash", "Kesikli", "stroke:dot", "Noktalı",
                "stroke:arrow", "Oklu", "recognize", "Tanıma", "select", "Seç", "text", "Metin",
                "laser", "Lazer", "vanish", "Kaybolan", "fill", "Dolgu", "ruler", "Cetvel",
                "setsquare", "Gönye", "protractor", "İletki", "compass", "Pergel",
                "spotlight", "Spot", "magnifier", "Büyüteç", "timer", "Sayaç", "lots", "Kura",
                "screenshot", "Ekran", "clear", "Temizle", "png", "PNG", "pdf", "PDF",
                "save", "Ders kaydet", "open", "Ders aç", "share", "Paylaş",
                "page:prev", "Önceki", "page:next", "Sonraki", "page:new", "Yeni sayfa",
                "page:delete", "Sayfa sil",
        };
        for (int i = 0; i < l.length; i += 2) TOOL_LABELS.put(l[i], l[i + 1]);
        SUBMENUS.put("pen", new int[]{223, 8, 34, 169, 147});
        SUBMENUS.put("eraser", new int[]{223, 8, 100, 169, 98});
        SUBMENUS.put("shape", new int[]{223, 8, 124, 169, 129});
        SUBMENUS.put("close", new int[]{223, 77, 222, 124, 78});
        SUBMENUS.put("color", new int[]{223, 15, 19, 165, 222});
        SUBMENUS.put("tools", new int[]{223, 8 - (TOOLS_W - 169), 20, TOOLS_W, TOOLS_H});
    }

    public static int expandedHeight(int nFavs) {
        // İlk Fatih Kalem: 223 + 42 * iFav; 2.1: + Araçlar düğmesi + imza satırı
        return 223 + 42 + 42 * nFavs + BYLINE_HEIGHT;
    }

    /** Alt menü eylemi: Python (tür, değer) çifti. val yoksa NONE. */
    public static final class Action {
        public static final int NONE = Integer.MIN_VALUE;
        public final String kind;
        public final int val;      // sayı ya da (kartela için) ARGB renk

        public Action(String kind, int val) {
            this.kind = kind;
            this.val = val;
        }

        public Action(String kind) {
            this(kind, NONE);
        }

        @Override
        public String toString() {
            return "(" + kind + ", " + (val == NONE ? "None" : String.valueOf(val)) + ")";
        }
    }

    /** Düğme / hücre: ad ve dikdörtgen. */
    public static final class Item {
        public final String name;
        public final float x, y, w, h;

        Item(String name, float x, float y, float w, float h) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }
    }

    /** hit_submenu sonucu: (alt menü adı, yerel x, y). */
    public static final class SubHit {
        public final String name;
        public final float x, y;

        SubHit(String name, float x, float y) {
            this.name = name;
            this.x = x;
            this.y = y;
        }
    }

    public final Kalem app;     // durum buradan okunur
    public float x = 28f;       // cnvMainMenu sol üst köşesi (pencereye göre)
    public float y = 24f;
    public String pressed = null;   // basılı tutulan öğe (görsel geri bildirim)

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Rect tb = new Rect();

    public Toolbar(Kalem app) {
        this.app = app;
        fill.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
    }

    // ------------------------------------------------------- dönüşümler --
    public float s() {
        return app.menuScale;
    }

    public float[] toWindow(float lx, float ly) {
        return new float[]{x + s() * lx, y + s() * ly};
    }

    public float[] toLocal(float px, float py) {
        return new float[]{(px - x) / s(), (py - y) / s()};
    }

    public float[] borderPos() {
        return toWindow(BORDER_X, BORDER_Y);
    }

    public void setBorderPos(float bx, float by) {
        x = bx - s() * BORDER_X;
        y = by - s() * BORDER_Y;
    }

    // ------------------------------------------------------------ ölçüler --
    public int nFavs() {
        return app.favourites.size();
    }

    public int localBorderHeight() {
        if (app.minimized) return MINIMIZED_HEIGHT;
        return expandedHeight(nFavs());
    }

    /** Pencere koordinatlarında kenarlık yüksekliği. */
    public float borderHeight() {
        return s() * localBorderHeight();
    }

    public float borderWidth() {
        return s() * BORDER_W;
    }

    public float[] borderRect() {
        float[] b = borderPos();
        return new float[]{b[0], b[1], borderWidth(), borderHeight()};
    }

    /** (x, y, w, h) yerel */
    public float[] localSubmenuOrigin(String name) {
        int[] sm = SUBMENUS.get(name);
        float yy = sm[2];
        float w = sm[3], h = sm[4];
        if ("close".equals(name)) yy += 42 * nFavs();
        float xx = app.submenuLeft ? sm[1] : sm[0];
        if ("tools".equals(name)) {
            // Alt menü ekrandan taşmasın
            float topLimit = -y / s();
            float bottomLimit = (app.H - y) / s() - h;
            yy = Math.min(Math.max(yy, topLimit), Math.max(topLimit, bottomLimit));
        }
        return new float[]{xx, yy, w, h};
    }

    public float[] submenuOrigin(String name) {
        float[] o = localSubmenuOrigin(name);
        float[] w = toWindow(o[0], o[1]);
        return new float[]{w[0], w[1], o[2] * s(), o[3] * s()};
    }

    /** İlk sürüm: cnvMainMenu.Margin.Left + 470 > Width ise sola aç. */
    public boolean chooseSide(float windowWidth, String submenu) {
        String side = app.submenuSide;
        if ("left".equals(side)) return true;
        if ("right".equals(side)) return false;
        if (submenu == null) submenu = app.shownSubmenu;
        int room = "tools".equals(submenu) ? BORDER_X + BORDER_W + TOOLS_W + 10 : SUBMENU_ROOM;
        return x + s() * room > windowWidth;
    }

    /** Görünen düğmeler (yerel koordinatlarda). */
    public List<Item> localItems() {
        List<Item> out = new ArrayList<Item>();
        out.add(new Item("titlebar", BTN_X, 12, 42, 30));
        out.add(new Item("handpen", BTN_X, 42, 42, 42));
        if (app.minimized) return out;
        int n = nFavs();
        out.add(new Item("pen", BTN_X, 84, 42, 42));
        out.add(new Item("eraser", BTN_X, 126, 42, 42));
        out.add(new Item("shape", BTN_X, 168, 42, 42));
        out.add(new Item("tools", BTN_X, TOOLS_Y, 42, 42));
        for (int i = 0; i < n; i++) out.add(new Item("fav:" + i, BTN_X, FIRST_FAV_Y + 42 * i, 42, 42));
        int sy = FIRST_FAV_Y + 42 * n;
        out.add(new Item("settings", BTN_X, sy, 21, 21));
        out.add(new Item("close", 200, sy, 21, 21));
        return out;
    }

    /** Pencere koordinatlarında düğmeler. */
    public List<Item> items() {
        float s = s();
        List<Item> out = new ArrayList<Item>();
        for (Item it : localItems()) {
            out.add(new Item(it.name, x + s * it.x, y + s * it.y, s * it.w, s * it.h));
        }
        return out;
    }

    /** Menünün (alt menü dahil) kapladığı alan: (x, y, w, h) listesi. */
    public List<float[]> bounds() {
        float[] b = borderRect();
        float m = 12 * s();
        List<float[]> rects = new ArrayList<float[]>();
        rects.add(new float[]{b[0] - m, b[1] - m, b[2] + 2 * m, b[3] + 2 * m});
        if (app.shownSubmenu != null) {
            float[] so = submenuOrigin(app.shownSubmenu);
            rects.add(new float[]{so[0] - 4, so[1] - 4, so[2] + 8, so[3] + 8});
        }
        return rects;
    }

    public void clamp(float width, float height) {
        float[] b = borderPos();
        float bw = borderWidth(), bh = borderHeight();
        float bx = Math.min(Math.max(b[0], 0), Math.max(0, width - bw));
        float by = Math.min(Math.max(b[1], 0), Math.max(0, height - bh));
        setBorderPos(bx, by);
    }

    // -------------------------------------------------------------- çizim --
    public void draw(Canvas c) {
        c.save();
        c.translate(x, y);
        c.scale(s(), s());
        drawLocal(c);
        c.restore();
    }

    private void setRgb(Paint p, int color) {
        p.setColor(color);
    }

    private void drawLocal(Canvas c) {
        float bx = BORDER_X, by = BORDER_Y, bw = BORDER_W, bh = localBorderHeight();

        // Gölge (DropShadowEffect: blur 10, opaklık 0.8)
        if (app.composited) {
            for (int i = 8; i >= 1; i--) {
                fill.setColor(Tools.argb(0.035 * (9 - i) / 2.0, 0, 0, 0));
                c.drawPath(rounded(bx - i, by - i, bw + 2 * i, bh + 2 * i, 2 + i), fill);
            }
        }
        fill.setColor(0xFFFFFFFF);
        c.drawRect(bx, by, bx + bw, by + bh, fill);
        line.setColor(ORANGE);
        line.setStrokeWidth(2);
        line.setPathEffect(null);
        c.drawRect(bx + 1, by + 1, bx + bw - 1, by + bh - 1, line);

        for (Item it : localItems()) {
            String name = it.name;
            float alpha = name.equals(pressed) ? 0.6f : 1f;
            if (name.equals("titlebar")) {
                Res.paint(c, "titlebar", it.x, it.y, alpha);
            } else if (name.equals("handpen")) {
                Res.paint(c, app.minimized ? "pen" : "hand", it.x, it.y, alpha);
            } else if (name.equals("pen")) {
                Res.paint(c, app.penButtonImage(), it.x, it.y, alpha);
            } else if (name.equals("eraser")) {
                Res.paint(c, "eraser", it.x, it.y, alpha);
            } else if (name.equals("shape")) {
                Res.paint(c, "shapes", it.x, it.y, alpha);
            } else if (name.equals("tools")) {
                Icons.drawButton(c, "toolbox", it.x, it.y, 42, alpha);
            } else if (name.startsWith("fav:")) {
                int idx = Integer.parseInt(name.substring(4));
                if (idx >= app.favourites.size()) continue;
                String tag = app.favourites.get(idx);
                if (tag.startsWith("Tool:")) {
                    Icons.drawButton(c, tag.substring(5), it.x, it.y, 42, alpha);
                } else {
                    Res.paint(c, app.favImage(tag), it.x, it.y, alpha);
                }
            } else if (name.equals("settings")) {
                Res.paint(c, "settings", it.x, it.y, alpha);
            } else if (name.equals("close")) {
                Res.paint(c, "close", it.x, it.y, alpha);
            }
        }

        if (!app.minimized) {
            String tick = app.tickTarget();
            float[] t = null;
            if ("pen".equals(tick)) t = new float[]{204, 113};
            else if ("eraser".equals(tick)) t = new float[]{204, 154};
            else if ("shape".equals(tick)) t = new float[]{204, 193.7f};
            else if ("tools".equals(tick)) t = new float[]{204, TOOLS_Y + 25.7f};
            if (t != null) Res.paint(c, "tick", t[0], t[1], 1f, 16, 20);
            drawByline(c, bx, by, bw, bh);
        }

        if (app.shownSubmenu != null) drawSubmenu(c, app.shownSubmenu);
    }

    /** cairo text_extents karşılığı: {x_bearing, y_bearing, width, height}. */
    private float[] extents(Paint p, String s) {
        p.getTextBounds(s, 0, s.length(), tb);
        float w = p.measureText(s);
        // genişlik: mürekkep kutusu (cairo width), ilerleme değil
        float inkW = tb.width() > 0 ? tb.width() : w;
        return new float[]{tb.left, tb.top, inkW, tb.height()};
    }

    private void drawByline(Canvas c, float bx, float by, float bw, float bh) {
        text.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        text.setTextSize(8f);
        float[] ext = extents(text, BYLINE_TEXT);
        float room = bw - 6f;      // 2 px kenarlık + 1 px boşluk (iki yanda)
        if (ext[2] > room) {       // yazı tipi geniş ise sığacak kadar küçült
            text.setTextSize(8f * room / ext[2]);
            ext = extents(text, BYLINE_TEXT);
        }
        float tx = bx + (bw - ext[2]) / 2f - ext[0];
        float ty = by + bh - BYLINE_HEIGHT / 2f - 1 - (ext[3] / 2f + ext[1]);
        text.setColor(Styles.rgb255(110, 110, 110));
        c.drawText(BYLINE_TEXT, tx, ty, text);
    }

    private void drawSubmenu(Canvas c, String name) {
        float[] o = localSubmenuOrigin(name);
        float x = o[0], y = o[1], w = o[2], h = o[3];
        String side = app.submenuLeft ? "left" : "right";
        if (name.equals("pen")) {
            String tab = app.activeTab == Styles.MARKER ? "marker"
                    : app.activeTab == Styles.STYLOGRAPH ? "stylograph" : "highlighter";
            Res.paint(c, "submenu" + tab + side, x, y);
            if (app.activeTab == app.penStyle && app.inkSize >= 1 && app.inkSize <= 6) {
                int[] ss = SIZE_SELECTION[app.inkSize];
                Res.paint(c, "size" + app.inkSize + "selection", x + ss[0], y + ss[1]);
            }
        } else if (name.equals("eraser")) {
            Res.paint(c, "submenueraser" + side, x, y);
            if (!app.canUndo()) Res.paint(c, "grayedundo", x + 20, y + 14);
            if (!app.canRedo()) Res.paint(c, "grayedredo", x + 65, y + 14);
        } else if (name.equals("shape")) {
            Res.paint(c, "submenushape" + side, x, y);
        } else if (name.equals("close")) {
            Res.paint(c, "submenuclose" + side, x, y);
            text.setTypeface(Typeface.SANS_SERIF);
            text.setTextSize(15);
            String label = I18n.t("Kapat");
            float[] ext = extents(text, label);
            float lx = x + 30, ly = y + 27, lw = 63, lh = 24;
            text.setColor(Styles.rgb255(0x52, 0x52, 0x52));
            c.drawText(label, lx + (lw - ext[2]) / 2f - ext[0], ly + (lh - ext[3]) / 2f - ext[1], text);
        } else if (name.equals("color")) {
            Res.paint(c, "colorselector", x, y);
        } else if (name.equals("tools")) {
            drawTools(c, x, y, w, h);
        }
    }

    // ------------------------------------------------- Araçlar alt menüsü --
    /** (ad, x, y, w, h) alt menünün sol üstüne göre yerel koordinatlar. */
    public List<Item> toolsCells() {
        int left = TOOLS_PAD + (app.submenuLeft ? 0 : TOOLS_ARROW);
        List<Item> out = new ArrayList<Item>();
        for (int r = 0; r < TOOLS_ROWS.length; r++) {
            for (int col = 0; col < TOOLS_ROWS[r].length; col++) {
                out.add(new Item(TOOLS_ROWS[r][col], left + col * TOOLS_CELL_W,
                        TOOLS_PAD + r * TOOLS_CELL_H, TOOLS_CELL_W, TOOLS_CELL_H));
            }
        }
        int top = TOOLS_PAD + TOOLS_ROWS.length * TOOLS_CELL_H + SWATCH_TOP;
        int sw = TOOLS_CELL_W;
        for (int i = 0; i < 5; i++) out.add(new Item("recent:" + i, left + i * sw, top, sw, SWATCH_ROW_H));
        top += SWATCH_ROW_H;
        out.add(new Item("palette:add", left, top, sw, SWATCH_ROW_H));
        for (int i = 0; i < 4; i++) {
            out.add(new Item("palette:" + i, left + (i + 1) * sw, top, sw, SWATCH_ROW_H));
        }
        return out;
    }

    public String toolsHit(float lx, float ly) {
        for (Item it : toolsCells()) {
            if (it.x <= lx && lx < it.x + it.w && it.y <= ly && ly < it.y + it.h) return it.name;
        }
        return null;
    }

    private void drawTools(Canvas c, float x, float y, float w, float h) {
        c.save();
        c.translate(x, y);
        // Baloncuk (ilk sürümdeki alt menülerle aynı görünüm)
        float left = app.submenuLeft ? 0 : TOOLS_ARROW;
        float bw = w - TOOLS_ARROW;
        Path bubble = rounded(left + 1, 1, bw - 2, h - 2, 12);
        fill.setColor(0xFFFFFFFF);
        c.drawPath(bubble, fill);
        line.setColor(ORANGE);
        line.setStrokeWidth(2);
        line.setPathEffect(null);
        c.drawPath(bubble, line);
        // ok ucu ana menüye bakar
        float ay = (TOOLS_Y + 21) - localSubmenuOrigin("tools")[1];
        ay = Math.min(Math.max(ay, 24), h - 24);
        Path arrow = new Path();
        if (app.submenuLeft) {
            arrow.moveTo(w - TOOLS_ARROW - 2, ay - 9);
            arrow.lineTo(w - 1, ay);
            arrow.lineTo(w - TOOLS_ARROW - 2, ay + 9);
        } else {
            arrow.moveTo(TOOLS_ARROW + 2, ay - 9);
            arrow.lineTo(1, ay);
            arrow.lineTo(TOOLS_ARROW + 2, ay + 9);
        }
        c.drawPath(arrow, fill);
        c.drawPath(arrow, line);

        Set<String> active = app.activeTools();
        text.setTypeface(Typeface.SANS_SERIF);
        for (Item it : toolsCells()) {
            String name = it.name;
            float cx = it.x, cy = it.y, cw = it.w, ch = it.h;
            if (name.startsWith("recent:") || name.startsWith("palette:")) {
                drawSwatch(c, name, cx, cy, cw, ch);
                continue;
            }
            if (name.equals("page:label")) {
                text.setTextSize(13);
                String label = I18n.f("Sayfa %d / %d", app.book.index + 1, app.book.size());
                text.setColor(Styles.rgb(0.25, 0.25, 0.3));
                float[] ext = extents(text, label);
                if (ext[2] > cw - 4) {
                    label = (app.book.index + 1) + " / " + app.book.size();
                    ext = extents(text, label);
                }
                c.drawText(label, cx + (cw - ext[2]) / 2f - ext[0], cy + ch / 2f + 5, text);
                continue;
            }
            if (active != null && active.contains(name)) {
                fill.setColor(Tools.argb(0.16, 0.12, 0.56, 1.0));
                c.drawPath(rounded(cx + 3, cy + 2, cw - 6, ch - 4, 8), fill);
            }
            if (("tools:" + name).equals(pressed)) {
                fill.setColor(Tools.argb(0.2, 0.94, 0.35, 0.16));
                c.drawPath(rounded(cx + 3, cy + 2, cw - 6, ch - 4, 8), fill);
            }
            Icons.drawIcon(c, name, cx + cw / 2f, cy + 22, 34);
            text.setTextSize(10.5f);
            String lbl = TOOL_LABELS.get(name);
            String label = I18n.t(lbl == null ? name : lbl);
            float[] ext = extents(text, label);
            if (ext[2] > cw - 4) {
                text.setTextSize(10.5f * (cw - 4) / ext[2]);
                ext = extents(text, label);
            }
            text.setColor(Styles.rgb(0.32, 0.32, 0.32));
            c.drawText(label, cx + (cw - ext[2]) / 2f - ext[0], cy + ch - 8, text);
        }
        // bölüm başlıkları (renk satırları)
        text.setTextSize(10);
        text.setColor(Styles.rgb(0.45, 0.45, 0.5));
        float top = TOOLS_PAD + TOOLS_ROWS.length * TOOLS_CELL_H + SWATCH_TOP - 4;
        float lx = TOOLS_PAD + (app.submenuLeft ? 0 : TOOLS_ARROW);
        c.drawText(I18n.t("Son renkler"), lx + 6, top, text);
        c.restore();
    }

    private void drawSwatch(Canvas c, String name, float x, float y, float w, float h) {
        float cx = x + w / 2f, cy = y + h / 2f + 4, r = 14;
        line.setPathEffect(null);
        if (name.equals("palette:add")) {
            fill.setColor(app.inkRgb());
            c.drawCircle(cx, cy, r, fill);
            line.setColor(Styles.rgb(0.4, 0.4, 0.45));
            line.setStrokeWidth(1.2f);
            c.drawCircle(cx, cy, r, line);
            line.setColor(0xFFFFFFFF);
            line.setStrokeWidth(3);
            line.setStrokeCap(Paint.Cap.BUTT);
            c.drawLine(cx - 6, cy, cx + 6, cy, line);
            c.drawLine(cx, cy - 6, cx, cy + 6, line);
            return;
        }
        String[] parts = name.split(":");
        List<String> lst = app.settings.getList("recent".equals(parts[0]) ? "RecentColors" : "CustomPalette");
        int idx = Integer.parseInt(parts[1]);
        if (idx >= lst.size()) {
            line.setColor(Tools.argb(0.5, 0.6, 0.6, 0.65));
            line.setStrokeWidth(1);
            line.setPathEffect(new DashPathEffect(new float[]{3, 3}, 0));
            c.drawCircle(cx, cy, r, line);
            line.setPathEffect(null);
            return;
        }
        fill.setColor(Config.hexToRgb(lst.get(idx)));
        c.drawCircle(cx, cy, r, fill);
        line.setColor(Styles.rgb(0.4, 0.4, 0.45));
        line.setStrokeWidth(1.2f);
        c.drawCircle(cx, cy, r, line);
    }

    // ------------------------------------------------------- tıklama testi --
    public String hitButton(float px, float py) {
        float[] l = toLocal(px, py);
        float lx = l[0], ly = l[1];
        for (Item it : localItems()) {
            if (it.x <= lx && lx < it.x + it.w && it.y <= ly && ly < it.y + it.h) return it.name;
        }
        if (BORDER_X <= lx && lx < BORDER_X + BORDER_W && BORDER_Y <= ly
                && ly < BORDER_Y + localBorderHeight()) {
            return "border";
        }
        return null;
    }

    /** (alt menü adı, alt menü içindeki yerel x, y) ya da null. */
    public SubHit hitSubmenu(float px, float py) {
        String name = app.shownSubmenu;
        if (name == null) return null;
        float[] l = toLocal(px, py);
        float[] o = localSubmenuOrigin(name);
        if (o[0] <= l[0] && l[0] < o[0] + o[2] && o[1] <= l[1] && l[1] < o[1] + o[3]) {
            return new SubHit(name, l[0] - o[0], l[1] - o[1]);
        }
        return null;
    }

    public boolean contains(float px, float py) {
        for (float[] r : bounds()) {
            if (r[0] <= px && px < r[0] + r[2] && r[1] <= py && py < r[1] + r[3]) return true;
        }
        return false;
    }

    static Path rounded(float x, float y, float w, float h, float r) {
        r = Math.min(r, Math.min(w / 2f, h / 2f));
        Path p = new Path();
        p.addRoundRect(new RectF(x, y, x + w, y + h), r, r, Path.Direction.CW);
        return p;
    }

    // --------------------------------------------- alt menü bölge eşlemeleri --

    /** SubMenuPen_MouseLeftButtonUp eşiklerinin aynısı. */
    public static Action penSubmenuAction(float x, float y) {
        if (y <= 10) return null;
        if (y <= 32) {
            if (x <= 16) return null;
            if (x <= 65) return new Action("tab", Styles.MARKER);
            if (x <= 106) return new Action("tab", Styles.STYLOGRAPH);
            if (x <= 152) return new Action("tab", Styles.HIGHLIGHTER);
            return null;
        }
        if (y <= 69) {
            int[] limits = {16, 50, 84, 118, 152};
            int[] cs = {0, 1, 2, 3, 4};
            for (int i = 0; i < limits.length; i++) {
                if (x <= limits[i]) return cs[i] != 0 ? new Action("color", cs[i]) : null;
            }
            return null;
        }
        if (y <= 105) {
            if (x <= 16) return null;
            if (x <= 50) return new Action("color", 5);
            if (x <= 84) return new Action("color", 6);
            if (x <= 118) return new Action("colorful");
            if (x <= 152) return new Action("nopen");
            return null;
        }
        if (y <= 137) {
            int[] limits = {16, 31, 50, 70, 94, 121, 151};
            for (int i = 0; i < limits.length; i++) {
                if (x <= limits[i]) return i != 0 ? new Action("size", i) : null;
            }
        }
        return null;
    }

    public static Action eraserSubmenuAction(float x, float y) {
        if (y <= 12) return null;
        if (y <= 48) {
            if (x <= 16) return null;
            if (x <= 65) return new Action("undo");
            if (x <= 110) return new Action("redo");
            if (x <= 153) return new Action("curtain");
            return null;
        }
        if (y <= 86) {
            int[] limits = {16, 47, 76, 111, 153};
            for (int i = 0; i < limits.length; i++) {
                if (x <= limits[i]) return i != 0 ? new Action("eraser", i) : null;
            }
        }
        return null;
    }

    public static Action shapeSubmenuAction(float x, float y) {
        if (y <= 12) return null;
        int[] row;
        if (y <= 43) {
            row = new int[]{Styles.LINE, Styles.DASHLINE, Styles.ARROW};
        } else if (y <= 79) {
            row = new int[]{Styles.RECTANGLE, Styles.ELLIPSE, Styles.TRIANGLE};
        } else if (y <= 117) {
            if (x <= 16) return null;
            if (x <= 84) return new Action("library");
            if (x <= 153) return new Action("background");
            return null;
        } else {
            return null;
        }
        if (x <= 16) return null;
        if (x <= 65) return new Action("shape", row[0]);
        if (x <= 106) return new Action("shape", row[1]);
        if (x <= 153) return new Action("shape", row[2]);
        return null;
    }

    /** val: kartela rengi (ARGB). */
    public static Action colorSelectorAction(float x, float y) {
        if (y <= 16 || x <= 23 || x > 143) return null;
        int[] rows = {51, 81, 111, 141, 171, 205};
        for (int r = 0; r < rows.length; r++) {
            if (y <= rows[r]) {
                int col = Math.min(3, (int) Math.floor((x - 23 - 1e-6) / 30));
                return new Action("cartela", Styles.cartelaColor(r, col));
            }
        }
        return null;
    }

    public static Action closeSubmenuAction(float x, float y) {
        if (16 <= x && x <= 120 && 10 <= y && y <= 68) return new Action("quit");
        return null;
    }

    /** SUBMENU_ACTIONS[name](x, y); "tools" için toolsSubmenuAction kullanılır. */
    public static Action submenuAction(String name, float x, float y) {
        if ("pen".equals(name)) return penSubmenuAction(x, y);
        if ("eraser".equals(name)) return eraserSubmenuAction(x, y);
        if ("shape".equals(name)) return shapeSubmenuAction(x, y);
        if ("color".equals(name)) return colorSelectorAction(x, y);
        if ("close".equals(name)) return closeSubmenuAction(x, y);
        return null;
    }

    public static Action toolsSubmenuAction(Toolbar toolbar, float x, float y) {
        String name = toolbar.toolsHit(x, y);
        if (name == null || name.equals("page:label")) return null;
        return new Action(name);
    }

    /** Alt menüde uzun basılan öğenin sık kullanılan etiketi (orijinal Fav etiketleri). */
    public static String favouriteTagFor(String submenu, Action action, int penStyle) {
        String kind = action.kind;
        int val = action.val;
        if ("tools".equals(submenu)) {
            if (kind.equals("recent") || kind.equals("palette") || kind.startsWith("recent:")
                    || kind.startsWith("palette:") || kind.equals("page:label")) {
                return null;
            }
            return "Tool:" + kind;
        }
        String style = Styles.STYLE_NAMES[penStyle];
        if ("pen".equals(submenu)) {
            if (kind.equals("color")) {
                String name = Styles.COLOR_NAMES[val];
                if (penStyle == Styles.HIGHLIGHTER && val == 4) name = "Yellow";
                return style + name;
            }
            if (kind.equals("colorful")) return style + "ColorFul";
            if (kind.equals("nopen")) return style + "NoPen";
            if (kind.equals("size")) return "Size" + val;
            return null;
        }
        if ("eraser".equals(submenu)) {
            if (kind.equals("eraser")) return "Eraser" + val;
            if (kind.equals("undo")) return "Undo";
            if (kind.equals("redo")) return "Redo";
            if (kind.equals("curtain")) return "Curtain";
            return null;
        }
        if ("shape".equals(submenu)) {
            if (kind.equals("shape")) {
                switch (val) {
                    case Styles.LINE: return "Line";
                    case Styles.DASHLINE: return "DashLine";
                    case Styles.ARROW: return "Arrow";
                    case Styles.RECTANGLE: return "Rectangle";
                    case Styles.ELLIPSE: return "Ellipse";
                    case Styles.TRIANGLE: return "Triangle";
                    default: return null;
                }
            }
            if (kind.equals("library")) return "Library";
            if (kind.equals("background")) return "Background";
            return null;
        }
        return null;
    }
}
