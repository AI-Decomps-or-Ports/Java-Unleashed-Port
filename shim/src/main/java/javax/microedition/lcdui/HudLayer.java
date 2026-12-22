package javax.microedition.lcdui;

/**
 * PORT (HUD = MOBILE with the CLASSIC art, docs/ART.md "HUD layer"): the 240x320 HUD as a layer of its
 * own over a plain (1/1) game screen, so the game's 176x220 art keeps whole pixels and the HUD keeps its
 * own. The layer is 5/4 the game screen (220x275 for 176x220); the platform scales the screen and the
 * layer each at its own pixel size and puts the layer over the screen ({@link unleashed.port.HudLayerFit}).
 *
 * <p>Order: what the game draws on the screen after the HUD (soft keys, dialog boxes, fades, the pause
 * and result panels, the next frame's stage) must cover it, as when the HUD was drawn on the screen. So
 * while a HUD is on the layer, every pixel the screen's Graphics writes on a row the HUD reaches is marked
 * (rectangles for solid fills and opaque images, the drawn pixels for images with transparency); the
 * platform gets the layer without the HUD pixels whose screen pixel was drawn over since. Drawing the HUD
 * again clears the marks; once nothing of it shows, the layer is off until the next HUD.
 *
 * <p>Only while a platform takes the layer ({@link DisplayAccess#setHudLayerSupported}) and the screen is
 * drawn at 1/1; otherwise the HUD is drawn on the screen as before. All state is used holding Display.LOCK.
 */
final class HudLayer {
    private HudLayer() {
    }

    /** The platform draws the layer (Host.presentHud). */
    static volatile boolean supported;
    /** The layer: lw x lh ARGB, alpha 0 = see-through. */
    static int[] pixels = new int[0];
    static int lw, lh;
    /** Screen pixels (sw x sh) drawn since the HUD was: 1 = covered. */
    static byte[] covered = new byte[0];
    static int sw, sh;
    /** Screen rows the HUD reaches. */
    static boolean[] hudRow = new boolean[0];
    /** A HUD is on the layer and may show. */
    static boolean active;
    /** What the platform gets: the layer less the covered pixels. */
    private static int[] shown = new int[0];

    /** The layer's size for a screen {@code w} wide: 5/4, rounded up so every screen column has layer pixels. */
    static int layerSize(int v) {
        return (v * 5 + 3) / 4;
    }

    /** Starts a HUD: the layer cleared, at the screen's size; its Graphics (5/4: drawNative puts 240x320 pixels 1:1). */
    static Graphics begin() {
        int w = Display.screenWidth, h = Display.screenHeight;
        int nw = layerSize(w), nh = layerSize(h);
        if (nw != lw || nh != lh) {
            lw = nw;
            lh = nh;
            pixels = new int[lw * lh];
            shown = new int[lw * lh];
        } else {
            java.util.Arrays.fill(pixels, 0);
        }
        if (w != sw || h != sh) {
            sw = w;
            sh = h;
            covered = new byte[sw * sh];
            hudRow = new boolean[sh];
        }
        active = false; // nothing marks while the HUD is drawn
        return new Graphics(pixels, lw, lh, null, 5, 4);
    }

    /** The HUD is drawn: from now on what the screen draws over it covers it. */
    static void end() {
        java.util.Arrays.fill(covered, (byte) 0);
        java.util.Arrays.fill(hudRow, false);
        boolean any = false;
        for (int y = 0; y < lh; y++) {
            int row = y * lw;
            for (int x = 0; x < lw; x++) {
                if ((pixels[row + x] >>> 24) != 0) {
                    int sy = Math.min(sh - 1, y * 4 / 5);
                    hudRow[sy] = true;
                    any = true;
                    break;
                }
            }
        }
        active = any;
    }

    /** Puts {@code layer} (a copy of {@link #visible}) back as the HUD, nothing covered yet. */
    static void restore(int[] layer) {
        if (layer == null || layer.length != lw * lh || pixels.length != layer.length) {
            return;
        }
        begin();
        System.arraycopy(layer, 0, pixels, 0, layer.length);
        end();
    }

    /** No HUD on the layer. */
    static void clear() {
        active = false;
    }

    /** True if the screen's Graphics should mark row {@code y}. */
    static boolean marks(int y) {
        return active && y >= 0 && y < sh && hudRow[y];
    }

    /** Marks screen rectangle [x0, x1) x [y0, y1) (already clipped to the screen) as drawn over. */
    static void cover(long x0, long y0, long x1, long y1) {
        if (!active) {
            return;
        }
        int a = (int) Math.max(0, x0), b = (int) Math.min(sw, x1);
        if (a >= b) {
            return;
        }
        for (int y = (int) Math.max(0, y0), e = (int) Math.min(sh, y1); y < e; y++) {
            if (hudRow[y]) {
                java.util.Arrays.fill(covered, y * sw + a, y * sw + b, (byte) 1);
            }
        }
    }

    /** The whole screen was replaced (DisplayAccess.restoreScreen). */
    static void coverAll() {
        if (active) {
            java.util.Arrays.fill(covered, (byte) 1);
        }
    }

    /**
     * The layer as it shows now (the HUD less what was drawn over it), into {@link #shown}; null when
     * nothing shows (the layer is then off until the next HUD).
     */
    static int[] visible() {
        if (!active) {
            return null;
        }
        boolean any = false;
        for (int y = 0; y < lh; y++) {
            int row = y * lw;
            int sy = Math.min(sh - 1, y * 4 / 5);
            if (!hudRow[sy]) {
                java.util.Arrays.fill(shown, row, row + lw, 0);
                continue;
            }
            int srow = sy * sw;
            for (int x = 0; x < lw; x++) {
                int p = pixels[row + x];
                if ((p >>> 24) != 0 && covered[srow + Math.min(sw - 1, x * 4 / 5)] == 0) {
                    shown[row + x] = p;
                    any = true;
                } else {
                    shown[row + x] = 0;
                }
            }
        }
        if (!any) {
            active = false;
            return null;
        }
        return shown;
    }
}
