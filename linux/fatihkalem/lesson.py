"""Ders dosyaları (.fkalem), PNG / PDF dışa aktarma ve otomatik kayıt.

.fkalem dosyası bir ZIP arşividir:
    ders.json          sayfalar, çizgiler, metinler, dolgular, görseller
    gorseller/<özet>   kullanılan arka plan ve kütüphane görselleri
Böylece ders başka bir tahtada (USB bellekle) aynen açılabilir.
"""

import hashlib
import json
import os
import tempfile
import time
import zipfile

import cairo

from .config import data_home
from .ink import Stroke
from .render import render_scene
from .scene import Book, FillItem, History, LibraryItem, Scene, TextItem

FORMAT_VERSION = 1
EXTENSION = ".fkalem"


def lessons_dir():
    d = os.path.join(data_home(), "Dersler")
    os.makedirs(d, exist_ok=True)
    return d


def autosave_dir():
    d = os.path.join(data_home(), "Otomatik Kayıt")
    os.makedirs(d, exist_ok=True)
    return d


def _images_cache():
    d = os.path.join(data_home(), "ders-gorselleri")
    os.makedirs(d, exist_ok=True)
    return d


# ------------------------------------------------------------ serileştirme --

def _stroke_dict(s):
    return {"p": [[round(x, 1), round(y, 1), round(p, 2)] for x, y, p in s.points],
            "c": [round(v, 4) for v in s.color], "w": s.width, "h": s.height,
            "t": s.tip, "r": s.rotation, "hl": s.highlighter}


class LessonError(ValueError):
    """Ders dosyası bozuk ya da desteklenmiyor."""


# Kötü niyetli / bozuk dosyalara karşı sınırlar.
MAX_JSON_BYTES = 64 * 1024 * 1024
MAX_IMAGE_BYTES = 64 * 1024 * 1024
MAX_TOTAL_IMAGE_BYTES = 512 * 1024 * 1024
MAX_COORD = 1e6


def _num(v, default=None, lo=-MAX_COORD, hi=MAX_COORD):
    if isinstance(v, bool) or not isinstance(v, (int, float)) or v != v:
        if default is None:
            raise LessonError("sayı bekleniyordu")
        return default
    return float(min(hi, max(lo, v)))


def _color(v):
    if not isinstance(v, (list, tuple)) or len(v) < 3:
        raise LessonError("renk bozuk")
    return tuple(_num(c, 0.0, 0.0, 1.0) for c in v[:3])


def _point(p, with_pressure):
    if not isinstance(p, (list, tuple)) or len(p) < 2:
        raise LessonError("nokta bozuk")
    x, y = _num(p[0]), _num(p[1])
    if not with_pressure:
        return (x, y)
    pr = _num(p[2], 0.5, 0.0, 1.0) if len(p) > 2 else 0.5
    return (x, y, pr)


def _list(v):
    if not isinstance(v, list):
        raise LessonError("liste bekleniyordu")
    return v


def _stroke_from(d):
    pts = [_point(p, True) for p in _list(d.get("p", []))]
    if not pts:
        return None
    w = _num(d.get("w"), 2.0, 0.5, 500.0)
    h = _num(d.get("h"), w, 0.5, 500.0)
    tip = d.get("t", "ellipse")
    if tip not in ("ellipse", "rect"):
        tip = "ellipse"
    return Stroke(pts, _color(d.get("c")), w, h, tip, _num(d.get("r"), 0.0, -360.0, 360.0),
                  bool(d.get("hl", False)))


def _text_from(t):
    text = t.get("text")
    if not isinstance(text, str) or not text:
        return None
    return TextItem(text, _num(t.get("x")), _num(t.get("y")),
                    _num(t.get("size"), 32.0, 4.0, 1000.0), _color(t.get("color")))


def _fill_from(f):
    pts = [_point(p, False) for p in _list(f.get("points", []))]
    if len(pts) < 3:
        return None
    return FillItem(pts, _color(f.get("color")), _num(f.get("alpha"), 0.45, 0.0, 1.0))


