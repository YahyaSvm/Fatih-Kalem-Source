package tr.yhysvm.fatihkalem;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Değiştirilemez sahne anlık görüntüsü (scene.py). Listeler değiştirilemez;
 * yeni durum withXxx(...) ile üretilir (Python: scene.replace(...)).
 */
public final class Scene {
    public final List<Stroke> strokes;
    public final List<String> backgrounds;   // dosya yolları (en sonuncusu üstte)
    public final List<LibraryItem> library;
    private final float[] curtain;           // (x, y, w, h) açık alan ya da null
    public final List<TextItem> texts;
    public final List<FillItem> fills;

    public Scene() {
        this(null, null, null, null, null, null);
    }

    public Scene(Collection<Stroke> strokes) {
        this(strokes, null, null, null, null, null);
    }

    public Scene(Collection<Stroke> strokes, Collection<String> backgrounds,
                 Collection<LibraryItem> library, float[] curtain,
                 Collection<TextItem> texts, Collection<FillItem> fills) {
        this.strokes = frozen(strokes);
        this.backgrounds = frozen(backgrounds);
        this.library = frozen(library);
        this.curtain = curtain == null ? null : curtain.clone();
        this.texts = frozen(texts);
        this.fills = frozen(fills);
    }

    // Zaten değiştirilemez listeleri kopyalamadan paylaşır.
    private Scene(List<Stroke> s, List<String> b, List<LibraryItem> l, float[] c,
                  List<TextItem> t, List<FillItem> f, boolean shared) {
        strokes = s;
        backgrounds = b;
        library = l;
        curtain = c;
        texts = t;
        fills = f;
    }

    private static <T> List<T> frozen(Collection<T> c) {
        if (c == null || c.isEmpty()) return Collections.emptyList();
        return Collections.unmodifiableList(new ArrayList<T>(c));
    }

    /** Perde açık alanı (x, y, w, h) ya da null. Kopya döner. */
    public float[] curtain() {
        return curtain == null ? null : curtain.clone();
    }

    public boolean hasCurtain() {
        return curtain != null;
    }

    public Scene withStrokes(Collection<Stroke> s) {
        return new Scene(frozen(s), backgrounds, library, curtain, texts, fills, true);
    }

    /** strokes + extra (Python: sc.strokes + tuple(extra)) */
    public Scene plusStrokes(Collection<Stroke> extra) {
        List<Stroke> all = new ArrayList<Stroke>(strokes.size() + extra.size());
        all.addAll(strokes);
        all.addAll(extra);
        return new Scene(Collections.unmodifiableList(all), backgrounds, library, curtain,
                texts, fills, true);
    }

    public Scene withBackgrounds(Collection<String> b) {
        return new Scene(strokes, frozen(b), library, curtain, texts, fills, true);
    }

    public Scene withLibrary(Collection<LibraryItem> l) {
        return new Scene(strokes, backgrounds, frozen(l), curtain, texts, fills, true);
    }

    public Scene withCurtain(float[] c) {
        return new Scene(strokes, backgrounds, library, c == null ? null : c.clone(), texts,
                fills, true);
    }

    public Scene withTexts(Collection<TextItem> t) {
        return new Scene(strokes, backgrounds, library, curtain, frozen(t), fills, true);
    }

    public Scene withFills(Collection<FillItem> f) {
        return new Scene(strokes, backgrounds, library, curtain, texts, frozen(f), true);
    }

    public boolean isEmpty() {
        return strokes.isEmpty() && backgrounds.isEmpty() && library.isEmpty()
                && curtain == null && texts.isEmpty() && fills.isEmpty();
    }

    public Scene cleared() {
        return new Scene();
    }

    // ------------------------------------------------- çokgen yardımcıları --

    public static boolean pointInPolygon(float x, float y, List<Pt> poly) {
        boolean inside = false;
        int n = poly.size();
        int j = n - 1;
        for (int i = 0; i < n; i++) {
            double xi = poly.get(i).x, yi = poly.get(i).y;
            double xj = poly.get(j).x, yj = poly.get(j).y;
            double d = yj - yi;
            if (d == 0) d = 1e-9;
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / d + xi) inside = !inside;
            j = i;
        }
        return inside;
    }

    public static double polygonArea(List<Pt> poly) {
        double a = 0.0;
        int n = poly.size();
        for (int i = 0; i < n; i++) {
            Pt p = poly.get(i), q = poly.get((i + 1) % n);
            a += (double) p.x * q.y - (double) q.x * p.y;
        }
        return Math.abs(a) / 2.0;
    }
}
