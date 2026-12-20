package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Everything the two editors do to a document, in one place, each change undoable
 * ({@link History}): painting tiles (with their ground), the background and collision shapes,
 * filling, placing and changing objects, selecting, copying, moving and deleting rectangles of
 * tiles, objects and paths, and adding, copying and removing sections. Coordinates are stage
 * pixels or stage tiles (16 px); the editor finds the section under them.
 */
public final class Editor {
    /** What the brush paints. */
    public enum Layer { STAGE, BACKGROUND, COLLISION }

    public final History history = new History();
    private StageDoc doc;

    // ---- brush
    public Layer layer = Layer.STAGE;
    /** Stage or background tile id to paint. */
    public int brushTile = -1;
    public int brushFlip;
    /** Shape painted with a stage tile: -1 = the tile's own (the palette's), else a Shapes code. */
    public int brushShape = -1;
    /** Shape painted on the COLLISION layer. */
    public int collisionShape = Shapes.SOLID;
    /** Objects snap to this grid when placed or moved (SA2 entities sit on an 8 px grid). */
    public int snap = 8;

    // ---- selection: a rectangle of stage tiles (inclusive), and/or one object
    private int[] selection;
    public DocObject selectedObject;

    private Clip clip;

    public Editor(StageDoc doc) {
        this.doc = doc;
        doc.normalize();
    }

    public StageDoc doc() {
        return doc;
    }

    /** Starts over with another document (undo history cleared). */
    public void open(StageDoc d) {
        doc = d;
        d.normalize();
        history.clear();
        selection = null;
        selectedObject = null;
    }

    public int version() {
        return history.version();
    }

    // =================================================================== cells

    private void setCell(final Section s, final int i, final int tile, final int flip, final int shape) {
        final int ot = s.tiles[i], of = s.flips[i], oc = s.coll[i];
        if (ot == tile && of == flip && oc == shape) return;
        history.apply("paint", new History.Change() {
            @Override public void redo() { s.tiles[i] = tile; s.flips[i] = flip; s.coll[i] = shape; }
            @Override public void undo() { s.tiles[i] = ot; s.flips[i] = of; s.coll[i] = oc; }
        });
    }

    private void setBg(final int i, final int tile, final int flip) {
        final int ot = doc.bgTiles[i], of = doc.bgFlips[i];
        if (ot == tile && of == flip) return;
        final StageDoc d = doc;
        history.apply("paint background", new History.Change() {
            @Override public void redo() { d.bgTiles[i] = tile; d.bgFlips[i] = flip; }
            @Override public void undo() { d.bgTiles[i] = ot; d.bgFlips[i] = of; }
        });
    }

    /** The shape a painted stage tile brings. */
    public int shapeFor(int tile) {
        if (tile < 0) return Shapes.EMPTY;
        return brushShape >= 0 ? brushShape : TileShapes.of(doc.tileset).defaultShape(tile);
    }

    /** Paints the brush at stage tile (tx, ty). Returns false if no section is there. */
    public boolean paint(int tx, int ty) {
        if (layer == Layer.BACKGROUND) {
            if (doc.bgCols == 0 || doc.bgRows == 0) return false;
            int i = Math.floorMod(tx, doc.bgCols) + Math.floorMod(ty, doc.bgRows) * doc.bgCols;
            setBg(i, brushTile, brushTile < 0 ? 0 : brushFlip);
            return true;
        }
        Section s = doc.sectionAt(tx, ty);
        if (s == null) return false;
        int i = (tx - s.ox) + (ty - s.oy) * s.cols;
        if (layer == Layer.COLLISION) {
            setCell(s, i, s.tiles[i], s.flips[i], collisionShape);
        } else {
            setCell(s, i, brushTile, brushTile < 0 ? 0 : brushFlip, shapeFor(brushTile));
        }
        return true;
    }

