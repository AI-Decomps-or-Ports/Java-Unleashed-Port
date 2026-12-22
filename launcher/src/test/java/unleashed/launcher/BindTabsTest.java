package unleashed.launcher;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.Test;

/** The KEYBOARD and CONTROLLER pages (BindTabs) and the button art they draw with (PromptSheet). */
public class BindTabsTest {
    /** A keyboard: key codes are characters ('A', ' ' for SPACE); F11 is kept for the program. */
    static final class Keys implements BindTabs.KeyBinds {
        final TreeMap<Integer, Integer> m = new TreeMap<Integer, Integer>();
        int saves;

        Keys() {
            reset();
            saves = 0;
        }

        @Override public List<Integer> keys(int midp) {
            List<Integer> r = new ArrayList<Integer>();
            for (Map.Entry<Integer, Integer> e : m.entrySet()) if (e.getValue() == midp) r.add(e.getKey());
            return r;
        }
        @Override public String glyphName(int code) { return code == ' ' ? "SPACE" : code == 1011 ? "F11" : String.valueOf((char) code); }
        @Override public String keyName(int code) { return glyphName(code); }

        @Override
        public String bind(int code, int midp) {
            if (code == 1011) return null;
            Integer old = m.put(code, midp);
            saves++;
            return old == null || old == midp ? "" : BindTabs.actionName(old);
        }

        @Override
        public void clear(int midp) {
            for (int k : keys(midp)) m.remove(k);
            saves++;
        }

        @Override
        public void reset() {
            m.clear();
            m.put((int) ' ', 50);
            m.put((int) 'Z', 50);
            m.put((int) 'X', 53);
            saves++;
        }
    }

    static final class Pad implements BindTabs.PadBinds {
        final Map<String, Integer> m = new HashMap<String, Integer>();

        Pad() {
            reset();
        }

        @Override public int get(String button) { Integer v = m.get(button); return v == null ? 0 : v; }
        @Override public void put(String button, int midp) { if (midp == 0) m.remove(button); else m.put(button, midp); }

        @Override
        public void reset() {
            m.clear();
            m.put("A", 53);
            m.put("B", 50);
            m.put("X", 50);
            m.put("UP", 50);
            m.put("DOWN", 56);
            m.put("START", -6);
            m.put("BACK", -7);
        }
    }

    private static Launcher desktop(LauncherTest.FakePlatform p) {
        p.desktop = true;
        Launcher l = new Launcher(p, new MemPrefs());
        l.screen = Launcher.S_CREDITS; // any screen: the test draws the pages itself
        return l;
    }

    /** One frame with only the keyboard page on it (it is then the first widget list). */
    private static void keyboard(Launcher l, Keys k) {
        l.ui.begin(new FakeGfx(), 960, 1);
        l.binds.beginScreen();
        l.binds.keyboardPage(300, 140, 620, 336, k);
        l.ui.end();
    }

    private static void controller(Launcher l, Pad p) {
        l.ui.begin(new FakeGfx(), 960, 1);
        l.binds.beginScreen();
        l.binds.controllerPage(300, 140, 620, 336, p);
        l.ui.end();
    }

    private static void tapWidget(Launcher l, int i) {
        float[] r = l.ui.widgetRect(i);
        float x = (r[0] + r[2]) / 2, y = (r[1] + r[3]) / 2;
        l.ui.pointer(Ui.P_DOWN, x, y, true);
        l.ui.pointer(Ui.P_UP, x, y, true);
    }