def _library_from(i, image_path):
    path = image_path(i.get("path"))
    if not path:
        return None
    return LibraryItem(path, _num(i.get("x")), _num(i.get("y")),
                       _num(i.get("w"), 100.0, 1.0, MAX_COORD),
                       _num(i.get("h"), 100.0, 1.0, MAX_COORD),
                       _num(i.get("a"), 0.0, -3600.0, 3600.0))


def _items(d, key, make):
    seq = d.get(key, [])
    if not isinstance(seq, list):
        raise LessonError("'%s' liste değil" % key)
    out = []
    for raw in seq:
        if not isinstance(raw, dict):
            raise LessonError("'%s' öğesi bozuk" % key)
        item = make(raw)
        if item is not None:
            out.append(item)
    return out


def _scene_dict(scene, image_ref):
    return {
        "strokes": [_stroke_dict(s) for s in scene.strokes],
        "texts": [{"text": t.text, "x": t.x, "y": t.y, "size": t.size,
                   "color": list(t.color)} for t in scene.texts],
        "fills": [{"points": [list(p) for p in f.points], "color": list(f.color),
                   "alpha": f.alpha} for f in scene.fills],
        "backgrounds": [image_ref(p) for p in scene.backgrounds],
        "library": [{"path": image_ref(i.path), "x": i.x, "y": i.y, "w": i.width,
                     "h": i.height, "a": i.angle} for i in scene.library],
        "curtain": list(scene.curtain) if scene.curtain is not None else None,
    }


def _scene_from(d, image_path):
    """Sözlükten sahne kurar; tüm değerleri doğrular (bozuk dosya açılışta
    temiz bir hata verir, sonradan çizim/silgi/otomatik kayıtta değil)."""
    if not isinstance(d, dict):
        raise LessonError("sayfa bozuk")
    curtain = d.get("curtain")
    if curtain:
        if not isinstance(curtain, (list, tuple)) or len(curtain) != 4:
            raise LessonError("perde bozuk")
        curtain = tuple(_num(v) for v in curtain)
    else:
        curtain = None
    backgrounds = d.get("backgrounds", [])
    if not isinstance(backgrounds, list):
        raise LessonError("arka planlar bozuk")
    return Scene(
        strokes=_items(d, "strokes", _stroke_from),
        texts=_items(d, "texts", _text_from),
        fills=_items(d, "fills", _fill_from),
        backgrounds=[p for p in (image_path(b) for b in backgrounds) if p],
        library=_items(d, "library", lambda i: _library_from(i, image_path)),
        curtain=curtain,
    )


# Aynı görselin özeti her otomatik kayıtta yeniden hesaplanmasın.
_digest_cache = {}


def _file_digest(src):
    st = os.stat(src)
    key = (src, st.st_mtime_ns, st.st_size)
    digest = _digest_cache.get(key)
    if digest is None:
        h = hashlib.sha1()
        with open(src, "rb") as f:
            for block in iter(lambda: f.read(1 << 20), b""):
                h.update(block)
        digest = h.hexdigest()[:16]
        if len(_digest_cache) > 512:
            _digest_cache.clear()
        _digest_cache[key] = digest
    return digest


_COMPRESSED = {".png", ".jpg", ".jpeg", ".gif", ".webp"}


def _current_umask():
    """Süreç genelindeki umask'ı değiştirmeden okur (iş parçacığı güvenli)."""
    try:
        with open("/proc/self/status") as f:
            for line in f:
                if line.startswith("Umask:"):
                    return int(line.split()[1], 8)
    except (OSError, ValueError):
        pass
    return 0o022


def snapshot(book):
    """Kaydetmek için kitabın değişmez anlık görüntüsü (başka iş parçacığına
    güvenle verilebilir; sahneler ve çizgiler değiştirilemez nesnelerdir)."""
    return ([h.scene for h in book.pages], book.index)


