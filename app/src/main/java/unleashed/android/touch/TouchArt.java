package unleashed.android.touch;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;

/**
 * Draws the touch controls as pixel art in the game's own menu style: bright azure with a lighter
 * bevel on the top left and a darker one on the bottom right, a dark navy outline, white pixel
 * lettering (Silkscreen) outlined in navy; pressed, a yellow ring inside the outline and a brighter
 * fill. Each control is drawn once into a small bitmap with one bitmap pixel per "cell" (the size of
 * a game pixel on screen when it fits), then scaled up without filtering; bitmaps are cached per
 * size and state. Nothing here comes from the game's own images.
 */
final class TouchArt {
    static final int AZURE = 0xFF03A1FB;
    static final int BEVEL = 0xFF76BDFE;
    static final int NAVY = 0xFF181858;
    static final int YELLOW = 0xFFFFE000;
    static final int AZURE_DARK = 0xFF0478D4;
    static final int AZURE_PRESSED = 0xFF45C4FF;
    static final int BEVEL_PRESSED = 0xFFC2E6FF;
    static final int WHITE = 0xFFFFFFFF;
    static final int SHADOW = 0x70000000;
    static final int HOLLOW = 0xFF0389E0;
    static final int NAVY_SOFT = 0xFF1A4C9C;

    /** One font pixel of Silkscreen is 1/8 of the text size; capitals are 5 font pixels tall. */
    static final int FONT_EM = 8;
    static final int CAP_HEIGHT = 5;

    private final Typeface font;
    private final Paint textPaint = new Paint();
    private final Map<String, Bitmap[]> cache = new HashMap<>();

    TouchArt(Typeface font) {
        this.font = font;
        textPaint.setAntiAlias(false);
        textPaint.setTypeface(font);
        textPaint.setTextSize(FONT_EM);
    }

    /** Silkscreen Bold from the app's assets (the default bold font if it can't be read). */
    static Typeface loadFont(Context c) {
        try {
            return Typeface.createFromAsset(c.getAssets(), "fonts/Silkscreen-Bold.ttf");
        } catch (RuntimeException e) {
            Log.w("TouchArt", "pixel font missing", e);
            return Typeface.DEFAULT_BOLD;
        }
    }

    /** Text width in cells at one cell per font pixel (without the side bearings). */
    int textCells(String s) {
        return Math.max(0, Math.round(textPaint.measureText(s)) - 2);
    }

    /**
     * The fewest cells across {@code c} needs (height for pills) so its label or icon fits with its
     * outline and bevel; used to pick a finer cell size for small controls.
     */
    int minCells(TouchControl c) {
        String label = c.label();
        switch (c.shape) {
            case ROUND: {
                double half = (label == null ? 6 : textCells(label)) / 2.0 + 7;
                return (int) Math.ceil(2 * Math.sqrt(half * half + 3.5 * 3.5));
            }
            case PILL: {
                int w = (label == null ? 8 : textCells(label)) + 8;
                return Math.max(11, (int) Math.ceil(w / c.aspect));
            }
            default:
                return 24;
        }
    }

    void clear() {
        // Not recycled: a frame being drawn may still hold one.
        cache.clear();
    }

    /**
     * The bitmaps for a control {@code w} x {@code h} cells (plus one cell right and below for its
     * shadow): [0] the body, [1] its label or icons (drawn more opaque so they stay readable).
     * {@code state}: for the D-pad the held {@link DpadDirections} bits, else 1 if pressed.
     */
    Bitmap[] control(TouchControl c, int w, int h, int state) {
        String key = c.name() + ':' + w + 'x' + h + ':' + state + ':' + TouchFaces.key(c); // BUTTON PROMPTS: its face
        Bitmap[] b = cache.get(key);
        if (b == null) {
            b = draw(c.shape, c, null, w, h, state);
            cache.put(key, b);
        }
        return b;
    }

