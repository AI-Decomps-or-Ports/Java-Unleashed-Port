package unleashed.stages125;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.Inflater;

/**
 * PORT (stages125, docs/STAGES125.md): reads the little part of the JSR-184 (M3G) file format the
 * 240x320 build's 3D props use (the Chun-Nan dragon pillars), from the player's own jar at run time:
 * the first mesh's vertex positions, texture coordinates, triangle strips, face culling and its own
 * transformation. Written from the public JSR-184 file format specification; nothing of any model is
 * in the repository. {@link #render} draws the mesh as the 240x320 build does (Graphics3D with a
 * parallel camera, unlit, the texture replacing the colour, nearest-neighbour texels, depth test).
 */
public final class M3g {
    /** Vertex positions (x, y, z), already scaled and biased as the vertex buffer says. */
    public final float[] positions;
    /** Texture coordinates (s, t) per vertex, already scaled and biased; null without a texture. */
    public final float[] texcoords;
    /** Triangles, three vertex indices each (strips unrolled, winding kept). */
    public final int[] triangles;
    /** PolygonMode culling: 160 back, 161 front, 162 none; winding: 168 counter-clockwise, 169 clockwise. */
    public final int culling, winding;
    /** The mesh's own transformation, a 4x4 row-major matrix. */
    public final float[] matrix;
    /** Texture wrapping (240 clamp, 241 repeat) in s and t. */
    public final int wrapS, wrapT;

    private M3g(float[] positions, float[] texcoords, int[] triangles, int culling, int winding, float[] matrix, int wrapS, int wrapT) {
        this.positions = positions;
        this.texcoords = texcoords;
        this.triangles = triangles;
        this.culling = culling;
        this.winding = winding;
        this.matrix = matrix;
        this.wrapS = wrapS;
        this.wrapT = wrapT;
    }

    private static final byte[] IDENTIFIER = {(byte) 0xAB, 'J', 'S', 'R', '1', '8', '4', (byte) 0xBB, '\r', '\n', 0x1A, '\n'};

    /** Parses an M3G file; throws IOException if it isn't one or has no mesh this reader understands. */
    public static M3g parse(byte[] file) throws IOException {
        if (file == null || file.length < IDENTIFIER.length) {
            throw new IOException("not an M3G file");
        }
        for (int i = 0; i < IDENTIFIER.length; i++) {
            if (file[i] != IDENTIFIER[i]) {
                throw new IOException("not an M3G file");
            }
        }
        // every object in file order; index 0 is the null reference, the header is index 1
        List<byte[]> data = new ArrayList<byte[]>();
        List<Integer> types = new ArrayList<Integer>();
        data.add(null);
        types.add(-1);
        int p = IDENTIFIER.length;
        while (p + 9 <= file.length) {
            int compression = file[p] & 0xFF;
            int total = u32(file, p + 1);
            int uncompressed = u32(file, p + 5);
            if (total < 13 || p + total > file.length) {
                throw new IOException("bad M3G section");
            }
            byte[] body = new byte[total - 13];
            System.arraycopy(file, p + 9, body, 0, body.length);
            if (compression == 1) {
                body = inflate(body, uncompressed);
            } else if (compression != 0) {
                throw new IOException("M3G compression " + compression);
            }
            int q = 0;
            while (q + 5 <= body.length) {
                int type = body[q] & 0xFF;
                int length = u32(body, q + 1);
                if (q + 5 + length > body.length) {
                    throw new IOException("bad M3G object");
                }
                byte[] d = new byte[length];
                System.arraycopy(body, q + 5, d, 0, length);
                types.add(type);
                data.add(d);
                q += 5 + length;
            }
            p += total;
        }
        for (int i = 0; i < data.size(); i++) {
            if (types.get(i) == 14) {
                return mesh(data, types, i);
            }
        }
        throw new IOException("no mesh in the M3G file");
    }

