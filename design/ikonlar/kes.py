"""Kaynak simge sayfalarını (4x4 ya da 2x2 ızgara) tek tek, saydam PNG'lere böler.

Kullanım:  python design/ikonlar/kes.py
Girdi:     design/ikonlar/kaynak/sayfa*.png   (beyaz zeminli 4x4 ızgara)
Çıktı:     design/ikonlar/parca/<ad>.png       (512x512, saydam, ortalanmış)

Beyaz zemin, renk korunarak saydamlığa çevrilir ("beyazı alfaya çevir"):
kenar yumuşatması kaybolmaz, simge her zeminde temiz görünür.
"""

import os
import sys

import cairo

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, "kaynak")
OUT = os.path.join(HERE, "parca")
SIZE = 512          # çıktı tuvali
FILL = 0.86         # simgenin tuvalde kapladığı en büyük oran

SHEETS = {
    "sayfa1.png": ["pen", "hand", "eraser", "shapes",
                   "undo", "redo", "settings", "close",
                   "curtain", "library", "background", "line",
                   "dashline", "arrow", "rectangle", "ellipse"],
    "sayfa2.png": ["triangle", "toolbox", "ruler", "setsquare",
                   "protractor", "compass", "timer", "magnifier",
                   "spotlight", "laser", "text", "select",
                   "fill", "recognize", "vanish", "lots"],
    "sayfa3.png": ["save", "open", "pdf", "png",
                   "screenshot", "share", "page-new", "page-delete",
                   "page-prev", "page-next", "clear", "stroke-normal",
                   "stroke-dash", "stroke-dot", "stroke-arrow", "rotate"],
    # 2x2 ızgara: kalemlerin mürekkep bölgeleri magenta (#FF00FF), sonra boyanır
    "sayfa4.png": ["marker", "stylograph", "highlighter", "resize"],
}


def load(path):
    with open(path, "rb") as f:
        return cairo.ImageSurface.create_from_png(f)


def save(surf, path):
    with open(path, "wb") as f:
        surf.write_to_png(f)


def white_to_alpha(r, g, b):
    """Beyaz zemin üzerindeki rengi (saydam renk, alfa) olarak geri çözer."""
    a = 255 - min(r, g, b)
    if a < 10:
        return 0, 0, 0, 0
    # c = a*c' + (1-a)*255  =>  c' = (c - 255) / a + 255  (önceden çarpılmış: a*c')
    def un(c):
        return max(0, min(255, int(round((c - 255 * (1 - a / 255.0))))))
    return un(r), un(g), un(b), a


def cut_sheet(name, names):
    surf = load(os.path.join(SRC, name))
    w, h = surf.get_width(), surf.get_height()
    stride = surf.get_stride()
    data = bytes(surf.get_data())
    n = 2 if len(names) == 4 else 4          # 2x2 ya da 4x4 ızgara
    cw, ch = w // n, h // n
    for idx, icon in enumerate(names):
        if not icon:
            continue
        col, row = idx % n, idx // n
        x0, y0 = col * cw, row * ch
        # 1) hücredeki mürekkep pikselleri -> saydam ARGB (önceden çarpılmış)
        cell = cairo.ImageSurface(cairo.FORMAT_ARGB32, cw, ch)
        cs = cell.get_stride()
        buf = bytearray(cs * ch)
        minx, miny, maxx, maxy = cw, ch, -1, -1
        for y in range(ch):
            src = (y0 + y) * stride + x0 * 4
            dst = y * cs
            for x in range(cw):
                b, g, r = data[src + 4 * x], data[src + 4 * x + 1], data[src + 4 * x + 2]
                pr, pg, pb, a = white_to_alpha(r, g, b)
                if a:
                    buf[dst + 4 * x:dst + 4 * x + 4] = bytes((pb, pg, pr, a))
                    if a > 40:
                        minx, miny = min(minx, x), min(miny, y)
                        maxx, maxy = max(maxx, x), max(maxy, y)
        if maxx < 0:
            print("boş hücre:", name, icon, file=sys.stderr)
            continue
        cell.get_data()[:] = buf
        cell.mark_dirty()
        # 2) sınır kutusunu ortala ve ölçekle
        bw, bh = maxx - minx + 1, maxy - miny + 1
        k = SIZE * FILL / max(bw, bh)
        out = cairo.ImageSurface(cairo.FORMAT_ARGB32, SIZE, SIZE)
        cr = cairo.Context(out)
        cr.translate(SIZE / 2.0, SIZE / 2.0)
        cr.scale(k, k)
        cr.translate(-(minx + bw / 2.0), -(miny + bh / 2.0))
        cr.set_source_surface(cell, 0, 0)
        cr.get_source().set_filter(cairo.FILTER_BEST)
        cr.paint()
        save(out, os.path.join(OUT, icon + ".png"))
        print("ok", icon)


def main():
    os.makedirs(OUT, exist_ok=True)
    for sheet, names in SHEETS.items():
        if os.path.exists(os.path.join(SRC, sheet)):
            cut_sheet(sheet, names)


if __name__ == "__main__":
    main()
