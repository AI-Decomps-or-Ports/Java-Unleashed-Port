package unleashed.desktop;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * The stages125 extra (docs/STAGES125.md) on the desktop runner, fixed clock, Classic gameplay, MOBILE
 * JAVA art: (1) switching it on changes no frame of the Chun-Nan act 1 regression script (nothing changes
 * unless a 240x320 stage is started); (2) Mazuri act 1 from the stage selection's fourth zone: played to
 * the goal, results, its rank in its own record store, then the final boss; the save never holds level 8,
 * and the same save with the option off opens without it; (3) story mode: after Spagonia act 2's results
 * and emerald comes Mazuri; (4) the same for Chun-Nan act 3 (its own option): no frame changes with it on,
 * ZONE1's ACT 3 row to the results, its rank in the same record store after Mazuri's, the save without
 * it; in story mode it comes after Chun-Nan act 2, or after act 1 when night stages are skipped.
 * Needs both of the player's jars (game-files/ or -Dunleashed.gameJar / -Dunleashed.hdJar); skipped
 * without them. Hashes and logs only: no frame is kept.
 */
public class Stages125RunTest {
    private static File jar;
    private static File hdJar;

    @BeforeClass
    public static void setUp() {
        String path = System.getProperty("unleashed.gameJar");
        jar = new File(path != null && !path.isEmpty() ? path : "../game-files/game.jar");
        String hd = System.getProperty("unleashed.hdJar");
        hdJar = new File(hd != null && !hd.isEmpty() ? hd : "../game-files/game_240x320_v125.jar");
    }

    private static String resource(String name) throws Exception {
        try (InputStream in = Stages125RunTest.class.getResourceAsStream("/regression/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Runs {@code script} in a new JVM with MOBILE JAVA art; returns {hashes summary, log, rms dir}. */
    private static Object[] run(String name, String script) throws Exception {
        return run(name, script, null);
    }

    /** Same, with the record stores in {@code storage} (a new folder if null). */
    private static Object[] run(String name, String script, File storage) throws Exception {
        File dir = Files.createTempDirectory("stages125-" + name).toFile();
        File s = new File(dir, "script.txt");
        Files.write(s.toPath(), script.getBytes(StandardCharsets.UTF_8));
        File hashes = new File(dir, "hashes.txt");
        File rms = storage != null ? storage : new File(dir, "rms");
        List<String> cmd = new ArrayList<>(Arrays.asList(
                new File(System.getProperty("java.home"), "bin/java").getPath(),
                "-Djava.awt.headless=true",
                "-cp", System.getProperty("java.class.path"),
                DesktopMain.class.getName(),
                "--jar", jar.getPath(),
                "--hd-jar", hdJar.getPath(), "--art", "mobile", "--hud", "mobile",
                "--gameplay", "classic",
                "--fixed-clock",
                "--script", s.getPath(),
                "--out", new File(dir, "shots").getPath(),
                "--storage", rms.getPath(),
                "--hashes", hashes.getPath()));
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(new File(dir, "log.txt")).start();
        if (!p.waitFor(10, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            fail(name + ": the runner did not finish in 10 minutes");
        }
        String log = new String(Files.readAllBytes(new File(dir, "log.txt").toPath()), StandardCharsets.UTF_8);
        if (p.exitValue() != 0 || !hashes.isFile()) {
            fail(name + ": the runner failed (exit " + p.exitValue() + "):\n" + log);
        }
        return new Object[] {ClassicRegressionTest.Summary.of(Files.readAllLines(hashes.toPath(), StandardCharsets.UTF_8)), log, rms};
    }

    @Test
    public void theOptionAloneChangesNoFrame() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        String lv1 = resource("lv1.txt");
        ClassicRegressionTest.Summary off = (ClassicRegressionTest.Summary) run("off", lv1)[0];
        ClassicRegressionTest.Summary on = (ClassicRegressionTest.Summary) run("on", "1 extras stages125\n" + lv1)[0];
        if (!off.equals(on)) {
            fail("Chun-Nan act 1 with the stages125 extra on differs: " + off.describeDifference(on));
        }
    }

    /** Main menu (unlock-all extra), Continue, the fourth zone's act 1, its intro, then play. */
    private static final String TO_MAZURI = "1 extras stages125,unlockAll\n13 key Down\n14 key q\n18 key Return\n22 key Return\n"
            + "24 key Right\n25 key Right\n26 key Right\n28 key Return\n32 key Return\n40 key q\n";

    /** Presses q (results: next) and Return (intros) every second from {@code from} to {@code to}. */
    private static String pressOn(int from, int to) {
        StringBuilder b = new StringBuilder();
        for (int t = from; t < to; t += 2) {
            b.append(t).append(" key q\n").append(t + 1).append(" key Return\n");
        }
        return b.toString();
    }

    @Test
    public void mazuriFromTheFourthZoneToResultsRankAndTheFinalBoss() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        // into the air, then onto the goal (desktop teleport): results, next: the final boss's intro and stage
        String script = TO_MAZURI + "42 key Up\n42.15 teleport 9450,230\n" + pressOn(50, 70);
        Object[] r = run("mazuri", script);
        String log = (String) r[1];
        assertTrue(log, log.contains("stages125: level 8 from 240x320 pack 20"));
        assertTrue(log, log.contains("stages125: level 8 cleared, next: level 7"));
        assertFalse(log, log.contains("Exception"));
        ClassicRegressionTest.Summary s = (ClassicRegressionTest.Summary) r[0];
        assertTrue("frames: " + s.frames, s.frames > 500);
        File rms = (File) r[2];
        assertNoLevel8(rms);
        byte[] ranks = record(new File(rms, "rms-x125.rs"));
        assertTrue("Mazuri's rank is kept", ranks != null && ranks.length == 2 && ranks[0] == 1 && ranks[1] >= 1 && ranks[1] <= 4);

        // the same save with the option off: the game's own menus, no exception, the save as it was
        String off = "13 key Down\n14 key q\n18 key Return\n22 key Return\n24 key Right\n25 key Right\n26 key Right\n27 key Right\n"
                + "29 key q\n";
        File copy = Files.createTempDirectory("stages125-offsave").toFile();
        for (File f : rms.listFiles()) {
            Files.copy(f.toPath(), new File(copy, f.getName()).toPath());
        }
        Object[] r2 = run("off", off, copy);
        assertFalse((String) r2[1], ((String) r2[1]).contains("Exception"));
        assertFalse((String) r2[1], ((String) r2[1]).contains("stages125: level"));
        assertNoLevel8(copy);
        assertArrayEquals(ranks, record(new File(copy, "rms-x125.rs")));
    }

    @Test
    public void storyModeGoesFromSpagoniaActTwoToMazuri() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        // Spagonia act 2 (zone 3, row 2) from the stage selection, its goal, results and emerald, then Mazuri
        String script = "1 extras stages125,unlockAll\n13 key Down\n14 key q\n18 key Return\n22 key Return\n"
                + "24 key Right\n25 key Right\n26 key Down\n28 key Return\n32 key Return\n40 key q\n"
                + "42 key Up\n42.15 teleport 60,640\n";
        StringBuilder q = new StringBuilder();
        for (int t = 44; t < 64; t += 2) {
            q.append(t).append(" key q\n");
        }
        Object[] r = run("story", script + q + "65 key Return\n");
        String log = (String) r[1];
        assertTrue(log, log.contains("stages125: story: level 6 cleared, next: level 8"));
        assertTrue(log, log.contains("stages125: level 8 from 240x320 pack 20"));
        assertFalse(log, log.contains("Exception"));
        assertNoLevel8((File) r[2]);
    }

    @Test
    public void theChunNanOptionAloneChangesNoFrame() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        String lv1 = resource("lv1.txt");
        ClassicRegressionTest.Summary off = (ClassicRegressionTest.Summary) run("cn3off", lv1)[0];
        ClassicRegressionTest.Summary on = (ClassicRegressionTest.Summary) run("cn3on", "1 extras chunnan3\n" + lv1)[0];
        if (!off.equals(on)) {
            fail("Chun-Nan act 1 with the chunnan3 extra on differs: " + off.describeDifference(on));
        }
    }

