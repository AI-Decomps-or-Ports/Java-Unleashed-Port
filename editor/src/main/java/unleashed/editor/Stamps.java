package unleashed.editor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Arrays;
import unleashed.advance.stage.GameVariant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import unleashed.advance.stage.Json;

/**
 * Stamps (prefabs): the built-in ones, cut at run time from the original stages of a tileset
 * (loops with their art and ground line, so the loader makes their layer switches; a spring chain;
 * a boost-ring run; a checkpoint with what is around it), and the player's own, saved as small
 * JSON files of ids, positions and params ({@code "format": "unleashed-stamp"}).
 */
public final class Stamps {
    private Stamps() {}

    public static final String FORMAT = "unleashed-stamp";
    public static final String SUFFIX = ".stamp.json";
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final Map<String, List<Stamp>> BUILT_IN = new LinkedHashMap<String, List<Stamp>>();

    /** The built-in stamps of a tileset, cut from its original day stages. */
    public static List<Stamp> builtIns(int tileset) {
        return builtIns(GameVariant.current(), tileset);
    }

    /** The built-in stamps of a stage's tileset, cut from its build's original day stages. */
    public static List<Stamp> builtIns(StageDoc doc) {
        return builtIns(doc.variant, doc.tileset);
    }

    public static synchronized List<Stamp> builtIns(GameVariant v, int tileset) {
        String key = v.name() + tileset;
        List<Stamp> out = BUILT_IN.get(key);
        if (out != null) return out;
        out = new ArrayList<Stamp>();
        List<Section> sources = new ArrayList<Section>();
        for (int level : TileShapes.sources(v, tileset)) sources.add(StageDoc.importSection(v, "src", "src", level));
        int loops = 0;
        for (Section s : sources) {
            for (DocPath p : s.paths) {
                if (loops >= 3) break;
                Stamp st = loop(s, p, "LOOP " + (loops + 1));
                if (st != null) {
                    out.add(st);
                    loops++;
                }
            }
        }
        for (Section s : sources) {
            Stamp st = springChain(s);
            if (st != null) { out.add(st); break; }
        }
        for (Section s : sources) {
            Stamp st = boostRun(s);
            if (st != null) { out.add(st); break; }
        }
        for (Section s : sources) {
            Stamp st = checkpointArea(s);
            if (st != null) { out.add(st); break; }
        }
        out = java.util.Collections.unmodifiableList(out);
        BUILT_IN.put(key, out);
        return out;
    }

    static boolean flat(DocPath p, int seg) {
        return p.ys[seg] == p.ys[seg + 1];
    }

    static boolean inverted(DocPath p, int seg) {
        return (p.flags & 0x8000) != 0 && seg < p.segFlags.length && (p.segFlags[seg] & 0x8000) != 0
                && (p.segFlags[seg] & (TileShapes.SEG_RAIL | TileShapes.SEG_CORKSCREW)) == 0;
    }

    /**
     * A loop of an original path: its art (the tiles around it), its ground line (the loop
     * with a short flat lead-in and lead-out, the original's segment flags) and the objects on it.
     */
    static Stamp loop(Section s, DocPath p, String name) {
        int n = p.points();
        int firstInv = -1, lastInv = -1;
        for (int i = 0; i + 1 < n; i++) {
            if (inverted(p, i)) {
                if (firstInv < 0) firstInv = i;
                lastInv = i;
            } else if (firstInv >= 0) {
                break; // the first loop of the path only
            }
        }
        if (firstInv < 0) return null;
        int a = firstInv, b = lastInv;
        while (a > 0 && !flat(p, a - 1)) a--;
        while (b + 2 < n && !flat(p, b + 1)) b++;
        // the loop is points a .. e; a flat lead-in from point a - 1 and lead-out to e + 1 if there are any
        int e = Math.min(b + 1, n - 1);
        return cut(s, p, a, e, name, 64);
    }

