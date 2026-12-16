"""Yeni (minimal) simge paketini üretir.

    python design/ikonlar/kes.py       # kaynak sayfaları parçalara böl
    python design/ikonlar/olustur.py   # tüm program görsellerini üret

Her görsel ESKİSİYLE AYNI ad, boyut ve (alt menülerde) AYNI düğme
konumlarıyla üretilir: dokunma bölgeleri koddadır (toolbar.py ve Windows
MainWindow), bu yüzden arayüz düzeni değişmez, yalnızca görünüm yenilenir.

Çıktı: linux/data/images/*.png ve resources/*.png (Windows, aynı dosyalar).
"""

import colorsys
import math
import os

import cairo

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
PARTS = os.path.join(HERE, "parca")
LINUX = os.path.join(ROOT, "linux", "data", "images")
WINDOWS = os.path.join(ROOT, "resources")

DARK = (0x2F / 255, 0x35 / 255, 0x42 / 255)
ORANGE = (0xF0 / 255, 0x5A / 255, 0x28 / 255)
MUTED = (0.62, 0.65, 0.70)
WHITE = (1, 1, 1)

# Kalem renkleri (styles.PALETTE ile aynı) – simgedeki mürekkep bölgesi
PEN_COLORS = {
    "marker": {"red": (255, 0, 0), "blue": (0, 0, 255), "green": (0, 110, 0),
               "orange": (255, 115, 0), "black": (0, 0, 0), "white": (255, 255, 255)},
    "stylograph": {"red": (230, 27, 27), "blue": (0, 0, 157), "green": (0, 110, 0),
                   "orange": (255, 152, 0), "black": (20, 20, 20), "white": (255, 255, 255)},
    "highlighter": {"red": (255, 0, 255), "blue": (1, 220, 255), "green": (0, 230, 1),
                    "orange": (255, 214, 0), "yellow": (255, 214, 0), "black": (0, 0, 0),
                    "white": (255, 255, 255)},
}

_cache = {}


# ------------------------------------------------------------- yardımcılar --

def part(name):
    if name not in _cache:
        with open(os.path.join(PARTS, name + ".png"), "rb") as f:
            _cache[name] = cairo.ImageSurface.create_from_png(f)
    return _cache[name]


def new(w, h):
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, w, h)
    return s, cairo.Context(s)


def put(cr, src, cx, cy, size, alpha=1.0, angle=0.0):
    """512'lik parçayı (cx, cy) merkezli `size` boyunda çizer."""
    cr.save()
    cr.translate(cx, cy)
    if angle:
        cr.rotate(math.radians(angle))
    k = size / float(src.get_width())
    cr.scale(k, k)
    cr.translate(-src.get_width() / 2.0, -src.get_height() / 2.0)
    cr.set_source_surface(src, 0, 0)
    cr.get_source().set_filter(cairo.FILTER_BEST)
    cr.paint_with_alpha(alpha)
    cr.restore()


def rounded(cr, x, y, w, h, r):
    cr.new_sub_path()
    cr.arc(x + w - r, y + r, r, -math.pi / 2, 0)
    cr.arc(x + w - r, y + h - r, r, 0, math.pi / 2)
    cr.arc(x + r, y + h - r, r, math.pi / 2, math.pi)
    cr.arc(x + r, y + r, r, math.pi, 1.5 * math.pi)
    cr.close_path()


def flatten_white(surf):
    """Opak (beyaz zeminli) görsel: eski 42x42 düğmeler RGB24 idi."""
    w, h = surf.get_width(), surf.get_height()
    out, cr = new(w, h)
    cr.set_source_rgb(*WHITE)
    cr.paint()
    cr.set_source_surface(surf, 0, 0)
    cr.paint()
    return out


