package tr.yhysvm.fatihkalem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** linux/tests/test_core.py'deki ekran gerektirmeyen testler. */
public class CoreTest {
    private static final int BLUE = Styles.rgb(0, 0, 1);
    private static final int BLACK = Styles.rgb(0, 0, 0);

    static Stroke lineStroke(float x0, float y0, float x1, float y1) {
        return lineStroke(x0, y0, x1, y1, 3);
    }

    static Stroke lineStroke(float x0, float y0, float x1, float y1, float w) {
        return new Stroke(Ink.densify(Arrays.asList(new Pt(x0, y0, 0.5f), new Pt(x1, y1, 0.5f))),
                BLUE, w, w);
    }

    static float minX(Stroke s) {
        float m = Float.POSITIVE_INFINITY;
        for (Pt p : s.points) m = Math.min(m, p.x);
        return m;
    }

    static float maxX(Stroke s) {
        float m = Float.NEGATIVE_INFINITY;
        for (Pt p : s.points) m = Math.max(m, p.x);
        return m;
    }

    // ---------------------------------------------------------- mürekkep

    @Test
    public void densifySpacing() {
        List<Pt> pts = Ink.densify(Arrays.asList(new Pt(0, 0, 0.5f), new Pt(100, 0, 0.5f)));
        assertEquals(0f, pts.get(0).x, 0);
        assertEquals(100f, pts.get(pts.size() - 1).x, 0);
        for (int i = 1; i < pts.size(); i++) {
            assertTrue(pts.get(i).x - pts.get(i - 1).x <= 2.0 + 1e-5);
        }
    }

    @Test
    public void eraserSplitsStrokeInTwo() {
        Stroke s = lineStroke(0, 100, 400, 100);
        Eraser.Result r = new Eraser(20, 32).erase(Collections.singletonList(s),
                Collections.singletonList(new Pt(200, 100)));
        assertTrue(r.changed);
        assertNotNull(r.dirty);
        assertEquals(2, r.strokes.size());
        assertTrue(maxX(r.strokes.get(0)) < 200 - 5);
        assertTrue(minX(r.strokes.get(1)) > 200 + 5);
    }

    @Test
    public void eraserMissesFarStroke() {
        Stroke s = lineStroke(0, 100, 400, 100);
        Eraser.Result r = new Eraser(20, 32).erase(Collections.singletonList(s),
                Collections.singletonList(new Pt(200, 400)));
        assertFalse(r.changed);
        assertEquals(1, r.strokes.size());
        assertSame(s, r.strokes.get(0));
    }

    @Test
    public void eraserRemovesWholeSmallStroke() {
        Stroke s = lineStroke(195, 100, 205, 100);
        Eraser.Result r = new Eraser(50, 83).erase(Collections.singletonList(s),
                Collections.singletonList(new Pt(200, 100)));
        assertTrue(r.changed);
        assertTrue(r.strokes.isEmpty());
    }

    @Test
    public void interpolateCentersHasNoGaps() {
        List<Pt> cs = Ink.interpolateCenters(new Pt(0, 0), new Pt(100, 0), 4);
        Pt last = cs.get(cs.size() - 1);
        assertEquals(100f, last.x, 0);
        assertEquals(0f, last.y, 0);
        assertTrue(cs.size() >= 25);
    }

    @Test
    public void convexHullOfSquare() {
        float[][] h = Ink.convexHull(new float[][]{{0, 0}, {1, 0}, {1, 1}, {0, 1}, {0.5f, 0.5f}, {0, 0}});
        assertEquals(4, h.length);
    }

    // ------------------------------------------------------------ geçmiş

    @Test
    public void historyUndoRedo() {
        History h = new History();
        Scene s1 = h.scene.withStrokes(Collections.singletonList(lineStroke(0, 0, 10, 10)));
        h.commit(s1);
        Scene s2 = s1.withCurtain(new float[]{10, 10, 100, 100});
        h.commit(s2);
        assertTrue(h.canUndo() && !h.canRedo());
        assertTrue(h.undo());
        assertSame(s1, h.scene);
        assertTrue(h.undo());
        assertTrue(h.scene.isEmpty());
        assertFalse(h.undo());
        assertTrue(h.redo());
        assertSame(s1, h.scene);
        h.commit(s1.withStrokes(new ArrayList<Stroke>()));
        assertFalse(h.canRedo());
    }

    @Test
    public void historyLimit() {
        History h = new History(5);
        for (int i = 0; i < 20; i++) {
            h.commit(new Scene(Collections.singletonList(lineStroke(i, 0, i + 1, 0))));
        }
        int n = 0;
        while (h.undo()) n++;
        assertEquals(5, n);
    }

    @Test
    public void historyRollbackLeavesNoRedo() {
        History h = new History();
        Scene s1 = new Scene(Collections.singletonList(lineStroke(0, 0, 10, 0)));
        h.commit(s1);
        assertTrue(h.rollback());
        assertTrue(h.scene.isEmpty());
        assertFalse(h.canRedo());
        assertFalse(h.rollback());
    }