    /**
     * Points {@code a} .. {@code e} of a path as a stamp: the tiles around them, the line (with a short
     * flat lead-in from point a - 1 and lead-out to e + 1 if there are any, the original's segment
     * flags) and the objects on it; null if the points span less than {@code minHeight} px up and down.
     */
    static Stamp cut(Section s, DocPath p, int a, int e, String name, int minHeight) {
        int n = p.points();
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (int i = a; i <= e; i++) {
            minX = Math.min(minX, p.xs[i]);
            maxX = Math.max(maxX, p.xs[i]);
            minY = Math.min(minY, p.ys[i]);
            maxY = Math.max(maxY, p.ys[i]);
        }
        if (maxY - minY < minHeight) return null;
        boolean lead = a >= 1, tail = e + 1 < n;
        final int T = s.tile;
        int c0 = Math.max(0, Math.floorDiv(minX - (lead ? 48 : 16), T)), c1 = Math.min(s.cols - 1, Math.floorDiv(maxX + (tail ? 48 : 16), T));
        int r0 = Math.max(0, Math.floorDiv(minY - 32, T)), r1 = Math.min(s.rows - 1, Math.floorDiv(maxY + 48, T));
        Editor.Clip c = new Editor.Clip(c1 - c0 + 1, r1 - r0 + 1);
        c.tile = T;
        for (int y = 0; y < c.rows; y++) {
            for (int x = 0; x < c.cols; x++) {
                int k = x + y * c.cols, i = (c0 + x) + (r0 + y) * s.cols;
                c.tiles[k] = s.tiles[i];
                c.flips[k] = s.flips[i];
                c.coll[k] = s.coll[i];
            }
        }
        int left = c0 * T, top = r0 * T, right = (c1 + 1) * T;
        List<int[]> pts = new ArrayList<int[]>(); // {x, y, flags of the segment from it}
        if (lead) pts.add(new int[] {Math.max(left, Math.min(p.xs[a - 1], minX - 40)) - left, p.ys[a] - top, p.segFlags[a - 1]});
        for (int i = a; i <= e; i++) pts.add(new int[] {p.xs[i] - left, p.ys[i] - top, i < p.segFlags.length ? p.segFlags[i] : 0});
        if (tail) pts.add(new int[] {Math.min(right - 1, Math.max(p.xs[e + 1], maxX + 40)) - left, p.ys[e] - top, 0});
        int m = pts.size();
        int[] xs = new int[m], ys = new int[m], f = new int[m - 1];
        for (int i = 0; i < m; i++) {
            xs[i] = pts.get(i)[0];
            ys[i] = pts.get(i)[1];
            if (i < m - 1) f[i] = pts.get(i)[2];
        }
        c.paths.add(new DocPath(1, p.flags, xs, ys, f));
        for (DocObject o : s.objects) {
            if (o.isStart() || o.isGoal() || o.kind == DocObject.SWITCH || o.kind >= 100) continue;
            if (o.x >= left && o.x < right && o.y > top && o.y <= (r1 + 1) * T) {
                DocObject k = o.copy();
                k.x -= left;
                k.y -= top;
                c.objects.add(k);
            }
        }
        return new Stamp(name, c, true);
    }

    /**
     * The first hill or dip of an original path: sloped segments between two flat ones that go at least
     * 16 px up or down and come back to within 4 px of where they began, 64 to 480 px wide (the starter
     * course's slope; not one of the built-in stamps).
     */
    static Stamp hill(Section s, DocPath p, String name) {
        int n = p.points();
        for (int a = 1; a + 1 < n; a++) {
            // flat ground, then up (a hill) or down (a dip)
            if (!level(p, a - 1) || level(p, a) || inverted(p, a)) continue;
            int far = 0;
            for (int e = a + 1; e < n && p.xs[e] - p.xs[a] <= 480; e++) {
                int g = e - 1;
                if (p.xs[e] <= p.xs[g] || inverted(p, g) || g < p.segFlags.length && (p.segFlags[g] & (TileShapes.SEG_RAIL | TileShapes.SEG_CORKSCREW)) != 0) break;
                far = Math.max(far, Math.abs(p.ys[e] - p.ys[a]));
                // back near where it began, with flat ground after it
                if (Math.abs(p.ys[e] - p.ys[a]) <= 4 && far >= 16 && p.xs[e] - p.xs[a] >= 64 && e + 1 < n && level(p, e)) {
                    Stamp st = cut(s, p, a, e, name, 16);
                    if (st != null) return st;
                    break;
                }
            }
        }
        return null;
    }

