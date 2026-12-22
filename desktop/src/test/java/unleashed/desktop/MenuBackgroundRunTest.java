package unleashed.desktop;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.menus.MenuScenes;

/**
 * MENU BACKGROUND and MENU EFFECTS (unleashed.port.MenuLook, docs/GAME-CHANGES.md "Menu backgrounds") on
 * the main menu, in the desktop runner on the fixed clock: the main menu shot twice, 0.75 s apart. NIGHT
 * CITY and DAY &amp; NIGHT show only their own colours where the menu art was, and their stars twinkle;
 * a STAGE shows the stage, not the art, by day, by night or split; the effects change the widescreen
 * sides only, and nothing without widescreen. Needs the player's jar (game-files/ or -Dunleashed.gameJar);
 * skipped without it.
 */
public class MenuBackgroundRunTest {
    private static File jar;
    private static final String SCRIPT = "14 key q\n17 shot title\n18 key Return\n21 shot menu\n21.75 shot menu2\n";
    private static final Map<String, int[][]> cache = new HashMap<>();

    @BeforeClass
    public static void setUp() {
        String path = System.getProperty("unleashed.gameJar");
        jar = new File(path != null && !path.isEmpty() ? path : "../game-files/game.jar");
    }

    /** The two main menu shots (pixels, 0xRRGGBB) for MenuLook {@code look} at {@code size}. */
    private static int[][] run(String look, String size) throws Exception {
        String key = look + " " + size;
        if (cache.containsKey(key)) {
            return cache.get(key);
        }
        File dir = Files.createTempDirectory("menubg").toFile();
        File s = new File(dir, "script.txt");
        Files.write(s.toPath(), SCRIPT.getBytes(StandardCharsets.UTF_8));
        List<String> cmd = new ArrayList<>(Arrays.asList(
                new File(System.getProperty("java.home"), "bin/java").getPath(),
                "-Djava.awt.headless=true",
                "-Dunleashed.menulook=" + look,
                "-cp", System.getProperty("java.class.path"),
                DesktopMain.class.getName(),
                "--jar", jar.getPath(), "--size", size, "--fixed-clock", "--end", "23",
                "--script", s.getPath(), "--out", new File(dir, "shots").getPath(), "--storage", new File(dir, "rms").getPath()));
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(new File(dir, "log.txt")).start();
        if (!p.waitFor(5, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            fail(key + ": the runner did not finish in 5 minutes");
        }
        String log = new String(Files.readAllBytes(new File(dir, "log.txt").toPath()), StandardCharsets.UTF_8);
        if (p.exitValue() != 0) fail(key + ": the runner failed (exit " + p.exitValue() + "):\n" + log);
        int[][] shots = {pixels(new File(dir, "shots/menu.png")), pixels(new File(dir, "shots/menu2.png"))};
        cache.put(key, shots);
        return shots;
    }

    private static int[] pixels(File f) throws Exception {
        BufferedImage img = ImageIO.read(f);
        int[] px = img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
        for (int i = 0; i < px.length; i++) px[i] &= 0xFFFFFF;
        return px;
    }

    /** The colours in columns x0..x1-1, rows 30..185 (clear of the bars, left of the buttons). */
    private static Set<Integer> colours(int[] px, int w, int x0, int x1) {
        Set<Integer> s = new HashSet<>();
        for (int y = 30; y < 186; y++) {
            for (int x = x0; x < x1; x++) s.add(px[y * w + x]);
        }
        return s;
    }

    private static Set<Integer> scenePalette() {
        Set<Integer> s = new HashSet<>();
        for (int c : MenuScenes.NIGHT_BANDS) s.add(c);
        for (int c : MenuScenes.SUNSET_BANDS) s.add(c);
        for (int c : MenuScenes.SEAM) s.add(c);
        for (int c : new int[] {0x17247A, 0x101247, 0x57C9FE, 0x090C35, 0xAFE3FE, 0x6FAFE6, 0x4E78CB, 0xFFCA87, 0xE894A9,
                0x492A78, 0x30205D, 0x332264, MenuScenes.STAR_YELLOW, MenuScenes.STAR_PALE, 0x8C8530, 0x5A7AB0}) s.add(c);
        return s;
    }

    private static int same(int[] a, int[] b, int w, int x0, int x1) {
        int n = 0;
        for (int y = 30; y < 186; y++) {
            for (int x = x0; x < x1; x++) if (a[y * w + x] == b[y * w + x]) n++;
        }
        return n;
    }

    @Test
    public void theDefaultsAreTheOriginalMenuStandingStill() throws Exception {
        Assume.assumeTrue("game jar not available", jar.isFile());
        int[][] def = run("", "391x220");
        assertArrayEquals("nothing moves on the original menu", def[0], def[1]);
        assertArrayEquals("ORIGINAL and OFF are the defaults", def[0], run("background=original,effects=off,split=straight", "391x220")[0]);
    }

    @Test
    public void nightCityAndDayAndNightAreOurOwnPixelsAndTwinkle() throws Exception {
        Assume.assumeTrue("game jar not available", jar.isFile());
        int[] art = run("", "391x220")[0];
        for (String look : new String[] {"background=night_city", "background=day_night", "background=day_night,split=straight"}) {
            for (String size : new String[] {"391x220", "176x220"}) {
                int[][] shots = run(look, size);
                int w = Integer.parseInt(size.substring(0, size.indexOf('x')));
                Set<Integer> used = colours(shots[0], w, 0, 28);
                used.addAll(colours(shots[0], w, w - 28, w));
                assertTrue(look + " " + size + ": only the scene's colours where the art was: " + hex(used, scenePalette()),
                        scenePalette().containsAll(used));
                assertNotEquals(look + " " + size + ": the stars twinkle", Arrays.hashCode(shots[0]), Arrays.hashCode(shots[1]));
                for (int i = 0; i < shots[0].length; i++) {
                    if (shots[0][i] != shots[1][i]) {
                        assertTrue("only stars change: " + Integer.toHexString(shots[1][i]), scenePalette().contains(shots[1][i]));
                    }
                }
                if (size.startsWith("391")) {
                    assertTrue("not the art", same(shots[0], art, w, 0, 100) < 100 * 156 / 50);
                }
            }
        }
    }

    @Test
    public void aStageShowsTheStageByDayByNightOrSplit() throws Exception {
        Assume.assumeTrue("game jar not available", jar.isFile());
        int[] art = run("", "391x220")[0];
        for (String stage : new String[] {"apotos", "spagonia"}) {
            int[] day = run("background=stage,stage=" + stage + ",style=day", "391x220")[0];
            int w = 391;
            assertTrue(stage + ": not the menu art", same(day, art, w, 0, 100) < 100 * 156 / 50);
            int[] night = run("background=stage,stage=" + stage + ",style=night", "391x220")[0];
            int[] split = run("background=stage,stage=" + stage + ",style=split,split=straight", "391x220")[0];
            int[] diag = run("background=stage,stage=" + stage + ",style=split", "391x220")[0];
            int seamRows = 0;
            for (int y = 30; y < 186; y++) {
                for (int x = 0; x < 100; x++) {
                    int i = y * w + x;
                    assertEquals(stage + ": by night, colour by colour", MenuScenes.night(day[i]), night[i]);
                    assertEquals(stage + ": split, day on the left", day[i], split[i]);
                    int r = y * w + w - 1 - x;
                    assertEquals(stage + ": split, night on the right", night[r], split[r]);
                }
                // the diagonal seam, where the buttons don't cover it
                int s = MenuScenes.seamLeft(w, 220, y, true);
                boolean seam = true;
                for (int k = 0; k < MenuScenes.SEAM.length; k++) seam &= MenuScenes.SEAM[k] == diag[y * w + s + k];
                if (seam) seamRows++;
            }
            assertTrue(stage + ": the diagonal seam shows on " + seamRows + " rows", seamRows > 30);
        }
        int[][] narrow = run("background=stage,stage=apotos,style=split", "176x220");
        assertNotEquals("the stage scrolls", Arrays.hashCode(narrow[0]), Arrays.hashCode(narrow[1]));
    }

    @Test
    public void effectsChangeOnlyTheWidescreenSides() throws Exception {
        Assume.assumeTrue("game jar not available", jar.isFile());
        int[] art = run("", "391x220")[0];
        int w = 391, left = (w - 176) / 2, right = left + 176;
        for (String fx : new String[] {"darkened", "pattern", "mosaic", "blue_mosaic"}) {
            int[][] shots = run("effects=" + fx, "391x220");
            assertArrayEquals(fx + ": still", shots[0], shots[1]);
            assertEquals(fx + ": the art and buttons untouched", 156 * 176, same(shots[0], art, w, left, right));
            int sides = same(shots[0], art, w, 0, left) + same(shots[0], art, w, right, w);
            assertTrue(fx + ": the sides changed (" + sides + " the same)", sides < 2 * left * 156 / 20);
            assertArrayEquals(fx + ": no widescreen, no effect", run("", "176x220")[0], run("effects=" + fx, "176x220")[0]);
            assertArrayEquals(fx + ": only with MENU BACKGROUND ORIGINAL", run("background=night_city", "391x220")[0],
                    run("background=night_city,effects=" + fx, "391x220")[0]);
        }
        Set<Integer> pattern = colours(run("effects=pattern", "391x220")[0], w, 0, left - 1);
        assertEquals("PIXEL PATTERN: its three colours", new HashSet<>(Arrays.asList(MenuScenes.PATTERN_DARK, MenuScenes.PATTERN_STRIPE,
                MenuScenes.PATTERN_CHECK)), pattern);
    }

    private static String hex(Set<Integer> used, Set<Integer> palette) {
        StringBuilder sb = new StringBuilder();
        for (int c : used) if (!palette.contains(c)) sb.append(Integer.toHexString(c)).append(' ');
        return sb.toString();
    }
}
