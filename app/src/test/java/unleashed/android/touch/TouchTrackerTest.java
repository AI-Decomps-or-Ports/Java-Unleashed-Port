package unleashed.android.touch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import unleashed.android.Viewport;
import unleashed.android.input.MidpKeys;

public class TouchTrackerTest {
    private static final int W = 2400;
    private static final int H = 1080;

    private final List<String> sent = new ArrayList<>();
    private final List<TouchControl> pressed = new ArrayList<>();
    private final TouchTracker t = new TouchTracker((code, down) -> sent.add((down ? "+" : "-") + MidpKeys.name(code)));
    private TouchLayout.Bounds dpad;
    private TouchLayout.Bounds jump;
    private TouchLayout.Bounds boost;
    private TouchLayout.Bounds pause;

    @Before
    public void setUp() {
        TouchLayout layout = TouchLayout.defaults(W, H, Viewport.fit(W, H, 176, 220, false), 2.625f);
        t.setBounds(layout.resolve(W, H), 52 * 2.625f);
        t.setListener(new TouchTracker.Listener() {
            @Override
            public void onPressed(TouchControl control) {
                pressed.add(control);
            }

            @Override
            public void onChanged() {
            }
        });
        dpad = layout.bounds(TouchControl.DPAD, W, H);
        jump = layout.bounds(TouchControl.JUMP, W, H);
        boost = layout.bounds(TouchControl.BOOST, W, H);
        pause = layout.bounds(TouchControl.PAUSE, W, H);
    }

    private List<String> sent(String... s) {
        return Arrays.asList(s);
    }

    @Test
    public void dpadAndButtonHeldAtOnce() {
        t.pointerDown(0, dpad.cx + dpad.halfW * 0.7f, dpad.cy); // right
        t.pointerDown(1, jump.cx, jump.cy);
        assertEquals(sent("+Right", "+2"), sent);
        assertTrue(t.isPressed(TouchControl.DPAD));
        assertTrue(t.isPressed(TouchControl.JUMP));
        assertEquals(DpadDirections.RIGHT, t.dpadDirections());

        t.pointerUp(0); // as ACTION_POINTER_UP for the D-pad finger
        assertEquals(sent("+Right", "+2", "-Right"), sent);
        assertTrue(t.isPressed(TouchControl.JUMP));
        assertFalse(t.isPressed(TouchControl.DPAD));
        t.pointerUp(1);
        assertEquals(sent("+Right", "+2", "-Right", "-2"), sent);
    }

    @Test
    public void dpadSlidesThroughDiagonalsWithoutLifting() {
        t.pointerDown(5, dpad.cx + 60, dpad.cy); // right
        t.pointerMove(5, dpad.cx + 60, dpad.cy - 60); // up-right
        t.pointerMove(5, dpad.cx, dpad.cy - 60); // up
        t.pointerMove(5, dpad.cx - 60, dpad.cy - 60); // up-left
        t.pointerMove(5, dpad.cx, dpad.cy); // dead zone
        assertEquals(sent("+Right", "+Up", "-Right", "+Left", "-Up", "-Left"), sent);
        assertEquals(0, t.dpadDirections());
        t.pointerUp(5);
        assertEquals(6, sent.size());
    }

    @Test
    public void dpadFingerKeepsTheDpadWhenItSlidesOff() {
        t.pointerDown(0, dpad.cx - 60, dpad.cy); // left
        t.pointerMove(0, dpad.cx - dpad.halfW * 3, dpad.cy); // far off to the left: still left
        assertEquals(sent("+Left"), sent);
        // Over to the buttons: it stays a D-pad finger (now pointing right), it doesn't press JUMP.
        t.pointerMove(0, jump.cx, dpad.cy);
        assertEquals(sent("+Left", "-Left", "+Right"), sent);
        assertFalse(t.isPressed(TouchControl.JUMP));
    }

    @Test
    public void slidingOffAButtonReleasesItAndOntoAnotherPressesThat() {
        t.pointerDown(3, jump.cx, jump.cy);
        t.pointerMove(3, boost.cx, boost.cy);
        t.pointerMove(3, W / 2f, H / 2f); // off everything
        assertEquals(sent("+2", "-2", "+5", "-5"), sent);
        assertEquals(Arrays.asList(TouchControl.JUMP, TouchControl.BOOST), pressed);
        t.pointerUp(3);
        assertEquals(4, sent.size());
    }

    @Test
    public void fingerFromEmptySpaceCanSlideOntoAButton() {
        t.pointerDown(2, W / 2f, H / 2f);
        assertTrue(sent.isEmpty());
        t.pointerMove(2, jump.cx, jump.cy);
        assertEquals(sent("+2"), sent);
    }

