package unleashed.launcher;

import static unleashed.launcher.Ui.*;

/**
 * The launcher's screens, in the look of the game's own menus: azure bars and buttons with a navy
 * outline, pale cyan panels, a yellow frame on the selected button, pixel lettering, over a night
 * sky with a bolt of light. The platform draws it small (about 270 pixels high) and scales it up with
 * sharp pixels.
 *
 * <p>Screens: first-run AI notice, set up (choose your game file), unpacking, main menu, options,
 * extras and sound test, controls, credits. The same screens, layout and words as the Android
 * launcher had, drawn through {@link Gfx} and reading settings through {@link Prefs}, so the Android
 * app and the PC version share one copy. Platform differences are asked of the {@link Platform}
 * (touch screen or not, its name, how updates are applied).
 *
 * <p>Call {@link #frame} once per displayed frame on the UI thread; input goes to {@link #ui}. The
 * screen and job fields are public for the platforms' screenshot tests.
 */
public final class Launcher {
    public static final int S_SETUP = 0, S_WORK = 1, S_HOME = 2, S_OPTIONS = 3, S_CONTROLS = 4, S_CREDITS = 5,
            S_EXTRAS = 6, S_SOUND_TEST = 7, S_DISCLOSURE = 8, S_UPDATES = 9, S_BUG_REPORT = 10;
    public static final int M_NONE = 0, M_FORGET = 1, M_ERROR = 2, M_FORGET_ART = 3;
    /** Desktop: "quit?" before leaving; a question with two answers ({@link #confirm}). */
    public static final int M_QUIT = 4, M_CONFIRM = 5;
    private String confirmYes = "YES", confirmNo = "NO";
    private Runnable confirmAction;
    /** The selection behind a {@link #confirm} question, given back when it closes (-1: none). */
    private int focusBehind = -1;
    /** Sound test: stop the test track and play nothing / back to the launcher's own music. */
    public static final int TRACK_SILENCE = -2, TRACK_LAUNCHER = -1;

    /**
     * OPTIONS' categories on a touch screen, one roomy page each (the PC's SETTINGS has the same tabs,
     * down its side, with KEYBOARD instead of TOUCH and FILES after them). CONTROLLER: the controller's
     * buttons ({@link BindTabs}); TOUCH: the touch controls, their two layouts (day and Werehog stages)
     * with a preview, and their settings.
     */
    public static final String[] OPTIONS_TABS = {"DISPLAY", "SOUND", "CONTROLS", "CONTROLLER", "TOUCH", "GAME", "MENUS", "VERSION"};
    public static final int OT_DISPLAY = 0, OT_SOUND = 1, OT_CONTROLS = 2, OT_CONTROLLER = 3, OT_TOUCH = 4, OT_GAME = 5,
            OT_MENUS = 6, OT_VERSION = 7;
    /** EXTRAS' categories; SOUND TEST is the {@link #S_SOUND_TEST} screen (it stops the launcher's music). */
    public static final String[] EXTRAS_TABS = {"STAGES", "PLAY", "SOUND TEST"};
    public static final int ET_STAGES = 0, ET_PLAY = 1, ET_SOUND_TEST = 2;
    /** The open OPTIONS category and EXTRAS category (STAGES or PLAY; kept while the launcher runs). */
    public int optionsTab = OT_DISPLAY, extrasTab = ET_STAGES;
    /** The screen the last frame drew (a screen with tabs puts the selection on its open tab when entered). */
    private int drawnScreen = -1;
    /** The main menu's selection when it was left: coming back finds it there. */
    private int homeFocus = -1;

    public final Ui ui = new Ui();
    final Platform platform;
    /** The settings (for a platform's own screens). */
    public final Prefs prefs;

    public int screen;
    private boolean disclosureFromCredits;
    public int modal = M_NONE;
    String modalTitle = "", modalText = "";
    String toast = "";
    long toastUntil;
    private int lastTrack = -1;
    /** The UPDATES and REPORT BUG screens. */
    public final LauncherUpdates updates;
    public final LauncherBugReport bugReport;
    /** The main menu's STAGE EDITOR drawer (docs/EDITOR.md). */
    public final EditorDrawer editorDrawer;
    /** The main menu's picture (Android). */
    final HomePicture homePicture = new HomePicture(this);
    /** The KEYBOARD and CONTROLLER pages (Android's OPTIONS > CONTROLLER, the PC's SETTINGS). */
    public final BindTabs binds;
    /** OPTIONS > TOUCH: the layout shown and edited is the Werehog stages' (true) or the day stages'. */
    public boolean touchWerehog;

    // the chosen file and what checking it said
    String fileName;
    GameFile.Check check;

    // the install job (runs on its own thread)
    public volatile int jobStep;
    public volatile double jobFrac;
    public volatile String jobStatus = "";
    public volatile int jobDone; // 0 running, 1 done, -1 failed, -2 cancelled
    volatile boolean jobCancel;
    volatile String jobError = "";

