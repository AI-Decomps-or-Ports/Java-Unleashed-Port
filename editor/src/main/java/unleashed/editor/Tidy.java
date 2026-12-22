package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.Stage;

/**
 * SHAKE / TIDY (shake the phone, or T on the PC): the parts get snapped to the object grid, and
 * the ones that stand on the ground (enemies, the start, checkpoints, item boxes, ground springs,
 * dash panels, drums, the goal) but hang in the air are dropped onto the ground below them, or
 * lifted out of it if they are sunk in. Parts that belong in the air (rings, boost rings, platforms,
 * poles, regions, gates) are only snapped. One undo step.
 */
public final class Tidy {
    private Tidy() {}

    /** A part sunk deeper than this into the ground is left alone (it was put inside on purpose). */
    static final int MAX_LIFT = 24;

    /** What tidying did. */
    public static final class Result {
        public int snapped, dropped, lifted, noGround;
        /** The parts that moved. */
        public final List<DocObject> moved = new ArrayList<DocObject>();

        public int total() {
            return moved.size();
        }

        @Override
        public String toString() {
            if (moved.isEmpty() && noGround == 0) return "ALL TIDY";
            StringBuilder b = new StringBuilder("TIDIED ").append(moved.size());
            if (dropped > 0) b.append(", ").append(dropped).append(" DROPPED");
            if (lifted > 0) b.append(", ").append(lifted).append(" LIFTED");
            if (noGround > 0) b.append(", ").append(noGround).append(" WITH NO GROUND NEAR");
            return b.toString();
        }
    }

    /** True if the part stands on the ground in the game (so a floating one gets dropped). */
    public static boolean standsOnGround(DocObject o) {
        switch (o.type()) {
            // the goal is a region (its top-left corner is no foot): never dropped
            // dash panels lie on slopes, rails and ground lines the originals place them on exactly: only snapped
            case PLAYER_START: case CHECKPOINT: case ITEM_BOX: return true;
            // the piranha (176x220 kind 38) and the 240x320 leaping fish (kind 4, look 0) wait in water
            case ENEMY: return o.kind != 38 && !(o.kind == 4 && o.param(1, 0) == 0 && unleashed.advance.stage.GameVariant.current() == unleashed.advance.stage.GameVariant.MOBILE);
            case SPRING:
                if (o.kind == 37) return false; // drums sit on poles in the air, not on the ground
                // a spring that throws straight up stands on the ground; the others sit on walls or in the air
                return o.param(2, 0) == 0 && o.param(3, 0) < 0;
            default: return false;
        }
    }

    /** The collision layer a part is on (its "layer" param, else 0). */
    static int layerOf(DocObject o) {
        String[] names = Palettes.paramNames(o);
        for (int i = 0; i < names.length; i++) if (names[i].equals("draw layer")) return o.param(i, 0) & 1;
        return 0;
    }

    /**
     * The ground under (x, y) on a layer: the y of the last empty pixel above the first solid one
     * at or below y (where a part's base sits), or Integer.MIN_VALUE if there is none down to the
     * stage's bottom. If (x, y) is inside the ground, the surface above it (up to {@link #MAX_LIFT}).
     */
    public static int groundBelow(CollisionMap m, int x, int y, int layer) {
        if (x < 0 || x >= m.width()) return Integer.MIN_VALUE;
        if (y >= 0 && y < m.height() && m.solid(x, y, layer) != CollisionMap.EMPTY) {
            for (int up = 1; up <= MAX_LIFT; up++) {
                int yy = y - up;
                if (yy < 0) return Integer.MIN_VALUE;
                if (m.solid(x, yy, layer) == CollisionMap.EMPTY) return yy;
            }
            return Integer.MIN_VALUE;
        }
        for (int yy = Math.max(0, y + 1); yy < m.height(); yy++) {
            if (m.solid(x, yy, layer) != CollisionMap.EMPTY) return yy - 1;
        }
        return Integer.MIN_VALUE;
    }

