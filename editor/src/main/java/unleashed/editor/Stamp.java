package unleashed.editor;

/**
 * A stamp: a named piece of stage (tile ids, collision shapes, objects and ground lines, relative
 * to its top-left) to drop in again and again. The built-in ones are cut at run time from the
 * original stages ({@link Stamps#builtIns}); the player's own are saved as ids, positions and
 * params only ({@link Stamps#write}).
 */
public final class Stamp {
    public final String name;
    final Editor.Clip clip;
    public final boolean builtIn;

    Stamp(String name, Editor.Clip clip, boolean builtIn) {
        this.name = name;
        this.clip = clip;
        this.builtIn = builtIn;
    }

    /** The cell size it was made at (16 or 20 px): it only drops into a stage with the same one. */
    public int tile() {
        return clip.tile;
    }

    public int cols() {
        return clip.cols;
    }

    public int rows() {
        return clip.rows;
    }

    public int objectCount() {
        return clip.objects.size();
    }

    public int pathCount() {
        return clip.paths.size();
    }

    /** Whether it changes tiles (else only objects and lines are dropped in). */
    public boolean hasTiles() {
        for (int t : clip.tiles) if (t != -2) return true;
        return false;
    }

    /** The objects, relative to the top-left (copies). */
    public java.util.List<DocObject> objects() {
        java.util.List<DocObject> out = new java.util.ArrayList<DocObject>();
        for (DocObject o : clip.objects) out.add(o.copy());
        return out;
    }

    public java.util.List<DocPath> paths() {
        java.util.List<DocPath> out = new java.util.ArrayList<DocPath>();
        for (DocPath p : clip.paths) out.add(p.copy());
        return out;
    }

    /** Tile cell (x, y): {tile or -1 empty or -2 left alone, flips, shape}. */
    public int[] cell(int x, int y) {
        int k = x + y * clip.cols;
        return new int[] {clip.tiles[k], clip.flips[k], clip.coll[k]};
    }
}
