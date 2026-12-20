package unleashed.android.touch;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/**
 * The "Round" touch style, drawn as smooth vector shapes (anti-aliased, no images): a translucent
 * ring D-pad with an arrow on each side, round translucent "bubble" buttons with a white outline and
 * a simple pale-blue icon (jump: an up arrow; boost: a double chevron), and small round PAUSE and OK
 * buttons. A pressed D-pad direction lights its quarter of the ring; a pressed button gets brighter
 * and a little smaller. Hit areas are the same as the classic style's (same layout).
 */
final class RoundPainter {
    static final int ICON = 0xFFC4E8FF;
    static final int WHITE = 0xFFFFFFFF;
    static final int GLOW = 0xFF8FD3FF;
    static final int DEEP = 0xFF0C3A78;
    static final int SHADOW = 0xFF081830;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF oval = new RectF();

    RoundPainter() {
        fill.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        text.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        text.setTextAlign(Paint.Align.CENTER);
    }

    /** {@code rgb} with its alpha set to {@code a} (0..255). */
    static int withAlpha(int rgb, int a) {
        return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF);
    }

    /** Draws {@code b}; {@code state} and {@code alpha} as in {@link TouchPainter#draw}. */
    void draw(Canvas c, TouchLayout.Bounds b, int state, int alpha) {
        int iconAlpha = TouchPainter.labelAlpha(alpha);
        switch (b.control) {
            case DPAD:
                drawRing(c, b.cx, b.cy, Math.min(b.halfW, b.halfH), state, alpha, iconAlpha);
                break;
            case JUMP:
            case BOOST: {
                float r = Math.min(b.halfW, b.halfH) * (state != 0 ? 0.94f : 1f);
                drawBubble(c, b.cx, b.cy, r, state != 0, alpha);
                if (b.control == TouchControl.JUMP) {
                    upArrow(c, b.cx, b.cy, r * 0.62f, iconAlpha);
                } else {
                    doubleChevron(c, b.cx, b.cy, r * 0.58f, iconAlpha);
                }
                break;
            }
            default: { // PAUSE, SELECT: small round buttons in the middle of their (pill) place
                float r = b.halfH * (state != 0 ? 0.90f : 0.96f);
                drawBubble(c, b.cx, b.cy, r, state != 0, alpha);
                if (b.control == TouchControl.PAUSE) {
                    pauseBars(c, b.cx, b.cy, r, iconAlpha);
                } else {
                    label(c, "OK", b.cx, b.cy, r, iconAlpha);
                }
                break;
            }
        }
    }

    // ---- D-pad ----

    private void drawRing(Canvas c, float cx, float cy, float r, int dirs, int alpha, int iconAlpha) {
        float a = alpha / 255f;
        float inner = r * 0.46f;
        // Body: a dark translucent disc under a lighter band (the ring), so it reads on any picture.
        fill.setShader(null);
        fill.setColor(withAlpha(SHADOW, Math.round(70 * a)));
        c.drawCircle(cx, cy, r, fill);
        fill.setColor(withAlpha(WHITE, Math.round(46 * a)));
        ring(cx, cy, r * 0.97f, inner);
        c.drawPath(path, fill);
        // Held directions: their quarter of the ring lights up (diagonals light two).
        int[] bits = {DpadDirections.RIGHT, DpadDirections.DOWN, DpadDirections.LEFT, DpadDirections.UP};
        for (int i = 0; i < 4; i++) {
            if ((dirs & bits[i]) != 0) {
                quarter(cx, cy, r * 0.97f, inner, i * 90 - 45);
                fill.setColor(withAlpha(GLOW, Math.round(150 * a)));
                c.drawPath(path, fill);
            }
        }
        // Thin dividers between the quarters.
        stroke.setColor(withAlpha(WHITE, Math.round(90 * a)));
        stroke.setStrokeWidth(Math.max(1, r * 0.022f));
        for (int i = 0; i < 4; i++) {
            double t = Math.toRadians(45 + 90 * i);
            float ux = (float) Math.cos(t), uy = (float) Math.sin(t);
            c.drawLine(cx + ux * (inner + r * 0.06f), cy + uy * (inner + r * 0.06f),
                    cx + ux * r * 0.91f, cy + uy * r * 0.91f, stroke);
        }
        // Outlines: outer and inner circles.
        stroke.setColor(withAlpha(WHITE, Math.round(225 * a)));
        stroke.setStrokeWidth(Math.max(2, r * 0.045f));
        c.drawCircle(cx, cy, r * 0.97f, stroke);
        stroke.setStrokeWidth(Math.max(1.5f, r * 0.03f));
        stroke.setColor(withAlpha(WHITE, Math.round(170 * a)));
        c.drawCircle(cx, cy, inner, stroke);
        // Arrows in the middle of the band.
        float mid = (r * 0.97f + inner) / 2;
        float s = r * 0.15f;
        for (int i = 0; i < 4; i++) {
            boolean held = (dirs & bits[i]) != 0;
            double t = Math.toRadians(90 * i);
            float ux = (float) Math.cos(t), uy = (float) Math.sin(t);
            arrowHead(c, cx + ux * mid, cy + uy * mid, ux, uy, s, held ? WHITE : ICON, iconAlpha);
        }
    }

    /** The band between two circles as {@link #path}. */
    private void ring(float cx, float cy, float outer, float inner) {
        path.reset();
        path.setFillType(Path.FillType.EVEN_ODD);
        path.addCircle(cx, cy, outer, Path.Direction.CW);
        path.addCircle(cx, cy, inner, Path.Direction.CW);
    }

    /** A 90-degree piece of the band starting at {@code startDeg} (clockwise from 3 o'clock). */
    private void quarter(float cx, float cy, float outer, float inner, float startDeg) {
        path.reset();
        path.setFillType(Path.FillType.WINDING);
        oval.set(cx - outer, cy - outer, cx + outer, cy + outer);
        path.arcTo(oval, startDeg, 90, true);
        oval.set(cx - inner, cy - inner, cx + inner, cy + inner);
        path.arcTo(oval, startDeg + 90, -90, false);
        path.close();
    }

    /** A filled triangle pointing along (ux, uy), with a dark edge for contrast. */
    private void arrowHead(Canvas c, float x, float y, float ux, float uy, float s, int color, int alpha) {
        // Tip ahead, base behind; (-uy, ux) is across.
        float tipX = x + ux * s, tipY = y + uy * s;
        float bx = x - ux * s * 0.7f, by = y - uy * s * 0.7f;
        path.reset();
        path.setFillType(Path.FillType.WINDING);
        path.moveTo(tipX, tipY);
        path.lineTo(bx - uy * s * 1.05f, by + ux * s * 1.05f);
        path.lineTo(bx + uy * s * 1.05f, by - ux * s * 1.05f);
        path.close();
        stroke.setColor(withAlpha(DEEP, alpha * 3 / 5));
        stroke.setStrokeWidth(Math.max(1.5f, s * 0.28f));
        c.drawPath(path, stroke);
        fill.setShader(null);
        fill.setColor(withAlpha(color, alpha));
        c.drawPath(path, fill);
    }

    // ---- Buttons ----

    /** A translucent bubble: soft pale-blue body, darker rim, white outline, a gloss on the top left. */
    private void drawBubble(Canvas c, float cx, float cy, float r, boolean pressed, int alpha) {
        float a = alpha / 255f;
        // Pressed: lit from inside (pale blue to white) instead of the dim, mostly clear body.
        int centre = withAlpha(pressed ? WHITE : GLOW, Math.round((pressed ? 200 : 80) * a));
        int middle = withAlpha(GLOW, Math.round((pressed ? 170 : 55) * a));
        int edge = pressed ? withAlpha(GLOW, Math.round(150 * a)) : withAlpha(DEEP, Math.round(110 * a));
        fill.setShader(new RadialGradient(cx - r * 0.25f, cy - r * 0.3f, r * 1.3f,
                new int[] {centre, middle, edge},
                new float[] {0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, fill);
        fill.setShader(null);
        // Gloss.
        fill.setColor(withAlpha(WHITE, Math.round(60 * a)));
        oval.set(cx - r * 0.62f, cy - r * 0.80f, cx + r * 0.30f, cy - r * 0.30f);
        c.drawOval(oval, fill);
        stroke.setColor(withAlpha(WHITE, Math.round(230 * a)));
        stroke.setStrokeWidth(Math.max(2, r * 0.07f));
        c.drawCircle(cx, cy, r - stroke.getStrokeWidth() / 2, stroke);
    }

    /** An up arrow (jump): a head and a short stem, {@code s} is about half its height. */
    private void upArrow(Canvas c, float cx, float cy, float s, int alpha) {
        path.reset();
        path.setFillType(Path.FillType.WINDING);
        float top = cy - s, headBase = cy - s * 0.05f, bottom = cy + s * 0.85f, hw = s * 0.82f, sw = s * 0.30f;
        path.moveTo(cx, top);
        path.lineTo(cx + hw, headBase);
        path.lineTo(cx + sw, headBase);
        path.lineTo(cx + sw, bottom);
        path.lineTo(cx - sw, bottom);
        path.lineTo(cx - sw, headBase);
        path.lineTo(cx - hw, headBase);
        path.close();
        icon(c, s, alpha);
    }

    /** Two chevrons pointing right (boost / homing attack). */
    private void doubleChevron(Canvas c, float cx, float cy, float s, int alpha) {
        path.reset();
        path.setFillType(Path.FillType.WINDING);
        float t = s * 0.36f; // thickness
        for (int i = 0; i < 2; i++) {
            float x0 = cx - s * 0.95f + i * s * 0.85f;
            path.moveTo(x0, cy - s * 0.8f);
            path.lineTo(x0 + t, cy - s * 0.8f);
            path.lineTo(x0 + t + s * 0.7f, cy);
            path.lineTo(x0 + t, cy + s * 0.8f);
            path.lineTo(x0, cy + s * 0.8f);
            path.lineTo(x0 + s * 0.7f, cy);
            path.close();
        }
        icon(c, s, alpha);
    }

    /** Pause: two bars. */
    private void pauseBars(Canvas c, float cx, float cy, float r, int alpha) {
        path.reset();
        path.setFillType(Path.FillType.WINDING);
        float h = r * 0.42f, w = r * 0.17f, gap = r * 0.13f;
        path.addRect(cx - gap - w, cy - h, cx - gap, cy + h, Path.Direction.CW);
        path.addRect(cx + gap, cy - h, cx + gap + w, cy + h, Path.Direction.CW);
        icon(c, r * 0.5f, alpha);
    }

    /** {@link #path} as an icon: a dark edge, then the pale-blue fill. */
    private void icon(Canvas c, float s, int alpha) {
        stroke.setColor(withAlpha(DEEP, alpha * 3 / 5));
        stroke.setStrokeWidth(Math.max(1.5f, s * 0.14f));
        c.drawPath(path, stroke);
        fill.setShader(null);
        fill.setColor(withAlpha(ICON, alpha));
        c.drawPath(path, fill);
    }

    private void label(Canvas c, String s, float cx, float cy, float r, int alpha) {
        text.setTextSize(r * 0.78f);
        float base = cy - (text.ascent() + text.descent()) / 2;
        text.setStyle(Paint.Style.STROKE);
        text.setStrokeWidth(Math.max(1.5f, r * 0.08f));
        text.setColor(withAlpha(DEEP, alpha * 3 / 5));
        c.drawText(s, cx, base, text);
        text.setStyle(Paint.Style.FILL);
        text.setColor(withAlpha(ICON, alpha));
        c.drawText(s, cx, base, text);
    }
}
