package unleashed.android.touch;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;

import unleashed.android.Settings;
import unleashed.android.Viewport;

/**
 * Draws placed controls with {@link TouchArt} (or {@link RoundPainter} in the Round style): picks each control's cell size (the size of a game
 * pixel on screen, finer for small controls so their label fits) and scales the art up sharply.
 */
final class TouchPainter {
    final TouchArt art;
    private final Paint paint = new Paint();
    private final Rect dst = new Rect();
    /** On-screen size of one game pixel. */
    private int gamePixel = 4;
    /** The "Round" style (vector bubbles and a ring D-pad) instead of the pixel-art one; null if off. */
    private RoundPainter round;

    TouchPainter(TouchArt art) {
        this.art = art;
        paint.setFilterBitmap(false);
        paint.setAntiAlias(false);
        paint.setDither(false);
    }

    /** Classic (pixel art, the default) or Round (vector shapes) controls. */
    void setRound(boolean on) {
        round = on ? (round != null ? round : new RoundPainter()) : null;
    }

    boolean isRound() {
        return round != null;
    }

    /** The game picture's place, to size the art's pixels like the game's. */
    void setViewport(Viewport vp, int screenW, int screenH) {
        float px = vp != null && vp.height > 0
                ? vp.height / (float) Settings.HEIGHT
                : Math.min(screenW, screenH) / (float) Settings.HEIGHT;
        gamePixel = Math.max(2, Math.round(px));
    }

    int gamePixel() {
        return gamePixel;
    }

    /** Cell size for a control (screen pixels per art pixel). */
    int cellSize(TouchLayout.Bounds b) {
        float across = b.control.shape == TouchControl.Shape.PILL ? b.halfH * 2 : Math.min(b.halfW, b.halfH) * 2;
        int fit = (int) Math.floor(across / art.minCells(b.control));
        return Math.max(1, Math.min(gamePixel, fit));
    }

    /** How opaque labels and icons are drawn over a body drawn at {@code alpha}: more, to stay readable. */
    static int labelAlpha(int alpha) {
        return alpha + Math.round((255 - alpha) * 0.55f);
    }

    /**
     * Draws {@code b}; {@code state} as in {@link TouchArt#control}; {@code alpha} 0..255.
     */
    void draw(Canvas c, TouchLayout.Bounds b, int state, int alpha) {
        if (round != null) {
            round.draw(c, b, state, alpha);
            return;
        }
        int p = cellSize(b);
        int cw = Math.max(4, Math.round(b.halfW * 2 / p));
        int ch = Math.max(4, Math.round(b.halfH * 2 / p));
        if (b.control.shape != TouchControl.Shape.PILL) {
            cw = ch = Math.min(cw, ch);
        }
        int left = Math.round(b.cx - cw * p / 2f);
        int top = Math.round(b.cy - ch * p / 2f);
        drawLayers(c, art.control(b.control, cw, ch, state), left, top, p, alpha, labelAlpha(alpha));
    }

    private void drawLayers(Canvas c, Bitmap[] layers, int left, int top, int p, int alpha, int topAlpha) {
        dst.set(left, top, left + layers[0].getWidth() * p, top + layers[0].getHeight() * p);
        paint.setAlpha(alpha);
        c.drawBitmap(layers[0], null, dst, paint);
        paint.setAlpha(topAlpha);
        c.drawBitmap(layers[1], null, dst, paint);
    }

    /** A labelled pill button {@code w} x {@code h} pixels at (left, top), in cells of {@code p}. */
    void drawButton(Canvas c, String label, int left, int top, int w, int h, int p, boolean pressed, int alpha) {
        int cw = Math.max(4, w / p);
        int ch = Math.max(4, h / p);
        drawLayers(c, art.button(label, cw, ch, pressed), left, top, p, alpha, alpha);
    }
}
