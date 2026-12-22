package unleashed.editor;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;
import unleashed.advance.stage.GameData;

/**
 * The pictures of the 240x320 build's 3D objects (pillars 107 / 109, the toppling column 108) for a .uastage file's
 * sprite animations: the Java side of the Redux tools' m3g.py / m3gframes.py, the same steps in the same order
 * (M3G meshes from the player's own jar, the game's parallel camera, its transforms, nearest texels with the
 * texture's own colours, back faces culled, a depth test), so the phone gets the same pictures as the PC build.
 */
final class M3gFrames {
    private M3gFrames() {}

    static final int PILLAR_STEP = 4; // degrees per pillar picture (unleashed_stages.c UA_PILLAR_STEP)
    static final int FALL_STEP = 5;   // the column's degrees per 62 ms tick

    /** {kind, anim, model, texture, scale, axis, translation before the scale (or null)}: m3gframes.py's MODELS */
    private static final Object[][] MODELS = {
        {107, 0, "/ZhuZi.m3g", "/ZhuZi2.png", 2.5, new double[] {0, -1, 0}, null},
        {107, 1, "/ZhuZI_Mirror.m3g", "/ZhuZi2.png", 2.5, new double[] {0, -1, 0}, null},
        {109, 0, "/zhonglou.m3g", "/zhonglou.png", 3.2, new double[] {0, -1, 0}, null},
        {109, 1, "/zhonglou2.m3g", "/zhonglou.png", 3.2, new double[] {0, -1, 0}, null},
        {108, 0, "/rome.m3g", "/rome.png", 0.6, new double[] {0, 0, -1}, new double[] {-55, -20}},
        {108, 1, "/rome.m3g", "/rome.png", 0.6, new double[] {0, 0, 1}, new double[] {-55, -20}},
    };

    static boolean isModelKind(int kind) {
        return kind == 107 || kind == 108 || kind == 109;
    }

    /** The animations of these kinds (those of 107 / 108 / 109), in m3gframes.py's order; none that cannot be made. */
    static List<UaStageFile.Anim> anims(Set<Integer> kinds) {
        List<UaStageFile.Anim> out = new ArrayList<UaStageFile.Anim>();
        for (Object[] m : MODELS) {
            int kind = (Integer) m[0];
            if (!kinds.contains(kind)) continue;
            try {
                UaStageFile.Anim a = new UaStageFile.Anim();
                a.kind = kind;
                a.anim = (Integer) m[1];
                Model model = Model.load(GameData.read((String) m[2]));
                int[][] tex = texture(GameData.read((String) m[3]));
                int last = kind == 108 ? 90 : 359, step = kind == 108 ? FALL_STEP : PILLAR_STEP;
                for (int deg = 0; deg <= last; deg += step) {
                    int[] meta = new int[9];
                    a.frames.add(frame(model, tex, deg, (double[]) m[5], (Double) m[4], (double[]) m[6], meta));
                    meta[4] = kind == 108 ? 62 : 16;
                    a.meta.add(meta);
                }
                out.add(a);
            } catch (IOException | RuntimeException e) {
                // no picture: the object keeps its behaviour (the game draws nothing for it)
            }
        }
        return out;
    }

