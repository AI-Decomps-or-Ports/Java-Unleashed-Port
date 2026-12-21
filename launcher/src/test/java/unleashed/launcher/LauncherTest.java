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
        @Override public boolean openUrl(String url) { calls.add("open " + url); return true; }
        @Override public void checkForUpdates() { calls.add("check"); }
        @Override public boolean updatesInstallInApp() { return false; }
        boolean desktop;
        @Override public boolean desktop() { return desktop; }
    }

    private static void frames(Launcher l, int n) {
        for (int i = 0; i < n; i++) l.frame(new FakeGfx(), 960, 1);
    }

    private static void nav(Launcher l, int key) {
        l.ui.nav(key);
        frames(l, 2);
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
