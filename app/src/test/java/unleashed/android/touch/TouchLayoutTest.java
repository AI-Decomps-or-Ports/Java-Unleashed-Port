package unleashed.android.touch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import unleashed.android.Viewport;

public class TouchLayoutTest {
    private static final float DENSITY = 2.625f;

    private static TouchLayout defaults(int w, int h, int gameWidth) {
        return TouchLayout.defaults(w, h, Viewport.fit(w, h, gameWidth, 220, false), DENSITY);
    }

    private static void assertOnScreen(TouchLayout.Bounds b, int w, int h) {
        assertTrue(b + " left", b.left() >= -0.5f);
        assertTrue(b + " top", b.top() >= -0.5f);
        assertTrue(b + " right", b.right() <= w + 0.5f);
        assertTrue(b + " bottom", b.bottom() <= h + 0.5f);
    }

    private static void assertNoOverlaps(TouchLayout.Bounds[] all) {
        for (int i = 0; i < all.length; i++) {
            for (int j = i + 1; j < all.length; j++) {
                assertFalse(all[i] + " / " + all[j], all[i].overlaps(all[j]));
            }
        }
    }

    @Test
    public void wideScreenPutsTheControlsInTheSideBars() {
        int w = 2400;
        int h = 1080;
        Viewport vp = Viewport.fit(w, h, 176, 220, false); // 864 wide, bars of 768
        TouchLayout l = TouchLayout.defaults(w, h, vp, DENSITY);
        TouchLayout.Bounds[] all = l.resolve(w, h);
        for (TouchLayout.Bounds b : all) {
            assertOnScreen(b, w, h);
        }
        assertNoOverlaps(all);
        TouchLayout.Bounds dpad = l.bounds(TouchControl.DPAD, w, h);
        assertTrue(dpad.right() <= vp.left);
        assertTrue(l.bounds(TouchControl.JUMP, w, h).left() >= vp.left + vp.width);
        assertTrue(l.bounds(TouchControl.BOOST, w, h).left() >= vp.left + vp.width);
        // Not right against the edge either: comfortably inside the bar, at thumb height.
        assertTrue(dpad.left() > 0.05f * h);
        assertTrue(dpad.cy > h * 0.5f && dpad.bottom() < h);
    }

    @Test
    public void narrowBarsPutTheControlsLowOverThePicturesCorners() {
        int w = 1920;
        int h = 1080;
        Viewport vp = Viewport.fit(w, h, 352, 220, false); // 1728 wide, bars of 96
        TouchLayout l = TouchLayout.defaults(w, h, vp, DENSITY);
        TouchLayout.Bounds[] all = l.resolve(w, h);
        for (TouchLayout.Bounds b : all) {
            assertOnScreen(b, w, h);
        }
        assertNoOverlaps(all);
        TouchLayout.Bounds dpad = l.bounds(TouchControl.DPAD, w, h);
        TouchLayout.Bounds jump = l.bounds(TouchControl.JUMP, w, h);
        assertTrue(dpad.cy > h * 0.6f);
        assertTrue(jump.cy > h * 0.7f);
        assertTrue(dpad.cx < w * 0.25f);
        assertTrue(jump.cx > w * 0.75f);
        // PAUSE in the top right corner; OK low on the right, by the thumb.
        TouchLayout.Bounds pause = l.bounds(TouchControl.PAUSE, w, h);
        TouchLayout.Bounds select = l.bounds(TouchControl.SELECT, w, h);
        assertTrue(pause.cx > w * 0.9f && pause.cy < h * 0.1f);
        assertTrue(select.cx > w * 0.6f && select.cy > h * 0.75f);
    }

    @Test
    public void unknownViewportStillGivesAUsableLayout() {
        TouchLayout l = TouchLayout.defaults(1920, 1080, null, DENSITY);
        TouchLayout.Bounds[] all = l.resolve(1920, 1080);
        assertNoOverlaps(all);
        for (TouchLayout.Bounds b : all) {
            assertOnScreen(b, 1920, 1080);
        }
    }

