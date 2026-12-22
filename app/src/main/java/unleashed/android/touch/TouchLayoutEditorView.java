package unleashed.android.touch;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;

import unleashed.android.Viewport;

/**
 * The touch layout editor's screen, in the controls' own pixel style: the game picture's place as a
 * dark checkerboard, the controls on top, a toolbar ( - + RESET CANCEL SAVE ). Drag a control to move
 * it; pinch with a second finger, or use - / +, to resize the selected one.
 */
@SuppressLint("ViewConstructor") // made in code only
public final class TouchLayoutEditorView extends View {
    /** What the editor's buttons do. */
    public interface Actions {
        /** Save: {@code layout} is the layout to keep ({@link TouchLayout#serialize}), null for the defaults. */
        void save(String layout);

        void cancel();
    }

    /** Where the game picture is on a screen this size. */
    public interface ViewportSource {
        Viewport viewport(int w, int h);
    }

    static final int B_SMALLER = 0;
    static final int B_BIGGER = 1;
    static final int B_RESET = 2;
    static final int B_CANCEL = 3;
    static final int B_SAVE = 4;
    private static final String[] LABELS = {"-", "+", "RESET", "CANCEL", "SAVE"};
    private static final float STEP = 1.1f;
    private static final String TITLE = "TOUCH CONTROLS";
    /** The layout edited: the Werehog stages' (with his 1 and 3) or the day stages' (without them). */
    private boolean werehog = true;
    private String title = TITLE;
    private static final String[] HINTS = {
        "DRAG A BUTTON TO MOVE IT",
        "PINCH OR TAP - + TO RESIZE IT",
        "IN GAME, HOLD PAUSE TO EDIT",
    };

    private static final int BG = 0xFF0B0B2E;
    private static final int CHECK_A = 0xFF132E78;
    private static final int CHECK_B = 0xFF10286A;

    private final Actions actions;
    private final ViewportSource viewportSource;
    private final TouchPainter painter;
    private final String saved;
    private final int alpha;
    private final Paint fill = new Paint();
    private final Paint text = new Paint();

    private Viewport viewport = new Viewport(0, 0, 0, 0);
    private TouchLayout defaults;
    /** The edited layout; null while unchanged (then the saved one, or the defaults after RESET). */
    private TouchLayout edited;
    private boolean reset;
    TouchControl selected;

    private final Rect[] buttons = new Rect[LABELS.length];
    private int buttonCell = 4;
    private int pressedButton = -1;
    private int buttonPointer = -1;
    private boolean buttonInside;

    /** The first finger: dragging a control, or on empty space. */
    private int anchorPointer = -1;
    private boolean anchorOnControl;
    private float anchorDownX;
    private float anchorDownY;
    private boolean anchorMoved;
    private float offX;
    private float offY;
    /** A second finger resizing the selected control. */
    private int pinchPointer = -1;
    private float pinchStartDist;
    private float pinchStartHeight;

    /** Edits the Werehog stages' layout (his 1 and 3 shown) or the day stages' (without them). */
    public void setWerehog(boolean on) {
        werehog = on;
        title = on ? "WEREHOG STAGES" : "DAY STAGES";
        if (selected != null && !TouchLayouts.has(selected, on)) selected = null;
        invalidate();
    }

    /** Draws the controls in the Round touch style (the toolbar keeps the pixel-art buttons). */
    public void setRoundStyle(boolean on) {
        painter.setRound(on);
        invalidate();
    }

    public TouchLayoutEditorView(Context context, String saved, int opacity, ViewportSource viewportSource,
            Actions actions) {
        super(context);
        this.saved = saved;
        this.viewportSource = viewportSource;
        this.actions = actions;
        // Clearly visible while editing, whatever the opacity setting.
        this.alpha = Math.round(Math.max(85, Math.min(100, opacity)) * 2.55f);
        TouchArt art = new TouchArt(TouchArt.loadFont(context));
        painter = new TouchPainter(art);
        text.setTypeface(TouchArt.loadFont(context));
        text.setAntiAlias(false);
        for (int i = 0; i < buttons.length; i++) {
            buttons[i] = new Rect();
        }
        setFocusable(true);
    }