    @Test
    public void theArtSheetsLoadAndKeyCapsAreBuiltAsTheArtSays() {
        PromptSheet s = PromptSheet.get();
        assertNotNull("pad:A", s.glyph("pad:A", "L"));
        assertNotNull("PlayStation style", s.glyph("pad-ps:CROSS", "L"));
        assertNotNull("sticks", s.glyph("pad:LS", "L"));
        assertNotNull("the S size too", s.glyph("pad:A", "S"));
        PromptSheet.Glyph space = s.keyCap("SPACE");
        assertEquals("SPACE has its own cap", s.glyph("key:SPACE", "L").w, space.w);
        PromptSheet.Glyph a = s.keyCap("A"), font = s.glyph("key:font-A", "L");
        assertEquals("cap-left + one cap-mid per letter pixel + cap-right", 3 + font.w + 3, a.w);
        assertEquals(11, a.h);
        assertEquals("the letter at the cap's x + 3, y + 2", font.at(0, 0) != 0, a.at(3, 2) == font.at(0, 0));
        PromptSheet.Glyph num = s.keyCap("NUM5");
        assertEquals("the numpad mark, a gap, the digit", 3 + s.glyph("key:NUM", "L").w + 1 + s.glyph("key:font-5", "L").w + 3, num.w);
        assertEquals("the numpad's arrows are its 8 2 4 6", s.keyCap("NUM8").w, s.keyCap("NUMUP").w);
        for (PromptSheet.Glyph g : new PromptSheet.Glyph[] {a, num, space, s.glyph("pad:LT", "L")}) {
            for (int c : g.argb) assertTrue("hard pixels only", (c >>> 24) == 0 || (c >>> 24) == 255);
        }
        assertNull("a key the art has no letters for", s.keyCap("\u00e9"));
    }

