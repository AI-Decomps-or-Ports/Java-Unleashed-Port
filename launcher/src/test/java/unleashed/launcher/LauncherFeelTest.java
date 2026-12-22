package unleashed.launcher;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** How the launcher feels: menu sounds, RIGHT on a row, coming back to where you were, long notices on a narrow screen. */
public class LauncherFeelTest {
    static final class P extends LauncherTest.FakePlatform {
        final List<Integer> sounds = new ArrayList<Integer>();
        final Map<String, Integer> pad = new HashMap<String, Integer>();
        boolean controller;

        @Override public void uiSound(int s) { sounds.add(s); }

        @Override
        public BindTabs.PadBinds padBinds() {
            if (!controller) return null;
            return new BindTabs.PadBinds() {
                @Override public int get(String b) { return pad.containsKey(b) ? pad.get(b) : 0; }
                @Override public void put(String b, int midp) { pad.put(b, midp); }
                @Override public void reset() { pad.clear(); }
            };
        }
    }

    final P p = new P();
    final MemPrefs prefs = new MemPrefs();
    final Launcher l;

    public LauncherFeelTest() {
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        l = new Launcher(p, prefs);
        l.screen = Launcher.S_HOME;
        frame();
    }

    private void frame() {
        l.frame(new LauncherTest.TextGfx(), 960, 1);
    }

    private void nav(int key) {
        l.ui.nav(key);
        frame();
    }

    private void open(int screen) {
        l.screen = screen;
        frame();
    }

    @Test
    public void movingPressingAndGoingBackEachHaveTheirSound() {
        nav(Ui.NAV_DOWN); // the selection shows: nothing moved yet
        assertTrue(p.sounds.toString(), p.sounds.isEmpty());
        nav(Ui.NAV_DOWN);
        nav(Ui.NAV_OK); // OPTIONS
        assertEquals(Launcher.S_OPTIONS, l.screen());
        nav(Ui.NAV_BACK);
        assertEquals(java.util.Arrays.asList(Ui.SND_MOVE, Ui.SND_OK, Ui.SND_BACK), p.sounds);
        p.sounds.clear();
        frame();
        frame();
        assertTrue("quiet when nothing happens", p.sounds.isEmpty());
    }

    @Test
    public void playHasItsOwnSound() {
        nav(Ui.NAV_OK);
        nav(Ui.NAV_OK);
        assertTrue(p.calls.contains("play"));
        assertEquals(Integer.valueOf(Ui.SND_PLAY), p.sounds.get(p.sounds.size() - 1));
    }

    @Test
    public void launcherSoundTurnsTheSoundsAndTheMusicOnAndOff() {
        assertTrue("on by default", PrefKeys.launcherSounds(prefs));
        l.optionsTab = Launcher.OT_SOUND;
        open(Launcher.S_OPTIONS);
        String[] want = {"false/true", "true/false", "false/false", "true/true"};
        for (String w : want) {
            press(Launcher.OPTIONS_TABS.length + 1);
            assertEquals(w, prefs.getBoolean(PrefKeys.LAUNCHER, PrefKeys.MUSIC, true) + "/" + PrefKeys.launcherSounds(prefs));
        }
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.UI_SOUNDS, false);
        p.sounds.clear();
        press(Launcher.OPTIONS_TABS.length + 2);
        assertTrue("off: silent", p.sounds.isEmpty());
    }

    @Test
    public void whoeverTurnedTheMusicOffBeforeStaysInSilence() {
        MemPrefs old = new MemPrefs();
        old.putBoolean(PrefKeys.LAUNCHER, PrefKeys.MUSIC, false);
        assertFalse(PrefKeys.launcherSounds(old));
    }

    private void press(int widget) {
        float[] r = l.ui.widgetRect(widget);
        l.ui.pointer(Ui.P_DOWN, (r[0] + r[2]) / 2, (r[1] + r[3]) / 2, false);
        l.ui.pointer(Ui.P_UP, (r[0] + r[2]) / 2, (r[1] + r[3]) / 2, false);
        frame();
    }

    @Test
    public void rightOnARowChangesItAndStaysThere() {
        l.optionsTab = Launcher.OT_DISPLAY;
        open(Launcher.S_OPTIONS);
        nav(Ui.NAV_DOWN);
        nav(Ui.NAV_DOWN);
        int row = l.ui.focus;
        assertEquals("SCALING", Launcher.OPTIONS_TABS.length, row);
        p.sounds.clear();
        nav(Ui.NAV_RIGHT);
        assertEquals(PrefKeys.SCALING_UPSCALE, prefs.getString(PrefKeys.DISPLAY, PrefKeys.SCALING, ""));
        assertEquals(row, l.ui.focus);
        assertEquals(java.util.Collections.singletonList(Ui.SND_CHANGE), p.sounds);
        // on a tab RIGHT still goes to the next tab
        nav(Ui.NAV_UP);
        nav(Ui.NAV_RIGHT);
        assertEquals(Launcher.OT_SOUND, l.optionsTab);
    }

    @Test
    public void theMainMenuKeepsYourPlace() {
        press(4); // CREDITS, by touch
        assertEquals(Launcher.S_CREDITS, l.screen());
        frame();
        nav(Ui.NAV_BACK);
        frame();
        assertEquals(4, l.ui.focus);
    }

    @Test
    public void controlsShowsTheButtonsAsTheyAreSet() {
        p.controller = true;
        p.pad.put("X", 50);
        l.screen = Launcher.S_CONTROLS;
        LauncherTest.TextGfx g = new LauncherTest.TextGfx();
        l.frame(g, 960, 1);
        assertTrue(g.drawn.toString(), g.drawn.contains("JUMP BUTTON"));
        int none = java.util.Collections.frequency(g.drawn, "-");
        p.pad.clear();
        g = new LauncherTest.TextGfx();
        l.frame(g, 960, 1);
        assertEquals("the jump row now has no button", none + 1, java.util.Collections.frequency(g.drawn, "-"));
    }

    @Test
    public void aLongNoticeWrapsOnANarrowScreen() {
        l.toast(PrefKeys.BG_PARALLAX_TOAST);
        final float[] right = {0};
        l.frame(new FakeGfx() {
            @Override public void text(int font, float size, float x, float baseline, int argb, String s, float spacing) {
                if (PrefKeys.BG_PARALLAX_TOAST.contains(s) && s.length() > 12) {
                    assertTrue(s + " starts on the screen", x >= 0);
                    right[0] = Math.max(right[0], x + textWidth(font, size, s, spacing));
                }
            }
        }, 400, 1);
        assertTrue("drawn, and inside the screen: " + right[0], right[0] > 0 && right[0] <= 402);
    }
}
