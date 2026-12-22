package unleashed.launcher;

import static unleashed.launcher.Ui.*;

/**
 * The main menu's STAGE EDITOR drawer (docs/EDITOR.md): a small "EDITOR" tab in the middle of the
 * bottom bar; choosing it slides a panel up from the bar with the Java port's card and OPEN EDITOR.
 * The stage editor is reached only from here, in the launcher: never from the game (its pause menu or
 * its own OPTIONS), so the game's levels can't be edited while it runs. The editor starts from copies
 * of them (presets) and saves only the player's own files.
 *
 * <p>Shown on the main menu whenever {@link Platform#hasEditor} (the game file is installed), on a
 * phone and on the PC. Opens with a tap or click on the tab, a swipe up from the bottom bar, the
 * selection moved down to the tab and OK, Y on a controller or E on a keyboard; BACK (B, Esc), the tab,
 * Y / E again, a swipe down or a tap above the panel close it. While it is open the main menu behind it
 * takes no input.
 *
 * <p>Drawn in whole launcher pixels (every position snapped to 2 virtual units), sliding in
 * {@link #SLIDE_MS}; the art (the phone and the night behind it) is our own, drawn with rectangles.
 */
public final class EditorDrawer {
    /** How long the drawer takes to slide up or down. */
    public static final int SLIDE_MS = 200;
    /** The tab, closed: its top on a phone's soft-key bar and on the desktop's hint bar. */
    static final float TAB_Y_PHONE = 486, TAB_H_PHONE = 40, TAB_Y_DESK = 498, TAB_H_DESK = 34;
    /** The panel: its height (it ends at the bottom edge, over the bottom bar) and widest width. */
    static final float PANEL_H = 404, PANEL_MAX_W = 904;
    static final String TITLE = "STAGE EDITOR", LINE = "MAKE YOUR OWN STAGES";
    /** One sentence on the game's levels, the longest that fits the card. */
    static final String[] NOTE = {
        "STARTS FROM THE GAME'S STAGES - YOUR EDITS ARE SAVED AS YOUR OWN FILES",
        "THE GAME'S STAGES ARE KEPT: EDITS ARE YOUR OWN FILES",
        "EDITS ARE SAVED AS YOUR OWN FILES",
    };

    private final Launcher l;
    private final Ui ui;
    /** The slide: from {@code from} to {@code to} (0 closed, 1 open) since {@code start}. */
    private float from, to;
    private long start;
    /** The tab's widget index the last time the main menu took input (where the selection goes back). */
    private int tabWidget = -1;
    /** Shown last frame (the main menu's widgets come back when it isn't). */
    private boolean wasShown;
    /** The tab's place this frame (for the pointer checks). */
    private float tabX, tabY, tabW, tabH;
    /** Which form of the tab fits the bar (0: with its key, 1: without, 2: the triangle alone). */
    private int level;

    EditorDrawer(Launcher l) {
        this.l = l;
        this.ui = l.ui;
    }

    // ---------------- state ----------------

    /** True while open or opening. */
    public boolean isOpen() {
        return to > 0.5f;
    }

    /** How far up it is now: 0 closed, 1 open. */
    public float progress() {
        long t = l.platform.uptimeMillis() - start;
        float f = Math.max(0, Math.min(1, t / (float) SLIDE_MS));
        f = f * f * (3 - 2 * f); // eased at both ends
        return from + (to - from) * f;
    }

    /** True while any of the panel shows (open, opening or closing). */
    boolean shown() {
        return progress() > 0.001f;
    }

    /** Slides it open (the selection goes to OPEN EDITOR). */
    public void open() {
        move(1);
        ui.focus = 0; // the drawer's first widget: OPEN EDITOR (the main menu behind registers none)
    }

    /** Slides it closed. */
    public void close() {
        move(0);
        ui.focus = 0; // while it slides away the tab is its only widget
    }

    private void move(float target) {
        from = progress();
        to = target;
        start = l.platform.uptimeMillis();
    }

