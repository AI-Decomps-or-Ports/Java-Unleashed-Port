package unleashed.pc;

import static org.junit.Assert.*;

import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import javax.imageio.ImageIO;
import org.junit.Test;
import unleashed.launcher.BindTabs;
import unleashed.launcher.Launcher;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Ui;

/**
 * SETTINGS' KEYBOARD and CONTROLLER tabs, drawn as a window shows them (no window opened): the tabs fit
 * at every common size, binding a key or button changes the page and the saved map, RESET TO DEFAULTS,
 * conflicts. Stills of the tabs go to build/bind-tab-stills.
 */
public class PcBindTabsTest {
    /** 720p, 1080p (also the ROG Xbox Ally X's screen), 1440p, 16:10, a laptop. */
    static final int[][] SIZES = {{1280, 720}, {1920, 1080}, {2560, 1440}, {1920, 1200}, {1366, 768}};

    private static PcLauncher launcher() throws Exception {
        File d = Files.createTempDirectory("bindtabs").toFile();
        PcPaths paths = new PcPaths(new File(d, "settings"), new File(d, "saves"), new File(d, "data"), new File(d, "logs"));
        PcLauncher p = PcLauncher.offscreen(paths);
        p.launcher().screen = Launcher.S_OPTIONS;
        return p;
    }

    private static void still(PcLauncher p, String name, int w, int h) throws Exception {
        File dir = new File(System.getProperty("stills.dir", "build/bind-tab-stills"));
        dir.mkdirs();
        ImageIO.write(p.render(w, h), "png", new File(dir, name + ".png"));
    }

    @Test
    public void everySettingsTabFitsItsPanel() throws Exception {
        // the merged tabs (docs: one kind of option per tab): every page's rows end above the panel's foot
        // (FILES has WINDOW NOT ACTIVE as its seventh row); a still of each at 1920x1080
        PcLauncher p = launcher();
        Launcher l = p.launcher();
        for (int[] s : SIZES) {
            for (int t = 0; t < PcScreens.TABS.length; t++) {
                p.pcScreens().openTab(t);
                p.render(s[0], s[1]);
                String m = s[0] + "x" + s[1] + " " + PcScreens.TABS[t];
                for (int i = PcScreens.TABS.length; i < l.ui.widgetCount(); i++) {
                    float[] r = l.ui.widgetRect(i);
                    if (r[1] >= 490) continue; // the hint bar
                    assertTrue(m + ": widget " + i + " inside the panel", r[0] >= 272 && r[2] <= l.ui.vw - 24 && r[3] <= 488);
                }
                if (s[0] == 1920 && s[1] == 1080) {
                    still(p, "pc-settings-" + (t + 1) + "-" + PcScreens.TABS[t].toLowerCase(java.util.Locale.ROOT) + "-1920x1080", 1920, 1080);
                }
            }
        }
    }

    /** Stills of the main menu (its picture behind the title), without and with the 240x320 file when it is here. */
    @Test
    public void mainMenuStills() throws Exception {
        File jar = new File(System.getProperty("unleashed.mobileJar", "/home/claude/gamefiles/game_240x320_v125.jar"));
        for (boolean logo : new boolean[] {false, true}) {
            if (logo && !jar.isFile()) continue;
            File d = Files.createTempDirectory("home").toFile();
            PcPaths paths = new PcPaths(new File(d, "settings"), new File(d, "saves"), new File(d, "data"), new File(d, "logs"));
            if (logo) {
                paths.hdJar.getParentFile().mkdirs();
                Files.copy(jar.toPath(), paths.hdJar.toPath());
            }
            PcLauncher p = PcLauncher.offscreen(paths);
            p.launcher().screen = Launcher.S_HOME;
            for (int i = 0; i < 40 && (i < 2 || logo && p.titleImage() == null); i++) {
                p.render(1280, 720);
                Thread.sleep(50);
            }
            still(p, "pc-home" + (logo ? "-logo" : ""), 1920, 1080);
            still(p, "pc-home-1280x720" + (logo ? "-logo" : ""), 1280, 720);
        }
    }