    /**
     * A ground part this close to where its kind rests (in px) is left where it is: the originals put the
     * same kind a few px apart on slopes, bridges and platform edges, and tidying shouldn't undo that.
     */
    static final int SETTLED = 12;

    /** How far above its record the ground is looked for (a base sunk deeper is left alone). */
    static final int PROBE_UP = 32;
    /** Learned offsets further than this from the ground don't count. */
    static final int MAX_OFFSET = 160;

    /** The learning key of a part: kind, look and type (a checkpoint's foot differs from an item box's). */
    static String key(DocObject o) {
        // the look (variant) and facing too: robots that hover and robots that walk share a kind
        return o.kind + "/" + o.anim() + "/" + o.param(1, 0) + "/" + (o.flipped() ? 1 : 0) + "/" + o.type();
    }

    private static final java.util.Map<String, java.util.Map<String, Integer>> OFFSETS = new java.util.HashMap<String, java.util.Map<String, Integer>>();

    /**
     * Where each kind of ground part sits relative to the ground in the original day stages of the stage's
     * build: ground y minus the record's y, the most common value per {@link #key} (a checkpoint's record is
     * 45 px above its foot, an item box's, an enemy's or a spring's have their own). Learned at run time.
     */
    static synchronized java.util.Map<String, Integer> offsets(unleashed.advance.stage.GameVariant v) {
        java.util.Map<String, Integer> out = OFFSETS.get(v.name());
        if (out != null) return out;
        java.util.Map<String, java.util.Map<Integer, Integer>> votes = new java.util.HashMap<String, java.util.Map<Integer, Integer>>();
        for (int level : v.dayStages()) {
            StageDoc d = StageDoc.fromOriginal(v, level);
            CollisionMap m = DocBuilder.build(d).collision();
            for (Section s : d.sections) {
                for (DocObject o : s.objects) {
                    if (!standsOnGround(o)) continue;
                    int x = s.px() + o.x, y = s.py() + o.y;
                    int g0 = groundBelow(m, x, y - PROBE_UP, 0), g1 = groundBelow(m, x, y - PROBE_UP, 1);
                    int g = g0 == Integer.MIN_VALUE ? g1 : g1 == Integer.MIN_VALUE ? g0 : Math.min(g0, g1);
                    if (g == Integer.MIN_VALUE) continue;
                    if (Math.abs(g - y) > MAX_OFFSET) continue;
                    java.util.Map<Integer, Integer> vk = votes.get(key(o));
                    if (vk == null) votes.put(key(o), vk = new java.util.HashMap<Integer, Integer>());
                    Integer n = vk.get(g - y);
                    vk.put(g - y, n == null ? 1 : n + 1);
                }
            }
        }
        out = new java.util.HashMap<String, Integer>();
        for (java.util.Map.Entry<String, java.util.Map<Integer, Integer>> e : votes.entrySet()) {
            int best = 0, bestN = -1;
            for (java.util.Map.Entry<Integer, Integer> c : e.getValue().entrySet()) {
                if (c.getValue() > bestN || c.getValue() == bestN && Math.abs(c.getKey()) < Math.abs(best)) {
                    best = c.getKey();
                    bestN = c.getValue();
                }
            }
            out.put(e.getKey(), best);
        }
        OFFSETS.put(v.name(), out);
        return out;
    }

    /**
     * The y a ground part rests at on this ground: the ground under it (looked for from {@link #PROBE_UP}
     * above its record) minus its kind's learned offset; Integer.MIN_VALUE if there's no ground below.
     */
    public static int restY(Editor ed, DocObject o, CollisionMap m, int x, int y) {
        // the nearer surface below on either collision layer (a part may stand on the other layer's ground)
        int g0 = groundBelow(m, x, y - PROBE_UP, 0), g1 = groundBelow(m, x, y - PROBE_UP, 1);
        int g = g0 == Integer.MIN_VALUE ? g1 : g1 == Integer.MIN_VALUE ? g0 : Math.min(g0, g1);
        if (g == Integer.MIN_VALUE) return g;
        Integer d = offsets(ed.doc().variant).get(key(o));
        return g - (d == null ? 0 : d);
    }

