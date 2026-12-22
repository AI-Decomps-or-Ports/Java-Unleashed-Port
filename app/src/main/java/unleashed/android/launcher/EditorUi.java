package unleashed.android.launcher;

import android.content.res.AssetManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.KeyEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * The stage editor's tiny immediate-mode UI over an Android Canvas (the launcher's own Ui is the
 * shared one in the launcher module, drawn through Gfx; the editor draws straight on a Canvas):
 * every frame the screen draws its widgets and asks "was this clicked?". Coordinates are in a
 * virtual screen 540 units tall (as wide as the phone's aspect needs). The editor draws its chrome
 * into a half-size bitmap without anti-aliasing and scales it up with sharp pixels (nearest
 * neighbour only), so it looks like the game's own pixel-art menus. Works with touch, and with a
 * D-pad / controller (arrows move the yellow selection, A presses).
 */
final class EditorUi {
    // the game's own menu colours: azure bars and buttons with a light bevel and a navy outline,
    // a pale cyan panel, a yellow frame on the selected item, over a deep indigo night sky
    static final int K_AZURE = 0x03A1FB, K_AZURE_DK = 0x1878D8, K_AZURE_DK2 = 0x104FAB, K_BEVEL = 0x76BDFE;
    static final int K_NAVY = 0x020662, K_INK = 0x181858, K_PALE = 0xB4EDFF, K_YELLOW = 0xF8EA04;
    static final int K_TEXT_Y = 0xFDF24C, K_NIGHT = 0x010333, K_VIOLET = 0x301088, K_VIOLET2 = 0x4830B0;
    static final int K_LILAC = 0x8068E8, K_PINK = 0xF070C8, K_RED = 0xE83030, K_GREEN = 0x30C860;

    static final int F_REG = 0, F_BOLD = 1;
    static final int IC_CHECK = 0, IC_CLOSE = 1, IC_GEAR = 2, IC_BACK = 3, IC_PLAY = 4, IC_REFRESH = 5,
            IC_PAD = 6, IC_INFO = 7, IC_FILE = 8, IC_TRASH = 9;

    final Typeface[] fonts = new Typeface[2];
    final Paint paint = new Paint(); // no anti-aliasing: crisp pixels like the game
    Canvas c;
    float vw = 960, vh = 540, scale = 1, offX, offY;

    // touch: where the finger is, and a tap waiting to be handled this frame
    boolean down;
    float tx, ty;
    boolean tapPending;
    float tapX, tapY;
    float downX, downY;
    /** A finger held still on a widget (the view's long-press timer): the widget under it reports bit 4 once. */
    boolean holdPending;
    float holdX, holdY;
    /**
     * A widget acted on the hold ({@link #useHold}): the release is no tap. A widget with nothing to do
     * on a hold leaves it, so a slow tap still taps.
     */
    boolean held;
    private boolean holdOffered;
    /** The finger that is down moved past a tap's slop. */
    boolean movedAway;

    // controller focus: widgets register their rectangles each frame
    final List<RectF> focusables = new ArrayList<>();
    final List<RectF> lastFocusables = new ArrayList<>();
    int focus = -1;        // index into this frame's list
    boolean activate;      // A / Enter pressed: press the focused widget
    boolean back;          // B / Back pressed this frame
    boolean usingPad;      // last input came from keys (show the focus ring)
    boolean inert;         // widgets are drawn but don't react (the screen behind a dialog)
    private int pendingMove = -1;

    EditorUi(AssetManager assets) {
        String[] files = {"fonts/Silkscreen-Regular.ttf", "fonts/Silkscreen-Bold.ttf"};
        for (int i = 0; i < files.length; i++) {
            try {
                fonts[i] = Typeface.createFromAsset(assets, files[i]);
            } catch (RuntimeException e) {
                fonts[i] = Typeface.DEFAULT_BOLD;
            }
        }
    }

    /**
     * Starts a frame on {@code canvas} ({@code w} x {@code h} pixels); {@code viewH} is the real
     * view's height, for turning touches into virtual coordinates.
     */
    void begin(Canvas canvas, int w, int h, int viewH) {
        c = canvas;
        float draw = h / 540f;
        scale = viewH / 540f;
        vh = 540;
        vw = w / draw;
        offX = 0;
        offY = 0;
        c.save();
        c.scale(draw, draw);
        lastFocusables.clear();
        lastFocusables.addAll(focusables);
        focusables.clear();
        if (pendingMove >= 0) {
            focus = moveFocus(lastFocusables, focus, pendingMove);
            pendingMove = -1;
        }
        if (focus >= lastFocusables.size()) focus = lastFocusables.isEmpty() ? -1 : 0;
    }

    /** Ends a frame; taps and presses not used by any widget are dropped. */
    void end() {
        c.restore();
        tapPending = false;
        activate = false;
        back = false;
        holdPending = false;
    }

    // ---- input from the View ----

    void touch(int action, float x, float y) {
        usingPad = false;
        tx = x / scale;
        ty = y / scale;
        if (action == android.view.MotionEvent.ACTION_DOWN) {
            down = true;
            downX = tx;
            downY = ty;
            held = movedAway = holdOffered = false;
        } else if (action == android.view.MotionEvent.ACTION_MOVE) {
            if (Math.abs(tx - downX) >= 24 || Math.abs(ty - downY) >= 24) movedAway = true;
        } else if (action == android.view.MotionEvent.ACTION_UP) {
            down = false;
            // a tap is a press and release in about the same place (a held press is not)
            if (!held && Math.abs(tx - downX) < 24 && Math.abs(ty - downY) < 24) {
                tapPending = true;
                tapX = tx;
                tapY = ty;
            }
        } else if (action == android.view.MotionEvent.ACTION_CANCEL) {
            down = false;
        }
    }

    /**
     * The finger has stayed down on the same place for a long press: the widget under it gets a hold
     * (bit 4 of {@link #widget}) on the next frame. Returns false if the finger is up or moved.
     */
    boolean hold() {
        if (!down || movedAway || holdOffered) return false;
        holdOffered = true;
        holdPending = true;
        holdX = downX;
        holdY = downY;
        return true;
    }

    /** Returns true if the key was used. */
    boolean key(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP: return move(0);
            case KeyEvent.KEYCODE_DPAD_DOWN: return move(1);
            case KeyEvent.KEYCODE_DPAD_LEFT: return move(2);
            case KeyEvent.KEYCODE_DPAD_RIGHT: return move(3);
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_BUTTON_START:
                usingPad = true;
                if (focus < 0) focus = 0;
                else activate = true;
                return true;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_ESCAPE:
                back = true;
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
    static int moveFocus(List<RectF> rs, int from, int dir) {
        if (rs.isEmpty()) return -1;
        if (from < 0 || from >= rs.size()) return 0;
        RectF a = rs.get(from);
        float ax = a.centerX(), ay = a.centerY();
        int best = from;
        float bestScore = Float.MAX_VALUE;
        for (int i = 0; i < rs.size(); i++) {
            if (i == from) continue;
            RectF b = rs.get(i);
            float dx = b.centerX() - ax, dy = b.centerY() - ay;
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

    // ---- widgets' building blocks ----

    /** Registers a widget for focus; returns its state: bit 1 hovered/pressed or focused, bit 2 clicked, bit 4 held (a long press). */
    int widget(float x, float y, float w, float h) {
        if (inert) return 0;
        RectF r = new RectF(x, y, x + w, y + h);
        int idx = focusables.size();
        focusables.add(r);
        boolean focused = usingPad && idx == focus;
        boolean pressed = !usingPad && down && r.contains(tx, ty);
        int s = (focused || pressed) ? 1 : 0;
        if (tapPending && r.contains(tapX, tapY)) {
            tapPending = false;
            focus = idx;
            s |= 2;
        }
        if (focused && activate) {
            activate = false;
            s |= 2;
        }
        if (holdPending && r.contains(holdX, holdY)) {
            holdPending = false;
            s |= 4;
        }
        return s;
    }

    /** True while the finger is down on the widget (for the pressed-in look). */
    boolean pressedIn(float x, float y, float w, float h) {
        return !inert && !usingPad && down && x <= tx && tx <= x + w && y <= ty && ty <= y + h;
    }

    static int rgb(int hex) {
        return 0xFF000000 | hex;
    }

    static int rgba(int hex, int a) {
        return (a << 24) | (hex & 0xFFFFFF);
    }

    static int lighten(int hex, int amt) {
        int r = Math.min(255, ((hex >> 16) & 255) + amt), g = Math.min(255, ((hex >> 8) & 255) + amt),
                b = Math.min(255, (hex & 255) + amt);
        return (r << 16) | (g << 8) | b;
    }

    static int mix(int a, int b, float k) {
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * k);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * k);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * k);
        return (r << 16) | (g << 8) | bl;
    }

    void rect(float x, float y, float w, float h, int argb) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(argb);
        c.drawRect(x, y, x + w, y + h, paint);
    }

    void quad(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int argb) {
        Path p = new Path();
        p.moveTo(x0, y0);
        p.lineTo(x1, y1);
        p.lineTo(x2, y2);
        p.lineTo(x3, y3);
        p.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(argb);
        c.drawPath(p, paint);
    }

    private void font(int f, float size, float spacing) {
        paint.setAntiAlias(false);
        paint.setTypeface(fonts[f]);
        paint.setTextSize(size);
        paint.setLetterSpacing(spacing / size);
    }

    float textW(int f, float size, String s, float spacing) {
        font(f, size, spacing);
        return paint.measureText(s);
    }

    /** Text with its top at y (like the PC launcher's ui_text). */
    void text(int f, float size, float x, float y, int argb, String s, float spacing) {
        font(f, size, spacing);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(argb);
        c.drawText(s, x, y + size * 0.98f, paint);
    }

    /**
     * Outlined lettering like the game menus' text: the letters drawn in {@code ink} one step in
     * each of the 8 directions (ow = step size, 2 = one bitmap pixel), then in the colour.
     */
    void outlined(int f, float size, float x, float y, int argb, String s, float spacing, float ow, int ink) {
        font(f, size, spacing);
        float base = y + size * 0.98f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(rgb(ink));
        for (int dy = -1; dy <= 1; dy++)
            for (int dx = -1; dx <= 1; dx++)
                if (dx != 0 || dy != 0) c.drawText(s, x + dx * ow, base + dy * ow, paint);
        paint.setColor(argb);
        c.drawText(s, x, base, paint);
    }

    /** Word-wrapped text; returns the height used. */
    float textWrap(int f, float size, float x, float y, float w, float lineH, int argb, String s, float spacing) {
        font(f, size, spacing);
        float yy = y;
        for (String para : s.split("\n", -1)) {
            String line = "";
            for (String word : para.split(" ")) {
                String t = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && paint.measureText(t) > w) {
                    text(f, size, x, yy, argb, line, spacing);
                    yy += lineH;
                    line = word;
                } else {
                    line = t;
                }
            }
            text(f, size, x, yy, argb, line, spacing);
            yy += lineH;
        }
        return yy - y;
    }

    /** How many lines textWrap would draw {@code s} in (same wrapping, nothing drawn). */
    int textLines(int f, float size, float w, String s, float spacing) {
        font(f, size, spacing);
        int lines = 0;
        for (String para : s.split("\n", -1)) {
            String line = "";
            for (String word : para.split(" ")) {
                String t = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && paint.measureText(t) > w) {
                    lines++;
                    line = word;
                } else {
                    line = t;
                }
            }
            lines++;
        }
        return lines;
    }

    /**
     * {@code s} cut to the whole words that fit in {@code maxW} (never a cut letter): "MAZURI ACT 1" may
     * become "MAZURI ACT" or "MAZURI"; "" if not even the first word fits.
     */
    String fitWords(int f, float size, String s, float spacing, float maxW) {
        if (textW(f, size, s, spacing) <= maxW) return s;
        String[] words = s.split(" ");
        String best = "";
        String t = "";
        for (String w : words) {
            if (w.isEmpty()) continue;
            String next = t.isEmpty() ? w : t + " " + w;
            if (textW(f, size, next, spacing) > maxW) break;
            t = next;
            // never end on a lone joining mark ("CHUN-NAN -")
            if (!w.equals("-") && !w.equals("*")) best = t;
        }
        return best;
    }

    /**
     * Like {@link #fitWords}, but a phrase cut short ends where a clause ends (before its last comma,
     * colon or bracket) so it never trails off mid-thought: "PICK AN OBJECT, TAP THE STAGE" becomes
     * "PICK AN OBJECT" rather than "PICK AN OBJECT, TAP THE".
     */
    String fitPhrase(int f, float size, String s, float spacing, float maxW) {
        String w = fitWords(f, size, s, spacing, maxW);
        if (w.equals(s) || w.isEmpty()) return w;
        // a clause break is a mark followed by a space ("2917,47" is a number, not a break)
        String t = w + " ";
        int cut = Math.max(Math.max(t.lastIndexOf(", "), t.lastIndexOf(": ")), Math.max(t.lastIndexOf(" ("), t.lastIndexOf(". ")));
        // only where the clause keeps most of what fits ("TIP: ..." is a label, not a clause to stop at)
        return cut > 0 && cut * 2 >= w.length() ? w.substring(0, cut).trim() : w;
    }

    /**
     * A small ARGB picture ({@code w} x {@code h}, 0 = clear) drawn as whole squares of {@code k}
     * virtual units each (k 2 = one bitmap pixel): sharp at any size, never smoothed.
     */
    void pixels(int[] px, int w, int h, float x, float y, float k) {
        paint.setStyle(Paint.Style.FILL);
        for (int yy = 0; yy < h; yy++) {
            for (int xx = 0; xx < w; xx++) {
                int col = px[xx + yy * w];
                if ((col >>> 24) == 0) continue;
                paint.setColor(col | 0xFF000000);
                c.drawRect(x + xx * k, y + yy * k, x + (xx + 1) * k, y + (yy + 1) * k, paint);
            }
        }
    }

    /** The widget that got the hold acted on it: the finger's release is not a tap as well. */
    void useHold() {
        held = true;
    }

    void clip(float x, float y, float w, float h) {
        c.save();
        c.clipRect(x, y, x + w, y + h);
    }

    void noclip() {
        c.restore();
    }

    /** Simple line icons, centred on (cx, cy). */
    void icon(int id, float cx, float cy, float s, int argb) {
        paint.setAntiAlias(false);
        paint.setColor(argb);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2, Math.round(s * 0.14f / 2) * 2));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        float h = s / 2;
        Path p = new Path();
        switch (id) {
            case IC_CHECK:
                p.moveTo(cx - h * 0.8f, cy);
                p.lineTo(cx - h * 0.2f, cy + h * 0.6f);
                p.lineTo(cx + h * 0.85f, cy - h * 0.6f);
                c.drawPath(p, paint);
                break;
            case IC_CLOSE:
                c.drawLine(cx - h * 0.6f, cy - h * 0.6f, cx + h * 0.6f, cy + h * 0.6f, paint);
                c.drawLine(cx + h * 0.6f, cy - h * 0.6f, cx - h * 0.6f, cy + h * 0.6f, paint);
                break;
            case IC_GEAR:
                c.drawCircle(cx, cy, h * 0.42f, paint);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    c.drawLine(cx + (float) Math.cos(a) * h * 0.62f, cy + (float) Math.sin(a) * h * 0.62f,
                            cx + (float) Math.cos(a) * h * 0.92f, cy + (float) Math.sin(a) * h * 0.92f, paint);
                }
                break;
            case IC_BACK:
                p.moveTo(cx + h * 0.2f, cy - h * 0.7f);
                p.lineTo(cx - h * 0.5f, cy);
                p.lineTo(cx + h * 0.2f, cy + h * 0.7f);
                c.drawPath(p, paint);
                c.drawLine(cx - h * 0.5f, cy, cx + h * 0.8f, cy, paint);
                break;
            case IC_PLAY:
                paint.setStyle(Paint.Style.FILL);
                p.moveTo(cx - h * 0.5f, cy - h * 0.7f);
                p.lineTo(cx + h * 0.75f, cy);
                p.lineTo(cx - h * 0.5f, cy + h * 0.7f);
                p.close();
                c.drawPath(p, paint);
                break;
            case IC_REFRESH:
                c.drawArc(new RectF(cx - h * 0.7f, cy - h * 0.7f, cx + h * 0.7f, cy + h * 0.7f), -60, 290, false, paint);
                p.moveTo(cx + h * 0.35f, cy - h * 0.95f);
                p.lineTo(cx + h * 0.42f, cy - h * 0.55f);
                p.lineTo(cx + h * 0.02f, cy - h * 0.45f);
                c.drawPath(p, paint);
                break;
            case IC_PAD:
                c.drawRoundRect(new RectF(cx - h * 0.95f, cy - h * 0.5f, cx + h * 0.95f, cy + h * 0.55f), h * 0.4f, h * 0.4f, paint);
                c.drawLine(cx - h * 0.55f, cy, cx - h * 0.15f, cy, paint);
                c.drawLine(cx - h * 0.35f, cy - h * 0.2f, cx - h * 0.35f, cy + h * 0.2f, paint);
                paint.setStyle(Paint.Style.FILL);
                c.drawCircle(cx + h * 0.4f, cy - h * 0.08f, h * 0.1f, paint);
                c.drawCircle(cx + h * 0.6f, cy + h * 0.12f, h * 0.1f, paint);
                break;
            case IC_INFO:
                c.drawCircle(cx, cy, h * 0.85f, paint);
                c.drawLine(cx, cy - h * 0.05f, cx, cy + h * 0.45f, paint);
                paint.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - h * 0.38f, h * 0.09f, paint);
                break;
            case IC_FILE:
                p.moveTo(cx - h * 0.55f, cy - h * 0.85f);
                p.lineTo(cx + h * 0.2f, cy - h * 0.85f);
                p.lineTo(cx + h * 0.6f, cy - h * 0.45f);
                p.lineTo(cx + h * 0.6f, cy + h * 0.85f);
                p.lineTo(cx - h * 0.55f, cy + h * 0.85f);
                p.close();
                c.drawPath(p, paint);
                c.drawLine(cx - h * 0.25f, cy + h * 0.05f, cx + h * 0.3f, cy + h * 0.05f, paint);
                c.drawLine(cx - h * 0.25f, cy + h * 0.4f, cx + h * 0.3f, cy + h * 0.4f, paint);
                break;
            case IC_TRASH:
                c.drawLine(cx - h * 0.75f, cy - h * 0.55f, cx + h * 0.75f, cy - h * 0.55f, paint);
                c.drawRect(cx - h * 0.5f, cy - h * 0.55f, cx + h * 0.5f, cy + h * 0.85f, paint);
                c.drawLine(cx - h * 0.2f, cy - h * 0.85f, cx + h * 0.2f, cy - h * 0.85f, paint);
                break;
            default:
                break;
        }
        paint.setStyle(Paint.Style.FILL);
    }
}