    /** Every tab's text ends above the panel's foot: the foot looks the same as on GAME, whose page is short. */
    @Test
    public void everySettingsTabsTextEndsAboveThePanelsFoot() throws Exception {
        for (boolean jar : new boolean[] {false, true}) {
            File d = Files.createTempDirectory("tabtext").toFile();
            PcPaths paths = new PcPaths(new File(d, "settings"), new File(d, "saves"), new File(d, "data"), new File(d, "logs"));
            if (jar) {
                paths.hdJar.getParentFile().mkdirs();
                assertTrue(paths.hdJar.createNewFile());
            }
            PcLauncher p = PcLauncher.offscreen(paths);
            p.launcher().screen = Launcher.S_OPTIONS;
            // the narrowest page (the launcher's picture is 960 x 540 units here, wider or as wide at every other size)
            for (int[] s : new int[][] {{1920, 1080}}) {
                BufferedImage game = tabAt(p, PcScreens.TAB_GAME, s);
                for (int t = 0; t < PcScreens.TABS.length; t++) {
                    if (t == PcScreens.TAB_KEYBOARD) continue; // its RESET button and help line sit on the foot by design
                    BufferedImage b = tabAt(p, t, s);
                    float k = s[1] / 540f;
                    for (int y = (int) (473 * k); y < (int) (484 * k); y++) {
                        for (int x = s[0] * 40 / 100; x < s[0] * 70 / 100; x++) {
                            assertEquals(PcScreens.TABS[t] + " " + s[0] + "x" + s[1] + (jar ? " with" : " without")
                                    + " the 240x320 file, at " + x + "," + y, game.getRGB(x, y), b.getRGB(x, y));
                        }
                    }
                }
            }
        }
    }

    private static BufferedImage tabAt(PcLauncher p, int tab, int[] s) {
        p.pcScreens().openTab(tab);
        return p.render(s[0], s[1]);
    }

