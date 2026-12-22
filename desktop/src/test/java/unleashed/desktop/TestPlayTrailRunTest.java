package unleashed.desktop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.Assume;
import org.junit.Test;
import unleashed.stages.pack.PackFile;
import unleashed.stages.pack.Stage;
import unleashed.stages.pack.StageCodec;
import unleashed.stages.pack.StageOverride;
import unleashed.stages.pack.StageRecord;
import unleashed.stages.pack.TestPlayTrail;

/**
 * The test-play trail (docs/STAGE-FORMAT.md, "The test-play trail") from a real run of the desktop
 * runner: {@code --test-stage} writes {@code trail.txt} beside the stage file, in the stage's own pixels
 * (a 240x320 stage's written back at 5/4), starting at the player start and going right while Right is
 * held; a plain run ({@code --start-level}) writes none. Level 0 (Chun-Nan act 1) and, with the 240x320
 * jar, Mazuri act 1 (8). Needs the game jars; skipped without them. Optional: {@code -Dunleashed.trailOut=dir} or UNLEASHED_TRAIL_OUT
 * keeps each trail there (outside the repository) for a look.
 */
public class TestPlayTrailRunTest {
    @Test
    public void classicTrail() throws Exception {
        File jar = StageOverrideRunTest.gameJar();
        Assume.assumeTrue("game jar not available (" + jar + ")", jar.isFile());
        check(0, jar, "");
    }

    @Test
    public void mazuriTrailIsInItsOwnPixels() throws Exception {
        File jar = StageOverrideRunTest.gameJar();
        File hd = StageOverrideRunTest.hdJar();
        Assume.assumeTrue("game jar not available (" + jar + ")", jar.isFile());
        Assume.assumeTrue("240x320 jar not available (" + hd + ")", hd.isFile());
        check(8, hd, "--hd-jar " + hd.getAbsolutePath() + " --art mobile -Dunleashed.extras=stages125");
    }

    private void check(int level, File levelJar, String extra) throws Exception {
        File dir = Files.createTempDirectory("trail-stage").toFile();
        try {
            Stage s = StageCodec.read(StageOverride.formatOf(level), StageOverride.jarPack(level), PackFile.fileSource(levelJar));
            s.level = level;
            File stage = new File(dir, "test.level");
            Files.write(stage.toPath(), StageCodec.toStageFile(s));
            File trail = new File(dir, TestPlayTrail.FILE);
            Files.write(trail.toPath(), "P 1 1\n".getBytes(StandardCharsets.UTF_8)); // an old run's: must go

            run("plain-" + level, "--start-level " + level + " " + extra, dir);
            assertTrue("a plain run leaves the folder's file alone", trail.isFile());
            String log = run("test-" + level, "--test-stage " + level + " " + stage.getPath() + " " + extra, dir);
            assertTrue("test-play writes " + trail + ":\n" + log, trail.isFile());
            List<String> lines = Files.readAllLines(trail.toPath(), StandardCharsets.UTF_8);
            keep(level, lines);
            assertEquals(TestPlayTrail.HEADER, lines.get(0));
            int tile = s.format.tileSize;
            assertEquals("L " + level + " " + tile, lines.get(1));
            List<int[]> ps = new ArrayList<>();
            for (String l : lines) {
                if (l.startsWith("P ")) {
                    String[] w = l.split(" ");
                    ps.add(new int[] {Integer.parseInt(w[1]), Integer.parseInt(w[2])});
                }
                assertFalse("no old line: " + l, l.equals("P 1 1"));
            }
            assertTrue("level " + level + ": positions written (" + ps.size() + ")", ps.size() > 8);
            StageRecord start = s.playerStart();
            int[] first = ps.get(0);
            // the stage's own pixels: the run starts at the player start (a 240x320 stage's at 5/4 of the game's)
            assertTrue("level " + level + ": first x " + first[0] + " at the start's " + start.x, Math.abs(first[0] - start.x) <= tile);
            assertTrue("level " + level + ": first y " + first[1] + " near the start's " + start.y, Math.abs(first[1] - start.y) <= 3 * tile);
            int[] last = ps.get(ps.size() - 1);
            assertTrue("level " + level + ": holding Right goes right (" + first[0] + " -> " + last[0] + ")", last[0] > first[0] + 4 * tile);
            int w = s.widthPx(), h = s.heightPx();
            for (int[] p : ps) {
                assertTrue("in the stage: " + p[0] + "," + p[1] + " (" + w + "x" + h + ")", p[0] >= 0 && p[0] <= w && p[1] >= -2 * tile && p[1] <= h + 4 * tile);
            }
        } finally {
            deleteTree(dir);
        }
    }

    private static void keep(int level, List<String> lines) throws IOException {
        String out = System.getProperty("unleashed.trailOut");
        if (out == null || out.isEmpty()) out = System.getenv("UNLEASHED_TRAIL_OUT");
        if (out == null || out.isEmpty()) return;
        File d = new File(out);
        d.mkdirs();
        Files.write(new File(d, "trail-level-" + level + ".txt").toPath(), lines, StandardCharsets.UTF_8);
    }

    /** One fixed-clock run of stageoverride/teststage.txt in a new JVM ({@code -D...} options go to the JVM), in {@code cwd}. */
    private static String run(String name, String extraArgs, File cwd) throws Exception {
        File dir = Files.createTempDirectory("trail-run-" + name).toFile();
        try {
            File script = new File(dir, "teststage.txt");
            try (InputStream in = TestPlayTrailRunTest.class.getResourceAsStream("/stageoverride/teststage.txt")) {
                if (in == null) throw new IOException("missing resource /stageoverride/teststage.txt");
                Files.copy(in, script.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            File hashes = new File(dir, "hashes.txt");
            File rms = new File(dir, "rms");
            rms.mkdirs();
            List<String> jvm = new ArrayList<>();
            List<String> args = new ArrayList<>();
            for (String a : extraArgs.trim().isEmpty() ? new String[0] : extraArgs.trim().split(" +")) {
                (a.startsWith("-D") ? jvm : args).add(a);
            }
            List<String> cmd = new ArrayList<>(Arrays.asList(new File(System.getProperty("java.home"), "bin/java").getPath(), "-Djava.awt.headless=true"));
            cmd.addAll(jvm);
            cmd.addAll(Arrays.asList("-cp", System.getProperty("java.class.path"), DesktopMain.class.getName(),
                    "--jar", StageOverrideRunTest.gameJar().getAbsolutePath(), "--gameplay", "classic", "--fixed-clock", "--script", script.getPath(),
                    "--out", new File(dir, "shots").getPath(), "--storage", rms.getPath(), "--hashes", hashes.getPath()));
            cmd.addAll(args);
            File logFile = new File(dir, "log.txt");
            Process p = new ProcessBuilder(cmd).directory(cwd).redirectErrorStream(true).redirectOutput(logFile).start();
            if (!p.waitFor(10, TimeUnit.MINUTES)) {
                p.destroyForcibly();
                fail(name + ": the runner did not finish in 10 minutes");
            }
            if (p.exitValue() != 0) {
                fail(name + ": the runner failed (exit " + p.exitValue() + "):\n" + new String(Files.readAllBytes(logFile.toPath()), StandardCharsets.UTF_8));
            }
            return new String(Files.readAllBytes(logFile.toPath()), StandardCharsets.UTF_8);
        } finally {
            deleteTree(dir);
        }
    }

    private static void deleteTree(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File c : children) deleteTree(c);
        f.delete();
    }
}
