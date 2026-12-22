package unleashed.stages125;

import java.util.Arrays;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.hdart.HdArt;
import unleashed.hdart.HdPacks;

/**
 * PORT (stages125, docs/STAGES125.md, "The dragon pillar"): draws the 240x320 build's 3D dragon
 * pillar (Chun-Nan act 3, record kind 107) from the player's own jar: its models ZhuZi.m3g (the
 * pillar the player runs down) and ZhuZI_Mirror.m3g (the mirrored one he runs up), textured with
 * ZhuZi2.png, read when first drawn ({@link M3g}). As that build draws it: a parallel camera the
 * height of the view, the model scaled 2.5 (its pixels), turned about the vertical axis, unlit,
 * nearest-neighbour texels (never blurred). Nothing of the models is in the repository.
 */
public final class Pillar3D {
    private Pillar3D() {}

    /** The models: 0 the pillar (ZhuZi), 1 its mirror image. */
    private static final String[] MODELS = {"ZhuZi.m3g", "ZhuZI_Mirror.m3g"};
    private static final String TEXTURE = "ZhuZi2.png";
    /** The 240x320 build's model scale (its pixels per model unit). */
    private static final float SCALE = 2.5f;

    private static final M3g[] models = new M3g[2];
    private static int[] texture;
    private static int textureW, textureH;
    private static boolean failed;
    private static int[] pixels;
    private static float[] depth;

    /** Drops the loaded models (a stage left). */
    public static synchronized void clear() {
        Arrays.fill(models, null);
        texture = null;
        failed = false;
        pixels = null;
        depth = null;
    }

    private static synchronized boolean load(int model) {
        if (failed) {
            return false;
        }
        if (models[model] != null && texture != null) {
            return true;
        }
        try {
            HdPacks hd = HdArt.packs();
            if (hd == null) {
                failed = true;
                return false;
            }
            if (models[model] == null) {
                models[model] = M3g.parse(hd.file(MODELS[model]));
            }
            if (texture == null) {
                int[] size = new int[2];
                int[] t = decodePng(hd.file(TEXTURE), size);
                textureW = size[0];
                textureH = size[1];
                texture = t;
            }
            return true;
        } catch (Exception e) {
            System.out.println("stages125: the dragon pillar can't be drawn: " + e);
            failed = true;
            return false;
        }
    }