    @Test
    public void aLongNoticeUsesItsShortFormAndShowsForAFewSeconds() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        Launcher l = desktop(p);
        assertEquals("JUMP", BindTabs.shortOf("UP / JUMP"));
        assertEquals("KEYPAD 0", BindTabs.shortOf("KEYPAD 0"));
        Keys k = new Keys();
        l.binds.startCapture(4, true);
        l.binds.keyPressed(k, ' ', false, false);
        assertEquals("SPACE MOVED FROM UP / JUMP", l.binds.note());
        p.now += 3100;
        assertNull("gone after a few seconds", l.binds.note());
    }

    @Test
    public void artIsDrawnOnWholeLauncherPixels() {
        assertEquals(2f, PromptSheet.PX, 0);
        assertEquals(12f, PromptSheet.snap(12.9f), 0);
        assertEquals(14f, PromptSheet.snap(13.1f), 0);
    }

    @Test
    public void keyboardBindsAKeyMovesItFromItsOldActionAndRefusesReservedKeys() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        Launcher l = desktop(p);
        Keys k = new Keys();
        keyboard(l, k);
        assertEquals("a row per action and RESET TO DEFAULTS", BindTabs.ACTIONS.length + 1, l.ui.widgetCount());
        tapWidget(l, 4); // BOOST / ATTACK / OK
        keyboard(l, k);
        assertTrue(l.binds.capturingKey());
        assertEquals(4, l.binds.captureAction());
        keyboard(l, k);
        assertEquals("while waiting only the panel's CANCEL and CLEAR take the pointer", 2, l.ui.widgetCount());
        assertTrue("F11 stays the program's", l.binds.keyPressed(k, 1011, false, false));
        assertTrue("still waiting", l.binds.capturingKey());
        assertTrue(l.binds.note().contains("KEPT FOR THE PROGRAM"));
        l.binds.keyPressed(k, 'Z', false, false);
        assertFalse(l.binds.capturing());
        assertEquals(Integer.valueOf(53), k.m.get((int) 'Z'));
        assertEquals("Z MOVED FROM UP / JUMP", l.binds.note());
        assertEquals("the notice is the page's own, in the help line's place: no toast over the page", "", l.toast);
        assertFalse(k.keys(50).contains((int) 'Z'));
        // a new key: added, the old ones kept
        l.binds.startCapture(0, true);
        l.binds.keyPressed(k, 'W', false, false);
        assertEquals(2, k.keys(50).size());
        // Esc cancels, Backspace clears the action
        l.binds.startCapture(0, true);
        l.binds.keyPressed(k, 27, true, false);
        assertEquals(2, k.keys(50).size());
        l.binds.startCapture(0, true);
        l.binds.keyPressed(k, 8, false, true);
        assertTrue(k.keys(50).isEmpty());
    }

    @Test
    public void resetToDefaultsAsksFirst() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        Launcher l = desktop(p);
        Keys k = new Keys();
        k.clear(50);
        keyboard(l, k);
        tapWidget(l, BindTabs.ACTIONS.length); // RESET TO DEFAULTS
        keyboard(l, k);
        assertEquals(Launcher.M_CONFIRM, l.modal);
        assertTrue(k.keys(50).isEmpty());
        l.screen = Launcher.S_HOME;
        l.frame(new FakeGfx(), 960, 1);
        int yes = l.ui.widgetCount() - 1; // the dialog's RESET
        tapWidget(l, yes);
        l.frame(new FakeGfx(), 960, 1);
        assertEquals(Launcher.M_NONE, l.modal);
        assertEquals(2, k.keys(50).size());
    }

    @Test
    public void controllerBindsAButtonForAnActionAndAnActionForAButton() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        Launcher l = desktop(p);
        Pad pad = new Pad();
        controller(l, pad);
        assertEquals("JUMP", l.binds.label(pad, "B"));
        assertEquals("MOVE", l.binds.label(pad, "LS"));
        assertEquals("-", l.binds.label(pad, "Y"));
        // an action (the list follows the 14 button labels), then a button
        int labels = BindTabs.SPOTS.length - 2; // the sticks aren't chosen
        tapWidget(l, labels + 4); // BOOST
        controller(l, pad);
        assertTrue(l.binds.capturingButton());
        assertTrue("a press while waiting is bound, not used to move around", l.binds.buttonPressed(pad, "B"));
        assertEquals(53, pad.get("B"));
        assertEquals("B MOVED FROM UP / JUMP", l.binds.note());
        assertEquals("", l.toast);
        assertFalse(l.binds.capturing());
        // a button on the picture, then its action
        controller(l, pad);
        int widget = 0; // the picture's labels in SPOTS' order, the sticks without one
        for (Object[] spot : BindTabs.SPOTS) {
            if (spot[0].equals("Y")) break;
            if (!spot[0].equals("LS") && !spot[0].equals("RS")) widget++;
        }
        tapWidget(l, widget);
        controller(l, pad);
        assertEquals("Y", l.binds.pickedButton());
        tapWidget(l, labels + 9); // SELECT
        controller(l, pad);
        assertNull(l.binds.pickedButton());
        assertEquals("Y NOW SELECT", l.binds.note());
        assertEquals(-6, pad.get("Y"));
        assertEquals("SELECT", l.binds.label(pad, "Y"));
        // outside a wait a press only lights the button up
        assertFalse(l.binds.buttonPressed(pad, "A"));
        // BACK stops a wait
        l.binds.startCapture(0, false);
        assertTrue(l.binds.back());
        assertFalse(l.binds.capturing());
    }

    /** The picture's lines: each ends on its own button and none crosses another. */
    @Test
    public void theControllerPicturesLinesDontCross() {
        for (int i = 0; i < BindTabs.SPOTS.length; i++) {
            for (int j = 0; j < i; j++) {
                if (BindTabs.SPOTS[i][1] != BindTabs.SPOTS[j][1]) continue; // the two sides never meet
                int[][] a = segments(BindTabs.SPOTS[i]), b = segments(BindTabs.SPOTS[j]);
                for (int[] p : a) for (int[] q : b) {
                    assertFalse(BindTabs.SPOTS[i][0] + " crosses " + BindTabs.SPOTS[j][0], meet(p, q));
                }
            }
            Object[] s = BindTabs.SPOTS[i];
            assertTrue(s[0] + " inside the picture", (Integer) s[5] >= 0 && (Integer) s[5] < BindTabs.PIC_W
                    && (Integer) s[4] < BindTabs.PIC_H);
        }
        assertTrue("about 1.7 : 1 with the grips", BindTabs.PIC_W / (float) (BindTabs.PIC_H - 14) < 1.8f);
    }

    /** A label's line: across from the picture's side to x at its row, then up or down to its end. */
    private static int[][] segments(Object[] s) {
        boolean left = (Boolean) s[1];
        int row = (Integer) s[4], ax = (Integer) s[5], ay = (Integer) s[6];
        int edge = left ? -10 : BindTabs.PIC_W + 10;
        return new int[][] {{Math.min(edge, ax), row, Math.max(edge, ax), row}, {ax, Math.min(row, ay), ax, Math.max(row, ay)}};
    }

    private static boolean meet(int[] p, int[] q) {
        return p[0] <= q[2] && q[0] <= p[2] && p[1] <= q[3] && q[1] <= p[3];
    }

    @Test
    public void thePagesFitTheirBox() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        Launcher l = desktop(p);
        keyboard(l, new Keys());
        for (int i = 0; i < l.ui.widgetCount(); i++) {
            float[] r = l.ui.widgetRect(i);
            assertTrue("keyboard widget " + i + " inside", r[0] >= 300 && r[2] <= 920 && r[1] >= 140 && r[3] <= 476);
        }
        controller(l, new Pad());
        for (int i = 0; i < l.ui.widgetCount(); i++) {
            float[] r = l.ui.widgetRect(i);
            assertTrue("controller widget " + i + " inside " + java.util.Arrays.toString(r),
                    r[0] >= 300 && r[2] <= 920 && r[1] >= 140 && r[3] <= 476);
        }
    }

    /** Draws nothing; text about as wide as Silkscreen at 16 (bold 13.4, regular 11.4 units a letter). */
    static final class SilkscreenWidths implements Gfx {
        @Override public void fillRect(float x, float y, float w, float h, int argb) {}
        @Override public void fillPolygon(float[] xy, int argb) {}
        @Override public float textWidth(int font, float size, String s, float spacing) {
            return s.length() * ((font == Ui.F_BOLD ? 13.4f : 11.4f) * size / 16 + spacing);
        }
        @Override public void text(int font, float size, float x, float baseline, int argb, String s, float spacing) {}
        @Override public void pushClip(float x, float y, float w, float h) {}
        @Override public void popClip() {}
        @Override public void strokePolyline(float[] xy, boolean closed, float width, int argb) {}
        @Override public void strokeCircle(float cx, float cy, float r, float width, int argb) {}
        @Override public void fillCircle(float cx, float cy, float r, int argb) {}
        @Override public void strokeArc(float l, float t, float r, float b, float s, float w, float width, int argb) {}
        @Override public void strokeRoundRect(float l, float t, float r, float b, float radius, float width, int argb) {}
        @Override public void strokeRect(float l, float t, float r, float b, float width, int argb) {}
    }

    @Test
    public void optionsTabsFitEvenACrowdedRow() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        for (float vw : new float[] {720, 900, 960, 1200}) {
            Launcher l = new Launcher(p, new MemPrefs());
            l.screen = Launcher.S_OPTIONS;
            l.frame(new SilkscreenWidths(), vw, 1);
            // the merged OPTIONS has eight tabs: one row where they fit, two rows on a 4:3 screen (720 wide)
            boolean twoRows = false;
            for (int i = 0; i < Launcher.OPTIONS_TABS.length; i++) {
                float[] r = l.ui.widgetRect(i);
                assertTrue("the row fits the screen at " + vw, r[0] >= 20 && r[2] <= vw - 20);
                for (int j = 0; j < i; j++) {
                    float[] o = l.ui.widgetRect(j);
                    boolean apart = r[0] > o[2] || o[0] > r[2] || r[1] >= o[3] || o[1] >= r[3];
                    assertTrue("tabs don't overlap at " + vw, apart);
                }
                twoRows |= r[1] != l.ui.widgetRect(0)[1];
            }
            assertEquals("two rows only on the 4:3 screen", vw == 720, twoRows);
        }
    }

    /** Room for more tabs (a MENUS tab): eight or nine on a 4:3 screen become two rows in the same room. */
    @Test
    public void manyTabsOnANarrowScreenTakeTwoRows() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        Launcher l = new Launcher(p, new MemPrefs());
        String[] nine = {"DISPLAY", "SOUND", "CONTROLS", "CONTROLLER", "TOUCH", "GAME", "MENUS", "VERSION", "EXTRA"};
        for (float vw : new float[] {720, 900, 960, 1200}) {
            l.ui.begin(new SilkscreenWidths(), vw, 1);
            float w = Math.min(820, vw - 40), x = (vw - w) / 2;
            l.tabs(x, w, nine, 3);
            for (int i = 0; i < nine.length; i++) {
                float[] r = l.ui.widgetRect(i);
                assertTrue(vw + " " + nine[i] + " between the header and the panel", r[1] >= 62 && r[3] <= 120);
                assertTrue(vw + " " + nine[i] + " on the screen", r[0] >= x - 1 && r[2] <= x + w + 1);
                for (int j = 0; j < i; j++) {
                    float[] o = l.ui.widgetRect(j);
                    boolean apart = r[0] >= o[2] || o[0] >= r[2] || r[1] >= o[3] || o[1] >= r[3];
                    assertTrue(vw + " " + nine[i] + " and " + nine[j] + " apart", apart);
                }
            }
            l.ui.end();
        }
    }
}