    /** Clears stage tile (tx, ty) on the current layer (its tile and ground, or the background tile, or only the ground). */
    public boolean erase(int tx, int ty) {
        if (layer == Layer.BACKGROUND) {
            if (doc.bgCols == 0 || doc.bgRows == 0) return false;
            setBg(Math.floorMod(tx, doc.bgCols) + Math.floorMod(ty, doc.bgRows) * doc.bgCols, -1, 0);
            return true;
        }
        Section s = doc.sectionAt(tx, ty);
        if (s == null) return false;
        int i = (tx - s.ox) + (ty - s.oy) * s.cols;
        if (layer == Layer.COLLISION) setCell(s, i, s.tiles[i], s.flips[i], Shapes.EMPTY);
        else setCell(s, i, -1, 0, Shapes.EMPTY);
        return true;
    }

    /** Most cells one fill may change. */
    public static final int FILL_LIMIT = 20000;

    /**
     * Fills the cells joined to (tx, ty) that look the same (same tile on the stage and background
     * layers, same shape on the collision layer) with the brush, inside its section. Returns how many changed.
     */
    public int fill(int tx, int ty) {
        Section s = layer == Layer.BACKGROUND ? null : doc.sectionAt(tx, ty);
        int cols, rows, x0, y0;
        if (layer == Layer.BACKGROUND) {
            if (doc.bgCols == 0) return 0;
            cols = doc.bgCols;
            rows = doc.bgRows;
            x0 = Math.floorMod(tx, cols);
            y0 = Math.floorMod(ty, rows);
        } else {
            if (s == null) return 0;
            cols = s.cols;
            rows = s.rows;
            x0 = tx - s.ox;
            y0 = ty - s.oy;
        }
        int target = key(s, x0 + y0 * cols);
        boolean[] seen = new boolean[cols * rows];
        java.util.ArrayDeque<Integer> q = new java.util.ArrayDeque<Integer>();
        q.add(x0 + y0 * cols);
        seen[x0 + y0 * cols] = true;
        int n = 0;
        history.begin("fill");
        try {
            while (!q.isEmpty() && n < FILL_LIMIT) {
                int i = q.poll();
                int x = i % cols, y = i / cols;
                if (layer == Layer.BACKGROUND) setBg(i, brushTile, brushTile < 0 ? 0 : brushFlip);
                else if (layer == Layer.COLLISION) setCell(s, i, s.tiles[i], s.flips[i], collisionShape);
                else setCell(s, i, brushTile, brushTile < 0 ? 0 : brushFlip, shapeFor(brushTile));
                n++;
                int[][] nb = {{x - 1, y}, {x + 1, y}, {x, y - 1}, {x, y + 1}};
                for (int[] p : nb) {
                    if (p[0] < 0 || p[1] < 0 || p[0] >= cols || p[1] >= rows) continue;
                    int j = p[0] + p[1] * cols;
                    if (!seen[j] && key(s, j) == target) {
                        seen[j] = true;
                        q.add(j);
                    }
                }
            }
        } finally {
            history.end();
        }
        return n;
    }

    private int key(Section s, int i) {
        if (layer == Layer.BACKGROUND) return doc.bgTiles[i] * 8 + doc.bgFlips[i];
        if (layer == Layer.COLLISION) return s.coll[i];
        return s.tiles[i] * 8 + s.flips[i];
    }

    /** Picks the brush from stage tile (tx, ty): its tile and flips (or its shape on the collision layer). */
    public void pick(int tx, int ty) {
        if (layer == Layer.BACKGROUND) {
            if (doc.bgCols == 0) return;
            int i = Math.floorMod(tx, doc.bgCols) + Math.floorMod(ty, doc.bgRows) * doc.bgCols;
            brushTile = doc.bgTiles[i];
            brushFlip = doc.bgFlips[i];
            return;
        }
        Section s = doc.sectionAt(tx, ty);
        if (s == null) return;
        int i = (tx - s.ox) + (ty - s.oy) * s.cols;
        if (layer == Layer.COLLISION) {
            collisionShape = s.coll[i];
        } else {
            brushTile = s.tiles[i];
            brushFlip = s.flips[i] & 3;
        }
    }

