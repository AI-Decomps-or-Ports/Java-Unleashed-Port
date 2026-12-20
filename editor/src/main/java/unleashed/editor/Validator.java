package unleashed.editor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.ReachabilityWalker;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Checks a stage before it is played or sent to the Advance 2 Redux build: a start and a goal,
 * the size limits of the SA2 conversion (docs/UNLEASHED-STAGES.md in Unleashed-Advance-2-Redux),
 * sections that don't overlap, objects inside the stage, and (the deep check) whether the
 * {@link ReachabilityWalker} gets from the start into every section and to the goal, and how many
 * of the SA2 act's 1024 tiles and 1024 collision shapes the stage would need.
 */
public final class Validator {
    private Validator() {}

    /** SA2 interactables keep positions in s16: the real ceiling each way (docs/UNLEASHED-STAGES.md, "Stage size"). */
    public static final int MAX_PX = 32767;
    /** The largest SA2 act (Leaf Forest 1): known to work in Redux. */
    public static final int KNOWN_W = 19776, KNOWN_H = 3072;
    /** An SA2 act's tile limit (10-bit tile index) and the converter's collision shape limit. */
    public static final int MAX_TILES = 1024, MAX_SHAPES = 1024;
    /** Colours of stage, background and sprites together in the PC build's per-pixel path. */
    public static final int MAX_COLOURS = 255;

    public static final class Issue {
        public final boolean error;
        public final String text;
        /** The section it is about, or null. */
        public final Section section;

        Issue(boolean error, String text, Section section) {
            this.error = error;
            this.text = text;
            this.section = section;
        }

        @Override
        public String toString() {
            return (error ? "ERROR: " : "WARNING: ") + text;
        }
    }

    /** What the deep check measured. */
    public static final class Report {
        public final List<Issue> issues = new ArrayList<Issue>();
        public int widthPx, heightPx;
        /** Deep check only; -1 otherwise. */
        public int tiles8 = -1, shapes8 = -1, colours = -1;
        public boolean goalReached;
        public boolean[] sectionReached;
        public ReachabilityWalker.Result walk;

        public boolean ok() {
            for (Issue i : issues) if (i.error) return false;
            return true;
        }

        public int errors() {
            int n = 0;
            for (Issue i : issues) if (i.error) n++;
            return n;
        }
    }

    /** The quick checks (start, goal, sizes, overlaps); no building. */
    public static Report quick(StageDoc doc) {
        Report r = new Report();
        doc.normalize();
        r.widthPx = doc.widthTiles() * 16;
        r.heightPx = doc.heightTiles() * 16;
        List<Object[]> starts = doc.starts(), goals = doc.goals();
        if (starts.isEmpty()) r.issues.add(new Issue(true, "No PLAYER START: place one.", null));
        if (starts.size() > 1) r.issues.add(new Issue(false, starts.size() + " PLAYER STARTs: the first one is used.", null));
        if (goals.isEmpty()) r.issues.add(new Issue(true, "No GOAL: place one.", null));
        if (goals.size() > 1) r.issues.add(new Issue(false, goals.size() + " GOALs: the first one ends the stage.", null));
        if (r.widthPx > MAX_PX || r.heightPx > MAX_PX) {
            r.issues.add(new Issue(true, String.format(Locale.ROOT, "Stage is %d x %d px: the Redux build allows at most %d px each way.", r.widthPx, r.heightPx, MAX_PX), null));
        } else if (r.widthPx > KNOWN_W || r.heightPx > KNOWN_H) {
            r.issues.add(new Issue(false, String.format(Locale.ROOT, "Stage is %d x %d px, bigger than SA2's largest act (%d x %d): may not convert.",
                    r.widthPx, r.heightPx, KNOWN_W, KNOWN_H), null));
        }
        for (int i = 0; i < doc.sections.size(); i++) {
            Section a = doc.sections.get(i);
            for (int j = i + 1; j < doc.sections.size(); j++) {
                Section b = doc.sections.get(j);
                if (a.ox < b.ox + b.cols && b.ox < a.ox + a.cols && a.oy < b.oy + b.rows && b.oy < a.oy + a.rows) {
                    r.issues.add(new Issue(true, a.name + " and " + b.name + " overlap.", b));
                }
            }
            for (DocObject o : a.objects) {
                int x = a.px() + o.x, y = a.py() + o.y;
                if (x < 0 || y < 0 || x > r.widthPx || y > r.heightPx) {
                    r.issues.add(new Issue(false, Palettes.name(o) + " at " + x + "," + y + " is outside the stage.", a));
                }
            }
        }
        return r;
    }

