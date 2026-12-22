package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.LevelData;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject;

/**
 * Starter stages for NEW, so nobody begins from nothing: a BLANK RUNWAY (start, goal, flat ground
 * and one checkpoint in a zone's tiles) and a SHORT COURSE (the runway with a hill, a loop and a
 * spring gap from the zone's original stages). Built at run time from the player's own game files:
 * the floor is the original's own floor column at its start carried along (as a RUNWAY section
 * does), the loop and the hill are cut from the original like the built-in stamps; every table stays
 * well under the game's limits. Nothing of it is stored in this repository.
 */
public final class Starters {
    private Starters() {}

    public enum Kind {
        BLANK_RUNWAY("BLANK RUNWAY", "START, GOAL, FLAT GROUND AND ONE CHECKPOINT"),
        SHORT_COURSE("SHORT COURSE", "THE RUNWAY WITH A SLOPE, A LOOP AND A SPRING GAP");

        public final String title;
        public final String help;

        Kind(String title, String help) {
            this.title = title;
            this.help = help;
        }
    }

    /** Widths in tiles. */
    static final int RUNWAY_COLS = 128, COURSE_COLS = 300;
    /** Free rows above the floor (a 176x220 screen is about 14 rows of 16 px). */
    static final int ROWS_ABOVE = 13;
    /** Ground rows under the floor's top. */
    static final int ROWS_BELOW = 5;

    /** A starter in the zone of port level {@code javaLevel} (its tiles, background and music; played as that level). */
    public static StageDoc make(Kind kind, int javaLevel) {
        GameVariant v = JavaStages.variant(javaLevel);
        int level = JavaStages.buildLevel(javaLevel);
        StageDoc.use(v);
        StageDoc orig = StageDoc.fromOriginal(v, level);
        Section src = orig.sections.get(0);
        Floor floor = floor(orig, src);
        boolean course = kind == Kind.SHORT_COURSE;
        // the course's stamps, cut from the zone's originals, decide how tall it must be
        Stamp loop = null, hill = null;
        if (course) {
            // a loop from the zone's originals; one that comes out higher or lower than it went in moves
            // the floor after it to that height (whole rows), the one that changes least
            int best = Integer.MAX_VALUE;
            for (Stamp st : Stamps.builtIns(v, orig.tileset)) {
                if (!st.name.startsWith("LOOP") || st.clip.paths.size() != 1) continue;
                DocPath lp = st.clip.paths.get(0);
                // run in and out on flat ground (some originals' loops are entered up a wall from below)
                if (lp.points() < 4 || !Stamps.level(lp, 0) || !Stamps.level(lp, lp.points() - 2)) continue;
                int diff = Math.abs(lp.ys[0] - lp.ys[lp.points() - 1]);
                if (diff < best) {
                    best = diff;
                    loop = st;
                }
            }
            for (int l : TileShapes.sources(v, orig.tileset)) {
                Section s = StageDoc.importSection(v, "src", "src", l);
                for (DocPath p : s.paths) {
                    hill = Stamps.hill(s, p, "SLOPE");
                    if (hill != null) break;
                }
                if (hill != null) break;
            }
        }
        int T = orig.tile, cols = course ? COURSE_COLS : RUNWAY_COLS;
        int step = 0; // rows the floor moves after the loop (negative: up)
        if (loop != null) {
            DocPath lp = loop.clip.paths.get(0);
            step = Math.round((lp.ys[lp.points() - 1] - lp.ys[0]) / (float) T);
        }
        int above = ROWS_ABOVE + Math.max(0, -step);
        for (Stamp st : new Stamp[] {loop, hill}) {
            if (st != null) above = Math.max(above, rise(st, floor.top) + 2);
        }
        int rows = above + Math.max(0, step) + Math.min(ROWS_BELOW, floor.cells.length);
        StageDoc doc = StageDoc.blank(v, level, cols, rows);
        doc.name = course ? "Short course" : "Runway";
        doc.javaLevel = javaLevel;
        LevelData d = StageDoc.level(v, level);
        doc.rawEntries = d.rawEntries; // header bytes, entry 6, the (unused: no triggers) level tasks
        Section s = doc.sections.get(0);
        s.name = course ? "COURSE" : "RUNWAY";
        fill(s, floor, 0, cols, above);
        final int floorPx = above * T + floor.top, floor2 = floorPx + step * T; // the ground's top pixel row, before and after the loop
        int stepX = Integer.MAX_VALUE;
        Editor ed = course ? new Editor(doc) : null;
        if (course) {
            if (hill != null) paste(ed, s, hill, 24, above, floorPx, floorPx, T);
            else bump(s, floor, 30, above);
            if (loop != null) {
                int end = paste(ed, s, loop, 70, above, floorPx, floor2, T);
                int c0 = Math.min(cols, end / T); // from the column the line ends in: the new floor meets its end
                if (step != 0) {
                    for (int x = c0; x < cols; x++) {
                        for (int y = Math.min(above, above + step); y < rows; y++) {
                            int i = x + y * cols;
                            s.tiles[i] = -1;
                            s.flips[i] = 0;
                            s.coll[i] = Shapes.EMPTY;
                        }
                    }
                    fill(s, floor, c0, cols, above + step);
                }
                stepX = c0 * T;
            }
        }
        final int sx = stepX;
        java.util.function.IntUnaryOperator floorAt = x -> x >= sx ? floor2 : floorPx;
        place(s, find(e -> e.template.isStart()), 4 * T, floorPx);
        place(s, find(e -> e.template.kind == 26), cols / 2 * T, floorAt.applyAsInt(cols / 2 * T));
        int gx = (cols - 14) * T, ex = (cols - 10) * T;
        place(s, find(e -> e.template.isGoal()), gx, floorAt.applyAsInt(gx)); // a region: placed by its bottom centre
        place(s, find(e -> e.template.kind == 7 && e.template.type() == unleashed.advance.stage.StageObject.Kind.DECORATION), ex, floorAt.applyAsInt(ex));
        Palettes.ObjectEntry ring = find(e -> e.template.type() == unleashed.advance.stage.StageObject.Kind.RING && e.template.copies() == 0);
        for (int at : course ? new int[] {12, 52, 132, 196, 236} : new int[] {14, 40, 84, 104}) {
            for (int k = 0; k < 5; k++) place(s, ring, at * T + k * 24, floorAt.applyAsInt(at * T) - 24);
        }
        if (course) {
            springGap(doc, s, 160, floorAt.applyAsInt(160 * T), T);
            ed.history.clear();
        }
        doc.normalize();
        return doc;
    }