    private static M3g mesh(List<byte[]> data, List<Integer> types, int index) throws IOException {
        Reader r = new Reader(data.get(index));
        r.object3D();
        float[] matrix = r.transformable();
        r.node();
        int vb = r.u32();
        int submeshes = r.u32();
        int ib = r.u32();
        int appearance = r.u32();
        if (submeshes < 1) {
            throw new IOException("mesh without submesh");
        }
        // vertex buffer
        Reader v = new Reader(at(data, types, vb, 21));
        v.object3D();
        v.skip(4); // default colour
        int posRef = v.u32();
        float[] bias = {v.f32(), v.f32(), v.f32()};
        float scale = v.f32();
        v.u32(); // normals
        v.u32(); // colours
        int texCount = v.u32();
        float[] positions = vertexArray(data, types, posRef, 3, scale, bias);
        float[] texcoords = null;
        if (texCount > 0) {
            int texRef = v.u32();
            float[] tbias = {v.f32(), v.f32(), v.f32()};
            float tscale = v.f32();
            texcoords = vertexArray(data, types, texRef, 2, tscale, tbias);
        }
        // triangle strips
        Reader t = new Reader(at(data, types, ib, 11));
        t.object3D();
        int encoding = t.u8();
        int[] indices;
        if (encoding < 128) {
            int start = encoding == 0 ? t.u32() : encoding == 1 ? t.u8() : t.u16();
            indices = null;
            int[] lengths = lengths(t);
            int total = 0;
            for (int len : lengths) {
                total += len;
            }
            indices = new int[total];
            for (int i = 0; i < total; i++) {
                indices[i] = start + i;
            }
            return build(positions, texcoords, indices, lengths, data, types, appearance, matrix);
        }
        int count = t.u32();
        indices = new int[count];
        for (int i = 0; i < count; i++) {
            indices[i] = encoding == 128 ? t.u32() : encoding == 129 ? t.u8() : t.u16();
        }
        return build(positions, texcoords, indices, lengths(t), data, types, appearance, matrix);
    }

    private static int[] lengths(Reader t) {
        int n = t.u32();
        int[] lengths = new int[n];
        for (int i = 0; i < n; i++) {
            lengths[i] = t.u32();
        }
        return lengths;
    }

    private static M3g build(float[] positions, float[] texcoords, int[] indices, int[] lengths, List<byte[]> data, List<Integer> types, int appearance,
            float[] matrix) throws IOException {
        List<int[]> tris = new ArrayList<int[]>();
        int at = 0;
        for (int len : lengths) {
            for (int i = 0; i + 2 < len; i++) {
                int a = indices[at + i], b = indices[at + i + 1], c = indices[at + i + 2];
                // strips alternate their winding: keep every triangle's as the first one's
                tris.add((i & 1) == 0 ? new int[] {a, b, c} : new int[] {b, a, c});
            }
            at += len;
        }
        int[] out = new int[tris.size() * 3];
        for (int i = 0; i < tris.size(); i++) {
            System.arraycopy(tris.get(i), 0, out, 3 * i, 3);
        }
        int culling = 160, winding = 168, wrapS = 241, wrapT = 241;
        if (appearance > 0 && appearance < data.size() && types.get(appearance) == 3) {
            Reader a = new Reader(data.get(appearance));
            a.object3D();
            a.u8(); // layer
            a.u32(); // compositing mode
            a.u32(); // fog
            int polygonMode = a.u32();
            a.u32(); // material
            int textures = a.u32();
            if (polygonMode > 0 && polygonMode < data.size() && types.get(polygonMode) == 8) {
                Reader pm = new Reader(data.get(polygonMode));
                pm.object3D();
                culling = pm.u8();
                pm.u8(); // shading
                winding = pm.u8();
            }
            if (textures > 0) {
                int tex = a.u32();
                if (tex > 0 && tex < data.size() && types.get(tex) == 17) {
                    Reader tx = new Reader(data.get(tex));
                    tx.object3D();
                    tx.transformable();
                    tx.u32(); // image
                    tx.skip(3); // blend colour
                    tx.u8(); // blending
                    wrapS = tx.u8();
                    wrapT = tx.u8();
                }
            }
        }
        return new M3g(positions, texcoords, out, culling, winding, matrix, wrapS, wrapT);
    }

    private static byte[] at(List<byte[]> data, List<Integer> types, int index, int type) throws IOException {
        if (index <= 0 || index >= data.size() || types.get(index) != type) {
            throw new IOException("M3G reference " + index + " is not of type " + type);
        }
        return data.get(index);
    }

    private static float[] vertexArray(List<byte[]> data, List<Integer> types, int ref, int keep, float scale, float[] bias) throws IOException {
        Reader r = new Reader(at(data, types, ref, 20));
        r.object3D();
        int size = r.u8();
        int components = r.u8();
        int encoding = r.u8();
        int count = r.u16();
        float[] out = new float[count * keep];
        int[] prev = new int[components];
        for (int i = 0; i < count; i++) {
            for (int c = 0; c < components; c++) {
                int v = size == 1 ? (byte) r.u8() : (short) r.u16();
                if (encoding == 1) {
                    v = size == 1 ? (byte) (prev[c] + v) : (short) (prev[c] + v);
                    prev[c] = v;
                }
                if (c < keep) {
                    out[i * keep + c] = v * scale + bias[c];
                }
            }
        }
        return out;
    }