    /** A segment that is level within 2 px and runs left to right. */
    static boolean level(DocPath p, int seg) {
        return Math.abs(p.ys[seg] - p.ys[seg + 1]) <= 2 && p.xs[seg + 1] > p.xs[seg];
    }

    /** An objects-only stamp of {@code objs} (section px) with a margin. */
    static Stamp objectsOnly(String name, List<DocObject> objs, int margin, int T) {
        if (objs.isEmpty()) return null;
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (DocObject o : objs) {
            int[] bd = Art.bounds(o);
            minX = Math.min(minX, o.x + bd[0]);
            maxX = Math.max(maxX, o.x + bd[2]);
            minY = Math.min(minY, o.y + bd[1]);
            maxY = Math.max(maxY, o.y + bd[3]);
        }
        int c0 = Math.floorDiv(minX - margin, T), r0 = Math.floorDiv(minY - margin, T);
        int c1 = Math.floorDiv(maxX + margin, T), r1 = Math.floorDiv(maxY + margin, T);
        Editor.Clip c = new Editor.Clip(c1 - c0 + 1, r1 - r0 + 1);
        c.tile = T;
        Arrays.fill(c.tiles, -2);
        for (DocObject o : objs) {
            DocObject k = o.copy();
            k.x -= c0 * T;
            k.y -= r0 * T;
            c.objects.add(k);
        }
        return new Stamp(name, c, true);
    }

    static boolean isSpring(DocObject o) {
        int v = o.param(1, 0);
        return o.kind == 37 || o.kind == 1 && v >= 16 && v <= 23;
    }

    static boolean isBoostRing(DocObject o) {
        int v = o.param(1, 0);
        return o.kind == 1 && v >= 32 && v <= 39;
    }

    /** The most springs within a 480 x 480 px window, with the rings among them. */
    static Stamp springChain(Section s) {
        List<DocObject> best = new ArrayList<DocObject>();
        for (DocObject a : s.objects) {
            if (!isSpring(a)) continue;
            List<DocObject> in = new ArrayList<DocObject>();
            for (DocObject b : s.objects) {
                if (isSpring(b) && b.x >= a.x - 40 && b.x <= a.x + 440 && Math.abs(b.y - a.y) <= 240) in.add(b);
            }
            if (in.size() > best.size()) best = in;
        }
        if (best.size() < 2) return null;
        return objectsOnly("SPRING CHAIN", withRings(s, best), 24, s.tile);
    }

    /** The longest run of boost rings (each within 260 px of the one before). */
    static Stamp boostRun(Section s) {
        List<DocObject> rings = new ArrayList<DocObject>();
        for (DocObject o : s.objects) if (isBoostRing(o)) rings.add(o);
        java.util.Collections.sort(rings, (a, b) -> Integer.compare(a.x, b.x));
        List<DocObject> best = new ArrayList<DocObject>(), run = new ArrayList<DocObject>();
        for (DocObject o : rings) {
            if (!run.isEmpty()) {
                DocObject last = run.get(run.size() - 1);
                if (Math.hypot(o.x - last.x, o.y - last.y) > 260) run = new ArrayList<DocObject>();
            }
            run.add(o);
            if (run.size() > best.size()) best = new ArrayList<DocObject>(run);
        }
        if (best.size() < 2) return null;
        return objectsOnly("BOOST RING RUN", withRings(s, best), 24, s.tile);
    }

