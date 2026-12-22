package unleashed.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything the two editors do to a document, in one place, each change undoable
 * ({@link History}): painting tiles (with their ground), the background and collision shapes,
 * filling, placing and changing objects, selecting, copying, moving and deleting rectangles of
 * tiles, objects and paths, and adding, copying and removing sections. Coordinates are stage
 * pixels or stage tiles (the stage's tile size: 16 px, or 20 for the 240x320 build); the editor finds the section under them.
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
        StageDoc.use(doc.variant); // the readers use the stage's own build's files
        doc.normalize();
    }

    public StageDoc doc() {
        return doc;
    }

    /** Starts over with another document (undo history cleared). */
    public void open(StageDoc d) {
        StageDoc.use(d.variant);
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
        return brushShape >= 0 ? brushShape : TileShapes.of(doc).defaultShape(tile);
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
        Section s = doc.sectionAt(Math.floorDiv(x, doc.tile), Math.floorDiv(y - 1, doc.tile));
        if (s == null) s = doc.sectionAtColumn(Math.floorDiv(x, doc.tile));
        if (s == null) return null;
        DocObject o = e.at(x - s.px(), y - s.py());
        o.id = s.nextObjectId();
        history.begin("place " + e.name);
        try {
            if (o.isStart() || o.isGoal()) {
                // one start and one goal: placing another moves it
                for (Object[] so : o.isStart() ? doc.starts() : doc.goals()) removeObject((Section) so[0], (DocObject) so[1]);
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
        Section to = doc.sectionAt(Math.floorDiv(nx, doc.tile), Math.floorDiv(ny - 1, doc.tile));
        if (to == null) to = from;
        final int ddx = nx - (from.px() + o.x), ddy = ny - (from.py() + o.y);
        if (ddx == 0 && ddy == 0) return;
        final Section dest = to;
        final int shiftX = ddx + from.px() - dest.px(), shiftY = ddy + from.py() - dest.py();
        final int idFrom = o.id, idTo = dest == from ? o.id : dest.nextObjectId();
        history.begin("move " + Palettes.name(o));
        try {
            history.apply("move", new History.Change() {
                @Override public void redo() {
                    o.x += shiftX;
                    o.y += shiftY;
                    if (dest != from) { from.objects.remove(o); dest.objects.add(o); o.id = idTo; }
                }
                @Override public void undo() {
                    if (dest != from) { dest.objects.remove(o); from.objects.add(o); o.id = idFrom; }
                    o.x -= shiftX;
                    o.y -= shiftY;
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

    /** Flips an object (record p0: mirrors its sprite; for the start and enemies, which way it faces). */
    public void toggleFlip(final DocObject o) {
        if (o.canFlip()) setParam(o, 0, o.param(0, 0) != 0 ? 0 : 1);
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
        /** Cell size the clip was cut at (16 or 20 px); it only goes into a stage with the same one. */
        public int tile = 16;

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
        final int T = doc.tile;
        c.tile = T;
        int left = r[0] * T, top = r[1] * T, right = (r[2] + 1) * T, bottom = (r[3] + 1) * T;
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
                    k.x += s.px() - left;
                    k.y += s.py() - top;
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
                            if (!rest.isEmpty()) piece.id = s.nextPathId() + rest.size();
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

    /** Whether a clip or stamp fits this stage's grid (it was cut at the same tile size). */
    public boolean fits(Stamp st) {
        return st.clip.tile == doc.tile;
    }

    private void pasteClip(Clip c, int tx, int ty) {
        if (c.tile != doc.tile) throw new IllegalArgumentException("made for " + c.tile + " px tiles; this stage has " + doc.tile + " px tiles");
        for (int y = 0; y < c.rows; y++) {
            for (int x = 0; x < c.cols; x++) {
                int k = x + y * c.cols;
                if (c.tiles[k] == -2) continue;
                Section s = doc.sectionAt(tx + x, ty + y);
                if (s == null) continue;
                setCell(s, (tx + x - s.ox) + (ty + y - s.oy) * s.cols, c.tiles[k], c.flips[k], c.coll[k]);
            }
        }
        int left = tx * doc.tile, top = ty * doc.tile;
        for (DocObject k : c.objects) {
            int wx = left + k.x, wy = top + k.y;
            Section s = doc.sectionAt(Math.floorDiv(wx, doc.tile), Math.floorDiv(wy - 1, doc.tile));
            if (s == null) continue;
            DocObject o = k.copy();
            o.x += left - s.px();
            o.y += top - s.py();
            o.id = s.nextObjectId();
            if (o.isStart() || o.isGoal()) {
                for (Object[] so : o.isStart() ? doc.starts() : doc.goals()) removeObject((Section) so[0], (DocObject) so[1]);
            }
            addObject(s, o, s.objects.size());
        }
        for (DocPath k : c.paths) {
            int wx = left + k.xs[0], wy = top + k.ys[0];
            Section s = doc.sectionAt(Math.floorDiv(wx, doc.tile), Math.floorDiv(wy, doc.tile));
            if (s == null) s = doc.sectionAtColumn(Math.floorDiv(wx, doc.tile));
            if (s == null) continue;
            final DocPath p = k.copy();
            p.shift(left - s.px(), top - s.py());
            p.id = s.nextPathId();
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

    // =================================================================== many objects

    /** Objects picked one by one (Shift-click, or the phone's MULTI): align, distribute, move together. */
    public final List<DocObject> picked = new ArrayList<DocObject>();

    /** Adds an object to the picked ones, or takes it out again if it is in. */
    public void togglePicked(DocObject o) {
        if (o == null) return;
        if (!picked.remove(o)) picked.add(o);
        selectedObject = o;
    }

    /** The objects the many-object tools work on: the picked ones, else those in the rectangle, else the selected one. */
    public List<DocObject> selectedObjects() {
        List<DocObject> out = new ArrayList<DocObject>();
        for (DocObject o : picked) if (sectionOf(o) != null) out.add(o);
        if (!out.isEmpty()) return out;
        if (selection != null) {
            final int T = doc.tile;
            int left = selection[0] * T, top = selection[1] * T, right = (selection[2] + 1) * T, bottom = (selection[3] + 1) * T;
            for (Section s : doc.sections) {
                for (DocObject o : s.objects) {
                    int x = s.px() + o.x, y = s.py() + o.y;
                    if (x >= left && x < right && y > top && y <= bottom) out.add(o);
                }
            }
            if (!out.isEmpty()) return out;
        }
        if (selectedObject != null && sectionOf(selectedObject) != null) out.add(selectedObject);
        return out;
    }

    /** {x, y} of an object in stage pixels. */
    public int[] stagePos(DocObject o) {
        Section s = sectionOf(o);
        return s == null ? null : new int[] {s.px() + o.x, s.py() + o.y};
    }

    public enum Align { LEFT, CENTRE, RIGHT, TOP, MIDDLE, BOTTOM }

    /** Lines objects up by their base points (one undo step). Snap is not applied. */
    public void align(List<DocObject> objs, Align a) {
        if (objs.size() < 2) return;
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        boolean xAxis = a == Align.LEFT || a == Align.CENTRE || a == Align.RIGHT;
        for (DocObject o : objs) {
            int[] p = stagePos(o);
            int v = xAxis ? p[0] : p[1];
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        int target = a == Align.LEFT || a == Align.TOP ? min : a == Align.RIGHT || a == Align.BOTTOM ? max : (min + max) / 2;
        int keep = snap;
        snap = 1;
        history.begin("align");
        try {
            for (DocObject o : objs) {
                int[] p = stagePos(o);
                if (xAxis) move(o, target - p[0], 0);
                else move(o, 0, target - p[1]);
            }
        } finally {
            history.end();
            snap = keep;
        }
    }

    /** Spaces objects evenly between the first and the last (by x, or by y), one undo step. */
    public void distribute(List<DocObject> objs, boolean horizontal) {
        if (objs.size() < 3) return;
        List<DocObject> sorted = new ArrayList<DocObject>(objs);
        final boolean h = horizontal;
        java.util.Collections.sort(sorted, (a, b) -> Integer.compare(stagePos(a)[h ? 0 : 1], stagePos(b)[h ? 0 : 1]));
        int first = stagePos(sorted.get(0))[h ? 0 : 1], last = stagePos(sorted.get(sorted.size() - 1))[h ? 0 : 1];
        int keep = snap;
        snap = 1;
        history.begin("distribute");
        try {
            for (int i = 1; i < sorted.size() - 1; i++) {
                int want = first + Math.round((last - first) * i / (float) (sorted.size() - 1));
                int[] p = stagePos(sorted.get(i));
                if (h) move(sorted.get(i), want - p[0], 0);
                else move(sorted.get(i), 0, want - p[1]);
            }
        } finally {
            history.end();
            snap = keep;
        }
    }

    /** Moves several objects by (dx, dy) pixels together (one undo step). */
    public void moveAll(List<DocObject> objs, int dx, int dy) {
        history.begin("move objects");
        try {
            for (DocObject o : objs) move(o, dx, dy);
        } finally {
            history.end();
        }
    }

    /** Deletes several objects (one undo step). */
    public void deleteAll(List<DocObject> objs) {
        history.begin("delete objects");
        try {
            for (DocObject o : new ArrayList<DocObject>(objs)) {
                Section s = sectionOf(o);
                if (s != null) removeObject(s, o);
            }
        } finally {
            history.end();
        }
        picked.removeAll(objs);
        if (objs.contains(selectedObject)) selectedObject = null;
    }

    /**
     * Places a palette entry at every stage point of a list (a ring line, arc or circle), as one
     * undo step. Points outside every section are skipped. Returns how many were placed.
     */
    public int placeAll(Palettes.ObjectEntry e, List<int[]> points) {
        int n = 0;
        history.begin("place " + points.size() + " x " + e.name);
        try {
            for (int[] p : points) if (place(e, p[0], p[1]) != null) n++;
        } finally {
            history.end();
        }
        selectedObject = null;
        return n;
    }

    // =================================================================== paths (ground lines)

    /** A path hit: the section, the path, the vertex (or -1) and the segment (or -1) under a point. */
    public static final class PathHit {
        public final Section section;
        public final DocPath path;
        public final int vertex, segment;

        PathHit(Section section, DocPath path, int vertex, int segment) {
            this.section = section;
            this.path = path;
            this.vertex = vertex;
            this.segment = segment;
        }
    }

    /** The path vertex (preferred) or segment within {@code radius} px of stage pixel (x, y), or null. */
    public PathHit pathAt(int x, int y, int radius) {
        PathHit best = null;
        double bestD = radius + 0.5;
        for (int pass = 0; pass < 2; pass++) {
            for (Section s : doc.sections) {
                for (DocPath p : s.paths) {
                    for (int i = 0; i < p.points(); i++) {
                        double vx = s.px() + p.xs[i], vy = s.py() + p.ys[i];
                        if (pass == 0) {
                            double d = Math.hypot(x - vx, y - vy);
                            if (d < bestD) { bestD = d; best = new PathHit(s, p, i, -1); }
                        } else if (i + 1 < p.points()) {
                            double d = segDist(x, y, vx, vy, s.px() + p.xs[i + 1], s.py() + p.ys[i + 1]);
                            if (d < bestD) { bestD = d; best = new PathHit(s, p, -1, i); }
                        }
                    }
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    static double segDist(double px, double py, double x0, double y0, double x1, double y1) {
        double dx = x1 - x0, dy = y1 - y0, l2 = dx * dx + dy * dy;
        double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((px - x0) * dx + (py - y0) * dy) / l2));
        return Math.hypot(px - (x0 + t * dx), py - (y0 + t * dy));
    }

    /** Adds a path (stage pixels) to the section under its first point. Returns it (section-relative), or null. */
    public DocPath addPath(DocPath stagePath) {
        if (stagePath.points() < 2) return null;
        Section s = doc.sectionAt(Math.floorDiv(stagePath.xs[0], doc.tile), Math.floorDiv(stagePath.ys[0], doc.tile));
        if (s == null) s = doc.sectionAtColumn(Math.floorDiv(stagePath.xs[0], doc.tile));
        if (s == null) return null;
        final DocPath p = stagePath.copy();
        p.shift(-s.px(), -s.py());
        p.id = s.nextPathId();
        final Section sec = s;
        history.apply("add ground line", new History.Change() {
            @Override public void redo() { sec.paths.add(p); }
            @Override public void undo() { sec.paths.remove(p); }
        });
        return p;
    }

    public void removePath(final Section s, final DocPath p) {
        final int index = s.paths.indexOf(p);
        if (index < 0) return;
        history.apply("delete line", new History.Change() {
            @Override public void redo() { s.paths.remove(p); }
            @Override public void undo() { s.paths.add(Math.min(index, s.paths.size()), p); }
        });
    }

    private void setPathPoints(String label, final DocPath p, final int[] xs, final int[] ys, final int[] f) {
        final int[] ox = p.xs, oy = p.ys, of = p.segFlags;
        history.apply(label, new History.Change() {
            @Override public void redo() { p.xs = xs; p.ys = ys; p.segFlags = f; }
            @Override public void undo() { p.xs = ox; p.ys = oy; p.segFlags = of; }
        });
    }

    /** Moves vertex {@code i} of a path to stage pixel (x, y). */
    public void moveVertex(Section s, DocPath p, int i, int x, int y) {
        int nx = x - s.px(), ny = y - s.py();
        if (p.xs[i] == nx && p.ys[i] == ny) return;
        int[] xs = p.xs.clone(), ys = p.ys.clone();
        xs[i] = nx;
        ys[i] = ny;
        setPathPoints("move point", p, xs, ys, p.segFlags.clone());
    }

    /** Inserts a vertex at stage pixel (x, y) into segment {@code seg} (between points seg and seg + 1). Returns its index. */
    public int insertVertex(Section s, DocPath p, int seg, int x, int y) {
        int n = p.points();
        int[] xs = new int[n + 1], ys = new int[n + 1], f = new int[n];
        for (int i = 0, j = 0; i <= n; i++) {
            if (i == seg + 1) {
                xs[i] = x - s.px();
                ys[i] = y - s.py();
                continue;
            }
            xs[i] = p.xs[j];
            ys[i] = p.ys[j];
            j++;
        }
        for (int i = 0; i < n; i++) {
            // both halves of the split segment keep its flags
            f[i] = p.segFlags.length == 0 ? 0 : p.segFlags[Math.min(p.segFlags.length - 1, i <= seg ? i : i - 1)];
        }
        setPathPoints("add point", p, xs, ys, f);
        return seg + 1;
    }

    /** Deletes vertex {@code i}; a path left with one point is deleted. */
    public void deleteVertex(Section s, DocPath p, int i) {
        int n = p.points();
        if (n <= 2) {
            removePath(s, p);
            return;
        }
        int[] xs = new int[n - 1], ys = new int[n - 1], f = new int[n - 2];
        for (int k = 0, j = 0; k < n; k++) {
            if (k == i) continue;
            xs[j] = p.xs[k];
            ys[j] = p.ys[k];
            j++;
        }
        for (int k = 0, j = 0; k < n - 1; k++) {
            if (k == (i == n - 1 ? n - 2 : i)) continue; // the segment that starts at the point (the last one's: the one before it)
            if (j < f.length) f[j++] = p.segFlags[k];
        }
        setPathPoints("delete point", p, xs, ys, f);
    }

    // =================================================================== flip

    /** The shape a painted cell gets when mirrored left to right. */
    static int mirrorShape(int sh) {
        switch (sh) {
            case Shapes.SLOPE_UP: return Shapes.SLOPE_DOWN;
            case Shapes.SLOPE_DOWN: return Shapes.SLOPE_UP;
            case Shapes.SLOPE_UP_LOW: return Shapes.SLOPE_DOWN_LOW;
            case Shapes.SLOPE_DOWN_LOW: return Shapes.SLOPE_UP_LOW;
            case Shapes.SLOPE_UP_HIGH: return Shapes.SLOPE_DOWN_HIGH;
            case Shapes.SLOPE_DOWN_HIGH: return Shapes.SLOPE_UP_HIGH;
            default: return sh;
        }
    }

    /** An object mirrored inside a box {@code width} px wide (x from 0): position, facing, direction, boxes. */
    static void mirrorObject(DocObject o, int width) {
        o.x = width - o.x;
        int v = o.param(1, 0);
        switch (o.kind) {
            case 1: case 37: {
                if (o.params.length > 2) o.params[2] = -o.params[2];
                int[][] map = {{16, 20}, {17, 19}, {21, 23}, {24, 28}, {25, 27}, {29, 31}, {33, 35}, {37, 39}};
                boolean swapped = false;
                for (int[] m : map) {
                    if (v == m[0]) { o.params[1] = m[1]; swapped = true; }
                    else if (v == m[1]) { o.params[1] = m[0]; swapped = true; }
                }
                // dash panels (and symmetric pieces) face by their mirror flag
                if (!swapped && v >= 40 && v <= 47 && o.params.length > 0) o.params[0] = o.params[0] != 0 ? 0 : 1;
                break;
            }
            case 4: case 38: case 39:
                if (o.params.length > 4) o.params[2] = -(o.params[2] + o.params[4]);
                if (o.params.length > 0) o.params[0] = o.params[0] != 0 ? 0 : 1;
                break;
            case 27:
                if (o.params.length > 3) o.params[1] = -(o.params[1] + o.params[3]);
                break;
            case 12:
                if (o.param(3, 0) == 0 && o.params.length > 6) o.params[6] = -o.params[6];
                break;
            case 102: case 103: case 105: case 106:
                o.x -= o.param(0, 0);
                break;
            case DocObject.SWITCH:
                if (o.params.length > 3) { int r = o.params[2]; o.params[2] = o.params[3]; o.params[3] = r; }
                break;
            default:
                if (o.canFlip() && o.params.length > 0) o.params[0] = o.params[0] != 0 ? 0 : 1;
                else if (o.canFlip()) o.params = new int[] {1};
                break;
        }
    }

    /** A path mirrored inside a box {@code width} px wide: x mirrored and the points reversed (the solid side stays right of travel). */
    static void mirrorPath(DocPath p, int width) {
        int n = p.points();
        int[] xs = new int[n], ys = new int[n], f = new int[Math.max(0, n - 1)];
        for (int i = 0; i < n; i++) {
            xs[i] = width - p.xs[n - 1 - i];
            ys[i] = p.ys[n - 1 - i];
        }
        for (int k = 0; k < n - 1; k++) f[k] = k < p.segFlags.length ? p.segFlags[n - 2 - k] : 0;
        p.xs = xs;
        p.ys = ys;
        p.segFlags = f;
    }

    /** Mirrors a clip left to right. */
    static Clip mirror(Clip c) {
        Clip m = new Clip(c.cols, c.rows);
        m.tile = c.tile;
        for (int y = 0; y < c.rows; y++) {
            for (int x = 0; x < c.cols; x++) {
                int k = x + y * c.cols, j = (c.cols - 1 - x) + y * c.cols;
                m.tiles[j] = c.tiles[k];
                m.flips[j] = c.tiles[k] >= 0 ? c.flips[k] ^ 1 : c.flips[k];
                m.coll[j] = mirrorShape(c.coll[k]);
            }
        }
        int w = c.cols * c.tile;
        for (DocObject o : c.objects) {
            DocObject k = o.copy();
            mirrorObject(k, w);
            m.objects.add(k);
        }
        for (DocPath p : c.paths) {
            DocPath k = p.copy();
            mirrorPath(k, w);
            m.paths.add(k);
        }
        return m;
    }

    /** Mirrors the selection left to right in place: tiles, ground, objects and lines (one undo step). */
    public boolean flipSelection() {
        if (selection == null) return false;
        Clip keep = clip;
        history.begin("flip");
        try {
            Clip c = cut(true);
            pasteClip(mirror(c), selection[0], selection[1]);
        } finally {
            history.end();
        }
        clip = keep;
        return true;
    }

    // =================================================================== stamps

    /** The selection as a named stamp (ids, positions and params only). */
    public Stamp stampFromSelection(String name) {
        if (selection == null) return null;
        return new Stamp(name, cut(false), false);
    }

    /** Pastes a stamp with its top-left at stage tile (tx, ty) (one undo step) and selects it. */
    public void pasteStamp(Stamp st, int tx, int ty) {
        history.begin("stamp " + st.name);
        try {
            pasteClip(st.clip, tx, ty);
        } finally {
            history.end();
        }
        select(tx, ty, tx + st.clip.cols - 1, ty + st.clip.rows - 1);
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

    /**
     * Makes a section longer or shorter: {@code left} / {@code right} tiles more (or fewer, if
     * negative) on each side. A new section is rebuilt with its contents kept in place (things
     * cut off go); the sections beside it move to make room or close up. A section that imports
     * an original level keeps the import's size (format v2 has no crop): growing it adds a RUNWAY
     * section on that side instead, and shrinking is refused. Returns what happened, for the status line.
     */
    public String extendSection(Section s, int left, int right) {
        final StageDoc d = doc;
        int index = d.sections.indexOf(s);
        if (index < 0 || left == 0 && right == 0) return "NOTHING TO DO";
        if (s.imported != null) {
            if (left < 0 || right < 0) return "AN IMPORTED ORIGINAL KEEPS ITS SIZE: SELECT AND DELETE PARTS OF IT INSTEAD";
            history.begin("extend section");
            try {
                if (right > 0) addSection(index, true, Sections.Mode.RUNWAY, right);
                if (left > 0) addSection(d.sections.indexOf(s), false, Sections.Mode.RUNWAY, left);
            } finally {
                history.end();
            }
            return "ADDED A RUNWAY (THE ORIGINAL KEEPS ITS SIZE)";
        }
        final int cols = s.cols + left + right;
        if (cols < 4) return "TOO SHORT";
        final Section n = new Section(s.id, s.name, cols, s.rows, s.tile);
        n.ox = s.ox - left;
        n.oy = s.oy;
        for (int y = 0; y < s.rows; y++) {
            for (int x = 0; x < s.cols; x++) {
                int nx = x + left;
                if (nx < 0 || nx >= cols) continue;
                int i = x + y * s.cols, j = nx + y * cols;
                n.tiles[j] = s.tiles[i];
                n.flips[j] = s.flips[i];
                n.coll[j] = s.coll[i];
            }
        }
        int dx = left * s.tile, w = cols * s.tile;
        for (DocObject o : s.objects) {
            DocObject k = o.copy();
            k.x += dx;
            if (k.x >= 0 && k.x <= w) n.objects.add(k);
        }
        for (DocPath p : s.paths) {
            DocPath k = p.copy();
            k.shift(dx, 0);
            boolean inside = false;
            for (int i = 0; i < k.points(); i++) inside |= k.xs[i] >= 0 && k.xs[i] <= w;
            if (inside) n.paths.add(k);
        }
        final Object[][] before = origins(d);
        final Section old = s;
        final int oldLeft = s.ox, oldRight = s.ox + s.cols;
        history.apply("extend section", new History.Change() {
            @Override public void redo() {
                int i = d.sections.indexOf(old);
                for (Section o : d.sections) {
                    if (o == old) continue;
                    if (o.ox >= oldRight) o.ox += right;
                    else if (o.ox + o.cols <= oldLeft) o.ox -= left;
                }
                d.sections.set(i, n);
                d.normalize();
            }
            @Override public void undo() {
                d.sections.set(d.sections.indexOf(n), old);
                restore(d, before);
            }
        });
        if (selectedObject != null && sectionOf(selectedObject) == null) selectedObject = null;
        return "SECTION IS NOW " + cols + " TILES (" + cols * s.tile + " PX)";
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