    public Launcher(Platform platform, Prefs prefs) {
        this.platform = platform;
        this.prefs = prefs;
        screen = prefs.getBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, false) ? initialMenu() : S_DISCLOSURE;
        updates = new LauncherUpdates(this);
        bugReport = new LauncherBugReport(this);
        editorDrawer = new EditorDrawer(this);
        binds = new BindTabs(this);
    }

    private int initialMenu() {
        return GameFile.installed(platform.gameDir()) ? S_HOME : S_SETUP;
    }

    /** The screen shown now (S_*). */
    public int screen() {
        return screen;
    }

    public void toast(String s) {
        toast = s;
        toastUntil = platform.uptimeMillis() + 2600;
    }

    /**
     * Asks a question with two answers ({@code yes} runs {@code action}, {@code no} closes); BACK closes.
     * Used by the desktop's own screens.
     */
    public void confirm(String title, String text, String yes, String no, Runnable action) {
        modal = M_CONFIRM;
        modalTitle = title;
        modalText = text;
        confirmYes = yes;
        confirmNo = no;
        confirmAction = action;
        focusBehind = ui.focus;
        ui.focus = 0;
    }

    /** Shows a dialog with an OK button. */
    public void error(String title, String text) {
        modal = M_ERROR;
        modalTitle = title;
        modalText = text;
    }

    /** The picker returned a file, already checked (UI thread). */
    public void fileChosen(String name, GameFile.Check c) {
        fileName = name;
        check = c;
        screen = S_SETUP;
    }

    /** The 240x320 jar was checked and installed (null) or refused (the reason). UI thread. */
    public void hdJarChosen(String why) {
        if (why == null) {
            prefs.putString(PrefKeys.ART, PrefKeys.KEY_ART, PrefKeys.MOBILE);
            toast(PrefKeys.VERSION_MOBILE_TOAST);
        } else {
            error("CAN'T USE THAT FILE", why);
        }
    }

    // ---------------- frame ----------------

    /**
     * Draws one frame and handles the input that came since the last one. {@code virtualWidth} is
     * the width in virtual units (540 high), {@code pointerScale} window pixels per virtual unit.
     */
    public void frame(Gfx g, float virtualWidth, float pointerScale) {
        frame(g, virtualWidth, 540, pointerScale);
    }

    /**
     * As above, for a window taller than the launcher's 540 units ({@code virtualHeight}, the PC): the
     * platform draws the 540-unit field {@link Ui#top} units down; the background fills the whole
     * height, the header sits at the top edge and the bottom bar at the bottom edge.
     */
    public void frame(Gfx g, float virtualWidth, float virtualHeight, float pointerScale) {
        ui.begin(g, virtualWidth, virtualHeight, pointerScale);
        if (modal == M_NONE && focusBehind >= 0) {
            // a question closed last frame: the selection goes back to where it was (with keys, the
            // dialog's NO is widget 0, which on a screen with tabs would be the first tab, and open it)
            ui.focus = focusBehind;
            focusBehind = -1;
        }
        if (screen != drawnScreen) {
            if (drawnScreen == S_HOME) homeFocus = ui.pressed;
            else if (screen == S_HOME && homeFocus >= 0) ui.focus = homeFocus;
            // a screen with tabs starts with the selection on its open tab (its first widgets are the tabs)
            if (screen == S_OPTIONS && !platform.desktop()) ui.focus = optionsTab;
            else if (screen == S_EXTRAS) ui.focus = extrasTab;
            else if (screen == S_SOUND_TEST) ui.focus = ET_SOUND_TEST;
            drawnScreen = screen;
        }
        boolean back = ui.back;
        int wasScreen = screen, wasModal = modal;
        ui.pressed = -1;
        footerRight = ui.vw - 24;
        hintsRight = 0;
        // the main menu's STAGE EDITOR drawer: its tab keeps the middle of the bottom bar free
        boolean drawer = editorDrawer.begin();
        barMiddleWs = drawer ? editorDrawer.tabWidths() : NO_MIDDLE;
        barMiddleLevel = 0;
        barMiddleX = -1;
        communityWidget = -1;
        if (modal != M_NONE) {
            ui.inert = true; // the screen behind a dialog doesn't take input
            drawAny();
            if (drawer) editorDrawer.draw();
            ui.inert = false;
            drawModal();
        } else if (drawer && editorDrawer.shown()) {
            ui.inert = true; // the main menu behind the drawer doesn't take input
            drawAny();
            ui.inert = false;
            editorDrawer.draw();
        } else {
            drawAny();
            if (drawer) editorDrawer.draw();
        }
        drawToast();
        ui.end();
        if (back) handleBack();
        menuSound(wasScreen, wasModal, back);
    }

    /** The frame's menu sound (LAUNCHER SOUND): what the screens asked for, or going back's. */
    private void menuSound(int wasScreen, int wasModal, boolean back) {
        boolean left = screen == S_HOME && wasScreen != S_HOME && wasScreen != S_WORK || modal == M_NONE && wasModal != M_NONE;
        if (left || back) ui.sound(Ui.SND_BACK);
        if (ui.sound >= 0 && PrefKeys.launcherSounds(prefs)) platform.uiSound(ui.sound);
        ui.sound = -1;
    }

    /** The platform's own screen, or the shared one. */
    private void drawAny() {
        Screens own = platform.screens();
        if (own == null || !own.draw(screen)) drawScreen();
    }

    /** Leaves: at once on a phone; a desktop asks first. */
    public void requestQuit() {
        if (platform.desktop()) {
            modal = M_QUIT;
            ui.focus = 0;
        } else {
            platform.quit();
        }
    }

    /** Back: closes a dialog, goes back a screen, or (on the first screen) leaves. */
    private void handleBack() {
        Screens own = platform.screens();
        if (modal != M_NONE) modal = M_NONE;
        else if (binds.back()) return; // a page waiting for a key or button: stop waiting
        else if (screen == S_HOME && editorDrawer.isOpen()) editorDrawer.close();
        else if (own != null && own.back(screen)) return;
        else if (screen == S_DISCLOSURE) leaveDisclosure();
        else if (screen == S_OPTIONS || screen == S_CONTROLS || screen == S_CREDITS) screen = S_HOME;
        else if (screen == S_EXTRAS || screen == S_SOUND_TEST) extrasBack();
        else if (screen == S_BUG_REPORT) bugReport.back();
        else if (screen == S_UPDATES) updates.back();
        else if (screen == S_WORK) jobCancel = true;
        else requestQuit();
    }

    private void drawScreen() {
        switch (screen) {
            case S_DISCLOSURE: screenDisclosure(); break;
            case S_SETUP: screenSetup(); break;
            case S_WORK: screenWork(); break;
            case S_HOME: screenHome(); break;
            case S_OPTIONS: screenOptions(); break;
            case S_CONTROLS: screenControls(); break;
            case S_CREDITS: screenCredits(); break;
            case S_EXTRAS:
            case S_SOUND_TEST: screenExtras(); break;
            case S_BUG_REPORT: bugReport.draw(); break;
            case S_UPDATES: updates.draw(); break;
            default: break;
        }
    }

    // ---------------- the game's menu pieces ----------------

    /** Night sky: deep indigo to violet, a flickering bolt of light in the middle, drifting sparks. */
    public void background() {
        float W = ui.vw;
        // the whole window: from -top to 540 + top (just 0 to 540 when the window has the launcher's shape)
        float y0 = -ui.top, H = ui.vh;
        long now = platform.uptimeMillis();
        int[] sky = {K_NIGHT, 0x0A0C5A, 0x1A1080, K_VIOLET, 0x3A1CA0, K_VIOLET2, 0x3A1CA0, K_VIOLET, 0x1A1080};
        float bandH = H / sky.length;
        for (int i = 0; i < sky.length; i++) ui.rect(0, y0 + i * bandH, W, bandH + 2, rgb(sky[i]));
        // a column of light down the middle with ragged, flickering edges (like the title screen's)
        float cx = W * 0.5f;
        int seed = (int) (now / 110);
        for (int k = 1; k <= 4; k++) ui.rect(cx - 50 * k, y0, 100 * k, H, rgba(K_LILAC, 12));
        for (float y = y0 - ((y0 % 12) + 12) % 12; y < y0 + H; y += 12) {
            int j = (int) Math.floor(y / 12);
            float wob = (hash(seed, j) % 9) - 4;
            float outer = 46 + hash(seed + 1, j) % 18, mid = 26 + hash(seed + 2, j) % 10, core = 10 + hash(seed + 3, j) % 6;
            ui.rect(cx + wob - outer, y, outer * 2, 12, rgba(K_LILAC, 110));
            ui.rect(cx + wob - mid, y, mid * 2, 12, rgb(0xA898F8));
            ui.rect(cx + wob - core, y, core * 2, 12, rgb(0xF4F0FF));
        }
        // sparks rising
        for (int i = 0; i < 40; i++) {
            float sx = (hash(i, 7) % 1000) / 1000f * W;
            float sp = 20 + hash(i, 3) % 40;
            float sy = y0 + H - ((now / 1000f * sp + hash(i, 11) % 540) % (H + 60));
            ui.rect(sx, sy, 4, 4, rgba(i % 3 == 0 ? K_TEXT_Y : K_PALE, 200));
        }
    }

    private static int hash(int a, int b) {
        int h = a * 73856093 ^ b * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return h & 0x7fffffff;
    }

    /** An azure bar like the game's: navy outline, light top edge, darker lower band; ends cut at 45 degrees. */
    public void bar(float x, float y, float w, float h, float cutL, float cutR) {
        ui.quad(x + cutL - 2, y - 2, x + w + 2, y - 2, x + w - cutR + 2, y + h + 2, x - 2, y + h + 2, rgb(K_NAVY));
        ui.quad(x + cutL, y, x + w, y, x + w - cutR, y + h, x, y + h, rgb(K_AZURE));
        float k = h * 0.62f; // lower band
        ui.quad(x + cutL * (1 - 0.62f), y + k, x + w - cutR * 0.62f, y + k, x + w - cutR, y + h, x, y + h, rgb(K_AZURE_DK));
        ui.quad(x + cutL, y, x + w, y, x + w - cutR * 2f / h, y + 2, x + cutL - cutL * 2f / h, y + 2, rgb(0xA9D6FD));
    }

    /** The header across the top: the game's name on the left, the screen's name on the right. */
    public void header(String name) {
        float was = ui.shifted();
        ui.shift(-ui.top);
        try {
            headerAtTop(name);
        } finally {
            ui.shift(was);
        }
    }

    private void headerAtTop(String name) {
        float W = ui.vw;
        bar(-10, 10, W * 0.62f, 52, 0, 40);
        bar(W * 0.62f - 26, 10, W * 0.38f + 40, 34, 0, 0);
        ui.outlined(F_BOLD, 32, 28, 18, rgb(K_TEXT_Y), "SONIC UNLEASHED", 2, 2, 0x000000);
        if (name != null) {
            float tw = ui.textW(F_BOLD, 16, name, 1);
            ui.outlined(F_BOLD, 16, W - 32 - tw, 18, rgb(0xFFFFFF), name, 1, 2, K_NAVY);
        }
    }

    /** The bottom bar with the phone's two soft keys; returns 1 if the left one was pressed, 2 the right. */
    public int softKeys(String left, String right) {
        if (platform.desktop()) return hints(left, right);
        float was = ui.shifted();
        ui.shift(ui.top);
        try {
            return softKeysAtBottom(left, right);
        } finally {
            ui.shift(was);
        }
    }

    private int softKeysAtBottom(String left, String right) {
        float W = ui.vw;
        bar(-10, 494, W + 20, 36, 0, 0);
        int r = 0;
        if (left != null) {
            float tw = ui.textW(F_BOLD, 16, left, 1);
            int s = ui.widget(0, 482, tw + 70, 58);
            bar(-10, 484, tw + 66, 46, 0, 26);
            ui.outlined(F_BOLD, 16, 20, 498, rgb((s & 1) != 0 ? K_TEXT_Y : 0xFFFFFF), left, 1, 2, K_NAVY);
            if ((s & 2) != 0) r = 1;
        }
        if (right != null) {
            float tw = ui.textW(F_BOLD, 16, right, 1);
            int s = ui.widget(W - tw - 70, 482, tw + 70, 58);
            ui.quad(W - tw - 62, 484, W + 10, 484, W + 10, 530, W - tw - 62 - 26, 530, rgb(K_NAVY));
            ui.quad(W - tw - 60, 486, W + 10, 486, W + 10, 528, W - tw - 60 - 22, 528, rgb(K_AZURE));
            ui.outlined(F_BOLD, 16, W - 20 - tw, 498, rgb((s & 1) != 0 ? K_TEXT_Y : 0xFFFFFF), right, 1, 2, K_NAVY);
            if ((s & 2) != 0) r = 2;
        }
        if (barMiddleWs.length > 0) {
            // the middle room between the two soft keys: the widest of its forms that fits there
            float from = left == null ? 0 : ui.textW(F_BOLD, 16, left, 1) + 56 + 12;
            float to = right == null ? W : W - ui.textW(F_BOLD, 16, right, 1) - 88 - 12;
            int lv = 0;
            while (lv < barMiddleWs.length - 1 && ((W - barMiddleWs[lv]) / 2 < from || (W + barMiddleWs[lv]) / 2 > to)) lv++;
            barMiddleLevel = lv;
            barMiddleX = snap2((W - barMiddleWs[lv]) / 2);
        }
        return r;
    }

    /**
     * The room kept free in the middle of the bottom bar this frame ({@link EditorDrawer}'s tab): the
     * widths of its forms, widest first (none: no room kept), the form that fits, and where
     * {@link #softKeys} / {@link #hints} put it ({@code -1}: not drawn yet).
     */
    private static final float[] NO_MIDDLE = {};
    private float[] barMiddleWs = NO_MIDDLE;
    private int barMiddleLevel;
    private float barMiddleX = -1;

    /** Where the bottom bar's middle room starts this frame (centred when the bar didn't place it). */
    float barMiddleX() {
        return barMiddleX >= 0 ? barMiddleX : snap2((ui.vw - barMiddleWs[barMiddleLevel]) / 2);
    }

    /** Which of the middle room's forms fits the bar this frame (0 the widest). */
    int barMiddleLevel() {
        return barMiddleLevel;
    }

    /** A whole launcher pixel (2 virtual units). */
    static float snap2(float v) {
        return Math.round(v / 2) * 2;
    }

    // ---------------- the desktop's hint bar ----------------

    /** Where the next {@link #footerButton} ends (from the right of the hint bar). */
    private float footerRight;
    /** Where the hint bar's key hints end (from the left), this frame; 0 before {@link #hints}. */
    private float hintsRight;

    /**
     * The desktop's bottom bar instead of the soft keys: key hints on the left ([Enter] SELECT,
     * [Esc] the right soft key's action, [Tab] the left one's; a controller's buttons when one is in
     * use), FULLSCREEN on the right. Every hint can be clicked. Returns 1 for the left action
     * (Tab, Y or a click), 2 for the right one (a click; Esc arrives as BACK).
     */
    public int hints(String left, String right) {
        float was = ui.shifted();
        ui.shift(ui.top);
        try {
            return hintsAtBottom(left, right);
        } finally {
            ui.shift(was);
        }
    }

    private int hintsAtBottom(String left, String right) {
        float W = ui.vw;
        bar(-10, 500, W + 20, 34, 0, 0);
        boolean pad = platform.padInUse();
        int r = 0;
        float x = 22;
        keyHint(x, pad ? "A" : "ENTER", "SELECT", false);
        x += hintWidth(pad ? "A" : "ENTER", "SELECT") + 26;
        if (right != null) {
            if (keyHint(x, pad ? "B" : "ESC", right, true)) r = 2;
            x += hintWidth(pad ? "B" : "ESC", right) + 26;
        }
        if (left != null) {
            if (keyHint(x, pad ? "Y" : "TAB", left, true) || ui.alt) {
                ui.alt = false;
                r = 1;
            }
            x += hintWidth(pad ? "Y" : "TAB", left) + 26;
        }
        hintsRight = x - 26;
        if (barMiddleWs.length > 0) {
            // the middle room (the EDITOR tab): centred, or just after the key hints, in the widest of its
            // forms that fits the bar; FULLSCREEN then shortens (or goes) so it stays clear of it, as it
            // does of the hints
            int lv = 0;
            while (lv < barMiddleWs.length - 1
                    && snap2(Math.max((W - barMiddleWs[lv]) / 2, hintsRight + 16)) + barMiddleWs[lv] > W - 16) lv++;
            barMiddleLevel = lv;
            barMiddleX = snap2(Math.max((W - barMiddleWs[lv]) / 2, hintsRight + 16));
            hintsRight = barMiddleX + barMiddleWs[lv];
        }
        if (!pad) {
            // a window narrower than 16:9 has less bar: FULLSCREEN, then FULL, then the key alone, so it
            // never covers the key hints ([Tab] NEXT TAB on the EXTRAS tabs); with no room at all F11 still works
            for (String label : new String[] {"FULLSCREEN", "FULL", ""}) {
                float w = hintWidth("F11", label);
                if (footerRight - w < hintsRight + 16) continue;
                if (keyHint(footerRight - w, "F11", label, true)) platform.toggleFullscreen();
                footerRight -= w + 26;
                break;
            }
        }
        return r;
    }

    private float hintWidth(String key, String label) {
        return ui.textW(F_BOLD, 16, key, 1) + 16 + 10 + ui.textW(F_BOLD, 16, label, 1);
    }

    /** A key cap ([ESC]) and its action; true if clicked (when {@code clickable}). */
    private boolean keyHint(float x, String key, String label, boolean clickable) {
        float kw = ui.textW(F_BOLD, 16, key, 1) + 16, w = hintWidth(key, label);
        int s = clickable ? ui.widget(x - 4, 502, w + 8, 30) : 0;
        ui.rect(x - 2, 505, kw + 4, 24, rgb(K_NAVY));
        ui.rect(x, 507, kw, 20, rgb(K_PALE));
        ui.rect(x, 523, kw, 4, rgb(0x8FC8E8));
        ui.text(F_BOLD, 16, x + 8, 509, rgb(K_INK), key, 1);
        ui.outlined(F_BOLD, 16, x + kw + 10, 509, rgb((s & 1) != 0 ? K_TEXT_Y : 0xFFFFFF), label, 1, 2, K_NAVY);
        return (s & 2) != 0;
    }

    /** True if a {@link #footerButton} with this label, drawn next, leaves the hint bar's key hints clear. */
    public boolean footerFits(String label) {
        return footerRight - (ui.textW(F_BOLD, 16, label, 1) + 32) >= hintsRight + 16;
    }

    /** A small button at the right end of the desktop's hint bar (right to left). */
    public boolean footerButton(String label) {
        float w = ui.textW(F_BOLD, 16, label, 1) + 32;
        footerRight -= w;
        float was = ui.shifted();
        ui.shift(ui.top); // on the bottom bar
        boolean r;
        try {
            r = button(footerRight, 503, w, 28, label);
        } finally {
            ui.shift(was);
        }
        footerRight -= 16;
        return r;
    }

    /** A pale cyan panel between two azure strips, like the game's "DO YOU WANT SOUND?" box. */
    public void panel(float x, float y, float w, float h) {
        ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        ui.rect(x, y, w, h, rgb(K_PALE));
        bar(x, y, w, 18, 0, 0);
        ui.quad(x, y + 18, x + w * 0.18f, y + 18, x + w * 0.18f - 12, y + 30, x, y + 30, rgb(K_AZURE));
        ui.rect(x, y + 30, w * 0.18f - 12, 2, rgb(K_NAVY));
        bar(x, y + h - 18, w, 18, 0, 0);
        ui.quad(x + w * 0.82f + 12, y + h - 30, x + w, y + h - 30, x + w, y + h - 18, x + w * 0.82f, y + h - 18, rgb(K_AZURE));
        ui.rect(x + w * 0.82f + 12, y + h - 32, w * 0.18f - 12, 2, rgb(K_NAVY));
    }

    public void heading(float x, float y, String s) {
        ui.outlined(F_BOLD, 16, x, y, rgb(K_TEXT_Y), s, 0.5f, 2, 0x000000);
    }

    public void headingC(float cx, float y, String s) {
        heading(cx - ui.textW(F_BOLD, 16, s, 0.5f) / 2, y, s);
    }

    public boolean button(float x, float y, float w, float h, String label) {
        return button(x, y, w, h, label, true, false);
    }

    /** A menu button like the game's; the selected one gets the game's thick navy-and-yellow frame. */
    public boolean button(float x, float y, float w, float h, String label, boolean enabled, boolean big) {
        return button(x, y, w, h, label, enabled, big, false);
    }

    /** As above; {@code lit}: the yellow frame shows even when it isn't selected (a dialog's default action). */
    boolean button(float x, float y, float w, float h, String label, boolean enabled, boolean big, boolean lit) {
        int s = enabled ? ui.widget(x, y, w, h) : 0;
        boolean sel = (s & 1) != 0 || lit;
        if (sel) {
            ui.rect(x - 8, y - 8, w + 16, h + 16, rgb(K_YELLOW));
            ui.rect(x - 4, y - 4, w + 8, h + 8, rgb(K_NAVY));
        } else {
            ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        }
        int fill = enabled ? K_AZURE : 0x5C7FA8;
        ui.rect(x, y, w, h, rgb(enabled ? K_BEVEL : 0x8FA6C4));
        ui.rect(x + 4, y + 4, w - 8, h - 8, rgb(fill));
        ui.rect(x + 4, y + h - 10, w - 8, 6, rgb(enabled ? K_AZURE_DK : 0x4C6A90));
        float fs = big ? 32 : 16;
        float tw = ui.textW(F_BOLD, fs, label, 1);
        ui.outlined(F_BOLD, fs, x + (w - tw) / 2, y + (h - fs * 1.1f) / 2, rgb(enabled ? 0xFFFFFF : 0xC8D4E4), label, 1, 2, K_NAVY);
        return (s & 2) != 0;
    }

    // ---------------- community: the Discord server (Links.DISCORD) ----------------

    /** Blurple, the icon's colour (and a darker shade for its shadow). */
    static final int K_BLURPLE = 0x5865F2, K_BLURPLE_DK = 0x3A44B8;
    public static final String DISCORD = "DISCORD";
    /** The community button's widget index this frame, or -1 (the tests). */
    int communityWidget = -1;

    /**
     * Our own pixel icon for the community button (not Discord's logo; the same as the website's): a
     * "typing" chat bubble with three white dots in a row and a tail at the bottom left, 13 x 11 launcher
     * pixels (26 x 22 units), its top left at (x, y). O outline, F bubble, D its shadow, W the dots.
     */
    static final String[] COMMUNITY_ICON = {
        ".OOOOOOOOOOO.",
        "OFFFFFFFFFFFO",
        "OFFFFFFFFFFFO",
        "OFFFFFFFFFFFO",
        "OFFWWFWWFWWFO",
        "OFFWWFWWFWWFO",
        "OFFFFFFFFFFFO",
        "ODDDDDDDDDDDO",
        ".OFFOOOOOOOO.",
        ".OFO.........",
        ".OO..........",
    };

    public void communityIcon(float x, float y) {
        x = snap2(x);
        y = snap2(y);
        for (int r = 0; r < COMMUNITY_ICON.length; r++) {
            String row = COMMUNITY_ICON[r];
            for (int c = 0; c < row.length(); c++) {
                char k = row.charAt(c);
                int hex = k == 'O' ? K_NAVY : k == 'F' ? K_BLURPLE : k == 'D' ? K_BLURPLE_DK : k == 'W' ? 0xFFFFFF : -1;
                if (hex >= 0) ui.rect(x + c * 2, y + r * 2, 2, 2, rgb(hex));
            }
        }
    }

    /** The width of {@link #communityButton}. */
    public float communityButtonW() {
        return snap2(14 + 26 + 10 + ui.textW(F_BOLD, 16, DISCORD, 1) + 14);
    }

    /**
     * A small button with our chat icon and DISCORD: pressing it asks before leaving for the browser
     * ({@link #askDiscord}). {@code h} at least 30.
     */
    public void communityButton(float x, float y, float h) {
        float w = communityButtonW();
        x = snap2(x);
        y = snap2(y);
        if (!ui.inert) communityWidget = ui.widgetCount();
        int s = ui.widget(x, y, w, h);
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
        communityIcon(x + 14, y + (h - 22) / 2);
        ui.outlined(F_BOLD, 16, x + 14 + 26 + 10, y + (h - 16 * 1.1f) / 2, rgb(sel ? K_TEXT_Y : 0xFFFFFF), DISCORD, 1, 2, K_NAVY);
        if ((s & 2) != 0) askDiscord();
    }

    /**
     * Asks before leaving the launcher for the browser; YES opens {@link Links#DISCORD} (the platform's
     * browser), and with no browser shows the address instead (and copies it, where it can).
     */
    public void askDiscord() {
        confirm("OPEN DISCORD IN YOUR BROWSER?",
                "The project's community server: ask for help, report bugs, see what's coming. It opens " + Links.DISCORD_SHOWN + " in your browser.",
                "YES", "NO", new Runnable() {
                    @Override
                    public void run() {
                        if (!platform.openUrl(Links.DISCORD)) {
                            // the pixel font has capitals only and the invite's letters are case-sensitive: copy it too
                            boolean copied = platform.copyText(Links.DISCORD);
                            error("NO BROWSER FOUND", (copied ? "The address is copied: paste it" : "Open this address")
                                    + " in a browser on any device: " + Links.DISCORD_SHOWN);
                        }
                    }
                });
    }

    public void menuArrows(float cx, float top, float bottom) {
        ui.quad(cx, top - 18, cx + 16, top - 2, cx + 16, top - 2, cx - 16, top - 2, rgb(K_AZURE));
        ui.quad(cx - 16, bottom + 2, cx + 16, bottom + 2, cx, bottom + 18, cx, bottom + 18, rgb(K_AZURE));
    }

    /** A settings row: an azure bar with the setting's name and its value; pressing changes it. */
    public boolean choice(float x, float y, float w, String label, String value) {
        int s = ui.row(x, y, w, 40);
        boolean sel = (s & 1) != 0;
        if (sel) ui.rect(x - 6, y - 6, w + 12, 52, rgb(K_YELLOW));
        ui.rect(x - 2, y - 2, w + 4, 44, rgb(K_NAVY));
        ui.rect(x, y, w, 40, rgb(K_AZURE));
        ui.rect(x, y + 28, w, 12, rgb(K_AZURE_DK));
        // a value that would touch the label (a narrow column) takes the arrow's place
        float lw = ui.textW(F_BOLD, 16, label, 1), vw = ui.textW(F_BOLD, 16, value, 1);
        boolean tight = 16 + lw + 12 + vw + 44 > w;
        ui.outlined(F_BOLD, 16, x + 16, y + 10, rgb(0xFFFFFF), label, 1, 2, K_NAVY);
        ui.outlined(F_BOLD, 16, x + w - (tight ? 16 : 44) - vw, y + 10, rgb(K_TEXT_Y), value, 1, 2, K_NAVY);
        if (!tight) ui.quad(x + w - 30, y + 10, x + w - 14, y + 20, x + w - 14, y + 20, x + w - 30, y + 30, rgb(sel ? K_TEXT_Y : 0xFFFFFF));
        return (s & 2) != 0;
    }

    /** The VERSION and HUD rows: greyed out (value "NO JAR") without the 240x320 jar; pressing one then opens the picker. */
    public boolean artChoice(float x, float y, float w, String label, boolean enabled, boolean mobile) {
        return jarChoice(x, y, w, label, enabled, mobile ? "MOBILE" : "CLASSIC");
    }

    /** A row that needs the 240x320 jar: a normal row showing {@code value}, or greyed out ("NO JAR") without the jar. */
    public boolean jarChoice(float x, float y, float w, String label, boolean enabled, String value) {
        if (enabled) return choice(x, y, w, label, value);
        return greyedChoice(x, y, w, label, "NO JAR");
    }

    /**
     * A row that can't be changed now: greyed out, showing {@code shown} (why) in place of its value.
     * It can still be selected and pressed (the caller then says what it needs).
     */
    private boolean greyedChoice(float x, float y, float w, String label, String shown) {
        int s = ui.widget(x, y, w, 40);
        boolean sel = (s & 1) != 0;
        if (sel) ui.rect(x - 6, y - 6, w + 12, 52, rgb(K_YELLOW));
        ui.rect(x - 2, y - 2, w + 4, 44, rgb(K_NAVY));
        ui.rect(x, y, w, 40, rgb(0x8FA6C4));
        ui.rect(x, y + 28, w, 12, rgb(0x5C7FA8));
        ui.outlined(F_BOLD, 16, x + 16, y + 10, rgb(0xC8D4E4), label, 1, 2, K_NAVY);
        // as in choice(): in a narrow column the value moves into the arrow's room; where even the
        // reason would touch the label (CHUN-NAN 3's "NO JAR" in OPTIONS' third column) it just says OFF
        float lw = ui.textW(F_BOLD, 16, label, 1), vw = ui.textW(F_BOLD, 16, shown, 1);
        if (16 + lw + 12 + vw + 16 > w) {
            shown = "OFF";
            vw = ui.textW(F_BOLD, 16, shown, 1);
        }
        boolean tight = 16 + lw + 12 + vw + 44 > w;
        ui.outlined(F_BOLD, 16, x + w - (tight ? 16 : 44) - vw, y + 10, rgb(0xC8D4E4), shown, 1, 2, K_NAVY);
        return (s & 2) != 0;
    }

    public float body(float x, float y, float w, String s) {
        return ui.textWrap(F_REG, 16, x, y, w, 22, rgb(K_INK), s, 0);
    }

    float right() {
        return ui.vw - 36;
    }

    /** A link-style text button (underlined); returns its state like {@link Ui#widget}. */
    private int link(float x, float y, String label) {
        float lw = ui.textW(F_BOLD, 16, label, 1);
        int s = ui.widget(x, y, lw, 26);
        int col = (s & 1) != 0 ? 0xE83070 : K_AZURE_DK2;
        ui.text(F_BOLD, 16, x, y + 2, rgb(col), label, 1);
        ui.rect(x, y + 22, lw, 2, rgb(col));
        return s;
    }

    // ---------------- screens ----------------

    private void screenDisclosure() {
        background();
        header("AI DISCLOSURE");
        float w = Math.min(840, ui.vw - 60), x = (ui.vw - w) / 2;
        panel(x, 82, w, 390);
        headingC(ui.vw / 2, 124, Texts.AI_TITLE);
        String[] paragraphs = {Texts.aiDevelopment(platform.name()), Texts.AI_SHOWCASE, Texts.AI_YOUR_COPY};
        float bodyW = w - 64, size = 18, lineH = 24, gap = 12;
        float needed = disclosureHeight(paragraphs, bodyW, size, lineH, gap);
        while (needed > 238 && size > 10) {
            size--;
            lineH = size + 6;
            needed = disclosureHeight(paragraphs, bodyW, size, lineH, gap);
        }
        float ty = 158 + Math.max(0, (238 - needed) / 2);
        for (String text : paragraphs) {
            ty += ui.textWrap(F_REG, size, x + 32, ty, bodyW, lineH, rgb(K_INK), text, 0) + gap;
        }
        if (ui.focus < 0) ui.focus = 0;
        float bw = Math.min(280, w - 40);
        boolean reviewing = disclosureFromCredits;
        String label = reviewing ? "BACK TO CREDITS" : "CONTINUE";
        if (button((ui.vw - bw) / 2, 406, bw, 46, label) && !ui.back) {
            if (reviewing) leaveDisclosure();
            else if (prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true)) screen = initialMenu();
            else toast("COULDN'T SAVE PREFERENCE");
        }
        if (softKeys(null, reviewing ? null : "EXIT") == 2) leaveDisclosure();
    }

    private float disclosureHeight(String[] paragraphs, float width, float size, float lineH, float gap) {
        float height = -gap;
        for (String text : paragraphs) height += ui.textLines(F_REG, size, width, text, 0) * lineH + gap;
        return height;
    }

    private void leaveDisclosure() {
        if (disclosureFromCredits) {
            disclosureFromCredits = false;
            screen = S_CREDITS;
        } else {
            requestQuit();
        }
    }

    void screenSetup() {
        background();
        header("SET UP");
        float w = Math.min(760, ui.vw - 80), x = (ui.vw - w) / 2, y = 82;
        panel(x, y, w, 390);
        headingC(ui.vw / 2, y + 44, "CHOOSE YOUR GAME FILE");
        float ty = y + 76;
        ty += body(x + 40, ty, w - 80,
                "The game runs from the verified decompilation of Sonic Unleashed for Java phones. Its "
                        + "graphics, music and levels come from your own copy of the game: version 1.2.9, "
                        + "English, 176x220 (.jar). It's unpacked once, in a few seconds; about 2 MB.");
        float bw = 320, bx = ui.vw / 2 - bw / 2;
        if (button(bx, ty + 10, bw, 48, fileName == null ? "CHOOSE FILE" : "CHOOSE ANOTHER")) platform.chooseGameFile();
        float cy = ty + 78;
        if (check != null) {
            ui.rect(x + 40, cy, w - 80, 2, rgb(K_AZURE));
            ui.icon(check.ok ? IC_CHECK : IC_CLOSE, x + 58, cy + 22, 20, rgb(check.ok ? K_GREEN : K_RED));
            ui.clip(x + 80, cy, w - 120, 30);
            ui.text(F_BOLD, 16, x + 80, cy + 10, rgb(K_INK), fileName == null ? "" : fileName, 1);
            ui.noclip();
            ui.textWrap(F_REG, 16, x + 80, cy + 34, w - 120, 22, rgb(check.ok ? 0x107040 : 0xA01818), check.message, 0);
        }
        boolean can = check != null && check.ok;
        int sk = softKeys(can ? "INSTALL" : null, "EXIT");
        float iy = Math.min(cy + 80, y + 390 - 30 - 60);
        if (can && button(ui.vw / 2 - 130, iy, 260, 52, "INSTALL", true, true) || sk == 1) startInstall();
        if (sk == 2) requestQuit();
        if (platform.desktop()) {
            // the desktop's hint bar: the two shortcuts at its right end, each only where it leaves the key
            // hints clear ([Tab] INSTALL once a file is chosen); REPORT BUG that doesn't fit goes on the
            // page, beside INSTALL (or under CHOOSE FILE), as on a touch screen
            if (footerFits("UPDATES") && footerButton("UPDATES")) updates.open();
            if (footerFits("REPORT BUG")) {
                if (footerButton("REPORT BUG")) bugReport.enter(S_SETUP);
            } else {
                float rw = ui.textW(F_BOLD, 16, "REPORT BUG", 1) + 32;
                float rx = can ? ui.vw / 2 - 130 - 16 - rw : ui.vw / 2 - rw / 2, ry = can ? iy + 12 : iy;
                if (rx >= x + 16 && button(rx, ry, rw, 28, "REPORT BUG")) bugReport.enter(S_SETUP);
            }
            return;
        }
        if (button(ui.vw / 2 - 100, 486, 200, 40, "REPORT BUG")) bugReport.enter(S_SETUP);
        // Leave the center available for the independent REPORT BUG shortcut.
        if (updateShortcut(can ? "INSTALL" : null, "EXIT", ui.vw / 2 + 110)) updates.open();
    }

    void startInstall() {
        jobStep = 0;
        jobFrac = 0;
        jobDone = 0;
        jobCancel = false;
        jobError = "";
        jobStatus = "";
        screen = S_WORK;
        final GameFile.Check c = check;
        final java.io.File dir = platform.gameDir();
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                java.io.File parent = dir.getParentFile();
                if (parent != null && !parent.isDirectory()) parent.mkdirs();
                String err = GameFile.install(c, dir, new GameFile.Progress() {
                    @Override
                    public void update(int step, double frac, String status) {
                        jobStep = step;
                        jobFrac = frac;
                        jobStatus = status;
                    }

                    @Override
                    public boolean cancelled() {
                        return jobCancel;
                    }
                });
                if (err == null) jobDone = 1;
                else if (jobCancel) jobDone = -2;
                else {
                    jobError = err;
                    jobDone = -1;
                }
            }
        }, "install");
        t.setDaemon(true);
        t.start();
    }

    void screenWork() {
        background();
        header("LOADING");
        int done = jobDone, step = jobStep;
        double frac = jobFrac;
        float w = Math.min(760, ui.vw - 80), x = (ui.vw - w) / 2, y = 82;
        panel(x, y, w, 390);
        headingC(ui.vw / 2, y + 44, done == -1 ? "SOMETHING WENT WRONG" : "UNPACKING THE GAME...");
        float bx = x + 60, bw = w - 120, by = y + 84;
        ui.rect(bx - 4, by - 4, bw + 8, 28, rgb(K_NAVY));
        ui.rect(bx, by, bw, 20, rgb(0x2A1C6A));
        if (frac > 0) ui.rect(bx, by, (float) (bw * frac), 20, rgb(done == -1 ? K_RED : K_PINK));
        String pct = (int) (frac * 100 + 0.5) + "%";
        ui.text(F_BOLD, 16, bx + bw - ui.textW(F_BOLD, 16, pct, 1), by + 30, rgb(K_INK), pct, 1);
        for (int i = 0; i < GameFile.STEPS.length; i++) {
            float ry = by + 64 + i * 34;
            boolean isDone = i < step || done == 1;
            boolean isCur = i == step && !isDone;
            int col = isDone ? 0x107040 : isCur ? K_INK : 0x6A84B0;
            if (isDone) ui.icon(IC_CHECK, bx + 10, ry + 9, 18, rgb(K_GREEN));
            else if (isCur && done == -1) ui.icon(IC_CLOSE, bx + 10, ry + 9, 16, rgb(K_RED));
            else if (isCur) {
                float a = platform.uptimeMillis() / 160f;
                for (int k = 0; k < 8; k++) {
                    float aa = a + k * 0.785f;
                    ui.rect(bx + 10 + 8 * (float) Math.cos(aa) - 2, ry + 9 + 8 * (float) Math.sin(aa) - 2, 4, 4,
                            rgba(K_AZURE, 60 + k * 24));
                }
            }
            ui.text(isCur ? F_BOLD : F_REG, 16, bx + 34, ry, rgb(col), GameFile.STEPS[i].toUpperCase(java.util.Locale.ROOT), 1);
        }
        if (done == -1) {
            ui.textWrap(F_REG, 16, bx, by + 210, bw, 22, rgb(0xA01818), jobError, 1);
            if (softKeys(null, "BACK") == 2) screen = S_SETUP;
            return;
        }
        if (done == -2) {
            screen = initialMenu();
            toast("CANCELLED");
            return;
        }
        if (done == 1) {
            screen = S_HOME;
            check = null;
            fileName = null;
            toast("READY. HAVE FUN!");
            platform.musicChanged();
            return;
        }
        if (softKeys(null, jobCancel ? null : "CANCEL") == 2) jobCancel = true;
    }

    void screenHome() {
        background();
        header("MAIN MENU");
        float bw = 360, bh = 42, gap = 11, x = right() - bw - 20, y = 92;
        menuArrows(x + bw / 2, y - 10, y + 6 * (bh + gap) - gap + 10);
        if (button(x, y, bw, bh, "PLAY", true, true)) startGame();
        if (button(x, y + (bh + gap), bw, bh, "OPTIONS")) screen = S_OPTIONS;
        if (button(x, y + 2 * (bh + gap), bw, bh, "EXTRAS")) screen = S_EXTRAS;
        if (button(x, y + 3 * (bh + gap), bw, bh, "CONTROLS")) screen = S_CONTROLS;
        if (button(x, y + 4 * (bh + gap), bw, bh, "CREDITS")) screen = S_CREDITS;
        if (button(x, y + 5 * (bh + gap), bw, bh, "REPORT BUG")) bugReport.enter(S_HOME);
        float pw = Math.min(520, x - 80);
        // DISCORD (Links.DISCORD): at the panel's top right, beside READY TO PLAY; with no room for the panel, on its own there
        float cw = communityButtonW();
        if (pw > 300) homePanel(36, 88, pw, 384, cw);
        else if (x - 36 - 24 >= cw) communityButton(36, 100, 32);
        int sk = softKeys("SELECT", "EXIT");
        if (sk == 1) startGame();
        if (sk == 2) requestQuit();
        if (pw > 300) {
            boolean hasHd = platform.hasHdJar();
            if ((link(60, 398, hasHd ? "FORGET MY 240x320 JAR" : "ADD MY 240x320 JAR (MOBILE)") & 2) != 0) {
                if (hasHd) modal = M_FORGET_ART;
                else platform.chooseHdJar();
            }
            if ((link(60, 424, "FORGET MY GAME DATA") & 2) != 0) modal = M_FORGET;
        }
    }

    /** The main menu's picture in a box of whole launcher pixels (even units), for a platform's own main menu. */
    public void homeScene(float x, float y, float w, float h) {
        ui.clip(x, y, w, h);
        homePicture.draw(x, y, w, h);
        ui.noclip();
    }

    /** PLAY, with its own menu sound. */
    public void startGame() {
        ui.sound(Ui.SND_PLAY);
        platform.play();
    }

    /**
     * The main menu's panel: READY TO PLAY and DISCORD, a picture (the port's own coast, {@link HomePicture}), what the game starts with, and whose game it is.
     */
    private void homePanel(float px, float py, float pw, float ph, float cw) {
        panel(px, py, pw, ph);
        float x = px + 24, w = pw - 48;
        heading(x, py + 40, "READY TO PLAY");
        boolean beside = x + ui.textW(F_BOLD, 16, "READY TO PLAY", 0.5f) + 16 <= px + pw - 20 - cw;
        if (beside) communityButton(px + pw - 20 - cw, py + 24, 32);
        float y = snap2(py + 64), h = 154, bx = snap2(px + 16), bw = snap2(pw - 32);
        ui.rect(bx - 2, y - 2, bw + 4, h + 4, rgb(K_NAVY));
        homeScene(bx, y, bw, h);
        y += h + 10;
        // what PLAY starts with: two by two
        boolean wide = prefs.getInt(PrefKeys.DISPLAY, PrefKeys.WIDTH, PrefKeys.DEFAULT_WIDTH) > PrefKeys.DEFAULT_WIDTH;
        String[][] setup = {
            {"VERSION", PrefKeys.mobileArt(prefs, platform.hasHdJar()) ? "MOBILE" : "CLASSIC"},
            {"WIDESCREEN", wide ? "ON" : "OFF"},
            {"GAMEPLAY", PrefKeys.advance(prefs) ? "ADVANCE" : "CLASSIC"},
            {"PORT", platform.version()},
        };
        float col = w / 2;
        for (int i = 0; i < setup.length; i += 2) {
            col = Math.max(col, ui.textW(F_REG, 16, setup[i][0], 0) + ui.textW(F_BOLD, 16, setup[i][1], 0) + 20);
        }
        for (int i = 0; i < setup.length; i++) {
            float sx = x + (i % 2) * col, sy = y + (i / 2) * 20;
            ui.text(F_REG, 16, sx, sy, rgb(K_INK), setup[i][0], 0);
            ui.text(F_BOLD, 16, sx + ui.textW(F_REG, 16, setup[i][0], 0) + 8, sy, rgb(K_AZURE_DK2), setup[i][1], 0);
        }
        ui.textWrap(F_REG, 16, x, y + 46, w, 18, rgb(K_INK), "Game by Gameloft. Sonic (c) SEGA. Port made with the help of AI.", 0);
    }

    /** OPTIONS (the PC draws its own settings screen through {@link Platform#screens}). */
    void screenOptions() {
        screenOptionsTouch();
    }

    // ---------------- category tabs (OPTIONS and EXTRAS) ----------------

    /** Where a screen with tabs puts them and its panel (virtual units; the panel ends where OPTIONS' always did). */
    static final float TAB_Y = 72, TAB_H = 40, TAB_PANEL_Y = 120, TAB_PANEL_H = 366;
    /** The first row of a tab's page, and the rows' pitch (40 high, 6 apart: room for the yellow frame). */
    static final float PAGE_TOP = TAB_PANEL_Y + 40, PAGE_ROW = 46;

    /**
     * A row of category tabs across the top of a panel ({@code x}, {@code w}: the panel's), the open one
     * pressed in and joined to the panel. A tap or OK opens a tab; with keys or a controller the tab
     * the selection moves to opens at once (left / right along the row), and L1 / R1 (Page Up / Page
     * Down) open the previous / next one from anywhere on the screen. Coming up from the page the
     * selection lands on the open tab. Must be the screen's first widgets. Returns the tab to show now.
     */
    public int tabs(float x, float w, String[] names, int open) {
        int n = names.length, base = ui.widgetCount();
        if (ui.inert) {
            // behind a dialog: the dialog has the selection (its NO is widget 0, not the first tab)
        } else if (ui.prevTab || ui.nextTab) {
            open = (open + (ui.nextTab ? 1 : n - 1)) % n;
            ui.prevTab = ui.nextTab = false;
            ui.focus = base + open;
        } else if (ui.keyFocus() && ui.focus >= base && ui.focus < base + n) {
            if (ui.movedFrom >= base + n) ui.focus = base + open; // up from the page: the open tab
            else open = ui.focus - base; // along the row: that tab opens
        } else if (ui.keyFocus() && ui.movedFrom >= base && ui.movedFrom < base + n && ui.focus >= base + n) {
            // down from a tab: the page's first row (the nearest widget to the last tab can be the bottom
            // bar's BACK on a 16:9 or narrower screen, which left the VERSION rows out of reach)
            ui.focus = base + n;
        }
        // equal widths when the names fit (as they always were); else each as wide as its name needs,
        // in bold, then in the regular lettering; a row that still doesn't fit (many tabs on a narrow
        // screen, 4:3) becomes two shorter rows in the same room (TWO_ROW_Y), the pages unchanged
        float gap = 10;
        float[] ws = new float[n];
        int font = F_BOLD;
        float spacing = 1;
        float equal = (w - gap * (n - 1)) / n;
        boolean fitsEqual = true, oneRow = true;
        for (String s : names) fitsEqual &= ui.textW(F_BOLD, 16, s, 0) + 16 <= equal;
        if (fitsEqual) {
            for (int i = 0; i < n; i++) ws[i] = equal;
        } else {
            float[][] tries = {{F_BOLD, 0, 20, 10}, {F_REG, 0, 16, 6}, {F_REG, 0, 12, 4}};
            oneRow = false;
            for (float[] t : tries) {
                font = (int) t[0];
                spacing = t[1];
                gap = t[3];
                float need = gap * (n - 1);
                for (int i = 0; i < n; i++) need += ws[i] = ui.textW(font, 16, names[i], spacing) + t[2];
                if (need <= w) {
                    for (int i = 0; i < n; i++) ws[i] += (w - need) / n;
                    oneRow = true;
                    break;
                }
            }
        }
        int shown = open;
        if (!oneRow) {
            int first = (n + 1) / 2;
            for (int i = 0; i < n; i++) {
                int row = i < first ? 0 : 1, k = row == 0 ? first : n - first, at = row == 0 ? i : i - first;
                float tw = (w - 8 * (k - 1)) / k;
                int f = F_BOLD;
                for (int j = row == 0 ? 0 : first; j < (row == 0 ? first : n); j++) {
                    if (ui.textW(F_BOLD, 16, names[j], 0) + 12 > tw) f = F_REG;
                }
                if ((tab(x + at * (tw + 8), TWO_ROW_Y[row], tw, TWO_ROW_H, names[i], i == open, -1, f) & 2) != 0) shown = i;
            }
            return shown;
        }
        float tx = x;
        for (int i = 0; i < n; i++) {
            if ((tab(tx, TAB_Y, ws[i], TAB_H, names[i], i == open, TAB_PANEL_Y, fitsEqual ? -1 : font) & 2) != 0) shown = i;
            tx += ws[i] + gap;
        }
        return shown;
    }

    /** Two rows of tabs: their tops and height (between the header and the panel, like one row). */
    static final float[] TWO_ROW_Y = {66, 94};
    static final float TWO_ROW_H = 24;

    /**
     * One tab: a menu button; the open one is drawn pressed in (dark, yellow lettering) and joined to
     * the panel below, as the PC's SETTINGS tabs are to theirs. The yellow frame stays the selection only.
     * {@code font}: the lettering a crowded row uses, or -1 for the usual bold.
     */
    private int tab(float x, float y, float w, float h, String label, boolean open, float panelY, int font) {
        int s = ui.widget(x, y, w, h);
        boolean sel = (s & 1) != 0;
        float fr = panelY < 0 ? 4 : 8; // the yellow frame: thinner between two rows
        if (sel) {
            ui.rect(x - fr, y - fr, w + 2 * fr, h + 2 * fr, rgb(K_YELLOW));
            ui.rect(x - fr / 2, y - fr / 2, w + fr, h + fr, rgb(K_NAVY));
        } else {
            ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        }
        int f = font < 0 ? F_BOLD : font;
        float spacing = font < 0 && ui.textW(F_BOLD, 16, label, 1) + 16 <= w ? 1 : 0;
        float tw = ui.textW(f, 16, label, spacing);
        if (panelY < 0) {
            // a tab of two rows: pressed in when open, not joined to the panel
            float ty = y + (h - 10) / 2 - 5.7f;
            ui.rect(x, y, w, h, rgb(open ? K_NAVY : K_BEVEL));
            ui.rect(x + 3, y + 3, w - 6, h - 6, rgb(open ? K_AZURE_DK2 : K_AZURE));
            if (!open) ui.rect(x + 3, y + h - 7, w - 6, 4, rgb(K_AZURE_DK));
            ui.outlined(f, 16, x + (w - tw) / 2, ty, rgb(open ? K_TEXT_Y : 0xFFFFFF), label, spacing, 2, K_NAVY);
        } else if (open) {
            // pressed in, and reaching down into the panel's top bar (the panel is drawn after it)
            float bottom = panelY + 2;
            ui.rect(x - 2, y + h, w + 4, bottom - y - h, rgb(K_NAVY));
            ui.rect(x, y, w, bottom - y, rgb(K_NAVY));
            ui.rect(x + 4, y + 4, w - 8, bottom - y - 4, rgb(K_AZURE_DK2));
            ui.outlined(f, 16, x + (w - tw) / 2, y + (h - 16 * 1.1f) / 2 + 2, rgb(K_TEXT_Y), label, spacing, 2, K_NAVY);
        } else {
            ui.rect(x, y, w, h, rgb(K_BEVEL));
            ui.rect(x + 4, y + 4, w - 8, h - 8, rgb(K_AZURE));
            ui.rect(x + 4, y + h - 10, w - 8, 6, rgb(K_AZURE_DK));
            ui.outlined(f, 16, x + (w - tw) / 2, y + (h - 16 * 1.1f) / 2, rgb(0xFFFFFF), label, spacing, 2, K_NAVY);
        }
        return s;
    }

    /** The panel width of a screen with tabs (as OPTIONS' and EXTRAS' always were). */
    private float tabPanelW() {
        return Math.min(820, ui.vw - 40);
    }

    // ---------------- OPTIONS on a touch screen (Android) ----------------

    /**
     * OPTIONS on a touch screen (Android): the categories DISPLAY, SOUND, CONTROLS (touch), GAME and
     * VERSION as tabs, each one page of full-width rows (the same settings and keys as when they
     * shared one crowded panel).
     */
    private void screenOptionsTouch() {
        binds.beginScreen();
        background();
        header("OPTIONS");
        float w = tabPanelW(), x = (ui.vw - w) / 2;
        int was = optionsTab;
        optionsTab = tabs(x, w, OPTIONS_TABS, optionsTab);
        if (optionsTab != was) binds.cancel();
        panel(x, TAB_PANEL_Y, w, TAB_PANEL_H);
        float rx = x + 30, rw = w - 60;
        BindTabs.PadBinds pad = platform.padBinds();
        switch (optionsTab) {
            case OT_DISPLAY: optionsDisplay(rx, PAGE_TOP, rw); break;
            case OT_SOUND: soundRows(rx, PAGE_TOP, rw, PAGE_ROW); break;
            case OT_CONTROLS: optionsControls(rx, PAGE_TOP, rw); break;
            case OT_CONTROLLER:
                applyButtonStyle();
                if (pad != null) binds.controllerPage(x + 20, TAB_PANEL_Y + 30, w - 40, TAB_PANEL_H - 48, pad);
                else body(rx, PAGE_TOP, rw, "Controllers aren't read on this " + platform.device() + ".");
                break;
            case OT_TOUCH: optionsTouch(x + 20, TAB_PANEL_Y + 30, w - 40, TAB_PANEL_H - 48); break;
            case OT_GAME: optionsGame(rx, PAGE_TOP, rw); break;
            case OT_MENUS: menuRows(rx, PAGE_TOP, rw, PAGE_ROW); break;
            default: optionsVersion(rx, PAGE_TOP, rw); break;
        }
        if (softKeys(null, binds.capturing() ? "CANCEL" : "BACK") == 2 && !binds.back()) screen = S_HOME;
        if (!binds.capturing() && updateShortcut(null, null, 0)) updates.open(); // in the middle of the bar
    }

    private void optionsDisplay(float x, float y, float w) {
        String D = PrefKeys.DISPLAY;
        scalingChoice(x, y, w);
        y += PAGE_ROW;
        pixelsChoice(x, y, w);
        y += PAGE_ROW;
        boolean wide = prefs.getInt(D, PrefKeys.WIDTH, PrefKeys.DEFAULT_WIDTH) > PrefKeys.DEFAULT_WIDTH;
        if (choice(x, y, w, "WIDESCREEN", wide ? "ON" : "OFF")) {
            prefs.putInt(D, PrefKeys.WIDTH, wide ? PrefKeys.DEFAULT_WIDTH : platform.widescreenWidth());
            toast(wide ? PrefKeys.WIDESCREEN_OFF_TOAST : PrefKeys.WIDESCREEN_ON_TOAST);
        }
        y += PAGE_ROW;
        int fps = prefs.getInt(D, PrefKeys.FPS, 60);
        if (choice(x, y, w, "FRAME RATE", fps <= 0 ? "ORIGINAL" : fps >= 100 ? "120 FPS" : "60 FPS")) {
            int next = fps <= 0 ? 60 : fps < 100 ? 120 : 0;
            prefs.putInt(D, PrefKeys.FPS, next);
            toast(PrefKeys.fpsToast(next));
        }
    }

    /**
     * SCALING (Android's OPTIONS > DISPLAY and the PC's SETTINGS > DISPLAY): SHARP PIXELS (nearest
     * neighbour, the default) -> SMOOTH (the pixel-art upscaler, then bilinear) -> SOFT (bilinear) ->
     * SHARP PIXELS. The MOBILE art and HUD stay sharp whatever it says.
     */
    public void scalingChoice(float x, float y, float w) {
        String scaling = prefs.getString(PrefKeys.DISPLAY, PrefKeys.SCALING, PrefKeys.SCALING_SHARP);
        boolean up = PrefKeys.SCALING_UPSCALE.equals(scaling), soft = PrefKeys.SCALING_SOFT.equals(scaling);
        if (choice(x, y, w, "SCALING", up ? "SMOOTH" : soft ? "SOFT" : "SHARP PIXELS")) {
            prefs.putString(PrefKeys.DISPLAY, PrefKeys.SCALING,
                    up ? PrefKeys.SCALING_SOFT : soft ? PrefKeys.SCALING_SHARP : PrefKeys.SCALING_UPSCALE);
            toast(up ? PrefKeys.SCALING_SOFT_TOAST : soft ? PrefKeys.SCALING_SHARP_TOAST : PrefKeys.SCALING_SMOOTH_TOAST);
        }
    }

    /**
     * PIXELS (Android's OPTIONS > DISPLAY and the PC's SETTINGS > DISPLAY): FILL (the default: the picture as tall as the screen) or WHOLE
     * (SHARPEST): the largest whole-number scale that fits, so every game pixel is the same size, with
     * black around it. Only for a sharp picture: with SCALING SMOOTH or SOFT (and the 176x220 art) it is
     * greyed out ("SHARP ONLY") and pressing it says so.
     */
    public void pixelsChoice(float x, float y, float w) {
        boolean whole = PrefKeys.wholePixels(prefs);
        if (PrefKeys.sharpPicture(prefs, platform.hasHdJar())) {
            if (choice(x, y, w, "PIXELS", whole ? "WHOLE (SHARPEST)" : "FILL")) {
                prefs.putBoolean(PrefKeys.DISPLAY, PrefKeys.INTEGER_SCALE, !whole);
                toast(whole ? PrefKeys.PIXELS_FILL_TOAST : PrefKeys.PIXELS_WHOLE_TOAST);
            }
        } else if (greyedChoice(x, y, w, "PIXELS", "SHARP ONLY")) {
            toast(PIXELS_SHARP_ONLY_TOAST);
        }
    }

    /** What a press on the greyed PIXELS row says. */
    static final String PIXELS_SHARP_ONLY_TOAST = "PIXELS: SET SCALING TO SHARP PIXELS FIRST";

    /**
     * The sound settings, one row each, {@code pitch} apart (Android: OPTIONS > SOUND; the PC's SETTINGS
     * > SOUND has them too, with its own rows after them): MUSIC VOLUME, MUSIC SOUND (where the
     * platform has both sounds), LAUNCHER SOUND and MENU MUSIC, the extra SOUND EFFECTS and their
     * volume. Returns where the next row would go.
     */
    public float soundRows(float x, float y, float w, float pitch) {
        if (volume(x, y, w, "MUSIC VOLUME", PrefKeys.MUSIC_VOLUME, PrefKeys.DEFAULT_MUSIC_VOLUME)) platform.musicChanged();
        y += pitch;
        if (platform.musicSounds()) {
            boolean pc = PrefKeys.pcMusicSound(prefs);
            if (choice(x, y, w, "MUSIC SOUND", pc ? "PC" : "PHONE")) {
                prefs.putString(PrefKeys.EXTRAS, PrefKeys.MUSIC_SOUND, pc ? PrefKeys.SOUND_PHONE : PrefKeys.SOUND_PC);
                toast(pc ? PrefKeys.MUSIC_SOUND_PHONE_TOAST : PrefKeys.MUSIC_SOUND_PC_TOAST);
                platform.musicChanged();
            }
            y += pitch;
        }
        // LAUNCHER SOUND: the launcher's music and its menu sounds; MENU MUSIC: which of the game's tracks the music is
        boolean music = prefs.getBoolean(PrefKeys.LAUNCHER, PrefKeys.MUSIC, true), sounds = PrefKeys.launcherSounds(prefs);
        if (choice(x, y, w, "LAUNCHER SOUND", music ? sounds ? "MUSIC + SOUNDS" : "MUSIC ONLY" : sounds ? "SOUNDS ONLY" : "OFF")) {
            // MUSIC + SOUNDS -> SOUNDS ONLY -> MUSIC ONLY -> OFF -> MUSIC + SOUNDS
            boolean nextMusic = !music, nextSounds = music == sounds; // see the order above
            prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.MUSIC, nextMusic);
            prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.UI_SOUNDS, nextSounds);
            if (nextMusic != music) platform.musicChanged();
        }
        y += pitch;
        int track = PrefKeys.validLauncherTrack(prefs.getInt(PrefKeys.EXTRAS, PrefKeys.LAUNCHER_TRACK, 0));
        if (choice(x, y, w, "MENU MUSIC", PrefKeys.TRACKS[track])) {
            prefs.putInt(PrefKeys.EXTRAS, PrefKeys.LAUNCHER_TRACK, PrefKeys.nextLauncherTrack(track));
            platform.playTrack(TRACK_LAUNCHER);
        }
        y += pitch;
        toggle(x, y, w, "SOUND EFFECTS (EXTRA)", PrefKeys.SFX, "ON", "OFF", "NEW CHIP SOUNDS FOR JUMPS, RINGS AND MORE");
        y += pitch;
        volume(x, y, w, "EFFECTS VOLUME", PrefKeys.SFX_VOLUME, PrefKeys.DEFAULT_SFX_VOLUME);
        return y + pitch;
    }

    /** CONTROLS on a touch screen: the touch controls' rows. */
    /**
     * CONTROLS on a touch screen: where the controls' settings are now (CONTROLLER and TOUCH have their
     * own tabs); the rows open them.
     */
    private void optionsControls(float x, float y, float w) {
        if (choice(x, y, w, "CONTROLLER BUTTONS", "OPEN")) {
            optionsTab = OT_CONTROLLER;
            ui.focus = OT_CONTROLLER;
        }
        y += PAGE_ROW;
        if (choice(x, y, w, "TOUCH CONTROLS", "OPEN")) {
            optionsTab = OT_TOUCH;
            ui.focus = OT_TOUCH;
        }
        y += PAGE_ROW;
        y = promptRows(x, y, w, PAGE_ROW); // BUTTON PROMPTS, BUTTON STYLE (they name the controls in the game)
        y += 10;
        body(x, y, w, "Change what each controller button does on CONTROLLER. The touch controls' layouts "
                + "(day stages and Werehog stages), style and opacity are on TOUCH.");
    }

    /**
     * BUTTON PROMPTS (YOUR CONTROLS / ORIGINAL) and BUTTON STYLE (AUTO / XBOX / PLAYSTATION), one under the
     * other {@code pitch} apart (Android OPTIONS and PC SETTINGS, tab CONTROLS; docs/KEYS.md). Returns where
     * the next row would go.
     */
    /**
     * CONTROLLER's glyphs follow BUTTON STYLE (CONTROLS tab): XBOX, PLAYSTATION, or AUTO from the controller
     * the platform saw last ({@link Platform#playstationPad}), as the game's own prompts do.
     */
    public void applyButtonStyle() {
        String s = PrefKeys.buttonStyle(prefs);
        boolean ps = PrefKeys.STYLE_PLAYSTATION.equals(s) || PrefKeys.STYLE_AUTO.equals(s) && platform.playstationPad();
        binds.setStyle(ps ? BindTabs.STYLE_PLAYSTATION : BindTabs.STYLE_XBOX);
    }

    public float promptRows(float x, float y, float w, float pitch) {
        boolean on = PrefKeys.prompts(prefs);
        if (choice(x, y, w, "BUTTON PROMPTS", on ? "YOUR CONTROLS" : "ORIGINAL")) {
            prefs.putBoolean(PrefKeys.INPUT, PrefKeys.PROMPTS, !on);
            toast(on ? PrefKeys.PROMPTS_ORIGINAL_TOAST : PrefKeys.PROMPTS_ON_TOAST);
        }
        y += pitch;
        String style = PrefKeys.buttonStyle(prefs);
        if (choice(x, y, w, "BUTTON STYLE", PrefKeys.buttonStyleLabel(style))) {
            prefs.putString(PrefKeys.INPUT, PrefKeys.BUTTON_STYLE, PrefKeys.nextButtonStyle(style));
        }
        return y + pitch;
    }

    /**
     * TOUCH (a touch screen): DAY / WEREHOG, a preview of that layout as the game shows it (the platform
     * draws it: style, opacity and the saved places at this screen's shape), and the touch settings
     * beside it: SHOW, STYLE, OPACITY, VIBRATE, EDIT LAYOUT (the platform's layout editor, for the layout
     * chosen) and RESET LAYOUT (that layout back to its first places; asks first).
     */
    private void optionsTouch(float x, float y, float w, float h) {
        String I = PrefKeys.INPUT;
        // the preview gets all the room the settings column leaves (it keeps the device's shape)
        float rwMin = 270, lw = (float) Math.floor(Math.max(w * 0.4f, w - rwMin - 24)), sw = (lw - 10) / 2;
        // DAY / WEREHOG: which layout the preview shows and the buttons change
        for (int i = 0; i < 2; i++) {
            boolean on = touchWerehog == (i == 1);
            if (toggleButton(x + i * (sw + 10), y, sw, 34, i == 0 ? "DAY" : "WEREHOG", on)) touchWerehog = i == 1;
        }
        float py = y + 44, ph = h - 44;
        platform.drawTouchPreview(ui.g, x, py, lw, ph, touchWerehog);
        float rx = x + lw + 24, rw = w - lw - 24, pitch = Math.min(PAGE_ROW, (h + 6) / 6);
        String touch = prefs.getString(I, PrefKeys.TOUCH, "auto");
        String tl = "on".equals(touch) ? "ALWAYS" : "off".equals(touch) ? "NEVER" : "AUTO";
        if (choice(rx, y, rw, "SHOW", tl)) {
            prefs.putString(I, PrefKeys.TOUCH, "auto".equals(touch) ? "on" : "on".equals(touch) ? "off" : "auto");
        }
        y += pitch;
        boolean round = "round".equals(prefs.getString(I, PrefKeys.TOUCH_STYLE, "classic"));
        if (choice(rx, y, rw, "STYLE", round ? "ROUND" : "CLASSIC")) {
            prefs.putString(I, PrefKeys.TOUCH_STYLE, round ? "classic" : "round");
        }
        y += pitch;
        int op = prefs.getInt(I, PrefKeys.TOUCH_OPACITY, 70);
        if (choice(rx, y, rw, "OPACITY", op + "%")) prefs.putInt(I, PrefKeys.TOUCH_OPACITY, op >= 100 ? 30 : op + 10);
        y += pitch;
        boolean vib = prefs.getBoolean(I, PrefKeys.VIBRATE, true);
        if (choice(rx, y, rw, "VIBRATE", vib ? "ON" : "OFF")) prefs.putBoolean(I, PrefKeys.VIBRATE, !vib);
        y += pitch;
        final boolean were = touchWerehog;
        if (choice(rx, y, rw, "LAYOUT", "EDIT")) platform.editTouchLayout(were);
        y += pitch;
        if (choice(rx, y, rw, "LAYOUT", "RESET")) {
            confirm("RESET THE " + which(were) + " LAYOUT?", "The touch buttons of the " + (were ? "Werehog" : "day")
                    + " stages go back to their first places and sizes.", "RESET", "NO", new Runnable() {
                        @Override
                        public void run() {
                            platform.resetTouchLayout(were); // the preview shows it at once
                        }
                    });
        }
    }

    private static String which(boolean werehog) {
        return werehog ? "WEREHOG" : "DAY";
    }

    /** A small two-way switch button: the chosen one pressed in (dark, yellow lettering). */
    private boolean toggleButton(float x, float y, float w, float h, String label, boolean on) {
        int s = ui.widget(x, y, w, h);
        boolean sel = (s & 1) != 0;
        ui.rect(x - (sel ? 6 : 2), y - (sel ? 6 : 2), w + (sel ? 12 : 4), h + (sel ? 12 : 4), rgb(sel ? K_YELLOW : K_NAVY));
        if (sel) ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        ui.rect(x, y, w, h, rgb(on ? K_NAVY : K_BEVEL));
        ui.rect(x + 4, y + 4, w - 8, h - 8, rgb(on ? K_AZURE_DK2 : K_AZURE));
        float tw = ui.textW(F_BOLD, 16, label, 1);
        ui.outlined(F_BOLD, 16, x + (w - tw) / 2, y + (h - 16 * 1.1f) / 2 + 1, rgb(on ? K_TEXT_Y : 0xFFFFFF), label, 1, 2, K_NAVY);
        return (s & 2) != 0;
    }

    /**
     * GAME: GAMEPLAY (Classic / Advance, docs/ADVANCE.md), FAST SPIN DASH, RING LOSS, DROWN WARNING (as the
     * PC's GAME tab; how the menus look is on MENUS).
     */
    private void optionsGame(float x, float y, float w) {
        boolean advance = PrefKeys.advance(prefs);
        if (choice(x, y, w, "GAMEPLAY", advance ? "ADVANCE (EXPERIMENTAL)" : "CLASSIC")) toggleGameplay();
        y += PAGE_ROW;
        boolean fastDash = prefs.getBoolean(PrefKeys.ENHANCE, PrefKeys.FAST_SPIN_DASH, false);
        if (choice(x, y, w, "FAST SPIN DASH", fastDash ? "ON" : "OFF")) {
            prefs.putBoolean(PrefKeys.ENHANCE, PrefKeys.FAST_SPIN_DASH, !fastDash);
            if (!fastDash) toast(PrefKeys.FAST_DASH_ON_TOAST);
        }
        y += PAGE_ROW;
        gameOptionRows(x, y, w, PAGE_ROW);
    }

    /**
     * MENUS (Android OPTIONS and PC SETTINGS): how the game's menus look, one row each {@code pitch}
     * apart. MENUS: ORIGINAL / NEW (the port's settings in the game's own menus, docs/GAME-CHANGES.md);
     * MENU BACKGROUND (unleashed.port.MenuLook) with, for STAGE, MENU STAGE and STYLE, and SPLIT LINE where
     * day meets night (DAY &amp; NIGHT, a SPLIT stage); MENU EFFECTS with the ORIGINAL background (greyed
     * out without widescreen). Then a line on what they do. Returns where the next row would go.
     */
    public float menuRows(float x, float y, float w, float pitch) {
        boolean inGame = PrefKeys.settingsInGame(prefs);
        if (choice(x, y, w, "MENUS", inGame ? "NEW" : "ORIGINAL")) {
            prefs.putBoolean(PrefKeys.ENHANCE, PrefKeys.SETTINGS_IN_GAME, !inGame);
            toast(!inGame ? PrefKeys.MENUS_NEW_TOAST : PrefKeys.MENUS_ORIGINAL_TOAST);
        }
        y += pitch;
        String D = PrefKeys.DISPLAY;
        int bg = PrefKeys.choiceIndex(prefs, D, PrefKeys.MENU_BACKGROUND, PrefKeys.MENU_BACKGROUND_NAMES, PrefKeys.MB_ORIGINAL);
        if (choice(x, y, w, "MENU BACKGROUND", PrefKeys.MENU_BACKGROUND_LABELS[bg])) {
            bg = (bg + 1) % PrefKeys.MENU_BACKGROUND_NAMES.length;
            prefs.putString(D, PrefKeys.MENU_BACKGROUND, PrefKeys.MENU_BACKGROUND_NAMES[bg]);
            if (bg == PrefKeys.MB_STAGE && prefs.getString(D, PrefKeys.MENU_STAGE_STYLE, null) == null) {
                prefs.putString(D, PrefKeys.MENU_STAGE_STYLE, PrefKeys.MENU_STYLE_NAMES[0]); // DAY when STAGE is first picked
            }
        }
        y += pitch;
        boolean split = false;
        if (bg == PrefKeys.MB_STAGE) {
            boolean mazuri = platform.hasHdJar() && PrefKeys.mobileArt(prefs, true);
            int n = mazuri ? PrefKeys.MENU_STAGE_NAMES.length : PrefKeys.MENU_STAGE_NAMES.length - 1;
            int st = PrefKeys.choiceIndex(prefs, D, PrefKeys.MENU_STAGE, PrefKeys.MENU_STAGE_NAMES, 0);
            if (st >= n) st = 0; // MAZURI without its art: CYCLE
            if (choice(x, y, w, "MENU STAGE", PrefKeys.MENU_STAGE_LABELS[st])) {
                prefs.putString(D, PrefKeys.MENU_STAGE, PrefKeys.MENU_STAGE_NAMES[(st + 1) % n]);
            }
            y += pitch;
            int style = PrefKeys.choiceIndex(prefs, D, PrefKeys.MENU_STAGE_STYLE, PrefKeys.MENU_STYLE_NAMES, 0);
            if (choice(x, y, w, "STYLE", PrefKeys.MENU_STYLE_LABELS[style])) {
                style = (style + 1) % PrefKeys.MENU_STYLE_NAMES.length;
                prefs.putString(D, PrefKeys.MENU_STAGE_STYLE, PrefKeys.MENU_STYLE_NAMES[style]);
            }
            y += pitch;
            split = style == PrefKeys.MS_SPLIT;
        }
        if (split || bg == PrefKeys.MB_DAY_NIGHT) {
            int line = PrefKeys.choiceIndex(prefs, D, PrefKeys.MENU_SPLIT_LINE, PrefKeys.MENU_SPLIT_LINE_NAMES, PrefKeys.DEFAULT_SPLIT_LINE);
            if (choice(x, y, w, "SPLIT LINE", PrefKeys.MENU_SPLIT_LINE_LABELS[line])) {
                prefs.putString(D, PrefKeys.MENU_SPLIT_LINE, PrefKeys.MENU_SPLIT_LINE_NAMES[1 - line]);
            }
            y += pitch;
        }
        if (bg == PrefKeys.MB_ORIGINAL) {
            int fx = PrefKeys.choiceIndex(prefs, D, PrefKeys.MENU_EFFECTS, PrefKeys.MENU_EFFECT_NAMES, 0);
            boolean wide = prefs.getInt(D, PrefKeys.WIDTH, PrefKeys.DEFAULT_WIDTH) > PrefKeys.DEFAULT_WIDTH;
            if (!wide) {
                if (disabledChoice(x, y, w, "MENU EFFECTS", "WIDESCREEN ONLY")) toast("MENU EFFECTS: TURN ON WIDESCREEN (DISPLAY)");
            } else if (choice(x, y, w, "MENU EFFECTS", PrefKeys.MENU_EFFECT_LABELS[fx])) {
                prefs.putString(D, PrefKeys.MENU_EFFECTS, PrefKeys.MENU_EFFECT_NAMES[(fx + 1) % PrefKeys.MENU_EFFECT_NAMES.length]);
            }
            y += pitch;
        }
        ui.textWrap(F_REG, 16, x, y + 4, w, 20, rgb(K_INK), bg == PrefKeys.MB_ORIGINAL
                ? "MENU BACKGROUND shows behind the game's menus. MENU EFFECTS fill the sides of the menu art on a wide screen."
                : bg == PrefKeys.MB_STAGE
                ? "A stage's own background from your game file, slowly scrolling. CYCLE picks a new stage each time the game starts."
                : "The port's own pixel art behind the game's menus, with twinkling stars.", 0);
        return y + pitch;
    }

    /** A greyed-out settings row showing {@code value}; pressing it returns true (to say why it is greyed). */
    public boolean disabledChoice(float x, float y, float w, String label, String value) {
        int s = ui.widget(x, y, w, 40);
        boolean sel = (s & 1) != 0;
        if (sel) ui.rect(x - 6, y - 6, w + 12, 52, rgb(K_YELLOW));
        ui.rect(x - 2, y - 2, w + 4, 44, rgb(K_NAVY));
        ui.rect(x, y, w, 40, rgb(0x8FA6C4));
        ui.rect(x, y + 28, w, 12, rgb(0x5C7FA8));
        ui.outlined(F_BOLD, 16, x + 16, y + 10, rgb(0xC8D4E4), label, 1, 2, K_NAVY);
        float vw = ui.textW(F_BOLD, 16, value, 1);
        ui.outlined(F_BOLD, 16, x + w - 16 - vw, y + 10, rgb(0xC8D4E4), value, 1, 2, K_NAVY);
        return (s & 2) != 0;
    }

    /**
     * RING LOSS (ONE RING / SCATTER) and DROWN WARNING (OFF / ON), unleashed.port.GameOptions, one under the
     * other {@code pitch} apart (Android OPTIONS and PC SETTINGS, tab GAME).
     */
    public void gameOptionRows(float x, float y, float w, float pitch) {
        boolean scatter = PrefKeys.ringScatter(prefs);
        if (choice(x, y, w, "RING LOSS", scatter ? "SCATTER" : "ONE RING")) {
            prefs.putInt(PrefKeys.ENHANCE, PrefKeys.RING_SCATTER, scatter ? 0 : 1);
            toast(scatter ? PrefKeys.RING_ONE_TOAST : PrefKeys.RING_SCATTER_TOAST);
        }
        y += pitch;
        boolean drown = PrefKeys.drownWarning(prefs);
        if (choice(x, y, w, "DROWN WARNING", drown ? "ON" : "OFF")) {
            prefs.putInt(PrefKeys.ENHANCE, PrefKeys.DROWN_WARNING, drown ? 0 : 1);
            if (!drown) toast(PrefKeys.DROWN_WARNING_ON_TOAST);
        }
    }

    /**
     * VERSION: VERSION and HUD, then the 240x320 STAGES (MAZURI, CHUN-NAN 3; a 240x320 BOSS row fits
     * under them) and a line on what needs the 240x320 jar.
     */
    private void optionsVersion(float x, float y, float w) {
        final float row = 44; // closer than PAGE_ROW: five rows, a heading and two lines of text fit on 4:3 too
        versionChoice(x, y, w);
        y += row;
        hudChoice(x, y, w);
        y += row + 6;
        stagesHeading(x, y, w);
        y += 26;
        stageToggles(x, y, w, row);
        y += 2 * row;
        backgroundScrollChoice(x, y, w);
        y += row + 4;
        ui.textWrap(F_REG, 16, x, y, w, 20, rgb(K_INK), versionHelp(platform.hasHdJar(), "on the main menu"), 0);
    }

    /** VERSION's help text (Android and PC): at most two lines on every screen shape. {@code where}: where the file is added. */
    public static String versionHelp(boolean hasHdJar, String where) {
        return hasHdJar ? "CLASSIC: the 176x220 game. MOBILE: your 240x320 file's art and these two stages."
                : "MOBILE and these stages need your own 240x320 game file: add it " + where + ", or choose a row.";
    }

    /**
     * BACKGROUND SCROLL: ORIGINAL / PARALLAX (VERSION tab, Android and PC): how the 240x320 art's backgrounds
     * move up and down (unleashed.port.GameOptions.backgroundParallax). ORIGINAL, the default, is v1.2.5's.
     */
    public void backgroundScrollChoice(float x, float y, float w) {
        boolean parallax = PrefKeys.backgroundParallax(prefs);
        if (choice(x, y, w, "BACKGROUND SCROLL", parallax ? "PARALLAX" : "ORIGINAL")) {
            prefs.putInt(PrefKeys.ART, PrefKeys.BG_SCROLL, parallax ? 0 : 1);
            toast(parallax ? PrefKeys.BG_ORIGINAL_TOAST : PrefKeys.BG_PARALLAX_TOAST);
        }
    }

    /** VERSION: CLASSIC (176x220, v1.2.9) / MOBILE (240x320, v1.2.5; greyed out "NO JAR" without that file). */
    public void versionChoice(float x, float y, float w) {
        boolean hasHd = platform.hasHdJar();
        boolean mobile = PrefKeys.mobileArt(prefs, hasHd);
        if (!artChoice(x, y, w, "VERSION", hasHd, mobile)) return;
        if (hasHd) {
            prefs.putString(PrefKeys.ART, PrefKeys.KEY_ART, mobile ? PrefKeys.CLASSIC : PrefKeys.MOBILE);
            toast(!mobile ? PrefKeys.VERSION_MOBILE_TOAST : PrefKeys.VERSION_CLASSIC_TOAST);
        } else {
            toast("CHOOSE YOUR 240x320 JAR");
            platform.chooseHdJar();
        }
    }

    /** HUD: CLASSIC / MOBILE (needs the 240x320 jar, like VERSION). */
    public void hudChoice(float x, float y, float w) {
        boolean hasHd = platform.hasHdJar();
        boolean mobileHud = PrefKeys.mobileHud(prefs, hasHd);
        if (!artChoice(x, y, w, "HUD", hasHd, mobileHud)) return;
        if (hasHd) {
            prefs.putString(PrefKeys.ART, PrefKeys.KEY_HUD, mobileHud ? PrefKeys.CLASSIC : PrefKeys.MOBILE);
            toast(!mobileHud ? "HUD: MOBILE (240x320)" : "HUD: CLASSIC");
        } else {
            toast("CHOOSE YOUR 240x320 JAR");
            platform.chooseHdJar();
        }
    }

    /**
     * The 240x320 STAGES rows (docs/STAGES125.md): MAZURI, then CHUN-NAN 3 {@code pitch} below; greyed
     * out without the 240x320 jar ("NO JAR"), like VERSION, and with VERSION: CLASSIC ("NEEDS MOBILE":
     * they play only with MOBILE; their own ON / OFF is kept for when it is). (A 240x320 BOSS switch would
     * go below them.)
     */
    public void stageToggles(float x, float y, float w, float pitch) {
        stageToggle(x, y, w, "MAZURI", PrefKeys.STAGES125, "ZONE 4 AND IN THE STORY AFTER SPAGONIA ACT 2");
        stageToggle(x, y + pitch, w, "CHUN-NAN 3", PrefKeys.CHUNNAN3, "ZONE 1 ACT 3 AND IN THE STORY AFTER CHUN-NAN ACT 2");
    }

    /** The heading over {@link #stageToggles}: the widest of its forms that fits {@code w}. */
    public void stagesHeading(float x, float y, float w) {
        for (String s : STAGES_HEADINGS) {
            if (ui.textW(F_BOLD, 16, s, 0.5f) <= w || s == STAGES_HEADINGS[STAGES_HEADINGS.length - 1]) {
                heading(x, y, s);
                return;
            }
        }
    }

    /** {@link #stagesHeading}'s forms, widest first: whose version these stages are for. */
    static final String[] STAGES_HEADINGS = {
        "240x320 STAGES (VERSION MOBILE ONLY)", "240x320 STAGES (MOBILE ONLY)", "STAGES (MOBILE ONLY)",
    };
    /** What a stage row shows with VERSION: CLASSIC, and the question pressing it asks. */
    static final String NEEDS_MOBILE = "NEEDS MOBILE", SWITCH_TO_MOBILE = "SWITCH VERSION TO MOBILE?";

    /** Flips Advance / Classic and says which. */
    private void toggleGameplay() {
        boolean advance = !PrefKeys.advance(prefs);
        prefs.putString(PrefKeys.GAMEPLAY, PrefKeys.MODE, advance ? PrefKeys.ADVANCE : PrefKeys.CLASSIC);
        toast(advance ? "DAY STAGES: ADVANCE ENGINE" : "CLASSIC: THE ORIGINAL GAME");
    }

    /** UPDATES in the spare middle of the soft-key bar, as on Android. */
    private boolean updateShortcut(String left, String rightLabel, float minLeft) {
        float l = Math.max(minLeft, left == null ? 0 : ui.textW(F_BOLD, 16, left, 1) + 70);
        float r = rightLabel == null ? ui.vw : ui.vw - ui.textW(F_BOLD, 16, rightLabel, 1) - 70;
        float w = Math.min(250, r - l - 20);
        String label = updates.release == null ? "UPDATES" : "UPDATE AVAILABLE";
        if (ui.textW(F_BOLD, 16, label, 1) + 20 > w) label = "UPDATES";
        if (w < ui.textW(F_BOLD, 16, label, 1) + 8) return false;
        return button((l + r - w) / 2, 491, w, 36, label);
    }

    void screenControls() {
        BindTabs.PadBinds pad = platform.padBinds();
        if (pad != null) {
            controlsTable(pad);
            return;
        }
        background();
        header("CONTROLS");
        String[][] keys = platform.controls();
        float w = Math.min(900, ui.vw - 80), x = (ui.vw - w) / 2, y = 82;
        panel(x, y, w, 396);
        // rows 46 apart; a longer list (the PC's) gets closer rows so it fits the panel
        float rowH = keys.length * 46 <= 330 ? 46 : 330f / keys.length;
        for (int i = 0; i < keys.length; i++) {
            float ry = y + 46 + i * rowH, ty = ry + (rowH - 46) / 2 + 4;
            ui.rect(x + 30, ry - 6, w - 60, rowH - 8, rgb(i % 2 == 0 ? 0xC8F4FF : K_PALE));
            ui.text(F_BOLD, 16, x + 44, ty, rgb(K_INK), keys[i][0], 1);
            ui.outlined(F_BOLD, 16, x + w * 0.44f, ty, rgb(K_TEXT_Y), keys[i][1], 1, 2, 0x000000);
        }
        if (softKeys(null, "BACK") == 2) screen = S_HOME;
    }

    /** CONTROLS' rows on a phone: what, the action codes (BindTabs.ACTIONS) its buttons come from, the touch control. */
    private static final Object[][] CONTROL_ROWS = {
        {"MOVE", new int[] {52, 54}, "D-PAD"},
        {"JUMP", new int[] {50}, "JUMP BUTTON"},
        {"BOOST / ATTACK / OK", new int[] {53}, "BOOST BUTTON"},
        {"CROUCH / ROLL", new int[] {56}, "D-PAD, DOWN"},
        {"WEREHOG'S SIDE JUMPS", new int[] {49, 51}, "ARROW BUTTONS"},
        {"PAUSE / BACK", new int[] {-7}, "PAUSE BUTTON"},
    };

    /** CONTROLS on a phone: each action with the controller's buttons as they are set now, and its touch control. */
    private void controlsTable(BindTabs.PadBinds pad) {
        applyButtonStyle();
        background();
        header("CONTROLS");
        float w = Math.min(900, ui.vw - 40), x = (ui.vw - w) / 2, y = 82;
        panel(x, y, w, 396);
        float in = w < 760 ? 24 : 30, l0 = x + in, c1 = x + w * (w < 760 ? 0.44f : 0.40f), c2 = x + w * 0.70f;
        heading(c1, y + 38, "CONTROLLER");
        heading(c2, y + 38, "TOUCH");
        float ry = y + 64, rowH = 42;
        for (int i = 0; i < CONTROL_ROWS.length; i++) {
            Object[] r = CONTROL_ROWS[i];
            ui.rect(x + in - 8, ry, w - 2 * in + 16, rowH - 4, rgb(i % 2 == 0 ? 0xC8F4FF : 0xDCF8FF));
            float ty = ry + (rowH - 4 - 16) / 2;
            float spacing = ui.textW(F_BOLD, 16, (String) r[0], 1) <= c1 - l0 - 8 ? 1 : 0;
            ui.text(ui.textW(F_BOLD, 16, (String) r[0], spacing) <= c1 - l0 - 8 ? F_BOLD : F_REG, 16, l0, ty, rgb(K_INK), (String) r[0], spacing);
            if (i == 4 && binds.none(pad, (int[]) r[1])) {
                // the Werehog's side jumps have no buttons of their own at first: a direction with JUMP does them
                ui.text(F_REG, 16, c1, ty, rgb(K_INK), "SIDE + JUMP", 0);
            } else {
                binds.glyphs(pad, (int[]) r[1], c1, ry, c2 - c1 - 12, rowH - 4);
            }
            ui.text(F_REG, 16, c2, ty, rgb(K_INK), (String) r[2], 0);
            ry += rowH;
        }
        ui.text(F_REG, 16, l0, ry + 8, rgb(K_INK), "TO LEAVE THE GAME: HOLD BACK, OR PRESS IT TWICE.", 0);
        ui.text(F_REG, 16, l0, ry + 28, rgb(K_INK), "THE BUTTONS SHOWN ARE THE ONES YOU SET.", 0);
        int sk = softKeys("CHANGE", "BACK");
        if (sk == 1) {
            optionsTab = OT_CONTROLS;
            screen = S_OPTIONS;
        }
        if (sk == 2) screen = S_HOME;
    }

    void screenCredits() {
        background();
        header("ABOUT");
        float w = Math.min(1040, ui.vw - 60), x = (ui.vw - w) / 2, y = 78;
        panel(x, y, w, 402);
        // heading on the left, text on the right; the text gets smaller if it would not fit above the version line
        String[][] rows = Texts.credits(platform.device(), Texts.spritePackLoaded);
        float hx = x + 30, tx = x + 216, tw = w - 216 - 30;
        float top = y + 46, room = y + 402 - 44 - 22 - top;
        float size = 16, lineH = 20, gap = 7;
        while (size > 11) {
            float need = 0;
            for (String[] r : rows) need += ui.textLines(F_REG, size, tw, r[1], 0) * lineH + gap;
            if (need <= room) break;
            size -= 1;
            lineH = size + 4;
            gap = Math.max(4, gap - 1);
        }
        float ry = top;
        for (String[] r : rows) {
            heading(hx, ry, r[0]);
            ry += ui.textWrap(F_REG, size, tx, ry, tw, lineH, rgb(K_INK), r[1], 0) + gap;
        }
        String line = Texts.versionLine(platform.appName(), platform.version(), platform.versionKind(), platform.commit());
        ui.text(F_BOLD, 16, hx, y + 402 - 44, rgb(K_NAVY), line, 0.5f);
        int sk = softKeys("AI INFO", "BACK");
        if (sk == 1) {
            disclosureFromCredits = true;
            screen = S_DISCLOSURE;
            ui.focus = 0;
        }
        if (sk == 2) screen = S_HOME;
    }

    // ---------------- extras (docs/EXTRAS.md) ----------------

    /** BACK on EXTRAS (any tab): the main menu, with the launcher's own music again after the sound test. */
    private void extrasBack() {
        if (screen == S_SOUND_TEST) platform.playTrack(TRACK_LAUNCHER);
        screen = S_HOME;
    }

    /** Opens EXTRAS' tab {@code t}: SOUND TEST stops the launcher's music, leaving it brings it back. */
    private void openExtrasTab(int t) {
        if (t == ET_SOUND_TEST) {
            if (screen != S_SOUND_TEST) {
                screen = S_SOUND_TEST;
                platform.playTrack(TRACK_SILENCE);
            }
            return;
        }
        extrasTab = t;
        if (screen == S_SOUND_TEST) {
            screen = S_EXTRAS;
            platform.playTrack(TRACK_LAUNCHER);
        }
    }

    private void toggle(float x, float y, float w, String label, String key, String on, String off, String hint) {
        boolean value = prefs.getBoolean(PrefKeys.EXTRAS, key, false);
        if (choice(x, y, w, label, value ? on : off)) {
            prefs.putBoolean(PrefKeys.EXTRAS, key, !value);
            if (!value && hint != null) toast(hint);
        }
    }

    /**
     * A 240x320 STAGES row. Without the 240x320 jar: greyed "NO JAR", pressing opens the jar picker. With
     * it and VERSION: CLASSIC: greyed "NEEDS MOBILE" (its ON / OFF stays stored), pressing asks to switch
     * VERSION to MOBILE (YES: MOBILE, and this stage ON). With MOBILE: ON / OFF.
     */
    private void stageToggle(float x, float y, float w, final String label, final String key, String hint) {
        boolean hasHd = platform.hasHdJar();
        boolean value = prefs.getBoolean(PrefKeys.EXTRAS, key, false);
        if (!hasHd) {
            if (!jarChoice(x, y, w, label, false, value ? "ON" : "OFF")) return;
            toast("CHOOSE YOUR 240x320 JAR");
            platform.chooseHdJar();
        } else if (!PrefKeys.mobileArt(prefs, true)) {
            if (!greyedChoice(x, y, w, label, NEEDS_MOBILE)) return;
            confirm(SWITCH_TO_MOBILE, label + " is a stage of the 240x320 game: it plays only with VERSION: MOBILE "
                    + "(your 240x320 file's art). YES switches VERSION to MOBILE and turns " + label + " on.",
                    "YES", "NO", new Runnable() {
                        @Override
                        public void run() {
                            prefs.putString(PrefKeys.ART, PrefKeys.KEY_ART, PrefKeys.MOBILE);
                            prefs.putBoolean(PrefKeys.EXTRAS, key, true);
                            toast("VERSION: MOBILE, " + label + " ON");
                        }
                    });
        } else if (choice(x, y, w, label, value ? "ON" : "OFF")) {
            prefs.putBoolean(PrefKeys.EXTRAS, key, !value);
            if (!value) toast(hint);
        }
    }

    private boolean volume(float x, float y, float w, String label, String key, int def) {
        int value = prefs.getInt(PrefKeys.EXTRAS, key, def);
        if (choice(x, y, w, label, value + "%")) {
            prefs.putInt(PrefKeys.EXTRAS, key, PrefKeys.nextVolume(value));
            return true;
        }
        return false;
    }

    /** EXTRAS (docs/EXTRAS.md) in tabs: STAGES, PLAY and SOUND TEST (the {@link #S_SOUND_TEST} screen). */
    void screenExtras() {
        background();
        boolean test = screen == S_SOUND_TEST;
        header("EXTRAS");
        float w = tabPanelW(), x = (ui.vw - w) / 2;
        int t = tabs(x, w, EXTRAS_TABS, test ? ET_SOUND_TEST : extrasTab);
        openExtrasTab(t);
        panel(x, TAB_PANEL_Y, w, TAB_PANEL_H);
        float rx = x + 30, rw = w - 60, y = PAGE_TOP;
        if (t == ET_STAGES) {
            toggle(rx, y, rw, "NIGHT STAGES", PrefKeys.SKIP_NIGHT, "SKIP", "PLAY", "STORY MODE SKIPS THE WEREHOG STAGES");
            toggle(rx, y + PAGE_ROW, rw, "ALL STAGES", PrefKeys.UNLOCK_ALL, "OPEN", "OFF", "EVERY STAGE IN CONTINUE AND TIME ATTACK");
            // (MAZURI and CHUN-NAN 3, the 240x320 build's stages, are under OPTIONS / SETTINGS, VERSION;
            // the stage editor is the main menu's EDITOR drawer, docs/EDITOR.md)
            float ny = y + 2 * PAGE_ROW;
            ui.textWrap(F_REG, 16, rx, ny + 4, rw, 20, rgb(K_INK),
                    "The 240x320 build's stages (Mazuri, Chun-Nan 3) are in " + (platform.desktop() ? "SETTINGS" : "OPTIONS") + " > VERSION.", 0);
        } else if (t == ET_PLAY) {
            toggle(rx, y, rw, "BOOST AURA", PrefKeys.AURA, "ON", "OFF", "A GLOW AND AFTER-IMAGES WHILE BOOSTING");
            toggle(rx, y + PAGE_ROW, rw, "QUICK RESTART", PrefKeys.QUICK_RESTART, "ON", "OFF", "PAUSE, RESTART: NO QUESTION ASKED");
            toggle(rx, y + 2 * PAGE_ROW, rw, "BEST TIME", PrefKeys.BEST_TIME, "SHOW", "OFF", "TIME ATTACK SHOWS YOUR BEST TIME AT THE START");
            toggle(rx, y + 3 * PAGE_ROW, rw, "GHOST RUN", PrefKeys.GHOST, "ON", "OFF", "TIME ATTACK: RACE YOUR BEST RUN");
        } else {
            soundTestPage(rx, y, rw);
        }
        // the phone's left soft key stops the sound test; on a desktop [Tab] goes to the next tab
        boolean desk = platform.desktop();
        int sk = softKeys(desk ? "NEXT TAB" : t == ET_SOUND_TEST ? "STOP" : null, "BACK");
        if (sk == 1) {
            if (desk) openExtrasTab((t + 1) % EXTRAS_TABS.length);
            else platform.playTrack(TRACK_SILENCE);
        }
        // (a narrow window has no room for STOP beside the key hints: the playing track's own button stops it)
        if (desk && t == ET_SOUND_TEST && footerFits("STOP") && footerButton("STOP")) platform.playTrack(TRACK_SILENCE);
        if (sk == 2) extrasBack();
    }

    /** The sound test's page: the game's 10 sounds in two columns of five, and what the chosen one is. */
    private void soundTestPage(float rx, float y, float rw) {
        float colW = (rw - 20) / 2;
        int playing = platform.playingTrack();
        for (int i = 0; i < PrefKeys.TRACKS.length; i++) {
            float cx = rx + (i / 5) * (colW + 20), cy = y + (i % 5) * PAGE_ROW;
            String label = (i + 1 < 10 ? "0" : "") + (i + 1) + " " + PrefKeys.TRACKS[i];
            if (choice(cx, cy, colW, label, playing == i ? "PLAYING" : "PLAY")) {
                lastTrack = i;
                platform.playTrack(playing == i ? TRACK_SILENCE : i);
            }
        }
        int shown = playing >= 0 ? playing : lastTrack;
        String what = shown < 0 ? "The game's own music, from your game file."
                : (playing >= 0 ? "NOW PLAYING: " : "") + PrefKeys.TRACK_INFO[shown] + (PrefKeys.isMusic(shown) ? "" : " (a short jingle)");
        body(rx, y + 5 * PAGE_ROW + 2, rw, what);
    }

    // ---------------- dialogs ----------------

    void drawModal() {
        ui.rect(0, -ui.top, ui.vw, ui.vh, rgba(K_NIGHT, 170));
        float w = 620, h = 300, x = (ui.vw - w) / 2, y = (540 - h) / 2;
        panel(x, y, w, h);
        if (modal == M_FORGET) {
            headingC(ui.vw / 2, y + 44, "FORGET THE GAME DATA?");
            body(x + 40, y + 78, w - 80, "This removes the game's graphics, music and levels from this "
                    + platform.device() + ". Your saves are kept. To play again, choose your game file again.");
            if (button(ui.vw / 2 - 170, y + h - 92, 150, 48, "NO")) modal = M_NONE;
            if (button(ui.vw / 2 + 20, y + h - 92, 150, 48, "YES")) {
                modal = M_NONE;
                GameFile.deleteTree(platform.gameDir());
                platform.musicChanged();
                screen = S_SETUP;
                toast("GAME DATA REMOVED");
            }
        } else if (modal == M_FORGET_ART) {
            headingC(ui.vw / 2, y + 44, "FORGET THE 240x320 JAR?");
            body(x + 40, y + 78, w - 80, "This removes your 240x320 jar from this " + platform.device()
                    + "; the game goes back to VERSION: CLASSIC (176x220). You can add it again from the main menu.");
            if (button(ui.vw / 2 - 170, y + h - 92, 150, 48, "NO")) modal = M_NONE;
            if (button(ui.vw / 2 + 20, y + h - 92, 150, 48, "YES")) {
                modal = M_NONE;
                platform.forgetHdJar();
                prefs.putString(PrefKeys.ART, PrefKeys.KEY_ART, PrefKeys.CLASSIC);
                prefs.remove(PrefKeys.ART, PrefKeys.KEY_HUD);
                toast(PrefKeys.VERSION_CLASSIC_TOAST);
            }
        } else if (modal == M_CONFIRM) {
            headingC(ui.vw / 2, y + 44, modalTitle);
            body(x + 40, y + 78, w - 80, modalText);
            float bw = Math.max(150, Math.max(ui.textW(F_BOLD, 16, confirmNo, 1), ui.textW(F_BOLD, 16, confirmYes, 1)) + 40);
            if (button(ui.vw / 2 - bw - 20, y + h - 92, bw, 48, confirmNo)) modal = M_NONE;
            if (button(ui.vw / 2 + 20, y + h - 92, bw, 48, confirmYes)) {
                modal = M_NONE;
                Runnable a = confirmAction;
                confirmAction = null;
                if (a != null) a.run();
            }
        } else if (modal == M_QUIT) {
            headingC(ui.vw / 2, y + 44, "QUIT SONIC UNLEASHED?");
            body(x + 40, y + 78, w - 80, "Your saves and settings are kept.");
            if (button(ui.vw / 2 - 170, y + h - 92, 150, 48, "NO")) modal = M_NONE;
            if (button(ui.vw / 2 + 20, y + h - 92, 150, 48, "QUIT")) {
                modal = M_NONE;
                platform.quit();
            }
        } else {
            headingC(ui.vw / 2, y + 44, modalTitle);
            body(x + 40, y + 78, w - 80, modalText);
            if (button(ui.vw / 2 - 75, y + h - 92, 150, 48, "OK")) modal = M_NONE;
        }
    }

    void drawToast() {
        if (toast.isEmpty() || platform.uptimeMillis() > toastUntil) return;
        // on a narrow screen (4:3) a long one gets closer letters, then a second line
        float room = ui.vw - 24 - 48;
        float spacing = ui.textW(F_BOLD, 16, toast, 1) <= room ? 1 : 0;
        java.util.List<String> lines = ui.wrap(F_BOLD, 16, room, toast, spacing);
        float tw = 0, h = 20 + 20 * lines.size();
        for (String s : lines) tw = Math.max(tw, ui.textW(F_BOLD, 16, s, spacing));
        float x = (ui.vw - tw - 48) / 2, y = 466 - h;
        bar(x, y, tw + 48, h, 14, 14);
        for (int i = 0; i < lines.size(); i++) {
            float lw = ui.textW(F_BOLD, 16, lines.get(i), spacing);
            ui.outlined(F_BOLD, 16, x + 24 + (tw - lw) / 2, y + 12 + 20 * i, rgb(K_TEXT_Y), lines.get(i), spacing, 2, K_NAVY);
        }
    }
}
