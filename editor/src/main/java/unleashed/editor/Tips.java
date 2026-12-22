package unleashed.editor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import unleashed.advance.physics.Tuning;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Soft advice under CHECK's TIPS heading (docs/EDITOR.md, "Tips"): level-design hints such as rings
 * that lead into a pit, a spring chain that carries Sonic a long way with no input, spikes or a
 * spring not on the ground, an enemy inside solid ground, a long run of pits with no floor, many
 * 1-ups, a loop with no flat run-up. Each is a {@link Validator.Issue} with {@code error} false, a
 * place and a FIX hint; a tip never blocks READY TO PLAY.
 */
public final class Tips {
    private Tips() {}

    /** At most this many tips are listed. */
    public static final int MAX = 30;
    /** More 1-ups than this is a tip. */
    public static final int ONE_UPS = 2;
    /** A launcher chain this long (launchers in a row) is a tip. */
    public static final int CHAIN = 4;
    /** A floorless stretch this wide (px) is a tip. */
    public static final int FLOORLESS = 384;
    /** The flat run-up a loop wants (px). */
    public static final int RUN_UP = 96;

    /** The tips of a document (builds the stage: not every frame). */
    public static List<Validator.Issue> of(StageDoc doc) {
        StageDoc.use(doc.variant);
        return of(doc, DocBuilder.build(doc));
    }

    /** The tips of a document whose stage is already built ({@link DocBuilder#build}). */
    public static List<Validator.Issue> of(StageDoc doc, Stage stage) {
        List<Validator.Issue> out = new ArrayList<Validator.Issue>();
        CollisionMap m = stage.collision();
        // each check guarded on its own: a tip must never break CHECK
        try { oneUps(doc, out); } catch (RuntimeException e) { /* skip this tip */ }
        try { loops(doc, m, out); } catch (RuntimeException e) { /* skip this tip */ }
        try { floating(stage, m, out); } catch (RuntimeException e) { /* skip this tip */ }
        try { enemiesInGround(stage, m, out); } catch (RuntimeException e) { /* skip this tip */ }
        try { ringsIntoPits(doc, stage, m, out); } catch (RuntimeException e) { /* skip this tip */ }
        try { floorless(doc, stage, m, out); } catch (RuntimeException e) { /* skip this tip */ }
        try { chains(stage, out); } catch (RuntimeException e) { /* skip this tip */ }
        while (out.size() > MAX) out.remove(out.size() - 1);
        return out;
    }

    static Validator.Issue tip(String text, int x, int y, String hint) {
        return new Validator.Issue(false, text, null).at(Math.max(0, x), Math.max(0, y)).hint(hint);
    }

    /** True if (x, y) is solid ground of either layer (one-way floors count). */
    static boolean ground(CollisionMap m, int x, int y) {
        if (x < 0 || y < 0 || x >= m.width() || y >= m.height()) return false;
        return m.solid(x, y, 0) != CollisionMap.EMPTY || m.solid(x, y, 1) != CollisionMap.EMPTY;
    }

    /** True if (x, y) is a full wall on both layers (not a one-way floor). */
    static boolean inside(CollisionMap m, int x, int y) {
        if (x < 0 || y < 0 || x >= m.width() || y >= m.height()) return false;
        return m.solid(x, y, 0) == CollisionMap.SOLID && m.solid(x, y, 1) == CollisionMap.SOLID;
    }

    /** More than {@link #ONE_UPS} 1-up boxes: lives stop meaning much. */
    static void oneUps(StageDoc doc, List<Validator.Issue> out) {
        int n = 0;
        for (Section s : doc.sections) {
            for (DocObject o : s.objects) {
                if (o.kind != 6 || o.param(1, 0) != 13) continue;
                n += 1 + o.copies();
                if (n == ONE_UPS + 1) {
                    out.add(tip(String.format(Locale.ROOT, "More than %d 1-UPs: extra lives stop feeling special.", ONE_UPS), s.px() + o.x, s.py() + o.y,
                            "Keep one or two, hidden off the main route as a reward."));
                }
            }
        }
    }

