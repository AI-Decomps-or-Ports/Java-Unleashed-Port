package unleashed.stages.pack;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;

/**
 * PORT (stage editor, docs/STAGE-FORMAT.md "The test-play trail"): while the editor's test-play runs
 * ({@link StageOverride#testing}), where Sonic goes, where he dies and whether he reaches the goal, written
 * to a plain text file in the test-play folder ({@link StageOverride#trailTo}) for the editor to draw when
 * the player comes back. Game.runLevelPhase calls {@link #frame} after each level update, and only while
 * testing: with no test-play nothing here runs and the game is exactly as before.
 *
 * <p>The file ({@link #FILE}), one item a line:
 * <pre>
 * # unleashed test-play trail 1
 * L level tile     the game level (0-9) and the tile size of the stage's build (16 or 20): the
 *                  positions are stage pixels of that build, as the editor's document has them
 *                  (a 240x320 stage plays 4/5 the size, in 176x220 pixels: written back x 5/4)
 * P x y            the player's position (feet), every {@link #EVERY}th update (not repeated while
 *                  he stands still)
 * B                a break: the run went on from somewhere else (after a death)
 * D x y            he died here
 * G                he reached the goal
 * </pre>
 * At most {@link #MAX_LINES} lines; deaths and the goal are still written after that. Nothing here
 * ever throws into the game: a file that can't be written just stops the trail.
 */
public final class TestPlayTrail {
    private TestPlayTrail() {}

    /** The file's name in the test-play folder. */
    public static final String FILE = "trail.txt";
    /** The first line. */
    public static final String HEADER = "# unleashed test-play trail 1";
    /** A position is written every this many updates. */
    public static final int EVERY = 4;
    /** At most this many P lines. */
    public static final int MAX_LINES = 20000;
    /** Lines written between flushes (the game can be closed at any time). */
    private static final int FLUSH_EVERY = 16;

    private static File file;
    private static Writer out;
    private static boolean failed, started, wasDead, goal, breakNext;
    private static int updates, points, sinceFlush, lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE;

    /** Where the trail goes (StageOverride.trailTo): an old file there is deleted now; null: none. */
    static synchronized void to(File f) {
        close();
        file = f;
        failed = false;
        started = false;
        wasDead = false;
        goal = false;
        breakNext = false;
        updates = 0;
        points = 0;
        sinceFlush = 0;
        lastX = lastY = Integer.MIN_VALUE;
        if (f != null && f.exists() && !f.delete()) {
            failed = true; // a stale trail can't be told from this run's: write none
        }
    }

    /**
     * Game.runLevelPhase, after each level update, only while {@link StageOverride#testing}: game level
     * {@code level} is played, the player at {@code xFixed}, {@code yFixed} (game pixels, 8.8), dead or
     * not, and {@code goal} once the goal has been reached (the results are asked for).
     */
    public static synchronized void frame(int level, int xFixed, int yFixed, boolean dead, boolean goalReached) {
        if (file == null || failed || level != StageOverride.testLevel()) {
            return;
        }
        try {
            boolean scaled = unleashed.stages125.Stages125.scalesPlayer();
            int x = (scaled ? unleashed.stages125.Stages125.jarPosition(xFixed) : xFixed) >> 8;
            int y = (scaled ? unleashed.stages125.Stages125.jarPosition(yFixed) : yFixed) >> 8;
            if (!started) {
                started = true;
                out = new OutputStreamWriter(new FileOutputStream(file), "UTF-8");
                line(HEADER);
                line("L " + level + " " + (StageOverride.formatOf(level) == StageFormat.MOBILE_240 ? 20 : 16));
            }
            if (dead && !wasDead) {
                line("D " + x + " " + y);
                breakNext = true;
                flush();
            }
            wasDead = dead;
            if (!dead && updates++ % EVERY == 0 && points < MAX_LINES && (x != lastX || y != lastY)) {
                if (breakNext) {
                    line("B");
                    breakNext = false;
                }
                line("P " + x + " " + y);
                lastX = x;
                lastY = y;
                points++;
                if (++sinceFlush >= FLUSH_EVERY) {
                    flush();
                }
            }
            if (goalReached && !goal) {
                goal = true;
                line("G");
                flush();
            }
        } catch (IOException | RuntimeException e) {
            failed = true;
            System.out.println("test-play trail stopped: " + e);
            close();
        }
    }

    /**
     * The test-play ends (StageOverride.finishTestPlay, from the host's exit): what is written so far is
     * flushed and the file closed; later frames write nothing. Never throws (waits at most for a line
     * being written by {@link #frame}).
     */
    static synchronized void end() {
        if (out != null) {
            try {
                out.flush();
            } catch (IOException ignored) {
                // the trail ends with what is in the file
            }
        }
        close();
        file = null;
    }

    private static void line(String s) throws IOException {
        out.write(s);
        out.write('\n');
    }

    private static void flush() throws IOException {
        sinceFlush = 0;
        out.flush();
    }

    private static void close() {
        if (out != null) {
            try {
                out.close();
            } catch (IOException ignored) {
                // the trail just ends here
            }
            out = null;
        }
    }
}
