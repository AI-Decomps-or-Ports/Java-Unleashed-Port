package unleashed.pc;

import static org.junit.Assert.*;
import static org.junit.Assert.fail;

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
    public void everyKeyAndButtonHasItsOwnName() throws Exception {
        Map<String, Integer> names = new HashMap<>();
        for (java.lang.reflect.Field f : KeyEvent.class.getFields()) {
            if (!f.getName().startsWith("VK_") || f.getType() != int.class) continue;
            int vk = f.getInt(null);
            Integer other = names.putIfAbsent(Bindings.keyName(vk), vk);
            assertTrue(f.getName() + " is named like key " + other, other == null || other == vk);
        }
        assertEquals("NUMPAD UP", Bindings.keyName(KeyEvent.VK_KP_UP));
        Set<String> buttons = new HashSet<>(java.util.Arrays.asList(PadMap.BUTTONS));
        assertEquals(PadMap.BUTTONS.length, buttons.size());
        // no list repeats a name
        PcKeyMap keys = PcKeyMap.defaults();
        for (int midp : Bindings.ACTIONS) {
            List<String> k = java.util.Arrays.asList(Bindings.keysText(keys, midp).split(", "));
            assertEquals(Bindings.keysText(keys, midp), k.size(), new HashSet<>(k).size());
        }
    }

    @Test
    public void theBugReportNamesTheScreenModeInUse() throws Exception {
        PcPrefs p = new PcPrefs(Files.createTempDirectory("report").toFile());
        assertTrue(PcBugReport.settings(p, false).contains("\nScreen: window\n"));
        PcWindows.saveMode(p, PcWindows.BORDERLESS);
        assertTrue(PcBugReport.settings(p, false).contains("\nScreen: borderless\n"));
    }

    @Test
    public void smallListLetteringIsAWholeMultipleOfTheFontsDesignSize() {
        assertEquals(8, FineText.pixelSize(0.5f));     // a window under 540 high: the launcher is 8 px too
        assertEquals(16, FineText.pixelSize(1f));      // 1280x720 (2x): 8 px would be too small to read
        assertEquals(16, FineText.pixelSize(2f));      // 1920x1080 (4x): half the launcher's 32 px
        assertEquals(24, FineText.pixelSize(2.5f));    // 2560x1440 (5x): 24 of 40 px
        for (float s = 0.5f; s < 6; s += 0.01f) assertEquals(0, FineText.pixelSize(s) % 8);
        assertEquals(0x123456, FineText.mix(0x123456, 0x010333, 0));
        assertEquals(0x010333, FineText.mix(0xFFFFFF, 0x010333, 255));
    }

    @Test
    public void theControllerMappingFileIsThereAndAddsNothing() throws Exception {
        // Jamepad logs a stack trace when its mapping file is missing; this one is comments only
        try (java.io.InputStream in = Gamepads.class.getResourceAsStream(Gamepads.MAPPINGS)) {
            assertNotNull(in);
            String text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            assertFalse(text.isEmpty()); // an empty file makes Jamepad complain too
            for (String line : text.split("\n")) assertTrue(line, line.isEmpty() || line.startsWith("#"));
        }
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

        if (File.separatorChar == '/') { // Linux paths are only absolute where they are used (not on a Windows test machine)
            PcPaths l = PcPaths.of(env("XDG_CONFIG_HOME", "/x/conf", "XDG_DATA_HOME", "relative/ignored"), "Linux", "/home/a");
            assertEquals(new File("/x/conf/sonic-unleashed-java"), l.settings);
            assertEquals(new File("/home/a/.local/share/sonic-unleashed-java/game"), l.game);
        }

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
        assertEquals(2, PcLauncher.scaleFor(720)); // 540 of 720: bars, but sharp letters
        assertEquals(5, PcLauncher.scaleFor(1440));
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
    public void thePhoneSoundIsInTheJarWithItsLicence() throws Exception {
        assertTrue("MUSIC SOUND shows on SETTINGS > SOUND", PcAudio.hasPhoneSound());
        assertNotNull(PcAudio.class.getResource("/unleashed/pc/sound/NOTICE"));
        assertNotNull(PcAudio.class.getResource("/unleashed/pc/sound/LICENSE-2.0.txt"));
        try (java.io.InputStream in = PcAudio.class.getResourceAsStream(PcAudio.PHONE_BANK)) {
            javax.sound.midi.Soundbank b = javax.sound.midi.MidiSystem.getSoundbank(new java.io.BufferedInputStream(in));
            assertEquals("128 programs and the drum kit on every drum program", 256, b.getInstruments().length);
            assertTrue(b.getDescription() + b.getName(), b.getName().contains("Sonivox"));
        }
    }

    @Test
    public void launcherKeysAndTheGameCommand() {
        assertEquals(Ui.NAV_UP, PcLauncher.navKey(KeyEvent.VK_W));
        assertEquals(Ui.NAV_OK, PcLauncher.navKey(KeyEvent.VK_ENTER));
        assertEquals(Ui.NAV_BACK, PcLauncher.navKey(KeyEvent.VK_ESCAPE));
        assertEquals("the previous / next tab", Ui.NAV_PREV_TAB, PcLauncher.navKey(KeyEvent.VK_PAGE_UP));
        assertEquals(Ui.NAV_NEXT_TAB, PcLauncher.navKey(KeyEvent.VK_PAGE_DOWN));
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
        assertTrue("the Discord invite, exactly", PcBugReport.allowedUrl(unleashed.launcher.Links.DISCORD));
        assertFalse(PcBugReport.allowedUrl(unleashed.launcher.Links.DISCORD + "/../x"));
        assertFalse(PcBugReport.allowedUrl("https://discord.gg/another"));
    }

    @Test
    public void controllerMapDefaultsAndSaving() {
        PadMap m = PadMap.defaults();
        assertEquals(53, m.get("A"));
        assertEquals(50, m.get("B"));
        assertEquals(PcKeyMap.SOFT_RIGHT, m.get("BACK"));
        assertEquals(m.serialize(), PadMap.parse(m.serialize()).serialize());
        PadMap c = PadMap.parse("A:50,NOPE:53,B:999");
        assertEquals(50, c.get("A"));
        assertEquals(0, c.get("B"));
        assertEquals(PadMap.defaults().serialize(), PadMap.parse(null).serialize());
    }

    @Test
    public void rebindingMovesAKeyAndSaysFromWhere() {
        PcKeyMap k = PcKeyMap.defaults();
        assertEquals("", Bindings.bindKey(k, KeyEvent.VK_L, 53)); // a free key
        assertEquals(53, k.get(KeyEvent.VK_L));
        assertEquals("UP / JUMP", Bindings.bindKey(k, KeyEvent.VK_Z, 53)); // Z was jump: moved
        assertEquals(53, k.get(KeyEvent.VK_Z));
        assertFalse(Bindings.keysFor(k, 50).contains(KeyEvent.VK_Z));
        assertNull("F11 stays fullscreen", Bindings.bindKey(k, KeyEvent.VK_F11, 50));
        assertNull("F12 stays the screenshot", Bindings.bindKey(k, KeyEvent.VK_F12, 50));
        assertEquals(0, k.get(KeyEvent.VK_F11));
        Bindings.clearKeys(k, 56);
        assertEquals("-", Bindings.keysText(k, 56));
        PadMap p = PadMap.defaults();
        assertEquals("BOOST / ATTACK / OK", Bindings.bindButton(p, "A", 50));
        assertEquals("A, B, X, Y, UP", Bindings.buttonsText(p, 50)); // X and Y jump too (the defaults since 0.3.1)
        assertEquals("KEYPAD 0", Bindings.actionName(48));
    }

    @Test
    public void savesBackupRoundTripAndRefusesAnythingElse() throws Exception {
        File home = Files.createTempDirectory("pcbackup").toFile();
        PcPaths paths = PcPaths.of(env("UNLEASHED_PC_HOME", home.getPath()), "Linux", "/home/x");
        paths.saves.mkdirs();
        Files.write(new File(paths.saves, "rms-sn.rs").toPath(), new byte[] {1, 2, 3});
        new PcPrefs(paths.settings).putInt("display", "width", 390);
        new PcPrefs(paths.settings).putString("news", "notes", "not backed up");
        paths.game.mkdirs();
        Files.write(new File(paths.game, "0").toPath(), new byte[] {9}); // game data: never in a backup
        File zip = new File(home, "backup.zip");
        assertEquals(2, SaveBackup.export(paths, zip));
        SaveBackup.Contents c = SaveBackup.read(zip);
        assertEquals(1, c.saves());
        assertEquals(1, c.settings());
        assertFalse(c.files.containsKey("settings/news.properties"));
        // change things, restore, and find the old ones kept
        Files.write(new File(paths.saves, "rms-sn.rs").toPath(), new byte[] {7});
        Files.write(new File(paths.saves, "rms-other.rs").toPath(), new byte[] {8});
        File safety = SaveBackup.restore(paths, c);
        assertArrayEquals(new byte[] {1, 2, 3}, Files.readAllBytes(new File(paths.saves, "rms-sn.rs").toPath()));
        assertFalse(new File(paths.saves, "rms-other.rs").exists());
        assertEquals(2, SaveBackup.read(safety).saves());
        // not a backup: game data, a path out of the folder, no manifest, another format
        for (String bad : new String[] {"0", "../rms-sn.rs", "saves/../../x.rs", "META-INF/MANIFEST.MF", "settings/a.txt"}) {
            File z = zipWith(home, "manifest.properties", "format=1", bad, "x");
            try {
                SaveBackup.read(z);
                fail("accepted " + bad);
            } catch (java.io.IOException expected) {
                // refused
            }
        }
        try {
            SaveBackup.read(zipWith(home, "saves/rms-sn.rs", "x", "settings/display.properties", "width=1"));
            fail("accepted a zip without a manifest");
        } catch (java.io.IOException expected) {
            // refused
        }
        try {
            SaveBackup.read(zipWith(home, "manifest.properties", "format=2", "saves/rms-sn.rs", "x"));
            fail("accepted an unknown format");
        } catch (java.io.IOException expected) {
            // refused
        }
        assertEquals("2026-12-21 16:00", SaveBackup.plain("2026-12-21 16:00\n<script>"));
    }

    private static File zipWith(File dir, String n1, String v1, String n2, String v2) throws Exception {
        File f = File.createTempFile("backup", ".zip", dir);
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(new java.io.FileOutputStream(f))) {
            z.putNextEntry(new java.util.zip.ZipEntry(n1));
            z.write(v1.getBytes("UTF-8"));
            z.putNextEntry(new java.util.zip.ZipEntry(n2));
            z.write(v2.getBytes("UTF-8"));
        }
        return f;
    }

    @Test
    public void windowSettingsAndRememberedPlaces() throws Exception {
        PcPrefs p = new PcPrefs(Files.createTempDirectory("pcwin").toFile());
        assertEquals(PcWindows.WINDOW, PcWindows.mode(p));
        p.putBoolean("display", "fullscreen", true); // the first prototype's setting
        assertEquals(PcWindows.BORDERLESS, PcWindows.mode(p));
        PcWindows.saveMode(p, PcWindows.FULLSCREEN);
        assertEquals(PcWindows.FULLSCREEN, PcWindows.fullscreenKind(p));
        PcWindows.saveMode(p, PcWindows.WINDOW);
        assertEquals(PcWindows.FULLSCREEN, PcWindows.fullscreenKind(p)); // F11 goes back to exclusive
        assertEquals(PcWindows.BORDERLESS, PcWindows.nextMode(PcWindows.WINDOW));
        assertEquals("1280x720", PcWindows.nextSize("auto"));
        assertEquals("auto", PcWindows.nextSize("2560x1440"));
        assertEquals(new java.awt.Dimension(1600, 900), PcWindows.presetSize("1600x900"));
        assertNull(PcWindows.presetSize("auto"));
        java.awt.Rectangle r = PcWindows.parseBounds("100,50,1280,720");
        assertEquals("100,50,1280,720", PcWindows.formatBounds(r));
        assertNull(PcWindows.parseBounds("1,2,3"));
        assertNull("too small", PcWindows.parseBounds("0,0,10,10"));
        java.awt.Rectangle[] two = {new java.awt.Rectangle(0, 0, 1920, 1080), new java.awt.Rectangle(1920, 0, 2560, 1440)};
        assertTrue(PcWindows.onAScreen(new java.awt.Rectangle(2200, 100, 1280, 720), two)); // the second monitor
        assertFalse(PcWindows.onAScreen(new java.awt.Rectangle(5000, 100, 1280, 720), two)); // unplugged
    }

    @Test
    public void screenshotsAreWholePixelsAndGoToPictures() throws Exception {
        BufferedImage src = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        src.setRGB(0, 0, 0xFF0000);
        src.setRGB(2, 1, 0x00FF00);
        BufferedImage big = GameWindow.scaleUp(src, 3);
        assertEquals(9, big.getWidth());
        assertEquals(6, big.getHeight());
        for (int y = 0; y < 6; y++)
            for (int x = 0; x < 9; x++) assertEquals(src.getRGB(x / 3, y / 3), big.getRGB(x, y));
        assertEquals(new File("/home/a/Pictures/SonicUnleashedJava"), PcPaths.of(env(), "Windows 11", "/home/a").pictures);
        if (File.separatorChar == '/') { // as above: a Linux path is absolute on Linux only
            assertEquals(new File("/data/pics/SonicUnleashedJava"), PcPaths.of(env("XDG_PICTURES_DIR", "/data/pics"), "Linux", "/home/a").pictures);
        }
        File ico = File.createTempFile("icon", ".ico");
        PcIcon.main(new String[] {ico.getPath()});
        byte[] b = Files.readAllBytes(ico.toPath());
        assertEquals(1, b[2]); // an icon file
        assertEquals(4, b[4]); // four sizes
    }

    private static PcPrefs tempPrefs() {
        try {
            return new PcPrefs(Files.createTempDirectory("pcfit").toFile());
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Screens (device pixels) the PC picture is checked on; Windows' 125 % / 150 % scaling gives the same device pixels. */
    private static final int[][] SCREENS = {
        {1920, 1080}, {2560, 1440}, {1920, 1200}, {1366, 768}, {3840, 2160}, {3440, 1440},
    };

    @Test
    public void fullscreenFillFillsEveryScreenWithWidescreenOn() {
        for (int[] s : SCREENS) {
            int w = unleashed.launcher.PrefKeys.widescreenWidth(s[0], s[1]);
            for (int[] pic : new int[][] {{w, 220}, {w * 5 / 4, 275}}) { // JAVA CLASSIC, and MOBILE JAVA art (5/4)
                int[] r = PixelFit.fit(s[0], s[1], pic[0], pic[1], false);
                assertArrayEquals(s[0] + "x" + s[1] + " " + pic[0] + "x" + pic[1], new int[] {0, 0, s[0], s[1]}, r);
                // the pixels stay square to within 1 %
                double sx = (double) r[2] / pic[0], sy = (double) r[3] / pic[1];
                assertEquals(1.0, sx / sy, 0.01);
            }
        }
    }

    @Test
    public void fullscreenFillUsesTheWholeHeightWithWidescreenOff() {
        for (int[] s : SCREENS) {
            int[] r = PixelFit.fit(s[0], s[1], 176, 220, false);
            assertEquals(s[1], r[3]);
            assertEquals(0, r[1]);
            assertEquals("square pixels, bars at the sides", Math.round(176.0 * s[1] / 220), r[2], 1);
        }
    }

    @Test
    public void wholeStaysWhole() {
        assertArrayEquals(new int[] {180, 100, 1560, 880}, PixelFit.fit(1920, 1080, 390, 220, true)); // 4x
        assertArrayEquals(new int[] {110, 60, 2340, 1320}, PixelFit.fit(2560, 1440, 390, 220, true)); // 6x
    }

    @Test
    public void maximizedWindowsUseTheirWholeHeightWithFill() {
        // the inside of a maximized window on a 1920x1080 screen at 100 %, 125 % and 150 % (taller title bar and taskbar)
        for (int h : new int[] {1009, 981, 962}) {
            int[] r = PixelFit.fit(1920, h, 390, 220, false);
            assertEquals(h, r[3]);
            assertEquals(0, r[1]);
            assertTrue(r[2] <= 1920);
        }
        // and the window's auto size is the largest whole multiple that fits inside (3x on a 1366x768 laptop, not 2x)
        assertEquals(3, PixelFit.wholeScale(1366 - 16, 728 - 39, 390, 220));
        assertEquals(4, PixelFit.wholeScale(1920 - 16, 1040 - 39, 390, 220));
    }

    @Test
    public void pixelsAreFillUnlessThePlayerChoseWhole() {
        PcPrefs fresh = tempPrefs();
        assertFalse("a player who never chose gets FILL", GameWindow.wholePixels(fresh));
        PcPrefs chose = tempPrefs();
        chose.putBoolean(unleashed.launcher.PrefKeys.DISPLAY, unleashed.launcher.PrefKeys.INTEGER_SCALE, true);
        assertTrue("WHOLE, once chosen, is kept", GameWindow.wholePixels(chose));
    }

    @Test
    public void widescreenTakesTheShapeOfTheGameWindowsMonitor() {
        PcPrefs p = tempPrefs();
        String D = unleashed.launcher.PrefKeys.DISPLAY;
        assertEquals(176, PcGame.gameWidth(p, new java.awt.Rectangle(0, 0, 3440, 1440))); // off stays off
        p.putInt(D, unleashed.launcher.PrefKeys.WIDTH, 352); // turned on on a 16:10 laptop
        assertEquals(390, PcGame.gameWidth(p, new java.awt.Rectangle(1920, 0, 1920, 1080)));
        assertEquals(526, PcGame.gameWidth(p, new java.awt.Rectangle(0, 0, 3440, 1440)));
        assertEquals(352, PcGame.gameWidth(p, null)); // no screen known: as saved
        assertEquals(352, p.getInt(D, unleashed.launcher.PrefKeys.WIDTH, 0)); // the setting itself is unchanged
    }

    @Test
    public void theGameWindowOpensOnItsOwnOrTheLaunchersMonitor() {
        java.awt.Rectangle[] screens = {new java.awt.Rectangle(0, 0, 1920, 1080), new java.awt.Rectangle(1920, 0, 2560, 1440)};
        assertEquals(1, PcWindows.openingScreen(new java.awt.Rectangle(2000, 100, 1280, 720), null, screens));
        assertEquals(1, PcWindows.openingScreen(null, new java.awt.Rectangle(1920, 0, 2560, 1440), screens));
        assertEquals("a remembered place wins", 0, PcWindows.openingScreen(new java.awt.Rectangle(10, 10, 800, 600), screens[1], screens));
        assertEquals("an unplugged monitor: the main one", -1,
                PcWindows.openingScreen(new java.awt.Rectangle(5000, 0, 800, 600), new java.awt.Rectangle(5000, 0, 1920, 1080), screens));
    }

    @Test
    public void theLauncherFillsItsWindowAtEverySize() {
        int[][] sizes = {
            {1920, 1080}, {2560, 1440}, {1920, 1200}, {1366, 768}, {3840, 2160}, {3440, 1440},
            {1920, 1009}, {1920, 981}, {1920, 962}, // maximized on 1920x1080 at 100 %, 125 %, 150 %
            {1280, 720}, {1536, 864}, {1280, 641}, // logical sizes (if Windows ever reported them)
            {1440, 810}, {960, 540}, {800, 900}, {721, 721},
        };
        for (int[] s : sizes) {
            int[] lay = PcLauncher.layout(s[0], s[1]);
            int k = lay[0], fw = lay[1], fh = lay[2], extra = lay[3], y = lay[4];
            String m = s[0] + "x" + s[1];
            assertEquals(m, PcLauncher.scaleFor(s[1]), k);
            assertTrue(m + " covers the width", fw * k >= s[0] && fw * k < s[0] + k);
            assertTrue(m + " covers the height", y <= 0 && y + fh * k >= s[1]);
            assertTrue(m + " cuts under one launcher pixel at each edge", -y < k + 1 && fh * k + y - s[1] < k + 1);
            assertEquals(m, PcLauncher.PICTURE_H + 2 * extra, fh);
            assertTrue(m + ": the 270-pixel field is all inside the window",
                    y + extra * k >= 0 && y + (extra + PcLauncher.PICTURE_H) * k <= s[1]);
        }
        assertArrayEquals(new int[] {4, 480, 270, 0, 0}, PcLauncher.layout(1920, 1080)); // exactly 16:9: as before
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