    /** The first checkpoint with the rings and item boxes near it. */
    static Stamp checkpointArea(Section s) {
        for (DocObject cp : s.objects) {
            if (cp.kind != 26) continue;
            List<DocObject> objs = new ArrayList<DocObject>();
            objs.add(cp);
            for (DocObject o : s.objects) {
                if (o == cp) continue;
                boolean pickup = o.kind == 6;
                if (pickup && Math.abs(o.x - cp.x) <= 160 && o.y >= cp.y - 40 && o.y <= cp.y + 96) objs.add(o);
            }
            return objectsOnly("CHECKPOINT AREA", objs, 16, s.tile);
        }
        return null;
    }

    static List<DocObject> withRings(Section s, List<DocObject> core) {
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (DocObject o : core) {
            minX = Math.min(minX, o.x);
            maxX = Math.max(maxX, o.x);
            minY = Math.min(minY, o.y);
            maxY = Math.max(maxY, o.y);
        }
        List<DocObject> out = new ArrayList<DocObject>(core);
        for (DocObject o : s.objects) {
            if (o.kind == 6 && o.param(1, 0) == 8 && o.x >= minX - 16 && o.x <= maxX + 16 && o.y >= minY - 48 && o.y <= maxY + 16) out.add(o);
        }
        return out;
    }

    // ------------------------------------------------------------------ files

    static List<Object> list(long... v) {
        List<Object> l = new ArrayList<Object>();
        for (long x : v) l.add(x);
        return l;
    }

    /** A stamp as JSON: ids, positions and params only. */
    public static void write(Stamp st, OutputStream out) throws IOException {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("format", FORMAT);
        m.put("version", 1L);
        m.put("name", st.name);
        Editor.Clip c = st.clip;
        if (c.tile != 16) m.put("tile", (long) c.tile);
        m.put("cols", (long) c.cols);
        m.put("rows", (long) c.rows);
        List<Object> cells = new ArrayList<Object>(), shapes = new ArrayList<Object>();
        for (int y = 0; y < c.rows; y++) {
            List<Object> row = new ArrayList<Object>(), srow = new ArrayList<Object>();
            for (int x = 0; x < c.cols; x++) {
                int k = x + y * c.cols, t = c.tiles[k];
                row.add(t < 0 ? (long) t : (long) (t | c.flips[k] << 8));
                srow.add((long) c.coll[k]);
            }
            cells.add(row);
            shapes.add(srow);
        }
        m.put("tiles", cells);
        m.put("shapes", shapes);
        List<Object> objs = new ArrayList<Object>();
        for (DocObject o : c.objects) {
            Map<String, Object> r = new LinkedHashMap<String, Object>();
            r.put("kind", (long) o.kind);
            r.put("x", (long) o.x);
            r.put("y", (long) o.y);
            r.put("activation", (long) o.activation);
            List<Object> p = new ArrayList<Object>();
            for (int v : o.params) p.add((long) v);
            r.put("params", p);
            objs.add(r);
        }
        m.put("objects", objs);
        List<Object> paths = new ArrayList<Object>();
        for (DocPath p : c.paths) {
            Map<String, Object> r = new LinkedHashMap<String, Object>();
            r.put("flags", (long) p.flags);
            List<Object> pts = new ArrayList<Object>();
            for (int i = 0; i < p.points(); i++) pts.add(list(p.xs[i], p.ys[i], i < p.segFlags.length ? p.segFlags[i] : 0));
            r.put("points", pts);
            paths.add(r);
        }
        m.put("paths", paths);
        out.write(Json.write(m).getBytes(UTF8));
    }

