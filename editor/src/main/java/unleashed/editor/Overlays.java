package unleashed.editor;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * What the editors draw over the stage to show how objects behave, in stage pixels, the same on
 * the PC and the phone: each enemy's box (patrol line and charge reach, or the piranha's leap),
 * where platforms travel, crusher boxes, region boxes, layer-switch areas (the ones placed and the
 * ones the loader makes for loops), and the predicted flight of every spring, dash panel and boost
 * ring ({@link Trajectory}).
 */
public final class Overlays {
    /** One mark: a rectangle {l, t, r, b}, a line or polyline {x0, y0, x1, y1, ...}, or a dot. */
    public static final class Mark {
        public static final int RECT = 0, LINE = 1, DOT = 2;
        public final int type, argb;
        public final int[] pts;
        public final String label;
        /** Drawn dashed (a range, not a solid thing). */
        public final boolean dashed;

        Mark(int type, int argb, int[] pts, String label, boolean dashed) {
            this.type = type;
            this.argb = argb;
            this.pts = pts;
            this.label = label;
            this.dashed = dashed;
        }

        /** {l, t, r, b} around the mark. */
        public int[] bounds() {
            int l = Integer.MAX_VALUE, t = Integer.MAX_VALUE, r = Integer.MIN_VALUE, b = Integer.MIN_VALUE;
            for (int i = 0; i + 1 < pts.length; i += 2) {
                l = Math.min(l, pts[i]);
                r = Math.max(r, pts[i]);
                t = Math.min(t, pts[i + 1]);
                b = Math.max(b, pts[i + 1]);
            }
            return new int[] {l, t, r, b};
        }
    }

    public static final int C_ENEMY = 0xFFFF5050, C_ENEMY_RANGE = 0xFFFFA040, C_PLATFORM = 0xFF60E0FF, C_CRUSHER = 0xFFC080FF,
            C_SWITCH = 0xFF50FFA0, C_LOOP_SWITCH = 0xFF20C070, C_ARC = 0xFFFFF040, C_ARC_BAD = 0xFFFF3030, C_GOAL = 0xFFFFD020,
            C_WATER = 0xFF3090FF, C_REGION = 0xFFA0A0C0;

    /** The patrol keeps this far in from each side of the box (AdvanceStage, Actor.updatePatrollingEnemy). */
    public static final int PATROL_INSET = 48, CHARGE_REACH = 80, LEAP_HEIGHT = 110;

    /** Which kinds of marks to make. */
    public boolean enemies = true, platforms = true, regions = true, switches = true, arcs = true;

    private final Map<Stage, List<Trajectory.Flight>> flights = new IdentityHashMap<Stage, List<Trajectory.Flight>>();

    /** The flights of a built stage (kept for the last few stages built). */
    public synchronized List<Trajectory.Flight> flights(Stage built) {
        List<Trajectory.Flight> f = flights.get(built);
        if (f == null) {
            if (flights.size() > 3) flights.clear();
            f = Trajectory.all(built);
            flights.put(built, f);
        }
        return f;
    }

