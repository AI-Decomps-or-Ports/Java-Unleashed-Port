package javax.microedition.lcdui;

/**
 * MIDP 2.0 Graphics, drawn in software into an ARGB pixel array: the screen's framebuffer or a
 * mutable {@link Image}'s pixels. Both destinations are opaque (MIDP: the display and mutable
 * images have no alpha), so every pixel written here has alpha 0xFF.
 *
 * <p>Coordinates: {@link #translate} moves the origin; the clip is kept in destination (device)
 * coordinates exactly as set, and is intersected with the destination's bounds only when
 * pixels are written, so {@link #getClipX()} etc. return what was set (relative to the origin).
 *
 * <p>Pixel rules where MIDP leaves them open (it does not define which pixels a slanted line,
 * triangle or arc covers): lines and triangles follow Java2D's rules exactly (what FreeJ2ME
 * draws); arcs cover the pixels whose center lies inside (fillArc) or on (drawArc) the ellipse,
 * which can differ from Java2D by a pixel here and there.
 */
public class Graphics {
    public static final int HCENTER = 1;
    public static final int VCENTER = 2;
    public static final int LEFT = 4;
    public static final int RIGHT = 8;
    public static final int TOP = 16;
    public static final int BOTTOM = 32;
    public static final int BASELINE = 64;
    public static final int SOLID = 0;
    public static final int DOTTED = 1;

    // drawRegion transforms (the values of javax.microedition.lcdui.game.Sprite's constants).
    private static final int TRANS_NONE = 0;
    private static final int TRANS_MIRROR_ROT180 = 1;
    private static final int TRANS_MIRROR = 2;
    private static final int TRANS_ROT180 = 3;
    private static final int TRANS_MIRROR_ROT270 = 4;
    private static final int TRANS_ROT90 = 5;
    private static final int TRANS_ROT270 = 6;
    private static final int TRANS_MIRROR_ROT90 = 7;

    /** Destination pixels, {@code width * height}, row by row. */
    final int[] pixels;
    final int width;
    final int height;
    /** The mutable image drawn into, or null for the screen. */
    final Image target;

    private int transX;
    private int transY;
    /** Clip in destination coordinates, as set (may extend past the destination). */
    private int clipX;
    private int clipY;
    private int clipW;
    private int clipH;
    private int color;
    private Font font;
    private int strokeStyle;
    /**
     * PORT (stages125): 255 = images drawn as they are (always, unless set). Below 255, every image pixel
     * that is not fully transparent is drawn with this alpha instead of its own, as the 240x320 build
     * draws its after-images (it sets the alpha of a sprite palette's colours).
     */
    private int portAlpha = 255;

    Graphics(int[] pixels, int width, int height, Image target) {
        this(pixels, width, height, target, 1, 1);
    }

    /**
     * PORT (ART: MOBILE JAVA, docs/ART.md): a screen drawn at {@code sn/sd} times the game's size
     * ({@code width x height} are the device pixels). Every call still takes the game's (logical)
     * coordinates; images are drawn nearest-neighbour (sharp, no smoothing), and
     * {@link #drawNative} puts the 240x320 art in at its own pixel size. 1/1 = the plain MIDP screen.
     */
    Graphics(int[] pixels, int width, int height, Image target, int sn, int sd) {
        this.pixels = pixels;
        this.width = width;
        this.height = height;
        this.target = target;
        this.sn = sn;
        this.sd = sd;
        reset();
    }

    // ---- PORT (ART: MOBILE JAVA): the render scale (1/1 everywhere except a hi-res screen) ----
    private final int sn;
    private final int sd;
    /** True while a scaled call runs its device-pixel version. */
    private boolean inDevice;
    private int saveTX, saveTY, saveCX, saveCY, saveCW, saveCH;

    /** Render scale numerator: device pixels per {@link #renderScaleDen} game pixels (1 = plain). */
    public int renderScaleNum() {
        return sn;
    }

    public int renderScaleDen() {
        return sd;
    }

    private boolean sc() {
        return sn != sd && !inDevice;
    }

    /** Game (absolute, translated) coordinate to device pixel: the left/top edge of that game pixel. */
    private long dev(long v) {
        return Math.floorDiv(v * sn, sd);
    }

    /** Device pixel to the game pixel it belongs to. */
    private long logical(long d) {
        return Math.floorDiv(sd * (d + 1) - 1, sn);
    }

    /** Switches to device pixels: translation 0, the clip scaled. */
    private void enterDevice() {
        saveTX = transX;
        saveTY = transY;
        saveCX = clipX;
        saveCY = clipY;
        saveCW = clipW;
        saveCH = clipH;
        long x0 = dev(clipX), y0 = dev(clipY), x1 = dev((long) clipX + clipW), y1 = dev((long) clipY + clipH);
        transX = 0;
        transY = 0;
        clipX = clampInt(x0);
        clipY = clampInt(y0);
        clipW = clampInt(Math.max(0, x1 - x0));
        clipH = clampInt(Math.max(0, y1 - y0));
        inDevice = true;
    }

    private void exitDevice() {
        transX = saveTX;
        transY = saveTY;
        clipX = saveCX;
        clipY = saveCY;
        clipW = saveCW;
        clipH = saveCH;
        inDevice = false;
    }

    /**
     * PORT (ART: MOBILE JAVA): draws {@code img} at its own pixel size, its top-left (after
     * {@code transform}) at the device pixel of game position (x, y) plus ({@code ox}, {@code oy})
     * device pixels. On a plain screen that is just drawRegion at (x + ox, y + oy).
     */
    /**
     * PORT (stages125): device pixels added to every drawNative on a scaled screen while set (the game sets it
     * around one actor's drawing, so a piece lands on its exact 240x320 pixel); 0 otherwise.
     */
    public static int nativeShiftX, nativeShiftY;

    public void drawNative(Image img, int x, int y, int ox, int oy, int transform) {
        if (sn == sd || inDevice) {
            drawRegion(img, 0, 0, img.width, img.height, transform, x + ox, y + oy, TOP | LEFT);
            return;
        }
        long dx = dev((long) x + transX) + ox + nativeShiftX, dy = dev((long) y + transY) + oy + nativeShiftY;
        enterDevice();
        try {
            drawRegion(img, 0, 0, img.width, img.height, transform, (int) dx, (int) dy, TOP | LEFT);
        } finally {
            exitDevice();
        }
    }

    /** Fills game rectangle (x, y, w, h) (absolute) on a scaled screen. */
    private void fillScaled(long x, long y, long w, long h) {
        long x0 = dev(x), y0 = dev(y), x1 = dev(x + w), y1 = dev(y + h);
        enterDevice();
        try {
            fillRect((int) x0, (int) y0, (int) (x1 - x0), (int) (y1 - y0));
        } finally {
            exitDevice();
        }
    }

