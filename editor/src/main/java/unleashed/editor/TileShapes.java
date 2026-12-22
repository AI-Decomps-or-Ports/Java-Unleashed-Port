package unleashed.editor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.LevelData;

/**
 * The ground each stage tile has in the original stages, so painting a tile also paints its
 * ground. In the original most walkable surfaces (slopes, thin floors, loops) are path lines, not
 * tiles; so for every tile id of a tileset this finds the pieces of ground path that cross it most
 * often in the original day stages of that tileset, and the collision code it carries most often.
 * Worked out at run time from the player's game files (nothing is stored); the same files always
 * give the same result.
 *
 * <p>A piece is {x0, y0, x1, y1, segFlags} in cell pixels (y on the path's "last empty row above
 * the surface", so -1 to tile - 1), turned so the solid side is on the right of travel (a floor runs
 * left to right), which lets pieces from different places join into one path.
 */
public final class TileShapes {
    private static final Map<String, TileShapes> CACHE = new HashMap<String, TileShapes>();

    public final GameVariant variant;
    public final int tileset;
    /** Cell size in pixels (16 or 20). */
    public final int tile;
    private final int[][][] pieces = new int[256][][];
    private final int[] uses = new int[256];
    private final int[] code = new int[256];
    private final int[] defaultShape = new int[256];

    private TileShapes(GameVariant variant, int tileset) {
        this.variant = variant;
        this.tileset = tileset;
        this.tile = variant.tile;
    }

    /** The day stages of a build that use a tileset (the ones the ground is learned from). */
    static int[] sources(GameVariant v, int tileset) {
        int n = 0;
        for (int l : v.dayStages()) if (v.tileset(l) == tileset) n++;
        int[] out = new int[n];
        n = 0;
        for (int l : v.dayStages()) if (v.tileset(l) == tileset) out[n++] = l;
        return out;
    }

    /** The stage's tileset of its own build. */
    public static TileShapes of(StageDoc doc) {
        return of(doc.variant, doc.tileset);
    }

    /** A tileset of the installed build. */
    public static TileShapes of(int tileset) {
        return of(GameVariant.current(), tileset);
    }

