package unleashed.android.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.view.KeyEvent;

import org.junit.After;
import org.junit.Test;

import unleashed.port.KeyPrompts;

/** Android's controller defaults (X / Y jump), old saved defaults moving to them, and BUTTON PROMPTS from the key map in use. */
public class AndroidPromptsTest {
    @After
    public void reset() {
        KeyPrompts.enabled = false;
        KeyPrompts.source = null;
        KeyPrompts.playstation = false;
        KeyPrompts.used(KeyPrompts.KEYBOARD);
    }

    @Test
    public void xAndYJump() {
        KeyMap m = KeyMap.defaults();
        assertEquals(MidpKeys.KEY_NUM2, m.get(KeyEvent.KEYCODE_BUTTON_X));
        assertEquals(MidpKeys.KEY_NUM2, m.get(KeyEvent.KEYCODE_BUTTON_Y));
        assertEquals(MidpKeys.KEY_NUM2, m.get(KeyEvent.KEYCODE_BUTTON_B));
        assertEquals("the phone's keypad digits stay", MidpKeys.KEY_NUM1, m.get(KeyEvent.KEYCODE_1));
        assertEquals(MidpKeys.KEY_NUM3, m.get(KeyEvent.KEYCODE_NUMPAD_3));
    }

    @Test
    public void neverChangedOldDefaultsBecomeTheNewOnesAndCustomMapsAreKept() {
        assertEquals(KeyMap.defaults(), KeyMap.parse(KeyMap.legacyDefaults().serialize()));
        KeyMap custom = KeyMap.legacyDefaults();
        custom.put(KeyEvent.KEYCODE_BUTTON_R1, MidpKeys.KEY_NUM5);
        KeyMap back = KeyMap.parse(custom.serialize());
        assertEquals(custom, back);
        assertEquals(MidpKeys.KEY_NUM1, back.get(KeyEvent.KEYCODE_BUTTON_X));
    }

    @Test
    public void promptsFollowTheMapInUse() {
        KeyMap[] inUse = {KeyMap.defaults()};
        AndroidPrompts p = new AndroidPrompts(() -> inUse[0]);
        assertEquals("pad:A", p.bound(KeyPrompts.CONTROLLER, 53, false)[0]);
        assertEquals("pad:B", p.bound(KeyPrompts.CONTROLLER, 50, false)[0]);
        assertEquals("pad:LEFT", p.bound(KeyPrompts.CONTROLLER, 52, false)[0]);
        assertEquals("pad:START", p.bound(KeyPrompts.CONTROLLER, -6, false)[0]);
        assertEquals("key:SPACE", p.bound(KeyPrompts.KEYBOARD, 50, false)[0]);
        assertEquals("key:ENTER", p.bound(KeyPrompts.KEYBOARD, 53, false)[0]);
        assertEquals("touch:classic:jump", p.bound(KeyPrompts.TOUCH, 50, false)[0]);
        p.setRound(true);
        assertEquals("touch:round:were-boost", p.bound(KeyPrompts.TOUCH, 53, true)[0]);
        assertNull("Sonic's DAY layout has no diagonal buttons", p.bound(KeyPrompts.TOUCH, 49, false));
        // a changed map (ControllerInput.setKeyMap): the next text names it
        KeyMap m = KeyMap.defaults();
        m.put(KeyEvent.KEYCODE_BUTTON_A, 0);
        m.put(KeyEvent.KEYCODE_BUTTON_R2, 0);
        m.put(KeyEvent.KEYCODE_BUTTON_R1, MidpKeys.KEY_NUM5);
        inUse[0] = m;
        assertEquals("pad:RB", p.bound(KeyPrompts.CONTROLLER, 53, false)[0]);
    }

    @Test
    public void buttonStyle() {
        AndroidPrompts p = new AndroidPrompts(KeyMap::defaults);
        p.setStyle("auto");
        p.controllerUsed(0x054C, "Wireless Controller");
        assertTrue(KeyPrompts.playstation);
        assertEquals(KeyPrompts.CONTROLLER, KeyPrompts.device());
        p.controllerUsed(0x045E, "Xbox Wireless Controller");
        assertFalse(KeyPrompts.playstation);
        p.setStyle("playstation");
        assertTrue(KeyPrompts.playstation);
        p.setStyle("xbox");
        p.controllerUsed(0x054C, "DualSense Wireless Controller");
        assertFalse(KeyPrompts.playstation);
        p.touchUsed();
        assertEquals(KeyPrompts.TOUCH, KeyPrompts.device());
    }

    @Test
    public void names() {
        assertEquals("LB", AndroidPrompts.padName(KeyEvent.KEYCODE_BUTTON_L1));
        assertEquals("BACK", AndroidPrompts.padName(KeyEvent.KEYCODE_BUTTON_SELECT));
        assertNull(AndroidPrompts.padName(KeyEvent.KEYCODE_SPACE));
        assertEquals("NUM7", AndroidPrompts.keyName(KeyEvent.KEYCODE_NUMPAD_7));
        assertEquals("W", AndroidPrompts.keyName(KeyEvent.KEYCODE_W));
        assertEquals("UP", AndroidPrompts.keyName(KeyEvent.KEYCODE_DPAD_UP));
        assertNull(AndroidPrompts.keyName(KeyEvent.KEYCODE_BUTTON_A));
    }
}
