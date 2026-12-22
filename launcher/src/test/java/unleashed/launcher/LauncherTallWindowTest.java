package unleashed.launcher;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * A window taller than the launcher's 540-unit shape (a PC window or screen that isn't 16:9): the
 * background fills the whole height, the header sits at the top edge and the bottom bar at the
 * bottom edge, the rest stays in the middle; what can be clicked moves with what is drawn.
 */
public class LauncherTallWindowTest {
    /** Records how far up and down the drawing reaches. */
    static final class Reach implements Gfx {
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;

        private void y(float a, float b) {
            minY = Math.min(minY, Math.min(a, b));
            maxY = Math.max(maxY, Math.max(a, b));
        }

        @Override public void fillRect(float x, float y, float w, float h, int argb) { y(y, y + h); }
        @Override public void fillPolygon(float[] xy, int argb) { for (int i = 1; i < xy.length; i += 2) y(xy[i], xy[i]); }
        @Override public float textWidth(int font, float size, String s, float spacing) { return s.length() * (size / 2 + spacing); }
        @Override public void text(int font, float size, float x, float baseline, int argb, String s, float spacing) { y(baseline - size, baseline); }
        @Override public void pushClip(float x, float y, float w, float h) {}
        @Override public void popClip() {}
        @Override public void strokePolyline(float[] xy, boolean closed, float width, int argb) {}
        @Override public void strokeCircle(float cx, float cy, float r, float width, int argb) {}
        @Override public void fillCircle(float cx, float cy, float r, int argb) {}
        @Override public void strokeArc(float l, float t, float r, float b, float s, float w, float width, int argb) {}
        @Override public void strokeRoundRect(float l, float t, float r, float b, float radius, float width, int argb) {}
        @Override public void strokeRect(float l, float t, float r, float b, float width, int argb) {}
    }

    private static Launcher desktopLauncher() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        p.desktop = true;
        MemPrefs prefs = new MemPrefs();
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        return new Launcher(p, prefs);
    }

    private static float[][] widgets(Launcher l) {
        float[][] r = new float[l.ui.widgetCount()][];
        for (int i = 0; i < r.length; i++) r[i] = l.ui.widgetRect(i);
        return r;
    }

    @Test
    public void the540HighShapeIsDrawnAsBefore() {
        Launcher a = desktopLauncher(), b = desktopLauncher();
        a.frame(new FakeGfx(), 960, 1);
        b.frame(new FakeGfx(), 960, 540, 1);
        assertEquals(0, b.ui.top, 0);
        assertArrayEquals(widgets(a), widgets(b));
    }

    @Test
    public void aTallerWindowGetsTheHeaderAtTheTopAndTheBarAtTheBottom() {
        Launcher shaped = desktopLauncher(), tall = desktopLauncher();
        shaped.frame(new FakeGfx(), 960, 1);
        Reach reach = new Reach();
        tall.frame(reach, 960, 700, 1); // 80 units more above and below
        assertEquals(80, tall.ui.top, 0);
        assertTrue("the background reaches the top edge: " + reach.minY, reach.minY <= -80);
        assertTrue("and the bottom edge: " + reach.maxY, reach.maxY >= 620);
        float[][] a = widgets(shaped), b = widgets(tall);
        assertEquals(a.length, b.length);
        int moved = 0;
        for (int i = 0; i < a.length; i++) {
            // the bottom bar's hints and buttons go down by 80; the rest stays where it was
            float dy = a[i][1] >= 480 ? 80 : 0;
            if (dy != 0) moved++;
            assertEquals(a[i][0], b[i][0], 0);
            assertEquals(a[i][1] + dy, b[i][1], 0);
            assertEquals(a[i][3] + dy, b[i][3], 0);
        }
        assertTrue("the hint bar has clickable hints", moved >= 2);
    }

    @Test
    public void aClickOnAMovedHintLandsOnIt() {
        Launcher l = desktopLauncher(); // no game data: SET UP, its bar ends in UPDATES and REPORT BUG
        l.frame(new FakeGfx(), 960, 700, 1);
        float[][] w = widgets(l);
        float[] last = w[w.length - 1]; // REPORT BUG, drawn last, on the bottom bar
        assertTrue(last[1] >= 560);
        float cx = (last[0] + last[2]) / 2, cy = (last[1] + last[3]) / 2;
        click(l, cx, cy - 80); // where it would be in a 540-high window: nothing there now
        assertEquals(Launcher.S_SETUP, l.screen());
        click(l, cx, cy);
        assertEquals(Launcher.S_BUG_REPORT, l.screen());
    }

    private static void click(Launcher l, float x, float y) {
        l.ui.pointer(Ui.P_DOWN, x, y, true);
        l.ui.pointer(Ui.P_UP, x, y, true);
        l.frame(new FakeGfx(), 960, 700, 1);
    }
}
