package unleashed.desktop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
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

/**
 * The stage editor's test-play hook in the desktop runner (docs/STAGE-FORMAT.md, "The override hook"),
 * each run its own JVM on the fixed clock with Classic gameplay:
 * <ul>
 * <li>a level played from a stage file holding the jar's own level ({@code --test-stage}) gives the same
 * frames, every one, as the level started from the jar ({@code --start-level});</li>
 * <li>an edited stage file (the player start moved) gives other frames once the level is on screen;</li>
 * <li>a test-play writes no save file; the plain run writes the game's progress record as always.</li>
 * </ul>
 * For 176x220 level 0 (Chun-Nan act 1) and, with the 240x320 jar ({@code -Dunleashed.hdJar} or
 * game-files), Mazuri act 1 (8) with MOBILE JAVA art. Needs the game jar (as ClassicRegressionTest);
 * skipped without it. The stage files are made in a temporary folder and deleted.
 */
public class StageOverrideRunTest {
    static File gameJar() {
        String p = System.getProperty("unleashed.gameJar");
        return new File(p != null && !p.isEmpty() ? p : "../game-files/game.jar");
    }

    static File hdJar() {
        String p = System.getProperty("unleashed.hdJar");
        return new File(p != null && !p.isEmpty() ? p : "../game-files/game_240x320_v125.jar");
    }

    @Test
    public void classicLevelFromAStageFile() throws Exception {
        File jar = gameJar();
        Assume.assumeTrue("game jar not available (" + jar + ")", jar.isFile());
        check(0, jar, "");
    }

    @Test
    public void mazuriFromAStageFile() throws Exception {
        File jar = gameJar();
        File hd = hdJar();
        Assume.assumeTrue("game jar not available (" + jar + ")", jar.isFile());
        Assume.assumeTrue("240x320 jar not available (" + hd + ")", hd.isFile());
        check(8, hd, "--hd-jar " + hd.getPath() + " --art mobile -Dunleashed.extras=stages125");
    }

    private void check(int level, File levelJar, String extra) throws Exception {
        File dir = Files.createTempDirectory("stage-override").toFile();
        try {
            Stage s = StageCodec.read(StageOverride.formatOf(level), StageOverride.jarPack(level), PackFile.fileSource(levelJar));
            s.level = level;
            File same = new File(dir, "same.bin");
            Files.write(same.toPath(), StageCodec.toStageFile(s));
            Stage moved = s.copy();
            moved.playerStart().x += 6 * moved.format.tileSize;
            File edited = new File(dir, "edited.bin");
            Files.write(edited.toPath(), StageCodec.toStageFile(moved));

            Run plain = run("plain-" + level, "--start-level " + level + " " + extra);
            // --no-test-hint: without the test-play's "PAUSE: RETURN TO EDITOR" notice (TestPlayExitRunTest checks it)
            Run fromFile = run("file-" + level, "--test-stage " + level + " " + same.getPath() + " --no-test-hint " + extra);
            Run fromEdit = run("edited-" + level, "--test-stage " + level + " " + edited.getPath() + " --no-test-hint " + extra);

            assertTrue("level " + level + ": the plain run saves progress as always: " + plain.saves, !plain.saves.isEmpty());
            assertEquals("level " + level + ": test-play writes no save file", new ArrayList<String>(), fromFile.saves);
            assertEquals("level " + level + ": test-play writes no save file", new ArrayList<String>(), fromEdit.saves);
            assertTrue("level " + level + " was played from the file: " + fromFile.log, fromFile.log.contains("stage override: level " + level));
            if (!plain.summary.equals(fromFile.summary)) {
                fail("level " + level + " from a stage file of the jar's own level: " + plain.summary.describeDifference(fromFile.summary));
            }
            assertNotEquals("level " + level + ": the edited stage changes the frames", plain.summary.all, fromEdit.summary.all);
            int menu = 20; // the main menu shows at about 21 s of the fixed clock; the level loads after it
            for (int i = 0; i < menu && i < plain.summary.perSecond.size(); i++) {
                assertEquals("second " + (i + 1) + " (before the level)", plain.summary.perSecond.get(i), fromEdit.summary.perSecond.get(i));
            }
        } finally {
            deleteTree(dir);
        }
    }

    static final class Run {
        ClassicRegressionTest.Summary summary;
        List<String> saves;
        String log;
    }

    /** One fixed-clock run of stageoverride/teststage.txt in a new JVM ({@code -D...} options go to the JVM). */
    static Run run(String name, String extraArgs) throws Exception {
        File dir = Files.createTempDirectory("stage-override-" + name).toFile();
        try {
            File script = new File(dir, "teststage.txt");
            try (InputStream in = StageOverrideRunTest.class.getResourceAsStream("/stageoverride/teststage.txt")) {
                if (in == null) {
                    throw new IOException("missing resource /stageoverride/teststage.txt");
                }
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
                    "--jar", gameJar().getPath(), "--gameplay", "classic", "--fixed-clock", "--script", script.getPath(),
                    "--out", new File(dir, "shots").getPath(), "--storage", rms.getPath(), "--hashes", hashes.getPath()));
            cmd.addAll(args);
            File logFile = new File(dir, "log.txt");
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(logFile).start();
            if (!p.waitFor(10, TimeUnit.MINUTES)) {
                p.destroyForcibly();
                fail(name + ": the runner did not finish in 10 minutes");
            }
            String log = new String(Files.readAllBytes(logFile.toPath()), StandardCharsets.UTF_8);
            if (p.exitValue() != 0 || !hashes.isFile()) {
                fail(name + ": the runner failed (exit " + p.exitValue() + "):\n" + log);
            }
            Run r = new Run();
            r.summary = ClassicRegressionTest.Summary.of(Files.readAllLines(hashes.toPath(), StandardCharsets.UTF_8));
            String[] files = rms.list();
            r.saves = files == null ? new ArrayList<String>() : new ArrayList<String>(Arrays.asList(files));
            r.log = log;
            return r;
        } finally {
            deleteTree(dir);
        }
    }

    private static void deleteTree(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) {
                deleteTree(c);
            }
        }
        f.delete();
    }
}