    /** The quick checks, then the walker and the SA2 budgets on the built stage. */
    public static Report deep(StageDoc doc) {
        Report r = quick(doc);
        Stage stage = DocBuilder.build(doc);
        r.sectionReached = new boolean[doc.sections.size()];
        if (stage.first(Kind.PLAYER_START) != null && stage.first(Kind.GOAL) != null) {
            ReachabilityWalker.Result w = new ReachabilityWalker(stage).run();
            r.walk = w;
            r.goalReached = w.reachedGoal;
            List<int[]> pts = new ArrayList<int[]>(w.trace);
            pts.addAll(w.route);
            for (int[] p : pts) {
                for (int i = 0; i < doc.sections.size(); i++) {
                    Section s = doc.sections.get(i);
                    if (p[0] >= s.px() && p[0] < s.px() + s.widthPx()) r.sectionReached[i] = true;
                }
            }
            for (int i = 0; i < doc.sections.size(); i++) {
                if (!r.sectionReached[i]) {
                    Section s = doc.sections.get(i);
                    r.issues.add(new Issue(false, s.name + " is not reached from the start (walker check).", s));
                }
            }
            if (!w.reachedGoal) {
                r.issues.add(new Issue(false, String.format(Locale.ROOT, "The walker doesn't reach the goal (closest %d,%d). Test-play to be sure.",
                        w.closestX, w.closestY), null));
            }
        }
        Set<Integer> colours = new HashSet<Integer>();
        r.tiles8 = countTiles(stage, doc, colours);
        countBackground(stage, colours);
        r.colours = colours.size();
        if (r.colours > MAX_COLOURS) {
            r.issues.add(new Issue(false, String.format(Locale.ROOT, "About %d colours in the stage and background: the Redux build allows %d with the sprites.", r.colours, MAX_COLOURS), null));
        }
        r.shapes8 = countShapes(stage.collision());
        if (r.tiles8 > MAX_TILES) {
            r.issues.add(new Issue(false, String.format(Locale.ROOT, "About %d different 8x8 tiles: an SA2 act holds %d (reuse tiles more).", r.tiles8, MAX_TILES), null));
        }
        if (r.shapes8 > MAX_SHAPES) {
            r.issues.add(new Issue(false, String.format(Locale.ROOT, "About %d different 8x8 collision shapes: the converter allows %d.", r.shapes8, MAX_SHAPES), null));
        }
        return r;
    }

    /**
     * Different 8 x 8 cells of the drawn stage layer with the decorations and checkpoint posts the
     * converter bakes into it (sa2-export), counting X/Y flips as the same: an estimate of the SA2 tiles.
     */
    static int countTiles(Stage stage, StageDoc doc, Set<Integer> colours) {
        final int c = 128;
        Image img = Image.createImage(c, c);
        Graphics g = img.getGraphics();
        int[] px = new int[c * c];
        Set<String> seen = new HashSet<String>();
        int[] cell = new int[64];
        for (int cy = 0; cy < stage.height(); cy += c) {
            for (int cx = 0; cx < stage.width(); cx += c) {
                g.setColor(0xFF00FF);
                g.fillRect(0, 0, c, c);
                stage.drawLayer(g, 1, cx, cy, c, c);
                for (Section s : doc.sections) {
                    for (DocObject o : s.objects) {
                        if (o.type() != Kind.DECORATION && o.type() != Kind.CHECKPOINT) continue;
                        int x = s.px() + o.x - cx, y = s.py() + o.y - cy;
                        if (x < -300 || y < -300 || x > c + 300 || y > c + 300) continue;
                        Art.paintObject(g, o, x, y);
                    }
                }
                img.getRGB(px, 0, c, 0, 0, c, c);
                for (int ty = 0; ty < c; ty += 8) {
                    for (int tx = 0; tx < c; tx += 8) {
                        if (cx + tx >= stage.width() || cy + ty >= stage.height()) continue;
                        boolean empty = true;
                        for (int y = 0; y < 8; y++) {
                            for (int x = 0; x < 8; x++) {
                                int v = px[tx + x + (ty + y) * c] & 0xFFFFFF;
                                cell[x + y * 8] = v;
                                if (v != 0xFF00FF) {
                                    empty = false;
                                    colours.add(v);
                                }
                            }
                        }
                        if (!empty) seen.add(canonical(cell));
                    }
                }
            }
        }
        return seen.size();
    }

    /** Colours of the background layer (one repeat). */
    static void countBackground(Stage stage, Set<Integer> colours) {
        final int c = 128;
        Image img = Image.createImage(c, c);
        Graphics g = img.getGraphics();
        int[] px = new int[c * c];
        for (int cy = 0; cy < stage.height(); cy += c) {
            for (int cx = 0; cx < 1024; cx += c) {
                g.setColor(0xFF00FF);
                g.fillRect(0, 0, c, c);
                stage.drawLayer(g, 0, cx, cy, c, c);
                img.getRGB(px, 0, c, 0, 0, c, c);
                for (int v : px) if ((v & 0xFFFFFF) != 0xFF00FF) colours.add(v & 0xFFFFFF);
            }
        }
    }

    /** Different 8 x 8 collision cells (both layers' values; flips count as the same). */
    static int countShapes(CollisionMap map) {
        Set<String> seen = new HashSet<String>();
        int[] cell = new int[64];
        for (int layer = 0; layer < 2; layer++) {
            for (int ty = 0; ty < map.height(); ty += 8) {
                for (int tx = 0; tx < map.width(); tx += 8) {
                    boolean empty = true;
                    for (int y = 0; y < 8; y++) {
                        for (int x = 0; x < 8; x++) {
                            int v = map.solid(tx + x, ty + y, layer);
                            if (tx + x >= map.width() || ty + y >= map.height()) v = 0;
                            cell[x + y * 8] = v;
                            if (v != 0) empty = false;
                        }
                    }
                    if (!empty) seen.add(canonical(cell));
                }
            }
        }
        return seen.size();
    }

    private static String canonical(int[] cell) {
        String best = null;
        StringBuilder b = new StringBuilder(64 * 3);
        for (int f = 0; f < 4; f++) {
            b.setLength(0);
            for (int y = 0; y < 8; y++) {
                for (int x = 0; x < 8; x++) {
                    int sx = (f & 1) != 0 ? 7 - x : x, sy = (f & 2) != 0 ? 7 - y : y;
                    b.append(Integer.toHexString(cell[sx + sy * 8])).append(',');
                }
            }
            String k = b.toString();
            if (best == null || k.compareTo(best) < 0) best = k;
        }
        return best;
    }
}