def save_lesson(path, book, width, height):
    if not path.endswith(EXTENSION):
        path += EXTENSION
    scenes, index = book if isinstance(book, tuple) else snapshot(book)
    images = {}

    def image_ref(src):
        if src in images:
            return images[src]
        try:
            digest = _file_digest(src)
        except OSError:
            images[src] = None
            return None
        name = "gorseller/%s%s" % (digest, os.path.splitext(src)[1].lower() or ".png")
        images[src] = name
        return name

    data = {"format": FORMAT_VERSION, "program": "Fatih Kalem", "width": width,
            "height": height, "current": index,
            "pages": [_scene_dict(s, image_ref) for s in scenes]}
    fd, tmp = tempfile.mkstemp(suffix=EXTENSION, dir=os.path.dirname(os.path.abspath(path)))
    os.close(fd)
    try:
        with zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED) as z:
            z.writestr("ders.json", json.dumps(data, ensure_ascii=False))
            written = set()
            for src, name in images.items():
                if not name or name in written:
                    continue      # aynı içerik iki yoldan gelmiş olabilir
                written.add(name)
                ext = os.path.splitext(name)[1]
                comp = zipfile.ZIP_STORED if ext in _COMPRESSED else zipfile.ZIP_DEFLATED
                z.write(src, name, compress_type=comp)
        os.chmod(tmp, 0o666 & ~_current_umask())   # mkstemp 0600 açar
        os.replace(tmp, path)
    finally:
        if os.path.exists(tmp):
            os.unlink(tmp)
    return path


def _extract_image(z, info, cache, budget):
    """Görseli içeriğinin özetiyle adlandırıp önbelleğe atomik olarak yazar.

    Ad dosyadaki addan değil içerikten türetilir: böylece hazırlanmış bir
    dosya başka derslerin görsellerinin yerine geçemez."""
    if info.file_size > MAX_IMAGE_BYTES or info.file_size > budget[0]:
        raise LessonError("görsel çok büyük")
    ext = os.path.splitext(info.filename)[1].lower()
    if not ext or len(ext) > 6 or not ext[1:].isalnum():
        ext = ".png"
    fd, tmp = tempfile.mkstemp(dir=cache, prefix=".parca-")
    try:
        h = hashlib.sha1()
        size = 0
        with z.open(info) as src, os.fdopen(fd, "wb") as dst:
            for block in iter(lambda: src.read(1 << 20), b""):
                size += len(block)
                if size > MAX_IMAGE_BYTES:
                    raise LessonError("görsel çok büyük")
                h.update(block)
                dst.write(block)
        budget[0] -= size
        target = os.path.join(cache, h.hexdigest()[:16] + ext)
        if os.path.exists(target):
            os.utime(target)          # kullanıldı: temizlikte silinmesin
        else:
            os.chmod(tmp, 0o644)
            os.replace(tmp, target)
        return target
    finally:
        if os.path.exists(tmp):
            os.unlink(tmp)


def prune_image_cache(max_age_days=180):
    """Uzun süredir hiçbir dersin kullanmadığı görselleri siler."""
    cache = _images_cache()
    limit = time.time() - max_age_days * 86400
    for name in os.listdir(cache):
        p = os.path.join(cache, name)
        try:
            if os.path.getmtime(p) < limit:
                os.unlink(p)
        except OSError:
            pass


