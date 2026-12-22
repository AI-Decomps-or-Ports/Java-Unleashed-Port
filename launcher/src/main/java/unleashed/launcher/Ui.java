package unleashed.launcher;

import java.util.ArrayList;
import java.util.List;

/**
 * A tiny immediate-mode UI over a {@link Gfx}: every frame the screen draws its widgets and asks
 * "was this clicked?". Coordinates are in a virtual screen 540 units tall (as wide as the window's
 * aspect needs). Works with a pointer (touch, or a mouse, which also highlights what it is over) and
 * with keys / a controller (arrows move the yellow selection, OK presses, BACK goes back).
 *
 * <p>The same design as the Android launcher's {@code unleashed.android.launcher.Ui}, with the
 * drawing behind {@link Gfx} so it runs on any platform.
 */
public final class Ui {
    // the game's own menu colours: azure bars and buttons with a light bevel and a navy outline,
    // a pale cyan panel, a yellow frame on the selected item, over a deep indigo night sky
    public static final int K_AZURE = 0x03A1FB, K_AZURE_DK = 0x1878D8, K_AZURE_DK2 = 0x104FAB, K_BEVEL = 0x76BDFE;
    public static final int K_NAVY = 0x020662, K_INK = 0x181858, K_PALE = 0xB4EDFF, K_YELLOW = 0xF8EA04;
    public static final int K_TEXT_Y = 0xFDF24C, K_NIGHT = 0x010333, K_VIOLET = 0x301088, K_VIOLET2 = 0x4830B0;
    public static final int K_LILAC = 0x8068E8, K_PINK = 0xF070C8, K_RED = 0xE83030, K_GREEN = 0x30C860;

    public static final int F_REG = 0, F_BOLD = 1;
    public static final int IC_CHECK = 0, IC_CLOSE = 1, IC_GEAR = 2, IC_BACK = 3, IC_PLAY = 4, IC_REFRESH = 5,
            IC_PAD = 6, IC_INFO = 7, IC_FILE = 8, IC_TRASH = 9;

    /** Navigation keys (the platform turns its keys and buttons into these). */
    public static final int NAV_UP = 0, NAV_DOWN = 1, NAV_LEFT = 2, NAV_RIGHT = 3, NAV_OK = 4, NAV_BACK = 5;
    /** The screen's second action (a phone's left soft key): Tab or a controller's Y on the PC. */
    public static final int NAV_ALT = 6;
    /** The previous / next category tab: a controller's L1 / R1 (LB / RB), Page Up / Page Down. */
    public static final int NAV_PREV_TAB = 7, NAV_NEXT_TAB = 8;
    /** The main menu's STAGE EDITOR drawer (docs/EDITOR.md): E on a keyboard (a controller's Y is NAV_ALT). */
    public static final int NAV_EDITOR = 9;
    /** Pointer actions. */
    public static final int P_DOWN = 0, P_UP = 1, P_MOVE = 2, P_CANCEL = 3;

    Gfx g;
    /** The platform's drawing; {@link #g} is this, or this moved by {@link #shift}. */
    private Gfx raw;
    private float dy;
    public float vw = 960, vh = 540;
    /**
     * A window taller than the launcher's shape: the 540-unit field is drawn {@code top} units below
     * the top of the window ({@code vh} = 540 + 2 * top). The header is drawn at the window's top and
     * the bottom bar at its bottom ({@link #shift}); the rest stays in the middle. 0 on a phone.
     */
    public float top;
    private float pointerScale = 1;

    // pointer: where it is, and a tap waiting to be handled this frame
    boolean down;
    float tx = -1000, ty = -1000;
    boolean tapPending;
    float tapX, tapY;
    float downX, downY;
    /** A mouse: hovering highlights (a finger only highlights while down). */
    boolean hover;