    @Test
    public void settingsHasKeyboardAndControllerTabsAndTheyFitEverySize() throws Exception {
        assertArrayEquals(new String[] {"DISPLAY", "SOUND", "CONTROLS", "KEYBOARD", "CONTROLLER", "GAME", "MENUS", "VERSION",
                "FILES"}, PcScreens.TABS);
        PcLauncher p = launcher();
        Launcher l = p.launcher();
        for (int[] s : SIZES) {
            for (int t : new int[] {PcScreens.TAB_KEYBOARD, PcScreens.TAB_CONTROLLER}) {
                p.pcScreens().openTab(t);
                p.render(s[0], s[1]);
                String m = s[0] + "x" + s[1] + " " + PcScreens.TABS[t];
                float[] last = l.ui.widgetRect(PcScreens.TABS.length - 1);
                assertTrue(m + ": the last tab is above the hint bar", last[3] <= 488);
                for (int i = PcScreens.TABS.length; i < l.ui.widgetCount(); i++) {
                    float[] r = l.ui.widgetRect(i);
                    if (r[1] >= 490) continue; // the hint bar
                    assertTrue(m + ": widget " + i + " inside the panel", r[0] >= 272 && r[2] <= l.ui.vw - 24 && r[3] <= 488);
                }
            }
        }
        // room for a ninth tab (MENUS): the column comes closer and still ends above the panel's foot
        assertEquals(48, PcScreens.tabPitch(8), 0);
        float p9 = PcScreens.tabPitch(9);
        assertTrue(80 + 8 * p9 + (p9 - 8) <= 488 && p9 - 8 >= 34);
        // every tab's name fits its button, in the real font
        Java2dGfx g = new Java2dGfx();
        java.awt.Graphics2D g2 = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB).createGraphics();
        g.begin(g2);
        for (String t : PcScreens.TABS) assertTrue(t, g.textWidth(Ui.F_BOLD, 16, t, 1) + 16 <= 220);
    }

    @Test
    public void bindingAKeyChangesTheCapsAndTheSavedMap() throws Exception {
        PcLauncher p = launcher();
        Launcher l = p.launcher();
        PcScreens s = p.pcScreens();
        s.openTab(PcScreens.TAB_KEYBOARD);
        p.render(1920, 1080);
        // click BOOST / ATTACK / OK's row (the widgets after the tabs)
        float[] r = l.ui.widgetRect(PcScreens.TABS.length + 4);
        float k = l.ui.pointerScale();
        l.ui.pointer(Ui.P_DOWN, (r[0] + r[2]) / 2 * k, (r[1] + r[3]) / 2 * k, true);
        l.ui.pointer(Ui.P_UP, (r[0] + r[2]) / 2 * k, (r[1] + r[3]) / 2 * k, true);
        p.render(1920, 1080);
        assertTrue(l.binds.capturingKey());
        assertEquals(4, l.binds.captureAction());
        still(p, "pc-keyboard-press-a-key-1920x1080", 1920, 1080);
        assertTrue("F12 is the program's", s.rawKey(KeyEvent.VK_F12));
        assertTrue(l.binds.capturingKey());
        assertTrue(s.rawKey(KeyEvent.VK_L));
        assertFalse(l.binds.capturing());
        assertEquals(53, s.keyMap().get(KeyEvent.VK_L));
        assertTrue("saved", p.launcher().prefs.getString(PrefKeys.INPUT, PrefKeys.KEYMAP, "").contains(KeyEvent.VK_L + ":53"));
        // a key in use moves, and the page says from where
        l.binds.startCapture(4, true);
        s.rawKey(KeyEvent.VK_Z);
        assertEquals(53, s.keyMap().get(KeyEvent.VK_Z));
        assertFalse(Bindings.keysFor(s.keyMap(), 50).contains(KeyEvent.VK_Z));
        // Backspace on a row clears it; RESET TO DEFAULTS brings the defaults back
        l.binds.startCapture(1, true);
        s.rawKey(KeyEvent.VK_BACK_SPACE);
        assertTrue(Bindings.keysFor(s.keyMap(), 56).isEmpty());
        Bindings.keys(s.keyMap(), () -> { }).reset();
        assertEquals(PcKeyMap.defaults().serialize(), s.keyMap().serialize());
        p.render(1920, 1080);
        still(p, "pc-keyboard-1920x1080", 1920, 1080);
        still(p, "pc-keyboard-1280x720", 1280, 720);
    }

    @Test
    public void bindingAControllerButtonChangesTheGlyphsAndTheSavedMap() throws Exception {
        PcLauncher p = launcher();
        Launcher l = p.launcher();
        PcScreens s = p.pcScreens();
        s.openTab(PcScreens.TAB_CONTROLLER);
        p.render(1920, 1080);
        still(p, "pc-controller-1920x1080", 1920, 1080);
        still(p, "pc-controller-1280x720", 1280, 720);
        still(p, "pc-controller-2560x1440", 2560, 1440);
        l.binds.startCapture(5, false); // JUMP UP-LEFT
        p.render(1920, 1080);
        still(p, "pc-controller-press-a-button-1920x1080", 1920, 1080);
        assertTrue("the keyboard only cancels", s.rawKey(KeyEvent.VK_A));
        assertTrue(l.binds.capturingButton());
        assertTrue(s.rawButton("LB"));
        assertEquals(49, s.padMap().get("LB"));
        assertTrue(p.launcher().prefs.getString(PrefKeys.INPUT, PadMap.PREF_KEY, "").contains("LB:49"));
        // A was BOOST: it moves
        l.binds.startCapture(0, false);
        s.rawButton("A");
        assertEquals(50, s.padMap().get("A"));
        // a button on the picture, then the action it should do
        Bindings.pad(s.padMap(), () -> { }).reset();
        assertEquals(PadMap.defaults().serialize(), s.padMap().serialize());
        assertFalse("outside a wait a press doesn't bind", s.rawButton("Y"));
        p.render(1920, 1080);
        still(p, "pc-controller-lit-y-1920x1080", 1920, 1080);
        // Esc stops a wait
        l.binds.startCapture(0, false);
        s.rawKey(KeyEvent.VK_ESCAPE);
        assertFalse(l.binds.capturing());
    }

    @Test
    public void keysAndPadNamesMatchTheArt() {
        assertEquals("SPACE", Bindings.glyphName(KeyEvent.VK_SPACE));
        assertEquals("NUM5", Bindings.glyphName(KeyEvent.VK_NUMPAD5));
        assertEquals("NUMUP", Bindings.glyphName(KeyEvent.VK_KP_UP));
        assertEquals("ESC", Bindings.glyphName(KeyEvent.VK_ESCAPE));
        assertEquals("F2", Bindings.glyphName(KeyEvent.VK_F2));
        assertEquals("Q", Bindings.glyphName(KeyEvent.VK_Q));
        unleashed.launcher.PromptSheet art = unleashed.launcher.PromptSheet.get();
        for (int vk : PcKeyMap.defaults().entries().keySet()) {
            assertNotNull("a cap for " + Bindings.keyName(vk), art.keyCap(Bindings.glyphName(vk)));
        }
        for (String b : PadMap.BUTTONS) {
            assertNotNull(b, art.glyph(BindTabs.padGlyph(b, BindTabs.STYLE_XBOX), "L"));
            assertNotNull(b, art.glyph(BindTabs.padGlyph(b, BindTabs.STYLE_PLAYSTATION), "L"));
        }
        assertArrayEquals("the pages' buttons are the PadMap's", PadMap.BUTTONS, BindTabs.PAD);
    }
}