    /** The original's floor at its start: the cells from the floor's top row down, and where in that row the ground's top is. */
    static final class Floor {
        /** {tile, flip, shape} per row, from the top row down. */
        int[][] cells;
        /** Ground's top pixel inside the top row (0 for a solid cell). */
        int top;
    }

    static Floor floor(StageDoc doc, Section s) {
        int T = s.tile;
        TileShapes shapes = TileShapes.of(doc);
        int sx = 4 * T, sy = s.heightPx() / 2;
        for (Object[] so : doc.starts()) {
            DocObject o = (DocObject) so[1];
            sx = o.x;
            sy = o.y;
            break;
        }
        // the columns just ahead of the start; the most common floor among them (a flat stretch)
        List<int[]> tops = new ArrayList<int[]>(); // {col, row}
        for (int cx = Math.floorDiv(sx, T); cx < Math.min(s.cols, Math.floorDiv(sx, T) + 12); cx++) {
            for (int r = Math.max(0, Math.floorDiv(sy - 2, T)); r < Math.min(s.rows, Math.floorDiv(sy, T) + 4); r++) {
                int t = s.tile(cx, r);
                int sh = s.coll(cx, r) != Shapes.EMPTY ? s.coll(cx, r) : t >= 0 ? shapes.defaultShape(t) : Shapes.EMPTY;
                if (t >= 0 && sh != Shapes.EMPTY && sh != Shapes.DEADLY) {
                    tops.add(new int[] {cx, r});
                    break;
                }
            }
        }
        int[] best = null;
        int bestCount = 0;
        for (int[] a : tops) {
            int n = 0;
            for (int[] b : tops) if (b[1] == a[1] && s.tile(b[0], b[1]) == s.tile(a[0], a[1])) n++;
            if (n > bestCount) {
                best = a;
                bestCount = n;
            }
        }
        Floor f = new Floor();
        if (best == null) {
            // no floor found: a plain solid floor of the most used solid tile
            int tile = -1;
            for (Palettes.TileEntry e : Palettes.tiles(doc.tileset, 1)) {
                if (e.shape == Shapes.SOLID) {
                    tile = e.tile;
                    break;
                }
            }
            f.cells = new int[ROWS_BELOW][];
            for (int i = 0; i < ROWS_BELOW; i++) f.cells[i] = new int[] {tile, 0, Shapes.SOLID};
            return f;
        }
        int cx = best[0], r0 = best[1];
        List<int[]> cells = new ArrayList<int[]>();
        for (int r = r0; r < s.rows && cells.size() < ROWS_BELOW; r++) {
            int t = s.tile(cx, r), fl = s.flip(cx, r), c = s.coll(cx, r);
            if (c == Shapes.EMPTY && t >= 0) c = shapes.defaultShape(t);
            if (cells.isEmpty() && c == Shapes.TILE) {
                // a tile whose ground is a line: the line's top in the cell is the floor's top
                int top = T;
                for (int[] p : shapes.pieces(t, fl)) top = Math.min(top, Math.min(p[1], p[3]) + 1);
                f.top = top >= T ? 0 : Math.max(0, top);
            }
            if (t < 0 && c == Shapes.EMPTY) c = Shapes.SOLID; // a hole under the floor: keep it solid ground
            cells.add(new int[] {t, fl, c});
        }
        while (cells.size() < 2) cells.add(new int[] {cells.isEmpty() ? -1 : cells.get(0)[0], 0, Shapes.SOLID});
        f.cells = cells.toArray(new int[0][]);
        return f;
    }