    @Test
    public void sizesAreCappedOnTablets() {
        // A 10" tablet: 2560x1600 at density 2; the D-pad stays at most 200dp.
        TouchLayout l = TouchLayout.defaults(2560, 1600, Viewport.fit(2560, 1600, 176, 220, false), 2f);
        assertEquals(400, l.bounds(TouchControl.DPAD, 2560, 1600).halfW * 2, 1);
        assertEquals(240, l.bounds(TouchControl.JUMP, 2560, 1600).halfW * 2, 1);
    }

    @Test
    public void saveAndLoad() {
        TouchLayout def = defaults(2400, 1080, 176);
        TouchLayout moved = def.moved(TouchControl.JUMP, 2000, 700, 2400, 1080).resized(TouchControl.DPAD, 500, 2400, 1080);
        String s = moved.serialize();
        assertTrue(s, s.startsWith("2;dpad:L"));
        TouchLayout back = TouchLayout.parse(s, defaults(1920, 1080, 352));
        assertEquals(moved, back);
        assertEquals(s, back.serialize());
    }

    @Test
    public void unreadableLayoutsFallBackToTheDefaults() {
        TouchLayout def = defaults(2400, 1080, 176);
        assertNull(TouchLayout.parse(null, def));
        assertNull(TouchLayout.parse("", def));
        assertNull(TouchLayout.parse("3;jump:R0.2:B0.3:0.2", def)); // a future version
        assertNull(TouchLayout.parse("1;nonsense", def));
        assertNull(TouchLayout.parse("1;jump:X0.2:B0.3:0.2", def));
        assertNull(TouchLayout.parse("1;jump:RNaN:B0.3:0.2", def));
        assertNull(TouchLayout.parse("1;jump:R-1:B0.3:0.2", def));
    }

    @Test
    public void missingOrUnknownControlsKeepTheirDefaults() {
        TouchLayout def = defaults(2400, 1080, 176);
        TouchLayout l = TouchLayout.parse("1;jump:R0.2000:B0.3000:0.2000;turbo:L0.1:T0.1:0.1", def);
        assertNotNull(l);
        assertEquals(new TouchLayout.Placement(true, 0.2f, true, 0.3f, 0.2f), l.get(TouchControl.JUMP));
        assertEquals(def.get(TouchControl.DPAD), l.get(TouchControl.DPAD));
        assertEquals(def.get(TouchControl.PAUSE), l.get(TouchControl.PAUSE));
    }

    @Test
    public void sizesAreClampedWhenRead() {
        TouchLayout l = TouchLayout.parse("1;jump:R0.2:B0.3:5", defaults(2400, 1080, 176));
        assertEquals(TouchControl.JUMP.maxSize, l.get(TouchControl.JUMP).size, 1e-6);
    }

    @Test
    public void positionsAreKeptFromTheNearestEdgesOnOtherScreens() {
        int w = 2400;
        int h = 1080;
        TouchLayout l = defaults(w, h, 176).moved(TouchControl.JUMP, w - 300, h - 250, w, h)
                .moved(TouchControl.DPAD, 350, h - 400, w, h);
        TouchLayout.Placement jp = l.get(TouchControl.JUMP);
        assertTrue(jp.fromRight && jp.fromBottom);
        // A 16:9 phone of the same height: same distances from the right / left and bottom edges.
        TouchLayout.Bounds j = l.bounds(TouchControl.JUMP, 1920, 1080);
        assertEquals(1920 - 300, j.cx, 0.5f);
        assertEquals(1080 - 250, j.cy, 0.5f);
        TouchLayout.Bounds d = l.bounds(TouchControl.DPAD, 1920, 1080);
        assertEquals(350, d.cx, 0.5f);
        // A smaller screen (720 high): everything scales with the short side.
        TouchLayout.Bounds small = l.bounds(TouchControl.JUMP, 1600, 720);
        assertEquals(1600 - 200, small.cx, 0.5f);
        assertEquals(720 - 250 * 720f / 1080, small.cy, 0.5f);
        assertEquals(l.bounds(TouchControl.JUMP, w, h).halfW * 720f / 1080, small.halfW, 0.5f);
    }

