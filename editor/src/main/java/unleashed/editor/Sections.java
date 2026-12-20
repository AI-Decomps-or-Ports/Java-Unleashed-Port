package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Joining sections: a new section goes right before or after a neighbour, the sections beyond
 * move over to make room, and it is lined up so its floor meets the neighbour's floor at the
 * seam (in whole tiles; the rest of the difference, under 16 px, is reported).
 */
public final class Sections {
    private Sections() {}

    public enum Mode {
        /** Empty, with the neighbour's floor carried on: its edge column from the floor down, repeated. */
        RUNWAY,
        /** Empty, as tall as the neighbour. */
        BLANK,
        /** A copy of the neighbour (without its start and goal), floors lined up. */
        COPY
    }

    /** A planned new section; {@link #apply} puts it in (and can run again after an undo). */
    public static final class Plan {
        public final Section section;
        final Section neighbour;
        final boolean after;
        /** Floor heights that didn't line up exactly (px), or 0. */
        public int mismatch;

        Plan(Section section, Section neighbour, boolean after) {
            this.section = section;
            this.neighbour = neighbour;
            this.after = after;
        }

        void apply(StageDoc d) {
            int seam = after ? neighbour.ox + neighbour.cols : neighbour.ox;
            for (Section s : d.sections) if (s.ox >= seam) s.ox += section.cols;
            // after: right of the neighbour; before: in the neighbour's old place (it moved right)
            section.ox = seam;
            int at = d.sections.indexOf(neighbour) + (after ? 1 : 0);
            d.sections.add(at, section);
            d.normalize();
        }
    }

    /** Plans a new section next to section {@code index}. {@code cols} is the new width (RUNWAY, BLANK). */
    public static Plan plan(StageDoc doc, int index, boolean after, Mode mode, int cols) {
        Section nb = doc.sections.get(index);
        int n = doc.sections.size() + 1;
        Section s;
        int nbFloor = floorY(doc, nb, after);
        if (mode == Mode.COPY) {
            s = nb.copy("SECTION " + n);
            int id = doc.nextId();
            List<DocObject> keep = new ArrayList<DocObject>();
            for (DocObject o : s.objects) {
                if (o.kind == Kind.PLAYER_START || o.kind == Kind.GOAL) continue;
                if (o.id >= 0) o.id = id++;
                keep.add(o);
            }
            s.objects.clear();
            s.objects.addAll(keep);
            for (DocPath p : s.paths) p.id = id++;
            int own = floorY(doc, s, !after);
            Plan p = new Plan(s, nb, after);
            if (nbFloor >= 0 && own >= 0) {
                int diff = nbFloor - own;
                int tiles = Math.round(diff / 16f);
                s.oy = nb.oy + tiles;
                p.mismatch = diff - tiles * 16;
            } else {
                s.oy = nb.oy;
            }
            return p;
        }
        s = new Section("SECTION " + n, Math.max(1, cols), nb.rows);
        s.oy = nb.oy;
        if (mode == Mode.RUNWAY && nbFloor >= 0) {
            int edge = after ? nb.cols - 1 : 0;
            int fromRow = nbFloor / 16;
            TileShapes shapes = TileShapes.of(doc.tileset);
            for (int y = fromRow; y < nb.rows; y++) {
                int t = nb.tile(edge, y), f = nb.flip(edge, y), c = nb.coll(edge, y);
                if (c == Shapes.EMPTY && t >= 0) c = shapes.defaultShape(t);
                for (int x = 0; x < s.cols; x++) {
                    int i = x + y * s.cols;
                    s.tiles[i] = t;
                    s.flips[i] = f;
                    s.coll[i] = c;
                }
            }
        }
        return new Plan(s, nb, after);
    }

    /**
     * The floor at a section's right ({@code rightEdge}) or left edge: section-relative y of the
     * top ground pixel (with 32 px free above) the player would run on there, or -1. With several
     * floors: the one nearest the stage's start or goal if one of them is in this section,
     * otherwise the lowest that isn't a deadly floor.
     */
    public static int floorY(StageDoc doc, Section s, boolean rightEdge) {
        StageDoc one = new StageDoc();
        one.name = "probe";
        one.sourceLevel = doc.sourceLevel;
        one.tileset = doc.tileset;
        one.bgCols = 1;
        one.bgRows = 1;
        one.bgTiles = new int[] {-1};
        one.bgFlips = new int[] {0};
        Section c = s.copy(s.name);
        c.ox = 0;
        c.oy = 0;
        one.sections.add(c);
        Stage st = DocBuilder.build(one);
        CollisionMap map = st.collision();
        int x = rightEdge ? s.widthPx() - 4 : 4;
        List<Integer> floors = new ArrayList<Integer>();
        for (int y = 33; y < s.heightPx(); y++) {
            if (map.solid(x, y, 0) == CollisionMap.EMPTY || map.solid(x, y - 1, 0) != CollisionMap.EMPTY) continue;
            boolean free = true;
            for (int k = 2; k <= 32 && free; k++) free = map.solid(x, y - k, 0) == CollisionMap.EMPTY;
            if (free && s.coll(x / 16, y / 16) != Shapes.DEADLY) floors.add(y);
        }
        if (floors.isEmpty()) return -1;
        int target = -1;
        for (DocObject o : s.objects) {
            if ((o.kind == Kind.GOAL || o.kind == Kind.PLAYER_START) && Math.abs(o.x - x) < 480) target = o.y;
        }
        if (target >= 0) {
            int best = floors.get(0);
            for (int f : floors) if (Math.abs(f - target) < Math.abs(best - target)) best = f;
            return best;
        }
        return floors.get(floors.size() - 1);
    }
}