    /**
     * The slope when the zone's originals have no hill to cut: a low bump of the editor's own painted
     * slope shapes (22.5 degrees up, a flat top one row up, and down), in the floor's top tile.
     */
    static void bump(Section s, Floor floor, int col, int floorRow) {
        int y = floorRow - 1;
        if (y < 0 || col + 8 > s.cols) return;
        int[] top = floor.cells[0];
        int[] shapes = {Shapes.SLOPE_UP_LOW, Shapes.SLOPE_UP_HIGH, Shapes.SOLID, Shapes.SOLID, Shapes.SOLID, Shapes.SOLID,
                Shapes.SLOPE_DOWN_HIGH, Shapes.SLOPE_DOWN_LOW};
        for (int k = 0; k < shapes.length; k++) {
            int i = col + k + y * s.cols;
            s.tiles[i] = top[0];
            s.flips[i] = top[1];
            s.coll[i] = shapes[k];
        }
    }

    /** Fills columns c0 .. c1 - 1 with the floor's cells from row {@code top} down (its last drawn row repeats to the bottom). */
    static void fill(Section s, Floor floor, int c0, int c1, int top) {
        int lastDrawn = floor.cells.length - 1;
        while (lastDrawn > 0 && floor.cells[lastDrawn][0] < 0) lastDrawn--;
        for (int y = Math.max(0, top); y < s.rows; y++) {
            int k = y - top;
            int[] c = floor.cells[k < floor.cells.length ? k : lastDrawn];
            for (int x = c0; x < c1; x++) {
                int i = x + y * s.cols;
                s.tiles[i] = c[0];
                s.flips[i] = c[1];
                s.coll[i] = c[2];
            }
        }
    }

    /** How many rows of a stamp stand above its way in (its line's first point) when that meets the floor. */
    static int rise(Stamp st, int floorTop) {
        int T = st.clip.tile;
        DocPath p = st.clip.paths.get(0);
        int entry = p.ys[0] + 1; // the line's y is the last empty row above the ground
        return (entry - floorTop + T / 2) / T + 1;
    }

    /** The first palette entry that matches, or null. */
    static Palettes.ObjectEntry find(java.util.function.Predicate<Palettes.ObjectEntry> p) {
        for (Palettes.ObjectEntry e : Palettes.objects()) if (p.test(e)) return e;
        return null;
    }

    /** Places a palette entry in the section (feet / top-left at x, y). */
    static DocObject place(Section s, Palettes.ObjectEntry e, int x, int y) {
        if (e == null) return null;
        DocObject o = e.at(x, y);
        o.id = s.nextObjectId();
        s.objects.add(o);
        return o;
    }

