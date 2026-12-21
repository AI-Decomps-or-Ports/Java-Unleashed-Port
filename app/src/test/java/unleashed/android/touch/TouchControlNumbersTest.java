package unleashed.android.touch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import unleashed.android.Viewport;
import unleashed.android.input.MidpKeys;

/** The touch buttons show the keypad numbers the game's own texts name, and the Werehog's 1 and 3 exist. */
public class TouchControlNumbersTest {
    @Test
    public void buttonsAreLabelledWithTheGamesNumbers() {
        assertEquals("2", TouchControl.JUMP.label());
        assertEquals("5", TouchControl.BOOST.label());
        assertEquals("1", TouchControl.JUMP_LEFT.label());
        assertEquals("3", TouchControl.JUMP_RIGHT.label());
        assertEquals(MidpKeys.KEY_NUM1, TouchControl.JUMP_LEFT.midpCode);
        assertEquals(MidpKeys.KEY_NUM3, TouchControl.JUMP_RIGHT.midpCode);
        assertTrue(TouchControl.JUMP_LEFT.werehogOnly && TouchControl.JUMP_RIGHT.werehogOnly);
        assertTrue(!TouchControl.JUMP.werehogOnly && !TouchControl.BOOST.werehogOnly);
    }

    @Test
    public void werehogButtonsSitNearJumpAndOnScreen() {
        int w = 2400, h = 1080;
        Viewport vp = Viewport.fit(w, h, 176, 220, false);
        TouchLayout l = TouchLayout.defaults(w, h, vp, 2.75f);
        TouchLayout.Bounds jump = l.bounds(TouchControl.JUMP, w, h);
        for (TouchControl c : new TouchControl[] {TouchControl.JUMP_LEFT, TouchControl.JUMP_RIGHT}) {
            TouchLayout.Bounds b = l.bounds(c, w, h);
            assertTrue(c + " on the right half", b.cx > w / 2f);
            assertTrue(c + " near JUMP", Math.hypot(b.cx - jump.cx, b.cy - jump.cy) < 0.5f * h);
            assertTrue(c + " not over JUMP", !b.overlaps(jump));
        }
    }
}
