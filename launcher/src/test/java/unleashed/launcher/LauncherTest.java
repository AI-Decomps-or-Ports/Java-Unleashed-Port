package unleashed.launcher;

import static org.junit.Assert.*;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** The shared launcher's flow, with a fake platform (no drawing, no game files). */
public class LauncherTest {
    static final class FakePlatform implements Platform {
        final List<String> calls = new ArrayList<String>();
        File game = new File("/nonexistent/game");
        boolean hdJar;
        long now;
        @Override public String name() { return "PC"; }
        @Override public String device() { return "computer"; }
        @Override public String version() { return "0.0"; }
        @Override public String commit() { return "abc1234"; }
        @Override public long uptimeMillis() { return now; }
        @Override public File gameDir() { return game; }
        @Override public void chooseGameFile() { calls.add("chooseGameFile"); }
        @Override public void chooseHdJar() { calls.add("chooseHdJar"); }
        @Override public boolean hasHdJar() { return hdJar; }
        @Override public void forgetHdJar() { calls.add("forgetHdJar"); }
        @Override public void play() { calls.add("play"); }
        @Override public void quit() { calls.add("quit"); }
        @Override public void musicChanged() { calls.add("musicChanged"); }
        @Override public void playTrack(int track) { calls.add("playTrack " + track); }
        @Override public int playingTrack() { return -1; }
        @Override public int widescreenWidth() { return 390; }
        @Override public boolean touchScreen() { return false; }
        @Override public void displayChanged() { calls.add("displayChanged"); }
        @Override public String[][] controls() { return new String[][] {{"JUMP", "Z"}}; }
        @Override public String appName() { return "Sonic Unleashed"; }
        @Override public String versionKind() { return "PC"; }
        @Override public BugReport bugReport() { calls.add("bugReport"); return BugReport.of("Version: 0.0\n", ""); }
        @Override public boolean copyText(String text) { calls.add("copy"); return true; }
        boolean noBrowser;
        @Override public boolean openUrl(String url) { calls.add("open " + url); return !noBrowser; }
        @Override public void checkForUpdates() { calls.add("check"); }
        @Override public boolean updatesInstallInApp() { return false; }
        boolean desktop;
        @Override public boolean desktop() { return desktop; }
        boolean sounds;
        @Override public boolean musicSounds() { return sounds; }
        Screens screens;
        @Override public Screens screens() { return screens; }
        boolean editor, pad;
        @Override public boolean hasEditor() { return editor; }
        @Override public void openEditor() { calls.add("openEditor"); }
        @Override public boolean padInUse() { return pad; }
    }

    private static void frames(Launcher l, int n) {
        for (int i = 0; i < n; i++) l.frame(new FakeGfx(), 960, 1);
    }

    private static void nav(Launcher l, int key) {
        l.ui.nav(key);
        frames(l, 2);
    }

    /** A tap in the middle of widget {@code i} of the last frame. */
    private static void tap(Launcher l, int i) {
        float[] r = l.ui.widgetRect(i);
        float cx = (r[0] + r[2]) / 2, cy = (r[1] + r[3]) / 2;
        l.ui.pointer(Ui.P_DOWN, cx, cy, false);
        l.ui.pointer(Ui.P_UP, cx, cy, false);
        frames(l, 2);
    }

    private static Launcher phoneOn(int screen, FakePlatform p, MemPrefs prefs) {
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        Launcher l = new Launcher(p, prefs);
        l.screen = screen;
        frames(l, 1);
        return l;
    }

    @Test
    public void optionsCategoriesSwitchWithL1R1TheTabRowAndATap() {
        FakePlatform p = new FakePlatform();
        Launcher l = phoneOn(Launcher.S_OPTIONS, p, new MemPrefs());
        assertEquals(Launcher.OT_DISPLAY, l.optionsTab);
        nav(l, Ui.NAV_NEXT_TAB);
        assertEquals(Launcher.OT_SOUND, l.optionsTab);
        assertEquals("the selection goes to the open tab", Launcher.OT_SOUND, l.ui.focus);
        nav(l, Ui.NAV_PREV_TAB);
        nav(l, Ui.NAV_PREV_TAB);
        assertEquals("round from the first to the last", Launcher.OT_VERSION, l.optionsTab);
        nav(l, Ui.NAV_LEFT);
        assertEquals("left along the tab row opens that tab", Launcher.OT_MENUS, l.optionsTab);
        tap(l, Launcher.OT_CONTROLS);
        assertEquals(Launcher.OT_CONTROLS, l.optionsTab);
        nav(l, Ui.NAV_BACK);
        assertEquals(Launcher.S_HOME, l.screen());
    }