    /** The state MIDP gives a new Graphics: origin 0,0, clip = all, black, default font, solid. */
    final void reset() {
        transX = 0;
        transY = 0;
        clipX = 0;
        clipY = 0;
        clipW = sn == sd ? width : (int) Math.floorDiv((long) width * sd, sn);
        clipH = sn == sd ? height : (int) Math.floorDiv((long) height * sd, sn);
        color = 0;
        font = Font.getDefaultFont();
        strokeStyle = SOLID;
        portAlpha = 255;
    }

    // ---------------------------------------------------------------- state

    /** PORT (stages125): see {@link #portAlpha}; 255 turns it off. */
    public void setPortAlpha(int alpha) {
        portAlpha = Math.max(0, Math.min(255, alpha));
    }

    /**
     * PORT (stages125): see {@link #portAlpha}: every image pixel that is not fully transparent is drawn opaque (its
     * own colour at alpha 255), as the 240x320 build draws a sprite whose palette alpha it has set back to 255.
     * {@link #setPortAlpha}(255) turns it off.
     */
    public void setPortAlphaOpaque() {
        portAlpha = 256;
    }

    /** PORT (stages125): see {@link #portAlpha}. */
    public int getPortAlpha() {
        return portAlpha;
    }

    public void translate(int x, int y) {
        transX += x;
        transY += y;
    }

    public int getTranslateX() {
        return transX;
    }

    public int getTranslateY() {
        return transY;
    }

    public int getColor() {
        return color;
    }

    public int getRedComponent() {
        return (color >> 16) & 0xFF;
    }

    public int getGreenComponent() {
        return (color >> 8) & 0xFF;
    }

    public int getBlueComponent() {
        return color & 0xFF;
    }

    public int getGrayScale() {
        // MIDP: the gray level of the current color (any reasonable mapping); we use the average.
        return (getRedComponent() + getGreenComponent() + getBlueComponent()) / 3;
    }

    public void setColor(int red, int green, int blue) {
        if (red < 0 || red > 255 || green < 0 || green > 255 || blue < 0 || blue > 255) {
            throw new IllegalArgumentException("color component out of range");
        }
        color = (red << 16) | (green << 8) | blue;
    }

    public void setColor(int rgb) {
        color = rgb & 0xFFFFFF;
    }

    public void setGrayScale(int value) {
        if (value < 0 || value > 255) {
            throw new IllegalArgumentException("gray out of range");
        }
        setColor(value, value, value);
    }

    public Font getFont() {
        return font;
    }

    public void setFont(Font font) {
        this.font = font == null ? Font.getDefaultFont() : font;
    }

    public void setStrokeStyle(int style) {
        if (style != SOLID && style != DOTTED) {
            throw new IllegalArgumentException("stroke style");
        }
        strokeStyle = style;
    }

    public int getStrokeStyle() {
        return strokeStyle;
    }

    public int getDisplayColor(int color) {
        return color & 0xFFFFFF;
    }

    // ---------------------------------------------------------------- clip

    public int getClipX() {
        return clipX - transX;
    }

    public int getClipY() {
        return clipY - transY;
    }

    public int getClipWidth() {
        return clipW;
    }

    public int getClipHeight() {
        return clipH;
    }

    public void clipRect(int x, int y, int w, int h) {
        long x0 = Math.max((long) clipX, (long) x + transX);
        long y0 = Math.max((long) clipY, (long) y + transY);
        long x1 = Math.min((long) clipX + clipW, (long) x + transX + w);
        long y1 = Math.min((long) clipY + clipH, (long) y + transY + h);
        clipX = clampInt(x0);
        clipY = clampInt(y0);
        clipW = clampInt(Math.max(0, x1 - x0));
        clipH = clampInt(Math.max(0, y1 - y0));
    }

    public void setClip(int x, int y, int w, int h) {
        clipX = x + transX;
        clipY = y + transY;
        clipW = w;
        clipH = h;
    }

    private static int clampInt(long v) {
        return v > Integer.MAX_VALUE ? Integer.MAX_VALUE : v < Integer.MIN_VALUE ? Integer.MIN_VALUE : (int) v;
    }

    /** Effective clip: [cx0, cx1) x [cy0, cy1), within the destination. */
    private int cx0;
    private int cy0;
    private int cx1;
    private int cy1;

    /** Computes the effective clip; returns false if it is empty. */
    private boolean clipBounds() {
        if (sc()) {
            long a0 = Math.max(0, dev(clipX)), b0 = Math.max(0, dev(clipY));
            long a1 = Math.min(width, clipW <= 0 ? a0 : dev((long) clipX + clipW));
            long b1 = Math.min(height, clipH <= 0 ? b0 : dev((long) clipY + clipH));
            if (a0 >= a1 || b0 >= b1) {
                return false;
            }
            cx0 = (int) a0;
            cy0 = (int) b0;
            cx1 = (int) a1;
            cy1 = (int) b1;
            return true;
        }
        long x0 = Math.max(0, clipX);
        long y0 = Math.max(0, clipY);
        long x1 = Math.min(width, clipW <= 0 ? x0 : (long) clipX + clipW);
        long y1 = Math.min(height, clipH <= 0 ? y0 : (long) clipY + clipH);
        if (x0 >= x1 || y0 >= y1) {
            return false;
        }
        cx0 = (int) x0;
        cy0 = (int) y0;
        cx1 = (int) x1;
        cy1 = (int) y1;
        return true;
    }

    private int solid() {
        return 0xFF000000 | color;
    }

    // ---------------------------------------------------------------- lines and rectangles

    public void drawLine(int x1, int y1, int x2, int y2) {
        if (sc()) {
            if (strokeStyle == SOLID && (x1 == x2 || y1 == y2)) {
                fillScaled((long) Math.min(x1, x2) + transX, (long) Math.min(y1, y2) + transY,
                        Math.abs((long) x2 - x1) + 1, Math.abs((long) y2 - y1) + 1);
                return;
            }
            long ax = dev((long) x1 + transX), ay = dev((long) y1 + transY), bx = dev((long) x2 + transX), by = dev((long) y2 + transY);
            enterDevice();
            try {
                drawLine((int) ax, (int) ay, (int) bx, (int) by);
            } finally {
                exitDevice();
            }
            return;
        }
        if (!clipBounds()) {
            return;
        }
        int c = solid();
        long ax = (long) x1 + transX;
        long ay = (long) y1 + transY;
        long bx = (long) x2 + transX;
        long by = (long) y2 + transY;
        if (strokeStyle == SOLID && ay == by) {
            hspan(Math.min(ax, bx), Math.max(ax, bx), ay, c);
            return;
        }
        if (strokeStyle == SOLID && ax == bx) {
            vspan(ax, Math.min(ay, by), Math.max(ay, by), c);
            return;
        }
        line(ax, ay, bx, by, c);
    }

