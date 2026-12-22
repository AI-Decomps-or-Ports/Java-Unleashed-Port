package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Tap a placed part again to change it (the Mario Maker way), without the inspector: a spring or
 * boost ring turns to its next direction, an enemy or the start turns round, a platform goes
 * through its kinds of travel, an item box through its contents, a ring grows into a row. Each tap
 * is one undo step. The options are the palette's own variants of the same object, so every option
 * is one the original stages use and has its own art.
 */
public final class PartCycle {
    private PartCycle() {}

    /** Ring rows a tap goes through: copies 0 (one ring), 2, 4, 7 (rows of 1, 3, 5, 8). */
    static final int[] RING_COPIES = {0, 2, 4, 7};
    /** Spacing of a ring row made by tapping (the RING tool's default). */
    static final int RING_STEP = RingTool.SPACING;

    /** The variants a tap goes through for this object (same kind and type), in palette order; may be empty. */
    public static List<Palettes.ObjectEntry> options(DocObject o) {
        List<Palettes.ObjectEntry> out = new ArrayList<Palettes.ObjectEntry>();
        if (o.region() != null && o.kind != DocObject.SWITCH) return out;
        for (Palettes.ObjectEntry e : Palettes.objects()) {
            if (e.template.kind == o.kind && e.template.type() == o.type()) out.add(e);
        }
        return out;
    }

    /** What a tap does to this object, for the hint line ("TAP: NEXT DIRECTION"), or null if a tap changes nothing. */
    public static String hint(DocObject o) {
        switch (o.type()) {
            case RING: return "TAP: LONGER ROW";
            case ENEMY: case PLAYER_START: return "TAP: TURN ROUND";
            case LAYER_SWITCH: return "TAP: SWAP DIRECTION";
            default:
                if (options(o).size() > 1) {
                    switch (o.type()) {
                        case SPRING: case BOOST_RING: case DASH_PANEL: return "TAP: NEXT DIRECTION";
                        case ITEM_BOX: return "TAP: NEXT ITEM";
                        case PLATFORM: return "TAP: NEXT TRAVEL";
                        default: return "TAP: NEXT LOOK";
                    }
                }
                return o.canFlip() ? "TAP: MIRROR" : null;
        }
    }

    /**
     * Changes the object to its next option (one undo step). Returns the new name for the status
     * line, or null if nothing changed.
     */
    public static String next(Editor ed, DocObject o) {
        if (ed.sectionOf(o) == null) return null;
        Kind t = o.type();
        if (t == Kind.RING) {
            int c = o.param(3, 0), i = 0;
            while (i < RING_COPIES.length && RING_COPIES[i] != c) i++;
            int n = RING_COPIES[(i + 1) % RING_COPIES.length];
            int[] p = java.util.Arrays.copyOf(o.params, Math.max(o.params.length, 6));
            p[3] = n;
            if (n > 0 && p[4] == 0 && p[5] == 0) p[4] = RING_STEP;
            set(ed, o, p, 0, 0, "row of " + (n + 1));
            return Palettes.name(o);
        }
        if (t == Kind.ENEMY || t == Kind.PLAYER_START) {
            ed.history.begin("turn " + Palettes.name(o));
            ed.toggleFlip(o);
            ed.history.end();
            return Palettes.name(o);
        }
        if (t == Kind.LAYER_SWITCH) {
            Gates.swap(ed, o);
            return Gates.label(o);
        }
        List<Palettes.ObjectEntry> opts = options(o);
        if (opts.size() > 1) {
            int at = -1;
            String now = Palettes.name(o);
            for (int i = 0; i < opts.size(); i++) if (opts.get(i).name.equals(now)) at = i;
            Palettes.ObjectEntry n = opts.get((at + 1) % opts.size());
            DocObject tp = n.template;
            int dx = 0, dy = 0;
            if (at >= 0) {
                DocObject was = opts.get(at).template;
                dx = tp.x - was.x;
                dy = tp.y - was.y;
            }
            set(ed, o, tp.params.clone(), dx, dy, n.name);
            return n.name;
        }
        if (o.canFlip()) {
            ed.history.begin("mirror " + Palettes.name(o));
            ed.toggleFlip(o);
            ed.history.end();
            return Palettes.name(o);
        }
        return null;
    }

    /** New params (and a position change) as one undo step. */
    static void set(Editor ed, final DocObject o, final int[] params, final int dx, final int dy, String label) {
        final int[] old = o.params.clone();
        if (java.util.Arrays.equals(old, params) && dx == 0 && dy == 0) return;
        ed.history.apply("change to " + label, new History.Change() {
            @Override public void redo() { o.params = params.clone(); o.x += dx; o.y += dy; }
            @Override public void undo() { o.params = old.clone(); o.x -= dx; o.y -= dy; }
        });
    }
}