    /** {{height, width}, rgb...} of a PNG texture (RGB, as the game's Image2D(RGB)); a small decoder of its own. */
    static int[][] texture(byte[] png) {
        ByteBuffer b = ByteBuffer.wrap(png).order(ByteOrder.BIG_ENDIAN);
        int p = 8, w = 0, h = 0, depth = 8, type = 0;
        int[] pal = new int[0];
        java.io.ByteArrayOutputStream idat = new java.io.ByteArrayOutputStream();
        while (p + 8 <= png.length) {
            int n = b.getInt(p);
            String id = new String(png, p + 4, 4, java.nio.charset.StandardCharsets.US_ASCII);
            if (id.equals("IHDR")) {
                w = b.getInt(p + 8);
                h = b.getInt(p + 12);
                depth = png[p + 16] & 0xFF;
                type = png[p + 17] & 0xFF;
            } else if (id.equals("PLTE")) {
                pal = new int[n / 3];
                for (int i = 0; i < pal.length; i++) {
                    pal[i] = (png[p + 8 + i * 3] & 0xFF) << 16 | (png[p + 9 + i * 3] & 0xFF) << 8 | (png[p + 10 + i * 3] & 0xFF);
                }
            } else if (id.equals("IDAT")) {
                idat.write(png, p + 8, n);
            } else if (id.equals("IEND")) {
                break;
            }
            p += 12 + n;
        }
        int channels = type == 2 ? 3 : type == 6 ? 4 : type == 0 ? 1 : type == 4 ? 2 : 1;
        int bpp = Math.max(1, channels * depth / 8);
        int stride = (w * channels * depth + 7) / 8;
        byte[] raw = new byte[(stride + 1) * h];
        Inflater inf = new Inflater();
        inf.setInput(idat.toByteArray());
        try {
            int got = 0;
            while (got < raw.length && !inf.finished()) got += inf.inflate(raw, got, raw.length - got);
        } catch (DataFormatException e) {
            throw new IllegalArgumentException(e);
        }
        inf.end();
        byte[] prev = new byte[stride], cur = new byte[stride];
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            int f = raw[y * (stride + 1)] & 0xFF;
            for (int i = 0; i < stride; i++) {
                int x = raw[y * (stride + 1) + 1 + i] & 0xFF;
                int a = i >= bpp ? cur[i - bpp] & 0xFF : 0, up = prev[i] & 0xFF, c = i >= bpp ? prev[i - bpp] & 0xFF : 0;
                switch (f) {
                    case 1: x += a; break;
                    case 2: x += up; break;
                    case 3: x += (a + up) >> 1; break;
                    case 4: {
                        int pp = a + up - c, pa = Math.abs(pp - a), pb = Math.abs(pp - up), pc = Math.abs(pp - c);
                        x += pa <= pb && pa <= pc ? a : pb <= pc ? up : c;
                        break;
                    }
                    default: break;
                }
                cur[i] = (byte) x;
            }
            for (int xx = 0; xx < w; xx++) {
                int rgb;
                if (type == 3) {
                    int bit = xx * depth, v = ((cur[bit >> 3] & 0xFF) >> (8 - depth - (bit & 7))) & ((1 << depth) - 1);
                    rgb = v < pal.length ? pal[v] : 0;
                } else if (type == 2 || type == 6) {
                    int o = xx * channels;
                    rgb = (cur[o] & 0xFF) << 16 | (cur[o + 1] & 0xFF) << 8 | (cur[o + 2] & 0xFF);
                } else {
                    int g = cur[xx * channels] & 0xFF;
                    rgb = g << 16 | g << 8 | g;
                }
                px[xx + y * w] = rgb;
            }
            byte[] t = prev;
            prev = cur;
            cur = t;
        }
        return new int[][] {{h, w}, px};
    }

    // ---------------------------------------------------------------- the M3G file (m3g.py parse / meshes / triangles)

    static final class Model {
        double[][][] tris; // triangle x vertex x (x, y, z)
        double[][][] uv;   // triangle x vertex x (s, t)

        static Model load(byte[] data) {
            List<Object[]> objs = objects(data); // {type, bytes}; index 0 = the header (reference 1)
            Object[] parsed = new Object[objs.size() + 1];
            for (int i = 0; i < objs.size(); i++) parsed[i + 1] = parse((Integer) objs.get(i)[0], (byte[]) objs.get(i)[1]);
            List<double[][]> tris = new ArrayList<double[][]>();
            List<double[][]> uvs = new ArrayList<double[][]>();
            Set<Integer> child = new HashSet<Integer>();
            for (Object o : parsed) {
                if (o instanceof Obj && ((Obj) o).type == 9) for (int c : ((Obj) o).children) child.add(c);
            }
            for (int i = 1; i < parsed.length; i++) {
                Obj o = (Obj) parsed[i];
                if (o != null && (o.type == 9 || o.type == 14) && !child.contains(i)) walk(parsed, i, identity(), tris, uvs);
            }
            Model m = new Model();
            m.tris = tris.toArray(new double[0][][]);
            m.uv = uvs.toArray(new double[0][][]);
            return m;
        }

        private static void walk(Object[] objs, int i, double[][] m, List<double[][]> tris, List<double[][]> uvs) {
            Obj o = (Obj) objs[i];
            if (o.type == 9) {
                double[][] mm = mul(m, o.matrix);
                for (int c : o.children) walk(objs, c, mm, tris, uvs);
            } else if (o.type == 14) {
                double[][] mm = mul(m, o.matrix);
                Obj vb = (Obj) objs[o.vb];
                double[][] pv = ((Obj) objs[vb.pos]).values;
                int n = pv.length;
                double[][] P = new double[n][3];
                for (int k = 0; k < n; k++) {
                    double[] v = {pv[k][0] * vb.posScale + vb.posBias[0], pv[k][1] * vb.posScale + vb.posBias[1],
                            pv[k][2] * vb.posScale + vb.posBias[2], 1.0};
                    for (int r = 0; r < 3; r++) P[k][r] = mm[r][0] * v[0] + mm[r][1] * v[1] + mm[r][2] * v[2] + mm[r][3] * v[3];
                }
                double[][] T = new double[n][2];
                if (vb.texArray > 0) {
                    double[][] tv = ((Obj) objs[vb.texArray]).values;
                    for (int k = 0; k < n; k++) {
                        T[k][0] = tv[k][0] * vb.texScale + vb.texBias[0];
                        T[k][1] = tv[k][1] * vb.texScale + vb.texBias[1];
                    }
                }
                for (int[] sub : o.subs) {
                    Obj ib = (Obj) objs[sub[0]];
                    for (int[] s : ib.strips) {
                        for (int k = 0; k + 2 < s.length; k++) {
                            int a = s[k], b = s[k + 1], c = s[k + 2];
                            if ((k & 1) != 0) {
                                int t = a;
                                a = b;
                                b = t;
                            }
                            if (a == b || b == c || a == c) continue;
                            tris.add(new double[][] {P[a].clone(), P[b].clone(), P[c].clone()});
                            uvs.add(new double[][] {T[a].clone(), T[b].clone(), T[c].clone()});
                        }
                    }
                }
            }
        }
    }

    static final class Obj {
        int type;
        int[] children = new int[0];
        double[][] matrix = identity();
        int vb, pos, texArray;
        double posScale, texScale;
        double[] posBias = new double[3], texBias = new double[3];
        int[][] subs = new int[0][];
        int[][] strips = new int[0][];
        double[][] values;
    }

    private static final byte[] IDENT = {(byte) 0xAB, 'J', 'S', 'R', '1', '8', '4', (byte) 0xBB, '\r', '\n', 0x1A, '\n'};

    private static List<Object[]> objects(byte[] data) {
        for (int i = 0; i < 12; i++) if (data[i] != IDENT[i]) throw new IllegalArgumentException("not an M3G file");
        List<Object[]> out = new ArrayList<Object[]>();
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int p = 12;
        while (p < data.length) {
            int comp = data[p] & 0xFF, total = b.getInt(p + 1), ulen = b.getInt(p + 5);
            byte[] body = java.util.Arrays.copyOfRange(data, p + 9, p + total - 4);
            if (comp == 1) {
                Inflater inf = new Inflater();
                inf.setInput(body);
                byte[] u = new byte[ulen];
                try {
                    int got = 0;
                    while (got < ulen && !inf.finished()) got += inf.inflate(u, got, ulen - got);
                } catch (DataFormatException e) {
                    throw new IllegalArgumentException(e);
                }
                inf.end();
                body = u;
            }
            ByteBuffer bb = ByteBuffer.wrap(body).order(ByteOrder.LITTLE_ENDIAN);
            int q = 0;
            while (q < body.length) {
                int t = body[q] & 0xFF, n = bb.getInt(q + 1);
                out.add(new Object[] {t, java.util.Arrays.copyOfRange(body, q + 5, q + 5 + n)});
                q += 5 + n;
            }
            p += total;
        }
        return out;
    }

    private static final class R {
        final ByteBuffer b;

        R(byte[] d) {
            b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN);
        }

        int u8() { return b.get() & 0xFF; }
        int i32() { return b.getInt(); }
        int u16() { return b.getShort() & 0xFFFF; }
        double f() { return b.getFloat(); }
    }

    private static void object3d(R r) {
        r.i32();
        int tracks = r.i32();
        for (int i = 0; i < tracks; i++) r.i32();
        int params = r.i32();
        for (int i = 0; i < params; i++) {
            r.i32();
            int n = r.i32();
            r.b.position(r.b.position() + n);
        }
    }

    private static double[][] transformable(R r) {
        double[][] m = identity();
        if (r.u8() != 0) {
            double[] t = {r.f(), r.f(), r.f()};
            double[] s = {r.f(), r.f(), r.f()};
            double angle = r.f();
            double[] axis = {r.f(), r.f(), r.f()};
            double[][] T = identity();
            T[0][3] = t[0];
            T[1][3] = t[1];
            T[2][3] = t[2];
            double[][] S = identity();
            S[0][0] = s[0];
            S[1][1] = s[1];
            S[2][2] = s[2];
            m = mul(mul(T, rotation(angle, axis)), S);
        }
        if (r.u8() != 0) {
            double[][] M = new double[4][4];
            for (int i = 0; i < 16; i++) M[i / 4][i % 4] = r.f();
            m = mul(m, M);
        }
        return m;
    }

    private static double[][] node(R r) {
        object3d(r);
        double[][] m = transformable(r);
        r.u8();
        r.u8();
        r.u8();
        r.i32();
        if (r.u8() != 0) {
            r.u8();
            r.u8();
            r.i32();
            r.i32();
        }
        return m;
    }

    private static Obj parse(int t, byte[] data) {
        R r = new R(data);
        Obj o = new Obj();
        o.type = t;
        switch (t) {
            case 9: { // Group
                o.matrix = node(r);
                int n = r.i32();
                o.children = new int[n];
                for (int i = 0; i < n; i++) o.children[i] = r.i32();
                break;
            }
            case 14: { // Mesh
                o.matrix = node(r);
                o.vb = r.i32();
                int n = r.i32();
                o.subs = new int[n][2];
                for (int i = 0; i < n; i++) {
                    o.subs[i][0] = r.i32();
                    o.subs[i][1] = r.i32();
                }
                break;
            }
            case 11: { // TriangleStripArray
                object3d(r);
                int enc = r.u8();
                int[] idx = null;
                int start = 0;
                if (enc == 0) start = r.i32();
                else if (enc == 1) start = r.u8();
                else if (enc == 2) start = r.u16();
                else {
                    int n = r.i32();
                    idx = new int[n];
                    for (int i = 0; i < n; i++) idx[i] = enc == 128 ? r.i32() : enc == 129 ? r.u8() : r.u16();
                }
                int n = r.i32();
                int[] lens = new int[n];
                int total = 0;
                for (int i = 0; i < n; i++) total += (lens[i] = r.i32());
                if (idx == null) {
                    idx = new int[total];
                    for (int i = 0; i < total; i++) idx[i] = start + i;
                }
                o.strips = new int[n][];
                int k = 0;
                for (int i = 0; i < n; i++) {
                    o.strips[i] = java.util.Arrays.copyOfRange(idx, k, k + lens[i]);
                    k += lens[i];
                }
                break;
            }
            case 20: { // VertexArray
                object3d(r);
                int size = r.u8(), comps = r.u8(), enc = r.u8(), n = r.u16();
                o.values = new double[n][comps];
                long[] acc = new long[comps];
                for (int i = 0; i < n; i++) {
                    for (int c = 0; c < comps; c++) {
                        long v = size == 1 ? r.b.get() : r.b.getShort();
                        if (enc == 1) {
                            long lim = 1L << (8 * size);
                            acc[c] += v;
                            v = Math.floorMod(acc[c] + lim / 2, lim) - lim / 2;
                        }
                        o.values[i][c] = v;
                    }
                }
                break;
            }
            case 21: { // VertexBuffer
                object3d(r);
                r.u8();
                r.u8();
                r.u8();
                r.u8();
                o.pos = r.i32();
                o.posBias = new double[] {r.f(), r.f(), r.f()};
                o.posScale = r.f();
                r.i32(); // normals
                r.i32(); // colours
                int n = r.i32();
                for (int i = 0; i < n; i++) {
                    int arr = r.i32();
                    double[] bias = {r.f(), r.f(), r.f()};
                    double scale = r.f();
                    if (i == 0) {
                        o.texArray = arr;
                        o.texBias = bias;
                        o.texScale = scale;
                    }
                }
                break;
            }
            default:
                break;
        }
        return o;
    }

    // ---------------------------------------------------------------- matrices and the renderer (m3g.py render)

    static double[][] identity() {
        double[][] m = new double[4][4];
        for (int i = 0; i < 4; i++) m[i][i] = 1.0;
        return m;
    }

    static double[][] mul(double[][] a, double[][] b) {
        double[][] m = new double[4][4];
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                double s = 0;
                for (int k = 0; k < 4; k++) s += a[i][k] * b[k][j];
                m[i][j] = s;
            }
        }
        return m;
    }

    static double[][] rotation(double deg, double[] axis) {
        double n = Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]);
        if (deg == 0 || n == 0) return identity();
        double x = axis[0] / n, y = axis[1] / n, z = axis[2] / n;
        double c = Math.cos(Math.toRadians(deg)), s = Math.sin(Math.toRadians(deg)), C = 1 - c;
        double[][] m = identity();
        m[0][0] = x * x * C + c;
        m[0][1] = x * y * C - z * s;
        m[0][2] = x * z * C + y * s;
        m[1][0] = y * x * C + z * s;
        m[1][1] = y * y * C + c;
        m[1][2] = y * z * C - x * s;
        m[2][0] = z * x * C - y * s;
        m[2][1] = z * y * C + x * s;
        m[2][2] = z * z * C + c;
        return m;
    }

    private static double[] apply(double[][] m, double[] p) {
        double[] o = new double[3];
        for (int r = 0; r < 3; r++) o[r] = m[r][0] * p[0] + m[r][1] * p[1] + m[r][2] * p[2] + m[r][3];
        return o;
    }

    /** One frame (ARGB, 0 = transparent); meta[0..3] = w, h, the model point's place in it (ox, oy). */
    static int[] frame(Model model, int[][] tex, int deg, double[] axis, double scale, double[] pre, int[] meta) {
        double[][] m = rotation(deg, axis);
        if (pre != null) {
            double[][] T = identity();
            T[0][3] = pre[0];
            T[1][3] = pre[1];
            m = mul(m, T);
        }
        double[][] S = identity();
        S[0][0] = S[1][1] = S[2][2] = scale;
        m = mul(m, S);
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (double[][] t : model.tris) {
            for (double[] p : t) {
                double[] q = apply(m, p);
                minX = Math.min(minX, q[0]);
                maxX = Math.max(maxX, q[0]);
                minY = Math.min(minY, q[1]);
                maxY = Math.max(maxY, q[1]);
            }
        }
        double x0 = Math.floor(minX) - 1, x1 = Math.ceil(maxX) + 1, y0 = Math.floor(-maxY) - 1, y1 = Math.ceil(-minY) + 1;
        int w = (int) (x1 - x0), h = (int) (y1 - y0);
        double[][] flip = identity();
        flip[1][1] = -1;
        double[][] view = mul(flip, m);
        view[0][3] -= x0;
        view[1][3] -= y0;
        int[] img = render(model, tex, view, w, h);
        meta[0] = w;
        meta[1] = h;
        meta[2] = (int) -x0;
        meta[3] = (int) -y0;
        return img;
    }

    /** m3g.py render with cull=True, front_ccw=False: nearest texels (wrapped), a depth test, back faces culled. */
    static int[] render(Model model, int[][] tex, double[][] view, int w, int h) {
        int[] img = new int[w * h];
        double[] depth = new double[w * h];
        java.util.Arrays.fill(depth, Double.NEGATIVE_INFINITY);
        int th = tex[0][0], tw = tex[0][1];
        int[] texel = tex[1];
        for (int i = 0; i < model.tris.length; i++) {
            double[][] t = model.tris[i], uv = model.uv[i];
            double[] a = apply(view, t[0]), b = apply(view, t[1]), c = apply(view, t[2]);
            double[] x = {a[0], b[0], c[0]}, y = {a[1], b[1], c[1]}, z = {a[2], b[2], c[2]};
            double area = (x[1] - x[0]) * (y[2] - y[0]) - (x[2] - x[0]) * (y[1] - y[0]);
            if (area == 0 || area > 0) continue;
            int bx0 = Math.max(0, (int) Math.floor(Math.min(x[0], Math.min(x[1], x[2]))));
            int bx1 = Math.min(w - 1, (int) Math.ceil(Math.max(x[0], Math.max(x[1], x[2]))));
            int by0 = Math.max(0, (int) Math.floor(Math.min(y[0], Math.min(y[1], y[2]))));
            int by1 = Math.min(h - 1, (int) Math.ceil(Math.max(y[0], Math.max(y[1], y[2]))));
            for (int py = by0; py <= by1; py++) {
                double gy = py + 0.5;
                for (int px = bx0; px <= bx1; px++) {
                    double gx = px + 0.5;
                    double w0 = ((x[1] - gx) * (y[2] - gy) - (x[2] - gx) * (y[1] - gy)) / area;
                    double w1 = ((x[2] - gx) * (y[0] - gy) - (x[0] - gx) * (y[2] - gy)) / area;
                    double w2 = 1 - w0 - w1;
                    if (w0 < 0 || w1 < 0 || w2 < 0) continue;
                    double zz = w0 * z[0] + w1 * z[1] + w2 * z[2];
                    int k = px + py * w;
                    if (!(zz > depth[k])) continue;
                    double u = w0 * uv[0][0] + w1 * uv[1][0] + w2 * uv[2][0];
                    double v = w0 * uv[0][1] + w1 * uv[1][1] + w2 * uv[2][1];
                    int tx = Math.floorMod((int) Math.floor(u * tw), tw), ty = Math.floorMod((int) Math.floor(v * th), th);
                    depth[k] = zz;
                    img[k] = 0xFF000000 | (texel[tx + ty * tw] & 0xFFFFFF);
                }
            }
        }
        return img;
    }
}