    // key focus: widgets register their rectangles each frame
    final List<float[]> focusables = new ArrayList<float[]>();
    final List<float[]> lastFocusables = new ArrayList<float[]>();
    public int focus = -1;   // index into this frame's list
    boolean activate;        // OK pressed: press the focused widget
    public boolean back;     // BACK pressed this frame
    public boolean alt;      // the second action (NAV_ALT) pressed this frame
    /** NAV_PREV_TAB / NAV_NEXT_TAB pressed this frame (a screen with tabs takes them). */
    public boolean prevTab, nextTab;
    /** NAV_EDITOR pressed this frame (the main menu's STAGE EDITOR drawer takes it). */
    public boolean editorKey;
    /**
     * A swipe ended this frame: -1 up, 1 down, 0 none (a finger or the mouse moved mostly up or down
     * by more than {@link #SWIPE} units), started at ({@link #swipeX}, {@link #swipeY}).
     */
    public int swipe;
    public float swipeX, swipeY;
    static final float SWIPE = 48;
    /** The focus before this frame's key move, or -1 when the focus didn't move by a key this frame. */
    public int movedFrom = -1;
    boolean usingPad;        // last input came from keys (show the focus ring)
    boolean inert;           // widgets are drawn but don't react (the screen behind a dialog)
    private int pendingMove = -1;
    /** Settings rows (Launcher.choice) among this frame's and the last frame's widgets: RIGHT changes their value. */
    private final java.util.Set<Integer> rows = new java.util.HashSet<Integer>(), lastRows = new java.util.HashSet<Integer>();
    /** The widget pressed last (its index on the screen it was on), or -1. */
    int pressed = -1;

    /** The launcher's menu sounds ({@link Platform#uiSound}); when a frame asks for two, the higher one plays. */
    public static final int SND_MOVE = 0, SND_CHANGE = 1, SND_OK = 2, SND_BACK = 3, SND_PLAY = 4, SND_COUNT = 5;
    /** The sound this frame asks for, or -1. */
    int sound = -1;

    /** Asks for a menu sound (SND_*) at the end of this frame. */
    public void sound(int s) {
        sound = Math.max(sound, s);
    }

    /**
     * Starts a frame. The platform has set {@code gfx} up so that one virtual unit is
     * {@code drawHeight / 540} of its pixels; {@code virtualWidth} is the width in virtual units and
     * {@code pointerScale} turns pointer coordinates (window pixels) into virtual units (pixels / 540-high unit).
     */
    public void begin(Gfx gfx, float virtualWidth, float pointerScale) {
        begin(gfx, virtualWidth, 540, pointerScale);
    }

    /**
     * As above, for a window {@code virtualHeight} units high (at least 540): the platform draws the
     * 540-unit field {@link #top} units down, and gives pointer positions in that field's units.
     */
    public void begin(Gfx gfx, float virtualWidth, float virtualHeight, float pointerScale) {
        raw = gfx;
        g = gfx;
        dy = 0;
        vh = Math.max(540, virtualHeight);
        top = (vh - 540) / 2;
        vw = virtualWidth;
        this.pointerScale = pointerScale <= 0 ? 1 : pointerScale;
        lastFocusables.clear();
        lastFocusables.addAll(focusables);
        focusables.clear();
        lastRows.clear();
        lastRows.addAll(rows);
        rows.clear();
        movedFrom = -1;
        sound = -1;
        if (pendingMove == NAV_RIGHT && lastRows.contains(focus) && !besideRight(lastFocusables, focus)) {
            activate = true; // RIGHT on a settings row, with nothing beside it: its next value, as its arrow says
            pendingMove = -1;
        } else if (pendingMove >= 0) {
            movedFrom = focus;
            focus = moveFocus(lastFocusables, focus, pendingMove);
            if (focus != movedFrom) sound(SND_MOVE);
            pendingMove = -1;
        }
        if (focus >= lastFocusables.size()) focus = lastFocusables.isEmpty() ? -1 : 0;
    }

