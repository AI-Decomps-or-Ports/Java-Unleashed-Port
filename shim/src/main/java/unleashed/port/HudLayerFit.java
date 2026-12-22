package unleashed.port;

/**
 * PORT (HUD layer, docs/ART.md): where a platform draws the MOBILE HUD layer ({@link Host#presentHud})
 * over a game frame that it draws at ({@code x, y, w, h}). The layer is drawn at a whole scale
 * ({@link #scale}: every 240x320 pixel the same size, never blurred), the nearest to the frame's own
 * (the layer is 5/4 the frame), from the frame's left edge: its top half from the frame's top and its
 * bottom half up from the frame's bottom, as the HUD hangs from the screen's top and bottom. Clip the
 * drawing to the frame's rectangle.
 */
public final class HudLayerFit {
    private HudLayerFit() {
    }

    /** Screen pixels per layer pixel for a frame drawn {@code frameH} high (the layer {@code layerH} high): at least 1. */
    public static int scale(int frameH, int layerH) {
        if (layerH <= 0) {
            return 1;
        }
        return Math.max(1, Math.round(frameH / (float) layerH));
    }

    /**
     * The two parts to draw: {srcY0, srcY1, dstX, dstY, dstW, dstH} for the top half, then the same
     * for the bottom half (12 numbers): layer rows srcY0..srcY1 (all its columns) into that rectangle.
     */
    public static int[] parts(int x, int y, int w, int h, int layerW, int layerH) {
        int q = scale(h, layerH);
        int mid = layerH / 2;
        int bottomRows = layerH - mid;
        return new int[] {
            0, mid, x, y, layerW * q, mid * q,
            mid, layerH, x, y + h - bottomRows * q, layerW * q, bottomRows * q,
        };
    }

    /**
     * Tools (desktop runner, tests): the frame ({@code w x h}) scaled {@code k} times (nearest) with the
     * layer ({@code lw x lh}, may be null) over it as {@link #parts} places it; {@code w*k x h*k} opaque ARGB.
     */
    public static int[] compose(int[] frame, int w, int h, int[] layer, int lw, int lh, int k) {
        int ow = w * k, oh = h * k;
        int[] out = new int[ow * oh];
        for (int y = 0; y < oh; y++) {
            int src = (y / k) * w, row = y * ow;
            for (int x = 0; x < ow; x++) {
                out[row + x] = frame[src + x / k] | 0xFF000000;
            }
        }
        if (layer == null) {
            return out;
        }
        int[] p = parts(0, 0, ow, oh, lw, lh);
        int q = scale(oh, lh);
        for (int part = 0; part < 2; part++) {
            int sy0 = p[part * 6], sy1 = p[part * 6 + 1], dx = p[part * 6 + 2], dy = p[part * 6 + 3];
            for (int sy = sy0; sy < sy1; sy++) {
                for (int sx = 0; sx < lw; sx++) {
                    int v = layer[sy * lw + sx];
                    int a = v >>> 24;
                    if (a == 0) {
                        continue;
                    }
                    for (int yy = 0; yy < q; yy++) {
                        int ty = dy + (sy - sy0) * q + yy;
                        if (ty < 0 || ty >= oh) {
                            continue;
                        }
                        for (int xx = 0; xx < q; xx++) {
                            int tx = dx + sx * q + xx;
                            if (tx < 0 || tx >= ow) {
                                continue;
                            }
                            int i = ty * ow + tx;
                            out[i] = a == 255 ? v : over(v, out[i], a);
                        }
                    }
                }
            }
        }
        return out;
    }

    private static int over(int s, int d, int a) {
        int na = 255 - a;
        int r = ((s >> 16 & 0xFF) * a + (d >> 16 & 0xFF) * na) / 255;
        int g = ((s >> 8 & 0xFF) * a + (d >> 8 & 0xFF) * na) / 255;
        int b = ((s & 0xFF) * a + (d & 0xFF) * na) / 255;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
}