    /** Loops whose way in has no flat run before it: Sonic arrives too slow and falls off. */
    static void loops(StageDoc doc, CollisionMap m, List<Validator.Issue> out) {
        int reported = 0;
        for (Section s : doc.sections) {
            for (DocPath p : s.paths) {
                int n = p.points(), first = -1;
                for (int i = 0; i + 1 < n; i++) {
                    if (Stamps.inverted(p, i)) {
                        first = i;
                        break;
                    }
                }
                if (first < 0) continue;
                int a = first;
                while (a > 0 && !Stamps.flat(p, a - 1)) a--;
                int ax = s.px() + p.xs[a], ay = s.py() + p.ys[a];
                int dir = p.xs[a] <= p.xs[first] ? -1 : 1; // the run-up is on the far side from the loop
                int missing = 0, samples = 0;
                for (int k = 16; k <= RUN_UP + 16; k += 8) {
                    samples++;
                    int x = ax + dir * k;
                    boolean found = false;
                    for (int y = ay - 12; y <= ay + 12 && !found; y++) found = ground(m, x, y + 1) && !ground(m, x, y - 4);
                    if (!found) missing++;
                }
                if (missing * 4 > samples && reported++ < 5) {
                    out.add(tip("A loop at " + ax + "," + ay + " has no flat run-up: Sonic may arrive too slow and drop out.", ax, ay,
                            "Give it about " + RUN_UP + " px of flat ground before it, or a dash panel on the way in."));
                }
            }
        }
    }

    /** Ground springs and touch hazards with nothing solid next to them. */
    static void floating(Stage stage, CollisionMap m, List<Validator.Issue> out) {
        int reported = 0;
        for (StageObject o : stage.objects()) {
            boolean groundSpring = o.kind == Kind.SPRING && o.originalKind == 1 && (o.originalAnim == 16 || o.originalAnim == 20);
            boolean hazard = o.kind == Kind.HAZARD && o.originalKind == 28;
            if (!groundSpring && !hazard) continue;
            boolean near = false;
            for (int dy = -24; dy <= 6 && !near; dy += 2) {
                for (int dx = -10; dx <= 10 && !near; dx += 2) near = ground(m, o.x + dx, o.y + dy);
            }
            if (near || reported++ >= 8) continue;
            String what = groundSpring ? "A ground spring" : "A hazard";
            out.add(tip(what + " at " + o.x + "," + o.y + " is in the air, not on the ground.", o.x, o.y,
                    groundSpring ? "Move it down onto the floor, or use an air spring." : "Set it on the ground or against a wall."));
        }
    }

    /** Enemies whose body is inside solid ground: they can't move and can't be hit fairly. */
    static void enemiesInGround(Stage stage, CollisionMap m, List<Validator.Issue> out) {
        int reported = 0;
        for (StageObject o : stage.objects()) {
            if (o.kind != Kind.ENEMY || o.originalKind == 38) continue; // the piranha lives below the ground line
            if (inside(m, o.x, o.y - 10) && inside(m, o.x, o.y - 4) && reported++ < 8) {
                out.add(tip("An enemy at " + o.x + "," + o.y + " is inside solid ground.", o.x, o.y, "Move it up so it stands on the ground."));
            }
        }
    }

