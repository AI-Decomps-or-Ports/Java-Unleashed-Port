package unleashed.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.After;
import org.junit.Test;
import unleashed.advance.stage.GameVariant;

/** STYLE's change-over: its timing and state (no game files needed). */
public class StyleSweepTest {
    @After
    public void ownStyle() {
        StyleSwitch.setStyle(null);
    }

    /** About half a second, as approved (0.45 to 0.6 s). */
    @Test
    public void lengthIsAboutHalfASecond() {
        assertTrue(StyleSweep.SWEEP_MS >= 450 && StyleSweep.SWEEP_MS <= 600);
    }

    /** The style is set at once (editing goes on in it); the picture waits until the new pictures are made. */
    @Test
    public void styleAtOncePictureWhenReady() {
        StyleSweep s = new StyleSweep();
        int n = s.begin(GameVariant.MOBILE);
        assertEquals(GameVariant.MOBILE, StyleSwitch.style());
        assertTrue(s.preparing());
        assertTrue(s.active(0));
        // however long the pictures take, the front stays put (the old picture shows everywhere)
        for (long t : new long[] {0, 100, 5000}) {
            assertEquals(0f, s.progress(t), 0);
            assertEquals(0, s.swept(t, 30));
            assertTrue(s.front(t, 100, 900, 16) <= 100);
        }
        assertFalse("another sweep's number", s.ready(n + 1, 1000));
        assertTrue(s.ready(n, 1000));
        assertFalse(s.preparing());
        assertFalse("only once", s.ready(n, 1000));
        assertEquals(0f, s.progress(1000), 0);
        assertEquals(0.5f, s.progress(1000 + StyleSweep.SWEEP_MS / 2), 0.01f);
        assertTrue(s.active(1000 + StyleSweep.SWEEP_MS - 1));
        assertFalse("over by itself", s.active(1000 + StyleSweep.SWEEP_MS));
        assertEquals(1f, s.progress(1000 + StyleSweep.SWEEP_MS), 0);
    }

    /** The front moves in whole tiles, never back, from the view's left to past its right. */
    @Test
    public void wholeTilesLeftToRight() {
        for (int tile : new int[] {16, 20}) {
            StyleSweep s = new StyleSweep();
            s.ready(s.begin(GameVariant.MOBILE), 0);
            int left = -37, right = 1203, last = Integer.MIN_VALUE, steps = 0;
            assertTrue("starts at the left", s.front(0, left, right, tile) <= left);
            for (long t = 0; t <= StyleSweep.SWEEP_MS + 5; t++) {
                int f = s.front(t, left, right, tile);
                assertEquals("on a tile's edge", 0, Math.floorMod(f, tile));
                assertTrue("never back", f >= last);
                if (last != Integer.MIN_VALUE && f != last) {
                    assertEquals("one column a step", tile, f - last);
                    steps++;
                }
                last = f;
            }
            int c0 = Math.floorDiv(left, tile), c1 = -Math.floorDiv(-right, tile);
            assertEquals("every column of the view once", c1 - c0, steps);
            assertTrue("ends past the right", last >= right);
        }
    }

    /** Swept columns: 0 at the start, every one at the end, each about the same time. */
    @Test
    public void sweptColumns() {
        StyleSweep s = new StyleSweep();
        s.ready(s.begin(GameVariant.CLASSIC), 50);
        assertEquals(0, s.swept(50, 40));
        assertEquals(20, s.swept(50 + StyleSweep.SWEEP_MS / 2, 40), 1);
        assertEquals(40, s.swept(50 + StyleSweep.SWEEP_MS - 1, 40));
        assertEquals("over: all", 40, s.swept(50 + StyleSweep.SWEEP_MS + 1000, 40));
    }

    /** Any input ends it at once: the new style everywhere, as an instant switch; a late "ready" starts nothing. */
    @Test
    public void inputFinishesAtOnce() {
        StyleSweep s = new StyleSweep();
        int n = s.begin(GameVariant.MOBILE);
        assertTrue(s.ready(n, 0));
        assertTrue(s.active(100));
        assertTrue(s.finish());
        assertFalse(s.active(100));
        assertEquals(1f, s.progress(100), 0);
        assertTrue("the front past the view: all new", s.front(100, 0, 640, 16) >= 640);
        assertFalse("nothing to end now", s.finish());
        // input while the pictures are being made: the sweep never starts
        int m = s.begin(null);
        assertTrue(s.finish());
        assertFalse(s.ready(m, 200));
        assertFalse(s.active(200));
    }

    /** A second switch mid-sweep goes straight to its own target: one sweep, from where the style then was. */
    @Test
    public void retargetMidSweep() {
        StyleSweep s = new StyleSweep();
        int a = s.begin(GameVariant.MOBILE);
        s.ready(a, 0);
        assertTrue(s.active(200));
        int b = s.begin(null);
        assertNotEquals(a, b);
        assertNull("the style is the new target at once", StyleSwitch.style());
        assertEquals(GameVariant.MOBILE, s.from());
        assertNull(s.to());
        assertTrue("waits for the new pictures", s.preparing());
        assertEquals(0, s.swept(250, 10));
        assertFalse("the first sweep can't come back", s.ready(a, 260));
        assertTrue(s.ready(b, 260));
        assertTrue(s.active(260 + StyleSweep.SWEEP_MS - 1));
        assertFalse(s.active(260 + StyleSweep.SWEEP_MS));
        assertNull(StyleSwitch.style());
    }

