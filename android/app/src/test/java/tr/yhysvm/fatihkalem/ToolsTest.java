package tr.yhysvm.fatihkalem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** linux/tests/test_features.py: ölçme araçları. */
public class ToolsTest {

    @Test
    public void rulerSnappingAndEdgeZone() {
        Ruler r = new Ruler(500, 500);
        List<Ruler> ovs = Collections.singletonList(r);
        float[] edge = Tools.snapPoint(450, 500 - Ruler.WIDTH / 2 - 10, ovs);
        assertNotNull(edge);
        float[] q = Tools.projectOn(edge, 450, 470);
        assertEquals(500 - Ruler.WIDTH / 2, q[1], 1e-3);
        assertTrue(r.inEdgeZone(450, 500 - Ruler.WIDTH / 2 + 5));
        assertFalse(r.inEdgeZone(500, 500));
        assertTrue(r.hit(500, 500));
        r.angle = Math.toRadians(90);
        edge = Tools.snapPoint(500 - Ruler.WIDTH / 2 - 8, 480, ovs);
        assertNotNull(edge);
        q = Tools.projectOn(edge, 500 - Ruler.WIDTH / 2 - 8, 480);
        assertTrue(Math.abs(q[0] - (500 - Ruler.WIDTH / 2)) < 0.01
                || Math.abs(q[0] - (500 + Ruler.WIDTH / 2)) < 0.01);
    }

    @Test
    public void snapPointFarAwayIsNull() {
        Ruler r = new Ruler(500, 500);
        assertNull(Tools.snapPoint(500, 900, Collections.singletonList(r)));
        assertNull(Tools.snapPoint(500, 500, new ArrayList<Overlay>()));
    }

    @Test
    public void rulerRotateSnapsTo15Degrees() {
        Ruler r = new Ruler(0, 0);
        double[] rh = r.rotateHandle();
        double[] h = r.toWorld(rh[0], rh[1]);
        r.press(h[0], h[1]);
        assertEquals("rotate", r.mode);
        double a = Math.toRadians(44.2);
        r.move(Math.cos(a) * 400, Math.sin(a) * 400);
        assertEquals(45.0, Math.toDegrees(r.angle), 1e-9);
        r.release(0, 0);
        assertNull(r.mode);
    }

    @Test
    public void instrumentMoveAndClose() {
        Ruler r = new Ruler(100, 100);
        r.press(110, 100);
        assertEquals("move", r.mode);
        r.move(210, 150);
        assertEquals(200, r.cx, 1e-9);
        assertEquals(150, r.cy, 1e-9);
        r.release(210, 150);
        double[] cp = r.closePos();
        double[] c = r.toWorld(cp[0], cp[1]);
        r.press(c[0], c[1]);
        assertTrue(r.closed);
    }

    @Test
    public void setSquareAndProtractorEdges() {
        SetSquare s = new SetSquare(0, 0);
        assertEquals(3, s.snapEdges().size());
        assertTrue(s.hit(10, 10));
        assertFalse(s.hit(SetSquare.LEG, SetSquare.LEG));
        assertTrue(s.inEdgeZone(100, 5));
        Protractor p = new Protractor(0, 0);
        assertEquals(1, p.snapEdges().size());
        assertTrue(p.hit(0, -50));
        assertFalse(p.hit(0, 50));
        float[] b = p.bbox();
        assertTrue(b[0] < -Protractor.R && b[2] > Protractor.R);
    }

    @Test
    public void compassDrawsArc() {
        Compass c = new Compass(0, 0, 100);
        final List<Pt> got = new ArrayList<Pt>();
        final boolean[] done = {false};
        c.onArc = new Compass.ArcListener() {
            @Override
            public void onArc(List<Pt> points, boolean d) {
                got.clear();
                got.addAll(points);
                done[0] = d;
            }
        };
        double[] p = c.penPos();
        c.press(p[0], p[1]);
        for (int deg = 0; deg <= 180; deg += 10) {
            double a = Math.toRadians(deg);
            c.move(100 * Math.cos(a), 100 * Math.sin(a));
        }
        c.release(0, 0);
        assertTrue(done[0]);
        assertTrue(got.size() > 10);
        for (Pt q : got) assertEquals(100, Math.hypot(q.x, q.y), 0.01);
    }

    @Test
    public void compassRadiusHandle() {
        Compass c = new Compass(0, 0, 100);
        double[] rp = c.radiusPos();
        c.press(rp[0], rp[1]);
        assertEquals("radius", c.mode);
        c.move(110, 0);
        assertEquals(200, c.r, 1e-9);
        c.move(1, 0);
        assertEquals(20, c.r, 1e-9);
    }

    @Test
    public void spotlightAndMagnifier() {
        Spotlight s = new Spotlight(1000, 600);
        assertTrue(s.takesInputEverywhere() && s.hit(-5, -5));
        double[] rp = s.resizePos();
        s.press(rp[0], rp[1]);
        assertEquals("resize", s.mode);
        s.move(s.x + 10, s.y);
        assertEquals(50, s.r, 1e-9);
        Magnifier m = new Magnifier(300, 300, (Magnifier.Source) null);
        assertTrue(m.hit(300 + 170, 300));
        assertFalse(m.hit(300 + 200, 300));
        double[] cp = m.closePos();
        m.press(cp[0], cp[1]);
        assertTrue(m.closed);
    }

    @Test
    public void timerCountdownAndStopwatch() throws InterruptedException {
        TimerWidget t = new TimerWidget(0, 0);
        t.duration = 0.01;
        t.toggle();
        Thread.sleep(30);
        assertTrue(t.tick());
        assertTrue(t.finished);
        t.stopwatch = true;
        t.reset();
        t.toggle();
        Thread.sleep(20);
        assertTrue(t.nowElapsed() > 0.0);
    }

    @Test
    public void timerPresetButton() {
        TimerWidget t = new TimerWidget(0, 0);
        TimerWidget.Button three = null;
        for (TimerWidget.Button b : t.buttons()) if ("preset:3".equals(b.key)) three = b;
        assertNotNull(three);
        t.press(three.x + 5, three.y + 5);
        assertEquals(180.0, t.duration, 1e-9);
        assertNull(t.mode);
        t.press(200, 30);
        assertEquals("move", t.mode);
    }

    @Test
    public void laserTrailPrunes() {
        LaserTrail l = new LaserTrail();
        assertNull(l.bbox());
        l.add(10, 20);
        l.add(30, 40);
        float[] b = l.bbox();
        assertEquals(-10, b[0], 1e-6);
        assertEquals(60, b[3], 1e-6);
        assertTrue(l.prune());
        l.points.get(0)[2] -= 5;
        l.points.get(1)[2] -= 5;
        assertFalse(l.prune());
    }
}