def recolor(src, rgb=None, rainbow=False, gray=False):
    """Parçadaki magenta (#FF00FF) mürekkep bölgesini istenen renge boyar.

    `gray`: tüm simgeyi soluk griye çevirir (devre dışı görünüm)."""
    w, h = src.get_width(), src.get_height()
    out = cairo.ImageSurface(cairo.FORMAT_ARGB32, w, h)
    sd = bytes(src.get_data())
    st = src.get_stride()
    od = bytearray(len(sd))
    for y in range(h):
        row = y * st
        for x in range(w):
            i = row + 4 * x
            b, g, r, a = sd[i], sd[i + 1], sd[i + 2], sd[i + 3]
            if a == 0:
                continue
            # önceden çarpılmış -> düz renk
            R, G, B = r * 255 // a, g * 255 // a, b * 255 // a
            hh, ss, vv = colorsys.rgb_to_hsv(R / 255.0, G / 255.0, B / 255.0)
            magenta = ss > 0.45 and 0.78 < hh < 0.92
            if gray:
                lum = 0.3 * R + 0.59 * G + 0.11 * B
                R = G = B = int(140 + (lum / 255.0) * 90)
            elif magenta and (rgb is not None or rainbow):
                if rainbow:
                    cr_, cg_, cb_ = colorsys.hsv_to_rgb((x / float(w) + y / float(h)) % 1.0, 0.85, 1.0)
                    tr, tg, tb = cr_ * 255, cg_ * 255, cb_ * 255
                else:
                    tr, tg, tb = rgb
                shade = vv              # kenar yumuşatması/gölge korunur
                R, G, B = int(tr * shade), int(tg * shade), int(tb * shade)
            od[i] = B * a // 255
            od[i + 1] = G * a // 255
            od[i + 2] = R * a // 255
            od[i + 3] = a
    out.get_data()[:] = bytes(od)
    out.mark_dirty()
    return out


def white_ink_outline(surf):
    """Beyaz mürekkep beyaz zeminde kaybolmasın: ince gri kontur ekler."""
    return surf  # gövde konturu zaten koyu; beyaz bölge görünür kalır


_pen_cache = {}


def pen_icon(kind, color):
    """kind: marker|stylograph|highlighter; color: ad | colorful | nopen."""
    key = (kind, color)
    if key in _pen_cache:
        return _pen_cache[key]
    base = part(kind)
    if color == "colorful":
        s = recolor(base, rainbow=True)
    elif color == "nopen":
        s = recolor(base, gray=True)
    else:
        s = recolor(base, PEN_COLORS[kind][color])
    _pen_cache[key] = s
    return s


def no_entry(cr, cx, cy, r, width):
    cr.save()
    cr.set_source_rgb(0.86, 0.15, 0.15)
    cr.set_line_width(width)
    cr.arc(cx, cy, r, 0, 2 * math.pi)
    cr.stroke()
    a = math.radians(-45)
    cr.move_to(cx - r * math.cos(a), cy - r * math.sin(a))
    cr.line_to(cx + r * math.cos(a), cy + r * math.sin(a))
    cr.stroke()
    cr.restore()


def draw_pen(cr, kind, color, cx, cy, size):
    put(cr, pen_icon(kind, color), cx, cy, size)
    if color == "nopen":
        no_entry(cr, cx, cy, size * 0.42, max(1.6, size * 0.07))


# ------------------------------------------------------------- üreticiler --

def button(name, size=42, scale=0.80, alpha=1.0, opaque=True):
    s, cr = new(size, size)
    put(cr, part(name), size / 2.0, size / 2.0, size * scale, alpha)
    return flatten_white(s) if opaque else s


def pen_button(kind, color):
    s, cr = new(42, 42)
    draw_pen(cr, kind, color, 21, 21, 36)
    return flatten_white(s)


def gesture_icon(kind, color):
    """63x63, saydam: iki parmak jesti bitince parmağın yanında belirir."""
    s, cr = new(63, 63)
    cr.arc(31.5, 31.5, 28, 0, 2 * math.pi)
    cr.set_source_rgba(1, 1, 1, 0.96)
    cr.fill_preserve()
    cr.set_source_rgba(*ORANGE, 0.9)
    cr.set_line_width(2)
    cr.stroke()
    if kind == "eraser":
        put(cr, part("eraser"), 31.5, 31.5, 40)
    else:
        draw_pen(cr, kind, color, 31.5, 31.5, 42)
    return s


def size_dot(n, size=42):
    d = {1: 4, 2: 6, 3: 9, 4: 12, 5: 17, 6: 23}[n]
    s, cr = new(size, size)
    cr.set_source_rgb(*DARK)
    cr.arc(size / 2.0, size / 2.0, d / 2.0, 0, 2 * math.pi)
    cr.fill()
    return s


def size_selection(n):
    w, h = {1: (15, 15), 2: (18, 17), 3: (20, 20), 4: (25, 23), 5: (27, 26), 6: (30, 28)}[n]
    s, cr = new(w, h)
    cr.set_source_rgb(*ORANGE)
    cr.set_line_width(2)
    r = min(w, h) / 2.0 - 1.2
    cr.arc(w / 2.0, h / 2.0, r, 0, 2 * math.pi)
    cr.stroke()
    return s