    /**
     * Pastes a cut (loop, slope) at column {@code col} with its way in on the floor: the tiles a whole
     * number of rows up, the line moved the last few px so it meets the floor exactly (its flat way out
     * on {@code exitFloorPx}), and the runway's ground kept where the cut has no line (before and after
     * it). Returns the line's right end (px).
     */
    static int paste(Editor ed, Section s, Stamp st, int col, int above, int floorPx, int exitFloorPx, int T) {
        DocPath line = st.clip.paths.get(0);
        int entry = line.ys[0] + 1;
        int ty = Math.max(0, Math.round((floorPx - entry) / (float) T));
        int before = s.paths.size();
        // the floor's cells under the cut, to put back outside the line
        int[][] keep = new int[st.clip.cols * (s.rows - above)][];
        for (int x = 0; x < st.clip.cols; x++) {
            for (int y = above; y < s.rows; y++) {
                int i = col + x + y * s.cols;
                keep[x + (y - above) * st.clip.cols] = new int[] {s.tiles[i], s.flips[i], s.coll[i]};
            }
        }
        ed.pasteStamp(st, col, ty);
        ed.clearSelection();
        int dy = floorPx - 1 - (ty * T + line.ys[0]);
        int lineL = Integer.MAX_VALUE, lineR = Integer.MIN_VALUE;
        for (int i = before; i < s.paths.size(); i++) {
            DocPath p = s.paths.get(i);
            p.shift(0, dy);
            // a way out a little lower or higher than the way in (some original loops): its flat end meets the floor
            int last = p.points() - 1, endY = p.ys[last];
            for (int k = last; k > 0 && p.ys[k] == endY; k--) p.ys[k] = exitFloorPx - 1;
            for (int x : p.xs) {
                lineL = Math.min(lineL, x);
                lineR = Math.max(lineR, x);
            }
        }
        for (int x = 0; x < st.clip.cols; x++) {
            int px = (col + x) * T;
            if (px >= lineL && px + T <= lineR) {
                // the line carries Sonic here; under its lowest point the floor's own cells fill the holes
                int low = Integer.MIN_VALUE;
                for (int i = before; i < s.paths.size(); i++) {
                    DocPath p = s.paths.get(i);
                    for (int k = 0; k + 1 < p.points(); k++) {
                        if (Math.max(p.xs[k], p.xs[k + 1]) < px || Math.min(p.xs[k], p.xs[k + 1]) > px + T) continue;
                        low = Math.max(low, Math.max(p.ys[k], p.ys[k + 1]));
                    }
                }
                for (int y = above; y < s.rows; y++) {
                    int i = col + x + y * s.cols;
                    if (y * T > low && s.tiles[i] < 0 && s.coll[i] == Shapes.EMPTY) {
                        int[] c = keep[x + (y - above) * st.clip.cols];
                        s.tiles[i] = c[0];
                        s.flips[i] = c[1];
                        s.coll[i] = c[2];
                    }
                }
                continue;
            }
            for (int y = above; y < s.rows; y++) {
                int i = col + x + y * s.cols;
                int[] c = keep[x + (y - above) * st.clip.cols];
                s.tiles[i] = c[0];
                s.flips[i] = c[1];
                s.coll[i] = c[2];
            }
        }
        return lineR;
    }

    /**
     * A ground spring that throws Sonic up and right, and a pit after it as wide as the spring's arc
     * clears (2 to 8 tiles; 2, which a running jump crosses, if the arc can't be worked out).
     */
    static void springGap(StageDoc doc, Section s, int col, int floorPx, int T) {
        Palettes.ObjectEntry spring = find(e -> e.name.startsWith("SPRING UP-RIGHT") && e.name.contains("(GROUND)"));
        if (spring == null) spring = find(e -> e.name.startsWith("SPRING UP-RIGHT"));
        int gap = 2;
        DocObject placed = place(s, spring, col * T, floorPx);
        if (placed != null) {
            try {
                Stage stage = DocBuilder.build(doc);
                StageObject o = null;
                for (StageObject so : stage.objects()) {
                    if (so.kind == StageObject.Kind.SPRING && Math.abs(so.x - (s.px() + placed.x)) <= 2 && Math.abs(so.y - (s.py() + placed.y)) <= 2) o = so;
                }
                if (o != null) {
                    Trajectory.Flight f = Trajectory.of(stage, o, unleashed.advance.physics.Tuning.unleashed());
                    if (f.end == Trajectory.End.LANDED) {
                        int land = f.last()[0] - s.px();
                        gap = Math.max(2, Math.min(8, (land - 32) / T - (col + 2)));
                    }
                }
            } catch (RuntimeException e) {
                gap = 2;
            }
        }
        int floorRow = Math.floorDiv(floorPx, T);
        for (int x = col + 2; x < col + 2 + gap && x < s.cols; x++) {
            for (int y = Math.max(0, floorRow); y < s.rows; y++) {
                int i = x + y * s.cols;
                s.tiles[i] = -1;
                s.flips[i] = 0;
                s.coll[i] = Shapes.EMPTY;
            }
        }
    }
}