    @Test
    public void sameSceneCommitIsIgnored() {
        History h = new History();
        h.commit(h.scene);
        assertFalse(h.canUndo());
    }

    @Test
    public void libraryItemHitAndRotation() {
        LibraryItem it = new LibraryItem("x.png", 100, 100, 200, 100);
        assertTrue(it.contains(200, 150));
        assertFalse(it.contains(90, 90));
        it.angle = 90;
        // 90 derece dönünce yükseklik yatay olur: (200, 60) içeride kalır
        assertTrue(it.contains(200, 60));
        assertFalse(it.contains(110, 150));
        assertTrue(it.sameGeometry(it.copy()));
    }

    @Test
    public void bookPages() {
        Book b = new Book();
        assertEquals(1, b.size());
        assertTrue(b.newPage());
        assertEquals(1, b.index);
        assertTrue(b.go(0));
        assertFalse(b.go(0));
        assertFalse(b.go(5));
        b.current().commit(new Scene(Collections.singletonList(lineStroke(0, 0, 10, 0))));
        assertFalse(b.isEmpty());
        b.deletePage();
        assertEquals(1, b.size());
        assertTrue(b.isEmpty());
        while (b.newPage()) { /* doldur */ }
        assertEquals(Book.MAX_PAGES, b.size());
        b.reset();
        assertEquals(1, b.size());
        assertEquals(0, b.index);
    }

    @Test
    public void polygonHelpers() {
        List<Pt> sq = Arrays.asList(new Pt(0, 0), new Pt(10, 0), new Pt(10, 10), new Pt(0, 10));
        assertTrue(Scene.pointInPolygon(5, 5, sq));
        assertFalse(Scene.pointInPolygon(15, 5, sq));
        assertEquals(100.0, Scene.polygonArea(sq), 1e-9);
    }

    @Test
    public void textAndFillMoved() {
        TextItem t = new TextItem("ab\ncd", 10, 10, 20, BLACK).moved(5, 5, 2f, new Pt(0, 0));
        assertEquals(25f, t.x, 1e-4);
        assertEquals(40f, t.size, 1e-4);
        FillItem f = new FillItem(Arrays.asList(new Pt(0, 0), new Pt(10, 0), new Pt(0, 10)), BLACK)
                .moved(1, 2);
        float[] bb = f.bbox();
        assertEquals(1f, bb[0], 0);
        assertEquals(12f, bb[3], 0);
        assertEquals(0.45f, f.alpha, 0);
    }

    // ----------------------------------------------------------- renkler

    @Test
    public void colorHex() {
        assertEquals("#00009D", Styles.rgbToHex(Styles.hexToRgb("#FF00009D")));   // orijinal #AARRGGBB
        assertEquals("#123456", Styles.rgbToHex(Styles.hexToRgb("#123456")));
        assertEquals("#00009D", Styles.rgbToHex(Styles.hexToRgb("bozuk")));
    }

    @Test
    public void originalPaletteAndSizes() {
        assertEquals(Styles.rgb(0, 0, 157 / 255.0), Styles.PALETTE[Styles.STYLOGRAPH][2]);
        assertEquals(Styles.rgb(1, 0, 1), Styles.PALETTE[Styles.HIGHLIGHTER][1]);
        assertTrue(Arrays.equals(new float[]{22, 22}, Styles.INK_SIZES[Styles.MARKER][6]));
        assertTrue(Arrays.equals(new float[]{30, 60}, Styles.INK_SIZES[Styles.HIGHLIGHTER][6]));
        assertTrue(Arrays.equals(new float[]{0.75f, 2.25f}, Styles.INK_SIZES[Styles.STYLOGRAPH][1]));
        assertTrue(Arrays.equals(new int[]{0, 1, 2, 3, 5, 10, 22}, Styles.SHAPE_SIZES));
        assertEquals(Styles.PALETTE[Styles.MARKER][2], Styles.colorFor(Styles.MARKER, 9, null));
        assertEquals(Styles.rgb255(1, 2, 3), Styles.colorFor(Styles.MARKER, 7, Styles.rgb255(1, 2, 3)));
    }

    // ---------------------------------------------------------- şekiller

    @Test
    public void arrowHasHead() {
        List<Stroke> r = Styles.arrow(new Pt(0, 0), new Pt(100, 0), BLACK, 5);
        assertEquals(1, r.size());
        Stroke s = r.get(0);
        float minY = Float.POSITIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (Pt p : s.points) {
            minY = Math.min(minY, p.y);
            maxY = Math.max(maxY, p.y);
        }
        assertEquals(100f, maxX(s), 1e-3);
        assertTrue(minY < -5 && maxY > 5);      // iki kanat
    }