def eraser_fav(n):
    s, cr = new(42, 42)
    put(cr, part("eraser"), 21, 21, {1: 16, 2: 22, 3: 29, 4: 36}[n])
    return flatten_white(s)


def grayed(name, w, h, icon_size):
    """Alt menüde Geri Al/Yinele yapılamıyorken üstüne konan soluk görsel."""
    s, cr = new(w, h)
    cr.set_source_rgb(*WHITE)
    cr.paint()
    put(cr, part(name), w / 2.0, h / 2.0, icon_size, alpha=0.28)
    return s


def titlebar():
    """42x30 tutamaç: menüyü sürüklemek için."""
    s, cr = new(42, 30)
    cr.set_source_rgb(*WHITE)
    cr.paint()
    cr.set_source_rgb(*MUTED)
    for row in (11, 19):
        for col in (13, 21, 29):
            cr.arc(col, row, 1.9, 0, 2 * math.pi)
            cr.fill()
    return s


def small(name, size=21, scale=0.86):
    return button(name, size, scale)


def tick():
    s, cr = new(20, 16)
    cr.set_source_rgb(*ORANGE)
    cr.set_line_width(3)
    cr.set_line_cap(cairo.LINE_CAP_ROUND)
    cr.set_line_join(cairo.LINE_JOIN_ROUND)
    cr.move_to(3, 8.5)
    cr.line_to(8, 13)
    cr.line_to(17, 3)
    cr.stroke()
    return s


def side_arrow(left):
    """40x43 kenar oku: menüyü ekranın o kenarına kaydırır."""
    s, cr = new(40, 43)
    if left:
        rounded(cr, 6, 3, 30, 37, 10)
    else:
        rounded(cr, 4, 3, 30, 37, 10)
    cr.set_source_rgba(1, 1, 1, 0.55)
    cr.fill_preserve()
    cr.set_source_rgba(*DARK, 0.25)
    cr.set_line_width(1.2)
    cr.stroke()
    cr.set_source_rgba(*DARK, 0.7)
    cr.set_line_width(3)
    cr.set_line_cap(cairo.LINE_CAP_ROUND)
    cr.set_line_join(cairo.LINE_JOIN_ROUND)
    cx = 21 if left else 19
    d = -1 if left else 1
    cr.move_to(cx - 4 * d, 13)
    cr.line_to(cx + 4 * d, 21.5)
    cr.line_to(cx - 4 * d, 30)
    cr.stroke()
    return s


def handle_icon(name):
    """50x50 görsel tutamacı (boyutlandır/döndür)."""
    s, cr = new(50, 50)
    cr.arc(25, 25, 21, 0, 2 * math.pi)
    cr.set_source_rgba(1, 1, 1, 0.95)
    cr.fill_preserve()
    cr.set_source_rgb(*ORANGE)
    cr.set_line_width(2)
    cr.stroke()
    put(cr, part(name), 25, 25, 28)
    return s


def mini_main_menu():
    """7x32: küçültülmüş menü şeridi."""
    s, cr = new(7, 32)
    rounded(cr, 1, 1, 5, 30, 2.5)
    cr.set_source_rgb(*ORANGE)
    cr.fill()
    return s


