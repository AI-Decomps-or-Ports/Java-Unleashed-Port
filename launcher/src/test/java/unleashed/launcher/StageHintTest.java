package unleashed.launcher;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * OPTIONS / SETTINGS > VERSION, the 240x320 STAGES rows: which version they are for. With VERSION:
 * CLASSIC they are greyed "NEEDS MOBILE" (their own ON / OFF kept), and pressing one asks to switch
 * VERSION to MOBILE; without the 240x320 jar they stay "NO JAR".
 */
public class StageHintTest {
    /**
     * A Gfx that draws nothing but keeps the text it was asked to draw (8 units a letter, as FakeGfx); an
     * outlined text's outline (navy or black, drawn eight times around it) isn't kept.
     */
    static final class TextGfx implements Gfx {
        final List<String> texts = new ArrayList<String>();
        @Override public void fillRect(float x, float y, float w, float h, int argb) {}
        @Override public void fillPolygon(float[] xy, int argb) {}
        @Override public float textWidth(int font, float size, String s, float spacing) { return s.length() * (size / 2 + spacing); }
        @Override public void text(int font, float size, float x, float baseline, int argb, String s, float spacing) {
            if (argb != Ui.rgb(Ui.K_NAVY) && argb != Ui.rgb(0x000000)) texts.add(s);
        }
        @Override public void pushClip(float x, float y, float w, float h) {}
        @Override public void popClip() {}
        @Override public void strokePolyline(float[] xy, boolean closed, float width, int argb) {}
        @Override public void strokeCircle(float cx, float cy, float r, float width, int argb) {}
        @Override public void fillCircle(float cx, float cy, float r, int argb) {}
        @Override public void strokeArc(float l, float t, float r, float b, float s, float w, float width, int argb) {}
        @Override public void strokeRoundRect(float l, float t, float r, float b, float radius, float width, int argb) {}
        @Override public void strokeRect(float l, float t, float r, float b, float width, int argb) {}
    }

    /** The VERSION tab's rows on a touch screen: the 5 tabs, then VERSION, HUD, MAZURI, CHUN-NAN 3. */
    static final int VERSION_ROW = Launcher.OPTIONS_TABS.length, MAZURI_ROW = VERSION_ROW + 2, CHUNNAN_ROW = VERSION_ROW + 3;
    /** A dialog's two buttons (the screen behind it takes no input): NO, YES. */
    static final int NO = 0, YES = 1;

    private TextGfx last;

    private void frames(Launcher l, int n) {
        for (int i = 0; i < n; i++) {
            last = new TextGfx();
            l.frame(last, 960, 1);
        }
    }

    private void tap(Launcher l, int i) {
        float[] r = l.ui.widgetRect(i);
        float cx = (r[0] + r[2]) / 2, cy = (r[1] + r[3]) / 2;
        l.ui.pointer(Ui.P_DOWN, cx, cy, false);
        l.ui.pointer(Ui.P_UP, cx, cy, false);
        frames(l, 2);
    }

    private void nav(Launcher l, int key) {
        l.ui.nav(key);
        frames(l, 2);
    }

    private int count(String s) {
        int n = 0;
        for (String t : last.texts) if (t.equals(s)) n++;
        return n;
    }

    private boolean drawn(String s) {
        return count(s) > 0;
    }

    private Launcher versionTab(LauncherTest.FakePlatform p, MemPrefs prefs) {
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        Launcher l = new Launcher(p, prefs);
        l.screen = Launcher.S_OPTIONS;
        l.optionsTab = Launcher.OT_VERSION;
        frames(l, 2);
        return l;
    }

    private static boolean stage(MemPrefs prefs, String key) {
        return prefs.getBoolean(PrefKeys.EXTRAS, key, false);
    }

    private static String version(MemPrefs prefs) {
        return prefs.getString(PrefKeys.ART, PrefKeys.KEY_ART, PrefKeys.CLASSIC);
    }

