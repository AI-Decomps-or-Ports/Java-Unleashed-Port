package unleashed.editor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Reads and writes stage documents. {@link #V1} is the editor's own JSON format ("format":
 * "unleashed-stage", "version": 1, written up in docs/EDITOR.md). When the Advance 2 Redux side
 * publishes its stage description format (docs/STAGE-FORMAT.md in Unleashed-Advance-2-Redux), it
 * gets its own implementation here and the editors pick by file.
 *
 * <p>A file holds only ids, positions and params: tile ids, flip bits, collision shape codes,
 * object kinds with their params, path points with their flags, names. No pixels, sprites or
 * level bytes (EditorFileTest checks this).
 */
public interface DocFormat {
    String name();

    void write(StageDoc doc, OutputStream out) throws IOException;

    StageDoc read(InputStream in) throws IOException;

    /** The current format. */
    DocFormat V1 = new JsonV1();

    /** Reads any format this build knows. */
    static StageDoc readAny(InputStream in) throws IOException {
        return V1.read(in);
    }

    /** Format "unleashed-stage" version 1. */
    final class JsonV1 implements DocFormat {
        public static final String FORMAT = "unleashed-stage";
        public static final int VERSION = 1;
        private static final Charset UTF8 = Charset.forName("UTF-8");

        @Override
        public String name() {
            return FORMAT + " v" + VERSION;
        }

        @Override
        public void write(StageDoc d, OutputStream out) throws IOException {
            StringBuilder b = new StringBuilder();
            b.append("{\n  \"format\": \"").append(FORMAT).append("\",\n  \"version\": ").append(VERSION).append(",\n");
            b.append("  \"name\": ").append(Json.quote(d.name == null ? "" : d.name)).append(",\n");
            b.append("  \"sourceLevel\": ").append(d.sourceLevel).append(",\n");
            b.append("  \"tileset\": ").append(d.tileset).append(",\n");
            b.append("  \"background\": {\"cols\": ").append(d.bgCols).append(", \"rows\": ").append(d.bgRows).append(",\n");
            grid(b, "tiles", d.bgTiles, d.bgCols, d.bgRows, "    ");
            b.append(",\n");
            grid(b, "flips", d.bgFlips, d.bgCols, d.bgRows, "    ");
            b.append("},\n  \"sections\": [");
            for (int si = 0; si < d.sections.size(); si++) {
                Section s = d.sections.get(si);
                b.append(si == 0 ? "\n" : ",\n");
                b.append("   {\"name\": ").append(Json.quote(s.name == null ? "" : s.name));
                b.append(", \"x\": ").append(s.ox).append(", \"y\": ").append(s.oy);
                b.append(", \"cols\": ").append(s.cols).append(", \"rows\": ").append(s.rows).append(",\n");
                grid(b, "tiles", s.tiles, s.cols, s.rows, "    ");
                b.append(",\n");
                grid(b, "flips", s.flips, s.cols, s.rows, "    ");
                b.append(",\n");
                grid(b, "collision", s.coll, s.cols, s.rows, "    ");
                b.append(",\n    \"objects\": [");
                for (int k = 0; k < s.objects.size(); k++) {
                    DocObject o = s.objects.get(k);
                    b.append(k == 0 ? "\n" : ",\n").append("      {\"kind\": \"").append(o.kind.name()).append('"');
                    b.append(", \"x\": ").append(o.x).append(", \"y\": ").append(o.y);
                    b.append(", \"type\": ").append(o.type).append(", \"sprite\": ").append(o.sprite).append(", \"anim\": ").append(o.anim);
                    b.append(", \"flip\": ").append(o.flip ? 1 : 0).append(", \"id\": ").append(o.id).append(", \"params\": ");
                    ints(b, o.params);
                    b.append('}');
                }
                b.append(s.objects.isEmpty() ? "]" : "\n    ]");
                b.append(",\n    \"paths\": [");
                for (int k = 0; k < s.paths.size(); k++) {
                    DocPath p = s.paths.get(k);
                    b.append(k == 0 ? "\n" : ",\n").append("      {\"id\": ").append(p.id).append(", \"flags\": ").append(p.flags).append(", \"points\": [");
                    for (int v = 0; v < p.points(); v++) {
                        b.append(v == 0 ? "" : ", ").append('[').append(p.xs[v]).append(", ").append(p.ys[v]);
                        if (v < p.points() - 1) b.append(", ").append(p.segFlags[v]);
                        b.append(']');
                    }
                    b.append("]}");
                }
                b.append(s.paths.isEmpty() ? "]" : "\n    ]");
                b.append('}');
            }
            b.append("\n  ]\n}\n");
            out.write(b.toString().getBytes(UTF8));
        }

        private static void grid(StringBuilder b, String key, int[] v, int cols, int rows, String indent) {
            b.append(indent).append('"').append(key).append("\": [");
            for (int y = 0; y < rows; y++) {
                b.append(y == 0 ? "\n" : ",\n").append(indent).append("  [");
                for (int x = 0; x < cols; x++) {
                    if (x > 0) b.append(',');
                    b.append(v[x + y * cols]);
                }
                b.append(']');
            }
            b.append(rows == 0 ? "]" : "\n" + indent + "]");
        }

