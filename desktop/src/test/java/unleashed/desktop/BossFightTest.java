package unleashed.desktop;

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
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/**
 * The boss fights with the settings of the owner's 0.3.0 report ("the Apotos boss just restarted"):
 * MOBILE JAVA art and HUD, widescreen (488 wide, a 20:9 phone), STYLE ADVANCE (bosses play Classic),
 * MENUS: NEW. Minutes of fighting on the fixed clock with everything a player does: running into both
 * arena walls and jumping there, standing still, pausing and resuming with BACK and with SELECT,
 * QUICK OPTIONS with the HUD changed and changed back, the app paused and resumed (the pause menu
 * opens), the controller's Start (left soft key) pressed in the fight. The stage may start again only
 * after a lost life (a hit with no rings: the original restarts a boss from its start then); never
 * by itself: the level clock never goes back, the stage never changes, the lives only go down by one.
 * A second test shows that the check sees a restart: the pause menu's RESTART, answered yes.
 * The second screen's events ({@code --status}, {@link StatusLog}) are what is checked. Needs both of
 * the player's jars (game-files/ or -Dunleashed.gameJar / -Dunleashed.hdJar); skipped without them.
 */
public class BossFightTest {
    private static File jar;
    private static File hdJar;

    @BeforeClass
    public static void setUp() {
        String path = System.getProperty("unleashed.gameJar");
        jar = new File(path != null && !path.isEmpty() ? path : "../game-files/game.jar");
        String hd = System.getProperty("unleashed.hdJar");
        hdJar = new File(hd != null && !hd.isEmpty() ? hd : "../game-files/game_240x320_v125.jar");
    }

    /** Main menu (unlock-all extra), Continue, zone {@code zone}'s third row (the boss), its intro skipped. */
    private static String toBoss(int zone) {
        StringBuilder b = new StringBuilder("1 extras unlockAll\n13 key Down\n14 key q\n18 key Return\n22 key Return\n");
        for (int i = 1; i < zone; i++) {
            b.append(23 + i * 0.5).append(" key Right\n");
        }
        return b.append("25 key Down\n26 key Down\n28 key Return\n32 key Return\n40 key q\n").toString();
    }

    /** About three minutes of fighting from 42 s on. */
    private static final String FIGHT = String.join("\n",
            // to the left wall, jumps into it, then the right one
            "42 hold Left 3", "45.1 down Left", "45.15 key Up", "45.8 key Up", "46.5 up Left",
            "47 hold Right 4", "51.1 down Right", "51.15 key Up", "51.8 key Up", "52.5 up Right",
            // stand still, then boost and jump around
            "58 key Return", "58.5 key Up", "59 hold Left 1.2", "60.3 key Up", "60.7 key Return",
            // pause with BACK (right soft key), resume with BACK
            "62 key w", "63 key w",
            // pause, resume with SELECT (the controller's Start, left soft key) on RESUME
            "65 key w", "66 key q",
            // pause, QUICK OPTIONS, HUD to CLASSIC, close, resume
            "68 key w", "68.5 key Down", "69 key Down", "69.5 key Return", "70 key Down", "70.5 key Down",
            "71 key Down", "71.5 key Right", "72 key w", "72.5 key w",
            "73 hold Right 2", "75.1 key Up", "76 hold Left 3", "79.1 key Up",
            // the app goes to the background and comes back: the pause menu opens; resume with BACK
            "82 pause", "84 resume", "85 key w",
            // the controller's Start in the fight, held d-pad through a pause
            "87 key q", "88 down Right", "88.5 key w", "89.5 key w", "90.5 up Right",
            // HUD back to MOBILE from QUICK OPTIONS
            "92 key w", "92.5 key Down", "93 key Down", "93.5 key Return", "94 key Down", "94.5 key Down",
            "95 key Down", "95.5 key Left", "96 key w", "96.5 key w",
            // back and forth with jumps for a while, then stand still
            "98 hold Left 2.5", "100.6 key Up", "101 hold Right 2.5", "103.6 key Up", "104 hold Left 1.5",
            "105.6 key Return", "106 hold Right 3", "109.1 key Up", "110 down Left", "110.05 key Up", "111 up Left",
            "112 hold Right 1", "125 key Up", "126 hold Left 2", "128.1 key Up",
            "130 pause", "130.5 resume", "131 key q",
            "133 hold Right 3", "136.1 key Up", "140 hold Left 4", "144.1 key Up", "146 key Return",
            "150 hold Right 1", "160 key Up", "161 hold Left 1", "175 key w", "176 key w", "180 hold Right 2",
            // Start every few seconds outside the pauses: skips the intro after a lost life (the fight
            // starts again from its intro then) and is pressed in the fight too
            "57 key q", "64 key q", "67 key q", "76.5 key q", "81 key q", "86.5 key q", "91 key q", "97.5 key q",
            "103 key q", "115 key q", "121 key q", "127 key q", "133 key q", "139 key q", "145 key q", "151 key q",
            "157 key q", "163 key q", "169 key q", "178.5 key q", "");