    // =================================================================== objects

    /** The section an object is in, or null. */
    public Section sectionOf(DocObject o) {
        for (Section s : doc.sections) if (s.objects.contains(o)) return s;
        return null;
    }

    private int snap(int v) {
        return snap > 1 ? Math.round(v / (float) snap) * snap : v;
    }

    /** Places a copy of a palette entry with its base at stage pixel (x, y). Returns it, or null outside every section. */
    public DocObject place(Palettes.ObjectEntry e, int x, int y) {
        x = snap(x);
        y = snap(y);
        Section s = doc.sectionAt(Math.floorDiv(x, 16), Math.floorDiv(y - 1, 16));
        if (s == null) s = doc.sectionAtColumn(Math.floorDiv(x, 16));
        if (s == null) return null;
        DocObject o = e.at(x - s.px(), y - s.py());
        if (o.kind == Kind.CHECKPOINT || o.id >= 0) o.id = doc.nextId();
        history.begin("place " + e.name);
        try {
            if (o.kind == Kind.PLAYER_START || o.kind == Kind.GOAL) {
                // one start and one goal: placing another moves it
                for (Object[] so : doc.all(o.kind)) removeObject((Section) so[0], (DocObject) so[1]);
            }
            addObject(s, o, s.objects.size());
        } finally {
            history.end();
        }
        selectedObject = o;
        return o;
    }

    private void addObject(final Section s, final DocObject o, final int index) {
        history.apply("add object", new History.Change() {
            @Override public void redo() { s.objects.add(Math.min(index, s.objects.size()), o); }
            @Override public void undo() { s.objects.remove(o); }
        });
    }

    private void removeObject(final Section s, final DocObject o) {
        final int index = s.objects.indexOf(o);
        if (index < 0) return;
        history.apply("remove object", new History.Change() {
            @Override public void redo() { s.objects.remove(o); }
            @Override public void undo() { s.objects.add(Math.min(index, s.objects.size()), o); }
        });
    }

    public void delete(DocObject o) {
        Section s = sectionOf(o);
        if (s == null) return;
        history.begin("delete " + Palettes.name(o));
        removeObject(s, o);
        history.end();
        if (selectedObject == o) selectedObject = null;
    }

    /**
     * Moves an object by (dx, dy) pixels (snapped); it changes section if it lands in another.
     */
    public void move(final DocObject o, int dx, int dy) {
        final Section from = sectionOf(o);
        if (from == null || dx == 0 && dy == 0) return;
        int nx = snap(from.px() + o.x + dx), ny = snap(from.py() + o.y + dy);
        Section to = doc.sectionAt(Math.floorDiv(nx, 16), Math.floorDiv(ny - 1, 16));
        if (to == null) to = from;
        final int ddx = nx - (from.px() + o.x), ddy = ny - (from.py() + o.y);
        if (ddx == 0 && ddy == 0) return;
        final Section dest = to;
        final int shiftX = ddx + from.px() - dest.px(), shiftY = ddy + from.py() - dest.py();
        history.begin("move " + Palettes.name(o));
        try {
            history.apply("move", new History.Change() {
                @Override public void redo() {
                    o.shift(shiftX, shiftY);
                    if (dest != from) { from.objects.remove(o); dest.objects.add(o); }
                }
                @Override public void undo() {
                    if (dest != from) { dest.objects.remove(o); from.objects.add(o); }
                    o.shift(-shiftX, -shiftY);
                }
            });
        } finally {
            history.end();
        }
    }

    /** Sets param {@code i} of an object (the array grows if needed). */
    public void setParam(final DocObject o, final int i, final int value) {
        final int[] old = o.params.clone();
        final int[] now = java.util.Arrays.copyOf(old, Math.max(old.length, i + 1));
        now[i] = value;
        if (java.util.Arrays.equals(old, now)) return;
        history.apply("set " + Palettes.name(o), new History.Change() {
            @Override public void redo() { o.params = now.clone(); }
            @Override public void undo() { o.params = old.clone(); }
        });
    }

