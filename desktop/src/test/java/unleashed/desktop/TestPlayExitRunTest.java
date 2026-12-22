package unleashed.desktop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Assume;
import org.junit.Test;
import unleashed.stages.pack.PackFile;
import unleashed.stages.pack.Stage;
import unleashed.stages.pack.StageCodec;
import unleashed.stages.pack.StageOverride;
import unleashed.stages.pack.TestPlayTrail;

/**
 * Leaving a stage editor test-play (docs/EDITOR.md "Test-play") from a real run of the desktop runner on the
 * fixed clock, by each of the game's own routes: RETURN TO EDITOR in the pause menu (MENUS ORIGINAL and NEW),
 * EXIT and its question, and the platform's quit (Port.stop: the PC's window close, the phone's Back held or
 * twice). Each one must end the game within a few seconds of game time (the run then ends long before its
 * script's end), the JVM must end by itself in real time, and the trail must be complete (closed by
 * StageOverride.finishTestPlay). Outside a test-play the same keys reach the game's own MAIN MENU, which
 * doesn't end the game. Needs the game jar; skipped without it.
 *
 * <p>Optional: {@code -Dunleashed.exitShots=dir} or UNLEASHED_EXIT_SHOTS keeps the runs' pictures there (game
 * pictures: outside the repository only).
 */
public class TestPlayExitRunTest {
    /** The level starts at about 35 s (StageOverrideRunTest's script); the opening dialogs are done by then. */
    private static final String START = String.join("\n",
            "13 key Down", "14 key q", "18 key Return", "28 key Return", "30 key Return", "32 key Return", "34 key Return",
            "35.5 shot hint", "36 down Right", "38 up Right");
    /** Right soft key (Esc / Back): the pause menu; four rows down: RETURN TO EDITOR (MAIN MENU outside a test-play). */
    private static final String TO_FIFTH_ROW = String.join("\n",
            "40 key w", "41 shot pause-opened", "41.5 key Down", "42 key Down", "42.5 key Down", "43 key Down", "44 shot pause-row5");
    /** The script runs to here unless the game ends first. */
    private static final double END = 80;

    @Test
    public void returnToEditorEndsTheTestPlay() throws Exception {
        Run r = run("return-original", true, "", TO_FIFTH_ROW + "\n45 key Return");
        r.assertEndedSoonAfter(45);
    }

    @Test
    public void returnToEditorInTheNewMenus() throws Exception {
        Run r = run("return-new", true, "-Dunleashed.ingame=on", TO_FIFTH_ROW + "\n45 key Return");
        r.assertEndedSoonAfter(45);
    }

    @Test
    public void exitAndItsQuestionEndTheTestPlay() throws Exception {
        // the sixth row is EXIT; its question starts on NO
        Run r = run("exit", true, "", TO_FIFTH_ROW + "\n44.5 key Down\n45 key Return\n46.5 shot exit-question\n47 key Up\n47.5 key Return");
        r.assertEndedSoonAfter(47.5);
    }

    @Test
    public void thePlatformsQuitEndsTheTestPlay() throws Exception {
        // Port.stop: closing the PC's game window, or the phone leaving the game screen
        Run r = run("stop", true, "", "40 stop");
        r.assertEndedSoonAfter(40);
    }

    @Test
    public void quittingFromThePauseMenuEndsTheTestPlay() throws Exception {
        // closing the window while the pause menu is open
        Run r = run("stop-paused", true, "", "40 key w\n42 stop");
        r.assertEndedSoonAfter(42);
    }

    @Test
    public void outsideATestPlayTheFifthRowIsTheGamesMainMenu() throws Exception {
        Run r = run("vanilla", false, "", TO_FIFTH_ROW + "\n45 key Return\n46.5 shot main-menu-question");
        assertFalse("MAIN MENU asks its question; the game goes on:\n" + r.log, r.exited);
    }

    @Test
    public void theNoticeIsDrawnInATestPlayOnlyAndOnlyInItsBox() throws Exception {
        // the same moment (level time about 1 s) of the jar's own level: as a test-play and started from the jar
        Run test = run("notice-test", true, "", "");
        Run plain = run("notice-plain", false, "", "");
        java.awt.image.BufferedImage a = test.shot("hint"), b = plain.shot("hint");
        int top = Integer.MAX_VALUE, bottom = -1, differ = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    differ++;
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        assertTrue("the test-play shows the notice", differ > 200);
        // the box: unleashed.menus.MenuStyle.NOTICE_H (15) rows just above the bottom of the level view
        assertTrue("only the notice's rows differ: " + top + ".." + bottom, bottom - top < 15 && top > 150);
    }

    // ------------------------------------------------------------------ the runs

    private static final class Run {
        final boolean exited;
        final double clockSeconds;
        final String log;
        final List<String> trail;
        final java.util.Map<String, java.awt.image.BufferedImage> shots;

