package unleashed.android.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import org.junit.Test;

import java.util.Map;

public class KeyMapTest {
    @Test
    public void defaultsMatchTheGame() {
        KeyMap m = KeyMap.defaults();
        assertEquals(MidpKeys.KEY_NUM2, m.get(KeyEvent.KEYCODE_DPAD_UP));
        assertEquals(MidpKeys.KEY_NUM8, m.get(KeyEvent.KEYCODE_DPAD_DOWN));
        assertEquals(MidpKeys.KEY_NUM4, m.get(KeyEvent.KEYCODE_DPAD_LEFT));
        assertEquals(MidpKeys.KEY_NUM6, m.get(KeyEvent.KEYCODE_DPAD_RIGHT));
        assertEquals(MidpKeys.KEY_NUM5, m.get(KeyEvent.KEYCODE_BUTTON_A));
        assertEquals(MidpKeys.KEY_NUM2, m.get(KeyEvent.KEYCODE_BUTTON_B));
        assertEquals(MidpKeys.SOFT_LEFT, m.get(KeyEvent.KEYCODE_BUTTON_START));
        assertEquals(MidpKeys.SOFT_RIGHT, m.get(KeyEvent.KEYCODE_BUTTON_SELECT));
        assertEquals(MidpKeys.SOFT_RIGHT, m.get(KeyEvent.KEYCODE_BACK));
        for (int i = 0; i <= 9; i++) {
            assertEquals(MidpKeys.KEY_NUM0 + i, m.get(KeyEvent.KEYCODE_0 + i));
        }
    }

    @Test
    public void everyDefaultIsAGameKey() {
        for (Map.Entry<Integer, Integer> e : KeyMap.defaults().entries().entrySet()) {
            assertTrue("key " + e.getKey(), MidpKeys.isValid(e.getValue()));
        }
    }

    @Test
    public void volumeKeysAreLeftToTheSystem() {
        KeyMap m = KeyMap.defaults();
        assertFalse(m.contains(KeyEvent.KEYCODE_VOLUME_UP));
        assertFalse(m.contains(KeyEvent.KEYCODE_VOLUME_DOWN));
        assertEquals(0, m.get(KeyEvent.KEYCODE_VOLUME_UP));
    }

    @Test
    public void serializeRoundTrips() {
        KeyMap m = KeyMap.defaults();
        m.put(KeyEvent.KEYCODE_BUTTON_X, MidpKeys.KEY_NUM7);
        m.put(KeyEvent.KEYCODE_BUTTON_Y, 0);
        KeyMap back = KeyMap.parse(m.serialize());
        assertEquals(m, back);
        assertEquals(MidpKeys.KEY_NUM7, back.get(KeyEvent.KEYCODE_BUTTON_X));
        assertFalse(back.contains(KeyEvent.KEYCODE_BUTTON_Y));
    }

    @Test
    public void parseSkipsJunkAndBlankMeansDefaults() {
        assertEquals(KeyMap.defaults(), KeyMap.parse(null));
        assertEquals(KeyMap.defaults(), KeyMap.parse("  "));
        KeyMap m = KeyMap.parse("96:53, x:1,97:1234,,19:-1,nonsense");
        assertEquals(MidpKeys.KEY_NUM5, m.get(96));
        assertEquals(0, m.get(97));
        assertEquals(MidpKeys.UP, m.get(19));
        assertEquals(2, m.entries().size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void putRejectsUnknownCodes() {
        new KeyMap().put(KeyEvent.KEYCODE_A, 1234);
    }

    @Test
    public void midpCodesAreTheGameOnes() {
        assertTrue(MidpKeys.isValid(MidpKeys.SOFT_RIGHT));
        assertTrue(MidpKeys.isValid(MidpKeys.KEY_POUND));
        assertFalse(MidpKeys.isValid(-8));
        assertFalse(MidpKeys.isValid(0));
        assertEquals("5", MidpKeys.name(MidpKeys.KEY_NUM5));
        assertEquals("Right soft", MidpKeys.name(MidpKeys.SOFT_RIGHT));
    }
}
