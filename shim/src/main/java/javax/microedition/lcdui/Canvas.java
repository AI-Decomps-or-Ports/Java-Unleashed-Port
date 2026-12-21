package javax.microedition.lcdui;

/**
 * MIDP 2.0 Canvas. {@link #repaint()} only records a request; {@link #serviceRepaints()} paints
 * it at once on the calling thread (this game's loop calls both every frame). A request nobody
 * services is painted by the shim's event thread after a short delay, as MIDP requires.
 *
 * <p>Calls to paint, key events and showNotify / hideNotify / sizeChanged never run at the same
 * time (MIDP serializes them); see {@link Display}.
 */
public abstract class Canvas extends Displayable {
    public static final int UP = 1;
    public static final int DOWN = 6;
    public static final int LEFT = 2;
    public static final int RIGHT = 5;
    public static final int FIRE = 8;
    public static final int GAME_A = 9;
    public static final int GAME_B = 10;
    public static final int GAME_C = 11;
    public static final int GAME_D = 12;
    public static final int KEY_NUM0 = 48;
    public static final int KEY_NUM1 = 49;
    public static final int KEY_NUM2 = 50;
    public static final int KEY_NUM3 = 51;
    public static final int KEY_NUM4 = 52;
    public static final int KEY_NUM5 = 53;
    public static final int KEY_NUM6 = 54;
    public static final int KEY_NUM7 = 55;
    public static final int KEY_NUM8 = 56;
    public static final int KEY_NUM9 = 57;
    public static final int KEY_STAR = 42;
    public static final int KEY_POUND = 35;

    private boolean fullScreen;

    private final Object repaintLock = new Object();
    private boolean repaintPending;
    private int repaintX0;
    private int repaintY0;
    private int repaintX1;
    private int repaintY1;
    private long repaintSince;

    protected Canvas() {
    }

    public boolean isDoubleBuffered() {
        return true;
    }

    public boolean hasPointerEvents() {
        return false;
    }

    public boolean hasPointerMotionEvents() {
        return false;
    }

    public boolean hasRepeatEvents() {
        return false;
    }

    /**
     * The game action of a key code: the number keys 2, 4, 6, 8, 5 and the usual phone codes
     * -1..-5 (up, down, left, right, fire) map to the directions and FIRE; 1, 3, 7, 9 to GAME_A..D.
     */
    public int getGameAction(int keyCode) {
        switch (keyCode) {
            case KEY_NUM2: case -1: return UP;
            case KEY_NUM8: case -2: return DOWN;
            case KEY_NUM4: case -3: return LEFT;
            case KEY_NUM6: case -4: return RIGHT;
            case KEY_NUM5: case -5: return FIRE;
            case KEY_NUM1: return GAME_A;
            case KEY_NUM3: return GAME_B;
            case KEY_NUM7: return GAME_C;
            case KEY_NUM9: return GAME_D;
            default: return 0;
        }
    }

    public int getKeyCode(int gameAction) {
        switch (gameAction) {
            case UP: return KEY_NUM2;
            case DOWN: return KEY_NUM8;
            case LEFT: return KEY_NUM4;
            case RIGHT: return KEY_NUM6;
            case FIRE: return KEY_NUM5;
            case GAME_A: return KEY_NUM1;
            case GAME_B: return KEY_NUM3;
            case GAME_C: return KEY_NUM7;
            case GAME_D: return KEY_NUM9;
            default: throw new IllegalArgumentException("game action");
        }
    }

    public String getKeyName(int keyCode) {
        if (keyCode >= KEY_NUM0 && keyCode <= KEY_NUM9) {
            return String.valueOf((char) keyCode);
        }
        switch (keyCode) {
            case KEY_STAR: return "*";
            case KEY_POUND: return "#";
            case -1: return "Up";
            case -2: return "Down";
            case -3: return "Left";
            case -4: return "Right";
            case -5: return "Select";
            case -6: return "Soft1";
            case -7: return "Soft2";
            default: return "Key " + keyCode;
        }
    }

    protected void keyPressed(int keyCode) {
    }

    protected void keyRepeated(int keyCode) {
    }

    protected void keyReleased(int keyCode) {
    }

    protected void pointerPressed(int x, int y) {
    }

    protected void pointerReleased(int x, int y) {
    }

    protected void pointerDragged(int x, int y) {
    }

    protected abstract void paint(Graphics g);

    public final void repaint(int x, int y, int width, int height) {
        // Clamp to the canvas; empty requests are dropped.
        long x0 = Math.max(0, x);
        long y0 = Math.max(0, y);
        long x1 = Math.min(getWidth(), (long) x + width);
        long y1 = Math.min(getHeight(), (long) y + height);
        if (width <= 0 || height <= 0 || x0 >= x1 || y0 >= y1) {
            return;
        }
        synchronized (repaintLock) {
            if (!repaintPending) {
                repaintPending = true;
                repaintSince = unleashed.port.Clock.millis();
                repaintX0 = (int) x0;
                repaintY0 = (int) y0;
                repaintX1 = (int) x1;
                repaintY1 = (int) y1;
            } else {
                repaintX0 = Math.min(repaintX0, (int) x0);
                repaintY0 = Math.min(repaintY0, (int) y0);
                repaintX1 = Math.max(repaintX1, (int) x1);
                repaintY1 = Math.max(repaintY1, (int) y1);
            }
        }
    }

    public final void repaint() {
        repaint(0, 0, getWidth(), getHeight());
    }

    /** Paints the pending request now, on this thread (nothing if none, or if not shown). */
    public final void serviceRepaints() {
        Display.service(this, 0);
    }

    /** Takes the pending request: {x, y, w, h}, or null when none (or not older than minAgeMs). */
    final int[] takeRepaint(long minAgeMs) {
        synchronized (repaintLock) {
            if (!repaintPending) {
                return null;
            }
            if (minAgeMs > 0 && unleashed.port.Clock.millis() - repaintSince < minAgeMs) {
                return null;
            }
            repaintPending = false;
            return new int[] {repaintX0, repaintY0, repaintX1 - repaintX0, repaintY1 - repaintY0};
        }
    }

    protected void showNotify() {
    }

    protected void hideNotify() {
    }

    /** MIDP 2.0. The shim has no title or soft-key bars, so the size is the same either way. */
    public void setFullScreenMode(boolean mode) {
        fullScreen = mode;
    }

    /** Not MIDP: whether full screen mode was asked for. */
    final boolean isFullScreen() {
        return fullScreen;
    }

    protected void sizeChanged(int w, int h) {
    }

    final void notifyShown() {
        showNotify();
    }

    final void notifyHidden() {
        hideNotify();
    }
}
