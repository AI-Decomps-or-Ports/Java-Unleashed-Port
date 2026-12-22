package unleashed.launcher;

import static org.junit.Assert.*;

import org.junit.Test;

/** The main menu's STAGE EDITOR drawer (docs/EDITOR.md): where it shows, how it opens and closes. */
public class EditorDrawerTest {
    static LauncherTest.FakePlatform platform(boolean desktop, boolean editor) {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        p.desktop = desktop;
        p.editor = editor;
        return p;
    }

    static MemPrefs prefsAcknowledged() {
        MemPrefs prefs = new MemPrefs();
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        return prefs;
    }

    static Launcher home(LauncherTest.FakePlatform p) {
        Launcher l = new Launcher(p, prefsAcknowledged());
        l.screen = Launcher.S_HOME;
        frame(l, p, 960, 540);
        return l;
    }

    static void frame(Launcher l, LauncherTest.FakePlatform p, float w, float h) {
        l.frame(new FakeGfx(), w, h, 1);
    }

    /** Lets the slide finish (a frame after it, as the platform draws every frame). */
    private static void settle(Launcher l, LauncherTest.FakePlatform p) {
        p.now += EditorDrawer.SLIDE_MS + 50;
        frame(l, p, 960, 540);
        frame(l, p, 960, 540);
    }

    static void tapAt(Launcher l, LauncherTest.FakePlatform p, float x, float y) {
        l.ui.pointer(Ui.P_DOWN, x, y, false);
        l.ui.pointer(Ui.P_UP, x, y, false);
        frame(l, p, 960, 540);
    }

    static void tapWidget(Launcher l, LauncherTest.FakePlatform p, int i) {
        float[] r = l.ui.widgetRect(i);
        tapAt(l, p, (r[0] + r[2]) / 2, (r[1] + r[3]) / 2);
    }

    private static int last(Launcher l) {
        return l.ui.widgetCount() - 1;
    }

    @Test
    public void theTabIsOnTheMainMenuOnlyWithTheGameFile() {
        for (boolean desktop : new boolean[] {false, true}) {
            LauncherTest.FakePlatform without = platform(desktop, false), with = platform(desktop, true);
            Launcher a = home(without), b = home(with);
            assertEquals("one widget more: the tab", a.ui.widgetCount() + 1, b.ui.widgetCount());
            float[] tab = b.ui.widgetRect(last(b));
            assertTrue("on the bottom bar", tab[1] >= 480);
            assertEquals("in the middle", 480, (tab[0] + tab[2]) / 2, desktop ? 140 : 4);
            // and nowhere else: EXTRAS has no editor row or button any more
            b.screen = Launcher.S_EXTRAS;
            a.screen = Launcher.S_EXTRAS;
            frame(a, without, 960, 540);
            frame(b, with, 960, 540);
            assertEquals(a.ui.widgetCount(), b.ui.widgetCount());
        }
    }

    @Test
    public void tappingTheTabOpensItAndOpenEditorOpensTheEditor() {
        LauncherTest.FakePlatform p = platform(false, true);
        Launcher l = home(p);
        tapWidget(l, p, last(l));
        assertTrue(l.editorDrawer.isOpen());
        settle(l, p);
        assertEquals("open: OPEN EDITOR, BACK and the tab, nothing of the main menu", 3, l.ui.widgetCount());
        tapWidget(l, p, 0); // OPEN EDITOR
        assertTrue(p.calls.contains("openEditor"));
        assertFalse("closed at once: back from the editor finds the main menu", l.editorDrawer.isOpen());
        frame(l, p, 960, 540);
        assertEquals("the selection is back on the tab", last(l), l.ui.focus);
    }

    @Test
    public void backClosesItInsteadOfLeaving() {
        for (boolean desktop : new boolean[] {false, true}) {
            LauncherTest.FakePlatform p = platform(desktop, true);
            Launcher l = home(p);
            l.ui.nav(Ui.NAV_EDITOR);
            frame(l, p, 960, 540);
            assertTrue(l.editorDrawer.isOpen());
            settle(l, p);
            l.ui.nav(Ui.NAV_BACK);
            frame(l, p, 960, 540);
            assertFalse(l.editorDrawer.isOpen());
            assertFalse(p.calls.contains("quit"));
            assertEquals(Launcher.M_NONE, l.modal); // no "quit?" on the desktop either
            settle(l, p);
            assertEquals(Launcher.S_HOME, l.screen());
            assertEquals("the selection goes back to the tab", last(l), l.ui.focus);
        }
    }

    @Test
    public void keysAndAControllerOpenAndCloseIt() {
        // E (NAV_EDITOR) on a keyboard and the phone's Y; the PC controller's Y arrives as the second action
        // (the PC's own main menu, like PcScreens: its hint bar has no second action of its own)
        final LauncherTest.FakePlatform p = platform(true, true);
        final Launcher[] own = new Launcher[1];
        p.screens = new Screens() {
            @Override public boolean draw(int screen) {
                if (screen != Launcher.S_HOME) return false;
                own[0].background();
                own[0].button(24, 80, 300, 52, "PLAY");
                if (own[0].hints(null, "QUIT") == 2) own[0].requestQuit();
                return true;
            }

            @Override public boolean back(int screen) { return false; }
        };
        Launcher l = new Launcher(p, prefsAcknowledged());
        own[0] = l;
        l.screen = Launcher.S_HOME;
        frame(l, p, 960, 540);
        l.ui.nav(Ui.NAV_ALT);
        frame(l, p, 960, 540);
        assertTrue(l.editorDrawer.isOpen());
        settle(l, p);
        assertEquals("the selection starts on OPEN EDITOR", 0, l.ui.focus);
        l.ui.nav(Ui.NAV_EDITOR);
        frame(l, p, 960, 540);
        assertFalse(l.editorDrawer.isOpen());
        settle(l, p);
        // and the selection reaches the tab like any widget: OK on it opens the drawer
        l.ui.focus = last(l);
        l.ui.nav(Ui.NAV_OK);
        frame(l, p, 960, 540);
        frame(l, p, 960, 540);
        assertTrue(l.editorDrawer.isOpen());
        settle(l, p);
        l.ui.nav(Ui.NAV_OK); // OPEN EDITOR
        frame(l, p, 960, 540);
        assertTrue(p.calls.contains("openEditor"));
    }

