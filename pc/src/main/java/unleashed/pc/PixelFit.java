package unleashed.pc;

/**
 * Where a picture goes in a window, always drawn with nearest neighbour (sharp, never blurred):
 * centred, as big as fits. With {@code whole} the scale is a whole number (every game pixel the same
 * size; may leave borders). Otherwise (FILL) the largest size that fits; a few rows or columns of
 * game pixels are one screen pixel bigger than the rest. Below 1x it shrinks to fit. Returns
 * {x, y, w, h}.
 *
 * <p>FILL and the screen's shape: the game's widescreen width is a whole, even number of game
 * pixels, so a picture made for the screen's shape can still be a game pixel or two narrower (or
 * shorter) than the screen (1920x1080: 390x220, which at the screen's height is 1915 wide; the
 * MOBILE JAVA art's 487x275 on 1366x768 is 1360). Rather than leave a bar a few screen pixels wide,
 * FILL then covers that side too: the pixels are at most {@link #SNAP_PERCENT}% wider than tall,
 * which can't be seen.
 */
final class PixelFit {
    /** FILL covers the whole side when the gap there is at most this share of it (the pixels then are at most 1 % wider than tall). */
    static final double SNAP_PERCENT = 1.0;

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
            if (!whole) {
                if (snaps(viewW - dw, viewW)) dw = viewW;
                if (snaps(viewH - dh, viewH)) dh = viewH;
            }
        }
        return new int[] {(viewW - dw) / 2, (viewH - dh) / 2, dw, dh};
    }

    /** A gap this small (at most 1 % of the side: a game pixel or two) is covered instead of left black. */
    private static boolean snaps(int gap, int side) {
        return gap > 0 && gap * 100.0 <= SNAP_PERCENT * side;
    }

    /** The largest whole scale at which a w x h picture fits in {@code maxW} x {@code maxH} (at least 1). */
    static int wholeScale(int maxW, int maxH, int w, int h) {
        return Math.max(1, Math.min(maxW / Math.max(1, w), maxH / Math.max(1, h)));
    }
}
