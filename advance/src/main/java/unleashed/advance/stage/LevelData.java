package unleashed.advance.stage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The raw contents of one original level, decoded the way Game.loadLevelStep reads them (see
 * docs/ADVANCE.md, "Stage format"). No interpretation beyond the file layout happens here.
 */
public final class LevelData {
    /** Level pack base: level n is pack "/" + (12 + n) (Game.levelPackBaseId). */
    static final int LEVEL_PACK_BASE = 12;
    /** Tileset pack base: tileset t is pack "/" + (8 + t) (Game.tilesetPackBaseId). */
    static final int TILESET_PACK_BASE = 8;
    /** Game.stageTypeFlags: low byte tileset, 256 Werehog (night), 512 boss. */
    static final int[] STAGE_TYPE_FLAGS = {0, 256, 1, 1, 512 | 1, 2, 256 | 2, 512 | 2};
    public static final int LEVEL_COUNT = 8;

    /** Record kinds of path data (Game.RECORD_KIND_PATH_HEADER / _POINT). */
    public static final int KIND_PATH_HEADER = 100;
    public static final int KIND_PATH_POINT = 101;

    public final int levelIndex;
    public final int tileset;
    /** Layer dimensions in tiles, tile ids (255 = empty) and per-tile flip flags. */
    public final int[] cols = new int[2], rows = new int[2];
    public final byte[][] tiles = new byte[2][], tileFlags = new byte[2][];
    /** Entry 7: 2-bit collision codes for layer 1's grid. */
    public final byte[] collisionPacked;
    /** Entry 8 records: [kind, id, x, y, activation, params...] (no runtime prefix words). */
    public final List<short[]> records = new ArrayList<short[]>();
    /** Paths built like Game.buildPathSegments. */
    public final List<Path> paths = new ArrayList<Path>();

    /** One original path: a polyline the player can be snapped to. */
    public static final class Path {
        /** Header record id and activation word (the path flags). */
        public int id, flags;
        /** Vertex positions in pixels. */
        public int[] xs, ys;
        /** Per-segment flags (activation word of the segment's first vertex; 0 if path flag 0x8000 is clear). */
        public int[] segFlags;
        /** Raw activation word of each segment's first vertex, even when the path ignores it. */
        public int[] rawSegFlags;

        public int segments() {
            return xs.length - 1;
        }
    }

    private LevelData(int levelIndex) throws IOException {
        this.levelIndex = levelIndex;
        this.tileset = STAGE_TYPE_FLAGS[levelIndex] & 0xFF;
        Pack p = Pack.open("/" + (LEVEL_PACK_BASE + levelIndex));
        for (int layer = 0; layer < 2; layer++) {
            byte[] header = p.entry(layer * 3);
            cols[layer] = Pack.s16(header, 0);
            rows[layer] = Pack.s16(header, 2);
            tiles[layer] = p.entry(layer * 3 + 1);
            tileFlags[layer] = p.entry(layer * 3 + 2);
        }
        collisionPacked = p.entry(7);
        byte[] data = p.entry(8);
        int pos = 0;
        while (pos < data.length) {
            int n = data[pos++] & 0xFF;
            short[] r = new short[n];
            for (int j = 0; j < n; j++) {
                r[j] = (short) Pack.u16(data, pos);
                pos += 2;
            }
            records.add(r);
        }
        buildPaths();
    }

    /**
     * Level data made by a tool (the stage editor) instead of read from a level pack: tile ids
     * and flips of both layers, 2-bit collision codes for layer 1's grid (packed like entry 7),
     * paths, and no records. {@code levelIndex} is the original level it is based on (its
     * tasks, music and palette); {@code tileset} the tileset its tile ids refer to.
     */
    public static LevelData custom(int levelIndex, int tileset, int[] cols, int[] rows, byte[][] tiles, byte[][] tileFlags,
            byte[] collisionPacked, List<Path> paths) {
        return new LevelData(levelIndex, tileset, cols, rows, tiles, tileFlags, collisionPacked, paths);
    }

