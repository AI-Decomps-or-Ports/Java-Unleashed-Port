package unleashed.android.launcher;

import android.content.res.AssetManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import unleashed.launcher.Gfx;

/**
 * The shared launcher's {@link Gfx} on an Android {@link Canvas}: one {@link Paint} without
 * anti-aliasing (crisp pixels like the game), the Silkscreen fonts from the app's assets. The same
 * Canvas calls the launcher made before it was shared, so its pictures are unchanged.
 */
final class AndroidGfx implements Gfx {
    private final Typeface[] fonts = new Typeface[2];
    private final Paint paint = new Paint();
    private Canvas c;

    AndroidGfx(AssetManager assets) {
        String[] files = {"fonts/Silkscreen-Regular.ttf", "fonts/Silkscreen-Bold.ttf"};
        for (int i = 0; i < files.length; i++) {
            try {
                fonts[i] = Typeface.createFromAsset(assets, files[i]);
            } catch (RuntimeException e) {
                fonts[i] = Typeface.DEFAULT_BOLD;
            }
        }
    }

    /** Starts drawing on {@code canvas}, scaled by {@code scale} (virtual units to pixels). */
    void begin(Canvas canvas, float scale) {
        c = canvas;
        c.save();
        c.scale(scale, scale);
    }

    void end() {
        c.restore();
    }

    /** The canvas being drawn on (for a bitmap, as the second screen's map). */
    Canvas canvas() {
        return c;
    }

    @Override
    public void fillRect(float x, float y, float w, float h, int argb) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(argb);
        c.drawRect(x, y, x + w, y + h, paint);
    }

    private static Path path(float[] xy, boolean closed) {
        Path p = new Path();
        p.moveTo(xy[0], xy[1]);
        for (int i = 2; i + 1 < xy.length; i += 2) p.lineTo(xy[i], xy[i + 1]);
        if (closed) p.close();
        return p;
    }

    @Override
    public void fillPolygon(float[] xy, int argb) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(argb);
        c.drawPath(path(xy, true), paint);
    }

    private void font(int f, float size, float spacing) {
        paint.setAntiAlias(false);
        paint.setTypeface(fonts[f]);
        paint.setTextSize(size);
        paint.setLetterSpacing(spacing / size);
    }

    @Override
    public float textWidth(int f, float size, String s, float spacing) {
        font(f, size, spacing);
        return paint.measureText(s);
    }

    @Override
    public void text(int f, float size, float x, float baseline, int argb, String s, float spacing) {
        font(f, size, spacing);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(argb);
        c.drawText(s, x, baseline, paint);
    }

    @Override
    public void pushClip(float x, float y, float w, float h) {
        c.save();
        c.clipRect(x, y, x + w, y + h);
    }

    @Override
    public void popClip() {
        c.restore();
    }

    private void stroke(float width, int argb) {
        paint.setAntiAlias(false);
        paint.setColor(argb);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    @Override
    public void strokePolyline(float[] xy, boolean closed, float width, int argb) {
        stroke(width, argb);
        if (xy.length == 4 && !closed) c.drawLine(xy[0], xy[1], xy[2], xy[3], paint);
        else c.drawPath(path(xy, closed), paint);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public void strokeCircle(float cx, float cy, float r, float width, int argb) {
        stroke(width, argb);
        c.drawCircle(cx, cy, r, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public void fillCircle(float cx, float cy, float r, int argb) {
        paint.setAntiAlias(false);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(argb);
        c.drawCircle(cx, cy, r, paint);
    }

    @Override
    public void strokeArc(float l, float t, float r, float b, float startDeg, float sweepDeg, float width, int argb) {
        stroke(width, argb);
        c.drawArc(new RectF(l, t, r, b), startDeg, sweepDeg, false, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public void strokeRoundRect(float l, float t, float r, float b, float radius, float width, int argb) {
        stroke(width, argb);
        c.drawRoundRect(new RectF(l, t, r, b), radius, radius, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    @Override
    public void strokeRect(float l, float t, float r, float b, float width, int argb) {
        stroke(width, argb);
        c.drawRect(l, t, r, b, paint);
        paint.setStyle(Paint.Style.FILL);
    }
}