    @Test
    public void dashLineSegments() {
        List<Stroke> segs = Styles.dashLine(new Pt(0, 0), new Pt(200, 0), BLACK, 5);  // parça ~20 px
        assertTrue(segs.size() >= 5 && segs.size() <= 6);
        for (Stroke s : segs) assertTrue(maxX(s) - minX(s) <= 20.01);
        // çizgi bir parçayla başlar ve uç noktaya kadar ulaşır
        assertEquals(0f, minX(segs.get(0)), 1e-3);
        assertEquals(200f, maxX(segs.get(segs.size() - 1)), 1e-3);
    }

    @Test
    public void dashLineShortIsVisible() {
        assertEquals(1, Styles.dashLine(new Pt(0, 0), new Pt(8, 0), BLACK, 5).size());
    }

    @Test
    public void zeroLengthArrowIsEmpty() {
        assertTrue(Styles.arrow(new Pt(5, 5), new Pt(5, 5), BLACK, 5).isEmpty());
    }

    @Test
    public void triangleClosed() {
        Stroke s = Styles.triangle(new Pt(0, 0), new Pt(100, 0), new Pt(50, 80), BLACK, 3).get(0);
        Pt a = s.points.get(0), b = s.points.get(s.points.size() - 1);
        assertEquals(a.x, b.x, 1e-4);
        assertEquals(a.y, b.y, 1e-4);
    }

    @Test
    public void penImageNamesExist() {
        File dir = new File("../../linux/data/images");
        if (!dir.isDirectory()) dir = new File("../linux/data/images");
        if (!dir.isDirectory()) return;   // kaynak ağacı yoksa atla
        int[] styles = {Styles.MARKER, Styles.STYLOGRAPH, Styles.HIGHLIGHTER};
        for (int style : styles) {
            for (int no = 1; no < 8; no++) {
                String name = Styles.penImageName(style, no).toLowerCase();
                assertTrue(name, new File(dir, name + ".png").exists());
            }
            String np = Styles.penImageName(style, 1, true).toLowerCase();
            assertTrue(np, new File(dir, np + ".png").exists());
        }
    }

    // ----------------------------------------------------------- tanıma

    static List<Pt> polyline(double[][] corners, int perEdge) {
        List<Pt> out = new ArrayList<Pt>();
        for (int i = 0; i < corners.length - 1; i++) {
            for (int k = 0; k < perEdge; k++) {
                double t = (double) k / perEdge;
                out.add(new Pt(corners[i][0] + (corners[i + 1][0] - corners[i][0]) * t,
                        corners[i][1] + (corners[i + 1][1] - corners[i][1]) * t, 0.5));
            }
        }
        double[] l = corners[corners.length - 1];
        out.add(new Pt(l[0], l[1], 0.5));
        return out;
    }

    @Test
    public void recognizesLine() {
        Recognize.Shape s = Recognize.recognize(polyline(new double[][]{{0, 0}, {200, 3}}, 50));
        assertNotNull(s);
        assertEquals(Recognize.LINE, s.kind);
    }

    @Test
    public void recognizesRectangle() {
        Recognize.Shape s = Recognize.recognize(polyline(
                new double[][]{{0, 0}, {200, 0}, {200, 100}, {0, 100}, {0, 0}}, 40));
        assertNotNull(s);
        assertEquals(Recognize.POLYGON, s.kind);
        assertEquals(4, s.points.size());
    }

    @Test
    public void recognizesCircle() {
        List<Pt> pts = new ArrayList<Pt>();
        for (int i = 0; i <= 120; i++) {
            double a = 2 * Math.PI * i / 120;
            pts.add(new Pt(300 + 100 * Math.cos(a), 300 + 100 * Math.sin(a), 0.5));
        }
        Recognize.Shape s = Recognize.recognize(pts);
        assertNotNull(s);
        assertEquals(Recognize.ELLIPSE, s.kind);
        assertEquals(100f, s.rx, 1f);
        Stroke st = new Stroke(pts, BLACK, 3, 3);
        assertEquals(1, Recognize.recognizedStrokes(st).size());
    }

    @Test
    public void openCurveNotRecognized() {
        assertNull(Recognize.recognize(polyline(new double[][]{{0, 0}, {100, 100}, {200, 0}}, 30)));
    }

    @Test
    public void patternsAndArrow() {
        Stroke s = lineStroke(0, 0, 300, 0);
        assertTrue(Recognize.dashed(s).size() > 3);
        assertTrue(Recognize.dotted(s).size() > 10);
        assertEquals(2, Recognize.withArrow(s).size());
        assertEquals(1, Recognize.withArrow(lineStroke(5, 5, 5, 5)).size());
        List<Pt> many = new ArrayList<Pt>();
        for (int i = 0; i < 4000; i++) many.add(new Pt(i * 0.5f, 0, 0.5f));
        List<Stroke> parts = Recognize.chunk(new Stroke(many, BLACK, 3, 3));
        assertEquals(3, parts.size());
        assertTrue(Recognize.smooth(many).size() > 2);
    }
}