    /** Flips an object (mirrors its sprite; for the start, its facing). */
    public void toggleFlip(final DocObject o) {
        if (o.kind == Kind.PLAYER_START) {
            setParam(o, 0, o.param(0, 0) != 0 ? 0 : 1);
            return;
        }
        history.apply("flip " + Palettes.name(o), new History.Change() {
            @Override public void redo() { o.flip = !o.flip; }
            @Override public void undo() { o.flip = !o.flip; }
        });
    }

    /** The topmost object whose box holds stage pixel (x, y), or null. */
    public DocObject objectAt(int x, int y) {
        DocObject best = null;
        int bestArea = Integer.MAX_VALUE;
        for (Section s : doc.sections) {
            for (DocObject o : s.objects) {
                int[] b = Art.bounds(o);
                int ox = s.px() + o.x, oy = s.py() + o.y;
                if (x >= ox + b[0] - 2 && x <= ox + b[2] + 2 && y >= oy + b[1] - 2 && y <= oy + b[3] + 2) {
                    int area = (b[2] - b[0] + 1) * (b[3] - b[1] + 1);
                    if (area < bestArea) {
                        best = o;
                        bestArea = area;
                    }
                }
            }
        }
        return best;
    }

    // =================================================================== selection and clipboard

    /** Selects the tiles from (tx0, ty0) to (tx1, ty1), in any order, with the objects and path pieces inside. */
    public void select(int tx0, int ty0, int tx1, int ty1) {
        selection = new int[] {Math.min(tx0, tx1), Math.min(ty0, ty1), Math.max(tx0, tx1), Math.max(ty0, ty1)};
    }

    public void clearSelection() {
        selection = null;
    }

    /** {left, top, right, bottom} tiles (inclusive), or null. */
    public int[] selection() {
        return selection == null ? null : selection.clone();
    }

    /** What copy keeps: cells, objects and path pieces, relative to the rectangle's top-left. */
    public static final class Clip {
        public final int cols, rows;
        public final int[] tiles, flips, coll;
        /** -2 where no section was (pasting leaves those cells alone). */
        final List<DocObject> objects = new ArrayList<DocObject>();
        final List<DocPath> paths = new ArrayList<DocPath>();

        Clip(int cols, int rows) {
            this.cols = cols;
            this.rows = rows;
            tiles = new int[cols * rows];
            flips = new int[cols * rows];
            coll = new int[cols * rows];
        }

        public int objectCount() {
            return objects.size();
        }

        public int pathCount() {
            return paths.size();
        }
    }

    public Clip clipboard() {
        return clip;
    }

    /** Copies the selection. Returns false without one. */
    public boolean copy() {
        if (selection == null) return false;
        clip = cut(false);
        return true;
    }

    /** Copies the selection and clears it (one undo step). */
    public boolean cutSelection() {
        if (selection == null) return false;
        history.begin("cut");
        try {
            clip = cut(true);
        } finally {
            history.end();
        }
        return true;
    }

    /** Clears the selection's cells, objects and path pieces (one undo step). */
    public boolean deleteSelection() {
        if (selection == null) return false;
        history.begin("delete");
        try {
            cut(true);
        } finally {
            history.end();
        }
        return true;
    }