    /** Puts it at {@code q} (0 closed, 1 open) at once, staying there: the screenshot tests. */
    public void showAt(float q) {
        from = to = q;
        start = l.platform.uptimeMillis();
        ui.focus = 0;
    }

    /**
     * Called at the start of each frame: true if the drawer belongs on this frame (the main menu, with
     * the editor available). Elsewhere it is closed at once. Coming back from the drawer, the selection
     * goes back to the tab.
     */
    boolean begin() {
        boolean here = l.screen == Launcher.S_HOME && l.platform.hasEditor();
        if (!here) {
            from = to = 0;
            wasShown = false;
            return false;
        }
        boolean shown = shown();
        if (wasShown && !shown && tabWidget >= 0) ui.focus = tabWidget;
        wasShown = shown;
        return true;
    }

    // ---------------- drawing ----------------

    /** The key that opens it, on the tab: Y with a controller, E on a keyboard, none on a touch screen. */
    private String key() {
        if (l.platform.desktop()) return l.platform.padInUse() ? "Y" : "E";
        return ui.keyFocus() ? "Y" : null;
    }

    private float keyW(String key) {
        return key == null ? 0 : ui.textW(F_BOLD, 16, key, 1) + 16;
    }

    /**
     * The tab's widths, widest first (the bottom bar keeps the widest that fits free): the triangle,
     * EDITOR and the key; without the key; the triangle alone (a very narrow window).
     */
    float[] tabWidths() {
        String k = key();
        float label = 24 + 16 + 12 + ui.textW(F_BOLD, 16, "EDITOR", 1) + 24;
        return new float[] {Launcher.snap2(label + (k == null ? 0 : 10 + keyW(k))), Launcher.snap2(label), 64};
    }

    /** The drawer's frame: the tab, and the panel when it shows; takes its keys. */
    void draw() {
        boolean live = l.modal == Launcher.M_NONE && !ui.inert;
        if (live) {
            boolean toggle = ui.editorKey || ui.alt;
            ui.editorKey = false;
            ui.alt = false;
            if (toggle) {
                if (isOpen()) close();
                else open();
            }
        }
        float q = progress();
        boolean desk = l.platform.desktop();
        float closedY = desk ? TAB_Y_DESK : TAB_Y_PHONE;
        tabH = desk ? TAB_H_DESK : TAB_H_PHONE;
        level = l.barMiddleLevel();
        tabW = tabWidths()[level];
        tabX = l.barMiddleX();
        float pw = Math.min(PANEL_MAX_W, ui.vw - 40), px = Launcher.snap2((ui.vw - pw) / 2);
        float openTop = 540 - PANEL_H;
        float openY = openTop - tabH + 2;
        tabY = Launcher.snap2(closedY + (openY - closedY) * q);
        float top = tabY + tabH - 2;
        float was = ui.shifted();
        ui.shift(ui.top); // anchored to the bottom bar (a tall window's bottom edge)
        try {
            if (q > 0.001f) {
                // the main menu dims behind it
                ui.rect(0, -2 * ui.top - 2, ui.vw, ui.vh + 4, rgba(K_NIGHT, Math.round(150 * q)));
                panel(px, top, pw, q);
            }
            tab(q);
        } finally {
            ui.shift(was);
        }
        if (live) pointerGestures(q, top);
    }

    /** A tap above the open panel or a swipe down closes it; a swipe up from the bottom bar opens it. */
    private void pointerGestures(float q, float top) {
        float dy = ui.top; // pointer positions are in the 540-unit field's units, the drawer is drawn top lower
        if (isOpen() && q > 0.97f && ui.tapPending && ui.tapY < top + dy) {
            ui.tapPending = false;
            close();
        }
        if (ui.swipe < 0 && !isOpen() && ui.swipeY > 470 + dy) open();
        else if (ui.swipe > 0 && isOpen()) close();
    }

