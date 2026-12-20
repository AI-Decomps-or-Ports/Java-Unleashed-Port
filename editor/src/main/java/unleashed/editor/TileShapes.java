package unleashed.editor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.Map;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.LevelData;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageLoader;

/**
 * The ground each stage tile has in the original stages, so painting a tile also paints its
 * ground: for every tile id of a tileset, the 16 x 16 collision pixels (both layers) found under
 * it most often in the original day stages of that tileset (tile codes and path bands alike), and
 * the original tile code it carries most often. Worked out at run time from the player's game
 * files (nothing is stored); the same files always give the same shapes.
 */
public final class TileShapes {
    /** Day stages per tileset (Chun-Nan, Apotos, Spagonia). */
    static final int[][] SOURCES = {{0}, {2, 3}, {5}};
    private static final Map<Integer, TileShapes> CACHE = new HashMap<Integer, TileShapes>();
    private static final Charset LATIN1 = Charset.forName("ISO-8859-1");

    public final int tileset;
    /** Per tile id: 512 values (layer 0 rows, then layer 1 rows), or null if the tile is never used. */
    private final byte[][] masks = new byte[256][];
    /** Per tile id: how often it is used in the stage layer, and with which original code most. */
    private final int[] uses = new int[256];
    private final int[] code = new int[256];
    private final int[] defaultShape = new int[256];

    private TileShapes(int tileset) {
        this.tileset = tileset;
    }

    /** The shapes of tileset 0, 1 or 2 (worked out once, then kept). */
    public static synchronized TileShapes of(int tileset) {
        TileShapes t = CACHE.get(tileset);
        if (t == null) {
            t = new TileShapes(tileset);
            try {
                t.learn();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            CACHE.put(tileset, t);
        }
        return t;
    }

    private void learn() throws IOException {
        @SuppressWarnings("unchecked")
        Map<String, Integer>[] votes = new Map[256];
        int[][] codeVotes = new int[256][4];
        for (int level : SOURCES[tileset]) {
            LevelData d = LevelData.load(level);
            Stage s = StageLoader.load(level);
            CollisionMap map = s.collision();
            byte[] m = new byte[512];
            for (int ty = 0; ty < d.heightTiles(); ty++) {
                for (int tx = 0; tx < d.widthTiles(); tx++) {
                    int t = d.tile(1, tx, ty);
                    if (t == 255) continue;
                    int f = d.tileFlag(1, tx, ty);
                    if ((f & 4) != 0) continue; // rotated tiles: not learned
                    for (int layer = 0; layer < 2; layer++) {
                        for (int py = 0; py < 16; py++) {
                            for (int px = 0; px < 16; px++) {
                                int sx = (f & 1) != 0 ? 15 - px : px, sy = (f & 2) != 0 ? 15 - py : py;
                                m[layer * 256 + py * 16 + px] = (byte) map.solid(tx * 16 + sx, ty * 16 + sy, layer);
                            }
                        }
                    }
                    if (votes[t] == null) votes[t] = new HashMap<String, Integer>();
                    String key = new String(m, LATIN1);
                    Integer n = votes[t].get(key);
                    votes[t].put(key, n == null ? 1 : n + 1);
                    codeVotes[t][d.collisionCode(tx, ty) & 3]++;
                    uses[t]++;
                }
            }
        }
        for (int t = 0; t < 256; t++) {
            if (votes[t] == null) {
                defaultShape[t] = Shapes.EMPTY;
                continue;
            }
            String best = null;
            int bestN = -1;
            for (Map.Entry<String, Integer> e : votes[t].entrySet()) {
                // most votes; ties go to the smaller key so the result never depends on hash order
                if (e.getValue() > bestN || e.getValue() == bestN && e.getKey().compareTo(best) < 0) {
                    best = e.getKey();
                    bestN = e.getValue();
                }
            }
            masks[t] = best.getBytes(LATIN1);
            int c = 0;
            for (int k = 1; k < 4; k++) if (codeVotes[t][k] > codeVotes[t][c]) c = k;
            code[t] = c;
            defaultShape[t] = classify(t);
        }
    }

    private int classify(int t) {
        if (code[t] == 2) return Shapes.DEADLY;
        boolean allSolid = true, allEmpty = true;
        for (byte b : masks[t]) {
            if (b != CollisionMap.SOLID) allSolid = false;
            if (b != CollisionMap.EMPTY) allEmpty = false;
        }
        return allSolid ? Shapes.SOLID : allEmpty ? Shapes.EMPTY : Shapes.TILE;
    }

    /** The shape a freshly painted tile gets (EMPTY, SOLID, DEADLY or TILE). */
    public int defaultShape(int tile) {
        return tile < 0 || tile > 255 ? Shapes.EMPTY : defaultShape[tile];
    }

    /** How often the tile is used in the original stages of this tileset (0: never). */
    public int uses(int tile) {
        return tile < 0 || tile > 255 ? 0 : uses[tile];
    }

    /** The learned value of pixel (px, py) of a tile on a layer, with the cell's flips (bit 0 x, bit 1 y). */
    public int pixel(int tile, int px, int py, int layer, int flip) {
        if (tile < 0 || tile > 255 || masks[tile] == null) return CollisionMap.EMPTY;
        if ((flip & 1) != 0) px = 15 - px;
        if ((flip & 2) != 0) py = 15 - py;
        return masks[tile][layer * 256 + py * 16 + px];
    }
}
