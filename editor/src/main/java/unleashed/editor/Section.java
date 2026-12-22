package unleashed.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * One section of a stage description (docs/STAGE-FORMAT.md, "Section"): a grid of square cells ({@link #tile} px: 16 for the
 * 176x220 build's stages, 20 for the 240x320 build's)
 * (tile id, flip bits, collision shape) with its own objects, paths and layer switches, placed at
 * ({@link #ox}, {@link #oy}) tiles. Positions inside are section-relative, so a section moves and
 * copies as one piece. A section can import an original level: then it is saved as that import
 * plus the edits made to it ({@link #imported}), so the file holds no copy of the level.
 */
public final class Section {
    /** Unique in the file. */
    public String id;
    public String name;
    /** Position in the stage, in tiles (the format's "at"). */
    public int ox, oy;
    /** Size in tiles. */
    public final int cols, rows;
    /** Cell size in pixels (the stage's tile size: 16 or 20). */
    public final int tile;
    /** Stage-layer tile id per cell, -1 empty; row-major. */
    public final int[] tiles;
    /** Flip bits per cell (1 x, 2 y, 4 rotate). */
    public final int[] flips;
    /** Collision shape per cell, a {@link Shapes} code. */
    public final int[] coll;
    /** Objects (actor records) and extra layer switches ({@link DocObject#SWITCH}). */
    public final List<DocObject> objects = new ArrayList<DocObject>();
    /** The section's own paths (not the ones made from painted ground). */
    public final List<DocPath> paths = new ArrayList<DocPath>();
    /** The original level this section imports, or null. */
    public Imported imported;

    /** What an import gave, to save only the differences. */
    public static final class Imported {
        public final int level;
        final int[] tiles, flips, coll;
        final List<DocObject> objects;
        final List<DocPath> paths;

        Imported(int level, Section s) {
            this.level = level;
            tiles = s.tiles.clone();
            flips = s.flips.clone();
            coll = s.coll.clone();
            objects = new ArrayList<DocObject>();
            for (DocObject o : s.objects) objects.add(o.copy());
            paths = new ArrayList<DocPath>();
            for (DocPath p : s.paths) paths.add(p.copy());
        }
    }

    public Section(String id, String name, int cols, int rows, int tile) {
        this.id = id;
        this.tile = tile;
        this.name = name;
        this.cols = cols;
        this.rows = rows;
        tiles = new int[cols * rows];
        flips = new int[cols * rows];
        coll = new int[cols * rows];
        java.util.Arrays.fill(tiles, -1);
    }

    public boolean inside(int cx, int cy) {
        return cx >= 0 && cy >= 0 && cx < cols && cy < rows;
    }

    public int tile(int cx, int cy) {
        return inside(cx, cy) ? tiles[cx + cy * cols] : -1;
    }

    public int flip(int cx, int cy) {
        return inside(cx, cy) ? flips[cx + cy * cols] : 0;
    }

    public int coll(int cx, int cy) {
        return inside(cx, cy) ? coll[cx + cy * cols] : Shapes.EMPTY;
    }

    public int px() {
        return ox * tile;
    }

    public int py() {
        return oy * tile;
    }

    public int widthPx() {
        return cols * tile;
    }

    public int heightPx() {
        return rows * tile;
    }

    /** One more than the largest object id (ids only need to be unique inside a section). */
    public int nextObjectId() {
        int id = 1;
        for (DocObject o : objects) id = Math.max(id, o.id + 1);
        return id;
    }

    public int nextPathId() {
        int id = 1;
        for (DocPath p : paths) id = Math.max(id, p.id + 1);
        return Math.min(id, DocPath.GENERATED_ID - 1);
    }

    /** A deep copy (an imported section stays an import of the same level, with the same edits). */
    public Section copy(String newId, String newName) {
        Section s = new Section(newId, newName, cols, rows, tile);
        s.ox = ox;
        s.oy = oy;
        System.arraycopy(tiles, 0, s.tiles, 0, tiles.length);
        System.arraycopy(flips, 0, s.flips, 0, flips.length);
        System.arraycopy(coll, 0, s.coll, 0, coll.length);
        for (DocObject o : objects) s.objects.add(o.copy());
        for (DocPath p : paths) s.paths.add(p.copy());
        s.imported = imported;
        return s;
    }
}
