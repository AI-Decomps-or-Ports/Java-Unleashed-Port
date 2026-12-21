package unleashed.pc;

import static org.junit.Assert.*;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;
import unleashed.launcher.Ui;

/** The PC version's plain parts: folders, settings files, keys, scaling, the launcher's drawing. No game files. */
public class PcTest {
    private static Map<String, String> env(String... kv) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    @Test
    public void foldersFollowEachSystemsConventions() {
        PcPaths w = PcPaths.of(env("APPDATA", "C:\\U\\a\\AppData\\Roaming", "LOCALAPPDATA", "C:\\U\\a\\AppData\\Local"),
                "Windows 11", "C:\\U\\a");
        assertTrue(w.settings.getPath().contains("Roaming"));
        assertTrue(w.saves.getPath().contains("Roaming"));
        assertTrue(w.game.getPath().contains("Local"));
        assertTrue(w.settings.getPath().contains(PcPaths.NAME));

        PcPaths m = PcPaths.of(env(), "Mac OS X", "/Users/a");
        assertEquals(new File("/Users/a/Library/Application Support/SonicUnleashedJava/saves"), m.saves);
        assertEquals(new File("/Users/a/Library/Logs/SonicUnleashedJava"), m.logs);

        PcPaths l = PcPaths.of(env("XDG_CONFIG_HOME", "/x/conf", "XDG_DATA_HOME", "relative/ignored"), "Linux", "/home/a");
        assertEquals(new File("/x/conf/sonic-unleashed-java"), l.settings);
        assertEquals(new File("/home/a/.local/share/sonic-unleashed-java/game"), l.game);

        PcPaths p = PcPaths.of(env("UNLEASHED_PC_HOME", "/portable", "APPDATA", "C:\\x"), "Windows 10", "C:\\U");
        assertEquals(new File("/portable/settings"), p.settings);
        assertEquals(new File("/portable/hdart/game_240x320.jar"), p.hdJar);
    }

    @Test
    public void settingsAreSavedAtOnceAndReadBack() throws Exception {
        File dir = Files.createTempDirectory("pcprefs").toFile();
        PcPrefs a = new PcPrefs(dir);
        assertEquals(176, a.getInt("display", "width", 176));
        assertTrue(a.putInt("display", "width", 390));
        assertTrue(a.putBoolean("display", "fullscreen", true));
        assertTrue(a.putString("art", "art", "mobile"));
        assertTrue(new File(dir, "display.properties").isFile());
        assertFalse(new File(dir, "display.properties.new").exists());
        PcPrefs b = new PcPrefs(dir);
        assertEquals(390, b.getInt("display", "width", 176));
        assertTrue(b.getBoolean("display", "fullscreen", false));
        assertEquals("mobile", b.getString("art", "art", "classic"));
        b.putBoolean("display", "fullscreen", false);
        assertTrue("a still has what it read", a.getBoolean("display", "fullscreen", false));
        a.reload();
        assertFalse(a.getBoolean("display", "fullscreen", true));
        assertTrue(a.remove("art", "art"));
        assertFalse(new PcPrefs(dir).contains("art", "art"));
    }

    @Test
    public void keyboardDefaultsMatchTheAndroidTableAndSurviveSaving() {
        PcKeyMap k = PcKeyMap.defaults();
        assertEquals(50, k.get(KeyEvent.VK_UP));
        assertEquals(50, k.get(KeyEvent.VK_Z));
        assertEquals(53, k.get(KeyEvent.VK_X));
        assertEquals(53, k.get(KeyEvent.VK_ENTER));
        assertEquals(56, k.get(KeyEvent.VK_S));
        assertEquals(PcKeyMap.SOFT_RIGHT, k.get(KeyEvent.VK_ESCAPE));
        assertEquals(PcKeyMap.SOFT_LEFT, k.get(KeyEvent.VK_Q));
        assertEquals(49, k.get(KeyEvent.VK_1));
        assertEquals(0, k.get(KeyEvent.VK_F11));
        PcKeyMap copy = PcKeyMap.parse(k.serialize());
        assertEquals(k.entries(), copy.entries());
        PcKeyMap custom = PcKeyMap.parse("65:50,bad,66:999");
        assertEquals(50, custom.get(65));
        assertEquals(0, custom.get(66));
        assertEquals(PcKeyMap.defaults().entries(), PcKeyMap.parse("").entries());
    }

    @Test
    public void aGameKeyHeldByTwoSourcesIsPressedOnceAndReleasedLast() {
        List<String> events = new ArrayList<>();
        HeldKeys h = new HeldKeys(c -> events.add("+" + c), c -> events.add("-" + c));
        h.set("key38", 50);
        h.set("key87", 50);
        h.set("key38", 0);
        assertEquals(List.of("+50"), events);
        h.set("key87", 0);
        assertEquals(List.of("+50", "-50"), events);
        h.set("pad0:a", 53);
        h.set("pad0:a", 53); // a repeat changes nothing
        h.releaseAll();
        assertEquals(List.of("+50", "-50", "+53", "-53"), events);
    }