    @SuppressWarnings("unchecked")
    public static Stamp read(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) buf.write(b, 0, n);
        try {
            Map<String, Object> m = (Map<String, Object>) Json.parse(new String(buf.toByteArray(), UTF8));
            if (!FORMAT.equals(m.get("format"))) throw new IOException("not a stamp file");
            int cols = num(m.get("cols")), rows = num(m.get("rows"));
            if (cols <= 0 || rows <= 0 || cols * rows > 1 << 20) throw new IOException("bad stamp size");
            Editor.Clip c = new Editor.Clip(cols, rows);
            if (m.get("tile") instanceof Number) c.tile = num(m.get("tile"));
            if (c.tile != 16 && c.tile != 20) throw new IOException("bad stamp tile size " + c.tile);
            List<Object> cells = (List<Object>) m.get("tiles"), shapes = (List<Object>) m.get("shapes");
            for (int y = 0; y < rows; y++) {
                List<Object> row = (List<Object>) cells.get(y), srow = shapes == null ? null : (List<Object>) shapes.get(y);
                for (int x = 0; x < cols; x++) {
                    int k = x + y * cols, v = num(row.get(x));
                    c.tiles[k] = v < 0 ? v : v & 0xFF;
                    c.flips[k] = v < 0 ? 0 : (v >> 8) & 0xFF;
                    c.coll[k] = srow == null ? 0 : num(srow.get(x));
                }
            }
            for (Object o : (List<Object>) m.get("objects")) {
                Map<String, Object> r = (Map<String, Object>) o;
                List<Object> p = (List<Object>) r.get("params");
                int[] params = new int[p == null ? 0 : p.size()];
                for (int i = 0; i < params.length; i++) params[i] = num(p.get(i));
                DocObject d = new DocObject(num(r.get("kind")), num(r.get("x")), num(r.get("y")), params);
                d.activation = r.get("activation") == null ? 0 : num(r.get("activation"));
                c.objects.add(d);
            }
            int id = 1;
            for (Object o : (List<Object>) m.get("paths")) {
                Map<String, Object> r = (Map<String, Object>) o;
                List<Object> pts = (List<Object>) r.get("points");
                int k = pts.size();
                if (k < 2) continue;
                int[] xs = new int[k], ys = new int[k], f = new int[k - 1];
                for (int i = 0; i < k; i++) {
                    List<Object> q = (List<Object>) pts.get(i);
                    xs[i] = num(q.get(0));
                    ys[i] = num(q.get(1));
                    if (i < k - 1) f[i] = q.size() > 2 ? num(q.get(2)) : 0;
                }
                c.paths.add(new DocPath(id++, num(r.get("flags")), xs, ys, f));
            }
            Object name = m.get("name");
            return new Stamp(name instanceof String ? (String) name : "STAMP", c, false);
        } catch (RuntimeException e) {
            throw new IOException("bad stamp file: " + e);
        }
    }

    static int num(Object o) {
        return ((Number) o).intValue();
    }

    /** A file name for a stamp name. */
    public static String fileName(String name) {
        String base = name.replaceAll("[^A-Za-z0-9]+", "-").toLowerCase(Locale.ROOT).replaceAll("^-+|-+$", "");
        return (base.isEmpty() ? "stamp" : base) + SUFFIX;
    }

    /** Saves a stamp into a folder (replacing one of the same name). */
    public static File save(File dir, Stamp st) throws IOException {
        dir.mkdirs();
        File f = new File(dir, fileName(st.name));
        try (OutputStream out = new FileOutputStream(f)) {
            write(st, out);
        }
        return f;
    }

    /** The player's stamps in a folder, by name. */
    public static List<Stamp> load(File dir) {
        List<Stamp> out = new ArrayList<Stamp>();
        File[] fs = dir.listFiles((d, n) -> n.endsWith(SUFFIX));
        if (fs == null) return out;
        Arrays.sort(fs);
        for (File f : fs) {
            try (InputStream in = new FileInputStream(f)) {
                out.add(read(in));
            } catch (IOException e) {
                // a broken file: skipped
            }
        }
        return out;
    }

    /** Deletes a player's stamp file. */
    public static boolean delete(File dir, Stamp st) {
        return new File(dir, fileName(st.name)).delete();
    }
}