    /** The tab: ▲ EDITOR closed, ▼ EDITOR open (and the key that opens it, when keys are in use). */
    private void tab(float q) {
        float x = tabX, y = tabY, w = tabW, h = tabH;
        int s = ui.widget(x, y, w, h);
        if (q <= 0.001f && !ui.inert) tabWidget = ui.widgetCount() - 1;
        boolean sel = (s & 1) != 0;
        if (sel) {
            ui.rect(x - 8, y - 8, w + 16, h + 16, rgb(K_YELLOW));
            ui.rect(x - 4, y - 4, w + 8, h + 8, rgb(K_NAVY));
        } else {
            ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        }
        ui.rect(x, y, w, h, rgb(K_BEVEL));
        ui.rect(x + 4, y + 4, w - 8, h - 8, rgb(K_AZURE));
        ui.rect(x + 4, y + h - 10, w - 8, 6, rgb(K_AZURE_DK));
        // the triangle, in whole launcher pixels: up while closed, down while open
        float cx = x + 32, ty = Launcher.snap2(y + h / 2 - 8);
        boolean down = q > 0.5f;
        for (int i = 0; i < 4; i++) { // rows 4 units high, 4 to 16 wide: narrow at the top (up) or the bottom (down)
            float rw = 4 + i * 4;
            ui.rect(cx - rw / 2, ty + (down ? 3 - i : i) * 4, rw, 4, rgb(K_TEXT_Y));
        }
        String label = "EDITOR";
        float lx = x + 24 + 16 + 12;
        if (level <= 1) ui.outlined(F_BOLD, 16, lx, y + (h - 16 * 1.1f) / 2, rgb(sel ? K_TEXT_Y : 0xFFFFFF), label, 1, 2, K_NAVY);
        String k = key();
        if (k != null && level == 0) keyCap(lx + ui.textW(F_BOLD, 16, label, 1) + 10, y + (h - 24) / 2, k);
        if ((s & 2) != 0 && l.modal == Launcher.M_NONE) {
            if (isOpen()) close();
            else open();
        }
    }

    /** A key cap like the desktop hint bar's ([E]). */
    private void keyCap(float x, float y, String key) {
        float kw = keyW(key);
        ui.rect(x - 2, y, kw + 4, 24, rgb(K_NAVY));
        ui.rect(x, y + 2, kw, 20, rgb(K_PALE));
        ui.rect(x, y + 18, kw, 4, rgb(0x8FC8E8));
        ui.text(F_BOLD, 16, x + 8, y + 4, rgb(K_INK), key, 1);
    }

    /** The panel: the title bar, the line, the Java port's card with OPEN EDITOR, and the footer. */
    private void panel(float x, float top, float w, float q) {
        ui.rect(x - 4, top - 2, w + 8, PANEL_H + 8, rgb(K_NAVY));
        ui.rect(x, top, w, PANEL_H + 4, rgb(K_PALE));
        l.bar(x, top, w, 44, 0, 26);
        float tw = ui.textW(F_BOLD, 32, TITLE, 1);
        ui.outlined(F_BOLD, 32, Launcher.snap2(x + (w - tw) / 2), top + 4, rgb(K_TEXT_Y), TITLE, 1, 2, K_NAVY);
        float lw = ui.textW(F_BOLD, 16, LINE, 1);
        ui.text(F_BOLD, 16, Launcher.snap2(x + (w - lw) / 2), top + 54, rgb(K_INK), LINE, 1);
        boolean live = isOpen() && l.modal == Launcher.M_NONE;
        float cx = x + 26, cw = w - 52;
        card(cx, top + 84, cw, 236, live);
        // the footer: a strip, the key that opens the editor, BACK
        l.bar(x, top + 334, w, 16, 0, 0);
        float bw = 120, bx = Launcher.snap2(x + w - 24 - bw);
        String hint = footerHint(bx - (x + 24) - 16);
        if (hint != null) ui.text(F_BOLD, 16, x + 24, top + 366, rgb(K_INK), hint, 1);
        boolean inert = ui.inert;
        ui.inert = inert || !live; // sliding away: drawn, not pressed
        if (l.button(bx, top + 358, bw, 36, "BACK")) close();
        ui.inert = inert;
    }