    private static byte[] inflate(byte[] in, int size) throws IOException {
        Inflater inf = new Inflater();
        inf.setInput(in);
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(size, 64));
        byte[] buf = new byte[4096];
        try {
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) {
                    break;
                }
                out.write(buf, 0, n);
            }
        } catch (java.util.zip.DataFormatException e) {
            throw new IOException(e);
        } finally {
            inf.end();
        }
        return out.toByteArray();
    }

    static int u32(byte[] b, int p) {
        return (b[p] & 0xFF) | (b[p + 1] & 0xFF) << 8 | (b[p + 2] & 0xFF) << 16 | (b[p + 3] & 0xFF) << 24;
    }

    /** Sequential little-endian reader over one object's data. */
    private static final class Reader {
        private final byte[] b;
        private int p;

        Reader(byte[] b) {
            this.b = b;
        }

        int u8() {
            return b[p++] & 0xFF;
        }

        int u16() {
            int v = (b[p] & 0xFF) | (b[p + 1] & 0xFF) << 8;
            p += 2;
            return v;
        }

        int u32() {
            int v = M3g.u32(b, p);
            p += 4;
            return v;
        }

        float f32() {
            return Float.intBitsToFloat(u32());
        }

        void skip(int n) {
            p += n;
        }

        /** Object3D: user id, animation tracks, user parameters. */
        void object3D() {
            u32();
            int tracks = u32();
            skip(4 * tracks);
            int params = u32();
            for (int i = 0; i < params; i++) {
                u32();
                skip(u32());
            }
        }

        /** Transformable: the component and general transformations, as one row-major matrix. */
        float[] transformable() {
            float[] m = identity();
            if (u8() != 0) {
                float tx = f32(), ty = f32(), tz = f32();
                float sx = f32(), sy = f32(), sz = f32();
                float angle = f32(), ax = f32(), ay = f32(), az = f32();
                m = mul(translation(tx, ty, tz), mul(rotation(angle, ax, ay, az), scaling(sx, sy, sz)));
            }
            if (u8() != 0) {
                float[] g = new float[16];
                for (int i = 0; i < 16; i++) {
                    g[i] = f32();
                }
                m = mul(m, g);
            }
            return m;
        }

        /** Node: rendering and picking switches, alpha factor, scope, alignment. */
        void node() {
            u8();
            u8();
            u8();
            u32();
            if (u8() != 0) {
                u8();
                u8();
                u32();
                u32();
            }
        }
    }

    // ---------------------------------------------------------------- matrices (row-major 4x4)

    public static float[] identity() {
        return new float[] {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};
    }

    public static float[] translation(float x, float y, float z) {
        return new float[] {1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z, 0, 0, 0, 1};
    }

    public static float[] scaling(float x, float y, float z) {
        return new float[] {x, 0, 0, 0, 0, y, 0, 0, 0, 0, z, 0, 0, 0, 0, 1};
    }

    /** A rotation of {@code degrees} about the axis (x, y, z), counter-clockwise looking down the axis (as M3G's). */
    public static float[] rotation(float degrees, float x, float y, float z) {
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        if (degrees == 0 || len == 0) {
            return identity();
        }
        x /= len;
        y /= len;
        z /= len;
        double a = Math.toRadians(degrees);
        float c = (float) Math.cos(a), s = (float) Math.sin(a), t = 1 - c;
        return new float[] {
            t * x * x + c, t * x * y - s * z, t * x * z + s * y, 0,
            t * x * y + s * z, t * y * y + c, t * y * z - s * x, 0,
            t * x * z - s * y, t * y * z + s * x, t * z * z + c, 0,
            0, 0, 0, 1,
        };
    }

    public static float[] mul(float[] a, float[] b) {
        float[] o = new float[16];
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                float v = 0;
                for (int k = 0; k < 4; k++) {
                    v += a[r * 4 + k] * b[k * 4 + c];
                }
                o[r * 4 + c] = v;
            }
        }
        return o;
    }

    // ---------------------------------------------------------------- drawing

    /**
     * Draws the mesh into {@code argb} ({@code w} x {@code h}, row-major), the way the 240x320 build's
     * Graphics3D does with its parallel camera of the view's height: a point (x, y) of the camera's
     * space is drawn at pixel (w / 2 + x, h / 2 - y), nearer z wins ({@code depth}, same size, start it
     * at -infinity). {@code model} takes the mesh to the camera's space (the mesh's own transformation
     * is applied first). Unlit, each pixel the texel of its interpolated texture coordinate, nearest
     * neighbour ({@code tex}: ARGB, {@code tw} x {@code th}); fully transparent texels are not drawn.
     */
    public void render(float[] model, int[] argb, float[] depth, int w, int h, int[] tex, int tw, int th) {
        float[] m = mul(model, matrix);
        int n = positions.length / 3;
        float[] sx = new float[n], sy = new float[n], sz = new float[n];
        for (int i = 0; i < n; i++) {
            float x = positions[3 * i], y = positions[3 * i + 1], z = positions[3 * i + 2];
            float cx = m[0] * x + m[1] * y + m[2] * z + m[3];
            float cy = m[4] * x + m[5] * y + m[6] * z + m[7];
            float cz = m[8] * x + m[9] * y + m[10] * z + m[11];
            sx[i] = w / 2f + cx;
            sy[i] = h / 2f - cy;
            sz[i] = cz;
        }
        for (int t = 0; t + 2 < triangles.length; t += 3) {
            int a = triangles[t], b = triangles[t + 1], c = triangles[t + 2];
            // signed area in the camera's (y up) plane: positive = counter-clockwise as seen by the camera
            float area = (sx[b] - sx[a]) * -(sy[c] - sy[a]) - (sx[c] - sx[a]) * -(sy[b] - sy[a]);
            if (area == 0) {
                continue;
            }
            boolean front = winding == 169 ? area < 0 : area > 0;
            if (culling == 160 && !front || culling == 161 && front) {
                continue;
            }
            triangle(argb, depth, w, h, tex, tw, th, sx, sy, sz, a, b, c);
        }
    }

    private void triangle(int[] argb, float[] depth, int w, int h, int[] tex, int tw, int th, float[] sx, float[] sy, float[] sz, int a, int b, int c) {
        float minX = Math.min(sx[a], Math.min(sx[b], sx[c])), maxX = Math.max(sx[a], Math.max(sx[b], sx[c]));
        float minY = Math.min(sy[a], Math.min(sy[b], sy[c])), maxY = Math.max(sy[a], Math.max(sy[b], sy[c]));
        int x0 = Math.max(0, (int) Math.floor(minX)), x1 = Math.min(w - 1, (int) Math.ceil(maxX));
        int y0 = Math.max(0, (int) Math.floor(minY)), y1 = Math.min(h - 1, (int) Math.ceil(maxY));
        if (x0 > x1 || y0 > y1) {
            return;
        }
        float d = (sx[b] - sx[a]) * (sy[c] - sy[a]) - (sx[c] - sx[a]) * (sy[b] - sy[a]);
        if (d == 0) {
            return;
        }
        boolean textured = tex != null && texcoords != null;
        for (int y = y0; y <= y1; y++) {
            float py = y + 0.5f;
            for (int x = x0; x <= x1; x++) {
                float px = x + 0.5f;
                // barycentric weights (pixel centres, top-left inclusive enough for opaque props)
                float wb = ((px - sx[a]) * (sy[c] - sy[a]) - (sx[c] - sx[a]) * (py - sy[a])) / d;
                float wc = ((sx[b] - sx[a]) * (py - sy[a]) - (px - sx[a]) * (sy[b] - sy[a])) / d;
                float wa = 1 - wb - wc;
                if (wa < 0 || wb < 0 || wc < 0) {
                    continue;
                }
                float z = wa * sz[a] + wb * sz[b] + wc * sz[c];
                int i = y * w + x;
                if (z <= depth[i]) {
                    continue;
                }
                int color = 0xFFC8B89A;
                if (textured) {
                    float s = wa * texcoords[2 * a] + wb * texcoords[2 * b] + wc * texcoords[2 * c];
                    float tt = wa * texcoords[2 * a + 1] + wb * texcoords[2 * b + 1] + wc * texcoords[2 * c + 1];
                    int u = wrap((int) Math.floor(s * tw), tw, wrapS);
                    int v = wrap((int) Math.floor(tt * th), th, wrapT);
                    color = tex[v * tw + u];
                    if ((color >>> 24) == 0) {
                        continue;
                    }
                }
                depth[i] = z;
                argb[i] = color | 0xFF000000;
            }
        }
    }

    private static int wrap(int v, int size, int mode) {
        if (mode == 240) {
            return v < 0 ? 0 : v >= size ? size - 1 : v;
        }
        v %= size;
        return v < 0 ? v + size : v;
    }
}