    @Test
    public void classicGreysTheStageRowsAndKeepsTheirChoice() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        p.hdJar = true;
        MemPrefs prefs = new MemPrefs();
        prefs.putBoolean(PrefKeys.EXTRAS, PrefKeys.STAGES125, true);
        Launcher l = versionTab(p, prefs);
        assertEquals("both rows say what they need", 2, count(Launcher.NEEDS_MOBILE));
        assertFalse("no row claims a stage is on", drawn("ON"));
        assertTrue("the heading says which version", drawn("240x320 STAGES (VERSION MOBILE ONLY)"));
        assertTrue("the rows still take the selection", l.ui.widgetCount() > CHUNNAN_ROW);
        assertTrue("the stored choice is untouched", stage(prefs, PrefKeys.STAGES125));
        assertFalse(stage(prefs, PrefKeys.CHUNNAN3));
        // switching VERSION to MOBILE brings the rows back as they were
        tap(l, VERSION_ROW);
        assertEquals(PrefKeys.MOBILE, version(prefs));
        assertEquals(0, count(Launcher.NEEDS_MOBILE));
        assertTrue("MAZURI as it was", drawn("ON"));
        assertTrue("CHUN-NAN 3 as it was", drawn("OFF"));
        // and back to CLASSIC: greyed again, the choice still kept
        tap(l, VERSION_ROW);
        assertEquals(PrefKeys.CLASSIC, version(prefs));
        assertEquals(2, count(Launcher.NEEDS_MOBILE));
        assertTrue(stage(prefs, PrefKeys.STAGES125));
    }

    @Test
    public void noOnTheQuestionChangesNothing() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        p.hdJar = true;
        MemPrefs prefs = new MemPrefs();
        Launcher l = versionTab(p, prefs);
        tap(l, MAZURI_ROW);
        assertEquals("pressing a greyed row asks", Launcher.M_CONFIRM, l.modal);
        assertEquals(Launcher.SWITCH_TO_MOBILE, l.modalTitle);
        assertTrue(drawn(Launcher.SWITCH_TO_MOBILE));
        assertEquals("NO comes first: a stray OK changes nothing", 0, l.ui.focus);
        tap(l, NO);
        assertEquals(Launcher.M_NONE, l.modal);
        assertEquals(PrefKeys.CLASSIC, version(prefs));
        assertFalse(stage(prefs, PrefKeys.STAGES125));
        assertFalse(stage(prefs, PrefKeys.CHUNNAN3));
        assertEquals(2, count(Launcher.NEEDS_MOBILE));
        assertFalse("no jar picker", p.calls.contains("chooseHdJar"));
        // BACK closes it too, changing nothing
        tap(l, CHUNNAN_ROW);
        assertEquals(Launcher.M_CONFIRM, l.modal);
        nav(l, Ui.NAV_BACK);
        assertEquals(Launcher.M_NONE, l.modal);
        assertEquals(Launcher.S_OPTIONS, l.screen());
        assertEquals(PrefKeys.CLASSIC, version(prefs));
        assertFalse(stage(prefs, PrefKeys.CHUNNAN3));
    }

    @Test
    public void yesSwitchesToMobileAndTurnsThatStageOn() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        p.hdJar = true;
        MemPrefs prefs = new MemPrefs();
        Launcher l = versionTab(p, prefs);
        tap(l, CHUNNAN_ROW);
        tap(l, YES);
        assertEquals(Launcher.M_NONE, l.modal);
        assertEquals(PrefKeys.MOBILE, version(prefs));
        assertTrue(stage(prefs, PrefKeys.CHUNNAN3));
        assertFalse("the other stage keeps its own choice", stage(prefs, PrefKeys.STAGES125));
        assertEquals(0, count(Launcher.NEEDS_MOBILE));
        assertTrue("CHUN-NAN 3 shows ON", drawn("ON"));
        assertTrue("MAZURI shows OFF", drawn("OFF"));
    }

    @Test
    public void yesKeepsAStageThatWasAlreadyOn() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        p.hdJar = true;
        MemPrefs prefs = new MemPrefs();
        prefs.putBoolean(PrefKeys.EXTRAS, PrefKeys.STAGES125, true);
        Launcher l = versionTab(p, prefs);
        tap(l, MAZURI_ROW);
        tap(l, YES);
        assertEquals(PrefKeys.MOBILE, version(prefs));
        assertTrue("still on, not flipped off", stage(prefs, PrefKeys.STAGES125));
    }

    @Test
    public void keysAndAControllerReachTheQuestion() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        p.hdJar = true;
        MemPrefs prefs = new MemPrefs();
        Launcher l = versionTab(p, prefs);
        // from the open tab (the first key only shows the selection): down past VERSION and HUD to MAZURI
        nav(l, Ui.NAV_DOWN);
        assertEquals(Launcher.OT_VERSION, l.ui.focus);
        nav(l, Ui.NAV_DOWN);
        assertEquals("down from the last tab: the page, not the bottom bar's BACK", VERSION_ROW, l.ui.focus);
        nav(l, Ui.NAV_DOWN);
        nav(l, Ui.NAV_DOWN);
        assertEquals(MAZURI_ROW, l.ui.focus);
        nav(l, Ui.NAV_OK);
        assertEquals(Launcher.M_CONFIRM, l.modal);
        nav(l, Ui.NAV_OK); // on NO
        assertEquals(Launcher.M_NONE, l.modal);
        assertEquals(PrefKeys.CLASSIC, version(prefs));
        assertEquals("still on VERSION: the dialog's NO isn't taken for the first tab", Launcher.OT_VERSION, l.optionsTab);
        assertEquals("the selection is back on the row", MAZURI_ROW, l.ui.focus);
        nav(l, Ui.NAV_OK);
        assertEquals(Launcher.M_CONFIRM, l.modal);
        nav(l, Ui.NAV_RIGHT);
        assertEquals(YES, l.ui.focus);
        nav(l, Ui.NAV_OK);
        assertEquals(PrefKeys.MOBILE, version(prefs));
        assertTrue(stage(prefs, PrefKeys.STAGES125));
    }

    @Test
    public void withoutTheJarTheRowsStayNoJar() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        MemPrefs prefs = new MemPrefs();
        prefs.putBoolean(PrefKeys.EXTRAS, PrefKeys.CHUNNAN3, true);
        Launcher l = versionTab(p, prefs);
        assertEquals("VERSION, HUD and both stages", 4, count("NO JAR"));
        assertEquals(0, count(Launcher.NEEDS_MOBILE));
        tap(l, MAZURI_ROW);
        assertEquals("no question: the jar picker", Launcher.M_NONE, l.modal);
        assertTrue(p.calls.contains("chooseHdJar"));
        assertEquals(PrefKeys.CLASSIC, version(prefs));
        assertTrue(stage(prefs, PrefKeys.CHUNNAN3));
        // a stored MOBILE without the jar is still no MOBILE: NO JAR, not NEEDS MOBILE
        prefs.putString(PrefKeys.ART, PrefKeys.KEY_ART, PrefKeys.MOBILE);
        frames(l, 1);
        assertEquals(4, count("NO JAR"));
    }

    @Test
    public void theHeadingShortensToFit() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        Launcher l = versionTab(p, new MemPrefs());
        for (int i = 0; i < Launcher.STAGES_HEADINGS.length; i++) {
            String s = Launcher.STAGES_HEADINGS[i];
            last = new TextGfx();
            l.ui.begin(last, 960, 540, 1);
            l.stagesHeading(0, 0, l.ui.textW(Ui.F_BOLD, 16, s, 0.5f));
            l.ui.end();
            assertTrue(s, last.texts.contains(s));
            assertTrue("every form says MOBILE", s.contains("MOBILE ONLY"));
        }
    }
}
