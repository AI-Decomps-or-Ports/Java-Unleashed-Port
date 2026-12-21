package unleashed.pc;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Smaller lettering for dense lists (KEYS & BUTTONS). The launcher picture is about 270 pixels high,
 * so its pixel font can't get smaller there without losing pixels. This text is drawn after the
 * picture is scaled up, straight onto the window, in the same pixel font at a whole multiple of its
 * 8-pixel design size: every letter pixel is a square of whole window pixels, with no smoothing.
 * Positions are given in the launcher's virtual units (540 high) and snapped to window pixels.
 */
final class FineText {
    /** About this much of the launcher's normal 16-unit lettering. */
    static final float SHARE = 0.6f;

    private static final class Item {
        final int f;
        final float x, y, h;
        final String s;
        final int argb, outline;
        final Rectangle2D clip;

        Item(int f, float x, float y, float h, String s, int argb, int outline, Rectangle2D clip) {
            this.f = f;
            this.x = x;
            this.y = y;
            this.h = h;
            this.s = s;
            this.argb = argb;
            this.outline = outline;
            this.clip = clip;
        }
    }

    private final List<Item> items = new ArrayList<>();
    private Rectangle2D cover;
    private int dim;
    /** Window pixels per virtual unit, for the frame being drawn. */
    private float scale = 1;
    private final Font[] fonts = new Font[2];
    private final FontMetrics[] metrics = new FontMetrics[2];
    private int fontPx;

    /** Starts a frame: {@code scale} window pixels per virtual unit. */
    void begin(float scale) {
        items.clear();
        cover = null;
        dim = 0;
        if (scale != this.scale || fonts[0] == null) {
            this.scale = scale;
            fontPx = pixelSize(scale);
            BufferedImage scratch = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = scratch.createGraphics();
            hints(g);
            for (int f = 0; f < 2; f++) {
                fonts[f] = Java2dGfx.base(f).deriveFont((float) fontPx);
                metrics[f] = g.getFontMetrics(fonts[f]);
            }
            g.dispose();
        }
    }

    /**
     * The font size in window pixels: a whole multiple of 8 (the font's design size), about
     * {@link #SHARE} of the launcher's lettering, but not under 16 where the launcher's own lettering
     * is 16 or more (8-pixel letters are too small to read on a monitor; at 1280x720 the lists stay
     * the launcher's size).
     */
    static int pixelSize(float scale) {
        int normal = Math.round(16 * scale);
        int px = 8 * Math.max(1, Math.round(normal * SHARE / 8));
        return normal >= 16 ? Math.max(16, px) : px;
    }

    /** Width in virtual units. */
    float width(int f, String s) {
        return metrics[f] == null ? s.length() * 8 : metrics[f].stringWidth(s) / scale;
    }

    /**
     * Text centred vertically in a row from {@code y} to {@code y + h} (virtual units), cut to
     * {@code clip} if given. {@code outline} is an RGB colour for a one-letter-pixel outline, or -1.
     */
    void text(int f, float x, float y, float h, String s, int rgb, int outline, Rectangle2D clip) {
        items.add(new Item(f, x, y, h, s, 0xFF000000 | rgb, outline, clip));
    }

    /** A dialog is open over the list: the text under {@code cover} is hidden, the rest dimmed like the screen. */
    void cover(float x, float y, float w, float h, int dimAlpha) {
        cover = new Rectangle2D.Float(x, y, w, h);
        dim = dimAlpha;
    }

    /** Draws the frame's text on the window (after the scaled-up picture). */
    void draw(Graphics2D g, int nightRgb) {
        if (items.isEmpty()) return;
        hints(g);
        Shape old = g.getClip();
        int p = fontPx / 8; // window pixels per letter pixel
        for (Item it : items) {
            g.setFont(fonts[it.f]);
            Area clip = new Area(it.clip == null ? new Rectangle2D.Float(-1e6f, -1e6f, 2e6f, 2e6f) : px(it.clip));
            if (cover != null) clip.subtract(new Area(px(cover)));
            g.setClip(clip);
            int x = Math.round(it.x * scale);
            int capPx = 5 * p; // the font's capitals are 5 letter pixels high
            int top = Math.round(it.y * scale + (it.h * scale - capPx) / 2f);
            int base = top + capPx;
            if (it.outline != -1) {
                g.setColor(new Color(mix(it.outline, nightRgb, dim)));
                for (int dy = -1; dy <= 1; dy++)
                    for (int dx = -1; dx <= 1; dx++)
                        if (dx != 0 || dy != 0) g.drawString(it.s, x + dx * p, base + dy * p);
            }
            g.setColor(new Color(mix(it.argb & 0xFFFFFF, nightRgb, dim)));
            g.drawString(it.s, x, base);
        }
        g.setClip(old);
    }

    private Rectangle2D px(Rectangle2D r) {
        int x0 = Math.round((float) r.getX() * scale), y0 = Math.round((float) r.getY() * scale);
        int x1 = Math.round((float) r.getMaxX() * scale), y1 = Math.round((float) r.getMaxY() * scale);
        return new Rectangle2D.Float(x0, y0, x1 - x0, y1 - y0);
    }

    /** {@code rgb} with {@code night} laid over it at {@code alpha} (0..255), as the dim layer does. */
    static int mix(int rgb, int night, int alpha) {
        int out = 0;
        for (int sh = 0; sh <= 16; sh += 8) {
            int a = (rgb >> sh) & 0xFF, b = (night >> sh) & 0xFF;
            out |= ((a * (255 - alpha) + b * alpha + 127) / 255) << sh;
        }
        return out;
    }

    private static void hints(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
    }
}
