package unleashed.editor;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import unleashed.stages.pack.TestPlayTrail;

/**
 * The last test-play's trail, read back when the player returns to the editor: the file the game writes
 * in the test-play folder ({@code unleashed.stages.pack.TestPlayTrail}, docs/STAGE-FORMAT.md "The
 * test-play trail"). PC: the editor folder's {@code test} folder (beside {@code test.level}); phone:
 * {@code files/editor/testplay}. Positions are already the document's stage pixels (a 240x320 stage's
 * are written back at 5/4 by the game), so they go straight into the canvas's {@code trail} / {@code deaths}
 * lists and {@link Flow#fromTrail}.
 */
public final class TestPlayTrailFile {
    private TestPlayTrailFile() {}

    /** A position is in the file every this many game updates (for {@link Flow#fromTrail}). */
    public static final int FRAME_STEP = TestPlayTrail.EVERY;

    /** One run's trail. */
    public static final class Trail {
        /** The game level played (0-9), or -1 if the file didn't say. */
        public final int level;
        /** The tile size of the stage's build (16 or 20): the positions are that build's stage pixels. */
        public final int tile;
        /** Sonic's feet, {x, y} stage px, in order; null is a break (he went on from somewhere else). */
        public final List<int[]> points;
        /** Where he died, {x, y} stage px. */
        public final List<int[]> deaths;
        /** True if he reached the goal. */
        public final boolean goal;
        /** When the game last wrote the file (ms, 0 if not from a file). */
        public final long modified;

        Trail(int level, int tile, List<int[]> points, List<int[]> deaths, boolean goal, long modified) {
            this.level = level;
            this.tile = tile;
            this.points = Collections.unmodifiableList(points);
            this.deaths = Collections.unmodifiableList(deaths);
            this.goal = goal;
            this.modified = modified;
        }

        /** The points without the breaks ({@link Flow#fromTrail}'s input; a death's jump is still in it). */
        public List<int[]> pointsOnly() {
            List<int[]> out = new ArrayList<int[]>(points.size());
            for (int[] p : points) if (p != null) out.add(p);
            return out;
        }

        /** True if there is nothing to draw. */
        public boolean isEmpty() {
            return points.isEmpty() && deaths.isEmpty();
        }

        /** The status line's words: "REACHED THE GOAL", "DIED 2 TIMES", ... */
        public String summary() {
            String d = deaths.isEmpty() ? "" : deaths.size() == 1 ? "DIED ONCE" : "DIED " + deaths.size() + " TIMES";
            if (goal) return d.isEmpty() ? "REACHED THE GOAL" : "REACHED THE GOAL, " + d;
            return d.isEmpty() ? "DIDN'T REACH THE GOAL" : d;
        }
    }

    /** The trail file in a test-play folder. */
    public static File file(File testPlayDir) {
        return new File(testPlayDir, TestPlayTrail.FILE);
    }

    /** The trail in {@code testPlayDir}, or null if there is none (or it can't be read). */
    public static Trail read(File testPlayDir) {
        File f = file(testPlayDir);
        if (!f.isFile()) return null;
        try (Reader r = new InputStreamReader(new FileInputStream(f), "UTF-8")) {
            return parse(r, f.lastModified());
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * The trail in {@code testPlayDir} if it is of game level {@code level} (JavaStages.levelOf of the
     * document played) and was written at or after {@code since} (ms; 0 for any), else null.
     */
    public static Trail read(File testPlayDir, int level, long since) {
        Trail t = read(testPlayDir);
        if (t == null || t.level != level || t.modified + 1000 < since) return null; // file times can be whole seconds
        return t;
    }

    /** Deletes the trail in {@code testPlayDir} (CLEAR THE TRAIL); true if none is left. */
    public static boolean clear(File testPlayDir) {
        File f = file(testPlayDir);
        return !f.exists() || f.delete();
    }

    /** A trail from its text (tests, or a host that has the file's bytes). */
    public static Trail parse(String text) {
        try {
            return parse(new StringReader(text), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e); // a StringReader doesn't fail
        }
    }

    /** Lines that aren't the format's are skipped (a file cut off mid-line reads up to there). */
    static Trail parse(Reader in, long modified) throws IOException {
        BufferedReader r = new BufferedReader(in);
        int level = -1, tile = 16;
        List<int[]> points = new ArrayList<int[]>(), deaths = new ArrayList<int[]>();
        boolean goal = false;
        String line;
        while ((line = r.readLine()) != null) {
            line = line.trim();
            if (line.isEmpty() || line.charAt(0) == '#') continue;
            String[] w = line.split(" +");
            try {
                switch (w[0]) {
                    case "L":
                        if (w.length >= 2) level = Integer.parseInt(w[1]);
                        if (w.length >= 3) tile = Integer.parseInt(w[2]);
                        break;
                    case "P":
                        if (w.length >= 3 && points.size() < TestPlayTrail.MAX_LINES * 2) points.add(new int[] {Integer.parseInt(w[1]), Integer.parseInt(w[2])});
                        break;
                    case "B":
                        if (!points.isEmpty() && points.get(points.size() - 1) != null) points.add(null);
                        break;
                    case "D":
                        if (w.length >= 3) deaths.add(new int[] {Integer.parseInt(w[1]), Integer.parseInt(w[2])});
                        break;
                    case "G":
                        goal = true;
                        break;
                    default:
                        break;
                }
            } catch (NumberFormatException e) {
                // a line cut off while the game wrote it
            }
        }
        return new Trail(level, tile, points, deaths, goal, modified);
    }
}