    /** The marks of one placed object (stage px, its section's origin at (ox, oy)). */
    public List<Mark> of(DocObject o, int ox, int oy) {
        List<Mark> out = new ArrayList<Mark>();
        int x = ox + o.x, y = oy + o.y;
        if (enemies && o.type() == Kind.ENEMY) {
            int l = x + o.param(2, 0), t = y + o.param(3, 0), r = l + o.param(4, 0), b = t + o.param(5, 0);
            int bl = Math.min(l, r), br = Math.max(l, r), bt = Math.min(t, b), bb = Math.max(t, b);
            out.add(new Mark(Mark.RECT, C_ENEMY, new int[] {bl, bt, br, bb}, o.kind == 38 ? "LEAP BOX" : "SEES SONIC", true));
            if (o.kind == 38) {
                // the leap: up 110 px and back
                int[] arc = new int[18];
                for (int i = 0; i <= 8; i++) {
                    double a = Math.PI * i / 8;
                    arc[i * 2] = x + (int) Math.round(Math.cos(a) * 6);
                    arc[i * 2 + 1] = y - (int) Math.round(Math.sin(a) * LEAP_HEIGHT);
                }
                out.add(new Mark(Mark.LINE, C_ENEMY_RANGE, arc, "LEAPS " + LEAP_HEIGHT, false));
            } else {
                int pl = bl + PATROL_INSET, pr = br - PATROL_INSET;
                if (pr < pl) pl = pr = (bl + br) / 2;
                out.add(new Mark(Mark.LINE, C_ENEMY_RANGE, new int[] {pl, y - 2, pr, y - 2}, "PATROL", false));
                int dir = o.param(0, 0) != 0 ? -1 : 1;
                out.add(new Mark(Mark.LINE, C_ENEMY_RANGE, new int[] {x, y - 14, x + dir * CHARGE_REACH, y - 14}, "CHARGE", true));
            }
        }
        if (platforms && o.kind == 12) {
            int travel = o.param(6, 0);
            if (travel != 0) {
                boolean vertical = o.param(3, 0) == 1;
                out.add(new Mark(Mark.LINE, C_PLATFORM, new int[] {x, y, vertical ? x : x + travel, vertical ? y + travel : y}, "TRAVELS " + Math.abs(travel), false));
                out.add(new Mark(Mark.DOT, C_PLATFORM, new int[] {vertical ? x : x + travel, vertical ? y + travel : y}, null, false));
            }
        }
        if (platforms && o.kind == 27) {
            int l = x + o.param(1, 0), t = y + o.param(2, 0);
            out.add(new Mark(Mark.RECT, C_CRUSHER, new int[] {l, t, l + o.param(3, 0), t + o.param(4, 0)}, "CRUSHER MOVES HERE", true));
        }
        int[] reg = o.region();
        if (reg != null && (o.kind == DocObject.SWITCH ? switches : regions)) {
            int col = o.isGoal() ? C_GOAL : o.kind == DocObject.SWITCH ? C_SWITCH : o.kind == 105 ? C_WATER : C_REGION;
            String label = o.kind == DocObject.SWITCH ? switchLabel(o.param(2, 0), o.param(3, 0), o.param(4, 0)) : Palettes.name(o);
            out.add(new Mark(Mark.RECT, col, new int[] {ox + reg[0], oy + reg[1], ox + reg[2], oy + reg[3]}, label, false));
        }
        return out;
    }

    /** "R>1 L>0": the layer a switch sets moving right and left (G: only on the ground). */
    public static String switchLabel(int right, int left, int grounded) {
        return "R>" + right + " L>" + left + (grounded != 0 ? " G" : "");
    }

    /** Every mark of the document, plus (with the built stage) the loop switches and the launcher flights. */
    public List<Mark> all(StageDoc doc, Stage built) {
        List<Mark> out = new ArrayList<Mark>();
        for (Section s : doc.sections) for (DocObject o : s.objects) out.addAll(of(o, s.px(), s.py()));
        if (built != null) {
            if (switches) {
                for (StageObject o : built.objects()) {
                    if (o.kind != Kind.LAYER_SWITCH) continue;
                    // the placed ones are drawn above; these are the loader's loop switches
                    if (placedSwitchAt(doc, o.x, o.y)) continue;
                    int w = o.param(0, 16), h = o.param(1, 64);
                    out.add(new Mark(Mark.RECT, C_LOOP_SWITCH, new int[] {o.x - w / 2, o.y - h, o.x + w / 2, o.y},
                            "LOOP " + switchLabel(o.param(2, 0), o.param(3, 0), o.param(4, 0)), true));
                }
            }
            if (arcs) for (Trajectory.Flight f : flights(built)) out.add(arc(f));
        }
        return out;
    }

    static boolean placedSwitchAt(StageDoc doc, int x, int y) {
        for (Section s : doc.sections) {
            for (DocObject o : s.objects) if (o.kind == DocObject.SWITCH && s.px() + o.x == x && s.py() + o.y == y) return true;
        }
        return false;
    }

    /** A flight as a line (every 2nd frame), red if it leaves the stage or falls out. */
    public static Mark arc(Trajectory.Flight f) {
        int n = f.points.size();
        int step = n > 90 ? 3 : 2;
        int count = 1 + (n + step - 1) / step;
        int[] pts = new int[count * 2 + 2];
        int k = 0;
        pts[k++] = f.fromX;
        pts[k++] = f.fromY - 12;
        for (int i = 0; i < n; i += step) {
            pts[k++] = f.points.get(i)[0];
            pts[k++] = f.points.get(i)[1] - 12;
        }
        int[] end = f.last();
        pts[k++] = end[0];
        pts[k++] = end[1] - 12;
        int[] trimmed = java.util.Arrays.copyOf(pts, k);
        boolean bad = f.end == Trajectory.End.OUT_OF_STAGE || f.end == Trajectory.End.FELL;
        return new Mark(Mark.LINE, bad ? C_ARC_BAD : C_ARC, trimmed, bad ? "OUT!" : null, true);
    }
}
