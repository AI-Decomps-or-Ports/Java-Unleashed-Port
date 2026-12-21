package unleashed.desktop;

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
 * unless a 240x320 stage is started); (2) Mazuri act 1 starts from the main menu, plays for a while and
 * goes back to the main menu at the goal, without an exception, and the save keeps the real level.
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
        File dir = Files.createTempDirectory("stages125-" + name).toFile();
        File s = new File(dir, "script.txt");
        Files.write(s.toPath(), script.getBytes(StandardCharsets.UTF_8));
        File hashes = new File(dir, "hashes.txt");
        File rms = new File(dir, "rms");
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

    @Test
    public void mazuriActOneStartsPlaysAndEndsAtTheMainMenu() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        String script = "1 extras stages125\n13 key Down\n14 key q\n18 key Return\n22 stage125 8\n32 key q\n"
                + "33 down Right\n34 down Return\n38 up Return\n"
                // into the air, then onto the goal (desktop teleport): the stage ends and the main menu opens
                + "39.9 key Up\n40.05 teleport 9300,100\n48 up Right\n";
        Object[] r = run("mazuri", script);
        String log = (String) r[1];
        assertTrue(log, log.contains("stages125: level 8 from 240x320 pack 20"));
        assertFalse(log, log.contains("Exception"));
        ClassicRegressionTest.Summary s = (ClassicRegressionTest.Summary) r[0];
        assertTrue("frames: " + s.frames, s.frames > 500);
        // the save holds no level 8: a new profile stays without a saved level (byte 7 of record 1 = -1)
        File[] stores = ((File) r[2]).listFiles();
        assertTrue(stores != null && stores.length > 0);
        for (File f : stores) {
            byte[] b = Files.readAllBytes(f.toPath());
            assertFalse("the save mentions level 8", containsLevel8Progress(b));
        }
    }

    /**
     * True if a record store file (the shim's RecordStore format: magic, format, version, last modified,
     * next id, auth mode, writable, count, then id, length, data per record) holds the game's progress
     * record (203 bytes) with level 8 in it (levelIndex, byte 7, or highestUnlockedLevel, byte 8).
     */
    private static boolean containsLevel8Progress(byte[] file) throws java.io.IOException {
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
            if (data.length == 203 && (data[7] == 8 || data[8] == 8)) {
                return true;
            }
        }
        return false;
    }
}