def load_lesson(path):
    """(Book, (genişlik, yükseklik)) döndürür. Bozuk dosyada LessonError."""
    cache = _images_cache()
    try:
        with zipfile.ZipFile(path) as z:
            info = z.getinfo("ders.json")
            if info.file_size > MAX_JSON_BYTES:
                raise LessonError("ders.json çok büyük")
            try:
                data = json.loads(z.read(info).decode("utf-8"))
            except RecursionError:
                raise LessonError("ders.json bozuk")
            if not isinstance(data, dict):
                raise LessonError("ders.json bozuk")
            extracted = {}
            budget = [MAX_TOTAL_IMAGE_BYTES]
            for zi in z.infolist():
                name = zi.filename
                if name.startswith("gorseller/") and not name.endswith("/") \
                        and name not in extracted:
                    extracted[name] = _extract_image(z, zi, cache, budget)
    except (zipfile.BadZipFile, KeyError, UnicodeDecodeError, json.JSONDecodeError) as e:
        raise LessonError(str(e))

    def image_path(ref):
        return extracted.get(ref) if isinstance(ref, str) else None

    pages = data.get("pages", [])
    if not isinstance(pages, list):
        raise LessonError("sayfalar bozuk")
    book = Book()
    book.pages = []
    for page in pages[:Book.MAX_PAGES]:
        h = History()
        h.scene = _scene_from(page, image_path)
        book.pages.append(h)
    if not book.pages:
        book.pages = [History()]
    current = data.get("current", 0)
    if not isinstance(current, int) or isinstance(current, bool):
        current = 0
    book.index = min(max(0, current), len(book.pages) - 1)
    w, h = data.get("width", 0), data.get("height", 0)
    size = (w if isinstance(w, int) else 0, h if isinstance(h, int) else 0)
    return book, size


# ----------------------------------------------------------- dışa aktarma --

def export_png(path, scene, width, height, pictures, background=(1, 1, 1)):
    if not path.lower().endswith(".png"):
        path += ".png"
    surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, width, height)
    cr = cairo.Context(surf)
    if background is not None:
        cr.set_source_rgb(*background)
        cr.paint()
    render_scene(cr, scene, width, height, pictures)
    surf.write_to_png(path)
    return path


def export_pdf(path, scenes, width, height, pictures, background=(1, 1, 1)):
    """Her sahne bir PDF sayfası olur (piksel = punto)."""
    if not path.lower().endswith(".pdf"):
        path += ".pdf"
    surf = cairo.PDFSurface(path, width, height)
    surf.set_metadata(cairo.PDF_METADATA_CREATOR, "Fatih Kalem")
    surf.set_metadata(cairo.PDF_METADATA_TITLE, "Fatih Kalem dersi")
    cr = cairo.Context(surf)
    for scene in scenes:
        if background is not None:
            cr.set_source_rgb(*background)
            cr.paint()
        cr.save()
        render_scene(cr, scene, width, height, pictures)
        cr.restore()
        cr.show_page()
    surf.finish()
    return path


def default_name(ext):
    return time.strftime("Ders %Y-%m-%d %H.%M") + ext


def autosave(book, width, height, keep=30, name=None):
    """Otomatik kayıt klasörüne yazar.

    Her ders kendi dosyasına yazılır (`name`): aynı dakikada başlayan yeni
    bir ders eskisinin üzerine yazamaz. Ad verilmezse saniyeli, benzersiz bir
    ad üretilir. En yeni `keep` dosya tutulur. `book` bir Book ya da
    snapshot() çıktısı olabilir. Dönüş: (yol, ad) ya da boşsa None.
    """
    scenes = book[0] if isinstance(book, tuple) else [h.scene for h in book.pages]
    if all(s.is_empty() for s in scenes):
        return None
    d = autosave_dir()
    if not name:
        base = time.strftime("Otomatik %Y-%m-%d %H.%M.%S")
        name, n = base + EXTENSION, 2
        while os.path.exists(os.path.join(d, name)):
            name, n = "%s (%d)%s" % (base, n, EXTENSION), n + 1
    path = os.path.join(d, name)
    save_lesson(path, book, width, height)
    files = sorted((f for f in os.listdir(d) if f.endswith(EXTENSION)),
                   key=lambda f: os.path.getmtime(os.path.join(d, f)))
    for old in files[:-keep]:
        if old == name:
            continue
        try:
            os.unlink(os.path.join(d, old))
        except OSError:
            pass
    return path, name
