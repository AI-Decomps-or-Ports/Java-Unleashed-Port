package unleashed.advance.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import unleashed.advance.physics.Buttons;

/** Keys and frame timing (no game files needed). */
public class SessionTest {
    @Test
    public void keysMapToButtons() {
        assertEquals(Buttons.JUMP, Keys.bitsFor(50) & 0x7F);
        assertEquals(Buttons.JUMP, Keys.bitsFor(-1) & 0x7F);
        assertEquals(Buttons.JUMP | Buttons.LEFT, Keys.bitsFor(49) & 0x7F);
        assertEquals(Buttons.JUMP | Buttons.RIGHT, Keys.bitsFor(51) & 0x7F);
        assertEquals(Buttons.BOOST, Keys.bitsFor(53) & 0x7F);
        assertEquals(Buttons.BOOST, Keys.bitsFor(-5) & 0x7F);
        assertEquals(Buttons.DOWN, Keys.bitsFor(56) & 0x7F);
        assertEquals(Buttons.DOWN | Buttons.RIGHT, Keys.bitsFor(57) & 0x7F);
        assertEquals(Buttons.LEFT, Keys.bitsFor(52) & 0x7F);
        assertEquals(Buttons.RIGHT, Keys.bitsFor(-4) & 0x7F);
        assertTrue((Keys.bitsFor(-7) & Keys.SOFT_RIGHT) != 0);
        assertEquals(0, Keys.bitsFor(35)); // # is never a game key here
    }

    @Test
    public void aShortTapStillCountsOnce() {
        Keys k = new Keys();
        k.event(50, true);
        k.event(50, false);
        assertEquals(Buttons.JUMP, k.poll() & 0x7F);
        assertEquals(0, k.poll() & 0x7F);
    }

    @Test
    public void twoKeysForOneButtonKeepItHeld() {
        Keys k = new Keys();
        k.event(54, true);
        k.event(-4, true);
        k.event(54, false);
        assertEquals(Buttons.RIGHT, k.poll() & 0x7F);
        k.event(-4, false);
        assertEquals(0, k.poll() & 0x7F);
    }
}