    private Clip cut(boolean remove) {
        int[] r = selection;
        Clip c = new Clip(r[2] - r[0] + 1, r[3] - r[1] + 1);
        int left = r[0] * 16, top = r[1] * 16, right = (r[2] + 1) * 16, bottom = (r[3] + 1) * 16;
        for (int y = 0; y < c.rows; y++) {
            for (int x = 0; x < c.cols; x++) {
                int k = x + y * c.cols;
                Section s = doc.sectionAt(r[0] + x, r[1] + y);
                if (s == null) {
                    c.tiles[k] = -2;
                    continue;
                }
                int i = (r[0] + x - s.ox) + (r[1] + y - s.oy) * s.cols;
                c.tiles[k] = s.tiles[i];
                c.flips[k] = s.flips[i];
                c.coll[k] = s.coll[i];
                if (remove) setCell(s, i, -1, 0, Shapes.EMPTY);
            }
        }
        for (Section s : doc.sections) {
            for (DocObject o : new ArrayList<DocObject>(s.objects)) {
                int ox = s.px() + o.x, oy = s.py() + o.y;
                if (ox >= left && ox < right && oy > top && oy <= bottom) {
                    DocObject k = o.copy();
                    k.shift(s.px() - left, s.py() - top);
                    c.objects.add(k);
                    if (remove) removeObject(s, o);
                }
            }
            for (final DocPath p : new ArrayList<DocPath>(s.paths)) {
                boolean[] in = new boolean[p.points()];
                boolean any = false, all = true;
                for (int v = 0; v < p.points(); v++) {
                    int px = s.px() + p.xs[v], py = s.py() + p.ys[v];
                    in[v] = px >= left && px < right && py >= top && py < bottom;
                }
                // runs of segments with both ends inside
                List<int[]> insideRuns = new ArrayList<int[]>(), outsideRuns = new ArrayList<int[]>();
                int v = 0;
                while (v < p.points() - 1) {
                    boolean segIn = in[v] && in[v + 1];
                    int e = v;
                    while (e < p.points() - 1 && (in[e] && in[e + 1]) == segIn) e++;
                    (segIn ? insideRuns : outsideRuns).add(new int[] {v, e});
                    if (segIn) any = true; else all = false;
                    v = e;
                }
                for (int[] run : insideRuns) {
                    DocPath piece = p.sub(run[0], run[1]);
                    piece.shift(s.px() - left, s.py() - top);
                    c.paths.add(piece);
                }
                if (remove && any) {
                    final Section sec = s;
                    final int index = s.paths.indexOf(p);
                    final List<DocPath> rest = new ArrayList<DocPath>();
                    if (!all) {
                        for (int[] run : outsideRuns) {
                            DocPath piece = p.sub(run[0], run[1]);
                            if (!rest.isEmpty()) piece.id = doc.nextId() + rest.size();
                            rest.add(piece);
                        }
                    }
                    history.apply("cut path", new History.Change() {
                        @Override public void redo() { sec.paths.remove(p); sec.paths.addAll(Math.min(index, sec.paths.size()), rest); }
                        @Override public void undo() { sec.paths.removeAll(rest); sec.paths.add(Math.min(index, sec.paths.size()), p); }
                    });
                }
            }
        }
        if (remove) selectedObject = null;
        return c;
    }

    /**
     * Pastes the clipboard with its top-left at stage tile (tx, ty): cells where a section is,
     * objects and path pieces into the section under their position (new ids). Selects the pasted
     * rectangle. Returns false without a clipboard.
     */
    public boolean paste(int tx, int ty) {
        if (clip == null) return false;
        history.begin("paste");
        try {
            pasteClip(clip, tx, ty);
        } finally {
            history.end();
        }
        select(tx, ty, tx + clip.cols - 1, ty + clip.rows - 1);
        return true;
    }

