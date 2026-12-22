package unleashed.editor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.Json;
import unleashed.advance.stage.StageDescription;

/**
 * Reads and writes stage documents as stage descriptions (docs/STAGE-FORMAT.md, version 1),
 * through the reference code in {@code unleashed.advance.stage} ({@link StageDescription},
 * {@link Json}). A section that imports an original level is written as the import plus its edits
 * ({@code tileEdits}, {@code collisionEdits}, {@code removeObjects}, {@code removePaths}); its
 * objects and paths are written out only once they were changed or added to (the format has no
 * "add" lists). Painted ground is written as collision code 0 plus ground paths ({@link Ground},
 * ids from {@link DocPath#GENERATED_ID}), with the painted shapes beside them in the editor's own
 * field {@code "editorShapes": [[col, row, shape], ...]}, which other readers ignore. Sections also
 * carry the editor's {@code "name"}.
 */
public final class DocFormat {
    private DocFormat() {}

    private static final Charset UTF8 = Charset.forName("UTF-8");

    /** The format written: "unleashed-stage" version 1. */
    public static final String NAME = StageDescription.FORMAT + " v" + StageDescription.VERSION;

    public static void write(StageDoc doc, OutputStream out) throws IOException {
        out.write(Json.write(toMap(doc, false)).getBytes(UTF8));
    }

    public static StageDoc read(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) buf.write(b, 0, n);
        Object root;
        try {
            root = Json.parse(new String(buf.toByteArray(), UTF8));
        } catch (RuntimeException e) {
            throw new IOException("not a stage file: " + e.getMessage());
        }
        if (!(root instanceof Map)) throw new IOException("not a stage file");
        try {
            return fromMap(cast(root));
        } catch (IllegalArgumentException | ClassCastException | IndexOutOfBoundsException e) {
            throw new IOException("bad stage file: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> cast(Object o) {
        return (Map<String, Object>) o;
    }

    private static List<Object> list(long... v) {
        List<Object> l = new ArrayList<Object>();
        for (long x : v) l.add(x);
        return l;
    }

    private static List<Object> cells(int[] tiles, int[] flips, int cols, int rows) {
        List<Object> out = new ArrayList<Object>();
        for (int y = 0; y < rows; y++) {
            List<Object> row = new ArrayList<Object>();
            for (int x = 0; x < cols; x++) {
                int t = tiles[x + y * cols];
                row.add(t < 0 ? -1L : (long) (t | flips[x + y * cols] << 8));
            }
            out.add(row);
        }
        return out;
    }

    private static Map<String, Object> object(DocObject o) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("kind", (long) o.kind);
        m.put("id", (long) o.id);
        m.put("x", (long) o.x);
        m.put("y", (long) o.y);
        m.put("activation", (long) o.activation);
        List<Object> p = new ArrayList<Object>();
        for (int v : o.params) p.add((long) v);
        m.put("params", p);
        return m;
    }