    /** Main menu (unlock-all extra), Continue, ZONE1's third row (ACT 3), its intro, then play. */
    private static final String TO_CHUN_NAN_3 = "1 extras chunnan3,unlockAll\n13 key Down\n14 key q\n18 key Return\n22 key Return\n"
            + "24 key Down\n25 key Down\n28 key Return\n32 key Return\n40 key q\n";

    @Test
    public void chunNanActThreeFromZoneOneToResultsAndRank() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        // into the air, then into the goal's region (desktop teleport): results, next: Apotos act 1
        String script = TO_CHUN_NAN_3 + "42 down Right\n42.1 key Up\n42.25 teleport 10990,170\n" + pressOn(50, 70);
        Object[] r = run("chunnan3", script);
        String log = (String) r[1];
        assertTrue(log, log.contains("stages125: level 9 from 240x320 pack 14"));
        assertTrue(log, log.contains("stages125: level 9 cleared, next: level 2"));
        assertFalse(log, log.contains("Exception"));
        File rms = (File) r[2];
        assertNoLevel(rms, 9);
        byte[] ranks = record(new File(rms, "rms-x125.rs"));
        assertTrue("Chun-Nan act 3's rank is kept after Mazuri's (none)", ranks != null && ranks.length == 3 && ranks[0] == 1 && ranks[1] == 0
                && ranks[2] >= 1 && ranks[2] <= 4);