        private static void ints(StringBuilder b, int[] v) {
            b.append('[');
            for (int i = 0; i < v.length; i++) b.append(i == 0 ? "" : ", ").append(v[i]);
            b.append(']');
        }

        @Override
        public StageDoc read(InputStream in) throws IOException {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[16384];
            int n;
            while ((n = in.read(chunk)) > 0) buf.write(chunk, 0, n);
            Object root = Json.parse(new String(buf.toByteArray(), UTF8));
            if (!(root instanceof Map)) throw new IOException("not a stage file");
            Map<?, ?> m = (Map<?, ?>) root;
            if (!FORMAT.equals(m.get("format"))) throw new IOException("not an " + FORMAT + " file");
            int version = num(m, "version");
            if (version > VERSION) {
                throw new IOException(String.format(Locale.ROOT, "stage file version %d is newer than this editor (%d): update the app", version, VERSION));
            }
            StageDoc d = new StageDoc();
            d.name = str(m, "name");
            d.sourceLevel = num(m, "sourceLevel");
            d.tileset = num(m, "tileset");
            Map<?, ?> bg = (Map<?, ?>) m.get("background");
            d.bgCols = num(bg, "cols");
            d.bgRows = num(bg, "rows");
            d.bgTiles = grid(bg, "tiles", d.bgCols, d.bgRows, -1);
            d.bgFlips = grid(bg, "flips", d.bgCols, d.bgRows, 0);
            for (Object so : (List<?>) m.get("sections")) {
                Map<?, ?> sm = (Map<?, ?>) so;
                Section s = new Section(str(sm, "name"), num(sm, "cols"), num(sm, "rows"));
                s.ox = num(sm, "x");
                s.oy = num(sm, "y");
                System.arraycopy(grid(sm, "tiles", s.cols, s.rows, -1), 0, s.tiles, 0, s.tiles.length);
                System.arraycopy(grid(sm, "flips", s.cols, s.rows, 0), 0, s.flips, 0, s.flips.length);
                System.arraycopy(grid(sm, "collision", s.cols, s.rows, 0), 0, s.coll, 0, s.coll.length);
                for (Object oo : list(sm, "objects")) {
                    Map<?, ?> om = (Map<?, ?>) oo;
                    Kind kind;
                    try {
                        kind = Kind.valueOf(str(om, "kind"));
                    } catch (IllegalArgumentException e) {
                        throw new IOException("unknown object kind " + om.get("kind"));
                    }
                    DocObject o = new DocObject(kind, num(om, "x"), num(om, "y"), num(om, "type"), ints((List<?>) om.get("params")));
                    o.sprite = opt(om, "sprite", -1);
                    o.anim = opt(om, "anim", -1);
                    o.flip = opt(om, "flip", 0) != 0;
                    o.id = opt(om, "id", -1);
                    s.objects.add(o);
                }
                for (Object po : list(sm, "paths")) {
                    Map<?, ?> pm = (Map<?, ?>) po;
                    List<?> pts = (List<?>) pm.get("points");
                    int np = pts.size();
                    int[] xs = new int[np], ys = new int[np], f = new int[Math.max(0, np - 1)];
                    for (int k = 0; k < np; k++) {
                        int[] pt = ints((List<?>) pts.get(k));
                        xs[k] = pt[0];
                        ys[k] = pt[1];
                        if (k < np - 1) f[k] = pt.length > 2 ? pt[2] : 0;
                    }
                    s.paths.add(new DocPath(num(pm, "id"), num(pm, "flags"), xs, ys, f));
                }
                d.sections.add(s);
            }
            return d;
        }

        private static List<?> list(Map<?, ?> m, String k) {
            Object v = m.get(k);
            return v instanceof List ? (List<?>) v : java.util.Collections.emptyList();
        }

        private static int num(Map<?, ?> m, String k) throws IOException {
            Object v = m == null ? null : m.get(k);
            if (!(v instanceof Number)) throw new IOException("stage file: \"" + k + "\" missing");
            return ((Number) v).intValue();
        }

        private static int opt(Map<?, ?> m, String k, int otherwise) {
            Object v = m.get(k);
            return v instanceof Number ? ((Number) v).intValue() : otherwise;
        }

        private static String str(Map<?, ?> m, String k) {
            Object v = m.get(k);
            return v == null ? "" : v.toString();
        }

        private static int[] ints(List<?> l) {
            int[] r = new int[l == null ? 0 : l.size()];
            for (int i = 0; i < r.length; i++) r[i] = ((Number) l.get(i)).intValue();
            return r;
        }

        private static int[] grid(Map<?, ?> m, String key, int cols, int rows, int fill) throws IOException {
            int[] out = new int[cols * rows];
            java.util.Arrays.fill(out, fill);
            Object v = m.get(key);
            if (v == null) return out;
            List<?> rl = (List<?>) v;
            if (rl.size() != rows) throw new IOException("stage file: \"" + key + "\" has " + rl.size() + " rows, not " + rows);
            for (int y = 0; y < rows; y++) {
                List<?> row = (List<?>) rl.get(y);
                if (row.size() != cols) throw new IOException("stage file: a \"" + key + "\" row has " + row.size() + " cells, not " + cols);
                for (int x = 0; x < cols; x++) out[x + y * cols] = ((Number) row.get(x)).intValue();
            }
            return out;
        }
    }
}