    private static Map<String, Object> path(DocPath p) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("id", (long) p.id);
        m.put("flags", (long) p.flags);
        if (p.id >= DocPath.GENERATED_ID) m.put("note", "painted ground (editor)");
        List<Object> pts = new ArrayList<Object>();
        for (int i = 0; i < p.points(); i++) pts.add(list(p.xs[i], p.ys[i], i < p.segFlags.length ? p.segFlags[i] : 0));
        m.put("points", pts);
        return m;
    }

    /**
     * How {@code now} differs from {@code base} as removals and additions (format version 2): the
     * base entries kept are matched in order; the others are removed (their ids go to {@code removed})
     * and every entry of {@code now} that isn't a kept base entry goes to {@code added}. Returns false
     * if the kept ones changed their order (then the list is written in full).
     */
    private static boolean diffObjects(List<DocObject> now, List<DocObject> base, List<Object> removed, List<DocObject> added) {
        boolean[] kept = new boolean[now.size()];
        int j = 0;
        for (DocObject b : base) {
            int k = j;
            while (k < now.size() && !now.get(k).sameAs(b)) k++;
            if (k < now.size()) {
                kept[k] = true;
                j = k + 1;
            } else {
                removed.add((long) b.id);
            }
        }
        for (int i = 0; i < now.size(); i++) {
            if (kept[i]) continue;
            // an added entry before a kept one would come out after it: only a change of order
            for (int k = i + 1; k < now.size(); k++) if (kept[k]) return false;
            added.add(now.get(i));
        }
        // an id added must not clash with a base id that stays (ids are matched by removeObjects)
        java.util.Set<Integer> stay = new java.util.HashSet<Integer>();
        for (int i = 0; i < now.size(); i++) if (kept[i]) stay.add(now.get(i).id);
        for (DocObject a : added) if (stay.contains(a.id)) return false;
        return true;
    }

    private static boolean diffPaths(List<DocPath> now, List<DocPath> base, List<Object> removed, List<DocPath> added) {
        boolean[] kept = new boolean[now.size()];
        int j = 0;
        for (DocPath b : base) {
            int k = j;
            while (k < now.size() && !now.get(k).sameAs(b)) k++;
            if (k < now.size()) {
                kept[k] = true;
                j = k + 1;
            } else {
                removed.add((long) b.id);
            }
        }
        java.util.Set<Integer> stay = new java.util.HashSet<Integer>();
        for (int i = 0; i < now.size(); i++) if (kept[i]) stay.add(now.get(i).id);
        for (int i = 0; i < now.size(); i++) {
            if (kept[i]) continue;
            for (int k = i + 1; k < now.size(); k++) if (kept[k]) return false;
            if (stay.contains(now.get(i).id)) return false;
            added.add(now.get(i));
        }
        return true;
    }

    /** True if this build's {@link StageDescription} reads version 2 (addObjects / addPaths). */
    static final boolean HAVE_V2 = StageDescription.VERSION >= 2;

    /**
     * The document as a stage description. {@code full}: every section with all its data (for
     * building); otherwise imports are written as imports plus edits (for files).
     */
    public static Map<String, Object> toMap(StageDoc doc, boolean full) {
        StageDoc.use(doc.variant); // the painted tile ground is learned from the stage's own build
        doc.normalize();
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("format", StageDescription.FORMAT);
        // 1, raised to 2 below if a section uses addObjects / addPaths; 3 for the 240x320 build's stages (the "game" field)
        boolean mobile = doc.variant == GameVariant.MOBILE;
        root.put("version", mobile ? 3L : 1L);
        if (mobile) root.put("game", doc.variant.descriptionName());
        root.put("name", doc.name == null ? "" : doc.name);
        if (doc.music >= 0) root.put("music", (long) doc.music);
        if (doc.javaLevel >= 0) root.put("javaLevel", (long) doc.javaLevel); // the editor's own field: the Java port's level it plays as
        root.put("tileset", (long) doc.tileset);
        boolean anyImport = false;
        for (Section s : doc.sections) anyImport |= s.imported != null;
        int firstImport = -1;
        for (Section s : doc.sections) if (s.imported != null && firstImport < 0) firstImport = s.imported.level;
        if (full || !anyImport || !doc.backgroundUnchanged() || doc.bgFrom != firstImport) {
            Map<String, Object> bg = new LinkedHashMap<String, Object>();
            bg.put("cols", (long) doc.bgCols);
            bg.put("rows", (long) doc.bgRows);
            bg.put("tiles", cells(doc.bgTiles, doc.bgFlips, doc.bgCols, doc.bgRows));
            root.put("background", bg);
        }
        List<Object> secs = new ArrayList<Object>();
        for (Section s : doc.sections) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("id", s.id);
            if (s.name != null) m.put("name", s.name);
            m.put("at", list(s.ox, s.oy));
            List<DocPath> painted = Ground.paths(s, doc);
            List<DocObject> objs = new ArrayList<DocObject>();
            List<Object> switches = new ArrayList<Object>();
            for (DocObject o : s.objects) {
                if (o.kind == DocObject.SWITCH) {
                    Map<String, Object> w = new LinkedHashMap<String, Object>();
                    w.put("x", (long) o.x);
                    w.put("y", (long) o.y);
                    w.put("w", (long) o.param(0, 16));
                    w.put("h", (long) o.param(1, 80));
                    w.put("right", (long) o.param(2, 0));
                    w.put("left", (long) o.param(3, 0));
                    w.put("grounded", (long) o.param(4, 0));
                    switches.add(w);
                } else {
                    objs.add(o);
                }
            }
            Section.Imported imp = s.imported;
            if (imp != null) {
                // also when building: the import gives the stage its level (dialogs, palette); the fields below replace its data
                Map<String, Object> im = new LinkedHashMap<String, Object>();
                im.put("level", (long) imp.level);
                m.put("import", im);
            }
            if (imp != null && !full) {
                List<Object> tileEdits = new ArrayList<Object>(), collEdits = new ArrayList<Object>();
                for (int y = 0; y < s.rows; y++) {
                    for (int x = 0; x < s.cols; x++) {
                        int i = x + y * s.cols;
                        if (s.tiles[i] != imp.tiles[i] || s.tiles[i] >= 0 && s.flips[i] != imp.flips[i]) {
                            tileEdits.add(list(x, y, s.tiles[i] < 0 ? -1 : s.tiles[i] | s.flips[i] << 8));
                        }
                        if (Shapes.code(s.coll[i]) != Shapes.code(imp.coll[i])) collEdits.add(list(x, y, Shapes.code(s.coll[i])));
                    }
                }
                m.put("tileEdits", tileEdits);
                m.put("collisionEdits", collEdits);
                List<Object> removed = new ArrayList<Object>();
                List<DocObject> added = new ArrayList<DocObject>();
                if (diffObjects(objs, imp.objects, removed, added) && (added.isEmpty() || HAVE_V2)) {
                    m.put("removeObjects", removed);
                    if (!added.isEmpty()) {
                        List<Object> al = new ArrayList<Object>();
                        for (DocObject o : added) al.add(object(o));
                        m.put("addObjects", al);
                        if (!mobile) root.put("version", 2L);
                    }
                } else {
                    List<Object> ol = new ArrayList<Object>();
                    for (DocObject o : objs) ol.add(object(o));
                    m.put("objects", ol);
                }
                List<Object> removedPaths = new ArrayList<Object>();
                List<DocPath> addedPaths = new ArrayList<DocPath>();
                if (diffPaths(s.paths, imp.paths, removedPaths, addedPaths) && (addedPaths.isEmpty() && painted.isEmpty() || HAVE_V2)) {
                    m.put("removePaths", removedPaths);
                    addedPaths.addAll(painted);
                    if (!addedPaths.isEmpty()) {
                        List<Object> al = new ArrayList<Object>();
                        for (DocPath p : addedPaths) al.add(path(p));
                        m.put("addPaths", al);
                        if (!mobile) root.put("version", 2L);
                    }
                } else {
                    List<Object> pl = new ArrayList<Object>();
                    for (DocPath p : s.paths) pl.add(path(p));
                    for (DocPath p : painted) pl.add(path(p));
                    m.put("paths", pl);
                }
            } else {
                m.put("cols", (long) s.cols);
                m.put("rows", (long) s.rows);
                m.put("tiles", cells(s.tiles, s.flips, s.cols, s.rows));
                List<Object> coll = new ArrayList<Object>();
                for (int y = 0; y < s.rows; y++) {
                    List<Object> row = new ArrayList<Object>();
                    for (int x = 0; x < s.cols; x++) row.add((long) Shapes.code(s.coll[x + y * s.cols]));
                    coll.add(row);
                }
                m.put("collision", coll);
                List<Object> pl = new ArrayList<Object>();
                for (DocPath p : s.paths) pl.add(path(p));
                for (DocPath p : painted) pl.add(path(p));
                m.put("paths", pl);
                List<Object> ol = new ArrayList<Object>();
                for (DocObject o : objs) ol.add(object(o));
                m.put("objects", ol);
            }
            m.put("layerSwitches", switches);
            List<Object> shapes = new ArrayList<Object>();
            for (int i = 0; i < s.coll.length; i++) if (Shapes.painted(s.coll[i])) shapes.add(list(i % s.cols, i / s.cols, s.coll[i]));
            if (!shapes.isEmpty()) m.put("editorShapes", shapes);
            secs.add(m);
        }
        root.put("sections", secs);
        return root;
    }

    /** Largest section side in tiles (the Redux build's 32767 px limit at 16 px). */
    static final int MAX_CELLS = 2048;

    /**
     * Refuses malformed sections with a message, before the reference reader sees them: sizes, rows of
     * the wrong length, tile and collision values out of range, edits outside the section, an import
     * of a level that isn't a day stage of the stage's build.
     */
    @SuppressWarnings("unchecked")
    static void check(Map<String, Object> root, GameVariant build) throws IOException {
        Object so = root.get("sections");
        if (!(so instanceof List) || ((List<Object>) so).isEmpty()) throw new IOException("no sections");
        int k = 0;
        for (Object o : (List<Object>) so) {
            k++;
            if (!(o instanceof Map)) throw new IOException("section " + k + " is not an object");
            Map<String, Object> m = (Map<String, Object>) o;
            String where = "section " + k + ": ";
            int cols = -1, rows = -1;
            Object imp = m.get("import");
            if (imp instanceof Map) {
                Object lv = ((Map<String, Object>) imp).get("level");
                if (!(lv instanceof Number)) throw new IOException(where + "import without a level");
                int level = ((Number) lv).intValue();
                if (!build.isDayStage(level)) {
                    throw new IOException(where + "level " + level + " is not a day stage of the " + build.descriptionName() + " game (only day stages can be edited)");
                }
            } else if (imp != null) {
                throw new IOException(where + "bad import");
            }
            Object at = m.get("at");
            if (at != null) {
                if (!(at instanceof List) || ((List<Object>) at).size() != 2 || !(((List<Object>) at).get(0) instanceof Number)
                        || !(((List<Object>) at).get(1) instanceof Number)) {
                    throw new IOException(where + "\"at\" must be [col, row]");
                }
                int ax = ((Number) ((List<Object>) at).get(0)).intValue(), ay = ((Number) ((List<Object>) at).get(1)).intValue();
                if (ax < 0 || ay < 0 || ax > MAX_CELLS * 8 || ay > MAX_CELLS * 8) throw new IOException(where + "\"at\" " + ax + "," + ay + " must be 0 or more");
            }
            for (String key : new String[] {"objects", "addObjects"}) {
                Object g = m.get(key);
                if (g == null) continue;
                if (!(g instanceof List)) throw new IOException(where + key + " must be a list");
                int i = 0;
                for (Object e : (List<Object>) g) {
                    if (!(e instanceof Map)) throw new IOException(where + key + " " + i + " is not an object");
                    Map<String, Object> r = (Map<String, Object>) e;
                    for (String f : new String[] {"kind", "x", "y"}) {
                        if (!(r.get(f) instanceof Number)) throw new IOException(where + key + " " + i + " has no " + f);
                    }
                    i++;
                }
            }
            for (String key : new String[] {"cols", "rows"}) {
                Object v = m.get(key);
                if (v == null) continue;
                if (!(v instanceof Number) || ((Number) v).intValue() < 1 || ((Number) v).intValue() > MAX_CELLS) {
                    throw new IOException(where + key + " must be 1 to " + MAX_CELLS + " (is " + v + ")");
                }
                if (key.equals("cols")) cols = ((Number) v).intValue();
                else rows = ((Number) v).intValue();
            }
            if (imp == null && (cols < 0 || rows < 0)) throw new IOException(where + "needs cols and rows (or an import)");
            for (String key : new String[] {"tiles", "collision"}) {
                Object g = m.get(key);
                if (g == null) continue;
                if (cols < 0 || rows < 0) throw new IOException(where + key + " without cols and rows");
                if (!(g instanceof List) || ((List<Object>) g).size() != rows) throw new IOException(where + key + " must have " + rows + " rows");
                int y = 0;
                for (Object r : (List<Object>) g) {
                    if (!(r instanceof List) || ((List<Object>) r).size() != cols) {
                        throw new IOException(where + key + " row " + y + " must have " + cols + " cells");
                    }
                    for (Object c : (List<Object>) r) {
                        if (!(c instanceof Number)) throw new IOException(where + key + " row " + y + " has a cell that is not a number");
                        int v = ((Number) c).intValue();
                        if (key.equals("tiles") ? !validTile(v) : v < 0 || v > 3) {
                            throw new IOException(where + key + " row " + y + " has the bad value " + v
                                    + (key.equals("tiles") ? " (-1, or a tile id 0-254 plus flips 0-7 << 8)" : " (collision codes are 0, 1, 2; 3 counts as 0)"));
                        }
                    }
                    y++;
                }
            }
            for (String key : new String[] {"tileEdits", "collisionEdits"}) {
                Object g = m.get(key);
                if (g == null) continue;
                if (!(g instanceof List)) throw new IOException(where + key + " must be a list");
                for (Object e : (List<Object>) g) {
                    if (!(e instanceof List) || ((List<Object>) e).size() != 3) throw new IOException(where + key + " entries are [col, row, value]");
                    List<Object> l = (List<Object>) e;
                    for (Object n : l) if (!(n instanceof Number)) throw new IOException(where + key + " entries are numbers");
                    int x = ((Number) l.get(0)).intValue(), y = ((Number) l.get(1)).intValue(), v = ((Number) l.get(2)).intValue();
                    if (x < 0 || y < 0 || x >= MAX_CELLS || y >= MAX_CELLS || cols > 0 && x >= cols || rows > 0 && y >= rows) {
                        throw new IOException(where + key + " cell " + x + "," + y + " is outside the section"
                                + (cols > 0 ? " (" + cols + " x " + rows + " cells)" : ""));
                    }
                    if (key.equals("tileEdits") ? !validTile(v) : v < 0 || v > 3) {
                        throw new IOException(where + key + " cell " + x + "," + y + " has the bad value " + v
                                + (key.equals("tileEdits") ? " (-1, or a tile id 0-254 plus flips 0-7 << 8)" : " (collision codes are 0, 1, 2; 3 counts as 0)"));
                    }
                }
            }
        }
    }

    private static boolean validTile(int v) {
        return v == -1 || v >= 0 && (v & 0xFF) <= 254 && (v >> 8) <= 7;
    }

    @SuppressWarnings("unchecked")
    static StageDoc fromMap(Map<String, Object> root) throws IOException {
        GameVariant build = GameVariant.fromDescriptionName(root.get("game") instanceof String ? (String) root.get("game") : null);
        try {
            StageDoc.use(build);
        } catch (IllegalStateException e) {
            throw new IOException(e.getMessage());
        }
        check(root, build);
        List<StageDescription.Sec> resolved = StageDescription.sections(root);
        List<Object> raw = (List<Object>) root.get("sections");
        for (int a = 0; a < resolved.size(); a++) {
            for (int b = a + 1; b < resolved.size(); b++) {
                StageDescription.Sec p = resolved.get(a), q = resolved.get(b);
                if (p.atX < q.atX + q.cols && q.atX < p.atX + p.cols && p.atY < q.atY + q.rows && q.atY < p.atY + p.rows) {
                    throw new IOException("sections " + (a + 1) + " and " + (b + 1) + " overlap (sections may not overlap)");
                }
            }
        }
        StageDoc doc = new StageDoc();
        doc.setVariant(build);
        Object name = root.get("name");
        doc.name = name instanceof String ? (String) name : "Stage";
        doc.music = root.get("music") instanceof Number ? ((Number) root.get("music")).intValue() : -1;
        doc.javaLevel = root.get("javaLevel") instanceof Number ? ((Number) root.get("javaLevel")).intValue() : -1;
        int firstImport = -1;
        for (StageDescription.Sec s : resolved) if (s.imported != null && firstImport < 0) firstImport = s.imported.levelIndex;
        if (root.get("tileset") instanceof Number) doc.tileset = ((Number) root.get("tileset")).intValue();
        else if (firstImport >= 0) doc.tileset = StageDoc.level(doc.variant, firstImport).tileset;
        for (int k = 0; k < resolved.size(); k++) {
            StageDescription.Sec r = resolved.get(k);
            Map<String, Object> m = (Map<String, Object>) raw.get(k);
            String id = r.id != null ? r.id : "section-" + (k + 1);
            Object nm = m.get("name");
            Section s = doc.newSection(id, nm instanceof String ? (String) nm : id.toUpperCase(java.util.Locale.ROOT), r.cols, r.rows);
            s.ox = r.atX;
            s.oy = r.atY;
            if (r.imported != null) s.imported = StageDoc.importSection(doc.variant, id, s.name, r.imported.levelIndex).imported;
            for (int y = 0; y < s.rows; y++) {
                for (int x = 0; x < s.cols; x++) {
                    int c = r.tiles[y][x];
                    s.tiles[x + y * s.cols] = c < 0 ? -1 : c & 0xFF;
                    s.flips[x + y * s.cols] = c < 0 ? 0 : (c >> 8) & 0xFF;
                    int code = r.coll[y][x];
                    s.coll[x + y * s.cols] = code == 1 ? Shapes.SOLID : code == 2 ? Shapes.DEADLY : Shapes.EMPTY;
                }
            }
            for (short[] rec : r.objects) s.objects.add(DocObject.fromRecord(rec));
            for (int[] w : r.switches) {
                DocObject o = new DocObject(DocObject.SWITCH, w[0], w[1], new int[] {w[2], w[3], w[4], w[5], w[6]});
                o.id = s.nextObjectId();
                s.objects.add(o);
            }
            for (int[][] p : r.paths) {
                DocPath dp = DocPath.fromResolved(p);
                if (dp.id < DocPath.GENERATED_ID) s.paths.add(dp);
            }
            Object shapes = m.get("editorShapes");
            if (shapes instanceof List) {
                for (Object o : (List<Object>) shapes) {
                    List<Object> e = (List<Object>) o;
                    int x = ((Number) e.get(0)).intValue(), y = ((Number) e.get(1)).intValue(), sh = ((Number) e.get(2)).intValue();
                    if (s.inside(x, y) && Shapes.painted(sh)) s.coll[x + y * s.cols] = sh;
                }
            }
            doc.sections.add(s);
        }
        Object bg = root.get("background");
        if (bg instanceof Map) {
            Map<String, Object> b = (Map<String, Object>) bg;
            doc.bgCols = ((Number) b.get("cols")).intValue();
            doc.bgRows = ((Number) b.get("rows")).intValue();
            doc.bgTiles = new int[doc.bgCols * doc.bgRows];
            doc.bgFlips = new int[doc.bgCols * doc.bgRows];
            java.util.Arrays.fill(doc.bgTiles, -1);
            List<Object> rows = (List<Object>) b.get("tiles");
            for (int y = 0; y < Math.min(doc.bgRows, rows.size()); y++) {
                List<Object> row = (List<Object>) rows.get(y);
                for (int x = 0; x < Math.min(doc.bgCols, row.size()); x++) {
                    int c = ((Number) row.get(x)).intValue();
                    doc.bgTiles[x + y * doc.bgCols] = c < 0 ? -1 : c & 0xFF;
                    doc.bgFlips[x + y * doc.bgCols] = c < 0 ? 0 : (c >> 8) & 0xFF;
                }
            }
            doc.bgFrom = -1;
        } else if (firstImport >= 0) {
            doc.setBackground(StageDoc.level(doc.variant, firstImport), true);
        } else {
            throw new IOException("no background and no imported level");
        }
        return doc;
    }
}