        // the same save with the option off: the game's own menus, no exception, the save as it was
        File copy = Files.createTempDirectory("stages125-cn3offsave").toFile();
        for (File f : rms.listFiles()) {
            Files.copy(f.toPath(), new File(copy, f.getName()).toPath());
        }
        Object[] r2 = run("cn3off", "13 key Down\n14 key q\n18 key Return\n22 key Return\n24 key Down\n25 key Down\n27 key q\n", copy);
        assertFalse((String) r2[1], ((String) r2[1]).contains("Exception"));
        assertFalse((String) r2[1], ((String) r2[1]).contains("stages125: level"));
        assertNoLevel(copy, 9);
        assertArrayEquals(ranks, record(new File(copy, "rms-x125.rs")));
    }

    @Test
    public void storyModeGoesFromChunNanActTwoToActThree() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        // Chun-Nan act 2 (night; ZONE1, row 2), into its goal's region once the player moves, results, then act 3
        String script = "1 extras chunnan3,unlockAll\n13 key Down\n14 key q\n18 key Return\n22 key Return\n24 key Down\n"
                + "28 key Return\n32 key Return\n40 key q\n52 key Up\n52.15 teleport 3790,110\n";
        StringBuilder q = new StringBuilder();
        for (int t = 56; t < 76; t += 2) {
            q.append(t).append(" key q\n");
        }
        Object[] r = run("cn3story", script + q + "77 key Return\n");
        String log = (String) r[1];
        assertTrue(log, log.contains("stages125: story: level 1 cleared, next: level 9"));
        assertTrue(log, log.contains("stages125: level 9 from 240x320 pack 14"));
        assertFalse(log, log.contains("Exception"));
        assertNoLevel((File) r[2], 9);
    }

    @Test
    public void storyModeWithoutNightStagesGoesFromChunNanActOneToActThree() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        // Chun-Nan act 1's goal and results; act 2 (night) is skipped (skip night stages extra): act 3 comes next
        String script = "1 extras chunnan3,unlockAll,skipNight\n13 key Down\n14 key q\n18 key Return\n22 key Return\n"
                + "28 key Return\n32 key Return\n40 key q\n42 key Up\n42.15 teleport 140,400\n";
        StringBuilder q = new StringBuilder();
        for (int t = 46; t < 66; t += 2) {
            q.append(t).append(" key q\n");
        }
        Object[] r = run("cn3skip", script + q + "67 key Return\n");
        String log = (String) r[1];
        assertTrue(log, log.contains("stages125: story: level 1 skipped, next: level 9"));
        assertTrue(log, log.contains("stages125: level 9 from 240x320 pack 14"));
        assertFalse(log, log.contains("Exception"));
        assertNoLevel((File) r[2], 9);
    }

    private static void assertNoLevel(File rms, int level) throws java.io.IOException {
        File[] stores = rms.listFiles();
        assertTrue(stores != null && stores.length > 0);
        for (File f : stores) {
            assertFalse("the save mentions level " + level, containsLevelProgress(Files.readAllBytes(f.toPath()), level));
        }
        byte[] sn = record(new File(rms, "rms-sn.rs"));
        assertTrue("the game's record keeps its 203 bytes", sn != null && sn.length == 203);
    }

    private static void assertNoLevel8(File rms) throws java.io.IOException {
        // the save holds no level 8 (byte 7 of record 1 = levelIndex, byte 8 = highest unlocked level)
        File[] stores = rms.listFiles();
        assertTrue(stores != null && stores.length > 0);
        for (File f : stores) {
            byte[] b = Files.readAllBytes(f.toPath());
            assertFalse("the save mentions level 8", containsLevel8Progress(b));
        }
        byte[] sn = record(new File(rms, "rms-sn.rs"));
        assertTrue("the game's record keeps its 203 bytes", sn != null && sn.length == 203);
    }

    /** Record 1 of a record store file (the shim's format, see containsLevel8Progress), or null. */
    private static byte[] record(File f) throws java.io.IOException {
        if (!f.isFile()) {
            return null;
        }
        java.io.DataInputStream in = new java.io.DataInputStream(new java.io.ByteArrayInputStream(Files.readAllBytes(f.toPath())));
        in.readInt();
        in.readInt();
        in.readInt();
        in.readLong();
        in.readInt();
        in.readInt();
        in.readBoolean();
        int n = in.readInt();
        for (int i = 0; i < n; i++) {
            int id = in.readInt();
            byte[] data = new byte[in.readInt()];
            in.readFully(data);
            if (id == 1) {
                return data;
            }
        }
        return null;
    }

    /**
     * True if a record store file (the shim's RecordStore format: magic, format, version, last modified,
     * next id, auth mode, writable, count, then id, length, data per record) holds the game's progress
     * record (203 bytes) with level 8 in it (levelIndex, byte 7, or highestUnlockedLevel, byte 8).
     */
    private static boolean containsLevel8Progress(byte[] file) throws java.io.IOException {
        return containsLevelProgress(file, 8);
    }

    /** As containsLevel8Progress, for level {@code level}. */
    private static boolean containsLevelProgress(byte[] file, int level) throws java.io.IOException {
        java.io.DataInputStream in = new java.io.DataInputStream(new java.io.ByteArrayInputStream(file));
        in.readInt();
        in.readInt();
        in.readInt();
        in.readLong();
        in.readInt();
        in.readInt();
        in.readBoolean();
        int n = in.readInt();
        for (int i = 0; i < n; i++) {
            in.readInt();
            byte[] data = new byte[in.readInt()];
            in.readFully(data);
            if (data.length == 203 && (data[7] == level || data[8] == level)) {
                return true;
            }
        }
        return false;
    }
}