    @Test
    public void twoFingersOnOneButtonDontReleaseEachOther() {
        t.pointerDown(0, jump.cx - 10, jump.cy);
        t.pointerDown(1, jump.cx + 10, jump.cy);
        t.pointerUp(0);
        assertEquals(sent("+2"), sent);
        assertTrue(t.isPressed(TouchControl.JUMP));
        t.pointerUp(1);
        assertEquals(sent("+2", "-2"), sent);
    }

    @Test
    public void cancelReleasesEverything() {
        t.pointerDown(0, dpad.cx + 60, dpad.cy + 60); // down-right
        t.pointerDown(1, boost.cx, boost.cy);
        t.pointerDown(2, pause.cx, pause.cy);
        t.cancelAll();
        List<String> ups = new ArrayList<>(sent.subList(4, sent.size()));
        Collections.sort(ups);
        assertEquals(sent("+Down", "+Right", "+5", "+Right soft"), sent.subList(0, 4));
        assertEquals(sent("-5", "-Down", "-Right", "-Right soft"), ups);
        assertFalse(t.anyFinger());
        // Stray ups and moves after a cancel do nothing.
        t.pointerUp(1);
        t.pointerMove(0, jump.cx, jump.cy);
        assertEquals(8, sent.size());
    }

    @Test
    public void hitAreasAreLargerThanTheDrawnShapes() {
        // Just outside JUMP's drawn circle, on the side away from BOOST.
        assertEquals(TouchControl.JUMP, t.hit(jump.cx + jump.halfW * 1.2f, jump.cy, true));
        assertEquals(TouchControl.DPAD, t.hit(dpad.cx - dpad.halfW * 1.3f, dpad.cy, true));
        // PAUSE is small but its hit area is at least 52dp across.
        assertEquals(TouchControl.PAUSE, t.hit(pause.cx, pause.cy + 52 * 2.625f / 2 - 2, true));
        assertNull(t.hit(W / 2f, H / 2f, true));
        assertNull(t.hit(dpad.cx, dpad.cy, false));
    }

    @Test
    public void overlappingHitAreasGoToTheNearerControl() {
        float mx = (jump.cx + boost.cx) / 2;
        float my = (jump.cy + boost.cy) / 2;
        // Just on JUMP's side of the middle point, and just on BOOST's side.
        assertEquals(TouchControl.JUMP, t.hit(mx + (jump.cx - mx) * 0.3f, my + (jump.cy - my) * 0.3f, true));
        assertEquals(TouchControl.BOOST, t.hit(mx + (boost.cx - mx) * 0.3f, my + (boost.cy - my) * 0.3f, true));
    }

    @Test
    public void newLayoutReleasesHeldKeys() {
        t.pointerDown(0, jump.cx, jump.cy);
        t.setBounds(TouchLayout.defaults(1920, 1080, null, 2).resolve(1920, 1080), 100);
        assertEquals(sent("+2", "-2"), sent);
        assertFalse(t.isPressed(TouchControl.JUMP));
    }

    @Test
    public void allButtonsSendTheirKeys() {
        TouchLayout.Bounds select = TouchLayout.defaults(W, H, Viewport.fit(W, H, 176, 220, false), 2.625f)
                .bounds(TouchControl.SELECT, W, H);
        t.pointerDown(0, jump.cx, jump.cy);
        t.pointerDown(1, boost.cx, boost.cy);
        t.pointerDown(2, pause.cx, pause.cy);
        t.pointerDown(3, select.cx, select.cy);
        assertEquals(sent("+2", "+5", "+Right soft", "+Left soft"), sent);
    }

    @Test
    public void werehogButtonsOnlyWorkWhileTheWerehogIsPlayed() {
        TouchLayout l = TouchLayout.defaults(W, H, Viewport.fit(W, H, 176, 220, false), 2.625f);
        TouchLayout.Bounds one = l.bounds(TouchControl.JUMP_LEFT, W, H);
        TouchLayout.Bounds three = l.bounds(TouchControl.JUMP_RIGHT, W, H);
        t.pointerDown(0, one.cx, one.cy);
        assertTrue(sent.isEmpty()); // hidden: nothing under the finger
        t.pointerUp(0);
        t.setWerehog(true);
        t.pointerDown(0, one.cx, one.cy);
        t.pointerDown(1, three.cx, three.cy);
        t.pointerDown(2, jump.cx, jump.cy);
        assertEquals(sent("+1", "+3", "+2"), sent);
        sent.clear();
        t.setWerehog(false); // stage over: his buttons let go, the others stay held
        assertEquals(sent("-1", "-3"), sent);
        assertTrue(t.isPressed(TouchControl.JUMP));
        assertFalse(t.isPressed(TouchControl.JUMP_LEFT));
    }
}