    @Test
    public void downFromTheMenuReachesTheBottomBarAndTheTab() {
        LauncherTest.FakePlatform p = platform(false, true);
        Launcher l = home(p);
        int tab = last(l);
        l.ui.nav(Ui.NAV_DOWN); // the selection shows
        frame(l, p, 960, 540);
        boolean reached = false;
        for (int i = 0; i < 12 && !reached; i++) {
            l.ui.nav(i < 8 ? Ui.NAV_DOWN : Ui.NAV_LEFT);
            frame(l, p, 960, 540);
            reached = l.ui.focus == tab;
        }
        assertTrue("down to the bottom bar, then along it", reached);
    }

    @Test
    public void theMainMenuBehindTakesNoInput() {
        LauncherTest.FakePlatform p = platform(false, true);
        Launcher l = home(p);
        float[] play = l.ui.widgetRect(0); // PLAY
        l.ui.nav(Ui.NAV_EDITOR);
        frame(l, p, 960, 540);
        settle(l, p);
        tapAt(l, p, (play[0] + play[2]) / 2, (play[1] + play[3]) / 2);
        assertFalse(p.calls.contains("play"));
        // a tap above the panel (on the dimmed menu) closes it
        tapAt(l, p, 480, 70);
        assertFalse(l.editorDrawer.isOpen());
    }

    @Test
    public void aSwipeUpFromTheBarOpensItAndDownClosesIt() {
        LauncherTest.FakePlatform p = platform(false, true);
        Launcher l = home(p);
        l.ui.pointer(Ui.P_DOWN, 300, 510, false);
        l.ui.pointer(Ui.P_MOVE, 300, 400, false);
        l.ui.pointer(Ui.P_UP, 300, 380, false);
        frame(l, p, 960, 540);
        assertTrue(l.editorDrawer.isOpen());
        settle(l, p);
        l.ui.pointer(Ui.P_DOWN, 300, 200, false);
        l.ui.pointer(Ui.P_UP, 300, 320, false);
        frame(l, p, 960, 540);
        assertFalse(l.editorDrawer.isOpen());
    }

    @Test
    public void theSlideIsInWholeLauncherPixels() {
        LauncherTest.FakePlatform p = platform(false, true);
        Launcher l = home(p);
        l.ui.nav(Ui.NAV_EDITOR);
        for (int t = 0; t <= EditorDrawer.SLIDE_MS + 20; t += 7) {
            p.now += 7;
            frame(l, p, 960, 540);
            float[] tab = l.ui.widgetRect(last(l));
            for (float v : tab) assertEquals("even units at " + t + " ms: " + v, 0, v % 2, 0);
        }
        assertEquals(1, l.editorDrawer.progress(), 0);
    }

    @Test
    public void theDesktopHintsNeverCoverTheTab() {
        // 16:9, 16:10 (narrower than the bar's room), 5:4, and an 800x900 window; keyboard and controller hints
        float[] widths = {960, 864, 854, 720, 534};
        for (boolean pad : new boolean[] {false, true}) {
            for (float w : widths) {
                LauncherTest.FakePlatform p = platform(true, true);
                p.pad = pad;
                Launcher l = home(p);
                frame(l, p, w, 700);
                int tab = last(l);
                float[] t = l.ui.widgetRect(tab);
                assertTrue(w + ": the tab is on the window", t[0] >= 0 && t[2] <= w);
                for (int i = 0; i < tab; i++) {
                    float[] r = l.ui.widgetRect(i);
                    if (r[1] < 480 + l.ui.top) continue; // not on the bottom bar
                    boolean apart = r[2] <= t[0] - 8 || r[0] >= t[2] + 8;
                    assertTrue(w + (pad ? " pad" : " keys") + ": hint " + i + " clear of the tab", apart);
                }
            }
        }
    }

    @Test
    public void inATallWindowItHangsFromTheBottomBar() {
        LauncherTest.FakePlatform p = platform(true, true);
        Launcher l = home(p);
        frame(l, p, 960, 700); // 80 units more above and below
        float[] closed = l.ui.widgetRect(last(l));
        assertTrue("the tab on the bar at the window's bottom", closed[1] >= 480 + 80);
        l.ui.nav(Ui.NAV_EDITOR);
        frame(l, p, 960, 700);
        p.now += EditorDrawer.SLIDE_MS + 50;
        frame(l, p, 960, 700);
        frame(l, p, 960, 700);
        float[] back = l.ui.widgetRect(1);
        assertTrue("BACK near the window's bottom: " + back[3], back[3] > 540 + 80 - 50 && back[3] <= 540 + 80);
    }
}
