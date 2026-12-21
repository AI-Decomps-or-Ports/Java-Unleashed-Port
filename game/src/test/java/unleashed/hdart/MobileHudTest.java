package unleashed.hdart;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

import org.junit.After;
import org.junit.Test;

/** HUD = MOBILE: the parts that need no game data (meter widths, the character-map reader, the gate). */
public class MobileHudTest {
    @After
    public void reset() {
        MobileHud.setMobile(false);
        HdArt.install(null);
    }

    @Test
    public void metersAreClampedFractions() {
        assertEquals(0, MobileHud.frac(59, 0, 484));
        assertEquals(29, MobileHud.frac(59, 242, 484));
        assertEquals(59, MobileHud.frac(59, 484, 484));
        assertEquals("over full stays full, as the Classic clip", 59, MobileHud.frac(59, 5000, 484));
        assertEquals(0, MobileHud.frac(121, -5, 100));
        assertEquals(0, MobileHud.frac(53, 3, 0));
        assertEquals(33, MobileHud.frac(53, 5, 8));
    }

    @Test
    public void timerReadsAsOnThe240x320Hud() {
        assertEquals("0 : 00 . 0", MobileHud.timeText(0));
        assertEquals("1 : 02 . 7", MobileHud.timeText(62070));
        assertEquals("0 : 31 . 80", MobileHud.timeText(31800));
        assertEquals("9 : 59 . 0", MobileHud.timeText(599000));
    }

    @Test
    public void readsPackShortArrays() {
        // long length (header bit 3), 16-bit values: 3 values
        byte[] d = {0x19, 3, 0, (byte) 0xE3, 0, 0x67, 0, (byte) 0xFF, (byte) 0xFF};
        assertArrayEquals(new short[] {227, 103, -1}, MobileHud.shortArray(d));
        // short length, byte values
        byte[] b = {0x01, 2, 5, (byte) 0xFE};
        assertArrayEquals(new short[] {5, -2}, MobileHud.shortArray(b));
        assertNull("not a short array", MobileHud.shortArray(new byte[] {0x12, 1, 0, 0, 0, 0}));
        assertNull("cut off", MobileHud.shortArray(new byte[] {0x19, 3, 0, 1}));
        assertNull(MobileHud.shortArray(null));
    }

    @Test
    public void inactiveWithoutTheJar() {
        MobileHud.setMobile(true);
        HdArt.install(null);
        assertFalse(MobileHud.active());
        assertFalse(HdArt.hiresScreen());
    }
}
