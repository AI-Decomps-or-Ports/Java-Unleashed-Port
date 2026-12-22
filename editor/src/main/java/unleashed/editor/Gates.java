package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * PRO view, LOOPS &amp; SWITCHES: layer switches drawn as gates (SonLVL's plane swappers) with the
 * direction they send Sonic, "A" being collision layer 0 and "B" layer 1. A gate's arrow points
 * the way that moves Sonic from A to B; tapping a placed gate swaps its direction. The gates the
 * loader makes for loops are shown too (read only: they follow the loop's line).
 */
public final class Gates {
    private Gates() {}

    public static final int C_GATE = 0xFF50FFA0, C_LOOP_GATE = 0xFF20C070, C_ARROW = 0xFFFFFFFF;

    /** The layer letter: A for 0, B for 1. */
    public static char letter(int layer) {
        return (layer & 1) == 0 ? 'A' : 'B';
    }

    /**
     * A gate's direction as the label shows it: "A>B" (moving right takes Sonic to B, left back to
     * A), "B<A" the other way, or "TO A" / "TO B" when both ways set the same layer. " G" is added
     * for a gate that only works on the ground.
     */
    public static String label(int right, int left, int grounded) {
        String g = grounded != 0 ? " G" : "";
        if ((right & 1) == (left & 1)) return "TO " + letter(right) + g;
        return (right & 1) == 1 ? "A>B" + g : "B<A" + g;
    }

    public static String label(DocObject o) {
        return label(o.param(2, 0), o.param(3, 0), o.param(4, 0));
    }

    /** +1 when moving right goes from A to B, -1 when moving left does, 0 when both ways set one layer. */
    public static int direction(int right, int left) {
        if ((right & 1) == (left & 1)) return 0;
        return (right & 1) == 1 ? 1 : -1;
    }

    /** Swaps a placed gate's direction (the layers set moving right and moving left), one undo step. */
    public static void swap(Editor ed, DocObject o) {
        if (o.kind != DocObject.SWITCH) return;
        int[] p = java.util.Arrays.copyOf(o.params, Math.max(5, o.params.length));
        if (o.params.length < 5) {
            p[0] = o.param(0, 16);
            p[1] = o.param(1, 80);
        }
        int r = p[2];
        p[2] = p[3];
        p[3] = r;
        if (p[2] == p[3]) p[2] = 1 - (p[3] & 1); // a one-way gate becomes a two-way one
        PartCycle.set(ed, o, p, 0, 0, "gate " + label(p[2], p[3], p[4]));
    }

    /** The gates as marks: the box, its label and an arrow along the A-to-B direction. */
    public static List<Overlays.Mark> marks(StageDoc doc, Stage built) {
        List<Overlays.Mark> out = new ArrayList<Overlays.Mark>();
        for (Section s : doc.sections) {
            for (DocObject o : s.objects) {
                if (o.kind != DocObject.SWITCH) continue;
                int[] r = o.region();
                gate(out, s.px() + r[0], s.py() + r[1], s.px() + r[2], s.py() + r[3], o.param(2, 0), o.param(3, 0), o.param(4, 0), C_GATE, "");
            }
        }
        if (built != null) {
            for (StageObject o : built.objects()) {
                if (o.kind != Kind.LAYER_SWITCH || Overlays.placedSwitchAt(doc, o.x, o.y)) continue;
                int w = o.param(0, 16), h = o.param(1, 64);
                gate(out, o.x - w / 2, o.y - h, o.x + w / 2, o.y, o.param(2, 0), o.param(3, 0), o.param(4, 0), C_LOOP_GATE, "LOOP ");
            }
        }
        return out;
    }

    static void gate(List<Overlays.Mark> out, int l, int t, int r, int b, int right, int left, int grounded, int col, String prefix) {
        out.add(new Overlays.Mark(Overlays.Mark.RECT, col, new int[] {l, t, r, b}, prefix + label(right, left, grounded), false));
        int dir = direction(right, left), my = (t + b) / 2, mx = (l + r) / 2;
        if (dir == 0) {
            out.add(new Overlays.Mark(Overlays.Mark.DOT, col, new int[] {mx, my}, null, false));
            return;
        }
        int half = Math.max(6, (r - l) / 2 + 6), tip = mx + dir * half, tail = mx - dir * half;
        out.add(new Overlays.Mark(Overlays.Mark.LINE, C_ARROW, new int[] {tail, my, tip, my}, null, false));
        out.add(new Overlays.Mark(Overlays.Mark.LINE, C_ARROW, new int[] {tip - dir * 5, my - 5, tip, my, tip - dir * 5, my + 5}, null, false));
    }
}