    private LevelData(int levelIndex, int tileset, int[] cols, int[] rows, byte[][] tiles, byte[][] tileFlags,
            byte[] collisionPacked, List<Path> paths) {
        this.levelIndex = levelIndex;
        this.tileset = tileset;
        for (int i = 0; i < 2; i++) {
            this.cols[i] = cols[i];
            this.rows[i] = rows[i];
            this.tiles[i] = tiles[i];
            this.tileFlags[i] = tileFlags[i];
        }
        this.collisionPacked = collisionPacked;
        this.paths.addAll(paths);
    }

    public static LevelData load(int levelIndex) throws IOException {
        if (levelIndex < 0 || levelIndex >= LEVEL_COUNT) {
            throw new IllegalArgumentException("no level " + levelIndex);
        }
        return new LevelData(levelIndex);
    }

    public static boolean isWerehog(int level) {
        return (STAGE_TYPE_FLAGS[level] & 256) != 0;
    }

    public static boolean isBoss(int level) {
        return (STAGE_TYPE_FLAGS[level] & 512) != 0;
    }

    /** Sonic day stages: neither Werehog nor boss (levels 0, 2, 3 and 5). */
    public static boolean isDayStage(int level) {
        return level >= 0 && level < LEVEL_COUNT && !isWerehog(level) && !isBoss(level);
    }

    public int widthTiles() {
        return cols[1];
    }

    public int heightTiles() {
        return rows[1];
    }

    /** Game.getCollisionTileCode: 2-bit code, least significant pair first; outside = 1. */
    public int collisionCode(int tx, int ty) {
        if (tx < 0 || ty < 0 || tx >= cols[1] || ty >= rows[1]) {
            return 1;
        }
        int i = tx + ty * cols[1];
        if (i / 4 >= collisionPacked.length) {
            return 0;
        }
        return (collisionPacked[i / 4] >> ((i % 4) * 2)) & 3;
    }

    /** Layer tile id at (tx, ty), 255 if empty or outside. */
    public int tile(int layer, int tx, int ty) {
        if (tx < 0 || ty < 0 || tx >= cols[layer] || ty >= rows[layer]) {
            return 255;
        }
        int i = tx + ty * cols[layer];
        return i < tiles[layer].length ? tiles[layer][i] & 0xFF : 255;
    }

    public int tileFlag(int layer, int tx, int ty) {
        int i = tx + ty * cols[layer];
        return i >= 0 && i < tileFlags[layer].length ? tileFlags[layer][i] & 0xFF : 0;
    }

    /** Game.buildPathSegments: link vertices by next id, one path per header. */
    private void buildPaths() {
        Map<Integer, short[]> byId = new HashMap<Integer, short[]>();
        for (short[] r : records) {
            if (r[0] == KIND_PATH_HEADER || r[0] == KIND_PATH_POINT) {
                if (!byId.containsKey((int) r[1])) {
                    byId.put((int) r[1], r);
                }
            }
        }
        for (short[] r : records) {
            if (r[0] != KIND_PATH_HEADER) {
                continue;
            }
            List<short[]> pts = new ArrayList<short[]>();
            int next = r.length > 5 ? r[5] : -1;
            while (next != -1 && byId.containsKey(next) && pts.size() < 1000) {
                short[] v = byId.get(next);
                pts.add(v);
                next = v.length > 5 ? v[5] : -1;
            }
            if (pts.size() < 2) {
                continue;
            }
            Path path = new Path();
            path.id = r[1];
            path.flags = r[4] & 0xFFFF;
            int n = pts.size();
            path.xs = new int[n];
            path.ys = new int[n];
            path.segFlags = new int[n - 1];
            path.rawSegFlags = new int[n - 1];
            for (int i = 0; i < n; i++) {
                path.xs[i] = pts.get(i)[2];
                path.ys[i] = pts.get(i)[3];
                if (i < n - 1) {
                    int f = pts.get(i)[4] & 0xFFFF;
                    path.rawSegFlags[i] = f;
                    path.segFlags[i] = (path.flags & 0x8000) != 0 ? f : 0;
                }
            }
            paths.add(path);
        }
    }
}
