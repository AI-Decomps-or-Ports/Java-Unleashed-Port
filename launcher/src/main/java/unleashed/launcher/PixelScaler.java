package unleashed.launcher;

/**
 * The "Smooth" scaling's first step: a pixel-art upscaler, Scale2x / Scale3x (Andrea Mazzoleni's
 * AdvMAME2x / 3x, the EPX rules), written for this port from the published rules. It enlarges each
 * pixel to 2x2 or 3x3 and rounds off staircase edges by copying a neighbour's colour into a corner
 * where two neighbours of the same colour meet; flat areas and straight edges stay exactly as they
 * are, and no new colours are made. The game screen (Android's GameView, the PC's GameWindow) then
 * scales the result to the screen with bilinear filtering, so diagonals and curves come out smooth
 * and soft instead of blocky. Shared by both platforms (it was Android's own before the PC got SCALING).
 *
 * <p>Plain Java on {@code int[]} pixels (any format: only equality is compared), no allocation per
 * frame: the caller owns the output array ({@code w * f * h * f}).
 */
public final class PixelScaler {
    private PixelScaler() {}

    /** Scales {@code src} ({@code w} x {@code h}) by {@code factor} (2 or 3) into {@code dst}. */
    public static void scale(int[] src, int w, int h, int[] dst, int factor) {
        if (factor == 3) {
            scale3x(src, w, h, dst);
        } else if (factor == 2) {
            scale2x(src, w, h, dst);
        } else {
            throw new IllegalArgumentException("factor " + factor);
        }
    }

    /**
     * Scale2x. For pixel E with B above, D left, F right, H below (edges repeat the border pixel),
     * when B!=H and D!=F: top-left = D==B ? D : E, top-right = B==F ? F : E, bottom-left =
     * D==H ? D : E, bottom-right = H==F ? F : E. Otherwise all four are E.
     */
    public static void scale2x(int[] src, int w, int h, int[] dst) {
        int dw = w * 2;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int up = y > 0 ? row - w : row;
            int down = y < h - 1 ? row + w : row;
            int o0 = y * 2 * dw;
            int o1 = o0 + dw;
            for (int x = 0; x < w; x++) {
                int l = x > 0 ? x - 1 : x;
                int r = x < w - 1 ? x + 1 : x;
                int e = src[row + x];
                int b = src[up + x];
                int d = src[row + l];
                int f = src[row + r];
                int hh = src[down + x];
                int ox = x * 2;
                if (b != hh && d != f) {
                    dst[o0 + ox] = d == b ? d : e;
                    dst[o0 + ox + 1] = b == f ? f : e;
                    dst[o1 + ox] = d == hh ? d : e;
                    dst[o1 + ox + 1] = hh == f ? f : e;
                } else {
                    dst[o0 + ox] = e;
                    dst[o0 + ox + 1] = e;
                    dst[o1 + ox] = e;
                    dst[o1 + ox + 1] = e;
                }
            }
        }
    }

    /**
     * Scale3x (AdvMAME3x). Neighbours A B C / D E F / G H I; when B!=H and D!=F:
     * E0 = D==B ? D : E; E1 = (D==B and E!=C) or (B==F and E!=A) ? B : E; E2 = B==F ? F : E;
     * E3 = (D==B and E!=G) or (D==H and E!=A) ? D : E; E4 = E; E5 = (B==F and E!=I) or (H==F and
     * E!=C) ? F : E; E6 = D==H ? D : E; E7 = (D==H and E!=I) or (H==F and E!=G) ? H : E;
     * E8 = H==F ? F : E. Otherwise all nine are E.
     */
    public static void scale3x(int[] src, int w, int h, int[] dst) {
        int dw = w * 3;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int up = y > 0 ? row - w : row;
            int down = y < h - 1 ? row + w : row;
            int o0 = y * 3 * dw;
            int o1 = o0 + dw;
            int o2 = o1 + dw;
            for (int x = 0; x < w; x++) {
                int l = x > 0 ? x - 1 : x;
                int r = x < w - 1 ? x + 1 : x;
                int e = src[row + x];
                int b = src[up + x];
                int d = src[row + l];
                int f = src[row + r];
                int hh = src[down + x];
                int ox = x * 3;
                if (b != hh && d != f) {
                    int a = src[up + l];
                    int c = src[up + r];
                    int g = src[down + l];
                    int i = src[down + r];
                    boolean db = d == b, bf = b == f, dh = d == hh, hf = hh == f;
                    dst[o0 + ox] = db ? d : e;
                    dst[o0 + ox + 1] = (db && e != c) || (bf && e != a) ? b : e;
                    dst[o0 + ox + 2] = bf ? f : e;
                    dst[o1 + ox] = (db && e != g) || (dh && e != a) ? d : e;
                    dst[o1 + ox + 1] = e;
                    dst[o1 + ox + 2] = (bf && e != i) || (hf && e != c) ? f : e;
                    dst[o2 + ox] = dh ? d : e;
                    dst[o2 + ox + 1] = (dh && e != i) || (hf && e != g) ? hh : e;
                    dst[o2 + ox + 2] = hf ? f : e;
                } else {
                    dst[o0 + ox] = e;
                    dst[o0 + ox + 1] = e;
                    dst[o0 + ox + 2] = e;
                    dst[o1 + ox] = e;
                    dst[o1 + ox + 1] = e;
                    dst[o1 + ox + 2] = e;
                    dst[o2 + ox] = e;
                    dst[o2 + ox + 1] = e;
                    dst[o2 + ox + 2] = e;
                }
            }
        }
    }

    /**
     * The factor to use for a picture shown {@code screenScale} times its size: 3 when the screen
     * enlarges it 4x or more (the bilinear step then only spreads each upscaled pixel over 1.3 to
     * 1.8 screen pixels), else 2.
     */
    public static int factorFor(float screenScale) {
        return screenScale >= 4f ? 3 : 2;
    }
}