    /**
     * Bresenham line in destination coordinates, both ends included. The error term starts at
     * minus half the major length and the minor step is taken when it reaches 0: the variant
     * Java2D uses, so lines come out as in FreeJ2ME (checked on thousands of random lines).
     */
    private void line(long ax, long ay, long bx, long by, int c) {
        long dx = bx - ax;
        long dy = by - ay;
        long adx = Math.abs(dx);
        long ady = Math.abs(dy);
        boolean xMajor = adx >= ady;
        int sx = dx < 0 ? -1 : 1;
        int sy = dy < 0 ? -1 : 1;
        long errMajor = 2 * (xMajor ? ady : adx);
        long errMinor = 2 * (xMajor ? adx : ady);
        long steps = (xMajor ? adx : ady) + 1;
        long error = -(errMinor / 2);
        long x = ax;
        long y = ay;
        boolean dotted = strokeStyle == DOTTED;
        for (long i = 0; i < steps; i++) {
            if (!dotted || (i & 1) == 0) {
                plot(x, y, c);
            }
            error += errMajor;
            if (xMajor) {
                x += sx;
            } else {
                y += sy;
            }
            if (error >= 0) {
                error -= errMinor;
                if (xMajor) {
                    y += sy;
                } else {
                    x += sx;
                }
            }
        }
    }

    private void plot(long x, long y, int c) {
        if (x >= cx0 && x < cx1 && y >= cy0 && y < cy1) {
            pixels[(int) y * width + (int) x] = c;
            if (HudLayer.active) {
                overHud(x, y, x + 1, y + 1);
            }
        }
    }

    // ---- PORT (HUD layer, javax.microedition.lcdui.HudLayer): what the screen draws over the HUD ----

    /** PORT (HUD layer): true if this Graphics draws on the screen (the display's framebuffer). */
    public boolean isScreen() {
        return onScreen();
    }

    /** True if this Graphics draws on the screen itself (not an image, not the HUD layer). */
    private boolean onScreen() {
        return target == null && pixels == Display.framebuffer;
    }

    /** Destination rectangle [x0, x1) x [y0, y1) (clipped) was drawn: it covers the HUD layer there. */
    private void overHud(long x0, long y0, long x1, long y1) {
        if (HudLayer.active && onScreen()) {
            HudLayer.cover(x0, y0, x1, y1);
        }
    }

    /** The HUD layer's marks for destination row {@code y} when this draws on the screen over the HUD there, else null. */
    private byte[] hudMarks(int y) {
        return HudLayer.active && onScreen() && HudLayer.marks(y) ? HudLayer.covered : null;
    }

    /** Horizontal run x0..x1 inclusive at y (destination coordinates). */
    private void hspan(long x0, long x1, long y, int c) {
        if (y < cy0 || y >= cy1) {
            return;
        }
        int a = (int) Math.max(x0, cx0);
        int b = (int) Math.min(x1, cx1 - 1);
        if (a > b) {
            return;
        }
        int row = (int) y * width;
        if (HudLayer.active) {
            overHud(a, y, b + 1, y + 1);
        }
        if (strokeStyle == DOTTED) {
            for (int x = a; x <= b; x++) {
                if (((x - x0) & 1) == 0) {
                    pixels[row + x] = c;
                }
            }
            return;
        }
        java.util.Arrays.fill(pixels, row + a, row + b + 1, c);
    }

    /** Vertical run y0..y1 inclusive at x (destination coordinates). */
    private void vspan(long x, long y0, long y1, int c) {
        if (x < cx0 || x >= cx1) {
            return;
        }
        int a = (int) Math.max(y0, cy0);
        int b = (int) Math.min(y1, cy1 - 1);
        if (HudLayer.active) {
            overHud(x, a, x + 1, b + 1);
        }
        for (int y = a; y <= b; y++) {
            if (strokeStyle == DOTTED && ((y - y0) & 1) != 0) {
                continue;
            }
            pixels[y * width + (int) x] = c;
        }
    }

    public void fillRect(int x, int y, int w, int h) {
        if (sc()) {
            if (w > 0 && h > 0) {
                fillScaled((long) x + transX, (long) y + transY, w, h);
            }
            return;
        }
        if (w <= 0 || h <= 0 || !clipBounds()) {
            return;
        }
        long x0 = Math.max((long) x + transX, cx0);
        long y0 = Math.max((long) y + transY, cy0);
        long x1 = Math.min((long) x + transX + w, cx1);
        long y1 = Math.min((long) y + transY + h, cy1);
        if (x0 >= x1 || y0 >= y1) {
            return;
        }
        int c = solid();
        if (HudLayer.active) {
            overHud(x0, y0, x1, y1);
        }
        // the first row filled, the others copied from it (System.arraycopy is native even where
        // the VM interprets Arrays.fill: much faster on slow phones; the same pixels)
        int first = (int) y0 * width + (int) x0, n = (int) (x1 - x0);
        java.util.Arrays.fill(pixels, first, first + n, c);
        for (int yy = (int) y0 + 1; yy < y1; yy++) {
            System.arraycopy(pixels, first, pixels, yy * width + (int) x0, n);
        }
    }

    /** MIDP: the outline covers width + 1 by height + 1 pixels; nothing if either is negative. */
    public void drawRect(int x, int y, int w, int h) {
        if (sc() && strokeStyle == SOLID) {
            if (w >= 0 && h >= 0) {
                long ax = (long) x + transX, ay = (long) y + transY;
                fillScaled(ax, ay, (long) w + 1, 1);
                fillScaled(ax, ay + h, (long) w + 1, 1);
                fillScaled(ax, ay, 1, (long) h + 1);
                fillScaled(ax + w, ay, 1, (long) h + 1);
            }
            return;
        }
        if (w < 0 || h < 0 || !clipBounds()) {
            return;
        }
        int c = solid();
        long x0 = (long) x + transX;
        long y0 = (long) y + transY;
        long x1 = x0 + w;
        long y1 = y0 + h;
        hspan(x0, x1, y0, c);
        if (h > 0) {
            hspan(x0, x1, y1, c);
        }
        if (h > 1) {
            vspan(x0, y0 + 1, y1 - 1, c);
            if (w > 0) {
                vspan(x1, y0 + 1, y1 - 1, c);
            }
        }
    }