    /** However it ends (by itself, by input, or retargeted), the state is what an instant switch leaves. */
    @Test
    public void finalStateEqualsAnInstantSwitch() {
        GameVariant[][] cases = {{null, GameVariant.MOBILE}, {GameVariant.MOBILE, null}, {null, GameVariant.CLASSIC}};
        for (GameVariant[] c : cases) {
            StyleSwitch.setStyle(c[1]);
            GameVariant instant = StyleSwitch.style();
            boolean instantOther = StyleSwitch.other();
            for (int end = 0; end < 3; end++) {
                StyleSwitch.setStyle(c[0]);
                StyleSweep s = new StyleSweep();
                if (end == 2) s.ready(s.begin(c[0] == null ? GameVariant.MOBILE : null), 0); // a sweep the other way first
                s.ready(s.begin(c[1]), 10);
                if (end == 0) assertFalse(s.active(10 + StyleSweep.SWEEP_MS));
                else s.finish();
                assertEquals(instant, StyleSwitch.style());
                assertEquals(instantOther, StyleSwitch.other());
                assertFalse(s.active(10_000));
            }
        }
    }

    /** The sparkles: the same for a column, changing column to column, along the edge and inside it. */
    @Test
    public void sparkles() {
        int h = 200;
        Set<String> patterns = new HashSet<>();
        int total = 0;
        for (int col = -20; col < 60; col++) {
            int[][] a = StyleSweep.sparkles(col, h), b = StyleSweep.sparkles(col, h);
            StringBuilder key = new StringBuilder();
            assertEquals(a.length, b.length);
            for (int i = 0; i < a.length; i++) {
                assertEquals(a[i][0], b[i][0]);
                assertEquals(a[i][1], b[i][1]);
                assertEquals(a[i][2], b[i][2]);
                int x = a[i][0], l = -StyleSweep.EDGE_LEFT - StyleSweep.SPARK, r = StyleSweep.EDGE.length - StyleSweep.EDGE_LEFT;
                assertTrue("just beside the edge, never on it: " + x, x >= l - 2 && x <= l || x >= r && x <= r + 2);
                assertTrue("along it", a[i][1] >= -StyleSweep.SPARK / 2 && a[i][1] < h);
                assertTrue(a[i][2] >= 0 && a[i][2] < StyleSweep.SPARKS.length);
                key.append(a[i][0]).append(',').append(a[i][1]).append(',').append(a[i][2]).append(';');
            }
            total += a.length;
            patterns.add(key.toString());
        }
        assertTrue("they twinkle: many patterns", patterns.size() > 40);
        assertTrue("most slots have one", total > 80 * (h / StyleSweep.SPARK_STEP) / 2);
        assertTrue("a tiny edge: one slot at most", StyleSweep.sparkles(3, 0).length <= 1);
    }

    /** Our own shapes: the launcher's colours only, whole pixels (fully on or see-through, no fading). */
    @Test
    public void ownPixelShapes() {
        Set<Integer> palette = new HashSet<>();
        for (int c : new int[] {0xFF020662, 0xFFF8EA04, 0xFFFDF24C, 0xFFB4EDFF, 0xFFFFFFFF}) palette.add(c);
        for (int c : StyleSweep.EDGE) assertTrue(palette.contains(c));
        for (int k = 0; k < StyleSweep.SPARKS.length; k++) {
            int[] px = StyleSweep.spark(k);
            assertEquals(StyleSweep.SPARK * StyleSweep.SPARK, px.length);
            for (int v : px) assertTrue(v == 0 || palette.contains(v));
            // symmetric stars
            for (int y = 0; y < StyleSweep.SPARK; y++) {
                for (int x = 0; x < StyleSweep.SPARK; x++) assertEquals(px[x + y * StyleSweep.SPARK], px[(StyleSweep.SPARK - 1 - x) + y * StyleSweep.SPARK]);
            }
        }
    }

    /** The chime: ours, short, at the effects volume, silent at 0 %. */
    @Test
    public void chime() {
        assertNull(StyleSweep.chime(0));
        assertNull(StyleSweep.chimeBytes(0));
        short[] full = StyleSweep.chime(100), half = StyleSweep.chime(50);
        assertEquals(StyleSweep.RATE * 150 / 1000, full.length, StyleSweep.RATE / 100);
        int pf = 0, ph = 0;
        for (short v : full) pf = Math.max(pf, Math.abs(v));
        for (short v : half) ph = Math.max(ph, Math.abs(v));
        assertTrue(pf > 3000);
        assertEquals(pf / 2.0, ph, pf * 0.02);
        assertEquals("no click at the start", 0, full[0]);
        assertEquals(full.length * 2, StyleSweep.chimeBytes(100).length);
        assertEquals("clamped", pf, peak(StyleSweep.chime(250)));
    }

    private static int peak(short[] s) {
        int p = 0;
        for (short v : s) p = Math.max(p, Math.abs(v));
        return p;
    }
}