    @Test
    public void controlsAreKeptOnScreen() {
        int w = 1920;
        int h = 1080;
        TouchLayout l = defaults(w, h, 176).moved(TouchControl.BOOST, w + 500, -300, w, h);
        TouchLayout.Bounds b = l.bounds(TouchControl.BOOST, w, h);
        assertOnScreen(b, w, h);
        assertEquals(w - b.halfW, b.cx, 0.5f);
        assertEquals(b.halfH, b.cy, 0.5f);
        // Also when a layout from a big screen is shown on a much narrower one.
        TouchLayout.Bounds narrow = defaults(2400, 1080, 176).bounds(TouchControl.DPAD, 900, 1080);
        assertOnScreen(narrow, 900, 1080);
    }

    @Test
    public void resizingKeepsTheCentreAndTheLimits() {
        int w = 2400;
        int h = 1080;
        TouchLayout l = defaults(w, h, 176);
        TouchLayout.Bounds before = l.bounds(TouchControl.JUMP, w, h);
        TouchLayout bigger = l.resized(TouchControl.JUMP, before.halfH * 2 * 1.5f, w, h);
        TouchLayout.Bounds after = bigger.bounds(TouchControl.JUMP, w, h);
        assertEquals(before.cx, after.cx, 0.5f);
        assertEquals(before.cy, after.cy, 0.5f);
        assertEquals(before.halfH * 1.5f, after.halfH, 0.5f);
        assertEquals(TouchControl.JUMP.minSize * h / 2,
                l.resized(TouchControl.JUMP, 1, w, h).bounds(TouchControl.JUMP, w, h).halfH, 0.5f);
        assertEquals(TouchControl.DPAD.maxSize * h / 2,
                l.resized(TouchControl.DPAD, 5000, w, h).bounds(TouchControl.DPAD, w, h).halfH, 0.5f);
    }

    @Test
    public void okSitsLowOnTheRightAndIsEasyToHit() {
        int w = 2400;
        int h = 1080;
        float density = 2.625f;
        TouchLayout l = TouchLayout.defaults(w, h, Viewport.fit(w, h, 176, 220, false), density);
        TouchLayout.Bounds ok = l.bounds(TouchControl.SELECT, w, h);
        TouchLayout.Bounds jump = l.bounds(TouchControl.JUMP, w, h);
        assertTrue(ok.cx > w / 2f);
        assertTrue(ok.cy > jump.cy); // below JUMP, where the right thumb rests
        assertTrue(ok.halfH * 2 >= 52 * density); // at least the 52dp hit size
        for (TouchLayout.Bounds b : l.resolve(w, h)) {
            assertOnScreen(b, w, h);
        }
        assertNoOverlaps(l.resolve(w, h));
    }

    @Test
    public void anOldSavedLayoutGetsTheNewOkPlace() {
        TouchLayout def = TouchLayout.defaults(2400, 1080, Viewport.fit(2400, 1080, 176, 220, false), 2.625f);
        TouchLayout old = TouchLayout.parse("1;jump:R0.2000:B0.3000:0.2400;select:L0.1000:T0.0500:0.0900", def);
        assertEquals(new TouchLayout.Placement(true, 0.2f, true, 0.3f, 0.24f), old.get(TouchControl.JUMP));
        assertEquals(def.get(TouchControl.SELECT), old.get(TouchControl.SELECT));
        assertEquals(def.get(TouchControl.JUMP_LEFT), old.get(TouchControl.JUMP_LEFT));
    }
}