    /** A pill button with a text label (the layout editor's toolbar); layers as {@link #control}. */
    Bitmap[] button(String label, int w, int h, boolean pressed) {
        String key = "btn:" + label + ':' + w + 'x' + h + ':' + pressed;
        Bitmap[] b = cache.get(key);
        if (b == null) {
            b = draw(TouchControl.Shape.PILL, null, label, w, h, pressed ? 1 : 0);
            cache.put(key, b);
        }
        return b;
    }

    // ---- Rasterizing ----

    private Bitmap[] draw(TouchControl.Shape shape, TouchControl c, String label, int w, int h, int state) {
        w = Math.max(4, w);
        h = Math.max(4, h);
        boolean[] in = new boolean[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                in[y * w + x] = inside(shape, x + 0.5f, y + 0.5f, w, h);
            }
        }
        int bw = w + 1;
        int bh = h + 1;
        int[] px = new int[bw * bh];
        boolean dpad = shape == TouchControl.Shape.CROSS;
        boolean pressed = !dpad && state != 0;
        int bevel = Math.max(1, Math.round(Math.min(w, h) / 26f));
        float armHalf = dpad ? armThickness(w) / 2f : 0;

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!in[y * w + x]) {
                    continue;
                }
                boolean cellPressed = pressed;
                if (dpad && state != 0) {
                    cellPressed = (state & dpadArm(x + 0.5f - w / 2f, y + 0.5f - h / 2f, armHalf)) != 0;
                }
                int color;
                if (isEdge(in, w, h, x, y, 1)) {
                    color = NAVY;
                } else if (cellPressed && isEdge(in, w, h, x, y, 2)) {
                    color = YELLOW;
                } else {
                    int ring = cellPressed ? 1 : 0;
                    boolean hi = false;
                    boolean lo = false;
                    for (int k = 1; k <= bevel; k++) {
                        hi |= !at(in, w, h, x, y - k - 1 - ring) || !at(in, w, h, x - k - 1 - ring, y);
                        lo |= !at(in, w, h, x, y + k + 1 + ring) || !at(in, w, h, x + k + 1 + ring, y);
                    }
                    if (hi) {
                        color = cellPressed ? BEVEL_PRESSED : BEVEL;
                    } else if (lo) {
                        color = cellPressed ? AZURE : AZURE_DARK;
                    } else {
                        color = cellPressed ? AZURE_PRESSED : AZURE;
                    }
                }
                px[y * bw + x] = color;
            }
        }
        // Shadow one cell down and right.
        for (int y = 1; y < bh; y++) {
            for (int x = 1; x < bw; x++) {
                if (px[y * bw + x] == 0 && at(in, w, h, x - 1, y - 1)) {
                    px[y * bw + x] = SHADOW;
                }
            }
        }

        // Icons drawn as cell masks on the top layer: white (yellow when pressed), navy outline.
        int[] top = new int[bw * bh];
        if (dpad) {
            drawDimple(px, bw, w, h, state);
            drawArrows(top, bw, w, h, state);
        } else if (c == TouchControl.PAUSE) {
            boolean[] icon = new boolean[w * h];
            int barH = Math.max(3, Math.round(h * 0.44f));
            int barW = Math.max(2, Math.round(h * 0.13f));
            int gap = Math.max(2, barW);
            int x0 = (w - (2 * barW + gap)) / 2;
            int y0 = (h - barH) / 2;
            for (int y = y0; y < y0 + barH; y++) {
                for (int x = 0; x < barW; x++) {
                    icon[y * w + x0 + x] = true;
                    icon[y * w + x0 + barW + gap + x] = true;
                }
            }
            stamp(top, bw, icon, w, h, pressed ? YELLOW : WHITE);
        }

        Bitmap body = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        body.setPixels(px, 0, bw, 0, 0, bw, bh);
        Bitmap over = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        over.setPixels(top, 0, bw, 0, 0, bw, bh);

        String text = label != null ? label : (c != null ? c.label() : null);
        // BUTTON PROMPTS: YOUR CONTROLS shows the button's picture (TouchFaces) in place of its key number
        if (label == null && c != null && drawFace(over, c, w, h, pressed)) {
            text = null;
        }
        if (text != null) {
            drawLabel(over, text, w, h, pressed ? YELLOW : WHITE);
        }
        return new Bitmap[] {body, over};
    }

    private static boolean at(boolean[] in, int w, int h, int x, int y) {
        return x >= 0 && y >= 0 && x < w && y < h && in[y * w + x];
    }

    /** True if a cell within {@code dist} steps (4-neighbour) of (x, y) is outside the shape. */
    private static boolean isEdge(boolean[] in, int w, int h, int x, int y, int dist) {
        return !at(in, w, h, x - dist, y) || !at(in, w, h, x + dist, y)
                || !at(in, w, h, x, y - dist) || !at(in, w, h, x, y + dist);
    }

    static int armThickness(int n) {
        int t = Math.round(n * 0.36f);
        if ((t & 1) != (n & 1)) {
            t++; // same parity as n, so the arms sit exactly in the middle
        }
        return t;
    }

    /** Which direction's arm a D-pad cell is in (0 for the middle square). */
    private static int dpadArm(float dx, float dy, float armHalf) {
        if (Math.abs(dx) <= armHalf && Math.abs(dy) <= armHalf) {
            return 0;
        }
        if (Math.abs(dx) > Math.abs(dy)) {
            return dx < 0 ? DpadDirections.LEFT : DpadDirections.RIGHT;
        }
        return dy < 0 ? DpadDirections.UP : DpadDirections.DOWN;
    }

    private static boolean inside(TouchControl.Shape shape, float px, float py, int w, int h) {
        switch (shape) {
            case ROUND: {
                float r = Math.min(w, h) / 2f;
                float dx = px - w / 2f;
                float dy = py - h / 2f;
                return dx * dx + dy * dy <= r * r;
            }
            case PILL: {
                float r = Math.max(2, Math.round(h * 0.32f));
                float cx = Math.max(r, Math.min(w - r, px));
                float cy = Math.max(r, Math.min(h - r, py));
                float dx = px - cx;
                float dy = py - cy;
                return dx * dx + dy * dy <= r * r;
            }
            default: { // cross with chamfered arm ends
                float half = w / 2f;
                float t = armThickness(w) / 2f;
                float dx = Math.abs(px - half);
                float dy = Math.abs(py - half);
                float chamfer = Math.max(1.5f, t * 0.35f);
                if (dy <= t) { // horizontal arm
                    if ((half - dx) + (t - dy) >= chamfer) {
                        return true;
                    }
                }
                if (dx <= t) { // vertical arm
                    return (half - dy) + (t - dx) >= chamfer;
                }
                return false;
            }
        }
    }

    private static void drawArrows(int[] px, int bw, int w, int h, int state) {
        float half = w / 2f;
        float t = armThickness(w) / 2f;
        int a = Math.max(2, Math.round(t * 0.55f)); // arrow half-base = height
        float tip = half - Math.max(2, t * 0.45f); // arrow tip, from the centre
        int[] dirs = {DpadDirections.UP, DpadDirections.DOWN, DpadDirections.LEFT, DpadDirections.RIGHT};
        for (int dir : dirs) {
            boolean[] icon = new boolean[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    float dx = x + 0.5f - half;
                    float dy = y + 0.5f - half;
                    float along;
                    float across;
                    switch (dir) {
                        case DpadDirections.UP: along = -dy; across = Math.abs(dx); break;
                        case DpadDirections.DOWN: along = dy; across = Math.abs(dx); break;
                        case DpadDirections.LEFT: along = -dx; across = Math.abs(dy); break;
                        default: along = dx; across = Math.abs(dy); break;
                    }
                    icon[y * w + x] = along <= tip && along >= tip - a && across <= tip - along;
                }
            }
            stamp(px, bw, icon, w, h, (state & dir) != 0 ? YELLOW : WHITE);
        }
    }

    /** A dimple in the middle of the D-pad: darker, shaded as a hollow. */
    private static void drawDimple(int[] px, int bw, int w, int h, int state) {
        float half = w / 2f;
        float t = armThickness(w) / 2f;
        boolean[] dot = new boolean[w * h];
        float r = Math.max(1.5f, t * 0.42f);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float dx = x + 0.5f - half;
                float dy = y + 0.5f - half;
                dot[y * w + x] = dx * dx + dy * dy <= r * r;
            }
        }
        for (int i = 0; i < dot.length; i++) {
            if (dot[i]) {
                int x = i % w;
                int y = i / w;
                int color = state != 0 ? AZURE : HOLLOW;
                if (!at(dot, w, h, x - 1, y) || !at(dot, w, h, x, y - 1)) {
                    color = NAVY_SOFT; // the shaded upper rim
                } else if (!at(dot, w, h, x + 1, y) || !at(dot, w, h, x, y + 1)) {
                    color = BEVEL; // the lit lower rim
                }
                px[y * bw + x] = color;
            }
        }
    }

    /** Paints {@code mask} in {@code color} with a one-cell navy outline (8-neighbour). */
    private static void stamp(int[] px, int bw, boolean[] mask, int w, int h, int color) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (mask[y * w + x]) {
                    continue;
                }
                boolean near = false;
                for (int oy = -1; oy <= 1 && !near; oy++) {
                    for (int ox = -1; ox <= 1; ox++) {
                        if (at(mask, w, h, x + ox, y + oy)) {
                            near = true;
                            break;
                        }
                    }
                }
                if (near) {
                    px[y * bw + x] = NAVY;
                }
            }
        }
        for (int i = 0; i < mask.length; i++) {
            if (mask[i]) {
                px[(i / w) * bw + i % w] = color;
            }
        }
    }

    /**
     * A face (TouchFaces, sizes C1 C2 C3, its one-cell outline included) in place of the label: the scale
     * {@link #drawLabel} would pick, from the face's own ink width; pressed, its white turns yellow.
     * False if the button has no face (it keeps its number).
     */
    private boolean drawFace(Bitmap b, TouchControl c, int w, int h, boolean pressed) {
        int[] face = TouchFaces.picture(c, "classic", "C1");
        if (face == null) {
            return false;
        }
        int scale = 1;
        while (scale < 3) {
            int[] next = TouchFaces.picture(c, "classic", "C" + (scale + 1));
            if (next == null || (next[0] - 2) + 10 * (scale + 1) > w * 0.62f || CAP_HEIGHT * (scale + 1) > h * 0.3f) {
                break;
            }
            face = next;
            scale++;
        }
        int fw = face[0], fh = face[1];
        int x0 = (w - fw) / 2, y0 = (h - fh) / 2;
        for (int y = 0; y < fh; y++) {
            for (int x = 0; x < fw; x++) {
                int px = face[2 + y * fw + x];
                int bx = x0 + x, by = y0 + y;
                if ((px >>> 24) == 0 || bx < 0 || by < 0 || bx >= w || by >= h) {
                    continue;
                }
                b.setPixel(bx, by, pressed && (px | 0xFF000000) == WHITE ? YELLOW : px);
            }
        }
        return true;
    }

    /** White (or yellow) pixel lettering with a one-cell navy outline, centred. */
    private void drawLabel(Bitmap b, String text, int w, int h, int color) {
        int scale = 1;
        while (textCells(text) * (scale + 1) + 10 * (scale + 1) <= w * 0.62f && CAP_HEIGHT * (scale + 1) <= h * 0.3f) {
            scale++;
        }
        Canvas cv = new Canvas(b);
        Paint p = new Paint(textPaint);
        p.setTextSize(FONT_EM * scale);
        // Silkscreen has one font pixel of side bearing on each side of a glyph, so centring the
        // advance centres the ink.
        int x = (w - Math.round(p.measureText(text))) / 2;
        int baseline = (h + CAP_HEIGHT * scale) / 2;
        Rect clip = new Rect(0, 0, w, h);
        cv.save();
        cv.clipRect(clip);
        p.setColor(NAVY);
        for (int oy = -1; oy <= 1; oy++) {
            for (int ox = -1; ox <= 1; ox++) {
                if (ox != 0 || oy != 0) {
                    cv.drawText(text, x + ox, baseline + oy, p);
                }
            }
        }
        p.setColor(color);
        cv.drawText(text, x, baseline, p);
        cv.restore();
    }
}