    private void pasteClip(Clip c, int tx, int ty) {
        for (int y = 0; y < c.rows; y++) {
            for (int x = 0; x < c.cols; x++) {
                int k = x + y * c.cols;
                if (c.tiles[k] == -2) continue;
                Section s = doc.sectionAt(tx + x, ty + y);
                if (s == null) continue;
                setCell(s, (tx + x - s.ox) + (ty + y - s.oy) * s.cols, c.tiles[k], c.flips[k], c.coll[k]);
            }
        }
        int left = tx * 16, top = ty * 16;
        int id = doc.nextId();
        for (DocObject k : c.objects) {
            int wx = left + k.x, wy = top + k.y;
            Section s = doc.sectionAt(Math.floorDiv(wx, 16), Math.floorDiv(wy - 1, 16));
            if (s == null) continue;
            DocObject o = k.copy();
            o.shift(left - s.px(), top - s.py());
            if (o.id >= 0) o.id = id++;
            if (o.kind == Kind.PLAYER_START || o.kind == Kind.GOAL) {
                for (Object[] so : doc.all(o.kind)) removeObject((Section) so[0], (DocObject) so[1]);
            }
            addObject(s, o, s.objects.size());
        }
        for (DocPath k : c.paths) {
            int wx = left + k.xs[0], wy = top + k.ys[0];
            Section s = doc.sectionAt(Math.floorDiv(wx, 16), Math.floorDiv(wy, 16));
            if (s == null) s = doc.sectionAtColumn(Math.floorDiv(wx, 16));
            if (s == null) continue;
            final DocPath p = k.copy();
            p.shift(left - s.px(), top - s.py());
            p.id = id++;
            final Section sec = s;
            history.apply("paste path", new History.Change() {
                @Override public void redo() { sec.paths.add(p); }
                @Override public void undo() { sec.paths.remove(p); }
            });
        }
    }

    /** Moves the selection's contents by (dx, dy) tiles (cut and paste in one step). */
    public boolean moveSelection(int dx, int dy) {
        if (selection == null || dx == 0 && dy == 0) return false;
        Clip keep = clip;
        history.begin("move tiles");
        try {
            Clip c = cut(true);
            pasteClip(c, selection[0] + dx, selection[1] + dy);
        } finally {
            history.end();
        }
        clip = keep;
        select(selection[0] + dx, selection[1] + dy, selection[2] + dx, selection[3] + dy);
        return true;
    }

    // =================================================================== sections

    /** Adds a section (Sections.Mode) before or after section {@code index}, joined to its edge. */
    public Section addSection(int index, boolean after, Sections.Mode mode, int cols) {
        final Sections.Plan plan = Sections.plan(doc, index, after, mode, cols);
        final StageDoc d = doc;
        final Object[][] before = origins(d);
        history.begin("add section");
        try {
            history.apply("add section", new History.Change() {
                @Override public void redo() { plan.apply(d); }
                @Override public void undo() { d.sections.remove(plan.section); restore(d, before); }
            });
        } finally {
            history.end();
        }
        return plan.section;
    }

    /** Removes a section and closes the gap (the sections after it move left). */
    public void removeSection(final Section s) {
        final StageDoc d = doc;
        final int index = d.sections.indexOf(s);
        if (index < 0 || d.sections.size() == 1) return;
        final Object[][] before = origins(d);
        history.apply("remove section", new History.Change() {
            @Override public void redo() {
                d.sections.remove(s);
                for (Section o : d.sections) if (o.ox >= s.ox + s.cols) o.ox -= s.cols;
                d.normalize();
            }
            @Override public void undo() { d.sections.add(index, s); restore(d, before); }
        });
        if (selectedObject != null && s.objects.contains(selectedObject)) selectedObject = null;
    }

    /** Moves a section up or down by {@code dy} tiles (to line its floor up with a neighbour). */
    public void nudgeSection(final Section s, final int dy) {
        final StageDoc d = doc;
        final Object[][] before = origins(d);
        history.apply("move section", new History.Change() {
            @Override public void redo() { s.oy += dy; d.normalize(); }
            @Override public void undo() { restore(d, before); }
        });
    }

    public void renameSection(final Section s, final String name) {
        final String old = s.name;
        history.apply("rename section", new History.Change() {
            @Override public void redo() { s.name = name; }
            @Override public void undo() { s.name = old; }
        });
    }

    static Object[][] origins(StageDoc d) {
        Object[][] o = new Object[d.sections.size()][];
        for (int i = 0; i < o.length; i++) {
            Section s = d.sections.get(i);
            o[i] = new Object[] {s, s.ox, s.oy};
        }
        return o;
    }

    static void restore(StageDoc d, Object[][] o) {
        for (Object[] e : o) {
            Section s = (Section) e[0];
            s.ox = (Integer) e[1];
            s.oy = (Integer) e[2];
        }
    }
}