    @Test
    public void picturesScaleByWholeNumbersWhenAsked() {
        assertArrayEquals(new int[] {520, 0, 880, 1100}, PixelFit.fit(1920, 1100, 176, 220, true)); // 5x
        int[] fill = PixelFit.fit(1920, 1080, 176, 220, false);
        assertEquals(1080, fill[3]);
        assertArrayEquals(new int[] {0, 37, 100, 125}, PixelFit.fit(100, 200, 176, 220, true)); // smaller: shrinks
        assertEquals(3, PixelFit.wholeScale(1728, 932, 480, 270));
        assertEquals(1, PixelFit.wholeScale(10, 10, 480, 270));
        assertEquals(3, PcLauncher.scaleFor(810));
        assertEquals(4, PcLauncher.scaleFor(1080));
        assertEquals(1, PcLauncher.scaleFor(100));
    }

    @Test
    public void gameDataPathsCannotLeaveTheFolder() {
        File d = new File("/data/game");
        assertEquals(new File(d, "0"), PcHost.resolve(d, "/0"));
        assertEquals(new File(d, "META-INF/MANIFEST.MF"), PcHost.resolve(d, "META-INF/MANIFEST.MF"));
        assertNull(PcHost.resolve(d, "../saves/x"));
        assertNull(PcHost.resolve(d, "/"));
        assertNull(PcHost.resolve(d, "C:/Windows/x"));
    }

    @Test
    public void launcherKeysAndTheGameCommand() {
        assertEquals(Ui.NAV_UP, PcLauncher.navKey(KeyEvent.VK_W));
        assertEquals(Ui.NAV_OK, PcLauncher.navKey(KeyEvent.VK_ENTER));
        assertEquals(Ui.NAV_BACK, PcLauncher.navKey(KeyEvent.VK_ESCAPE));
        assertEquals(-1, PcLauncher.navKey(KeyEvent.VK_F5));
        List<String> cmd = PcLauncher.gameCommand();
        assertEquals("--play", cmd.get(cmd.size() - 1));
        assertTrue(cmd.contains(PcMain.class.getName()));
    }

    @Test
    public void bugReportHasOnlyTheAllowlistAndNoPrivateText() throws Exception {
        File home = Files.createTempDirectory("pcreport").toFile();
        PcPaths paths = PcPaths.of(env("UNLEASHED_PC_HOME", home.getPath()), "Windows 11", "C:\\Users\\someone");
        PcPrefs prefs = new PcPrefs(paths.settings);
        prefs.putString("input", "keymap", "65:50");
        prefs.putInt("display", "width", 99999);
        prefs.putString("display", "scaling", "C:/private/game.jar");
        Throwable t = new IllegalStateException("C:\\Users\\someone\\game.jar");
        t.setStackTrace(new StackTraceElement[] {new StackTraceElement("unleashed.pc.PcGame", "main", "x", 12)});
        unleashed.launcher.LastCrash.record(paths.logs, t);
        unleashed.launcher.BugReport r = PcBugReport.collect(paths, prefs);
        assertTrue(r.body, r.body.contains("Width: 528"));
        assertTrue(r.body.contains("Keys: changed"));
        assertTrue(r.body.contains("Platform: PC"));
        assertTrue(r.body.contains("at unleashed.pc.PcGame#main:12"));
        assertFalse(r.body.contains("someone"));
        assertFalse(r.body.contains("private"));
        assertFalse(r.body.contains("65:50"));
        assertFalse(r.body.contains(home.getPath()));
        assertTrue(PcBugReport.allowedUrl(r.url));
        assertTrue(PcBugReport.allowedUrl("https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/releases/tag/v1"));
        assertFalse(PcBugReport.allowedUrl("https://example.com/AI-Decomps-or-Ports/Java-Unleashed-Port/"));
        assertFalse(PcBugReport.allowedUrl("file:///C:/Windows"));
    }

    /** No blur: the launcher's text and shapes are drawn with no in-between colours. */
    @Test
    public void launcherDrawingHasNoAntiAliasing() {
        BufferedImage img = new BufferedImage(200, 60, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.scale(0.5, 0.5);
        Java2dGfx gfx = new Java2dGfx();
        gfx.begin(g);
        gfx.fillRect(0, 0, 400, 120, 0xFF020662);
        gfx.text(Ui.F_BOLD, 16, 10, 40, 0xFFFDF24C, "SONIC UNLEASHED", 1);
        gfx.fillPolygon(new float[] {200, 60, 260, 70, 240, 110}, 0xFF03A1FB);
        gfx.strokeCircle(320, 60, 20, 3, 0xFFFFFFFF);
        g.dispose();
        Set<Integer> colours = new HashSet<>();
        for (int y = 0; y < img.getHeight(); y++)
            for (int x = 0; x < img.getWidth(); x++) colours.add(img.getRGB(x, y));
        assertEquals("only the colours drawn: " + colours, 4, colours.size());
        assertTrue("the font was found and drew something", colours.contains(0xFFFDF24C));
        assertTrue("Silkscreen, not a fallback font", Java2dGfx.base(Ui.F_BOLD).getFamily().toLowerCase().contains("silkscreen"));
    }

    @Test
    public void theWindowIconIsWholePixels() {
        BufferedImage a = PcIcon.image(16), b = PcIcon.image(48);
        assertEquals(48, b.getWidth());
        for (int y = 0; y < 48; y++)
            for (int x = 0; x < 48; x++) assertEquals(a.getRGB(x / 3, y / 3), b.getRGB(x, y));
    }
}
