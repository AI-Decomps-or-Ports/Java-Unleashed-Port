package unleashed.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * One piece of a stage: a grid of 16 px cells (stage tile id, flips, collision shape) with its own
 * objects and paths, placed at ({@link #ox}, {@link #oy}) tiles in the stage. Positions of objects
 * and paths are pixels relative to the section's top-left corner, so a section moves and copies
 * as one piece. Sections are joined edge to edge (StageDoc's add-section operations).
 */
public final class Section {
    public String name;
    /** Position in the stage, in tiles. */
    public int ox, oy;
    /** Size in tiles. */
    public final int cols, rows;
    /** Stage-layer tile id per cell, -1 empty; row-major. */
    public final int[] tiles;
    /** Flip bits per cell (1 x, 2 y, 4 rotate, as the original's flags). */
    public final int[] flips;
    /** Collision shape per cell, a {@link Shapes} code. */
    public final int[] coll;
    public final List<DocObject> objects = new ArrayList<DocObject>();
    public final List<DocPath> paths = new ArrayList<DocPath>();

    public Section(String name, int cols, int rows) {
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

    /** Left / top edge of the section in stage pixels. */
    public int px() {
        return ox * 16;
    }

    public int py() {
        return oy * 16;
    }

    public int widthPx() {
        return cols * 16;
    }

    public int heightPx() {
        return rows * 16;
    }

    /** A deep copy (objects and paths too). */
    public Section copy(String newName) {
        Section s = new Section(newName, cols, rows);
        s.ox = ox;
        s.oy = oy;
        System.arraycopy(tiles, 0, s.tiles, 0, tiles.length);
        System.arraycopy(flips, 0, s.flips, 0, flips.length);
        System.arraycopy(coll, 0, s.coll, 0, coll.length);
        for (DocObject o : objects) s.objects.add(o.copy());
        for (DocPath p : paths) s.paths.add(p.copy());
        return s;
    }
}