    /** "ENTER: OPEN EDITOR" (A with a controller), shortened to fit {@code room}; none on a touch screen. */
    private String footerHint(float room) {
        String k = l.platform.desktop() ? (l.platform.padInUse() ? "A" : "ENTER") : ui.keyFocus() ? "A" : null;
        if (k == null) return null;
        for (String s : new String[] {k + ": OPEN EDITOR", k + ": OPEN"}) {
            if (ui.textW(F_BOLD, 16, s, 1) <= room) return s;
        }
        return null;
    }

    /** The Java port's card: its night with the phone, JAVA PORT, the note, and OPEN EDITOR. */
    private void card(float x, float y, float w, float h, boolean live) {
        x = Launcher.snap2(x);
        w = Launcher.snap2(w);
        ui.rect(x - 6, y - 6, w + 12, h + 12, rgb(K_YELLOW));
        ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        float band = 100;
        ui.clip(x, y, w, band);
        night(x, y, w, band);
        ui.noclip();
        ui.rect(x, y + band, w, h - band, rgb(0x171356));
        ui.rect(x, y + band, w, 2, rgb(K_NAVY));
        String name = "JAVA PORT";
        float nw = ui.textW(F_BOLD, 32, name, 1);
        ui.outlined(F_BOLD, 32, Launcher.snap2(x + (w - nw) / 2), y + band + 8, rgb(K_TEXT_Y), name, 1, 2, K_NAVY);
        int pick = 0;
        while (pick < NOTE.length - 1 && ui.textW(F_REG, 16, NOTE[pick], 0) > w - 32) pick++;
        float tw = ui.textW(F_REG, 16, NOTE[pick], 0);
        ui.text(F_REG, 16, Launcher.snap2(x + (w - tw) / 2), y + band + 50, rgb(K_PALE), NOTE[pick], 0);
        float bw = Math.min(300, w - 48), bx = Launcher.snap2(x + (w - bw) / 2), by = y + h - 52;
        boolean lit = !ui.keyFocus(); // OPEN EDITOR is what OK / Enter does: it shows lit until the keys move
        boolean inert = ui.inert;
        ui.inert = inert || !live; // sliding away: drawn, not pressed
        if (l.button(bx, by, bw, 40, "OPEN EDITOR", true, false, lit)) openEditor();
        ui.inert = inert;
    }

    /** OPEN EDITOR: the drawer closes at once (coming back finds the main menu) and the editor opens. */
    private void openEditor() {
        from = to = 0;
        wasShown = true; // the selection goes back to the tab
        l.platform.openEditor();
    }

    // ---------------- the card's art (our own, in launcher pixels) ----------------

    /** A night over a city with a moon, and the Java phone in front of it. */
    private void night(float x, float y, float w, float h) {
        night(x, y, w, h, true);
    }

