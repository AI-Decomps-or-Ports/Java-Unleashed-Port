package unleashed.advance.stage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The stage description format, version 1 (docs/STAGE-FORMAT.md in Unleashed-Advance-2-Redux):
 * an editable JSON description of a stage made of sections on one tile grid (16 px; 20 px for the 240x320 build), using the
 * original's level model (tile ids, per-tile collision codes, ground paths, actor records).
 * {@link #describe} writes an original level as one section; {@link #toLevel} resolves imports
 * from the player's jar, applies edits, merges the sections and gives a {@link LevelData} that
 * {@link StageLoader#load(LevelData)} turns into a Stage, exactly as an original level.
 */
public final class StageDescription {
    public static final String FORMAT = "unleashed-stage";
    /**
     * Newest version this code reads: 1, 2 (v1 plus a section's {@code addObjects} / {@code addPaths},
     * paths joined at seams) and 3 (v2 plus the top-level {@code "game"}: "176x220" or "240x320", the
     * build whose levels and tilesets the description uses; 240x320 stages are on a 20 px tile grid).
     */
    public static final int VERSION = 3;

    private StageDescription() {}

    // ---------------------------------------------------------------- writing

    /**
     * Describes original level {@code level}. With {@code full} the section holds all its data
     * (the player's game data: keep such files out of git); otherwise it only imports the level.
     */
    public static Map<String, Object> describe(int level, boolean full) throws IOException {
        return describe(LevelData.load(level), full, true);
    }

    /**
     * Describes level data {@code d}: as an import of its original level plus (with {@code full}) all its
     * data, or (without {@code imports}) as a section holding all its data and no import: a level read
     * from a player's own stage file (the stage editor), which the original level doesn't describe.
     */
    public static Map<String, Object> describe(LevelData d, boolean full, boolean imports) throws IOException {
        int level = d.levelIndex;
        if (!imports) full = true;
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("format", FORMAT);
        GameVariant variant = d.variant;
        // describe() writes version 1, or 3 for the 240x320 build (it needs the "game" field)
        root.put("version", variant == GameVariant.MOBILE ? 3L : 1L);
        if (variant == GameVariant.MOBILE) root.put("game", variant.descriptionName());
        Stage st = imports ? StageLoader.loadAny(level) : StageLoader.load(d);
        root.put("name", d.name != null ? d.name : st.name());
        root.put("music", (long) st.musicId());
        root.put("tileset", (long) d.tileset);
        if (full) {
            Map<String, Object> bg = new LinkedHashMap<>();
            bg.put("cols", (long) d.cols[0]);
            bg.put("rows", (long) d.rows[0]);
            bg.put("tiles", grid(d, 0));
            root.put("background", bg);
        }
        List<Object> sections = new ArrayList<>();
        Map<String, Object> sec = new LinkedHashMap<>();
        sec.put("id", "original");
        sec.put("at", list(0, 0));
        Map<String, Object> imp = new LinkedHashMap<>();
        imp.put("level", (long) level);
        if (imports) sec.put("import", imp);
        if (full) {
            sec.put("cols", (long) d.cols[1]);
            sec.put("rows", (long) d.rows[1]);
            sec.put("tiles", grid(d, 1));
            List<Object> coll = new ArrayList<>();
            for (int y = 0; y < d.rows[1]; y++) {
                List<Object> row = new ArrayList<>();
                for (int x = 0; x < d.cols[1]; x++) row.add((long) d.collisionCode(x, y));
                coll.add(row);
            }
            sec.put("collision", coll);
            sec.put("paths", paths(d));
            sec.put("objects", objects(d));
            sec.put("layerSwitches", new ArrayList<>());
        }
        sections.add(sec);
        root.put("sections", sections);
        return root;
    }

    private static List<Object> list(long... v) {
        List<Object> l = new ArrayList<>();
        for (long x : v) l.add(x);
        return l;
    }

    private static List<Object> grid(LevelData d, int layer) {
        List<Object> rows = new ArrayList<>();
        for (int y = 0; y < d.rows[layer]; y++) {
            List<Object> row = new ArrayList<>();
            for (int x = 0; x < d.cols[layer]; x++) {
                int t = d.tile(layer, x, y);
                row.add(t == 255 ? -1L : (long) (t | (d.tileFlag(layer, x, y) << 8)));
            }
            rows.add(row);
        }
        return rows;
    }

    private static List<Object> paths(LevelData d) {
        List<Object> out = new ArrayList<>();
        for (LevelData.Path p : d.paths) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", (long) p.id);
            m.put("flags", (long) p.flags);
            List<Object> pts = new ArrayList<>();
            for (int i = 0; i < p.xs.length; i++) {
                pts.add(list(p.xs[i], p.ys[i], i < p.rawSegFlags.length ? p.rawSegFlags[i] : 0));
            }
            m.put("points", pts);
            out.add(m);
        }
        return out;
    }

    private static List<Object> objects(LevelData d) {
        List<Object> out = new ArrayList<>();
        for (short[] r : d.records) {
            if (r[0] == LevelData.KIND_PATH_HEADER || r[0] == LevelData.KIND_PATH_POINT) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("kind", (long) r[0]);
            m.put("id", (long) (r.length > 1 ? r[1] : 0));
            m.put("x", (long) (r.length > 2 ? r[2] : 0));
            m.put("y", (long) (r.length > 3 ? r[3] : 0));
            m.put("activation", (long) (r.length > 4 ? (r[4] & 0xFFFF) : 0));
            List<Object> params = new ArrayList<>();
            for (int i = 5; i < r.length; i++) params.add((long) r[i]);
            m.put("params", params);
            out.add(m);
        }
        return out;
    }

    // ---------------------------------------------------------------- reading

    /**
     * Record fields that hold another record's id, by kind, as {first, last} record index ({kind, id, x, y,
     * activation, p0, p1, ...}: p<n> is index 5 + n): region trigger 102 p3-p5 conditions (usually the player
     * record) and p6-p8 targets; task trigger 103 p3-p5 conditions (its p6-p8 are task numbers, not ids);
     * logic trigger 104 p1-p3 conditions and p4-p6 targets; kind 4 p7 its kind-20 arena (p8 is a group number);
     * breaking window 31 p3 its pane.
     */
    static int[] idFields(int kind) {
        switch (kind) {
            case 102: return new int[] {8, 13};
            case 103: return new int[] {8, 10};
            case 104: return new int[] {6, 11};
            case 4: return new int[] {12, 12};
            case 31: return new int[] {8, 8};
            default: return null;
        }
    }

    /** Renumbers a record's id fields (idFields) by its section's old id -> new id map; -1 and unknown ids stay. */
    static void relinkIds(short[] c, java.util.Map<Integer, Integer> newId) {
        int[] f = idFields(c[0]);
        if (f == null) return;
        for (int k = f[0]; k <= f[1] && k < c.length; k++) {
            Integer n = c[k] >= 0 ? newId.get((int) c[k]) : null;
            if (n != null) c[k] = (short) (int) n;
        }
    }

    /** One merged level from a description (imports read from the installed jar). */
    @SuppressWarnings("unchecked")
    public static LevelData toLevel(Map<String, Object> root) throws IOException {
        if (!FORMAT.equals(root.get("format"))) throw new IllegalArgumentException("not an " + FORMAT + " file");
        int version = num(root, "version", 1);
        if (version > VERSION) {
            System.err.println("stage description version " + version + " is newer than this reader (" + VERSION + "): unknown fields are ignored");
        }
        GameVariant variant = GameVariant.fromDescriptionName(root.get("game") instanceof String ? (String) root.get("game") : null);
        if (variant != GameVariant.current()) {
            throw new IllegalArgumentException("this stage is made of the " + variant.descriptionName() + " build's levels, but the installed game files are the "
                    + GameVariant.current().descriptionName() + " build's");
        }
        final int t = variant.tile;
        List<Object> secs = (List<Object>) root.get("sections");
        if (secs == null || secs.isEmpty()) throw new IllegalArgumentException("no sections");
        List<Sec> list = new ArrayList<>();
        LevelData first = null;
        for (Object o : secs) {
            Sec s = section((Map<String, Object>) o);
            if (first == null && s.imported != null) first = s.imported;
            list.add(s);
        }
        int tileset = root.containsKey("tileset") ? num(root, "tileset", 0) : first != null ? first.tileset : 0;
        int cols = 0, rows = 0;
        for (Sec s : list) {
            cols = Math.max(cols, s.atX + s.cols);
            rows = Math.max(rows, s.atY + s.rows);
        }
        byte[] tiles = new byte[cols * rows], flags = new byte[cols * rows];
        java.util.Arrays.fill(tiles, (byte) 255);
        byte[] coll = new byte[(cols * rows + 3) / 4];
        List<short[]> records = new ArrayList<>();
        List<int[][]> allPaths = new ArrayList<>();
        List<Integer> pathSection = new ArrayList<>();
        int nextId = 1;
        for (Sec s : list) {
            for (int y = 0; y < s.rows; y++) {
                for (int x = 0; x < s.cols; x++) {
                    int i = (s.atX + x) + (s.atY + y) * cols;
                    int cell = s.tiles[y][x];
                    if (cell >= 0) {
                        tiles[i] = (byte) (cell & 0xFF);
                        flags[i] = (byte) ((cell >> 8) & 0xFF);
                    }
                    int code = s.coll[y][x] & 3;
                    coll[i / 4] |= (byte) (code << ((i % 4) * 2));
                }
            }
            int ox = s.atX * t, oy = s.atY * t;
            // ids are renumbered across the sections; the fields that name another record by its id (the game
            // finds actors by record id) are renumbered with them (relinkIds)
            java.util.Map<Integer, Integer> newId = new java.util.HashMap<>();
            List<short[]> added = new ArrayList<>();
            for (short[] r : s.objects) {
                short[] c = r.clone();
                newId.put((int) r[1], nextId);
                c[1] = (short) nextId++;
                c[2] += ox;
                c[3] += oy;
                records.add(c);
                added.add(c);
            }
            for (short[] c : added) relinkIds(c, newId);
            for (int[][] p : s.paths) {
                int[][] q = new int[p.length][];
                q[0] = p[0].clone();
                for (int k = 1; k < p.length; k++) q[k] = new int[] {p[k][0] + ox, p[k][1] + oy, p[k][2]};
                allPaths.add(q);
                pathSection.add(list.indexOf(s));
            }
            for (int[] sw : s.switches) {
                // layer switches are kept as pseudo records (kind -2) that StageLoader turns into LAYER_SWITCH objects
                records.add(new short[] {(short) LevelData.KIND_LAYER_SWITCH, (short) nextId++, (short) (sw[0] + ox), (short) (sw[1] + oy), 0,
                        (short) sw[2], (short) sw[3], (short) sw[4], (short) sw[5], (short) sw[6]});
            }
        }
        for (int[][] p : list.size() > 1 ? joinAtSeams(allPaths, pathSection) : allPaths) {
            // header {100, id, x, y, flags, first vertex}, vertices {101, id, x, y, segFlags, next}
            int head = nextId++;
            int firstV = nextId;
            int n = p.length - 1;
            records.add(new short[] {(short) LevelData.KIND_PATH_HEADER, (short) head, (short) p[1][0], (short) p[1][1], (short) p[0][0], (short) firstV});
            for (int k = 0; k < n; k++) {
                int id = nextId++;
                records.add(new short[] {(short) LevelData.KIND_PATH_POINT, (short) id, (short) p[1 + k][0], (short) p[1 + k][1], (short) p[1 + k][2],
                        (short) (k + 1 < n ? id + 1 : -1)});
            }
        }
        // background: given, or the first import's
        int bcols, brows;
        byte[] btiles, bflags;
        Map<String, Object> bg = (Map<String, Object>) root.get("background");
        if (bg != null) {
            bcols = num(bg, "cols", 0);
            brows = num(bg, "rows", 0);
            int[][] g = cells((List<Object>) bg.get("tiles"), bcols, brows);
            btiles = new byte[bcols * brows];
            bflags = new byte[bcols * brows];
            for (int y = 0; y < brows; y++) {
                for (int x = 0; x < bcols; x++) {
                    int c = g[y][x];
                    btiles[x + y * bcols] = (byte) (c < 0 ? 255 : c & 0xFF);
                    bflags[x + y * bcols] = (byte) (c < 0 ? 0 : (c >> 8) & 0xFF);
                }
            }
        } else if (first != null) {
            bcols = first.cols[0];
            brows = first.rows[0];
            btiles = first.tiles[0];
            bflags = first.tileFlags[0];
        } else {
            throw new IllegalArgumentException("no background and no imported level");
        }
        int levelIndex = first != null ? first.levelIndex : tilesetLevel(variant, tileset);
        LevelData d = new LevelData(variant, levelIndex, tileset, new int[] {bcols, cols}, new int[] {brows, rows},
                new byte[][] {btiles, tiles}, new byte[][] {bflags, flags}, coll, records);
        Object name = root.get("name");
        d.name = name instanceof String ? (String) name : null;
        d.rawEntries = first != null ? first.rawEntries : null; // what the description doesn't hold: the level tasks, entry 6, header bytes
        return d;
    }

    private static int tilesetLevel(GameVariant v, int tileset) {
        for (int l = 0; l < v.levelCount; l++) {
            if (v.isDayStage(l) && v.tileset(l) == tileset) return l;
        }
        return 0;
    }

    /**
     * One section resolved on its own: imports read, fields and edits applied, everything
     * section-local. Public for the stage editor (module {@code editor}), which edits sections
     * one by one; {@link #toLevel} merges them.
     */
    public static final class Sec {
        public String id;
        public int atX, atY, cols, rows;
        /** Rows of cells ({@code id | flips << 8}, -1 empty) and of collision codes. */
        public int[][] tiles, coll;
        public List<short[]> objects = new ArrayList<>();
        /** Per path: [0] = {flags, id}, then {x, y, segFlags} per point. */
        public List<int[][]> paths = new ArrayList<>();
        /** {x, y, w, h, right, left, grounded}. */
        public List<int[]> switches = new ArrayList<>();
        /** The imported original level, or null. */
        public LevelData imported;
    }

    /** The sections of a description, each resolved on its own (for editors; {@link #toLevel} merges them). */
    @SuppressWarnings("unchecked")
    public static List<Sec> sections(Map<String, Object> root) throws IOException {
        if (!FORMAT.equals(root.get("format"))) throw new IllegalArgumentException("not an " + FORMAT + " file");
        List<Sec> out = new ArrayList<>();
        Object secs = root.get("sections");
        if (!(secs instanceof List)) throw new IllegalArgumentException("no sections");
        for (Object o : (List<Object>) secs) out.add(section((Map<String, Object>) o));
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Sec section(Map<String, Object> m) throws IOException {
        Sec s = new Sec();
        Object sid = m.get("id");
        s.id = sid instanceof String ? (String) sid : null;
        List<Object> at = (List<Object>) m.get("at");
        if (at != null) {
            s.atX = ((Number) at.get(0)).intValue();
            s.atY = ((Number) at.get(1)).intValue();
        }
        Map<String, Object> imp = (Map<String, Object>) m.get("import");
        if (imp != null) {
            LevelData d = LevelData.load(num(imp, "level", 0));
            s.imported = d;
            s.cols = d.cols[1];
            s.rows = d.rows[1];
            s.tiles = new int[s.rows][s.cols];
            s.coll = new int[s.rows][s.cols];
            for (int y = 0; y < s.rows; y++) {
                for (int x = 0; x < s.cols; x++) {
                    int t = d.tile(1, x, y);
                    s.tiles[y][x] = t == 255 ? -1 : t | (d.tileFlag(1, x, y) << 8);
                    s.coll[y][x] = d.collisionCode(x, y);
                }
            }
            for (short[] r : d.records) {
                if (r[0] != LevelData.KIND_PATH_HEADER && r[0] != LevelData.KIND_PATH_POINT) s.objects.add(r.clone());
            }
            for (LevelData.Path p : d.paths) {
                int[][] pts = new int[p.xs.length + 1][];
                pts[0] = new int[] {p.flags, p.id};
                for (int i = 0; i < p.xs.length; i++) {
                    pts[i + 1] = new int[] {p.xs[i], p.ys[i], i < p.rawSegFlags.length ? p.rawSegFlags[i] : 0};
                }
                s.paths.add(pts);
            }
        }
        if (m.containsKey("cols")) s.cols = num(m, "cols", s.cols);
        if (m.containsKey("rows")) s.rows = num(m, "rows", s.rows);
        if (m.containsKey("tiles")) s.tiles = cells((List<Object>) m.get("tiles"), s.cols, s.rows);
        if (m.containsKey("collision")) s.coll = cells((List<Object>) m.get("collision"), s.cols, s.rows);
        if (s.tiles == null) s.tiles = filled(s.cols, s.rows, -1);
        if (s.coll == null) s.coll = filled(s.cols, s.rows, 0);
        if (m.containsKey("paths")) {
            s.paths.clear();
            for (Object o : (List<Object>) m.get("paths")) s.paths.add(path((Map<String, Object>) o));
        }
        if (m.containsKey("objects")) {
            s.objects.clear();
            for (Object o : (List<Object>) m.get("objects")) s.objects.add(record((Map<String, Object>) o));
        }
        if (m.containsKey("layerSwitches")) {
            for (Object o : (List<Object>) m.get("layerSwitches")) {
                Map<String, Object> w = (Map<String, Object>) o;
                s.switches.add(new int[] {num(w, "x", 0), num(w, "y", 0), num(w, "w", 16), num(w, "h", 80), num(w, "right", 0),
                        num(w, "left", 0), num(w, "grounded", 0)});
            }
        }
        for (Object o : listOr(m, "tileEdits")) {
            List<Object> e = (List<Object>) o;
            s.tiles[((Number) e.get(1)).intValue()][((Number) e.get(0)).intValue()] = ((Number) e.get(2)).intValue();
        }
        for (Object o : listOr(m, "collisionEdits")) {
            List<Object> e = (List<Object>) o;
            s.coll[((Number) e.get(1)).intValue()][((Number) e.get(0)).intValue()] = ((Number) e.get(2)).intValue();
        }
        for (Object o : listOr(m, "removeObjects")) {
            int id = ((Number) o).intValue();
            s.objects.removeIf(r -> r.length > 1 && r[1] == id);
        }
        for (Object o : listOr(m, "removePaths")) {
            int id = ((Number) o).intValue();
            s.paths.removeIf(p -> p[0][1] == id);
        }
        // version 2: additions after the import and the removals (so a few new objects don't
        // need the whole imported list written out)
        for (Object o : listOr(m, "addObjects")) s.objects.add(record((Map<String, Object>) o));
        for (Object o : listOr(m, "addPaths")) s.paths.add(path((Map<String, Object>) o));
        return s;
    }

    @SuppressWarnings("unchecked")
    private static int[][] path(Map<String, Object> p) {
        List<Object> pts = (List<Object>) p.get("points");
        int[][] a = new int[pts.size() + 1][];
        a[0] = new int[] {num(p, "flags", 0), num(p, "id", 0)};
        for (int i = 0; i < pts.size(); i++) {
            List<Object> q = (List<Object>) pts.get(i);
            a[i + 1] = new int[] {((Number) q.get(0)).intValue(), ((Number) q.get(1)).intValue(), q.size() > 2 ? ((Number) q.get(2)).intValue() : 0};
        }
        return a;
    }

    /** Segment flags that make a path something other than plain ground (rail, corkscrew, upside down). */
    private static final int SEG_NOT_GROUND = 0x100 | 0x200 | 0x8000;
    /** Path flags that make a path something other than plain ground (bar, water run, tube, never attach). */
    private static final int PATH_NOT_GROUND = 0x800 | 0x1000 | 0x2000 | 0x4000;

    private static boolean plainGround(int[][] p) {
        if ((p[0][0] & PATH_NOT_GROUND) != 0) return false;
        for (int i = 1; i < p.length - 1; i++) if ((p[i][2] & SEG_NOT_GROUND) != 0) return false;
        return true;
    }

    /**
     * Ground paths of different sections that meet end to start (within 2 px, stage pixels) become
     * one path, so the build rounds the corner at the seam as it does inside a path. Version 2.
     */
    static List<int[][]> joinAtSeams(List<int[][]> paths, List<Integer> sectionOf) {
        List<int[][]> out = new ArrayList<>(paths);
        List<Integer> sec = new ArrayList<>(sectionOf);
        boolean joined = true;
        while (joined) {
            joined = false;
            for (int i = 0; i < out.size() && !joined; i++) {
                int[][] a = out.get(i);
                if (a.length < 3 || !plainGround(a)) continue;
                int[] end = a[a.length - 1];
                for (int j = 0; j < out.size(); j++) {
                    int[][] b = out.get(j);
                    if (j == i || sec.get(j).equals(sec.get(i)) || b.length < 3 || !plainGround(b)) continue;
                    if (((a[0][0] ^ b[0][0]) & 0x800F) != 0) continue;
                    if (Math.abs(b[1][0] - end[0]) > 2 || Math.abs(b[1][1] - end[1]) > 2) continue;
                    int[][] c = new int[a.length + b.length - 2][];
                    System.arraycopy(a, 0, c, 0, a.length - 1);
                    // the joint takes b's first segment flags
                    c[a.length - 1] = new int[] {end[0], end[1], b[1][2]};
                    System.arraycopy(b, 2, c, a.length, b.length - 2);
                    out.set(i, c);
                    out.remove(j);
                    sec.remove(j);
                    joined = true;
                    break;
                }
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> listOr(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v instanceof List ? (List<Object>) v : new ArrayList<>();
    }

    @SuppressWarnings("unchecked")
    private static short[] record(Map<String, Object> o) {
        List<Object> params = (List<Object>) o.get("params");
        int n = params == null ? 0 : params.size();
        short[] r = new short[5 + n];
        r[0] = (short) num(o, "kind", 0);
        r[1] = (short) num(o, "id", 0);
        r[2] = (short) num(o, "x", 0);
        r[3] = (short) num(o, "y", 0);
        r[4] = (short) num(o, "activation", 0);
        for (int i = 0; i < n; i++) r[5 + i] = (short) ((Number) params.get(i)).intValue();
        return r;
    }

    @SuppressWarnings("unchecked")
    private static int[][] cells(List<Object> rows, int cols, int nrows) {
        int[][] g = filled(cols, nrows, -1);
        for (int y = 0; y < Math.min(nrows, rows.size()); y++) {
            List<Object> row = (List<Object>) rows.get(y);
            for (int x = 0; x < Math.min(cols, row.size()); x++) g[y][x] = ((Number) row.get(x)).intValue();
        }
        return g;
    }

    private static int[][] filled(int cols, int rows, int v) {
        int[][] g = new int[rows][cols];
        for (int[] r : g) java.util.Arrays.fill(r, v);
        return g;
    }

    private static int num(Map<String, Object> m, String k, int otherwise) {
        Object v = m.get(k);
        return v instanceof Number ? ((Number) v).intValue() : otherwise;
    }
}