    public void drawRoundRect(int x, int y, int w, int h, int arcWidth, int arcHeight) {
        if (w < 0 || h < 0) {
            return;
        }
        int aw = Math.min(Math.abs(arcWidth), w);
        int ah = Math.min(Math.abs(arcHeight), h);
        if (aw == 0 || ah == 0) {
            drawRect(x, y, w, h);
            return;
        }
        int rx = aw / 2;
        int ry = ah / 2;
        drawLine(x + rx, y, x + w - rx, y);
        drawLine(x + rx, y + h, x + w - rx, y + h);
        drawLine(x, y + ry, x, y + h - ry);
        drawLine(x + w, y + ry, x + w, y + h - ry);
        drawArc(x, y, aw, ah, 90, 90);
        drawArc(x + w - aw, y, aw, ah, 0, 90);
        drawArc(x, y + h - ah, aw, ah, 180, 90);
        drawArc(x + w - aw, y + h - ah, aw, ah, 270, 90);
    }

    public void fillRoundRect(int x, int y, int w, int h, int arcWidth, int arcHeight) {
        if (sc()) {
            long x0 = dev((long) x + transX), y0 = dev((long) y + transY), x1 = dev((long) x + transX + w), y1 = dev((long) y + transY + h);
            enterDevice();
            try {
                fillRoundRect((int) x0, (int) y0, (int) (x1 - x0), (int) (y1 - y0), arcWidth * sn / sd, arcHeight * sn / sd);
            } finally {
                exitDevice();
            }
            return;
        }
        if (w <= 0 || h <= 0) {
            return;
        }
        int aw = Math.min(Math.abs(arcWidth), w);
        int ah = Math.min(Math.abs(arcHeight), h);
        if (aw == 0 || ah == 0) {
            fillRect(x, y, w, h);
            return;
        }
        if (!clipBounds()) {
            return;
        }
        // Each row: the rectangle narrowed by the corner ellipse (sampled at pixel centers).
        double rx = aw / 2.0;
        double ry = ah / 2.0;
        int c = solid();
        for (int row = 0; row < h; row++) {
            double py = row + 0.5;
            double inset = 0;
            double dy = 0;
            if (py < ry) {
                dy = ry - py;
            } else if (py > h - ry) {
                dy = py - (h - ry);
            }
            if (dy > 0) {
                double t = 1 - (dy * dy) / (ry * ry);
                inset = rx - rx * Math.sqrt(Math.max(0, t));
            }
            long left = (long) x + transX + (long) Math.ceil(inset - 0.5);
            long right = (long) x + transX + w - 1 - (long) Math.ceil(inset - 0.5);
            int old = strokeStyle;
            strokeStyle = SOLID;
            hspan(left, right, (long) y + transY + row, c);
            strokeStyle = old;
        }
    }

    // ---------------------------------------------------------------- triangles

