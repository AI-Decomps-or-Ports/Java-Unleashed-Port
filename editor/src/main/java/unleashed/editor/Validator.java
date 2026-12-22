package unleashed.editor;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.advance.physics.Buttons;
import unleashed.advance.physics.Player;
import unleashed.advance.physics.Tuning;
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
        /** Where it is (stage px), to jump there; -1 if it is about the whole stage. */
        public int x = -1, y = -1;
        /** How to fix it, in a few words. */
        public String hint = "";

        Issue(boolean error, String text, Section section) {
            this.error = error;
            this.text = text;
            this.section = section;
            if (section != null) {
                x = section.px() + section.widthPx() / 2;
                y = section.py() + section.heightPx() / 2;
            }
        }

        Issue at(int x, int y) {
            this.x = x;
            this.y = y;
            return this;
        }

        Issue hint(String h) {
            this.hint = h;
            return this;
        }

        public boolean hasPlace() {
            return x >= 0 && y >= 0;
        }

        @Override
        public String toString() {
            return (error ? "ERROR: " : "WARNING: ") + text;
        }
    }

    /** What the deep check measured. */
    public static final class Report {
        public final List<Issue> issues = new ArrayList<Issue>();
        /** Soft advice ({@link Tips}; deep check only): shown under TIPS, never an error, never blocks play. */
        public final List<Issue> tips = new ArrayList<Issue>();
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
        StageDoc.use(doc.variant); // the stage's own build's files (both builds may be loaded)
        Report r = new Report();
        doc.normalize();
        r.widthPx = doc.widthTiles() * doc.tile;
        r.heightPx = doc.heightTiles() * doc.tile;
        List<Object[]> starts = doc.starts(), goals = doc.goals();
        if (starts.isEmpty()) r.issues.add(new Issue(true, "No PLAYER START.", null).hint("OBJECTS > PLAYER > PLAYER START, then tap where Sonic begins."));
        if (starts.size() > 1) r.issues.add(at(new Issue(false, starts.size() + " PLAYER STARTs: the first one is used.", null), starts.get(1)).hint("Delete the extra one."));
        if (goals.isEmpty()) r.issues.add(new Issue(true, "No GOAL.", null).hint("OBJECTS > CHECKPOINTS & GOAL > GOAL, at the stage's end."));
        if (goals.size() > 1) r.issues.add(at(new Issue(false, goals.size() + " GOALs: the first one ends the stage.", null), goals.get(1)).hint("Delete the extra one."));
        if (r.widthPx > MAX_PX || r.heightPx > MAX_PX) {
            r.issues.add(new Issue(true, String.format(Locale.ROOT, EditorFeatures.ADVANCE ? "Stage is %d x %d px: the Redux build allows at most %d px each way."
                    : "Stage is %d x %d px: the game's level format keeps positions in 16 bits, at most %d px each way.", r.widthPx, r.heightPx, MAX_PX), null));
        } else if (EditorFeatures.ADVANCE && (r.widthPx > KNOWN_W || r.heightPx > KNOWN_H)) {
            r.issues.add(new Issue(false, String.format(Locale.ROOT, "Stage is %d x %d px, bigger than SA2's largest act (%d x %d): may not convert.",
                    r.widthPx, r.heightPx, KNOWN_W, KNOWN_H), null));
        }
        for (int i = 0; i < doc.sections.size(); i++) {
            Section a = doc.sections.get(i);
            for (int j = i + 1; j < doc.sections.size(); j++) {
                Section b = doc.sections.get(j);
                if (a.ox < b.ox + b.cols && b.ox < a.ox + a.cols && a.oy < b.oy + b.rows && b.oy < a.oy + a.rows) {
                    r.issues.add(new Issue(true, a.name + " and " + b.name + " overlap.", b).hint("Move one with UP / DOWN, or remove it."));
                }
            }
            for (DocObject o : a.objects) {
                int x = a.px() + o.x, y = a.py() + o.y;
                if (x < 0 || y < 0 || x > r.widthPx || y > r.heightPx) {
                    r.issues.add(new Issue(false, Palettes.name(o) + " at " + x + "," + y + " is outside the stage.", a).at(Math.max(0, x), Math.max(0, y))
                            .hint("Drag it back inside, or delete it."));
                }
            }
        }
        overlapping(doc, r);
        if (!EditorFeatures.ADVANCE) javaLimits(doc, r);
        if (r.widthPx > MAX_PX || r.heightPx > MAX_PX) {
            r.issues.get(r.issues.size() - 1).hint("Remove or shorten sections.");
        }
        return r;
    }

    private static Issue at(Issue i, Object[] so) {
        Section s = (Section) so[0];
        DocObject o = (DocObject) so[1];
        return i.at(s.px() + o.x, s.py() + o.y);
    }

    /** Objects of the same kind on the same spot (within 4 px): usually a double tap or a paste on top. */
    static void overlapping(StageDoc doc, Report r) {
        List<int[]> seen = new ArrayList<int[]>();
        int reported = 0;
        for (Section s : doc.sections) {
            for (DocObject o : s.objects) {
                int x = s.px() + o.x, y = s.py() + o.y;
                for (int[] p : seen) {
                    if (p[2] == o.kind && p[3] == o.param(1, 0) && Math.abs(p[0] - x) <= 4 && Math.abs(p[1] - y) <= 4) {
                        if (reported++ < 20) {
                            r.issues.add(new Issue(false, "Two " + Palettes.name(o) + " on the same spot (" + x + "," + y + ").", s).at(x, y)
                                    .hint("Delete one of them."));
                        }
                        break;
                    }
                }
                seen.add(new int[] {x, y, o.kind, o.param(1, 0)});
            }
        }
    }

    /** The quick checks, then the walker and the SA2 budgets on the built stage. */
    public static Report deep(StageDoc doc) {
        StageDoc.use(doc.variant); // the stage's own build's files (both builds may be loaded)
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
                    r.issues.add(new Issue(false, s.name + " is not reached from the start (walker check).", s)
                            .hint("Join its floor to the one before (UP / DOWN), or add a spring or a ramp. Test-play to be sure."));
                }
            }
            if (!w.reachedGoal) {
                r.issues.add(new Issue(false, String.format(Locale.ROOT, "The walker doesn't reach the goal (closest %d,%d). Test-play to be sure.",
                        w.closestX, w.closestY), null).at(w.closestX, w.closestY).hint("Look at what blocks the way here: a wall, a gap, a missing spring."));
            }
        }
        launchers(stage, r);
        gaps(doc, stage, r);
        try {
            r.tips.addAll(Tips.of(doc, stage)); // advice only: never an error, never blocks play
        } catch (RuntimeException e) {
            // no tips this time
        }
        Set<Integer> colours = new HashSet<Integer>();
        r.tiles8 = countTiles(stage, doc, colours);
        countBackground(stage, colours);
        r.colours = colours.size();
        if (EditorFeatures.ADVANCE && r.colours > MAX_COLOURS) {
            r.issues.add(new Issue(false, String.format(Locale.ROOT, "About %d colours in the stage and background: the Redux build allows %d with the sprites.", r.colours, MAX_COLOURS), null));
        }
        r.shapes8 = countShapes(stage.collision());
        // the 240x320 build's stages are drawn per pixel in Redux (sa2convert --direct-only): no tile budget
        if (EditorFeatures.ADVANCE && r.tiles8 > MAX_TILES && doc.variant != unleashed.advance.stage.GameVariant.MOBILE) {
            r.issues.add(new Issue(false, String.format(Locale.ROOT, "About %d different 8x8 tiles: an SA2 act holds %d (reuse tiles more).", r.tiles8, MAX_TILES), null));
        }
        if (EditorFeatures.ADVANCE && r.shapes8 > MAX_SHAPES) {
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
                    if (!empty) seen.add(java.util.Arrays.toString(cell)); // the converter merges no flips (docs/STAGE-FORMAT.md)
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

    /** Springs, dash panels and boost rings whose predicted flight leaves the stage or falls out of it. */
    static void launchers(Stage stage, Report r) {
        int n = 0;
        for (Trajectory.Flight f : Trajectory.all(stage)) {
            if (f.end != Trajectory.End.OUT_OF_STAGE && f.end != Trajectory.End.FELL) continue;
            if (f.kind == Kind.DASH_PANEL) continue; // a dash panel only speeds Sonic up: the player steers and jumps after it
            if (n++ >= 20) break;
            String what = f.kind == Kind.SPRING ? "A spring" : f.kind == Kind.BOOST_RING ? "A boost ring" : "A dash panel";
            r.issues.add(new Issue(false, what + " at " + f.fromX + "," + f.fromY + (f.end == Trajectory.End.FELL ? " throws Sonic into a pit." : " throws Sonic out of the stage."), null)
                    .at(f.fromX, f.fromY).hint("Turn it, lower its speed x / speed y, or give the arc somewhere to land."));
        }
    }

    /** Everything that can carry Sonic over a pit (so a gap with one of them is meant). */
    static boolean helperOver(Stage stage, int x0, int x1) {
        for (unleashed.advance.stage.StageObject o : stage.objects()) {
            if (o.x < x0 - 160 || o.x > x1 + 32) continue;
            switch (o.kind) {
                case SPRING: case BOOST_RING: case DASH_PANEL: case PLATFORM: case OTHER: return true;
                default: break;
            }
        }
        for (unleashed.advance.stage.StagePath p : stage.scriptedPaths()) {
            for (int i = 0; i < p.xs.length; i++) if (p.xs[i] > x0 && p.xs[i] < x1) return true;
        }
        return false;
    }

    static boolean surface(CollisionMap m, int x, int y) {
        if (m.solid(x, y, 0) == CollisionMap.EMPTY || m.solid(x, y - 1, 0) != CollisionMap.EMPTY) return false;
        for (int k = 2; k <= 28; k += 2) if (m.solid(x, y - k, 0) != CollisionMap.EMPTY) return false;
        return true;
    }

    /** True if nothing (or only deadly ground) is below (x, y) down to the bottom. */
    static boolean pitBelow(StageDoc doc, CollisionMap m, int x, int y) {
        for (int yy = Math.max(0, y - 24); yy < m.height(); yy++) {
            if (m.solid(x, yy, 0) != CollisionMap.EMPTY) {
                final int T = doc.tile;
                Section s = doc.sectionAt(Math.floorDiv(x, T), Math.floorDiv(yy, T));
                return s != null && s.coll(Math.floorDiv(x, T) - s.ox, Math.floorDiv(yy, T) - s.oy) == Shapes.DEADLY;
            }
        }
        return true;
    }

    /** The far side of a pit: the first ground ahead at about the same height (or lower), or null. */
    static int[] farSide(CollisionMap m, int x, int y, int dir) {
        for (int xx = x + dir * 8; xx > 0 && xx < m.width() - 1 && Math.abs(xx - x) < 1200; xx += dir * 4) {
            for (int yy = Math.max(1, y - 96); yy < Math.min(m.height() - 1, y + 160); yy++) {
                if (surface(m, xx, yy)) return new int[] {xx, yy};
            }
        }
        return null;
    }

    /** A running (and a boosted) jump from the edge, with the real physics: does Sonic land on the far side? */
    static boolean jumpCrosses(CollisionMap m, int edgeX, int y, int dir, int farX) {
        Tuning t = Tuning.unleashed();
        for (int speed : new int[] {t.topSpeed, t.boostModeTopSpeed}) {
            Player p = new Player(t);
            p.spawn(edgeX - dir * 40, y + 1);
            for (int i = 0; i < 8 && !p.isOnGround(); i++) p.update(0, m);
            p.launch(dir * speed, 0);
            int hold = dir > 0 ? Buttons.RIGHT : Buttons.LEFT;
            int jumpFrames = 0;
            for (int i = 0; i < 300; i++) {
                boolean atEdge = dir > 0 ? p.x() >= edgeX - 4 : p.x() <= edgeX + 4;
                if (atEdge && jumpFrames == 0 && p.isOnGround()) jumpFrames = 1;
                int b = hold | (jumpFrames > 0 && jumpFrames < 20 ? Buttons.JUMP : 0);
                if (jumpFrames > 0) jumpFrames++;
                p.update(b, m);
                if (p.isDead() || p.y() >= m.height() - 2) break;
                if (jumpFrames > 4 && p.isOnGround() && (dir > 0 ? p.x() >= farX - 8 : p.x() <= farX + 8)) return true;
                if (jumpFrames > 4 && p.isOnGround() && (dir > 0 ? p.x() < edgeX + 8 : p.x() > edgeX - 8)) break; // back where it started
            }
        }
        return false;
    }

    /** Pits that neither a running nor a boosted jump gets over, with nothing (spring, platform, rail...) to help. */
    static void gaps(StageDoc doc, Stage stage, Report r) {
        CollisionMap m = stage.collision();
        int w = m.width(), h = m.height(), reported = 0;
        int skipUntil = -1;
        for (int dir : new int[] {1}) {
            for (int x = 8; x < w - 16 && reported < 10; x += 4) {
                if (x < skipUntil) continue;
                for (int y = 30; y < h - 1; y++) {
                    if (!surface(m, x, y)) continue;
                    int nx = x + dir * 8;
                    boolean ground = false;
                    for (int yy = y - 24; yy <= y + 24 && !ground; yy++) ground = yy > 0 && yy < h && m.solid(nx, yy, 0) != CollisionMap.EMPTY;
                    if (ground || !pitBelow(doc, m, nx, y)) continue;
                    int[] far = farSide(m, x, y, dir);
                    if (far == null) continue;
                    skipUntil = far[0];
                    if (Math.abs(far[0] - x) < 48 || helperOver(stage, Math.min(x, far[0]), Math.max(x, far[0]))) break;
                    if (!jumpCrosses(m, x, y, dir, far[0])) {
                        reported++;
                        r.issues.add(new Issue(false, String.format(Locale.ROOT, "A %d px gap at %d,%d that no jump crosses.", Math.abs(far[0] - x), x, y), null)
                                .at(x, y).hint("Make it narrower, raise the far side, or add a spring, a platform or a boost ring."));
                    }
                    break;
                }
            }
        }
    }

    /**
     * The Java game's own limits, on the stage as it will be saved: the level-pack checks
     * (unleashed.stages.pack.Stage.check: sizes, 16-bit values, links to ids no record has, the 176x220
     * game's tables: {@link #JAVA_RECORDS} records with ring copies, path records, paths, camera and level
     * regions), and the layer-switch parts the game has no record for (left out of the stage file).
     */
    static void javaLimits(StageDoc doc, Report r) {
        int switches = 0;
        for (Section s : doc.sections) for (DocObject o : s.objects) if (o.kind == DocObject.SWITCH) switches++;
        if (switches > 0) {
            r.issues.add(new Issue(false, switches + " LAYER SWITCH part(s): the Java game has no such object; they are left out when it plays.", null)
                    .hint("Delete them; loops switch layers by their own lines."));
        }
        int level = JavaStages.levelOf(doc);
        if (level < 0 || r.widthPx > MAX_PX || r.heightPx > MAX_PX) return;
        try {
            unleashed.advance.stage.LevelData d = JavaStages.level(doc, null);
            unleashed.stages.pack.Stage st = unleashed.stages.pack.StageCodec.fromPayloads(unleashed.stages.pack.StageOverride.formatOf(level), LevelEntries.of(d));
            for (String m : st.check()) {
                // a table the 176x220 game holds (Game.parseLevelActorData, buildPathSegments) overflows: it can't load
                boolean error = m.startsWith("error:") || !JavaStages.isMobile(level) && m.contains("the 176x220 game holds");
                String text = m.replaceFirst("^(error|warning):\\s*", "");
                r.issues.add(new Issue(error, "In the game: " + text, null).hint(error ? "Change the stage until this goes." : "Check it in test-play."));
            }
        } catch (RuntimeException | java.io.IOException e) {
            r.issues.add(new Issue(true, "The stage can't be made into the game's level: " + e.getMessage(), null));
        }
    }

    /** Records the 176x220 levels' table holds (Game.parseLevelActorData: 360). */
    public static final int JAVA_RECORDS = 360;
}
