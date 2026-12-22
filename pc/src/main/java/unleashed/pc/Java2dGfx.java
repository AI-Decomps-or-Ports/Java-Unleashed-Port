package unleashed.pc;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import unleashed.launcher.Gfx;

/**
 * The launcher's {@link Gfx} on Java2D: everything drawn without anti-aliasing (shapes and text) into
 * the small launcher picture, which the window then scales up by a whole number with nearest
 * neighbour. Fonts: Silkscreen Regular and Bold (OFL), loaded from the program's resources.
 */
final class Java2dGfx implements Gfx {
    private static final Font[] BASE = new Font[2];
    private static final FontRenderContext MEASURE = new FontRenderContext(null, false, true);

    private final Map<String, Font> derived = new HashMap<>();
    private final Deque<Shape> clips = new ArrayDeque<>();
    private Graphics2D g;

    static synchronized Font base(int f) {
        if (BASE[f] == null) {
            String name = f == 0 ? "/fonts/Silkscreen-Regular.ttf" : "/fonts/Silkscreen-Bold.ttf";
            try (InputStream in = Java2dGfx.class.getResourceAsStream(name)) {
                BASE[f] = in == null ? null : Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (Exception e) {
                BASE[f] = null;
            }
            if (BASE[f] == null) BASE[f] = new Font(Font.MONOSPACED, f == 0 ? Font.PLAIN : Font.BOLD, 1);
        }
        return BASE[f];
    }

    /** Starts drawing on {@code graphics} (already scaled to virtual units). */
    void begin(Graphics2D graphics) {
        g = graphics;
        clips.clear();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
    }

    private Font font(int f, float size, float spacing) {
        String k = f + ":" + size + ":" + spacing;
        Font font = derived.get(k);
        if (font == null) {
            Map<TextAttribute, Object> a = new HashMap<>();
            a.put(TextAttribute.SIZE, size);
            if (spacing != 0) a.put(TextAttribute.TRACKING, spacing / size);
            font = base(f).deriveFont(a);
            derived.put(k, font);
        }
        return font;
    }

    private void color(int argb) {
        g.setColor(new Color(argb, true));
    }

    /** An image (the title picture) at x, y in virtual units, scaled with nearest neighbour only. */
    void drawImage(java.awt.image.BufferedImage img, float x, float y, float w, float h) {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform(w / img.getWidth(), 0, 0, h / img.getHeight(), x, y);
        g.drawImage(img, t, null);
    }

    @Override
    public void fillRect(float x, float y, float w, float h, int argb) {
        color(argb);
        g.fill(new Rectangle2D.Float(x, y, w, h));
    }

    @Override
    public void fillPolygon(float[] xy, int argb) {
        color(argb);
        g.fill(path(xy, true));
    }

    private static Path2D.Float path(float[] xy, boolean closed) {
        Path2D.Float p = new Path2D.Float();
        p.moveTo(xy[0], xy[1]);
        for (int i = 2; i + 1 < xy.length; i += 2) p.lineTo(xy[i], xy[i + 1]);
        if (closed) p.closePath();
        return p;
    }

    @Override
    public float textWidth(int f, float size, String s, float spacing) {
        return (float) font(f, size, spacing).getStringBounds(s, MEASURE).getWidth();
    }

    @Override
    public void text(int f, float size, float x, float baseline, int argb, String s, float spacing) {
        color(argb);
        g.setFont(font(f, size, spacing));
        g.drawString(s, x, baseline);
    }

    @Override
    public void pushClip(float x, float y, float w, float h) {
        clips.push(g.getClip() == null ? new Rectangle2D.Float(-1e6f, -1e6f, 2e6f, 2e6f) : g.getClip());
        g.clip(new Rectangle2D.Float(x, y, w, h));
    }

    @Override
    public void popClip() {
        if (!clips.isEmpty()) g.setClip(clips.pop());
    }

    private void stroke(float width, int argb) {
        color(argb);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    }

    @Override
    public void strokePolyline(float[] xy, boolean closed, float width, int argb) {
        stroke(width, argb);
        g.draw(path(xy, closed));
    }

    @Override
    public void strokeCircle(float cx, float cy, float r, float width, int argb) {
        stroke(width, argb);
        g.draw(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
    }

    @Override
    public void fillCircle(float cx, float cy, float r, int argb) {
        color(argb);
        g.fill(new Ellipse2D.Float(cx - r, cy - r, 2 * r, 2 * r));
    }

    @Override
    public void strokeArc(float l, float t, float r, float b, float startDeg, float sweepDeg, float width, int argb) {
        stroke(width, argb);
        // Java2D's angles go counterclockwise; the launcher's (like Android's) go clockwise
        g.draw(new Arc2D.Float(l, t, r - l, b - t, -startDeg, -sweepDeg, Arc2D.OPEN));
    }

    @Override
    public void strokeRoundRect(float l, float t, float r, float b, float radius, float width, int argb) {
        stroke(width, argb);
        g.draw(new RoundRectangle2D.Float(l, t, r - l, b - t, radius * 2, radius * 2));
    }

    @Override
    public void strokeRect(float l, float t, float r, float b, float width, int argb) {
        stroke(width, argb);
        g.draw(new Rectangle2D.Float(l, t, r - l, b - t));
    }
}