    public void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3) {
        if (sc()) {
            long a = dev((long) x1 + transX), b = dev((long) y1 + transY), c = dev((long) x2 + transX);
            long d = dev((long) y2 + transY), e = dev((long) x3 + transX), f = dev((long) y3 + transY);
            enterDevice();
            try {
                fillTriangle((int) a, (int) b, (int) c, (int) d, (int) e, (int) f);
            } finally {
                exitDevice();
            }
            return;
        }
        if (!clipBounds()) {
            return;
        }
        fillPolygon(new long[] {(long) x1 + transX, (long) x2 + transX, (long) x3 + transX},
                new long[] {(long) y1 + transY, (long) y2 + transY, (long) y3 + transY}, solid());
    }

    private static final int ERR_MAX = 0x7fffffff;

    /**
     * Fills a polygon (even-odd rule) given in destination coordinates: a pixel is filled when its
     * center is inside. Pixels exactly on an edge are decided the way Java2D's span iterator does
     * (vertices moved by a quarter pixel, edges stepped with float start and fixed-point error),
     * so the result is the same as in FreeJ2ME (checked on 20000 random polygons, clipped and not).
     */
    private void fillPolygon(long[] xs, long[] ys, int c) {
        int n = xs.length;
        int[] curX = new int[n];
        int[] curY = new int[n];
        int[] lastY = new int[n];
        int[] err = new int[n];
        int[] bumpX = new int[n];
        int[] bumpErr = new int[n];
        int m = 0;
        int yMin = Integer.MAX_VALUE;
        int yMax = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float x0 = xs[i] + 0.25f;
            float y0 = ys[i] + 0.25f;
            float x1 = xs[j] + 0.25f;
            float y1 = ys[j] + 0.25f;
            if (y0 > y1) {
                float t = x0; x0 = x1; x1 = t;
                t = y0; y0 = y1; y1 = t;
            }
            // Rows whose center line y + 0.5 the edge crosses: [startY, endY).
            int startY = (int) Math.ceil(y0 - 0.5f);
            int endY = (int) Math.ceil(y1 - 0.5f);
            if (startY >= endY) {
                continue;
            }
            float dx = x1 - x0;
            float dy = y1 - y0;
            float slope = dx / dy;
            float yBump = startY + 0.5f - y0;
            x0 += yBump * dx / dy;
            int startX = (int) Math.ceil(x0 - 0.5f); // first pixel whose center is >= x0
            curX[m] = startX;
            curY[m] = startY;
            lastY[m] = endY;
            bumpX[m] = (int) Math.floor(slope);
            bumpErr[m] = (int) ((slope - Math.floor(slope)) * (double) ERR_MAX);
            err[m] = (int) ((x0 - (startX - 0.5f)) * (double) ERR_MAX);
            yMin = Math.min(yMin, startY);
            yMax = Math.max(yMax, endY);
            m++;
        }
        // Edges that start above the clip: step them down to it at once (the same arithmetic as
        // stepping row by row: the error carries into x every 2^31).
        int firstY = Math.max(yMin, cy0);
        for (int k = 0; k < m; k++) {
            if (curY[k] < firstY) {
                long rows = Math.min(firstY, lastY[k]) - (long) curY[k];
                long total = err[k] + rows * bumpErr[k];
                curX[k] = (int) (curX[k] + rows * bumpX[k] + (total >> 31));
                err[k] = (int) (total & ERR_MAX);
                curY[k] = (int) (curY[k] + rows);
            }
        }
        int[] cross = new int[m];
        int old = strokeStyle;
        strokeStyle = SOLID;
        for (int y = firstY; y < yMax && y < cy1; y++) {
            int count = 0;
            for (int k = 0; k < m; k++) {
                if (curY[k] <= y && y < lastY[k]) {
                    cross[count++] = curX[k];
                }
            }
            if (y >= cy0) {
                java.util.Arrays.sort(cross, 0, count);
                for (int k = 0; k + 1 < count; k += 2) {
                    hspan(cross[k], (long) cross[k + 1] - 1, y, c);
                }
            }
            for (int k = 0; k < m; k++) {
                if (curY[k] <= y && y < lastY[k]) {
                    curY[k]++;
                    int e = err[k] + bumpErr[k]; // wraps negative on carry
                    curX[k] += bumpX[k];
                    if (e < 0) {
                        curX[k]++;
                    }
                    err[k] = e & ERR_MAX;
                }
            }
        }
        strokeStyle = old;
    }

    // ---------------------------------------------------------------- arcs

    /**
     * MIDP: an arc of the ellipse inscribed in the rectangle (x, y, w, h), covering w + 1 by
     * h + 1 pixels; angles in degrees counterclockwise from 3 o'clock, measured against the
     * bounding box (45 degrees always points at its top right corner).
     */
    public void drawArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        if (sc()) {
            long x0 = dev((long) x + transX), y0 = dev((long) y + transY), x1 = dev((long) x + transX + w), y1 = dev((long) y + transY + h);
            enterDevice();
            try {
                drawArc((int) x0, (int) y0, (int) (x1 - x0), (int) (y1 - y0), startAngle, arcAngle);
            } finally {
                exitDevice();
            }
            return;
        }
        if (w < 0 || h < 0 || arcAngle == 0 || !clipBounds()) {
            return;
        }
        int c = solid();
        double cxd = x + transX + w / 2.0;
        double cyd = y + transY + h / 2.0;
        double rx = w / 2.0;
        double ry = h / 2.0;
        if (w == 0 || h == 0) {
            line((long) x + transX, (long) y + transY, (long) x + transX + w, (long) y + transY + h, c);
            return;
        }
        double from = startAngle;
        double sweep = arcAngle;
        if (sweep < 0) {
            from += sweep;
            sweep = -sweep;
        }
        if (sweep > 360) {
            sweep = 360;
        }
        // Step finely enough that consecutive points are at most a pixel apart.
        int steps = (int) Math.ceil(sweep / 360.0 * 2 * Math.PI * Math.max(rx, ry) * 2) + 1;
        long lastX = Long.MIN_VALUE;
        long lastY = Long.MIN_VALUE;
        for (int i = 0; i <= steps; i++) {
            double deg = from + sweep * i / steps;
            double rad = Math.toRadians(deg);
            // Angle measured against the bounding box: direction (cos, sin) scaled by the radii.
            double px = cxd + rx * Math.cos(rad);
            double py = cyd - ry * Math.sin(rad);
            long ix = Math.round(px);
            long iy = Math.round(py);
            // Points on the right / bottom of the box land on x + w / y + h (w + 1 pixels).
            if (ix != lastX || iy != lastY) {
                plot(ix, iy, c);
                lastX = ix;
                lastY = iy;
            }
        }
    }

    /**
     * MIDP: fills the pie-shaped area of the ellipse inscribed in (x, y, w, h) between the two
     * angles; covers w by h pixels. A pixel is in when its center is inside the ellipse and its
     * direction from the center, measured against the bounding box, is inside the arc.
     */
    public void fillArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        if (sc()) {
            long x0 = dev((long) x + transX), y0 = dev((long) y + transY), x1 = dev((long) x + transX + w), y1 = dev((long) y + transY + h);
            enterDevice();
            try {
                fillArc((int) x0, (int) y0, (int) (x1 - x0), (int) (y1 - y0), startAngle, arcAngle);
            } finally {
                exitDevice();
            }
            return;
        }
        if (w <= 0 || h <= 0 || arcAngle == 0 || !clipBounds()) {
            return;
        }
        int c = solid();
        double from = startAngle;
        double sweep = arcAngle;
        if (sweep < 0) {
            from += sweep;
            sweep = -sweep;
        }
        boolean full = sweep >= 360;
        from = ((from % 360) + 360) % 360;
        double rx = w / 2.0;
        double ry = h / 2.0;
        long ox = (long) x + transX;
        long oy = (long) y + transY;
        int y0 = (int) Math.max(oy, cy0);
        int y1 = (int) Math.min(oy + h, cy1);
        int x0 = (int) Math.max(ox, cx0);
        int x1 = (int) Math.min(ox + w, cx1);
        if (HudLayer.active) {
            overHud(x0, y0, x1, y1);
        }
        for (int py = y0; py < y1; py++) {
            double ny = (py + 0.5 - oy - ry) / ry; // -1..1, down is positive
            int row = py * width;
            for (int px = x0; px < x1; px++) {
                double nx = (px + 0.5 - ox - rx) / rx;
                if (nx * nx + ny * ny > 1.0) {
                    continue;
                }
                if (!full) {
                    // In normalized (bounding-box) space the angle is the MIDP angle.
                    double a = Math.toDegrees(Math.atan2(-ny, nx));
                    if (a < 0) {
                        a += 360;
                    }
                    double rel = a - from;
                    if (rel < 0) {
                        rel += 360;
                    }
                    if (rel > sweep) {
                        continue;
                    }
                }
                pixels[row + px] = c;
            }
        }
    }

    // ---------------------------------------------------------------- text

    public void drawString(String str, int x, int y, int anchor) {
        if (str == null) {
            throw new NullPointerException();
        }
        drawText(str.toCharArray(), 0, str.length(), x, y, anchor);
    }

    public void drawSubstring(String str, int offset, int len, int x, int y, int anchor) {
        if (str == null) {
            throw new NullPointerException();
        }
        if (offset < 0 || len < 0 || offset + len > str.length()) {
            throw new StringIndexOutOfBoundsException();
        }
        drawText(str.toCharArray(), offset, len, x, y, anchor);
    }

    public void drawChar(char character, int x, int y, int anchor) {
        drawText(new char[] {character}, 0, 1, x, y, anchor);
    }

    public void drawChars(char[] data, int offset, int length, int x, int y, int anchor) {
        if (data == null) {
            throw new NullPointerException();
        }
        if (offset < 0 || length < 0 || offset + length > data.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
        drawText(data, offset, length, x, y, anchor);
    }

    private void drawText(char[] chars, int offset, int len, int x, int y, int anchor) {
        if (!validTextAnchor(anchor)) {
            throw new IllegalArgumentException("anchor");
        }
        if (anchor == 0) {
            anchor = TOP | LEFT;
        }
        Font f = font;
        int textWidth = f.charsWidth(chars, offset, len);
        long px = (long) x + transX;
        long py = (long) y + transY;
        if ((anchor & HCENTER) != 0) {
            px -= textWidth / 2;
        } else if ((anchor & RIGHT) != 0) {
            px -= textWidth;
        }
        if ((anchor & BASELINE) != 0) {
            py -= f.getBaselinePosition();
        } else if ((anchor & BOTTOM) != 0) {
            py -= f.getHeight();
        }
        if (sc()) {
            drawTextScaled(chars, offset, len, px, py, f);
            return;
        }
        if (!clipBounds()) {
            return;
        }
        int c = solid();
        boolean bold = f.isBold();
        boolean underline = f.isUnderlined();
        boolean italic = f.isItalic();
        long startX = px;
        for (int i = 0; i < len; i++) {
            char ch = chars[offset + i];
            int[] glyph = DefaultFontData.glyph(ch);
            for (int row = 0; row < glyph.length; row++) {
                int bits = glyph[row];
                if (bits == 0) {
                    continue;
                }
                long shear = italic ? (DefaultFontData.BASELINE - DefaultFontData.TOP_PAD - 1 - row) / 3 : 0;
                for (int col = 0; col < DefaultFontData.GLYPH_WIDTH; col++) {
                    if ((bits & (1 << (DefaultFontData.GLYPH_WIDTH - 1 - col))) != 0) {
                        long gx = px + DefaultFontData.LEFT_PAD + col + shear;
                        long gy = py + DefaultFontData.TOP_PAD + row;
                        plot(gx, gy, c);
                        if (bold) {
                            plot(gx + 1, gy, c);
                        }
                    }
                }
            }
            px += f.charWidth(ch);
        }
        if (underline) {
            int old = strokeStyle;
            strokeStyle = SOLID;
            hspan(startX, startX + textWidth - 1, py + f.getBaselinePosition() + 1, c);
            strokeStyle = old;
        }
    }

    /** drawText on a scaled screen: each pixel of the built-in font becomes a block. */
    private void drawTextScaled(char[] chars, int offset, int len, long px, long py, Font f) {
        int c = solid();
        boolean bold = f.isBold();
        boolean italic = f.isItalic();
        long startX = px;
        int textWidth = f.charsWidth(chars, offset, len);
        for (int i = 0; i < len; i++) {
            char ch = chars[offset + i];
            int[] glyph = DefaultFontData.glyph(ch);
            for (int row = 0; row < glyph.length; row++) {
                int bits = glyph[row];
                if (bits == 0) {
                    continue;
                }
                long shear = italic ? (DefaultFontData.BASELINE - DefaultFontData.TOP_PAD - 1 - row) / 3 : 0;
                for (int col = 0; col < DefaultFontData.GLYPH_WIDTH; col++) {
                    if ((bits & (1 << (DefaultFontData.GLYPH_WIDTH - 1 - col))) != 0) {
                        long gx = px + DefaultFontData.LEFT_PAD + col + shear;
                        long gy = py + DefaultFontData.TOP_PAD + row;
                        fillScaled(gx, gy, bold ? 2 : 1, 1);
                    }
                }
            }
            px += f.charWidth(ch);
        }
        if (f.isUnderlined()) {
            fillScaled(startX, py + f.getBaselinePosition() + 1, textWidth, 1);
        }
        color = c & 0xFFFFFF;
    }

    // ---------------------------------------------------------------- images

    public void drawImage(Image img, int x, int y, int anchor) {
        if (img == null) {
            throw new NullPointerException();
        }
        if (!validImageAnchor(anchor)) {
            throw new IllegalArgumentException("anchor");
        }
        blit(img, 0, 0, img.width, img.height, TRANS_NONE, x, y, anchor);
    }

    public void drawRegion(Image src, int xSrc, int ySrc, int width, int height, int transform,
            int xDest, int yDest, int anchor) {
        if (src == null) {
            throw new NullPointerException();
        }
        if (target != null && src == target) {
            throw new IllegalArgumentException("source is the destination");
        }
        if (transform < 0 || transform > 7) {
            throw new IllegalArgumentException("transform");
        }
        if (!validImageAnchor(anchor)) {
            throw new IllegalArgumentException("anchor");
        }
        if (xSrc < 0 || ySrc < 0 || width < 0 || height < 0
                || (long) xSrc + width > src.width || (long) ySrc + height > src.height) {
            throw new IllegalArgumentException("region exceeds the source image");
        }
        blit(src, xSrc, ySrc, width, height, transform, xDest, yDest, anchor);
    }

    /** Copies (with alpha blending) a transformed region of {@code src}; arguments checked. */
    private void blit(Image src, int xs, int ys, int w, int h, int transform, int xd, int yd, int anchor) {
        if (sc()) {
            blitScaled(src, xs, ys, w, h, transform, xd, yd, anchor);
            return;
        }
        if (w == 0 || h == 0 || !clipBounds()) {
            return;
        }
        if (anchor == 0) {
            anchor = TOP | LEFT;
        }
        boolean swap = (transform & 4) != 0;
        int dw = swap ? h : w;
        int dh = swap ? w : h;
        long dx0 = (long) xd + transX;
        long dy0 = (long) yd + transY;
        if ((anchor & HCENTER) != 0) {
            dx0 -= dw / 2;
        } else if ((anchor & RIGHT) != 0) {
            dx0 -= dw;
        }
        if ((anchor & VCENTER) != 0) {
            dy0 -= dh / 2;
        } else if ((anchor & BOTTOM) != 0) {
            dy0 -= dh;
        }
        long ax0 = Math.max(dx0, cx0);
        long ay0 = Math.max(dy0, cy0);
        long ax1 = Math.min(dx0 + dw, cx1);
        long ay1 = Math.min(dy0 + dh, cy1);
        if (ax0 >= ax1 || ay0 >= ay1) {
            return;
        }
        // Source coordinates as a function of the offset (u, v) inside the destination rect:
        // sx = sx0 + sxu*u + sxv*v, sy = sy0 + syu*u + syv*v (MIDP's definitions of the transforms).
        int sx0, sxu, sxv, sy0, syu, syv;
        switch (transform) {
            case TRANS_NONE:          sx0 = 0;     sxu = 1;  sxv = 0;  sy0 = 0;     syu = 0;  syv = 1;  break;
            case TRANS_MIRROR_ROT180: sx0 = 0;     sxu = 1;  sxv = 0;  sy0 = h - 1; syu = 0;  syv = -1; break;
            case TRANS_MIRROR:        sx0 = w - 1; sxu = -1; sxv = 0;  sy0 = 0;     syu = 0;  syv = 1;  break;
            case TRANS_ROT180:        sx0 = w - 1; sxu = -1; sxv = 0;  sy0 = h - 1; syu = 0;  syv = -1; break;
            case TRANS_MIRROR_ROT270: sx0 = 0;     sxu = 0;  sxv = 1;  sy0 = 0;     syu = 1;  syv = 0;  break;
            case TRANS_ROT90:         sx0 = 0;     sxu = 0;  sxv = 1;  sy0 = h - 1; syu = -1; syv = 0;  break;
            case TRANS_ROT270:        sx0 = w - 1; sxu = 0;  sxv = -1; sy0 = 0;     syu = 1;  syv = 0;  break;
            default: /* TRANS_MIRROR_ROT90 */ sx0 = w - 1; sxu = 0;  sxv = -1; sy0 = h - 1; syu = -1; syv = 0;  break;
        }
        int sw = src.width;
        int[] sp = src.pixels;
        int stepU = sxu + syu * sw;
        int stepV = sxv + syv * sw;
        int u0 = (int) (ax0 - dx0);
        int v0 = (int) (ay0 - dy0);
        int base = (ys + sy0) * sw + (xs + sx0) + u0 * stepU + v0 * stepV;
        int cols = (int) (ax1 - ax0);
        final int pa = portAlpha;
        boolean opaque = !src.alpha && pa == 255;
        if (!opaque && pa == 255 && transform == TRANS_NONE && !src.mutable) {
            int[] runs = src.runs();
            if (runs != Image.NO_RUNS) {
                // all pixels fully opaque or fully transparent: copy each opaque run whole
                int[] rs = src.rowStart;
                int rx0 = xs + u0, rx1 = rx0 + cols;
                for (int y = (int) ay0, sy = ys + v0; y < ay1; y++, sy++) {
                    int rowD = y * width + (int) ax0 - rx0, rowS = sy * sw;
                    byte[] marks = HudLayer.active ? hudMarks(y) : null;
                    for (int k = rs[sy], e = rs[sy + 1]; k < e; k += 2) {
                        int a = Math.max(runs[k], rx0), b = Math.min(runs[k] + runs[k + 1], rx1);
                        if (a < b) {
                            System.arraycopy(sp, rowS + a, pixels, rowD + a, b - a);
                            if (marks != null) java.util.Arrays.fill(marks, rowD + a, rowD + b, (byte) 1);
                        }
                    }
                }
                return;
            }
        }
        if (opaque && HudLayer.active) {
            overHud(ax0, ay0, ax1, ay1);
        }
        for (int y = (int) ay0; y < ay1; y++) {
            int di = y * width + (int) ax0;
            int si = base;
            byte[] marks = !opaque && HudLayer.active ? hudMarks(y) : null;
            if (opaque) {
                if (stepU == 1) {
                    System.arraycopy(sp, si, pixels, di, cols);
                } else {
                    for (int i = 0; i < cols; i++) {
                        pixels[di + i] = sp[si];
                        si += stepU;
                    }
                }
            } else {
                for (int i = 0; i < cols; i++) {
                    int s = sp[si];
                    int a = s >>> 24;
                    if (pa != 255 && a != 0) {
                        a = pa; // PORT (stages125): see portAlpha
                        if (a == 256) {
                            pixels[di + i] = s | 0xFF000000;
                        } else if (a != 0) {
                            pixels[di + i] = blend(s, pixels[di + i], a);
                        }
                    } else if (a == 0xFF) {
                        pixels[di + i] = s;
                    } else if (a != 0) {
                        pixels[di + i] = blend(s, pixels[di + i], a);
                    }
                    if (marks != null && a != 0) {
                        marks[di + i] = 1;
                    }
                    si += stepU;
                }
            }
            base += stepV;
        }
    }

    /**
     * PORT (ART: MOBILE JAVA): blit on a scaled screen, nearest-neighbour: each device pixel takes
     * the image pixel of the game pixel it belongs to (sharp; no smoothing).
     */
    private void blitScaled(Image src, int xs, int ys, int w, int h, int transform, int xd, int yd, int anchor) {
        if (w == 0 || h == 0 || !clipBounds()) {
            return;
        }
        if (anchor == 0) {
            anchor = TOP | LEFT;
        }
        boolean swap = (transform & 4) != 0;
        int dw = swap ? h : w;
        int dh = swap ? w : h;
        long lx0 = (long) xd + transX;
        long ly0 = (long) yd + transY;
        if ((anchor & HCENTER) != 0) {
            lx0 -= dw / 2;
        } else if ((anchor & RIGHT) != 0) {
            lx0 -= dw;
        }
        if ((anchor & VCENTER) != 0) {
            ly0 -= dh / 2;
        } else if ((anchor & BOTTOM) != 0) {
            ly0 -= dh;
        }
        long ax0 = Math.max(dev(lx0), cx0), ay0 = Math.max(dev(ly0), cy0);
        long ax1 = Math.min(dev(lx0 + dw), cx1), ay1 = Math.min(dev(ly0 + dh), cy1);
        if (ax0 >= ax1 || ay0 >= ay1) {
            return;
        }
        int sx0, sxu, sxv, sy0, syu, syv;
        switch (transform) {
            case TRANS_NONE:          sx0 = 0;     sxu = 1;  sxv = 0;  sy0 = 0;     syu = 0;  syv = 1;  break;
            case TRANS_MIRROR_ROT180: sx0 = 0;     sxu = 1;  sxv = 0;  sy0 = h - 1; syu = 0;  syv = -1; break;
            case TRANS_MIRROR:        sx0 = w - 1; sxu = -1; sxv = 0;  sy0 = 0;     syu = 0;  syv = 1;  break;
            case TRANS_ROT180:        sx0 = w - 1; sxu = -1; sxv = 0;  sy0 = h - 1; syu = 0;  syv = -1; break;
            case TRANS_MIRROR_ROT270: sx0 = 0;     sxu = 0;  sxv = 1;  sy0 = 0;     syu = 1;  syv = 0;  break;
            case TRANS_ROT90:         sx0 = 0;     sxu = 0;  sxv = 1;  sy0 = h - 1; syu = -1; syv = 0;  break;
            case TRANS_ROT270:        sx0 = w - 1; sxu = 0;  sxv = -1; sy0 = 0;     syu = 1;  syv = 0;  break;
            default: /* TRANS_MIRROR_ROT90 */ sx0 = w - 1; sxu = 0;  sxv = -1; sy0 = h - 1; syu = -1; syv = 0;  break;
        }
        int sw = src.width;
        int[] sp = src.pixels;
        int cols = (int) (ax1 - ax0);
        int[] colOff = new int[cols]; // source offset of each device column (u part)
        for (int i = 0; i < cols; i++) {
            int u = (int) Math.min(dw - 1, Math.max(0, logical(ax0 + i) - lx0));
            colOff[i] = sxu * u + syu * u * sw;
        }
        final int pa = portAlpha;
        boolean opaque = !src.alpha && pa == 255;
        if (HudLayer.active) {
            overHud(ax0, ay0, ax1, ay1);
        }
        for (long y = ay0; y < ay1; y++) {
            int v = (int) Math.min(dh - 1, Math.max(0, logical(y) - ly0));
            int base = (ys + sy0) * sw + (xs + sx0) + sxv * v + syv * v * sw;
            int di = (int) y * width + (int) ax0;
            for (int i = 0; i < cols; i++) {
                int s = sp[base + colOff[i]];
                if (opaque) {
                    pixels[di + i] = s;
                    continue;
                }
                int a = s >>> 24;
                if (pa != 255 && a != 0) {
                    if (pa == 256) {
                        pixels[di + i] = s | 0xFF000000; // PORT (stages125): see setPortAlphaOpaque
                    } else if (pa != 0) {
                        pixels[di + i] = blend(s, pixels[di + i], pa); // PORT (stages125): see portAlpha
                    }
                } else if (a == 0xFF) {
                    pixels[di + i] = s;
                } else if (a != 0) {
                    pixels[di + i] = blend(s, pixels[di + i], a);
                }
            }
        }
    }

    /** MIDP 2.0: draws ARGB pixels; with processAlpha false they are treated as opaque. */
    public void drawRGB(int[] rgbData, int offset, int scanlength, int x, int y, int w, int h,
            boolean processAlpha) {
        if (rgbData == null) {
            throw new NullPointerException();
        }
        if (w <= 0 || h <= 0) {
            return;
        }
        long first = offset + Math.min(0L, (long) scanlength * (h - 1));
        long last = offset + Math.max(0L, (long) scanlength * (h - 1)) + w - 1;
        if (first < 0 || last >= rgbData.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
        if (sc()) {
            int[] copy = new int[w * h];
            for (int r = 0; r < h; r++) {
                System.arraycopy(rgbData, offset + r * scanlength, copy, r * w, w);
            }
            blitScaled(Image.createRGBImage(copy, w, h, processAlpha), 0, 0, w, h, TRANS_NONE, x, y, TOP | LEFT);
            return;
        }
        if (!clipBounds()) {
            return;
        }
        long dx0 = (long) x + transX;
        long dy0 = (long) y + transY;
        long ax0 = Math.max(dx0, cx0);
        long ay0 = Math.max(dy0, cy0);
        long ax1 = Math.min(dx0 + w, cx1);
        long ay1 = Math.min(dy0 + h, cy1);
        if (HudLayer.active && ax0 < ax1) {
            overHud(ax0, ay0, ax1, ay1);
        }
        for (long yy = ay0; yy < ay1; yy++) {
            int si = (int) (offset + (yy - dy0) * scanlength + (ax0 - dx0));
            int di = (int) yy * width + (int) ax0;
            for (long xx = ax0; xx < ax1; xx++, si++, di++) {
                int s = rgbData[si];
                if (!processAlpha) {
                    pixels[di] = s | 0xFF000000;
                    continue;
                }
                int a = s >>> 24;
                if (a == 0xFF) {
                    pixels[di] = s;
                } else if (a != 0) {
                    pixels[di] = blend(s, pixels[di], a);
                }
            }
        }
    }

    /** MIDP 2.0: copies a rectangle of this mutable image's own pixels elsewhere in it. */
    public void copyArea(int xSrc, int ySrc, int w, int h, int xDest, int yDest, int anchor) {
        if (target == null) {
            throw new IllegalStateException("copyArea on the display");
        }
        if (!validImageAnchor(anchor)) {
            throw new IllegalArgumentException("anchor");
        }
        long sx = (long) xSrc + transX;
        long sy = (long) ySrc + transY;
        if (w < 0 || h < 0 || sx < 0 || sy < 0 || sx + w > width || sy + h > height) {
            throw new IllegalArgumentException("region exceeds the image");
        }
        if (w == 0 || h == 0) {
            return;
        }
        Image copy = new Image(w, h, false, false);
        for (int row = 0; row < h; row++) {
            System.arraycopy(pixels, (int) ((sy + row) * width + sx), copy.pixels, row * w, w);
        }
        blit(copy, 0, 0, w, h, TRANS_NONE, xDest, yDest, anchor);
    }

    // ---------------------------------------------------------------- helpers

    /** Source-over blend of non-opaque {@code s} (alpha {@code a}, 1..254) onto opaque {@code d}. */
    static int blend(int s, int d, int a) {
        int na = 255 - a;
        int r = mul8(a, (s >> 16) & 0xFF) + mul8(na, (d >> 16) & 0xFF);
        int g = mul8(a, (s >> 8) & 0xFF) + mul8(na, (d >> 8) & 0xFF);
        int b = mul8(a, s & 0xFF) + mul8(na, d & 0xFF);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** a * b / 255, rounded. */
    static int mul8(int a, int b) {
        return (int) (((long) a * b * 0x10101L + 0x800000L) >>> 24);
    }

    /** MIDP anchor rules for images: one of LEFT/HCENTER/RIGHT and one of TOP/VCENTER/BOTTOM, or 0. */
    static boolean validImageAnchor(int anchor) {
        if (anchor == 0) {
            return true;
        }
        if ((anchor & ~(LEFT | HCENTER | RIGHT | TOP | VCENTER | BOTTOM)) != 0) {
            return false;
        }
        return oneOf(anchor & (LEFT | HCENTER | RIGHT)) && oneOf(anchor & (TOP | VCENTER | BOTTOM));
    }

    /** MIDP anchor rules for text: one of LEFT/HCENTER/RIGHT and one of TOP/BASELINE/BOTTOM, or 0. */
    static boolean validTextAnchor(int anchor) {
        if (anchor == 0) {
            return true;
        }
        if ((anchor & ~(LEFT | HCENTER | RIGHT | TOP | BASELINE | BOTTOM)) != 0) {
            return false;
        }
        return oneOf(anchor & (LEFT | HCENTER | RIGHT)) && oneOf(anchor & (TOP | BASELINE | BOTTOM));
    }

    private static boolean oneOf(int bits) {
        return bits != 0 && (bits & (bits - 1)) == 0;
    }
}
