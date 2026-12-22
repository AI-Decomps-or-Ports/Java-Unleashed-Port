package unleashed.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.Choreographer;
import android.view.View;
import unleashed.launcher.PixelScaler;

/**
 * Shows the game's frames. The game thread hands each finished frame to {@link #present}, which
 * copies it; on every display vsync (Choreographer) the newest frame, if there is one, goes into one
 * of two Bitmaps (the one not drawn last) and is drawn scaled to the screen height, centred, with
 * nearest-neighbour ("sharp") or bilinear ("soft") filtering, or for "Smooth" upscaled with
 * {@link PixelScaler} first and then drawn bilinear. So drawing runs at the display's
 * rate however often the game produces frames, and the game thread never waits for the display.
 */
public final class GameView extends View implements Choreographer.FrameCallback {
    private final Object lock = new Object();
    /** Latest frame from the game thread (guarded by lock). */
    private int[] pending;
    private int pendingWidth;
    private int pendingHeight;
    private boolean pendingFresh;

    /** Two bitmaps: the game's newest frame goes into the one not drawn last. UI thread only. */
    private final Bitmap[] bitmaps = new Bitmap[2];
    private int shown = -1;
    private int frameWidth;
    private int frameHeight;

    private final Paint paint = new Paint();
    private final Rect src = new Rect();
    private final Rect dst = new Rect();
    private boolean integerScale;
    /** "Smooth": {@link PixelScaler} before the (bilinear) scaling to the screen. */
    private boolean upscale;
    /** Upscale mode: the frame being upscaled (swapped with {@code pending}) and the result. */
    private int[] work;
    private int[] scaled;
    private Viewport viewport = new Viewport(0, 0, 0, 0);

    private boolean running;

    public GameView(Context context) {
        super(context);
        setId(R.id.game_view);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setKeepScreenOn(true);
        setScaling(false, false);
    }

    /** Smooth = bilinear; otherwise nearest neighbour, optionally at a whole-number scale. */
    public void setScaling(boolean smooth, boolean integerScale) {
        paint.setFilterBitmap(smooth);
        paint.setAntiAlias(false);
        paint.setDither(false);
        this.integerScale = !smooth && integerScale;
        updateViewport();
        invalidate();
    }

    /**
     * "Smooth": each frame is upscaled 2x or 3x with {@link PixelScaler} (on the UI thread, no
     * allocation per frame) and then drawn with bilinear filtering; needs {@code setScaling(true, ..)}.
     */
    public void setUpscale(boolean on) {
        upscale = on;
        invalidate();
    }

    /** Where the frame is drawn, in view pixels (for the touch overlay, e.g. to use the side bars). */
    public Viewport viewport() {
        return viewport;
    }

    /** A frame is finished: copies it. Called on the game thread. */
    public void present(int[] argb, int width, int height) {
        int n = width * height;
        if (width <= 0 || height <= 0 || argb == null || argb.length < n) {
            return;
        }
        synchronized (lock) {
            if (pending == null || pending.length != n) {
                pending = new int[n];
            }
            int[] p = pending;
            for (int i = 0; i < n; i++) {
                p[i] = argb[i] | 0xFF000000; // the shim may leave alpha 0; the screen is opaque
            }
            pendingWidth = width;
            pendingHeight = height;
            pendingFresh = true;
        }
    }

    /** Starts or stops following vsync (stop while the activity is paused). */
    public void setRunning(boolean run) {
        if (run == running) {
            return;
        }
        running = run;
        Choreographer c = Choreographer.getInstance();
        if (run) {
            c.postFrameCallback(this);
        } else {
            c.removeFrameCallback(this);
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!running) {
            return;
        }
        Choreographer.getInstance().postFrameCallback(this);
        int next = shown == 0 ? 1 : 0;
        int w;
        int h;
        int[] pixels;
        synchronized (lock) {
            if (!pendingFresh) {
                return;
            }
            pendingFresh = false;
            w = pendingWidth;
            h = pendingHeight;
            if (upscale) {
                // Take the frame out from under the lock (the game writes the next one into the
                // other array) and upscale it here, on the UI thread, so the game never waits.
                int[] t = pending;
                pending = work;
                work = t;
                pixels = null;
            } else {
                pixels = pending;
            }
            if (pixels != null) {
                Bitmap b = bitmap(next, w, h);
                b.setPixels(pixels, 0, w, 0, 0, w, h);
            }
        }
        if (upscale) {
            float screenScale = (viewport.height > 0 ? viewport.height : getHeight()) / (float) h;
            int f = PixelScaler.factorFor(screenScale);
            int n = w * f * h * f;
            if (scaled == null || scaled.length != n) {
                scaled = new int[n];
            }
            PixelScaler.scale(work, w, h, scaled, f);
            bitmap(next, w * f, h * f).setPixels(scaled, 0, w * f, 0, 0, w * f, h * f);
        }
        shown = next;
        Bitmap b = bitmaps[next];
        src.set(0, 0, b.getWidth(), b.getHeight());
        if (w != frameWidth || h != frameHeight) {
            frameWidth = w;
            frameHeight = h;
            updateViewport();
        }
        invalidate();
    }

    /** Bitmap {@code i}, made {@code w} x {@code h} if it isn't. */
    private Bitmap bitmap(int i, int w, int h) {
        Bitmap b = bitmaps[i];
        if (b == null || b.getWidth() != w || b.getHeight() != h) {
            b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            b.setHasAlpha(false);
            bitmaps[i] = b;
        }
        return b;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateViewport();
    }

    private void updateViewport() {
        viewport = Viewport.fit(getWidth(), getHeight(), frameWidth, frameHeight, integerScale);
        dst.set(viewport.left, viewport.top, viewport.left + viewport.width, viewport.top + viewport.height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(Color.BLACK);
        if (shown < 0) {
            return;
        }
        Bitmap b = bitmaps[shown];
        if (b != null && !b.isRecycled()) {
            canvas.drawBitmap(b, src, dst, paint);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        setRunning(false);
        super.onDetachedFromWindow();
    }
}