    public static synchronized TileShapes of(GameVariant v, int tileset) {
        String k = v.name() + tileset;
        TileShapes t = CACHE.get(k);
        if (t == null) {
            t = new TileShapes(v, tileset);
            try {
                t.learn();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            CACHE.put(k, t);
        }
        return t;
    }

    // segment flags (docs/ADVANCE.md)
    static final int SEG_CORKSCREW = 0x100, SEG_RAIL = 0x200, SEG_INVERTED = 0x8000;
    static final int PATH_SKIP = 0x4000 | 0x800 | 0x2000 | 0x1000;

    private void learn() throws IOException {
        @SuppressWarnings("unchecked")
        Map<String, Integer>[] votes = new Map[256];
        Map<String, int[][]> byKey = new HashMap<String, int[][]>();
        int[][] codeVotes = new int[256][4];
        for (int level : sources(variant, tileset)) {
            LevelData d = StageDoc.level(variant, level);
            int cols = d.widthTiles(), rows = d.heightTiles();
            @SuppressWarnings("unchecked")
            List<int[]>[] cells = new List[cols * rows];
            for (LevelData.Path p : d.paths) addPath(p, cells, cols, rows, tile);
            for (int ty = 0; ty < rows; ty++) {
                for (int tx = 0; tx < cols; tx++) {
                    int t = d.tile(1, tx, ty);
                    if (t == 255) continue;
                    codeVotes[t][d.collisionCode(tx, ty) & 3]++;
                    uses[t]++;
                    int f = d.tileFlag(1, tx, ty);
                    if ((f & 4) != 0) continue; // rotated: not learned
                    List<int[]> c = cells[tx + ty * cols];
                    int[][] canon = transform(c == null ? new int[0][] : c.toArray(new int[0][]), f & 3, tile);
                    String key = key(canon);
                    byKey.put(key, canon);
                    if (votes[t] == null) votes[t] = new HashMap<String, Integer>();
                    Integer n = votes[t].get(key);
                    votes[t].put(key, n == null ? 1 : n + 1);
                }
            }
        }
        for (int t = 0; t < 256; t++) {
            int c = 0;
            for (int k = 1; k < 4; k++) if (codeVotes[t][k] > codeVotes[t][c]) c = k;
            code[t] = c;
            if (votes[t] != null) {
                String best = null;
                int bestN = -1;
                for (Map.Entry<String, Integer> e : votes[t].entrySet()) {
                    if (e.getValue() > bestN || e.getValue() == bestN && e.getKey().compareTo(best) < 0) {
                        best = e.getKey();
                        bestN = e.getValue();
                    }
                }
                pieces[t] = byKey.get(best);
            }
            defaultShape[t] = uses[t] == 0 ? Shapes.EMPTY : c == 2 ? Shapes.DEADLY : c == 1 ? Shapes.SOLID
                    : pieces[t] != null && pieces[t].length > 0 ? Shapes.TILE : Shapes.EMPTY;
        }
    }

    /** Cuts the ground segments of a path into the cells they cross. */
    private static void addPath(LevelData.Path p, List<int[]>[] cells, int cols, int rows, int T) {
        if ((p.flags & PATH_SKIP) != 0) return;
        int n = p.segments();
        // handedness of the whole path, as the loader works it out per run (flat floors are solid below)
        double vote = 0;
        for (int s = 0; s < n; s++) {
            int f = p.segFlags[s];
            if ((f & SEG_RAIL) != 0 || (f & SEG_CORKSCREW) != 0 && (f & SEG_INVERTED) == 0) continue;
            int dx = p.xs[s + 1] - p.xs[s], dy = p.ys[s + 1] - p.ys[s];
            if (Math.abs(dx) >= Math.abs(dy) && dx != 0) vote += ((f & SEG_INVERTED) != 0 ? -1 : 1) * dx;
        }
        int hand = vote < 0 ? -1 : 1;
        for (int s = 0; s < n; s++) {
            int f = p.segFlags[s];
            if ((f & SEG_RAIL) != 0 || (f & SEG_CORKSCREW) != 0 && (f & SEG_INVERTED) == 0) continue;
            double x0 = p.xs[s], y0 = p.ys[s], x1 = p.xs[s + 1], y1 = p.ys[s + 1];
            if (hand < 0) {
                double tx = x0, ty = y0;
                x0 = x1; y0 = y1; x1 = tx; y1 = ty;
            }
            int c0 = (int) Math.floor(Math.min(x0, x1) / T) - 1, c1 = (int) Math.floor(Math.max(x0, x1) / T) + 1;
            int r0 = (int) Math.floor((Math.min(y0, y1) + 1) / T) - 1, r1 = (int) Math.floor((Math.max(y0, y1) + 1) / T) + 1;
            for (int cy = Math.max(0, r0); cy <= Math.min(rows - 1, r1); cy++) {
                for (int cx = Math.max(0, c0); cx <= Math.min(cols - 1, c1); cx++) {
                    double[] q = clip(x0, y0, x1, y1, cx * T, cy * T - 1, cx * T + T, cy * T + T - 1);
                    if (q == null || Math.hypot(q[2] - q[0], q[3] - q[1]) < 2) continue;
                    int i = cx + cy * cols;
                    if (cells[i] == null) cells[i] = new ArrayList<int[]>();
                    cells[i].add(new int[] {(int) Math.round(q[0]) - cx * T, (int) Math.round(q[1]) - cy * T,
                            (int) Math.round(q[2]) - cx * T, (int) Math.round(q[3]) - cy * T, f & 0xFF00});
                }
            }
        }
    }

    /** Liang-Barsky: the part of the segment inside the box, or null. */
    static double[] clip(double x0, double y0, double x1, double y1, double l, double t, double r, double b) {
        double dx = x1 - x0, dy = y1 - y0, u0 = 0, u1 = 1;
        double[] p = {-dx, dx, -dy, dy}, q = {x0 - l, r - x0, y0 - t, b - y0};
        for (int i = 0; i < 4; i++) {
            if (p[i] == 0) {
                if (q[i] < 0) return null;
            } else {
                double u = q[i] / p[i];
                if (p[i] < 0) u0 = Math.max(u0, u);
                else u1 = Math.min(u1, u);
            }
        }
        if (u0 > u1) return null;
        return new double[] {x0 + u0 * dx, y0 + u0 * dy, x0 + u1 * dx, y0 + u1 * dy};
    }

    /** Pieces mirrored for a cell's flips (bit 0 x, bit 1 y); each mirror turns them round to keep the solid side right of travel. */
    static int[][] transform(int[][] in, int flip, int tile) {
        int[][] out = new int[in.length][];
        for (int i = 0; i < in.length; i++) {
            int x0 = in[i][0], y0 = in[i][1], x1 = in[i][2], y1 = in[i][3], f = in[i][4];
            if ((flip & 1) != 0) {
                x0 = tile - x0;
                x1 = tile - x1;
            }
            if ((flip & 2) != 0) {
                y0 = tile - 2 - y0;
                y1 = tile - 2 - y1;
                f ^= SEG_INVERTED;
            }
            boolean reverse = ((flip & 1) != 0) != ((flip & 2) != 0);
            out[i] = reverse ? new int[] {x1, y1, x0, y0, f} : new int[] {x0, y0, x1, y1, f};
        }
        return out;
    }

    private static String key(int[][] ps) {
        List<String> parts = new ArrayList<String>();
        for (int[] p : ps) parts.add(p[0] + "," + p[1] + "," + p[2] + "," + p[3] + "," + p[4]);
        Collections.sort(parts);
        return parts.toString();
    }

    /** The shape a freshly painted tile gets (EMPTY, SOLID, DEADLY or TILE). */
    public int defaultShape(int tile) {
        return tile < 0 || tile > 255 ? Shapes.EMPTY : defaultShape[tile];
    }

    public int uses(int tile) {
        return tile < 0 || tile > 255 ? 0 : uses[tile];
    }

    /** The tile's ground pieces for a cell with these flips (bit 0 x, bit 1 y); empty if none. */
    public int[][] pieces(int tile, int flip) {
        if (tile < 0 || tile > 255 || pieces[tile] == null) return new int[0][];
        return transform(pieces[tile], flip & 3, this.tile);
    }
}