    /** Ends a frame; taps and presses not used by any widget are dropped. */
    public void end() {
        tapPending = false;
        activate = false;
        back = false;
        alt = false;
        prevTab = nextTab = false;
        editorKey = false;
        swipe = 0;
    }

    // ---- input from the platform ----

    /**
     * A pointer event at window pixels (x, y). {@code mouse}: a mouse (hover highlights), else a
     * finger. A tap is a press and release in about the same place.
     */
    public void pointer(int action, float x, float y, boolean mouse) {
        hover = mouse;
        float nx = x / pointerScale, ny = y / pointerScale;
        if (action == P_MOVE && mouse && Math.abs(nx - tx) < 1 && Math.abs(ny - ty) < 1) return;
        usingPad = false;
        tx = nx;
        ty = ny;
        if (action == P_DOWN) {
            down = true;
            downX = tx;
            downY = ty;
        } else if (action == P_UP) {
            if ((down || !mouse) && Math.abs(tx - downX) < 24 && Math.abs(ty - downY) < 24) {
                tapPending = true;
                tapX = tx;
                tapY = ty;
            } else if (down && Math.abs(ty - downY) > SWIPE && Math.abs(ty - downY) > Math.abs(tx - downX) * 1.2f) {
                swipe = ty < downY ? -1 : 1;
                swipeX = downX;
                swipeY = downY;
            }
            down = false;
        } else if (action == P_CANCEL) {
            down = false;
        }
    }

    /** The pointer left the window. */
    public void pointerGone() {
        down = false;
        tx = ty = -1000;
    }

    /** Window pixels per virtual unit, as given to the last {@link #begin}. */
    public float pointerScale() {
        return pointerScale;
    }

    /** True while the selection is moved with keys or a controller (the yellow frame shows), not a pointer. */
    public boolean keyFocus() {
        return usingPad;
    }

    /** How many widgets the last frame drew, and where widget {@code i} was: {left, top, right, bottom}. */
    public int widgetCount() {
        return focusables.size();
    }

    public float[] widgetRect(int i) {
        return focusables.get(i).clone();
    }

    /** A navigation key (NAV_*). Returns true if it was used. */
    public boolean nav(int key) {
        switch (key) {
            case NAV_UP:
            case NAV_DOWN:
            case NAV_LEFT:
            case NAV_RIGHT:
                return move(key);
            case NAV_OK:
                usingPad = true;
                if (focus < 0) focus = 0;
                else activate = true;
                return true;
            case NAV_BACK:
                back = true;
                return true;
            case NAV_ALT:
                alt = true;
                return true;
            case NAV_EDITOR:
                usingPad = true;
                editorKey = true;
                return true;
            case NAV_PREV_TAB:
            case NAV_NEXT_TAB:
                usingPad = true;
                if (key == NAV_PREV_TAB) prevTab = true;
                else nextTab = true;
                return true;
            default:
                return false;
        }
    }

    private boolean move(int dir) {
        if (!usingPad || focus < 0) {
            usingPad = true;
            if (focus < 0) focus = 0;
            return true;
        }
        pendingMove = dir;
        return true;
    }

