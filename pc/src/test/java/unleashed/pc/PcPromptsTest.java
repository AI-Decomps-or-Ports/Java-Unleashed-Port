package unleashed.pc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.awt.event.KeyEvent;
import org.junit.After;
import org.junit.Test;
import unleashed.launcher.PrefKeys;
import unleashed.port.KeyPrompts;

/** The PC's controller defaults (X / Y jump), old saved defaults moving to them, and BUTTON PROMPTS from the live bindings. */
public class PcPromptsTest {
    @After
    public void reset() {
        KeyPrompts.enabled = false;
        KeyPrompts.source = null;
        KeyPrompts.playstation = false;
        KeyPrompts.used(KeyPrompts.KEYBOARD);
    }

    private static PcPrefs prefs() {
        try {
            return new PcPrefs(java.nio.file.Files.createTempDirectory("prompts").toFile());
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    public void xAndYJump() {
        PadMap m = PadMap.defaults();
        assertEquals(50, m.get("X"));
        assertEquals(50, m.get("Y"));
        assertEquals(50, m.get("B"));
        assertEquals(53, m.get("A"));
        assertEquals(55, m.get("LB"));
        assertEquals(57, m.get("RB"));
    }

    @Test
    public void neverChangedOldDefaultsBecomeTheNewOnes() {
        assertEquals(PadMap.defaults().serialize(), PadMap.parse(PadMap.LEGACY_DEFAULTS).serialize());
        // what the 0.3.0 KEYS & BUTTONS screen saved when only a keyboard key was changed
        String saved = "A:53,B:50,X:49,Y:51,LB:55,RB:57,LT:56,RT:53,START:-6,BACK:-7,UP:50,DOWN:56,LEFT:52,RIGHT:54";
        assertEquals(50, PadMap.parse(saved).get("X"));
    }

    @Test
    public void aCustomisedMapIsKept() {
        // the player moved boost to RB and kept X / Y as the diagonal jumps
        String custom = "A:53,B:50,X:49,Y:51,LB:55,RB:53,LT:56,RT:53,START:-6,BACK:-7,UP:50,DOWN:56,LEFT:52,RIGHT:54";
        PadMap m = PadMap.parse(custom);
        assertEquals(49, m.get("X"));
        assertEquals(51, m.get("Y"));
        assertEquals(53, m.get("RB"));
        assertEquals(custom, m.serialize());
        // and one where only X was changed
        PadMap x = PadMap.parse("A:53,B:50,X:53,Y:51,LB:55,RB:57,LT:56,RT:53,START:-6,BACK:-7,UP:50,DOWN:56,LEFT:52,RIGHT:54");
        assertEquals(53, x.get("X"));
        assertEquals(51, x.get("Y"));
    }

    @Test
    public void promptsFollowTheBindingsInUse() {
        PcPrefs prefs = prefs();
        PcPrompts p = new PcPrompts(PcKeyMap.defaults(), PadMap.defaults());
        p.reload(prefs);
        assertTrue("YOUR CONTROLS by default", KeyPrompts.enabled);
        p.keyboardUsed();
        assertEquals("key:SPACE", p.bound(KeyPrompts.KEYBOARD, 50, false)[0]);
        assertEquals("key:ENTER", p.bound(KeyPrompts.KEYBOARD, 53, false)[0]);
        // rebinding on KEYS & BUTTONS: the next text names the new key
        PcKeyMap k = PcKeyMap.defaults();
        for (int vk : Bindings.keysFor(k, 50)) k.put(vk, 0);
        k.put(KeyEvent.VK_C, 50);
        p.setKeys(k);
        assertEquals("key:C", p.bound(KeyPrompts.KEYBOARD, 50, false)[0]);
        PadMap pad = PadMap.defaults();
        pad.put("B", 0);
        pad.put("X", 0);
        pad.put("Y", 0);
        pad.put("UP", 0);
        pad.put("RB", 50);
        p.setPad(pad);
        assertEquals("pad:RB", p.bound(KeyPrompts.CONTROLLER, 50, false)[0]);
        // reload from the settings file (the game watches it): the saved maps
        prefs.putString(PrefKeys.INPUT, PrefKeys.KEYMAP, "90:50");
        prefs.putBoolean(PrefKeys.INPUT, PrefKeys.PROMPTS, false);
        p.reload(prefs);
        assertEquals("key:Z", p.bound(KeyPrompts.KEYBOARD, 50, false)[0]);
        assertFalse("ORIGINAL", KeyPrompts.enabled);
    }

    @Test
    public void buttonStyleFollowsTheControllerOrTheSetting() {
        PcPrefs prefs = prefs();
        PcPrompts p = new PcPrompts(PcKeyMap.defaults(), PadMap.defaults());
        p.reload(prefs);
        p.controllerUsed("PS5");
        assertTrue("AUTO: a PlayStation controller", KeyPrompts.playstation);
        assertEquals(KeyPrompts.CONTROLLER, KeyPrompts.device());
        p.controllerUsed("XBOXONE");
        assertFalse(KeyPrompts.playstation);
        prefs.putString(PrefKeys.INPUT, PrefKeys.BUTTON_STYLE, PrefKeys.STYLE_PLAYSTATION);
        p.reload(prefs);
        assertTrue("PLAYSTATION whatever is connected", KeyPrompts.playstation);
        prefs.putString(PrefKeys.INPUT, PrefKeys.BUTTON_STYLE, PrefKeys.STYLE_XBOX);
        p.reload(prefs);
        p.controllerUsed("PS4");
        assertFalse("XBOX whatever is connected", KeyPrompts.playstation);
    }

    @Test
    public void keyNames() {
        assertEquals("SPACE", PcPrompts.keyName(KeyEvent.VK_SPACE));
        assertEquals("ESC", PcPrompts.keyName(KeyEvent.VK_ESCAPE));
        assertEquals("NUM5", PcPrompts.keyName(KeyEvent.VK_NUMPAD5));
        assertEquals("NUMUP", PcPrompts.keyName(KeyEvent.VK_KP_UP));
        assertEquals("Q", PcPrompts.keyName(KeyEvent.VK_Q));
        assertEquals("F2", PcPrompts.keyName(KeyEvent.VK_F2));
        assertNotEquals("", PcPrompts.keyName(KeyEvent.VK_PAUSE));
    }
}