    /** The layout as it stands (what SAVE would keep). */
    public TouchLayout current() {
        if (edited != null) {
            return edited;
        }
        if (defaults == null) {
            return null;
        }
        if (!reset) {
            TouchLayout s = TouchLayout.parse(saved, defaults);
            if (s != null) {
                return s;
            }
        }
        return defaults;
    }

    /** What SAVE stores: the serialized layout, or null for the defaults. */
    String result() {
        if (edited != null) {
            return edited.serialize();
        }
        return reset ? null : saved;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || h <= 0) {
            return;
        }
        Viewport vp = viewportSource.viewport(w, h);
        viewport = vp != null ? vp : new Viewport(0, 0, 0, 0);
        defaults = TouchLayout.defaults(w, h, viewport, getResources().getDisplayMetrics().density);
        painter.setViewport(viewport, w, h);
        painter.art.clear();
        layoutToolbar(w, h);
    }

    private void layoutToolbar(int w, int h) {
        int u = Math.min(w, h);
        int p = painter.gamePixel();
        int bh = Math.max(10, Math.round(0.085f * u / p)); // cells
        int[] widths = new int[LABELS.length];
        int total = 0;
        int gap = 3;
        for (int i = 0; i < LABELS.length; i++) {
            widths[i] = i <= B_BIGGER ? Math.round(bh * 1.3f) : painter.art.textCells(LABELS[i]) + 12;
            total += widths[i] + (i > 0 ? gap : 0);
        }
        total += 2 * gap; // a wider gap after + and before SAVE
        // Finer cells if the row would not fit between the top corners' controls.
        while (p > 1 && total * p > w * 0.62f) {
            p--;
        }
        buttonCell = p;
        int x = (w - total * p) / 2;
        int y = Math.round(0.035f * u);
        for (int i = 0; i < LABELS.length; i++) {
            buttons[i].set(x, y, x + widths[i] * p, y + bh * p);
            x += (widths[i] + gap + (i == B_BIGGER || i == B_CANCEL ? gap : 0)) * p;
        }
    }

    // ---- Drawing ----

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        TouchLayout layout = current();
        if (layout == null) {
            return;
        }
        int p = painter.gamePixel();
        c.drawColor(BG);
        if (viewport.width > 0) {
            int sq = p * 8;
            for (int y = viewport.top; y < viewport.top + viewport.height; y += sq) {
                for (int x = viewport.left; x < viewport.left + viewport.width; x += sq) {
                    boolean odd = (((x - viewport.left) / sq) + ((y - viewport.top) / sq)) % 2 == 1;
                    fill.setColor(odd ? CHECK_A : CHECK_B);
                    c.drawRect(x, y, Math.min(x + sq, viewport.left + viewport.width),
                            Math.min(y + sq, viewport.top + viewport.height), fill);
                }
            }
            fill.setColor(TouchArt.NAVY);
            frame(c, viewport.left - p, viewport.top - p, viewport.left + viewport.width + p,
                    viewport.top + viewport.height + p, p);
        }
        // Title and hints inside the picture's place, as large as fits (whole pixels).
        int midX = viewport.width > 0 ? viewport.left + viewport.width / 2 : w / 2;
        int room = Math.round((viewport.width > 0 ? viewport.width : w / 2) * 0.9f);
        int longest = 0;
        for (String s : HINTS) {
            longest = Math.max(longest, painter.art.textCells(s) + 2);
        }
        int tp = Math.max(1, Math.min(p, room / longest));
        int titlePx = Math.max(1, Math.min(2 * p, room / (painter.art.textCells(title) + 2)));
        int y = Math.round(h * 0.36f);
        pixelText(c, title, midX, y, titlePx, TouchArt.WHITE);
        y += titlePx * 5 + tp * 12;
        for (String s : HINTS) {
            pixelText(c, s, midX, y, tp, TouchArt.BEVEL);
            y += tp * 11;
        }

        TouchLayout.Bounds[] all = layout.resolve(w, h);
        for (TouchLayout.Bounds b : all) {
            if (!TouchLayouts.has(b.control, werehog)) continue;
            int state = 0;
            if (b.control == selected) { // drawn pressed
                state = b.control == TouchControl.DPAD
                        ? DpadDirections.UP | DpadDirections.DOWN | DpadDirections.LEFT | DpadDirections.RIGHT : 1;
            }
            painter.draw(c, b, state, b.control == selected ? 255 : alpha);
        }
        if (selected != null) {
            TouchLayout.Bounds b = layout.bounds(selected, w, h);
            int pad = 2 * p;
            fill.setColor(TouchArt.YELLOW);
            frame(c, Math.round(b.left()) - pad, Math.round(b.top()) - pad,
                    Math.round(b.right()) + pad + p, Math.round(b.bottom()) + pad + p, p);
            String name = displayName(selected);
            int ny = b.top() - pad - 3 * p > tp * 8 ? Math.round(b.top()) - pad - 3 * p : Math.round(b.bottom()) + pad + tp * 9;
            pixelText(c, name, Math.round(b.cx), ny, Math.min(p, tp * 2), TouchArt.YELLOW);
        }
        for (int i = 0; i < buttons.length; i++) {
            boolean enabled = (i != B_SMALLER && i != B_BIGGER) || selected != null;
            Rect r = buttons[i];
            painter.drawButton(c, LABELS[i], r.left, r.top, r.width(), r.height(), buttonCell,
                    i == pressedButton && buttonInside, enabled ? 255 : 90);
        }
    }

    static String displayName(TouchControl c) {
        switch (c) {
            case DPAD: return "D-PAD";
            case JUMP: return "JUMP";
            case BOOST: return "BOOST / OK";
            case JUMP_LEFT: return "WEREHOG 1";
            case JUMP_RIGHT: return "WEREHOG 3";
            case PAUSE: return "PAUSE / BACK";
            default: return "OK / NEXT";
        }
    }

    /** A rectangle outline {@code t} thick in {@link #fill}'s colour. */
    private void frame(Canvas c, int l, int t0, int r, int b, int t) {
        c.drawRect(l, t0, r, t0 + t, fill);
        c.drawRect(l, b - t, r, b, fill);
        c.drawRect(l, t0, l + t, b, fill);
        c.drawRect(r - t, t0, r, b, fill);
    }

    /** Pixel lettering, {@code px} screen pixels per font pixel, centred on x, with a navy outline. */
    private void pixelText(Canvas c, String s, int cx, int baseline, int px, int color) {
        text.setTextSize(TouchArt.FONT_EM * px);
        int x = cx - Math.round(text.measureText(s)) / 2;
        text.setColor(TouchArt.NAVY);
        for (int oy = -1; oy <= 1; oy++) {
            for (int ox = -1; ox <= 1; ox++) {
                if (ox != 0 || oy != 0) {
                    c.drawText(s, x + ox * px, baseline + oy * px, text);
                }
            }
        }
        text.setColor(color);
        c.drawText(s, x, baseline, text);
    }

    // ---- Touch ----

    private TouchControl hit(float x, float y) {
        TouchLayout layout = current();
        if (layout == null) {
            return null;
        }
        TouchControl best = null;
        float bestD = Float.MAX_VALUE;
        float minHalf = TouchControlsView.MIN_HIT_DP * getResources().getDisplayMetrics().density / 2;
        for (TouchLayout.Bounds b : layout.resolve(getWidth(), getHeight())) {
            if (!TouchLayouts.has(b.control, werehog)) continue;
            float hw = Math.max(b.halfW * 1.15f, minHalf);
            float hh = Math.max(b.halfH * 1.15f, minHalf);
            float d = Math.max(Math.abs(x - b.cx) / hw, Math.abs(y - b.cy) / hh);
            if (d <= 1 && d < bestD) {
                bestD = d;
                best = b.control;
            }
        }
        return best;
    }

    /** For tests: where a toolbar button is. */
    Rect buttonRect(int button) {
        return new Rect(buttons[button]);
    }

    private int buttonAt(float x, float y) {
        int slop = buttonCell * 2;
        for (int i = 0; i < buttons.length; i++) {
            Rect r = buttons[i];
            if (x >= r.left - slop && x < r.right + slop && y >= r.top - slop && y < r.bottom + slop) {
                return i;
            }
        }
        return -1;
    }

    @SuppressLint("ClickableViewAccessibility") // a drag editor; the buttons act on release
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int i = e.getActionIndex();
                fingerDown(e.getPointerId(i), e.getX(i), e.getY(i), e);
                break;
            }
            case MotionEvent.ACTION_MOVE:
                fingersMoved(e);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int i = e.getActionIndex();
                fingerUp(e.getPointerId(i), e.getX(i), e.getY(i), e);
                break;
            }
            case MotionEvent.ACTION_CANCEL:
                pressedButton = buttonPointer = anchorPointer = pinchPointer = -1;
                break;
            default:
                break;
        }
        invalidate();
        return true;
    }

    private void fingerDown(int id, float x, float y, MotionEvent e) {
        if (anchorPointer == -1 && buttonPointer == -1) {
            int b = buttonAt(x, y);
            if (b >= 0) {
                pressedButton = b;
                buttonPointer = id;
                buttonInside = true;
                return;
            }
        }
        if (anchorPointer == -1) {
            anchorPointer = id;
            anchorDownX = x;
            anchorDownY = y;
            anchorMoved = false;
            TouchControl c = hit(x, y);
            anchorOnControl = c != null;
            if (c != null) {
                selected = c;
                TouchLayout.Bounds b = current().bounds(c, getWidth(), getHeight());
                offX = b.cx - x;
                offY = b.cy - y;
            }
            return;
        }
        if (pinchPointer == -1 && selected != null && id != buttonPointer) {
            int ai = e.findPointerIndex(anchorPointer);
            if (ai >= 0) {
                pinchPointer = id;
                pinchStartDist = Math.max(1, (float) Math.hypot(x - e.getX(ai), y - e.getY(ai)));
                pinchStartHeight = current().bounds(selected, getWidth(), getHeight()).halfH * 2;
                anchorMoved = true;
            }
        }
    }

    private void fingersMoved(MotionEvent e) {
        int w = getWidth();
        int h = getHeight();
        if (buttonPointer != -1) {
            int bi = e.findPointerIndex(buttonPointer);
            if (bi >= 0) {
                buttonInside = buttonAt(e.getX(bi), e.getY(bi)) == pressedButton;
            }
        }
        int ai = anchorPointer == -1 ? -1 : e.findPointerIndex(anchorPointer);
        if (ai < 0) {
            return;
        }
        float ax = e.getX(ai);
        float ay = e.getY(ai);
        float slop = 8 * getResources().getDisplayMetrics().density;
        if (Math.hypot(ax - anchorDownX, ay - anchorDownY) > slop) {
            anchorMoved = true;
        }
        int pi = pinchPointer == -1 ? -1 : e.findPointerIndex(pinchPointer);
        if (pi >= 0 && selected != null) {
            float d = (float) Math.hypot(e.getX(pi) - ax, e.getY(pi) - ay);
            edited = current().resized(selected, pinchStartHeight * d / pinchStartDist, w, h);
        } else if (anchorOnControl && selected != null && anchorMoved) {
            edited = current().moved(selected, ax + offX, ay + offY, w, h);
        }
    }

    private void fingerUp(int id, float x, float y, MotionEvent e) {
        if (id == buttonPointer) {
            int b = pressedButton;
            boolean inside = buttonAt(x, y) == b;
            pressedButton = buttonPointer = -1;
            if (inside) {
                press(b);
            }
            return;
        }
        if (id == pinchPointer) {
            pinchPointer = -1;
            // Keep dragging from where the control is now, without a jump.
            int ai = anchorPointer == -1 ? -1 : e.findPointerIndex(anchorPointer);
            if (ai >= 0 && selected != null && anchorOnControl) {
                TouchLayout.Bounds b = current().bounds(selected, getWidth(), getHeight());
                offX = b.cx - e.getX(ai);
                offY = b.cy - e.getY(ai);
            }
            return;
        }
        if (id == anchorPointer) {
            if (!anchorOnControl && !anchorMoved) {
                selected = null; // a tap on empty space
            }
            anchorPointer = -1;
            pinchPointer = -1;
        }
    }

    /** Runs a toolbar button. */
    void press(int button) {
        int w = getWidth();
        int h = getHeight();
        switch (button) {
            case B_SMALLER:
            case B_BIGGER:
                if (selected != null && current() != null) {
                    float height = current().bounds(selected, w, h).halfH * 2;
                    edited = current().resized(selected, button == B_BIGGER ? height * STEP : height / STEP, w, h);
                }
                break;
            case B_RESET:
                edited = null;
                reset = true;
                break;
            case B_CANCEL:
                actions.cancel();
                break;
            case B_SAVE:
                actions.save(result());
                break;
            default:
                break;
        }
        invalidate();
    }
}
