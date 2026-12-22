package unleashed.desktop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.port.GameOptions;

/**
 * DROWN WARNING (unleashed.port.GameOptions, docs/GAME-CHANGES.md "Ring loss and drown warning") in Classic
 * gameplay (desktop runner, fixed clock): Sonic is dropped into Apotos act 1's water (the "water" script
 * command) and stays there until he drowns; the "air" command prints his air and the number the warning drew.
 * Off: never a number. On: none while more than 12 s of air is left, then 5 down to 0, each the number for
 * that air level. Needs the player's jar (game-files/ or -Dunleashed.gameJar; the MOBILE run also the 240x320
 * jar); skipped without it.
 */
public class DrownWarningRunTest {
    private static File jar;
    private static File hdJar;

    @BeforeClass
    public static void setUp() {
        String path = System.getProperty("unleashed.gameJar");
        jar = new File(path != null && !path.isEmpty() ? path : "../game-files/game.jar");
        String hd = System.getProperty("unleashed.hdJar");
        hdJar = new File(hd != null && !hd.isEmpty() ? hd : "../game-files/game_240x320_v125.jar");
    }

    /** Main menu (unlock-all extra), Continue, Apotos act 1, its story and dialog, into the water at 49 s, air read as it runs out. */
    private static final String SCRIPT = "1 extras unlockAll\n13 key Down\n14 key q\n18 key Return\n22 key Return\n26 key Right\n"
            + "28 key Return\n32 key Return\n36 key Return\n44 key q\n47 key q\n49 water 0\n50 air\n60 air\n68 air\n70 air\n"
            + "74 air\n77 air\n78.5 air\n";

    private static List<int[]> run(String name, String options, String... extra) throws Exception {
        File dir = Files.createTempDirectory("drown-" + name).toFile();
        File s = new File(dir, "script.txt");
        Files.write(s.toPath(), SCRIPT.getBytes(StandardCharsets.UTF_8));
        List<String> cmd = new ArrayList<>(Arrays.asList(
                new File(System.getProperty("java.home"), "bin/java").getPath(),
                "-Djava.awt.headless=true",
                "-Dunleashed.options=" + options,
                "-cp", System.getProperty("java.class.path"),
                DesktopMain.class.getName(),
                "--jar", jar.getPath()));
        cmd.addAll(Arrays.asList(extra));
        cmd.addAll(Arrays.asList("--gameplay", "classic", "--fixed-clock",
                "--script", s.getPath(), "--out", new File(dir, "shots").getPath(), "--storage", new File(dir, "rms").getPath()));
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(new File(dir, "log.txt")).start();
        if (!p.waitFor(10, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            fail(name + ": the runner did not finish in 10 minutes");
        }
        String log = new String(Files.readAllBytes(new File(dir, "log.txt").toPath()), StandardCharsets.UTF_8);
        if (p.exitValue() != 0) fail(name + ": the runner failed (exit " + p.exitValue() + "):\n" + log);
        assertTrue(log, log.contains("water: region 0"));
        List<int[]> reads = new ArrayList<>();
        Matcher m = Pattern.compile("air: (-?\\d+) warning: (-?\\d+)").matcher(log);
        while (m.find()) reads.add(new int[] {Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))});
        assertEquals(log, 7, reads.size());
        return reads;
    }

    /** The air goes down under water; the warning drew the number for each air level; all six numbers came. */
    private static void checkCountdown(List<int[]> reads) {
        assertEquals("not yet: " + reads.get(0)[0], -1, reads.get(0)[1]);
        assertEquals("not yet: " + reads.get(1)[0], -1, reads.get(1)[1]);
        StringBuilder seen = new StringBuilder();
        for (int[] r : reads) {
            assertEquals("air " + r[0], GameOptions.drownDigit(r[0], 20000), r[1]);
            if (r[1] >= 0) seen.append(r[1]);
        }
        assertEquals("54210", seen.toString());
    }

    @Test
    public void offDrawsNothing() throws Exception {
        Assume.assumeTrue("game jar not available", jar.isFile());
        List<int[]> reads = run("off", "");
        for (int[] r : reads) assertEquals("air " + r[0], -1, r[1]);
        assertTrue("drowning under water: " + reads.get(6)[0], reads.get(6)[0] < 1500);
    }

    @Test
    public void onCountsDownInTheLast12Seconds() throws Exception {
        Assume.assumeTrue("game jar not available", jar.isFile());
        checkCountdown(run("on", "drownWarning"));
    }

    @Test
    public void onCountsDownWithMobileArtOnAWideScreen() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        checkCountdown(run("on-mobile-wide", "drownWarning", "--hd-jar", hdJar.getPath(), "--art", "mobile", "--hud", "mobile",
                "--size", "484x220"));
    }
}