    /**
     * The final boss (a chase: it stomps in from the left and kills at a touch): running right with
     * jumps from the moment the intro is skipped, with the same pauses, QUICK OPTIONS (HUD to CLASSIC
     * and back), app pause and Start as above.
     */
    private static String finalFight() {
        double[][] pauses = {{60, 61.5}, {70, 75}, {85, 88}, {100, 100.5}, {110, 115}};
        StringBuilder b = new StringBuilder(String.join("\n",
                "60 key w", "61 key w",
                "70 key w", "70.5 key Down", "71 key Down", "71.5 key Return", "72 key Down", "72.5 key Down",
                "73 key Down", "73.5 key Right", "74 key w", "74.5 key w",
                "85 pause", "86 resume", "87 key w", "100 key q",
                "110 key w", "110.5 key Down", "111 key Down", "111.5 key Return", "112 key Down", "112.5 key Down",
                "113 key Down", "113.5 key Left", "114 key w", "114.5 key w", ""));
        double t = 40.3;
        while (t < 140) {
            boolean free = true;
            for (double[] p : pauses) {
                free &= t + 1.4 < p[0] || t > p[1];
            }
            if (free) {
                b.append(String.format(java.util.Locale.ROOT, "%.2f hold Right 1.2\n%.2f key Up\n", t, t + 1.25));
                t += 1.6;
            } else {
                t += 0.5;
            }
        }
        return b.toString();
    }

    /** The script's lines in time order (a step starts when the one before it is done). */
    private static String sorted(String script) {
        List<String> lines = new ArrayList<>();
        for (String l : script.split("\\R")) {
            if (!l.trim().isEmpty()) {
                lines.add(l);
            }
        }
        lines.sort((a, b) -> Double.compare(Double.parseDouble(a.split(" ")[0]), Double.parseDouble(b.split(" ")[0])));
        return String.join("\n", lines) + "\n";
    }

    /** Runs {@code script} in a new JVM with the owner's settings; returns the log. */
    private static String run(String name, String script) throws Exception {
        File dir = Files.createTempDirectory("boss-" + name).toFile();
        try {
            File s = new File(dir, "script.txt");
            Files.write(s.toPath(), script.getBytes(StandardCharsets.UTF_8));
            List<String> cmd = new ArrayList<>(Arrays.asList(
                    new File(System.getProperty("java.home"), "bin/java").getPath(),
                    "-Djava.awt.headless=true", "-Dunleashed.ingame=on",
                    "-cp", System.getProperty("java.class.path"),
                    DesktopMain.class.getName(),
                    "--jar", jar.getPath(),
                    "--hd-jar", hdJar.getPath(), "--art", "mobile", "--hud", "mobile",
                    "--size", "488x220", "--gameplay", "advance",
                    "--fixed-clock", "--status",
                    "--script", s.getPath(),
                    "--out", new File(dir, "out").getPath(),
                    "--storage", new File(dir, "rms").getPath()));
            Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(new File(dir, "log.txt")).start();
            if (!p.waitFor(10, TimeUnit.MINUTES)) {
                p.destroyForcibly();
                fail(name + ": the runner did not finish in 10 minutes");
            }
            String log = new String(Files.readAllBytes(new File(dir, "log.txt").toPath()), StandardCharsets.UTF_8);
            if (p.exitValue() != 0) {
                fail(name + ": the runner failed (exit " + p.exitValue() + "):\n" + log);
            }
            return log;
        } finally {
            deleteTree(dir);
        }
    }

    private static final Pattern EVENT = Pattern.compile("status event((?: [a-z-]+)+) #\\d+ stage=(-?\\d+) time=(\\d+) rings=\\d+ lives=(\\d+)");

    /** The status events: {reasons, stage, time, lives}. */
    private static List<String[]> events(String log) {
        List<String[]> list = new ArrayList<>();
        Matcher m = EVENT.matcher(log);
        while (m.find()) {
            list.add(new String[] {m.group(1).trim(), m.group(2), m.group(3), m.group(4)});
        }
        return list;
    }

    /** The fight on {@code stage}: started once, then only lives lost one at a time; returns how many. */
    private static int checkOnlyLostLives(String log, int stage) {
        assertFalse(log, log.contains("Exception"));
        List<String[]> ev = events(log);
        assertFalse("the boss stage was played", ev.isEmpty());
        assertTrue(Arrays.toString(ev.get(0)), ev.get(0)[0].startsWith("stage"));
        assertEquals(String.valueOf(stage), ev.get(0)[1]);
        int lives = Integer.parseInt(ev.get(0)[3]);
        int lost = 0;
        for (String[] e : ev.subList(1, ev.size())) {
            String what = Arrays.toString(e);
            assertFalse("the stage started again by itself: " + what, e[0].contains("clock-back"));
            assertFalse("another stage: " + what, e[0].contains("stage"));
            int now = Integer.parseInt(e[3]);
            assertEquals("lives only go down, one at a time: " + what, lives - 1, now);
            lives = now;
            lost++;
        }
        return lost;
    }

    @Test
    public void theApotosBossStartsAgainOnlyAfterALostLife() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        String log = run("apotos", sorted(toBoss(2) + FIGHT));
        int lost = checkOnlyLostLives(log, 4);
        assertTrue("the fight went on (a hit with no rings costs a life): " + lost, lost >= 1 && lost <= 3);
    }

    @Test
    public void theFinalBossStartsAgainOnlyAfterALostLife() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        String log = run("final", sorted(toBoss(3) + finalFight()));
        int lost = checkOnlyLostLives(log, 7);
        assertTrue("the fight went on: " + lost, lost >= 1 && lost <= 3);
    }

    @Test
    public void theCheckSeesTheStageStartingAgain() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        // pause, RESTART, "try again?": up to YES, select
        String log = run("restart", toBoss(2) + "44 hold Right 1\n46 key w\n47 key Down\n48 key Return\n49 key Up\n50 key Return\n52 hold Left 1\n");
        List<String[]> ev = events(log);
        boolean seen = false;
        for (String[] e : ev) {
            seen |= e[0].contains("clock-back") && e[1].equals("4") && Long.parseLong(e[2]) < 1000;
        }
        assertTrue("the restart shows as the clock going back: " + log, seen);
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