    /** Tidies the parts (one undo step) on the built stage. */
    public static Result tidy(Editor ed, List<DocObject> parts, Stage built) {
        Result r = new Result();
        CollisionMap m = built == null ? null : built.collision();
        int grid = Math.max(1, ed.snap);
        int keep = ed.snap;
        ed.snap = 1;
        ed.history.begin("tidy");
        try {
            for (DocObject o : new ArrayList<DocObject>(parts)) {
                int[] p = ed.stagePos(o);
                if (p == null) continue;
                if (isOriginal(ed, o)) continue; // an original's part, untouched: where the original game puts it
                int nx = Math.round(p[0] / (float) grid) * grid;
                int ny;
                boolean ground = standsOnGround(o) && m != null;
                if (ground) {
                    int g = restY(ed, o, m, nx, p[1]);
                    if (g != Integer.MIN_VALUE && Math.abs(g - p[1]) <= SETTLED) g = p[1]; // settled already
                    // not when something it can stand on is in between (a platform, a solid object, a swing): it stands on that
                    if (g != Integer.MIN_VALUE && g > p[1] && supported(ed, o, nx, p[1], g)) g = p[1];
                    // only a short drop: further down it may stand on a rail or hang on purpose
                    if (g != Integer.MIN_VALUE && Math.abs(g - p[1]) > 4 * ed.doc().tile) g = Integer.MIN_VALUE;
                    if (g == Integer.MIN_VALUE) {
                        r.noGround++;
                        ny = Math.round(p[1] / (float) grid) * grid;
                    } else {
                        ny = g;
                        if (g > p[1]) r.dropped++;
                        else if (g < p[1]) r.lifted++;
                    }
                } else {
                    ny = Math.round(p[1] / (float) grid) * grid;
                }
                if (nx != p[0] || ny != p[1]) {
                    if (nx != p[0] || !ground) r.snapped++;
                    ed.move(o, nx - p[0], ny - p[1]);
                    r.moved.add(o);
                }
            }
        } finally {
            ed.history.end();
            ed.snap = keep;
        }
        return r;
    }

    /** True if a part it can stand on (platform, crusher, solid scenery, swing, breakable) is under (x, y) before the ground at g. */
    static boolean supported(Editor ed, DocObject self, int x, int y, int g) {
        for (Section s : ed.doc().sections) {
            for (DocObject o : s.objects) {
                if (o == self) continue;
                boolean solid = o.type() == unleashed.advance.stage.StageObject.Kind.PLATFORM || o.kind == 36 || o.kind == 10 || o.kind == 11;
                if (!solid) continue;
                int[] b = Art.bounds(o);
                int ox = s.px() + o.x, oy = s.py() + o.y;
                if (x >= ox + b[0] - 2 && x <= ox + b[2] + 2 && oy + b[3] >= y - 4 && oy + b[1] <= g) return true;
            }
        }
        return false;
    }

    /** True if the part is one of its section's imported original's, unchanged. */
    static boolean isOriginal(Editor ed, DocObject o) {
        Section s = ed.sectionOf(o);
        if (s == null || s.imported == null) return false;
        for (DocObject k : s.imported.objects) if (k.sameAs(o)) return true;
        return false;
    }

    /** The parts to tidy: the picked ones, the selected one, or else every part inside the box {l, t, r, b} (stage px). */
    public static List<DocObject> targets(Editor ed, int[] box) {
        List<DocObject> out = new ArrayList<DocObject>(ed.selectedObjects());
        if (!out.isEmpty() || box == null) return out;
        for (Section s : ed.doc().sections) {
            for (DocObject o : s.objects) {
                int x = s.px() + o.x, y = s.py() + o.y;
                if (x >= box[0] && x <= box[2] && y >= box[1] && y <= box[3]) out.add(o);
            }
        }
        return out;
    }
}
