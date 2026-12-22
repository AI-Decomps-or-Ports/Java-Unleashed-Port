package unleashed.desktop;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Guards "Classic mode = the original game, with every option off": runs short scripts in the desktop
 * runner on the fixed clock ({@code --fixed-clock}) with Classic gameplay, no extras, no enhancements
 * and the original 16 fps pacing, and compares a summary of the frame hashes with
 * {@code src/test/resources/regression/expected-hashes.txt}. Hashes only: no frame is kept.
 *
 * <p>Needs the player's game jar ({@code -Dunleashed.gameJar=...}, {@code UNLEASHED_GAME_JAR}, or
 * game-files/game.jar in the repository); skipped without it (CI). Each run is its own JVM (the game keeps
 * its state in static fields). Regenerate the expected hashes after an intended change to what
 * Classic draws: {@code gradle :desktop:test -PregenHashes}. Also checks that Advance mode runs are
 * repeatable on the fixed clock ({@link #advanceRunsAreRepeatable}).
 */
public class ClassicRegressionTest {
    /** name, script resource, extra runner arguments. */
    static final String[][] RUNS = {
        {"lv1-176", "lv1.txt", ""},
        {"lv1-489", "lv1.txt", "--size 489x220"},
        {"menus-176", "menus.txt", ""},
        {"pause-176", "pause.txt", ""},
    };

    private static File jar;
    private static File expectedFile;
    private static boolean regen;

    @BeforeClass
    public static void setUp() {
        String path = System.getProperty("unleashed.gameJar");
        if (path == null || path.isEmpty()) {
            path = System.getenv("UNLEASHED_GAME_JAR");
        }
        if (path == null || path.isEmpty()) {
            path = "../game-files/game.jar";
        }
        jar = new File(path);
        String expected = System.getProperty("unleashed.regression.hashes");
        expectedFile = new File(expected != null ? expected : "src/test/resources/regression/expected-hashes.txt");
        regen = Boolean.parseBoolean(System.getProperty("unleashed.regression.regen", "false"));
    }

    @Test
    public void classicFramesMatchTheExpectedHashes() throws Exception {
        Assume.assumeTrue("game jar not available (" + jar + ")", jar.isFile());
        Map<String, Summary> actual = new LinkedHashMap<>();
        for (String[] run : RUNS) {
            actual.put(run[0], run(run[0], run[1], "classic", run[2]));
        }
        if (regen) {
            write(expectedFile, actual);
            System.out.println("wrote " + expectedFile.getAbsolutePath());
            return;
        }
        assertTrue("no " + expectedFile + "; make it with gradle :desktop:test -PregenHashes", expectedFile.isFile());
        Map<String, Summary> expected = read(expectedFile);
        List<String> problems = new ArrayList<>();
        for (String[] run : RUNS) {
            Summary e = expected.get(run[0]);
            Summary a = actual.get(run[0]);
            if (e == null) {
                problems.add(run[0] + ": not in " + expectedFile.getName() + " (regenerate with -PregenHashes)");
            } else if (!e.equals(a)) {
                problems.add(run[0] + ": " + e.describeDifference(a) + "\n    reproduce: desktop --jar game.jar"
                        + " --gameplay classic --fixed-clock --script desktop/src/test/resources/regression/" + run[1]
                        + (run[2].isEmpty() ? "" : " " + run[2]) + " --frames /tmp/" + run[0] + " --hashes /tmp/"
                        + run[0] + ".txt");
            }
        }
        if (!problems.isEmpty()) {
            fail("Classic frames changed (if intended, regenerate: gradle :desktop:test -PregenHashes):\n  "
                    + String.join("\n  ", problems));
        }
    }

    /**
     * SETTINGS IN GAME switched off (as the launcher stores it by default) keeps the game's menus the
     * original's: the main menu, OPTIONS, HELP, ABOUT and the pause menu give the expected Classic frames.
     */
    @Test
    public void settingsInGameOffKeepsTheOriginalMenus() throws Exception {
        Assume.assumeTrue("game jar not available (" + jar + ")", jar.isFile());
        Assume.assumeFalse("regenerating the Classic hashes", regen);
        Map<String, Summary> expected = read(expectedFile);
        List<String> problems = new ArrayList<>();
        for (String name : new String[] {"menus-176", "pause-176"}) {
            Summary e = expected.get(name);
            Summary a = run(name + "-ingame-off", name.substring(0, name.indexOf('-')) + ".txt", "classic", "-Dunleashed.ingame=off");
            if (e == null || !e.equals(a)) {
                problems.add(name + " with -Dunleashed.ingame=off: " + (e == null ? "no expected hashes" : e.describeDifference(a)));
            }
        }
        if (!problems.isEmpty()) {
            fail(String.join("\n  ", problems));
        }
    }

    /**
     * SETTINGS IN GAME switched on changes only the OPTIONS page and the pause menu: a run that opens
     * neither (boot, main menu, New Game, story, a stage played) gives the expected Classic frames.
     */
    @Test
    public void settingsInGameOnLeavesTheMainMenuAndPlayAsTheOriginal() throws Exception {
        Assume.assumeTrue("game jar not available (" + jar + ")", jar.isFile());
        Assume.assumeFalse("regenerating the Classic hashes", regen);
        Summary e = read(expectedFile).get("lv1-176");
        Summary a = run("lv1-176-ingame-on", "lv1.txt", "classic", "-Dunleashed.ingame=on");
        if (e == null || !e.equals(a)) {
            fail("lv1.txt with -Dunleashed.ingame=on: " + (e == null ? "no expected hashes" : e.describeDifference(a)));
        }
    }

    /**
     * Advance mode changes often, so it has no stored hashes; but its runs must be repeatable too
     * (the fixed clock covers the Advance stage's time): the same script twice gives the same frames.
     */
    @Test
    public void advanceRunsAreRepeatable() throws Exception {
        Assume.assumeTrue("game jar not available (" + jar + ")", jar.isFile());
        Assume.assumeFalse("regenerating the Classic hashes", regen);
        Summary a = run("advance-a", "lv1.txt", "advance", "");
        Summary b = run("advance-b", "lv1.txt", "advance", "");
        if (!a.equals(b)) {
            fail("two fixed-clock runs of lv1.txt in Advance mode differ: " + a.describeDifference(b));
        }
    }

    /**
     * Runs one script in a new JVM and summarizes its --hashes file. {@code extraArgs}: runner
     * arguments, and JVM options ({@code -D...}, given to the new JVM).
     */
    static Summary run(String name, String scriptResource, String gameplay, String extraArgs) throws Exception {
        File dir = Files.createTempDirectory("regression-" + name).toFile();
        try {
            File script = new File(dir, scriptResource);
            try (InputStream in = ClassicRegressionTest.class.getResourceAsStream("/regression/" + scriptResource)) {
                if (in == null) {
                    throw new IOException("missing resource /regression/" + scriptResource);
                }
                Files.copy(in, script.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            File hashes = new File(dir, "hashes.txt");
            List<String> jvmOptions = new ArrayList<>();
            List<String> runnerArgs = new ArrayList<>();
            for (String a : extraArgs.isEmpty() ? new String[0] : extraArgs.split(" ")) {
                (a.startsWith("-D") ? jvmOptions : runnerArgs).add(a);
            }
            List<String> cmd = new ArrayList<>(Arrays.asList(
                    new File(System.getProperty("java.home"), "bin/java").getPath(),
                    "-Djava.awt.headless=true"));
            cmd.addAll(jvmOptions);
            cmd.addAll(Arrays.asList(
                    "-cp", System.getProperty("java.class.path"),
                    DesktopMain.class.getName(),
                    "--jar", jar.getPath(),
                    "--gameplay", gameplay,
                    "--fixed-clock",
                    "--script", script.getPath(),
                    "--out", new File(dir, "shots").getPath(),
                    "--storage", new File(dir, "rms").getPath(),
                    "--hashes", hashes.getPath()));
            cmd.addAll(runnerArgs);
            ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true)
                    .redirectOutput(new File(dir, "log.txt"));
            // Every option off: the new JVM gets none of the switches (-Dunleashed.extras / fps / fastspindash ...).
            Process p = pb.start();
            if (!p.waitFor(10, TimeUnit.MINUTES)) {
                p.destroyForcibly();
                fail(name + ": the runner did not finish in 10 minutes");
            }
            String log = new String(Files.readAllBytes(new File(dir, "log.txt").toPath()), StandardCharsets.UTF_8);
            if (p.exitValue() != 0 || !hashes.isFile()) {
                fail(name + ": the runner failed (exit " + p.exitValue() + "):\n" + log);
            }
            return Summary.of(Files.readAllLines(hashes.toPath(), StandardCharsets.UTF_8));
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

    /**
     * What is compared for a run: the number of frames, one hash over every frame's hash in order,
     * and, for each whole second of the fixed clock, the hash of the frame on screen then (so a failure
     * says from when on the frames differ).
     */
    static final class Summary {
        long frames;
        String all;
        final List<String> perSecond = new ArrayList<>();

        static Summary of(List<String> hashLines) throws Exception {
            Summary s = new Summary();
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            String onScreen = "-";
            int second = 1;
            for (String line : hashLines) {
                if (line.startsWith("#") || line.trim().isEmpty()) {
                    continue;
                }
                String[] p = line.trim().split(" ");
                double t = Double.parseDouble(p[1]);
                while (t >= second) {
                    s.perSecond.add(onScreen);
                    second++;
                }
                onScreen = p[2];
                md.update((p[2] + "\n").getBytes(StandardCharsets.US_ASCII));
                s.frames++;
            }
            s.perSecond.add(onScreen);
            s.all = hex(md.digest());
            return s;
        }

        String describeDifference(Summary a) {
            StringBuilder sb = new StringBuilder();
            sb.append(String.format(Locale.ROOT, "%d frames (expected %d)", a.frames, frames));
            int n = Math.min(perSecond.size(), a.perSecond.size());
            for (int i = 0; i < n; i++) {
                if (!perSecond.get(i).equals(a.perSecond.get(i))) {
                    sb.append(String.format(Locale.ROOT,
                            "; the frame on screen first differs at %d s of the fixed clock (%.1f s script time)",
                            i + 1, i + 1 - 3.5));
                    return sb.toString();
                }
            }
            if (perSecond.size() != a.perSecond.size()) {
                sb.append("; the run is " + a.perSecond.size() + " s long, expected " + perSecond.size() + " s");
            } else {
                sb.append("; the frames on screen at each second are the same, frames in between differ");
            }
            return sb.toString();
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Summary)) {
                return false;
            }
            Summary s = (Summary) o;
            return frames == s.frames && all.equals(s.all) && perSecond.equals(s.perSecond);
        }

        @Override
        public int hashCode() {
            return all.hashCode();
        }
    }

    static String hex(byte[] d) {
        StringBuilder sb = new StringBuilder();
        for (byte b : d) {
            sb.append(Character.forDigit((b >>> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        }
        return sb.toString();
    }

    static void write(File file, Map<String, Summary> runs) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("# Classic regression hashes (desktop ClassicRegressionTest): SHA-1s of frames drawn by the desktop\n");
        sb.append("# runner on the fixed clock, Classic gameplay, every option off. Hashes only, no game data.\n");
        sb.append("# Regenerate after an intended change to what Classic draws: gradle :desktop:test -PregenHashes\n");
        sb.append("# Per run: frames, all = SHA-1 over every frame's hash, then the frame on screen at 1 s, 2 s, ...\n");
        for (Map.Entry<String, Summary> e : runs.entrySet()) {
            Summary s = e.getValue();
            sb.append("\n[").append(e.getKey()).append("]\n");
            sb.append("frames ").append(s.frames).append('\n');
            sb.append("all ").append(s.all).append('\n');
            for (int i = 0; i < s.perSecond.size(); i++) {
                sb.append(i + 1).append(' ').append(s.perSecond.get(i)).append('\n');
            }
        }
        File parent = file.getAbsoluteFile().getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        Files.write(file.toPath(), sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    static Map<String, Summary> read(File file) throws IOException {
        Map<String, Summary> runs = new LinkedHashMap<>();
        Summary cur = null;
        for (String raw : Files.readAllLines(file.toPath(), StandardCharsets.UTF_8)) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                cur = new Summary();
                runs.put(line.substring(1, line.length() - 1), cur);
                continue;
            }
            if (cur == null) {
                throw new IOException(file + ": line outside a [run]: " + line);
            }
            String[] p = line.split(" ");
            if (p[0].equals("frames")) {
                cur.frames = Long.parseLong(p[1]);
            } else if (p[0].equals("all")) {
                cur.all = p[1];
            } else {
                cur.perSecond.add(p[1]);
            }
        }
        return runs;
    }
}
