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
    /** Game.stageTypeFlags of the 176x220 build (GameVariant.CLASSIC): low byte tileset, 256 Werehog (night), 512 boss. */
    static final int[] STAGE_TYPE_FLAGS = GameVariant.CLASSIC.stageTypeFlags;
    /** Levels of the 176x220 build; the installed build's count is {@code GameVariant.current().levelCount}. */
    public static final int LEVEL_COUNT = 8;

    /** Record kinds of path data (Game.RECORD_KIND_PATH_HEADER / _POINT). */
    public static final int KIND_PATH_HEADER = 100;
    public static final int KIND_PATH_POINT = 101;
    /** Not an original kind: a layer switch from a stage description (StageDescription). */
    public static final int KIND_LAYER_SWITCH = -2;

    public final int levelIndex;
    public final int tileset;
    /** The build the level comes from, and its tile size in pixels (16 for the 176x220 build, 20 for the 240x320 one). */
    public final GameVariant variant;
    public final int tile;
    /** Layer dimensions in tiles, tile ids (255 = empty) and per-tile flip flags. */
    public final int[] cols = new int[2], rows = new int[2];
    public final byte[][] tiles = new byte[2][], tileFlags = new byte[2][];
    /**
     * 2-bit collision codes for layer 1's grid, 4 tiles per byte, low bits first (the 176x220 build's
     * entry 7; the 240x320 build's one byte per tile, entry 6, is packed into the same form on load).
     */
    public final byte[] collisionPacked;
    /** Entry 8 records: [kind, id, x, y, activation, params...] (no runtime prefix words). */
    public final List<short[]> records = new ArrayList<short[]>();
    /** Paths built like Game.buildPathSegments. */
    public final List<Path> paths = new ArrayList<Path>();
    /**
     * Every entry of the level pack this level was read from (payloads as {@link Pack#entry} gives them), so
     * a writer keeps what isn't parsed here (layer header bytes past the size, entry 6, the level tasks);
     * for a level made from a stage description, the first imported level's. Null for a blank stage.
     */
    public byte[][] rawEntries;
    /** The stage's name from a stage description (null: the original's zone and act). */
    public String name;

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

    private LevelData(GameVariant v, int levelIndex) throws IOException {
        this(v, levelIndex, entries(Pack.open("/" + (LEVEL_PACK_BASE + levelIndex))));
    }

    private static byte[][] entries(Pack p) {
        byte[][] e = new byte[p.size()][];
        for (int i = 0; i < e.length; i++) e[i] = p.entry(i);
        return e;
    }

    /**
     * Level {@code levelIndex} of build {@code v} from its level pack's entries (payloads without the flag
     * byte, as {@link Pack#entry} gives them): the 176x220 build's 10 (layers 0-5, 6 unused, collision 7,
     * records 8, tasks 9) or the 240x320 build's 9 (collision 6, one byte per tile; records 7, tasks 8).
     * For the stage editor's files (the player's own stages); the entries are kept in {@link #rawEntries}.
     */
    public static LevelData fromEntries(GameVariant v, int levelIndex, byte[][] entries) throws IOException {
        if (v == null || levelIndex < 0 || levelIndex >= v.levelCount) throw new IllegalArgumentException("no level " + levelIndex);
        if (entries == null || entries.length <= v.tasksEntry) throw new IOException("level " + levelIndex + ": " + (entries == null ? 0 : entries.length) + " entries");
        return new LevelData(v, levelIndex, entries.clone());
    }

    private LevelData(GameVariant v, int levelIndex, byte[][] p) throws IOException {
        this.levelIndex = levelIndex;
        this.variant = v;
        this.tile = v.tile;
        this.tileset = v.tileset(levelIndex);
        this.rawEntries = p;
        for (int layer = 0; layer < 2; layer++) {
            byte[] header = p[layer * 3];
            if (header == null || header.length < 4) throw new IOException("level " + levelIndex + ": no header for layer " + layer);
            cols[layer] = Pack.s16(header, 0);
            rows[layer] = Pack.s16(header, 2);
            tiles[layer] = p[layer * 3 + 1];
            tileFlags[layer] = p[layer * 3 + 2];
        }
        if (v == GameVariant.MOBILE) {
            // One byte per tile, the 176x220 code minus 1 (255 nothing, 0 solid, 1 deadly).
            byte[] bytes = p[v.collisionEntry];
            int n = cols[1] * rows[1];
            byte[] packed = new byte[(n + 3) / 4];
            for (int i = 0; i < n && i < bytes.length; i++) {
                int code = ((bytes[i] & 0xFF) + 1) & 0xFF;
                if (code > 3) {
                    throw new IOException("level " + levelIndex + ": unknown collision byte " + (bytes[i] & 0xFF) + " at tile " + i);
                }
                packed[i / 4] |= (byte) (code << ((i % 4) * 2));
            }
            collisionPacked = packed;
        } else {
            collisionPacked = p[v.collisionEntry];
        }
        byte[] data = p[v.recordsEntry];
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

    /** A level made from a stage description (StageDescription.toLevel). */
    LevelData(GameVariant variant, int levelIndex, int tileset, int[] cols, int[] rows, byte[][] tiles, byte[][] tileFlags, byte[] collisionPacked,
            List<short[]> records) {
        this.levelIndex = levelIndex;
        this.variant = variant;
        this.tile = variant.tile;
        this.tileset = tileset;
        for (int l = 0; l < 2; l++) {
            this.cols[l] = cols[l];
            this.rows[l] = rows[l];
            this.tiles[l] = tiles[l];
            this.tileFlags[l] = tileFlags[l];
        }
        this.collisionPacked = collisionPacked;
        this.records.addAll(records);
        buildPaths();
    }

    /** Level {@code levelIndex} of the installed build ({@link GameVariant#current}). */
    public static LevelData load(int levelIndex) throws IOException {
        GameVariant v = GameVariant.current();
        if (levelIndex < 0 || levelIndex >= v.levelCount) {
            throw new IllegalArgumentException("no level " + levelIndex);
        }
        return new LevelData(v, levelIndex);
    }

    public static boolean isWerehog(int level) {
        return GameVariant.current().isWerehog(level);
    }

    public static boolean isBoss(int level) {
        return GameVariant.current().isBoss(level);
    }

    /** Sonic day stages: neither Werehog nor boss (176x220: levels 0, 2, 3, 5; 240x320: 0, 2, 3, 4, 6, 8). */
    public static boolean isDayStage(int level) {
        return GameVariant.current().isDayStage(level);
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