    /** The focusable nearest to the current one in direction 0 up, 1 down, 2 left, 3 right. */
    static int moveFocus(List<float[]> rs, int from, int dir) {
        if (rs.isEmpty()) return -1;
        if (from < 0 || from >= rs.size()) return 0;
        float[] a = rs.get(from);
        float ax = (a[0] + a[2]) / 2, ay = (a[1] + a[3]) / 2;
        int best = from;
        float bestScore = Float.MAX_VALUE;
        for (int i = 0; i < rs.size(); i++) {
            if (i == from) continue;
            float[] b = rs.get(i);
            float dx = (b[0] + b[2]) / 2 - ax, dy = (b[1] + b[3]) / 2 - ay;
            float along = dir == 0 ? -dy : dir == 1 ? dy : dir == 2 ? -dx : dx;
            float across = dir <= 1 ? Math.abs(dx) : Math.abs(dy);
            if (along <= 4) continue;
            float score = along + across * 2.2f;
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    /** Whether a widget stands to the right of {@code from}, at its height. */
    static boolean besideRight(List<float[]> rs, int from) {
        if (from < 0 || from >= rs.size()) return false;
        float[] a = rs.get(from);
        float ay = (a[1] + a[3]) / 2;
        for (float[] b : rs) if (b[0] >= a[2] && b[1] < ay && b[3] > ay) return true;
        return false;
    }

    private static boolean contains(float[] r, float x, float y) {
        return x >= r[0] && x < r[2] && y >= r[1] && y < r[3];
    }

    // ---- widgets' building blocks ----

    /**
     * Moves what is drawn next (and the widgets registered next) {@code by} units down, until
     * {@code shift(0)}: the header goes up by {@link #top} to the window's top edge, the bottom bar down
     * by it to the bottom edge.
     */
    public void shift(float by) {
        dy = by;
        g = by == 0 || raw == null ? raw : new Moved(raw, by);
    }

    /** The current {@link #shift}. */
    public float shifted() {
        return dy;
    }

    /** The platform's drawing, every y moved by {@code dy}. */
    private static final class Moved implements Gfx {
        private final Gfx g;
        private final float dy;

        Moved(Gfx g, float dy) {
            this.g = g;
            this.dy = dy;
        }

        private float[] ys(float[] xy) {
            float[] m = xy.clone();
            for (int i = 1; i < m.length; i += 2) m[i] += dy;
            return m;
        }

        @Override public void fillRect(float x, float y, float w, float h, int argb) { g.fillRect(x, y + dy, w, h, argb); }
        @Override public void fillPolygon(float[] xy, int argb) { g.fillPolygon(ys(xy), argb); }
        @Override public float textWidth(int font, float size, String s, float spacing) { return g.textWidth(font, size, s, spacing); }
        @Override public void text(int font, float size, float x, float baseline, int argb, String s, float spacing) {
            g.text(font, size, x, baseline + dy, argb, s, spacing);
        }
        @Override public void pushClip(float x, float y, float w, float h) { g.pushClip(x, y + dy, w, h); }
        @Override public void popClip() { g.popClip(); }
        @Override public void strokePolyline(float[] xy, boolean closed, float width, int argb) { g.strokePolyline(ys(xy), closed, width, argb); }
        @Override public void strokeCircle(float cx, float cy, float r, float width, int argb) { g.strokeCircle(cx, cy + dy, r, width, argb); }
        @Override public void fillCircle(float cx, float cy, float r, int argb) { g.fillCircle(cx, cy + dy, r, argb); }
        @Override public void strokeArc(float l, float t, float r, float b, float start, float sweep, float width, int argb) {
            g.strokeArc(l, t + dy, r, b + dy, start, sweep, width, argb);
        }
        @Override public void strokeRoundRect(float l, float t, float r, float b, float radius, float width, int argb) {
            g.strokeRoundRect(l, t + dy, r, b + dy, radius, width, argb);
        }
        @Override public void strokeRect(float l, float t, float r, float b, float width, int argb) {
            g.strokeRect(l, t + dy, r, b + dy, width, argb);
        }
    }

    /** A settings row: {@link #widget}, and RIGHT presses it too. */
    int row(float x, float y, float w, float h) {
        if (!inert) rows.add(focusables.size());
        int s = widget(x, y, w, h);
        if ((s & 2) != 0 && sound == SND_OK) sound = SND_CHANGE;
        return s;
    }

    /** Registers a widget for focus; returns its state: bit 1 hovered/pressed or focused, bit 2 clicked. */
    public int widget(float x, float y, float w, float h) {
        if (inert) return 0;
        float[] r = {x, y + dy, x + w, y + h + dy};
        int idx = focusables.size();
        focusables.add(r);
        boolean focused = usingPad && idx == focus;
        boolean pointed = !usingPad && (down || hover) && contains(r, tx, ty);
        int s = (focused || pointed) ? 1 : 0;
        if (tapPending && contains(r, tapX, tapY)) {
            tapPending = false;
            focus = idx;
            s |= 2;
        }
        if (focused && activate) {
            activate = false;
            s |= 2;
        }
        if ((s & 2) != 0) {
            pressed = idx;
            sound(SND_OK);
        }
        return s;
    }

    public static int rgb(int hex) {
        return 0xFF000000 | hex;
    }

    public static int rgba(int hex, int a) {
        return (a << 24) | (hex & 0xFFFFFF);
    }

    public void rect(float x, float y, float w, float h, int argb) {
        g.fillRect(x, y, w, h, argb);
    }

    public void quad(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int argb) {
        g.fillPolygon(new float[] {x0, y0, x1, y1, x2, y2, x3, y3}, argb);
    }

    public float textW(int f, float size, String s, float spacing) {
        return g.textWidth(f, size, s, spacing);
    }

    /** Text with its top at y. */
    public void text(int f, float size, float x, float y, int argb, String s, float spacing) {
        g.text(f, size, x, y + size * 0.98f, argb, s, spacing);
    }

    /**
     * Outlined lettering like the game menus' text: the letters drawn in {@code ink} one step in
     * each of the 8 directions (ow = step size, 2 = one launcher pixel), then in the colour.
     */
    public void outlined(int f, float size, float x, float y, int argb, String s, float spacing, float ow, int ink) {
        float base = y + size * 0.98f;
        for (int dy = -1; dy <= 1; dy++)
            for (int dx = -1; dx <= 1; dx++)
                if (dx != 0 || dy != 0) g.text(f, size, x + dx * ow, base + dy * ow, rgb(ink), s, spacing);
        g.text(f, size, x, base, argb, s, spacing);
    }

    /** Word-wrapped text; returns the height used. */
    public float textWrap(int f, float size, float x, float y, float w, float lineH, int argb, String s, float spacing) {
        float yy = y;
        for (String line : wrap(f, size, w, s, spacing)) {
            text(f, size, x, yy, argb, line, spacing);
            yy += lineH;
        }
        return yy - y;
    }

    /** How many lines textWrap would draw {@code s} in (same wrapping, nothing drawn). */
    public int textLines(int f, float size, float w, String s, float spacing) {
        return wrap(f, size, w, s, spacing).size();
    }

    List<String> wrap(int f, float size, float w, String s, float spacing) {
        List<String> out = new ArrayList<String>();
        for (String para : s.split("\n", -1)) {
            String line = "";
            for (String word : para.split(" ")) {
                String t = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && g.textWidth(f, size, t, spacing) > w) {
                    out.add(line);
                    line = word;
                } else {
                    line = t;
                }
            }
            out.add(line);
        }
        return out;
    }

    public void clip(float x, float y, float w, float h) {
        g.pushClip(x, y, w, h);
    }

    public void noclip() {
        g.popClip();
    }

    /** Simple line icons, centred on (cx, cy). */
    public void icon(int id, float cx, float cy, float s, int argb) {
        float sw = Math.max(2, Math.round(s * 0.14f / 2) * 2);
        float h = s / 2;
        switch (id) {
            case IC_CHECK:
                g.strokePolyline(new float[] {cx - h * 0.8f, cy, cx - h * 0.2f, cy + h * 0.6f, cx + h * 0.85f, cy - h * 0.6f},
                        false, sw, argb);
                break;
            case IC_CLOSE:
                g.strokePolyline(new float[] {cx - h * 0.6f, cy - h * 0.6f, cx + h * 0.6f, cy + h * 0.6f}, false, sw, argb);
                g.strokePolyline(new float[] {cx + h * 0.6f, cy - h * 0.6f, cx - h * 0.6f, cy + h * 0.6f}, false, sw, argb);
                break;
            case IC_GEAR:
                g.strokeCircle(cx, cy, h * 0.42f, sw, argb);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    float c = (float) Math.cos(a), sn = (float) Math.sin(a);
                    g.strokePolyline(new float[] {cx + c * h * 0.62f, cy + sn * h * 0.62f, cx + c * h * 0.92f, cy + sn * h * 0.92f},
                            false, sw, argb);
                }
                break;
            case IC_BACK:
                g.strokePolyline(new float[] {cx + h * 0.2f, cy - h * 0.7f, cx - h * 0.5f, cy, cx + h * 0.2f, cy + h * 0.7f},
                        false, sw, argb);
                g.strokePolyline(new float[] {cx - h * 0.5f, cy, cx + h * 0.8f, cy}, false, sw, argb);
                break;
            case IC_PLAY:
                g.fillPolygon(new float[] {cx - h * 0.5f, cy - h * 0.7f, cx + h * 0.75f, cy, cx - h * 0.5f, cy + h * 0.7f}, argb);
                break;
            case IC_REFRESH:
                g.strokeArc(cx - h * 0.7f, cy - h * 0.7f, cx + h * 0.7f, cy + h * 0.7f, -60, 290, sw, argb);
                g.strokePolyline(new float[] {cx + h * 0.35f, cy - h * 0.95f, cx + h * 0.42f, cy - h * 0.55f,
                        cx + h * 0.02f, cy - h * 0.45f}, false, sw, argb);
                break;
            case IC_PAD:
                g.strokeRoundRect(cx - h * 0.95f, cy - h * 0.5f, cx + h * 0.95f, cy + h * 0.55f, h * 0.4f, sw, argb);
                g.strokePolyline(new float[] {cx - h * 0.55f, cy, cx - h * 0.15f, cy}, false, sw, argb);
                g.strokePolyline(new float[] {cx - h * 0.35f, cy - h * 0.2f, cx - h * 0.35f, cy + h * 0.2f}, false, sw, argb);
                g.fillCircle(cx + h * 0.4f, cy - h * 0.08f, h * 0.1f, argb);
                g.fillCircle(cx + h * 0.6f, cy + h * 0.12f, h * 0.1f, argb);
                break;
            case IC_INFO:
                g.strokeCircle(cx, cy, h * 0.85f, sw, argb);
                g.strokePolyline(new float[] {cx, cy - h * 0.05f, cx, cy + h * 0.45f}, false, sw, argb);
                g.fillCircle(cx, cy - h * 0.38f, h * 0.09f, argb);
                break;
            case IC_FILE:
                g.strokePolyline(new float[] {cx - h * 0.55f, cy - h * 0.85f, cx + h * 0.2f, cy - h * 0.85f,
                        cx + h * 0.6f, cy - h * 0.45f, cx + h * 0.6f, cy + h * 0.85f, cx - h * 0.55f, cy + h * 0.85f}, true, sw, argb);
                g.strokePolyline(new float[] {cx - h * 0.25f, cy + h * 0.05f, cx + h * 0.3f, cy + h * 0.05f}, false, sw, argb);
                g.strokePolyline(new float[] {cx - h * 0.25f, cy + h * 0.4f, cx + h * 0.3f, cy + h * 0.4f}, false, sw, argb);
                break;
            case IC_TRASH:
                g.strokePolyline(new float[] {cx - h * 0.75f, cy - h * 0.55f, cx + h * 0.75f, cy - h * 0.55f}, false, sw, argb);
                g.strokeRect(cx - h * 0.5f, cy - h * 0.55f, cx + h * 0.5f, cy + h * 0.85f, sw, argb);
                g.strokePolyline(new float[] {cx - h * 0.2f, cy - h * 0.85f, cx + h * 0.2f, cy - h * 0.85f}, false, sw, argb);
                break;
            default:
                break;
        }
    }
}
