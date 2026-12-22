package unleashed.android.touch;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import unleashed.android.Viewport;

/**
 * The on-screen controls over the game: draws them ({@link TouchPainter}) and turns touches into key
 * presses ({@link TouchTracker}). Holding PAUSE for {@link #LONG_PRESS_MS} asks to edit the layout.
 * UI thread only.
 */
@SuppressLint("ViewConstructor") // made in code only
public final class TouchControlsView extends View implements TouchTracker.Listener {
    /** Holding PAUSE this long opens the layout editor. */
    public static final long LONG_PRESS_MS = 700;
    /** Smallest hit area across, in dp. */
    static final float MIN_HIT_DP = 52;

    private final TouchTracker tracker;
    private final TouchPainter painter;
    private TouchLayout.Bounds[] bounds = new TouchLayout.Bounds[0];
    private TouchLayout layout;

    /** The two layouts as stored ({@link TouchLayouts}): the day stages' and the Werehog stages'. */
    private String savedDay, savedWerehog;
    private Viewport viewport = new Viewport(0, 0, 0, 0);
    private int alpha = 178;
    private boolean vibrate = true;
    private Runnable onEditRequested;
    private int pausePresses;

    public TouchControlsView(Context context, TouchTracker.Sink sink) {
        super(context);
        tracker = new TouchTracker(sink);
        tracker.setListener(this);
        painter = new TouchPainter(new TouchArt(TouchArt.loadFont(context)));
        setHapticFeedbackEnabled(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Opacity 0..100 (pressed controls are drawn a bit more opaque). */
    public void setOpacity(int percent) {
        alpha = Math.round(Math.max(0, Math.min(100, percent)) * 2.55f);
        invalidate();
    }

    /** The Round touch style (vector ring and bubbles) instead of the classic pixel-art one. */
    public void setRoundStyle(boolean on) {
        painter.setRound(on);
        invalidate();
    }

    public void setVibrate(boolean on) {
        vibrate = on;
    }

    /** The two saved layouts as stored ({@link TouchLayouts#DAY_KEY}, {@link TouchLayouts#WEREHOG_KEY}). */
    public void setSavedLayouts(String day, String werehog) {
        savedDay = day;
        savedWerehog = werehog;
        relayout();
    }

    /** One layout changed (the editor's result): its stored value. */
    public void setSavedLayout(boolean werehog, String stored) {
        if (werehog) savedWerehog = stored;
        else savedDay = stored;
        relayout();
    }

    /** The layout in play: the Werehog stages' (true) or the day stages'. */
    public boolean werehogLayout() {
        return tracker.werehog();
    }

    /** Where the game picture is (the default layout uses the bars beside it). */
    public void setViewport(Viewport vp) {
        if (vp == null || vp.equals(viewport)) {
            return;
        }
        viewport = vp;
        relayout();
    }

    public Viewport viewport() {
        return viewport;
    }

    /**
     * The Werehog is played (or not): his layout with his 1 and 3, or the day stages' layout. Switches
     * by itself as stages change (TouchControls reads unleashed.port.TouchHints each frame).
     */
    public void setWerehog(boolean on) {
        TouchFaces.werehog = on; // BUTTON PROMPTS: his faces on the buttons
        if (on != tracker.werehog()) {
            tracker.setWerehog(on);
            relayout();
            invalidate();
        }
    }

    /** Called when PAUSE is held (to open the layout editor). */
    public void setOnEditRequested(Runnable r) {
        onEditRequested = r;
    }

    /** The layout in use (null before the view has a size). */
    public TouchLayout layout() {
        return layout;
    }

    /** For tests: the tracker behind the view. */
    TouchTracker tracker() {
        return tracker;
    }

    /** Lets go of every held control (focus lost, controls hidden). */
    public void releaseAll() {
        tracker.cancelAll();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        relayout();
    }

    private void relayout() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        TouchLayout def = TouchLayout.defaults(w, h, viewport, density);
        TouchLayout saved = TouchLayout.parse(TouchLayouts.source(savedDay, savedWerehog, tracker.werehog()), def);
        layout = saved != null ? saved : def;
        bounds = layout.resolve(w, h);
        tracker.setBounds(bounds, MIN_HIT_DP * density);
        painter.setViewport(viewport, w, h);
        painter.art.clear();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        for (TouchLayout.Bounds b : bounds) {
            if (b.control.werehogOnly && !tracker.werehog()) {
                continue;
            }
            int state;
            boolean pressed;
            if (b.control == TouchControl.DPAD) {
                state = tracker.dpadDirections();
                pressed = state != 0;
            } else {
                pressed = tracker.isPressed(b.control);
                state = pressed ? 1 : 0;
            }
            painter.draw(canvas, b, state, pressed ? Math.min(255, alpha + 60) : alpha);
        }
    }

    // ---- Touch ----

    @SuppressLint("ClickableViewAccessibility") // game controls: keys, not clicks
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex();
                tracker.pointerDown(e.getPointerId(i), e.getX(i), e.getY(i));
                return true;
            }
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) {
                    tracker.pointerMove(e.getPointerId(i), e.getX(i), e.getY(i));
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int i = e.getActionIndex();
                tracker.pointerUp(e.getPointerId(i));
                if (action == MotionEvent.ACTION_UP) {
                    tracker.cancelAll(); // the last finger is up: nothing can still be held
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                tracker.cancelAll();
                return true;
            default:
                return true;
        }
    }

    @Override
    public void onPressed(TouchControl control) {
        if (vibrate) {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY, HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
        }
        if (control == TouchControl.PAUSE) {
            final int press = ++pausePresses;
            postDelayed(() -> {
                if (press == pausePresses && tracker.isPressed(TouchControl.PAUSE) && onEditRequested != null) {
                    tracker.cancelAll();
                    invalidate();
                    onEditRequested.run();
                }
            }, LONG_PRESS_MS);
        }
    }

    @Override
    public void onChanged() {
        invalidate();
    }
}
