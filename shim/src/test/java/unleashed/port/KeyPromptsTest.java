package unleashed.port;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Test;

/**
 * BUTTON PROMPTS: the texts that name the phone's keys name the player's own controls, per device, switching
 * with the device used last and with changed bindings; ORIGINAL keeps the game's texts. The test texts are
 * made up in the game's style (no game text here).
 */
public class KeyPromptsTest {
    @After
    public void reset() {
        KeyPrompts.enabled = false;
        KeyPrompts.source = null;
        KeyPrompts.playstation = false;
        KeyPrompts.used(KeyPrompts.KEYBOARD);
        TouchHints.werehogInPlay = false;
    }

    /** The text with each glyph written as [name]. */
    static String shown(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (KeyPrompts.isGlyph(c)) b.append('[').append(KeyPrompts.glyphName(c)).append(']');
            else b.append(c);
        }
        return b.toString();
    }

    private static void on(int device) {
        KeyPrompts.enabled = true;
        KeyPrompts.source = DefaultControls.SOURCE;
        KeyPrompts.used(device);
    }

    @Test
    public void offByDefaultAndOriginalKeepsTheText() {
        assertFalse("nothing turned it on in this JVM", KeyPrompts.enabled);
        assertEquals("Press 5 now", KeyPrompts.text(63, "Press 5 now"));
        KeyPrompts.source = DefaultControls.SOURCE;
        assertEquals("ORIGINAL: the game's own text", "Press 5 now", KeyPrompts.text(63, "Press 5 now"));
        assertEquals("BACK", KeyPrompts.softKey("BACK", false));
        assertEquals("5 >>", KeyPrompts.keyText("5 >>"));
    }

    @Test
    public void onlyTheTextsThatNameKeysChange() {
        on(KeyPrompts.KEYBOARD);
        assertEquals("Level 5", KeyPrompts.text(79, "Level 5"));
        assertTrue(KeyPrompts.namesKeys(63));
        assertTrue(KeyPrompts.namesKeys(185));
        assertTrue(KeyPrompts.namesKeys(196));
        assertFalse(KeyPrompts.namesKeys(197));
    }

    @Test
    public void keyboardNamesKeys() {
        on(KeyPrompts.KEYBOARD);
        assertEquals("Press [key:ENTER] now", shown(KeyPrompts.text(63, "Press 5 now")));
        assertEquals("Go left: [key:LEFT]\nHop: [key:SPACE]\nDash: [key:ENTER]",
                shown(KeyPrompts.text(185, "Go left: 4 or D-pad left\nHop: 2 or D-pad up\nDash: 5 or OK")));
        assertEquals("Hold [key:DOWN] \nthen let go", shown(KeyPrompts.text(186, "Hold 7/8/9 or \nD-pad down \nthen let go")));
        assertEquals("Press [key:DOWN] to duck", shown(KeyPrompts.text(191, "Press 7/8/9 to duck")));
        assertEquals("[key:Q] NEXT", shown(KeyPrompts.softKey("NEXT", true)));
        assertEquals("[key:ESC] BACK", shown(KeyPrompts.softKey("BACK", false)));
        assertEquals("[key:ENTER] >>", shown(KeyPrompts.keyText("5 >>")));
    }

    @Test
    public void controllerNamesButtons() {
        on(KeyPrompts.CONTROLLER);
        assertEquals("Press [pad:A] now", shown(KeyPrompts.text(63, "Press 5 now")));
        assertEquals("Hop: [pad:B]", shown(KeyPrompts.text(185, "Hop: 2 or D-pad up")));
        assertEquals("Go left: [pad:LEFT]", shown(KeyPrompts.text(185, "Go left: 4 or D-pad left")));
        // X and Y jump now: nothing is bound to 1 / 3, so the diagonal is its two directions
        assertEquals("Press [pad:LEFT]+[pad:B] or [pad:RIGHT]+[pad:B] to hop sideways",
                shown(KeyPrompts.text(190, "Press 1 or 3 to hop sideways")));
        assertEquals("Ball left: [pad:LB]", shown(KeyPrompts.text(186, "Ball left: 7")));
        assertEquals("[pad:START] NEXT", shown(KeyPrompts.softKey("NEXT", true)));
    }

    @Test
    public void touchNamesTheTouchButtons() {
        on(KeyPrompts.TOUCH);
        assertEquals("Press [touch:classic:boost] now", shown(KeyPrompts.text(63, "Press 5 now")));
        assertEquals("Go left: [touch:classic:dpad-left]", shown(KeyPrompts.text(185, "Go left: 4 or D-pad left")));
        // the Werehog's texts: his layout, with his own diagonal buttons
        assertEquals("Press [touch:classic:were-jump1] or [touch:classic:were-jump3]",
                shown(KeyPrompts.text(194, "Press 1 or 3")));
        assertEquals("[touch:classic:pause] BACK", shown(KeyPrompts.softKey("BACK", false)));
    }

    @Test
    public void theLastDeviceUsedDecidesLive() {
        on(KeyPrompts.KEYBOARD);
        assertEquals("Press [key:ENTER]", shown(KeyPrompts.text(63, "Press 5")));
        KeyPrompts.used(KeyPrompts.CONTROLLER);
        assertEquals("Press [pad:A]", shown(KeyPrompts.text(63, "Press 5")));
        KeyPrompts.used(KeyPrompts.TOUCH);
        assertEquals("Press [touch:classic:boost]", shown(KeyPrompts.text(63, "Press 5")));
        KeyPrompts.used(KeyPrompts.KEYBOARD);
        assertEquals("Press [key:ENTER]", shown(KeyPrompts.text(63, "Press 5")));
        KeyPrompts.enabled = false;
        assertEquals("Press 5", KeyPrompts.text(63, "Press 5"));
    }

    /** A source over a changeable table, as the apps' are (they read the map in use each time). */
    static final class Table implements KeyPrompts.Source {
        final Map<String, Integer> keys = new HashMap<String, Integer>();

        @Override
        public String[] bound(int device, int midp, boolean werehog) {
            List<String> n = new ArrayList<String>();
            for (Map.Entry<String, Integer> e : keys.entrySet()) if (e.getValue() == midp) n.add(e.getKey());
            return device == KeyPrompts.CONTROLLER ? PromptNames.pad(n, midp) : PromptNames.keys(n, midp);
        }
    }

    @Test
    public void aChangedBindingShowsAtOnce() {
        Table t = new Table();
        t.keys.put("SPACE", 50);
        KeyPrompts.enabled = true;
        KeyPrompts.source = t;
        KeyPrompts.used(KeyPrompts.KEYBOARD);
        assertEquals("Hop [key:SPACE]", shown(KeyPrompts.text(190, "Hop 2")));
        t.keys.remove("SPACE");
        t.keys.put("C", 50);
        assertEquals("Hop [key:C]", shown(KeyPrompts.text(190, "Hop 2")));
        t.keys.remove("C");
        assertEquals("nothing bound: the number stays", "Hop 2", KeyPrompts.text(190, "Hop 2"));
    }

    @Test
    public void theBestBindingComesFirst() {
        List<String> k = new ArrayList<String>();
        k.add("UP");
        k.add("W");
        k.add("2");
        k.add("NUM2");
        k.add("SPACE");
        assertEquals("key:SPACE", PromptNames.keys(k, 50)[0]);
        k.clear();
        k.add("A");
        k.add("LEFT");
        assertEquals("moving: the arrow", "key:LEFT", PromptNames.keys(k, 52)[0]);
        List<String> p = new ArrayList<String>();
        p.add("LT");
        p.add("DOWN");
        assertEquals("pad:DOWN", PromptNames.pad(p, 56)[0]);
        p.clear();
        p.add("Y");
        p.add("UP");
        p.add("B");
        assertEquals("pad:B", PromptNames.pad(p, 50)[0]);
    }

    @Test
    public void playstationControllersAreRecognised() {
        assertTrue(PromptNames.playstationController("PS4"));
        assertTrue(PromptNames.playstationController("PS5"));
        assertTrue(PromptNames.playstationController("Sony Interactive Entertainment Wireless Controller"));
        assertTrue(PromptNames.playstationController("DualSense Wireless Controller"));
        assertFalse(PromptNames.playstationController("XBOXONE"));
        assertFalse(PromptNames.playstationController("Xbox Wireless Controller"));
        assertFalse(PromptNames.playstationController(null));
        assertTrue(PromptNames.playstationVendor(0x054C));
        assertFalse(PromptNames.playstationVendor(0x045E));
    }

    @Test
    public void theSheetsHaveTheGlyphs() {
        PromptArt.Glyphs g = PromptArt.glyphs;
        assertTrue("the port's sheets are loaded", g instanceof PromptArt.Sheets);
        for (String n : new String[] {"pad:A", "pad:START", "pad:LS", "key:SPACE", "key:ENTER", "key:UP", "key:Q", "key:NUM5",
            "touch:classic:jump", "touch:round:dpad-left", "touch:classic:were-boost", "touch:classic:were-jump1"}) {
            assertTrue(n, ((PromptArt.Sheets) g).has(n));
            assertTrue(n, g.width(n) > 0);
        }
        // the 176x220 screen (no render scale here) uses the L size: 11 px, the S size read small
        assertEquals(PromptArt.picture("pad:A", "L")[0], g.width("pad:A"));
        // a cap built from pieces: cap-left, the letter, cap-right (the sheet's own widths)
        assertEquals(PromptArt.picture("key:cap-left", "L")[0] + PromptArt.picture("key:font-Q", "L")[0]
                + PromptArt.picture("key:cap-right", "L")[0], g.width("key:Q"));
        KeyPrompts.playstation = true;
        assertEquals("the PlayStation set: the same places, its own pictures", PromptArt.picture("pad-ps:CROSS", "L")[0], g.width("pad:A"));
        assertNotNull(PromptArt.picture("touchface:round:day-jump", "R9"));
        assertNull(PromptArt.picture("touchface:round:nothing", "R9"));
    }

    @Test
    public void theMobileScreenUsesTheXlSize() {
        PromptArt.Glyphs g = PromptArt.glyphs;
        try {
            javax.microedition.lcdui.DisplayAccess.setRenderScale(5, 4); // VERSION: MOBILE's screen
            int xl = PromptArt.picture("pad:A", "XL")[0];
            assertEquals("XL at its own pixels, in game pixels", (xl * 4 + 4) / 5, g.width("pad:A"));
            int capXl = PromptArt.picture("key:cap-left", "XL")[0] + PromptArt.picture("key:font-Q", "XL")[0]
                    + PromptArt.picture("key:cap-right", "XL")[0];
            assertEquals((capXl * 4 + 4) / 5, g.width("key:Q"));
        } finally {
            javax.microedition.lcdui.DisplayAccess.setRenderScale(1, 1);
        }
        assertEquals(PromptArt.picture("pad:A", "L")[0], g.width("pad:A"));
    }

    @Test
    public void signsDrawOnlyWithAGraphics() {
        on(KeyPrompts.KEYBOARD);
        // the game measures a frame's bounds with no Graphics (the 240x320 art): the number's module then counts as itself
        assertFalse(KeyPrompts.drawSignKey(null, '6', 0, 0, 7, 8));
        javax.microedition.lcdui.Image img = javax.microedition.lcdui.Image.createImage(20, 20);
        assertTrue(KeyPrompts.drawSignKey(img.getGraphics(), '6', 0, 0, 7, 8));
        // a sign is small: the narrowest fitting binding (the UP arrow, not the long SPACE cap)
        assertEquals("[key:UP]", shown(KeyPrompts.signPrompt(DefaultControls.SOURCE, KeyPrompts.KEYBOARD, 2, false, PromptArt.glyphs)));
        assertEquals("[pad:B]", shown(KeyPrompts.signPrompt(DefaultControls.SOURCE, KeyPrompts.CONTROLLER, 2, false, PromptArt.glyphs)));
        KeyPrompts.enabled = false;
        assertFalse("ORIGINAL: the sign's own number", KeyPrompts.drawSignKey(img.getGraphics(), '6', 0, 0, 7, 8));
    }

    @Test
    public void glyphCharactersAreStable() {
        char a = KeyPrompts.glyph("pad:A");
        assertEquals(a, KeyPrompts.glyph("pad:A"));
        assertTrue(KeyPrompts.isGlyph(a));
        assertEquals("pad:A", KeyPrompts.glyphName(a));
        assertFalse(KeyPrompts.isGlyph('A'));
        assertNull(KeyPrompts.glyphName('A'));
    }
}
