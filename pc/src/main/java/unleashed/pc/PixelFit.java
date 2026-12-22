package unleashed.pc;

/**
 * Where a picture goes in a window, with square, sharp pixels: centred, as big as fits. With
 * {@code whole} the scale is a whole number (every game pixel the same size; may leave borders);
 * otherwise the largest size that fits (pixels may differ by one screen pixel; still drawn with
 * nearest neighbour, never blurred). Below 1x it shrinks to fit. Returns {x, y, w, h}.
 */
final class PixelFit {
    private PixelFit() {}

    static int[] fit(int viewW, int viewH, int w, int h, boolean whole) {
        if (viewW <= 0 || viewH <= 0 || w <= 0 || h <= 0) return new int[] {0, 0, 0, 0};
        double scale = Math.min((double) viewW / w, (double) viewH / h);
        int dw, dh;
        if (whole && scale >= 1) {
            int s = (int) Math.floor(scale);
            dw = w * s;
            dh = h * s;
        } else {
            dw = Math.min(viewW, (int) Math.round(w * scale));
            dh = Math.min(viewH, (int) Math.round(h * scale));
        }
        return new int[] {(viewW - dw) / 2, (viewH - dh) / 2, dw, dh};
    }

    /** The largest whole scale at which a w x h picture fits in {@code maxW} x {@code maxH} (at least 1). */
    static int wholeScale(int maxW, int maxH, int w, int h) {
        return Math.max(1, Math.min(maxW / Math.max(1, w), maxH / Math.max(1, h)));
    }
}