    /** The same night, {@code phone}: with the moon and the phone in the middle (the main menu's picture can go without). */
    void night(float x, float y, float w, float h, boolean phone) {
        int[] sky = {K_NIGHT, 0x0A0C5A, 0x1A1080, 0x271087, 0x35229C};
        float bh = h / sky.length;
        for (int i = 0; i < sky.length; i++) ui.rect(x, y + Launcher.snap2(i * bh), w, Launcher.snap2(bh) + 2, rgb(sky[i]));
        long now = l.platform.uptimeMillis();
        // stars: a few twinkle (on or off, no fading)
        for (int i = 0; i < 46; i++) {
            float sx = x + Launcher.snap2((hash(i, 5) % 1000) / 1000f * w), sy = y + 4 + Launcher.snap2((hash(i, 9) % 1000) / 1000f * (h - 40));
            boolean on = i % 5 != 0 || ((now / 400 + i) & 1) == 0;
            if (on) ui.rect(sx, sy, 2, 2, rgb(i % 4 == 0 ? K_TEXT_Y : K_PALE));
        }
        float cx = Launcher.snap2(x + w / 2), cy = y + 54;
        // the moon, its two rings of dots and a crater shadow
        if (phone) {
            ring(cx, cy, 58, rgba(0x7CBDEB, 90));
            ring(cx, cy, 48, rgba(0x9DDDFF, 120));
            disc(cx, cy, 38, rgb(0x4E78CB));
            disc(cx - 4, cy - 6, 30, rgb(0xAFE3FE));
            disc(cx + 14, cy - 14, 10, rgb(0x6FAFE6));
        }
        // hills and a city along the bottom
        for (float hx = x - 40; hx < x + w + 40; hx += 40) {
            float top = y + h - 34 - Launcher.snap2((hash((int) hx, 3) % 12));
            ui.quad(hx, y + h, hx + 20, top, hx + 40, top + 6, hx + 60, y + h, rgb(0x17247A));
        }
        float bx = x;
        int n = 0;
        while (bx < x + w) {
            float bw = 18 + (hash(n, 13) % 4) * 6, bht = 14 + (hash(n, 17) % 6) * 4;
            float by = y + h - bht;
            if (!phone || Math.abs(bx + bw / 2 - cx) > 40) { // the phone stands in the middle
                ui.rect(bx, by, bw, bht, rgb(0x101247));
                ui.rect(bx, by, bw, 2, rgb(0x303783));
                for (float wy = by + 6; wy < y + h - 4; wy += 8)
                    for (float wx = bx + 4; wx < bx + bw - 4; wx += 6)
                        if (hash((int) (wx * 7 + wy), n) % 3 == 0) ui.rect(wx, wy, 2, 2, rgb(0xE8D870));
            }
            bx += bw + 2;
            n++;
        }
        if (phone) phone(cx, cy + 4);
    }

    /** The Java port's phone (24 x 36 launcher pixels), centred on (cx, cy): our own drawing. */
    private void phone(float cx, float cy) {
        float x = cx - 24, y = cy - 36; // 48 x 72 units
        r(x, y + 2, 48, 68, K_NAVY);           // outline (rounded corners: the corners stay open)
        r(x + 2, y, 44, 72, K_NAVY);
        r(x + 4, y + 4, 40, 64, K_BEVEL);       // the body
        r(x + 6, y + 6, 36, 60, K_AZURE);
        r(x + 6, y + 58, 36, 8, K_AZURE_DK);
        r(x + 10, y + 10, 28, 30, K_NAVY);      // the screen's frame
        r(x + 12, y + 12, 24, 26, 0x164DAD);    // the screen: a little stage on it
        r(x + 12, y + 12, 24, 2, K_PALE);
        r(x + 12, y + 32, 24, 6, 0x30C860);
        r(x + 12, y + 36, 24, 2, 0x107040);
        r(x + 26, y + 26, 6, 6, 0x8FC8E8);
        r(x + 16, y + 22, 4, 4, K_TEXT_Y);      // a ring
        r(x + 17, y + 23, 2, 2, 0x164DAD);
        r(x + 18, y + 44, 12, 4, K_PALE);       // the select key
        for (int i = 0; i < 3; i++)             // the keypad
            for (int j = 0; j < 2; j++) r(x + 12 + i * 10, y + 52 + j * 6, 6, 2, K_NAVY);
    }

    private void r(float x, float y, float w, float h, int hex) {
        ui.rect(x, y, w, h, rgb(hex));
    }

    /** A filled circle of whole launcher pixels (2-unit rows). */
    private void disc(float cx, float cy, float rad, int argb) {
        for (float yy = -rad; yy < rad; yy += 2) {
            float m = yy + 1;
            float half = (float) Math.sqrt(Math.max(0, rad * rad - m * m));
            float a = Launcher.snap2(half);
            if (a > 0) ui.rect(cx - a, cy + yy, a * 2, 2, argb);
        }
    }

    /** A ring of single launcher-pixel dots. */
    private void ring(float cx, float cy, float rad, int argb) {
        int n = (int) (rad * 1.2f);
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            ui.rect(Launcher.snap2(cx + rad * (float) Math.cos(a)), Launcher.snap2(cy + rad * (float) Math.sin(a)), 2, 2, argb);
        }
    }

    private static int hash(int a, int b) {
        int h = a * 73856093 ^ b * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return h & 0x7fffffff;
    }
}