    @Test
    public void upFromAPageLandsOnItsOwnTab() {
        FakePlatform p = new FakePlatform();
        Launcher l = phoneOn(Launcher.S_OPTIONS, p, new MemPrefs());
        nav(l, Ui.NAV_NEXT_TAB);
        nav(l, Ui.NAV_NEXT_TAB);
        assertEquals(Launcher.OT_CONTROLS, l.optionsTab);
        nav(l, Ui.NAV_DOWN);
        assertEquals("down: the page's first row", Launcher.OPTIONS_TABS.length, l.ui.focus);
        nav(l, Ui.NAV_DOWN);
        nav(l, Ui.NAV_UP);
        nav(l, Ui.NAV_UP);
        assertEquals(Launcher.OT_CONTROLS, l.ui.focus);
        assertEquals("not the tab nearest the middle", Launcher.OT_CONTROLS, l.optionsTab);
    }

    @Test
    public void enteringOptionsWithKeysStartsOnTheOpenTab() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        Launcher l = phoneOn(Launcher.S_HOME, p, prefs);
        l.optionsTab = Launcher.OT_GAME;
        nav(l, Ui.NAV_DOWN); // the selection shows on the main menu
        nav(l, Ui.NAV_DOWN);
        nav(l, Ui.NAV_DOWN);
        l.screen = Launcher.S_OPTIONS;
        frames(l, 2);
        assertEquals("the main menu's selection doesn't open another tab", Launcher.OT_GAME, l.optionsTab);
        assertEquals(Launcher.OT_GAME, l.ui.focus);
    }

    @Test
    public void soundHoldsTheLauncherMusicAndKeepsTheKeys() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        Launcher l = phoneOn(Launcher.S_OPTIONS, p, prefs);
        l.optionsTab = Launcher.OT_SOUND;
        frames(l, 1);
        int first = Launcher.OPTIONS_TABS.length;
        // MUSIC VOLUME, LAUNCHER MUSIC, MENU MUSIC, SOUND EFFECTS, EFFECTS VOLUME (no MUSIC SOUND here)
        tap(l, first + 1);
        assertEquals("false", prefs.m.get(PrefKeys.LAUNCHER + "/" + PrefKeys.MUSIC));
        tap(l, first + 2);
        assertEquals("7", prefs.m.get(PrefKeys.EXTRAS + "/" + PrefKeys.LAUNCHER_TRACK));
        assertTrue(p.calls.contains("playTrack -1"));
        tap(l, first + 3);
        assertEquals("true", prefs.m.get(PrefKeys.EXTRAS + "/" + PrefKeys.SFX));
        tap(l, first);
        assertEquals("0", prefs.m.get(PrefKeys.EXTRAS + "/" + PrefKeys.MUSIC_VOLUME));
        assertFalse("PHONE by default", PrefKeys.pcMusicSound(prefs));
    }

    @Test
    public void musicSoundShowsWhereThePlatformHasBoth() {
        FakePlatform p = new FakePlatform();
        p.sounds = true;
        MemPrefs prefs = new MemPrefs();
        Launcher l = phoneOn(Launcher.S_OPTIONS, p, prefs);
        l.optionsTab = Launcher.OT_SOUND;
        frames(l, 1);
        tap(l, Launcher.OPTIONS_TABS.length + 1);
        assertEquals(PrefKeys.SOUND_PC, prefs.m.get(PrefKeys.EXTRAS + "/" + PrefKeys.MUSIC_SOUND));
        assertTrue(PrefKeys.pcMusicSound(prefs));
        assertTrue("the launcher music restarts with it", p.calls.contains("musicChanged"));
        tap(l, Launcher.OPTIONS_TABS.length + 1);
        assertFalse(PrefKeys.pcMusicSound(prefs));
    }

    /** A Gfx that keeps the text drawn (8 units a letter, as FakeGfx). */
    static final class TextGfx implements Gfx {
        final List<String> drawn = new ArrayList<String>();
        @Override public void fillRect(float x, float y, float w, float h, int argb) {}
        @Override public void fillPolygon(float[] xy, int argb) {}
        @Override public float textWidth(int font, float size, String s, float spacing) { return s.length() * (size / 2 + spacing); }
        @Override public void text(int font, float size, float x, float baseline, int argb, String s, float spacing) {
            if (drawn.isEmpty() || !drawn.get(drawn.size() - 1).equals(s)) drawn.add(s); // an outline draws it more than once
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

    private static List<String> texts(Launcher l, float vw) {
        TextGfx t = new TextGfx();
        l.frame(t, vw, 1);
        return t.drawn;
    }

    @Test
    public void displayHasPixelsRightAfterScalingFillByDefault() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        Launcher l = phoneOn(Launcher.S_OPTIONS, p, prefs);
        assertEquals(Launcher.OT_DISPLAY, l.optionsTab);
        List<String> shown = texts(l, 960);
        int scaling = shown.indexOf("SCALING"), pixels = shown.indexOf("PIXELS"), wide = shown.indexOf("WIDESCREEN");
        assertTrue(shown.toString(), scaling >= 0 && scaling < pixels && pixels < wide);
        assertEquals("FILL by default (the picture fills the screen)", "FILL", shown.get(pixels + 1));
        assertFalse(PrefKeys.wholePixels(prefs));
        int first = Launcher.OPTIONS_TABS.length;
        tap(l, first + 1);
        assertEquals("true", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.INTEGER_SCALE));
        assertEquals("WHOLE (SHARPEST)", texts(l, 960).get(pixels + 1));
        // with a controller: down from the tab to SCALING, down to PIXELS, A flips it back
        nav(l, Ui.NAV_NEXT_TAB);
        nav(l, Ui.NAV_PREV_TAB);
        assertEquals(Launcher.OT_DISPLAY, l.ui.focus);
        nav(l, Ui.NAV_DOWN);
        assertEquals(first, l.ui.focus);
        nav(l, Ui.NAV_DOWN);
        assertEquals(first + 1, l.ui.focus);
        nav(l, Ui.NAV_OK);
        assertEquals("false", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.INTEGER_SCALE));
        assertEquals("SCALING is unchanged", null, prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.SCALING));
    }

    @Test
    public void pixelsIsGreyedOutWhenThePictureIsSmoothOrSoft() {
        FakePlatform p = new FakePlatform();
        for (String filtered : new String[] {PrefKeys.SCALING_UPSCALE, PrefKeys.SCALING_SOFT}) {
            MemPrefs prefs = new MemPrefs();
            prefs.putString(PrefKeys.DISPLAY, PrefKeys.SCALING, filtered);
            Launcher l = phoneOn(Launcher.S_OPTIONS, p, prefs);
            List<String> shown = texts(l, 960);
            assertEquals(filtered, "SHARP ONLY", shown.get(shown.indexOf("PIXELS") + 1));
            tap(l, Launcher.OPTIONS_TABS.length + 1);
            assertEquals("pressing it changes nothing", null, prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.INTEGER_SCALE));
            assertEquals("and says what it needs", Launcher.PIXELS_SHARP_ONLY_TOAST, l.toast);
        }
        // the MOBILE art is never blurred, whatever SCALING says: PIXELS applies
        MemPrefs prefs = new MemPrefs();
        prefs.putString(PrefKeys.DISPLAY, PrefKeys.SCALING, PrefKeys.SCALING_SOFT);
        prefs.putString(PrefKeys.ART, PrefKeys.KEY_ART, PrefKeys.MOBILE);
        p.hdJar = true;
        Launcher l = phoneOn(Launcher.S_OPTIONS, p, prefs);
        tap(l, Launcher.OPTIONS_TABS.length + 1);
        assertTrue(PrefKeys.wholePixels(prefs));
    }

    @Test
    public void displayRowsFitThePanelOnEveryScreenShape() {
        // 20:9 phone (2400x1080), 16:9 (the Retroid Pocket Duo's 1920x1080), 800x480, 4:3
        for (float vw : new float[] {1200, 960, 900, 720}) {
            FakePlatform p = new FakePlatform();
            Launcher l = phoneOn(Launcher.S_OPTIONS, p, new MemPrefs());
            l.frame(new FakeGfx(), vw, 1);
            int first = Launcher.OPTIONS_TABS.length;
            float[] last = l.ui.widgetRect(first + 3); // FRAME RATE, the fourth row
            float[] pixels = l.ui.widgetRect(first + 1);
            assertTrue("inside the panel at " + vw, last[3] <= Launcher.TAB_PANEL_Y + Launcher.TAB_PANEL_H);
            float panelW = Math.min(820, vw - 80);
            assertTrue("PIXELS is a full-width row at " + vw, pixels[0] >= (vw - panelW) / 2 && pixels[2] <= (vw + panelW) / 2);
        }
    }

    @Test
    public void gameplayIsARowOfGame() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        Launcher l = phoneOn(Launcher.S_OPTIONS, p, prefs);
        l.optionsTab = Launcher.OT_GAME;
        frames(l, 1);
        tap(l, Launcher.OPTIONS_TABS.length);
        assertTrue(PrefKeys.advance(prefs));
    }

    @Test
    public void menusTabHoldsMenusAndTheMenuBackgroundRows() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        Launcher l = phoneOn(Launcher.S_OPTIONS, p, prefs);
        l.optionsTab = Launcher.OT_MENUS;
        frames(l, 1);
        int first = Launcher.OPTIONS_TABS.length;
        // MENUS (moved here from GAME), MENU BACKGROUND, MENU EFFECTS (greyed: no widescreen); the rest of the
        // screen's widgets (soft keys) come after the rows, so the rows are counted from NIGHT CITY's two
        int original = l.ui.widgetCount();
        tap(l, first);
        assertTrue(PrefKeys.settingsInGame(prefs));
        tap(l, first + 2);
        assertEquals("greyed without widescreen: nothing stored", null, prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.MENU_EFFECTS));
        prefs.putInt(PrefKeys.DISPLAY, PrefKeys.WIDTH, 391);
        frames(l, 1);
        tap(l, first + 2);
        assertEquals("darkened", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.MENU_EFFECTS));
        // MENU BACKGROUND: NIGHT CITY (no more rows: no effects), DAY & NIGHT (SPLIT LINE), STAGE (MENU STAGE, STYLE)
        tap(l, first + 1);
        assertEquals("night_city", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.MENU_BACKGROUND));
        int two = l.ui.widgetCount();
        assertEquals("MENU EFFECTS only with ORIGINAL", original - 1, two);
        tap(l, first + 1);
        assertEquals("day_night", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.MENU_BACKGROUND));
        assertEquals("SPLIT LINE", two + 1, l.ui.widgetCount());
        tap(l, first + 2);
        assertEquals("straight", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.MENU_SPLIT_LINE));
        tap(l, first + 1);
        assertEquals("stage", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.MENU_BACKGROUND));
        assertEquals("DAY when STAGE is first picked", "day", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.MENU_STAGE_STYLE));
        assertEquals("MENU STAGE, STYLE", two + 2, l.ui.widgetCount());
        tap(l, first + 2);
        tap(l, first + 2);
        tap(l, first + 2);
        assertEquals("spagonia", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.MENU_STAGE));
        tap(l, first + 2);
        assertEquals("no MAZURI without the 240x320 art: back to CYCLE", "cycle", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.MENU_STAGE));
        tap(l, first + 3);
        tap(l, first + 3);
        assertEquals("split", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.MENU_STAGE_STYLE));
        assertEquals("SPLIT LINE for a split stage", two + 3, l.ui.widgetCount());
        tap(l, first + 1);
        assertEquals("original", prefs.m.get(PrefKeys.DISPLAY + "/" + PrefKeys.MENU_BACKGROUND));
    }

    @Test
    public void gameHoldsOnlyGameplayRows() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        prefs.putString(PrefKeys.DISPLAY, PrefKeys.MENU_BACKGROUND, "night_city");
        Launcher l = phoneOn(Launcher.S_OPTIONS, p, prefs);
        l.optionsTab = Launcher.OT_MENUS;
        frames(l, 1);
        int menus = l.ui.widgetCount(); // MENUS, MENU BACKGROUND
        l.optionsTab = Launcher.OT_GAME;
        frames(l, 1);
        // GAMEPLAY, FAST SPIN DASH, RING LOSS, DROWN WARNING (MENUS moved to its own tab)
        assertEquals(menus + 2, l.ui.widgetCount());
    }

    @Test
    public void extrasSoundTestIsATabAndBackGoesHomeWithTheMusic() {
        FakePlatform p = new FakePlatform();
        Launcher l = phoneOn(Launcher.S_EXTRAS, p, new MemPrefs());
        nav(l, Ui.NAV_NEXT_TAB);
        assertEquals(Launcher.ET_PLAY, l.extrasTab);
        assertEquals(Launcher.S_EXTRAS, l.screen());
        nav(l, Ui.NAV_NEXT_TAB);
        assertEquals(Launcher.S_SOUND_TEST, l.screen());
        assertTrue("the launcher's music stops", p.calls.contains("playTrack -2"));
        nav(l, Ui.NAV_NEXT_TAB);
        assertEquals(Launcher.S_EXTRAS, l.screen());
        assertEquals(Launcher.ET_STAGES, l.extrasTab);
        assertTrue("and comes back", p.calls.contains("playTrack -1"));
        tap(l, Launcher.ET_SOUND_TEST);
        assertEquals(Launcher.S_SOUND_TEST, l.screen());
        p.calls.clear();
        nav(l, Ui.NAV_BACK);
        assertEquals(Launcher.S_HOME, l.screen());
        assertTrue(p.calls.contains("playTrack -1"));
    }

    @Test
    public void firstRunShowsTheAiNoticeAndContinueRemembersIt() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        Launcher l = new Launcher(p, prefs);
        assertEquals(Launcher.S_DISCLOSURE, l.screen());
        frames(l, 1);
        nav(l, Ui.NAV_OK); // CONTINUE has the focus from the start
        assertEquals("true", prefs.m.get(PrefKeys.LAUNCHER + "/" + PrefKeys.AI_ACKNOWLEDGED));
        assertEquals("no game data: set up", Launcher.S_SETUP, l.screen());
        assertEquals(Launcher.S_SETUP, new Launcher(p, prefs).screen());
    }

    @Test
    public void backOnTheFirstNoticeLeavesWithoutRemembering() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        Launcher l = new Launcher(p, prefs);
        frames(l, 1);
        nav(l, Ui.NAV_BACK);
        assertTrue(p.calls.contains("quit"));
        assertFalse(prefs.contains(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED));
    }

    @Test
    public void setupChooseFileAsksThePlatform() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        Launcher l = new Launcher(p, prefs);
        frames(l, 1);
        nav(l, Ui.NAV_DOWN); // first key press shows the focus (CHOOSE FILE, the first widget)
        nav(l, Ui.NAV_OK);
        assertTrue(p.calls.toString(), p.calls.contains("chooseGameFile"));
    }

    @Test
    public void aRefusedFileShowsWhyAndNoInstall() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        Launcher l = new Launcher(p, prefs);
        GameFile.Check c = GameFile.check(new java.io.ByteArrayInputStream("not a jar".getBytes()));
        assertFalse(c.ok);
        l.fileChosen("notes.txt", c);
        frames(l, 2);
        assertEquals(Launcher.S_SETUP, l.screen());
    }

    @Test
    public void reportBugShowsTheReportFirstAndBackReturns() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        Launcher l = new Launcher(p, prefs);
        l.bugReport.enter(Launcher.S_SETUP);
        frames(l, 2);
        assertEquals(Launcher.S_BUG_REPORT, l.screen());
        assertTrue(p.calls.contains("bugReport"));
        assertFalse("nothing sent or copied by opening it", p.calls.contains("copy") || p.calls.toString().contains("open "));
        nav(l, Ui.NAV_BACK);
        assertEquals(Launcher.S_SETUP, l.screen());
    }

    @Test
    public void bugReportUrlCarriesExactlyTheBody() throws Exception {
        BugReport r = BugReport.of("Version: 1\nOS: Windows 11\n", "Exception: java.lang.IllegalStateException\nat unleashed.pc.PcGame#main:3\n");
        assertNotNull(r.url);
        assertTrue(r.url.startsWith(BugReport.ISSUE_URL + "?title="));
        String body = r.url.substring(r.url.indexOf("&body=") + 6);
        assertEquals(r.body, java.net.URLDecoder.decode(body.replace("+", "%2B"), "UTF-8"));
        assertEquals("unknown", BugReport.safeLabel("C:\\Users\\me"));
    }

    @Test
    public void updatesOnThePcOpenTheReleasePage() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        Launcher l = new Launcher(p, prefs);
        l.updates.open();
        frames(l, 1);
        assertEquals(Launcher.S_UPDATES, l.screen());
        assertTrue("on by default, as on Android", l.updates.automatic());
        nav(l, Ui.NAV_BACK);
        assertEquals(Launcher.S_SETUP, l.screen());
    }

    @Test
    public void onADesktopLeavingAsksFirstAndTabIsTheSecondAction() {
        FakePlatform p = new FakePlatform();
        p.desktop = true;
        MemPrefs prefs = new MemPrefs();
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        Launcher l = new Launcher(p, prefs);
        frames(l, 1);
        nav(l, Ui.NAV_BACK); // Esc on the first screen
        assertFalse(p.calls.contains("quit"));
        assertEquals(Launcher.M_QUIT, l.modal);
        nav(l, Ui.NAV_BACK); // Esc again closes the question
        assertEquals(Launcher.M_NONE, l.modal);
        l.screen = Launcher.S_CREDITS;
        frames(l, 1);
        nav(l, Ui.NAV_ALT); // [Tab] AI INFO
        assertEquals(Launcher.S_DISCLOSURE, l.screen());
        final boolean[] ran = {false};
        l.confirm("SURE?", "Text", "YES", "NO", () -> ran[0] = true);
        frames(l, 1);
        nav(l, Ui.NAV_DOWN);
        nav(l, Ui.NAV_RIGHT); // from NO to YES
        nav(l, Ui.NAV_OK);
        assertTrue(ran[0]);
    }

    @Test
    public void aPhoneNeverTakesTheDesktopPath() {
        FakePlatform p = new FakePlatform(); // desktop() false
        MemPrefs prefs = new MemPrefs();
        prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        Launcher l = new Launcher(p, prefs);
        frames(l, 1);
        nav(l, Ui.NAV_BACK);
        assertTrue(p.calls.contains("quit"));
        assertEquals(Launcher.M_NONE, l.modal);
    }

    @Test
    public void hdJarChosenSwitchesTheArtOrExplains() {
        FakePlatform p = new FakePlatform();
        MemPrefs prefs = new MemPrefs();
        Launcher l = new Launcher(p, prefs);
        l.hdJarChosen(null);
        assertEquals(PrefKeys.MOBILE, prefs.getString(PrefKeys.ART, PrefKeys.KEY_ART, null));
        assertTrue(PrefKeys.mobileArt(prefs, true));
        assertFalse("no jar, no MOBILE JAVA", PrefKeys.mobileArt(prefs, false));
        assertTrue("the HUD follows the art until chosen", PrefKeys.mobileHud(prefs, true));
        prefs.putString(PrefKeys.ART, PrefKeys.KEY_HUD, PrefKeys.CLASSIC);
        assertFalse(PrefKeys.mobileHud(prefs, true));
    }

    @Test
    public void gameplayDefaultsToClassic() {
        MemPrefs prefs = new MemPrefs();
        assertFalse(PrefKeys.advance(prefs));
        prefs.putString(PrefKeys.GAMEPLAY, PrefKeys.MODE, PrefKeys.ADVANCE);
        assertTrue(PrefKeys.advance(prefs));
    }

    @Test
    public void settingHelpersMatchAndroid() {
        assertEquals(390, PrefKeys.widescreenWidth(1920, 1080));
        assertEquals(176, PrefKeys.widescreenWidth(1024, 1280));
        assertEquals(528, PrefKeys.widescreenWidth(5120, 1440));
        assertEquals(176, PrefKeys.clampWidth(100));
        assertEquals(528, PrefKeys.clampWidth(900));
        assertEquals(10, PrefKeys.nextVolume(0));
        assertEquals(0, PrefKeys.nextVolume(100));
        assertEquals(70, PrefKeys.nextVolume(65));
        assertEquals(7, PrefKeys.nextLauncherTrack(0));
        assertEquals(0, PrefKeys.validLauncherTrack(3));
    }

    @Test
    public void focusMovesToTheNearestWidgetInThatDirection() {
        List<float[]> rs = new ArrayList<float[]>();
        rs.add(new float[] {0, 0, 100, 40});
        rs.add(new float[] {0, 60, 100, 100});
        rs.add(new float[] {200, 0, 300, 40});
        assertEquals(1, Ui.moveFocus(rs, 0, 1));
        assertEquals(2, Ui.moveFocus(rs, 0, 3));
        assertEquals(0, Ui.moveFocus(rs, 0, 0));
    }

    @Test
    public void creditsNameTheDeviceAndKeepTheAiNote() {
        String[][] rows = Texts.credits("computer");
        boolean ai = false, data = false;
        for (String[] r : rows) {
            ai |= r[0].equals("AI DISCLOSURE") && r[1].equals(Texts.AI_CREDITS_NOTE);
            data |= r[1].contains("stay on this computer");
        }
        assertTrue(ai);
        assertTrue(data);
        assertEquals("SONIC UNLEASHED 0.3 - PC BUILD - COMMIT UNKNOWN", Texts.versionLine("Sonic Unleashed", "0.3", "PC", null));
        assertTrue(Texts.aiDevelopment("PC").contains("this PC port"));
    }
}