    /** Rings over a pit with no floor below and nothing ahead to land on: they lead the player into it. */
    static void ringsIntoPits(StageDoc doc, Stage stage, CollisionMap m, List<Validator.Issue> out) {
        int reported = 0, lastX = Integer.MIN_VALUE;
        for (StageObject o : stage.objects()) {
            if (o.kind != Kind.RING) continue;
            int x = o.x, y = o.y;
            if (x < lastX + 400 || x <= 0 || x >= m.width() - 1) continue;
            if (!Validator.pitBelow(doc, m, x, y)) continue;
            boolean land = false;
            for (int xx = x; xx <= x + 400 && !land && xx < m.width(); xx += 8) {
                for (int yy = Math.max(1, y - 160); yy < Math.min(m.height() - 1, y + 200) && !land; yy += 4) {
                    land = ground(m, xx, yy) && !ground(m, xx, yy - 8) && !Validator.pitBelow(doc, m, xx, yy);
                }
            }
            if (land || Validator.helperOver(stage, x - 160, x + 400)) continue;
            lastX = x;
            if (reported++ < 6) {
                out.add(tip("Rings at " + x + "," + y + " lead into a pit with nothing to land on.", x, y,
                        "Point the rings at safe ground, or add a floor, a platform or a spring past them."));
            }
        }
    }

    /** Long stretches with no floor at all (or only deadly floor). */
    static void floorless(StageDoc doc, Stage stage, CollisionMap m, List<Validator.Issue> out) {
        int w = m.width(), h = m.height(), start = -1, reported = 0;
        for (int x = 0; x <= w; x += 8) {
            boolean floor = false;
            if (x < w) {
                for (int y = 0; y < h && !floor; y += 4) {
                    if (m.solid(x, y, 0) == CollisionMap.EMPTY && m.solid(x, y, 1) == CollisionMap.EMPTY) continue;
                    final int T = doc.tile;
                    Section s = doc.sectionAt(Math.floorDiv(x, T), Math.floorDiv(y, T));
                    floor = s == null || s.coll(Math.floorDiv(x, T) - s.ox, Math.floorDiv(y, T) - s.oy) != Shapes.DEADLY;
                }
            }
            if (!floor && start < 0) start = x;
            if (floor && start >= 0) {
                int len = x - start;
                boolean helped = Validator.helperOver(stage, start, x);
                if ((len >= FLOORLESS && !helped || len >= FLOORLESS * 2) && reported++ < 5) {
                    out.add(tip(String.format(Locale.ROOT, "%d px with no floor (%d to %d): one missed jump here costs a life.", len, start, x),
                            start + len / 2, Math.max(0, h - 64), "Break it up with ground to land on, or keep a low floor under the platforms."));
                }
                start = -1;
            }
        }
    }

    /** Springs and boost rings that hand Sonic on to each other a long way: a stretch with nothing to do. */
    static void chains(Stage stage, List<Validator.Issue> out) {
        Tuning t = Tuning.unleashed();
        List<StageObject> launchers = new ArrayList<StageObject>();
        for (StageObject o : stage.objects()) if (o.kind == Kind.SPRING || o.kind == Kind.BOOST_RING || o.kind == Kind.DASH_PANEL) launchers.add(o);
        Map<StageObject, StageObject> next = new HashMap<StageObject, StageObject>();
        Map<StageObject, StageObject> prev = new HashMap<StageObject, StageObject>();
        for (StageObject o : launchers) {
            Trajectory.Flight f = Trajectory.of(stage, o, t, launchers);
            if (f.end != Trajectory.End.CHAINED) continue;
            int[] e = f.last();
            StageObject n = Trajectory.touched(launchers, o, e[0], e[1]);
            if (n != null) {
                next.put(o, n);
                prev.put(n, o);
            }
        }
        int reported = 0;
        for (StageObject o : launchers) {
            if (prev.containsKey(o) || !next.containsKey(o)) continue; // chain heads only
            int count = 1;
            StageObject c = o;
            java.util.Set<StageObject> seen = new java.util.HashSet<StageObject>();
            seen.add(o);
            while (next.containsKey(c) && seen.add(next.get(c))) {
                c = next.get(c);
                count++;
            }
            if (count >= CHAIN && reported++ < 5) {
                out.add(tip(count + " launchers in a row from " + o.x + "," + o.y + " carry Sonic " + Math.abs(c.x - o.x) + " px with no input.", o.x, o.y,
                        "Fine for a show piece; for play, break it with a bit of ground to run or jump on."));
            }
        }
    }
}