    /**
     * Decodes a non-interlaced PNG of 8-bit samples (palette with transparency, grey, RGB or RGBA) to
     * ARGB, from the PNG specification; {@code size} gets the width and height. (The shim's Image
     * decodes no PNG; the 3D props' textures are loose PNG files in the jar.)
     */
    static int[] decodePng(byte[] png, int[] size) throws java.io.IOException {
        if (png == null || png.length < 33 || (png[0] & 0xFF) != 0x89 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') {
            throw new java.io.IOException("not a PNG");
        }
        int w = 0, h = 0, depthBits = 0, colorType = 0, interlace = 0;
        int[] palette = new int[256];
        java.io.ByteArrayOutputStream idat = new java.io.ByteArrayOutputStream();
        int p = 8;
        while (p + 8 <= png.length) {
            int len = be32(png, p);
            String type = new String(png, p + 4, 4, "ISO-8859-1");
            int d = p + 8;
            if (len < 0 || d + len > png.length) {
                break;
            }
            if (type.equals("IHDR")) {
                w = be32(png, d);
                h = be32(png, d + 4);
                depthBits = png[d + 8] & 0xFF;
                colorType = png[d + 9] & 0xFF;
                interlace = png[d + 12] & 0xFF;
            } else if (type.equals("PLTE")) {
                for (int i = 0; i < len / 3 && i < 256; i++) {
                    palette[i] = 0xFF000000 | (png[d + 3 * i] & 0xFF) << 16 | (png[d + 3 * i + 1] & 0xFF) << 8 | (png[d + 3 * i + 2] & 0xFF);
                }
            } else if (type.equals("tRNS") && colorType == 3) {
                for (int i = 0; i < len && i < 256; i++) {
                    palette[i] = (palette[i] & 0xFFFFFF) | (png[d + i] & 0xFF) << 24;
                }
            } else if (type.equals("IDAT")) {
                idat.write(png, d, len);
            } else if (type.equals("IEND")) {
                break;
            }
            p = d + len + 4;
        }
        int channels = colorType == 2 ? 3 : colorType == 6 ? 4 : colorType == 4 ? 2 : 1;
        if (w <= 0 || h <= 0 || depthBits != 8 || interlace != 0) {
            throw new java.io.IOException("PNG kind not read here");
        }
        int stride = w * channels;
        byte[] raw = new byte[(stride + 1) * h];
        java.util.zip.Inflater inf = new java.util.zip.Inflater();
        inf.setInput(idat.toByteArray());
        try {
            int got = 0;
            while (got < raw.length && !inf.finished()) {
                int n = inf.inflate(raw, got, raw.length - got);
                if (n == 0 && inf.needsInput()) {
                    break;
                }
                got += n;
            }
        } catch (java.util.zip.DataFormatException e) {
            throw new java.io.IOException(e);
        } finally {
            inf.end();
        }
        int[] out = new int[w * h];
        byte[] prev = new byte[stride], cur = new byte[stride];
        for (int y = 0; y < h; y++) {
            int filter = raw[y * (stride + 1)] & 0xFF;
            System.arraycopy(raw, y * (stride + 1) + 1, cur, 0, stride);
            for (int i = 0; i < stride; i++) {
                int a = i >= channels ? cur[i - channels] & 0xFF : 0, b = prev[i] & 0xFF, c = i >= channels ? prev[i - channels] & 0xFF : 0;
                int add = filter == 1 ? a : filter == 2 ? b : filter == 3 ? (a + b) >> 1 : filter == 4 ? paeth(a, b, c) : 0;
                cur[i] = (byte) (cur[i] + add);
            }
            for (int x = 0; x < w; x++) {
                int o = x * channels;
                int argb;
                switch (colorType) {
                    case 3: argb = palette[cur[o] & 0xFF]; break;
                    case 0: argb = 0xFF000000 | (cur[o] & 0xFF) * 0x010101; break;
                    case 4: argb = (cur[o + 1] & 0xFF) << 24 | (cur[o] & 0xFF) * 0x010101; break;
                    case 2: argb = 0xFF000000 | (cur[o] & 0xFF) << 16 | (cur[o + 1] & 0xFF) << 8 | (cur[o + 2] & 0xFF); break;
                    default: argb = (cur[o + 3] & 0xFF) << 24 | (cur[o] & 0xFF) << 16 | (cur[o + 1] & 0xFF) << 8 | (cur[o + 2] & 0xFF);
                }
                out[y * w + x] = argb;
            }
            byte[] t = prev;
            prev = cur;
            cur = t;
        }
        size[0] = w;
        size[1] = h;
        return out;
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        return pa <= pb && pa <= pc ? a : pb <= pc ? b : c;
    }

    private static int be32(byte[] b, int p) {
        return (b[p] & 0xFF) << 24 | (b[p + 1] & 0xFF) << 16 | (b[p + 2] & 0xFF) << 8 | (b[p + 3] & 0xFF);
    }

    /**
     * Draws pillar {@code model} turned {@code degrees}, its base at game screen position
     * ({@code baseX}, {@code baseY}), over the view ({@code viewY} to {@code viewY + viewH} game px,
     * {@code viewW} wide). At the art's own pixels on the 5/4 screen, else at game pixels.
     */
    public static void draw(Graphics g, int model, float degrees, int baseX, int baseY, int viewW, int viewY, int viewH) {
        if (g == null || !load(model)) {
            return;
        }
        boolean hires = g.renderScaleNum() == 5 && g.renderScaleDen() == 4;
        int num = hires ? 5 : 1, den = hires ? 4 : 1;
        int w = viewW * num / den, h = viewH * num / den;
        if (w <= 0 || h <= 0) {
            return;
        }
        if (pixels == null || pixels.length != w * h) {
            pixels = new int[w * h];
            depth = new float[w * h];
        }
        Arrays.fill(pixels, 0);
        Arrays.fill(depth, Float.NEGATIVE_INFINITY);
        // the 240x320 build's pixels are the drawn pixels on the 5/4 screen; game pixels are 4/5 of them
        float s = SCALE * num / den * 4 / 5;
        float bx = baseX * num / (float) den, by = (baseY - viewY) * num / (float) den;
        float[] m = M3g.mul(M3g.translation(bx - w / 2f, h / 2f - by, -300), M3g.mul(M3g.rotation(degrees, 0, -1, 0), M3g.scaling(s, s, s)));
        models[model].render(m, pixels, depth, w, h, texture, textureW, textureH);
        Image img = Image.createRGBImage(pixels, w, h, true);
        g.drawNative(img, 0, viewY, 0, 0, 0);
    }
}