def wordmark(w, h, with_icon=True):
    """Yeni yazı logosu (eski MEB logosu yerine): kalem simgesi + 'Fatih Kalem'."""
    s, cr = new(w, h)
    cr.set_source_rgb(*WHITE)
    cr.paint()
    x = 6
    if with_icon:
        put(cr, part("pen"), h / 2.0 + 2, h / 2.0, h * 0.78)
        x = h + 6
    cr.select_font_face("Segoe UI", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
    size = h * 0.46
    cr.set_font_size(size)
    ext1 = cr.text_extents("Fatih ")
    cr.select_font_face("Segoe UI", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_NORMAL)
    ext2 = cr.text_extents("Kalem")
    total = ext1.x_advance + ext2.x_advance
    if x + total > w - 4:
        size *= (w - 4 - x) / total
    baseline = h / 2.0 + size * 0.36
    cr.select_font_face("Segoe UI", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
    cr.set_font_size(size)
    cr.set_source_rgb(*DARK)
    cr.move_to(x, baseline)
    cr.show_text("Fatih ")
    x2, _ = cr.get_current_point()
    cr.select_font_face("Segoe UI", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_NORMAL)
    cr.set_source_rgb(*ORANGE)
    cr.move_to(x2, baseline)
    cr.show_text("Kalem")
    return s


def splash():
    """62x92 açılış görseli: kalem simgesi ve ince turuncu çerçeve."""
    s, cr = new(62, 92)
    cr.set_source_rgb(*WHITE)
    cr.paint()
    put(cr, part("pen"), 31, 30, 40)
    cr.set_source_rgb(*ORANGE)
    cr.rectangle(14, 56, 34, 2.5)
    cr.fill()
    cr.select_font_face("Segoe UI", cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_NORMAL)
    cr.set_font_size(10)
    ext = cr.text_extents("Yükleniyor")
    cr.set_source_rgb(*DARK)
    cr.move_to(31 - ext.width / 2.0 - ext.x_bearing, 76)
    cr.show_text("Yükleniyor")
    return s


# ----------------------------------------------------------- alt menüler --

def panel(w, h, side, pointer_y, body=(12, 8)):
    """Alt menü zemini: beyaz yuvarlak gövde, ince turuncu kenar, menüyü
    gösteren küçük ok. Gövde sınırları eskisiyle aynı (x 12..w-13)."""
    s, cr = new(w, h)
    bx, by = body
    bw, bh = w - 2 * bx, h - 2 * by - 1
    r = 12
    # yumuşak gölge
    for i, a in ((3, 0.05), (2, 0.07), (1, 0.09)):
        rounded(cr, bx - i + 1, by - i + 2, bw + 2 * i - 2, bh + 2 * i - 2, r + i)
        cr.set_source_rgba(0, 0, 0, a)
        cr.fill()
    # gövde + ok tek yol
    rounded(cr, bx, by, bw, bh, r)
    if side == "left":       # panel menünün solunda: ok sağ kenarda
        tip_x, base_x = w - 2, bx + bw
    else:
        tip_x, base_x = 2, bx
    cr.move_to(base_x, pointer_y - 7)
    cr.line_to(tip_x, pointer_y)
    cr.line_to(base_x, pointer_y + 7)
    cr.close_path()
    cr.set_source_rgb(*WHITE)
    cr.set_fill_rule(cairo.FILL_RULE_WINDING)
    cr.fill_preserve()
    cr.set_source_rgb(*ORANGE)
    cr.set_line_width(1.6)
    cr.set_line_join(cairo.LINE_JOIN_ROUND)
    cr.stroke()
    # okun gövdeye değen kenarındaki konturu sil
    cr.set_source_rgb(*WHITE)
    off = -1.2 if side == "left" else 1.2
    cr.rectangle(base_x + off - 1.0, pointer_y - 6, 2.0, 12)
    cr.fill()
    return s, cr


def submenu_pen(kind, side):
    s, cr = panel(169, 147, side, 73)
    # sekmeler (y 10..32): keçeli, dolma, fosforlu — yatay küçük kalemler
    tabs = (("marker", 40.5), ("stylograph", 85.5), ("highlighter", 129))
    for k, cx in tabs:
        put(cr, pen_icon(k, "black" if k != "highlighter" else "yellow"), cx, 21, 30,
            alpha=1.0 if k == kind else 0.45, angle=45)
    # etkin sekmenin altı çizgili
    x0, x1 = {"marker": (18, 63), "stylograph": (67, 104), "highlighter": (108, 150)}[kind]
    cr.set_source_rgb(0.90, 0.91, 0.93)
    cr.rectangle(18, 34, 132, 1.2)
    cr.fill()
    cr.set_source_rgb(*ORANGE)
    rounded(cr, x0, 33, x1 - x0, 3, 1.5)
    cr.fill()
    # renkler: 1. satır 1-4, 2. satır siyah, beyaz, renkli, kalemsiz
    row1 = ("red", "blue", "green", "orange")
    row2 = ("black", "white", "colorful", "nopen")
    if kind == "highlighter":
        row1 = ("red", "blue", "green", "yellow")
    for i, c in enumerate(row1):
        draw_pen(cr, kind, c, 33 + 34 * i, 51.5, 35)
    for i, c in enumerate(row2):
        draw_pen(cr, kind, c, 33 + 34 * i, 87.5, 35)
    # kalınlıklar (y 105..137)
    for (cx, d) in ((23.5, 4), (40.5, 6), (60, 9), (82, 12), (107.5, 17), (136, 22)):
        cr.set_source_rgb(*DARK)
        cr.arc(cx, 121, d / 2.0, 0, 2 * math.pi)
        cr.fill()
    return s


def submenu_eraser(side):
    s, cr = panel(169, 98, side, 47)
    put(cr, part("undo"), 42, 30, 30)
    put(cr, part("redo"), 87, 30, 30)
    put(cr, part("curtain"), 131, 30, 30)
    for cx, size in ((31.5, 16), (61.5, 21), (93.5, 26), (132, 32)):
        put(cr, part("eraser"), cx, 68, size)
    return s


def submenu_shape(side):
    s, cr = panel(169, 129, side, 63)
    for name, cx in (("line", 40.5), ("dashline", 85.5), ("arrow", 129.5)):
        put(cr, part(name), cx, 28, 28)
    for name, cx in (("rectangle", 40.5), ("ellipse", 85.5), ("triangle", 129.5)):
        put(cr, part(name), cx, 61, 28)
    put(cr, part("library"), 50, 98, 30)
    put(cr, part("background"), 118.5, 98, 30)
    return s


def submenu_close(side):
    s, cr = panel(124, 78, side, 37)
    return s


def color_selector():
    from_styles = [
        [(94, 124, 139), (136, 196, 64), (28, 230, 0), (246, 64, 44)],
        [(157, 157, 157), (204, 221, 30), (70, 175, 74), (235, 20, 96)],
        [(88, 89, 91), (255, 236, 22), (0, 150, 135), (156, 26, 177)],
        [(122, 85, 71), (255, 193, 0), (0, 187, 213), (96, 0, 128)],
        [(142, 86, 46), (255, 152, 0), (16, 147, 245), (102, 51, 185)],
        [(255, 85, 5), (230, 27, 27), (0, 77, 230), (61, 77, 183)],
    ]
    s, cr = new(165, 222)
    for i, a in ((3, 0.05), (2, 0.07), (1, 0.09)):
        rounded(cr, 10 - i + 1, 10 - i + 2, 145 + 2 * i - 2, 202 + 2 * i - 2, 12 + i)
        cr.set_source_rgba(0, 0, 0, a)
        cr.fill()
    rounded(cr, 10, 10, 145, 202, 12)
    cr.set_source_rgb(*WHITE)
    cr.fill_preserve()
    cr.set_source_rgb(*ORANGE)
    cr.set_line_width(1.6)
    cr.stroke()
    centers_y = (33.5, 66, 96, 126, 156, 188)
    for r, row in enumerate(from_styles):
        for c, rgb in enumerate(row):
            cx, cy = 38 + 30 * c, centers_y[r]
            cr.arc(cx, cy, 12, 0, 2 * math.pi)
            cr.set_source_rgb(*(v / 255.0 for v in rgb))
            cr.fill_preserve()
            cr.set_source_rgba(0, 0, 0, 0.10)
            cr.set_line_width(1)
            cr.stroke()
    return s


def settings_gesture_ellipse():
    """63x58 ayarlar penceresindeki kısa jest çizimi."""
    s, cr = new(63, 58)
    cr.set_source_rgba(*ORANGE, 0.85)
    cr.set_line_width(2)
    cr.set_dash([4, 3])
    cr.save()
    cr.translate(31.5, 29)
    cr.scale(1.0, 0.85)
    cr.arc(0, 0, 26, 0, 2 * math.pi)
    cr.restore()
    cr.stroke()
    cr.set_dash([])
    put(cr, part("hand"), 31.5, 29, 34)
    return s


def settings_gesture_two_fingers():
    s, cr = new(60, 75)
    put(cr, part("hand"), 30, 44, 44)
    put(cr, part("hand"), 36, 44, 44, alpha=0.35)
    cr.set_source_rgb(*ORANGE)
    cr.set_line_width(2.2)
    cr.set_line_cap(cairo.LINE_CAP_ROUND)
    for x in (22, 34):
        cr.move_to(x, 4)
        cr.line_to(x, 16)
        cr.stroke()
        cr.move_to(x - 4, 12)
        cr.line_to(x, 16.5)
        cr.line_to(x + 4, 12)
        cr.stroke()
    return s


# ----------------------------------------------------------------- tablo --

def build():
    out = {}
    out["pen.png"] = button("pen")
    out["hand.png"] = button("hand")
    out["eraser.png"] = button("eraser")
    out["shapes.png"] = button("shapes")
    out["highlighter.png"] = pen_button("highlighter", "yellow")
    out["titlebar.png"] = titlebar()
    out["settings.png"] = small("settings")
    out["close.png"] = small("close", scale=0.62)
    out["tick.png"] = tick()
    out["sidearrowleft.png"] = side_arrow(True)
    out["sidearrowright.png"] = side_arrow(False)
    out["resizeicon.png"] = handle_icon("resize")
    out["rotateicon.png"] = handle_icon("rotate")
    out["minimainmenu.png"] = mini_main_menu()
    out["fatihpenlogo_wide.png"] = wordmark(243, 57)
    out["splashscreen1.png"] = splash()
    out["colorselector.png"] = color_selector()
    out["settingsgestureellipse.png"] = settings_gesture_ellipse()
    out["settingsgesturehand2finger.png"] = settings_gesture_two_fingers()
    out["grayedundo.png"] = grayed("undo", 45, 33, 30)
    out["grayedredo.png"] = grayed("redo", 45, 33, 30)

    colors = ("black", "blue", "green", "orange", "red", "white", "colorful", "nopen")
    for kind in ("marker", "stylograph", "highlighter"):
        for c in colors:
            out["%s%s.png" % (kind, c)] = pen_button(kind, c)
            out["fav%s%s.png" % (kind, c)] = pen_button(kind, c)
    out["favhighlighteryellow.png"] = pen_button("highlighter", "yellow")
    for kind, cols in (("marker", ("black", "blue", "green", "red")),
                       ("stylograph", ("black", "blue", "green", "red")),
                       ("highlighter", ("blue", "green", "red", "yellow"))):
        for c in cols:
            out["gesture%s%s.png" % (kind, c)] = gesture_icon(kind, c)
    out["gestureeraser.png"] = gesture_icon("eraser", None)

    for name in ("undo", "redo", "line", "dashline", "arrow", "rectangle", "ellipse",
                 "triangle", "background", "curtain", "library"):
        out["fav%s.png" % name] = button(name, scale=0.70)
    out["favgrayedundo.png"] = button("undo", scale=0.70, alpha=0.28)
    out["favgrayedredo.png"] = button("redo", scale=0.70, alpha=0.28)
    for n in range(1, 5):
        out["faveraser%d.png" % n] = eraser_fav(n)
    for n in range(1, 7):
        out["favsize%d.png" % n] = flatten_white(size_dot(n))
        out["size%dselection.png" % n] = size_selection(n)

    for side in ("left", "right"):
        for kind in ("marker", "stylograph", "highlighter"):
            out["submenu%s%s.png" % (kind, side)] = submenu_pen(kind, side)
        out["submenueraser%s.png" % side] = submenu_eraser(side)
        out["submenushape%s.png" % side] = submenu_shape(side)
        out["submenuclose%s.png" % side] = submenu_close(side)

    # Araçlar menüsü (96x96, saydam; yalnızca Pardus)
    for name in ("toolbox", "ruler", "setsquare", "protractor", "compass", "timer",
                 "magnifier", "spotlight", "laser", "text", "select", "fill",
                 "recognize", "vanish", "lots", "save", "open", "pdf", "png",
                 "screenshot", "share", "page-new", "page-delete", "page-prev",
                 "page-next", "clear", "stroke-normal", "stroke-dash", "stroke-dot",
                 "stroke-arrow"):
        out["arac-%s.png" % name] = button(name, 96, 0.80, opaque=False)
    return out


def write(surf, path):
    with open(path, "wb") as f:
        surf.write_to_png(f)


def main():
    images = build()
    linux_names = {n.lower(): n for n in os.listdir(LINUX)}
    win_names = {n.lower(): n for n in os.listdir(WINDOWS)}
    missing = sorted(set(n for n in linux_names if n.endswith(".png")) - set(images))
    if missing:
        raise SystemExit("üretilmeyen görseller: %s" % ", ".join(missing))
    images = {n: s for n, s in images.items() if n in linux_names}   # yalnızca var olanlar
    for name, surf in images.items():
        target = os.path.join(LINUX, linux_names[name])
        with open(target, "rb") as f:
            old = cairo.ImageSurface.create_from_png(f)
        if (old.get_width(), old.get_height()) != (surf.get_width(), surf.get_height()):
            raise SystemExit("boyut farklı: %s %dx%d -> %dx%d" % (
                name, old.get_width(), old.get_height(), surf.get_width(), surf.get_height()))
        write(surf, target)
        if name in win_names:
            write(surf, os.path.join(WINDOWS, win_names[name]))
    # Windows açılış ekranı kök dizindeki kopyayı kullanır (csproj)
    write(images["splashscreen1.png"], os.path.join(ROOT, "splashscreen1.png"))
    print("%d görsel yazıldı" % len(images))


if __name__ == "__main__":
    main()