        Run(boolean exited, double clockSeconds, String log, List<String> trail, java.util.Map<String, java.awt.image.BufferedImage> shots) {
            this.exited = exited;
            this.clockSeconds = clockSeconds;
            this.log = log;
            this.trail = trail;
            this.shots = shots;
        }

        java.awt.image.BufferedImage shot(String name) {
            java.awt.image.BufferedImage i = shots.get(name);
            assertTrue("the run's picture " + name + ":\n" + log, i != null);
            return i;
        }

        /** The game ended within 8 s of game time after script time {@code t}, and the trail is complete. */
        void assertEndedSoonAfter(double t) {
            assertTrue("the game ended:\n" + log, exited);
            double at = clockSeconds - 3.5; // the script's time 0 is 3.5 s in
            assertTrue("ended at script time " + at + ", soon after " + t + ":\n" + log, at >= t - 0.5 && at < t + 8);
            assertTrue("the trail was written", trail != null && trail.size() > 2);
            assertEquals(TestPlayTrail.HEADER, trail.get(0));
            assertEquals("L 0 16", trail.get(1));
            long points = trail.stream().filter(l -> l.startsWith("P ")).count();
            assertTrue("the run's points are in the file (" + points + ")", points > 8);
        }
    }

    private static Run run(String name, boolean testPlay, String jvmArgs, String keys) throws Exception {
        File jar = StageOverrideRunTest.gameJar();
        Assume.assumeTrue("game jar not available (" + jar + ")", jar.isFile());
        File dir = Files.createTempDirectory("exit-run-" + name).toFile();
        try {
            Stage s = StageCodec.read(StageOverride.formatOf(0), StageOverride.jarPack(0), PackFile.fileSource(jar));
            s.level = 0;
            File stage = new File(dir, "test.level");
            Files.write(stage.toPath(), StageCodec.toStageFile(s));
            File script = new File(dir, "script.txt");
            Files.write(script.toPath(), (START + "\n" + keys + "\n").getBytes(StandardCharsets.UTF_8));
            File shots = new File(dir, "shots");
            File rms = new File(dir, "rms");
            rms.mkdirs();
            List<String> cmd = new ArrayList<>(Arrays.asList(new File(System.getProperty("java.home"), "bin/java").getPath(), "-Djava.awt.headless=true"));
            for (String a : jvmArgs.trim().isEmpty() ? new String[0] : jvmArgs.trim().split(" +")) cmd.add(a);
            cmd.addAll(Arrays.asList("-cp", System.getProperty("java.class.path"), DesktopMain.class.getName(),
                    "--jar", jar.getAbsolutePath(), "--gameplay", "classic", "--fixed-clock", "--script", script.getPath(),
                    "--out", shots.getPath(), "--storage", rms.getPath(), "--end", String.valueOf(END)));
            if (testPlay) {
                cmd.addAll(Arrays.asList("--test-stage", "0", stage.getPath()));
            } else {
                cmd.addAll(Arrays.asList("--start-level", "0"));
            }
            File logFile = new File(dir, "log.txt");
            Process p = new ProcessBuilder(cmd).directory(dir).redirectErrorStream(true).redirectOutput(logFile).start();
            // real time: the runner ends by itself once the game has ended (no thread left hanging)
            if (!p.waitFor(5, TimeUnit.MINUTES)) {
                p.destroyForcibly();
                fail(name + ": the runner did not end in 5 minutes");
            }
            String log = new String(Files.readAllBytes(logFile.toPath()), StandardCharsets.UTF_8);
            assertEquals(name + ": the runner's exit code:\n" + log, 0, p.exitValue());
            Matcher m = Pattern.compile("in ([0-9.]+) s of fixed clock .* game exited: (true|false)").matcher(log);
            assertTrue(name + ": the runner's summary:\n" + log, m.find());
            File trailFile = new File(dir, TestPlayTrail.FILE);
            List<String> trail = trailFile.isFile() ? Files.readAllLines(trailFile.toPath(), StandardCharsets.UTF_8) : null;
            keepShots(name, shots);
            java.util.Map<String, java.awt.image.BufferedImage> pics = new java.util.HashMap<>();
            File[] files = shots.listFiles();
            if (files != null) for (File f : files) pics.put(f.getName().replace(".png", ""), javax.imageio.ImageIO.read(f));
            return new Run(Boolean.parseBoolean(m.group(2)), Double.parseDouble(m.group(1)), log, trail, pics);
        } finally {
            deleteTree(dir);
        }
    }

    private static void keepShots(String name, File shots) throws IOException {
        String out = System.getProperty("unleashed.exitShots");
        if (out == null || out.isEmpty()) out = System.getenv("UNLEASHED_EXIT_SHOTS");
        File[] pics = shots.listFiles();
        if (out == null || out.isEmpty() || pics == null) return;
        File d = new File(out);
        d.mkdirs();
        for (File f : pics) Files.copy(f.toPath(), new File(d, name + "-" + f.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
    }

    private static void deleteTree(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File c : children) deleteTree(c);
        f.delete();
    }
}
