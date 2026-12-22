package unleashed.desktop;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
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
 * Rings lost to a hit in Classic gameplay (desktop runner, fixed clock, Apotos act 1, the "hurt 20" script
 * command): with ART: MOBILE JAVA they fly out one by one as the 240x320 build loses them (a ring of 18, each
 * worth one; docs/GAME-CHANGES.md "Rings lost"), not as one ring that gives all of them back; with JAVA
 * CLASSIC the 176x220 original's single ring is kept, unless RING LOSS: SCATTER (GameOptions.ringScatter) asks
 * for the 240x320 pattern. Advance gameplay scatters its own way (AdvanceStageTest).
 * Needs the player's jars (game-files/ or -Dunleashed.gameJar / -Dunleashed.hdJar); skipped without them.
 */
public class RingLossRunTest {
    private static File jar;
    private static File hdJar;

    @BeforeClass
    public static void setUp() {
        String path = System.getProperty("unleashed.gameJar");
        jar = new File(path != null && !path.isEmpty() ? path : "../game-files/game.jar");
        String hd = System.getProperty("unleashed.hdJar");
        hdJar = new File(hd != null && !hd.isEmpty() ? hd : "../game-files/game_240x320_v125.jar");
    }

    /** Main menu (unlock-all extra), Continue, zone 2 act 1 (Apotos), its story and dialog, then a hit holding 20 rings. */
    private static final String SCRIPT = "1 extras unlockAll\n13 key Down\n14 key q\n18 key Return\n22 key Return\n26 key Right\n"
            + "28 key Return\n32 key Return\n36 key Return\n44 key q\n47 key q\n49 hurt 20\n50 shot after\n";

    private static String run(String name, boolean mobile) throws Exception {
        return run(name, mobile, null);
    }

    private static String run(String name, boolean mobile, String jvmOption) throws Exception {
        File dir = Files.createTempDirectory("ringloss-" + name).toFile();
        File s = new File(dir, "script.txt");
        Files.write(s.toPath(), SCRIPT.getBytes(StandardCharsets.UTF_8));
        List<String> cmd = new ArrayList<>(Arrays.asList(
                new File(System.getProperty("java.home"), "bin/java").getPath(),
                "-Djava.awt.headless=true",
                jvmOption != null ? jvmOption : "-Dunleashed.options=",
                "-cp", System.getProperty("java.class.path"),
                DesktopMain.class.getName(),
                "--jar", jar.getPath()));
        if (mobile) cmd.addAll(Arrays.asList("--hd-jar", hdJar.getPath(), "--art", "mobile", "--hud", "mobile"));
        cmd.addAll(Arrays.asList("--size", "484x220", "--gameplay", "classic", "--fixed-clock",
                "--script", s.getPath(), "--out", new File(dir, "shots").getPath(), "--storage", new File(dir, "rms").getPath()));
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(new File(dir, "log.txt")).start();
        if (!p.waitFor(10, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            fail(name + ": the runner did not finish in 10 minutes");
        }
        String log = new String(Files.readAllBytes(new File(dir, "log.txt").toPath()), StandardCharsets.UTF_8);
        if (p.exitValue() != 0) fail(name + ": the runner failed (exit " + p.exitValue() + "):\n" + log);
        return log;
    }

    @Test
    public void mobileArtScattersEveryRing() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        String log = run("mobile", true);
        assertTrue(log, log.contains("hurt: 20 rings held, 18 rings thrown, 0 worth them all, 0 left"));
    }

    @Test
    public void classicArtKeepsTheOriginalsSingleRing() throws Exception {
        Assume.assumeTrue("game jar not available", jar.isFile());
        String log = run("classic", false);
        assertTrue(log, log.contains("hurt: 20 rings held, 1 rings thrown, 1 worth them all, 0 left"));
    }

    @Test
    public void ringLossScatterThrowsEveryRingWithClassicArtToo() throws Exception {
        Assume.assumeTrue("game jar not available", jar.isFile());
        String log = run("classic-scatter", false, "-Dunleashed.options=ringScatter");
        assertTrue(log, log.contains("hurt: 20 rings held, 18 rings thrown, 0 worth them all, 0 left"));
    }
}
