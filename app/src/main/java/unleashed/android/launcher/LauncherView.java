package unleashed.android.launcher;

import static unleashed.android.launcher.Ui.*;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;

/**
 * The launcher's screens, drawn every frame in the style of the Sonic Advance PC launcher:
 * set up (choose your game file), building, home (play), options, controls and credits.
 */
final class LauncherView extends View {
    interface Actions {
        void chooseGameFile();

        void play();

        void quit();
    }

    static final int S_SETUP = 0, S_WORK = 1, S_HOME = 2, S_OPTIONS = 3, S_CONTROLS = 4, S_CREDITS = 5;
    static final int M_NONE = 0, M_FORGET = 1, M_ERROR = 2;

    final Ui ui;
    final Actions actions;
    final File gameDir;
    final SharedPreferences display, input;
    final String version;

    int screen;
    int modal = M_NONE;
    String modalTitle = "", modalText = "";
    String toast = "";
    long toastUntil;

    // the chosen file and what checking it said
    String fileName;
    GameFile.Check check;

    // the install job (runs on its own thread)
    volatile int jobStep;
    volatile double jobFrac;
    volatile String jobStatus = "";
    volatile int jobDone; // 0 running, 1 done, -1 failed, -2 cancelled
    volatile boolean jobCancel;
    volatile String jobError = "";
    long jobStarted;

    /** Gameplay footage or art for the background; null = the drawn checkerboard. */
    Bitmap background;

    LauncherView(Context ctx, Actions actions, File gameDir, String version) {
        super(ctx);
        this.actions = actions;
        this.gameDir = gameDir;
        this.version = version;
        ui = new Ui(ctx.getAssets());
        display = ctx.getSharedPreferences("display", Context.MODE_PRIVATE);
        input = ctx.getSharedPreferences("input", Context.MODE_PRIVATE);
        screen = GameFile.installed(gameDir) ? S_HOME : S_SETUP;
        setFocusable(true);
        setFocusableInTouchMode(true);
        setKeepScreenOn(false);
    }

    void toast(String s) {
        toast = s;
        toastUntil = SystemClock.uptimeMillis() + 2600;
    }

    void error(String title, String text) {
        modal = M_ERROR;
        modalTitle = title;
        modalText = text;
    }

    /** The picker returned a file (called on the UI thread with the check already done). */
    void fileChosen(String name, GameFile.Check c) {
        fileName = name;
        check = c;
        screen = S_SETUP;
    }

    // ---------------- input ----------------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        ui.touch(e.getActionMasked(), e.getX(), e.getY());
        invalidate();
        return true;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (ui.key(keyCode)) {
            invalidate();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    /** Back: closes a dialog, goes back a screen, or (on the first screen) leaves. */
    private void handleBack() {
        if (modal != M_NONE) modal = M_NONE;
        else if (screen == S_OPTIONS || screen == S_CONTROLS || screen == S_CREDITS) screen = S_HOME;
        else if (screen == S_WORK) jobCancel = true;
        else actions.quit();
    }

    // ---------------- frame ----------------

    @Override
    protected void onDraw(Canvas canvas) {
        ui.begin(canvas, getWidth(), getHeight());
        boolean back = ui.back;
        if (modal != M_NONE) {
            // the screen behind a dialog doesn't take input
            ui.inert = true;
            drawScreen();
            ui.inert = false;
            drawModal();
        } else {
            drawScreen();
        }
        drawToast();
        ui.end();
        if (back) handleBack();
        postInvalidateOnAnimation(); // the background moves
    }

    private void drawScreen() {
        switch (screen) {
            case S_SETUP: screenSetup(); break;
            case S_WORK: screenWork(); break;
            case S_HOME: screenHome(); break;
            case S_OPTIONS: screenOptions(); break;
            case S_CONTROLS: screenControls(); break;
            case S_CREDITS: screenCredits(); break;
            default: break;
        }
    }

    // ---------------- widgets ----------------

    boolean button(float x, float y, float w, float h, String label, int icon, int fill, float fsize) {
        int s = ui.widget(x, y, w, h);
        boolean hv = (s & 1) != 0;
        float o = ui.pressedIn(x, y, w, h) ? 2 : 0;
        ui.rect(x, y + 4, w, h, rgb(K_DEEP));
        ui.rect(x, y + o, w, h, rgb(K_DEEP));
        ui.rect(x + 3, y + o + 3, w - 6, h - 6, rgb(hv ? lighten(fill, 24) : fill));
        ui.rect(x + 3, y + o + 3, w - 6, (h - 6) * 0.45f, rgba(0xFFFFFF, 34)); // shine on the top half
        if (hv && ui.usingPad) focusRing(x, y + o, w, h);
        float tw = ui.textW(F_BOLDIT, fsize, label, 1) + (icon >= 0 ? 30 : 0);
        float tx = x + (w - tw) / 2, ty = y + o + (h - fsize * 1.25f) / 2;
        if (icon >= 0) {
            ui.icon(icon, tx + 10, y + o + h / 2, 18, rgb(hv ? K_SAND : 0xFFFFFF));
            tx += 30;
        }
        ui.outlined(F_BOLDIT, fsize, tx, ty, rgb(hv ? K_SAND : 0xFFFFFF), label, 1, 1.5f);
        return (s & 2) != 0;
    }

    boolean playButton(float x, float y, float w, float h, String label, float fsize, boolean enabled) {
        int s = enabled ? ui.widget(x, y, w, h) : 0;
        boolean hv = (s & 1) != 0;
        float o = enabled && ui.pressedIn(x, y, w, h) ? 3 : 0;
        ui.rect(x, y + 7, w, h, rgb(K_DEEP));
        ui.rect(x, y + o, w, h, rgb(K_DEEP));
        // orange to yellow, like the selected item in the game's menus
        int top = !enabled ? 0x4A5A9A : hv ? 0xFFF06A : 0xFFE23A;
        int bot = !enabled ? 0x3A4888 : hv ? 0xFFA640 : 0xFF8A00;
        float ih = h - 8;
        for (int i = 0; i < 8; i++) ui.rect(x + 4, y + o + 4 + ih * i / 8, w - 8, ih / 8 + 1, rgb(mix(top, bot, i / 7f)));
        if (hv && ui.usingPad) focusRing(x, y + o, w, h);
        float tw = ui.textW(F_SAIRA, fsize, label, 3);
        float tx = x + (w - tw) / 2, ty = y + o + (h - fsize * 1.18f) / 2;
        if (enabled) ui.outlined(F_SAIRA, fsize, tx, ty, rgb(0xFFFFFF), label, 3, 2.5f);
        else ui.text(F_SAIRA, fsize, tx, ty, rgb(0x22306A), label, 3);
        return (s & 2) != 0;
    }

    /** Controller focus: a blinking yellow frame. */
    private void focusRing(float x, float y, float w, float h) {
        long t = SystemClock.uptimeMillis();
        int a = 150 + (int) (105 * Math.abs(Math.sin(t / 260.0)));
        ui.rect(x - 4, y - 4, w + 8, 3, rgba(K_SAND, a));
        ui.rect(x - 4, y + h + 1, w + 8, 3, rgba(K_SAND, a));
        ui.rect(x - 4, y - 4, 3, h + 8, rgba(K_SAND, a));
        ui.rect(x + w + 1, y - 4, 3, h + 8, rgba(K_SAND, a));
    }

    boolean link(float x, float y, float size, String s) {
        float w = ui.textW(F_SEMI, size, s, 0);
        int st = ui.widget(x - 6, y - 6, w + 12, size * 1.4f + 12);
        boolean hv = (st & 1) != 0;
        int col = rgb(hv ? 0xFFE2A0 : K_SAND);
        ui.text(F_SEMI, size, x, y, col, s, 0);
        ui.rect(x, y + size * 1.22f, w, 1, col);
        return (st & 2) != 0;
    }

    /** A row with a label on the left and a value that changes when pressed. */
    boolean choice(float x, float y, float w, String label, String value) {
        int s = ui.widget(x, y, w, 40);
        boolean hv = (s & 1) != 0;
        ui.rect(x + 5, y + 5, w, 40, rgba(K_DEEP, 140));
        ui.rect(x, y, w, 40, rgba(K_DEEP, 228));
        if (hv) ui.rect(x, y, 4, 40, rgb(K_SAND));
        ui.text(F_SEMI, 16, x + 16, y + 10, rgb(0xFFFFFF), label, 0);
        float vw = ui.textW(F_BOLD, 16, value, 0);
        ui.text(F_BOLD, 16, x + w - 40 - vw, y + 10, rgb(K_SAND), value, 0);
        // little arrows, so it's clear it can be changed
        ui.text(F_BOLD, 16, x + w - 26, y + 10, rgb(hv ? K_SAND : K_MUTED), "\u25B6", 0);
        if (hv && ui.usingPad) focusRing(x, y, w, 40);
        return (s & 2) != 0;
    }

    // a big diagonal checkerboard in two light blues, scrolling slowly, between deep blue bands
    void background() {
        float W = ui.vw;
        float t = SystemClock.uptimeMillis() / 1000f;
        if (background != null) {
            // fill the screen, cropping the art if its shape differs (never stretched)
            float bw = background.getWidth(), bh = background.getHeight();
            float sc = Math.max(W / bw, 540f / bh);
            float dw = bw * sc, dh = bh * sc;
            ui.c.drawBitmap(background, new Rect(0, 0, (int) bw, (int) bh),
                    new RectF((W - dw) / 2, (540 - dh) / 2, (W + dw) / 2, (540 + dh) / 2), null);
        } else {
            ui.rect(0, 0, W, 540, rgb(K_CHECK_B));
            final float cs = 48;
            float off = (t * 14) % (cs * 2);
            for (int row = -2; row < 540 / cs + 3; row++) {
                for (int col = -2; col < W / cs + 3; col++) {
                    if (((row + col) & 1) == 0) continue;
                    float x = col * cs + off, y = row * cs + off * 0.5f;
                    // skewed squares give the slanted look
                    ui.quad(x, y, x + cs, y, x + cs - cs * 0.35f, y + cs, x - cs * 0.35f, y + cs, rgb(K_CHECK_A));
                }
            }
        }
        // bands top and bottom: deep blue with lighter stripes
        for (int band = 0; band < 2; band++) {
            float y0 = band == 0 ? 0 : 540 - 58, h = 58;
            ui.rect(0, y0, W, h, rgb(K_BG));
            for (int i = 0; i < 5; i++) ui.rect(0, y0 + 6 + i * 11, W, 3, rgba(0x3C64E0, 150));
            ui.rect(0, band == 0 ? y0 + h : y0 - 4, W, 4, rgb(K_DEEP));
        }
    }

    // a deep blue panel for text over the checkerboard
    void panel(float x, float y, float w, float h) {
        ui.rect(x + 5, y + 6, w, h, rgba(K_DEEP, 150));
        ui.rect(x, y, w, h, rgba(K_DEEP, 225));
        ui.rect(x, y, w, 3, rgb(K_SAND));
    }

    // "SONIC UNLEASHED" in yellow outlined lettering + an "ANDROID" tag (plain lettering, not the game's logo)
    void title(float x, float y, float size) {
        String t = "SONIC UNLEASHED";
        float w = ui.textW(F_SAIRA, size, t, 3);
        ui.outlined(F_SAIRA, size, x, y, rgb(0xFFE23A), t, 3, size / 18);
        // orange lower half of the letters
        ui.clip(x - 4, y + size * 0.62f, w + 8, size);
        ui.text(F_SAIRA, size, x, y, rgb(0xFF9A00), t, 3);
        ui.noclip();
        String tag = "ANDROID";
        float ts = size * 0.46f;
        float pw = ui.textW(F_SAIRA, ts, tag, 1);
        float bx = x + w + 16, bw = pw + size * 0.5f, bh = size * 0.8f, by = y + size * 0.22f;
        ui.rect(bx - 3, by - 3, bw + 6, bh + 6, rgb(K_DEEP));
        ui.rect(bx, by, bw, bh, rgb(K_BTN));
        ui.outlined(F_SAIRA, ts, bx + (bw - pw) / 2, by + (bh - ts * 1.18f) / 2, rgb(0xFFFFFF), tag, 1, size / 30);
    }

    /** Right edge for right-aligned layouts (wide phones get more room in the middle). */
    float right() {
        return ui.vw - 36;
    }

    // ---------------- screens ----------------

    void screenSetup() {
        background();
        title(36, 74, 46);
        panel(28, 146, 450, 250);
        ui.outlined(F_BOLDIT, 18, 44, 158, rgb(K_SAND), "SET UP THE ANDROID VERSION", 1, 1.5f);
        String[] k = {"SPACE", "INTERNET", "SETUP TIME"};
        String[] v = {"About 2 MB", "Not needed", "A few seconds"};
        for (int i = 0; i < 3; i++) {
            ui.text(F_REG, 14, 44, 196 + i * 24, rgb(K_MUTED), k[i], 1);
            ui.text(F_REG, 14, 44 + 120, 196 + i * 24, rgb(K_TEXT2), v[i], 0);
        }
        ui.textWrap(F_REG, 14, 44, 278, 420, 20, rgb(K_TEXT2),
                "The game runs from the verified Sonic Unleashed (Java) decompilation. Its graphics, music "
                        + "and levels come from your own copy of the Java game (version 1.2.9, English, 176x220): "
                        + "its .jar file.",
                1);

        float rw = 400, rx = right() - rw, dy = 74;
        panel(rx - 12, dy - 12, rw + 24, 300);
        int dash = rgb(0x4C7CE8);
        for (float t = 0; t < rw; t += 14) {
            ui.rect(rx + t, dy, 8, 3, dash);
            ui.rect(rx + t, dy + 137, 8, 3, dash);
        }
        for (float t = 0; t < 140; t += 14) {
            ui.rect(rx, dy + t, 3, 8, dash);
            ui.rect(rx + rw - 3, dy + t, 3, 8, dash);
        }
        ui.icon(IC_FILE, rx + rw / 2, dy + 32, 30, rgb(0xA8E1F2));
        String dz = "Your Sonic Unleashed .jar file";
        ui.text(F_SEMI, 15, rx + (rw - ui.textW(F_SEMI, 15, dz, 0)) / 2, dy + 54, rgb(0xFFFFFF), dz, 0);
        if (button(rx + rw / 2 - 95, dy + 84, 190, 40, fileName == null ? "CHOOSE FILE\u2026" : "CHOOSE ANOTHER\u2026",
                -1, K_BTN, 15)) {
            actions.chooseGameFile();
        }
        float cy = dy + 140 + 14;
        if (check != null) {
            ui.rect(rx, cy, rw, 64, rgb(check.ok ? 0x0E3A33 : 0x3E1418));
            ui.icon(check.ok ? IC_CHECK : IC_CLOSE, rx + 26, cy + 32, 22, rgb(check.ok ? K_GREEN : 0xFF8A7A));
            ui.clip(rx + 48, cy, rw - 56, 64);
            ui.text(F_SEMI, 15, rx + 48, cy + 8, rgb(0xFFFFFF), fileName == null ? "" : fileName, 0);
            ui.noclip();
            ui.textWrap(F_REG, 12, rx + 48, cy + 30, rw - 60, 15, rgb(check.ok ? 0xA6E8C8 : 0xFFB8B0), check.message, 0);
        }
        boolean can = check != null && check.ok;
        if (playButton(right() - 250, 404, 250, 62, "INSTALL", 38, can)) startInstall();
    }

    void startInstall() {
        jobStep = 0;
        jobFrac = 0;
        jobDone = 0;
        jobCancel = false;
        jobError = "";
        jobStatus = "";
        jobStarted = SystemClock.uptimeMillis();
        screen = S_WORK;
        final GameFile.Check c = check;
        new Thread(() -> {
            String err = GameFile.install(c, gameDir, new GameFile.Progress() {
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
        }, "install").start();
    }

    void screenWork() {
        background();
        title(36, 70, 30);
        panel(24, 118, 668, 352);
        int done = jobDone, step = jobStep;
        double frac = jobFrac;
        String t = done == -1 ? "SOMETHING WENT WRONG" : "UNPACKING THE GAME\u2026";
        ui.outlined(F_BOLDIT, 26, 36, 126, rgb(K_SAND), t, 0.5f, 2);
        String pct = (int) (frac * 100 + 0.5) + "%";
        ui.text(F_REG, 14, 36, 166, rgb(K_TEXT2), done == -1 ? "Stopped" : jobStatus, 0);
        ui.text(F_REG, 14, 36 + 640 - ui.textW(F_REG, 14, pct, 0), 166, rgb(K_TEXT2), pct, 0);
        ui.rect(36, 188, 640, 18, rgb(0x050A30));
        if (frac > 0) ui.rect(38, 190, 636 * (float) frac, 14, rgb(done == -1 ? 0x8A3A40 : K_SAND));
        for (int i = 0; i < GameFile.STEPS.length; i++) {
            float y = 230 + i * 32;
            boolean isDone = i < step || done == 1;
            boolean isCur = i == step && !isDone;
            if (isDone) {
                ui.icon(IC_CHECK, 45, y + 10, 18, rgb(K_GREEN));
                ui.text(F_REG, 15, 64, y, rgb(0xB8F0C8), GameFile.STEPS[i], 0);
            } else if (isCur) {
                int cc = done == -1 ? 0xFF8A7A : K_SAND;
                if (done == -1) ui.icon(IC_CLOSE, 45, y + 10, 16, rgb(cc));
                else {
                    float a = SystemClock.uptimeMillis() / 160f;
                    for (int kk = 0; kk < 8; kk++) {
                        float aa = a + kk * 0.785f;
                        ui.rect(45 + 6 * (float) Math.cos(aa) - 1.5f, y + 10 + 6 * (float) Math.sin(aa) - 1.5f, 3, 3,
                                rgba(cc, 60 + kk * 24));
                    }
                }
                ui.text(F_SEMI, 15, 64, y, rgb(0xFFFFFF), GameFile.STEPS[i], 0);
            } else {
                ui.text(F_REG, 15, 64, y, rgb(0x8FA8E8), GameFile.STEPS[i], 0);
            }
        }
        float by = 422;
        if (done == -1) {
            ui.textWrap(F_REG, 14, 36, 370, 640, 18, rgb(0xFFB8B0), jobError, 1);
            if (button(right() - 140, by, 140, 44, "BACK", IC_BACK, K_CORAL, 15)) screen = S_SETUP;
            return;
        }
        if (done == -2) {
            screen = GameFile.installed(gameDir) ? S_HOME : S_SETUP;
            toast("Cancelled");
            return;
        }
        if (done == 1) {
            screen = S_HOME;
            check = null;
            fileName = null;
            toast("Ready. Have fun!");
            return;
        }
        if (!jobCancel && button(right() - 140, by, 140, 44, "CANCEL", -1, K_CORAL, 15)) jobCancel = true;
    }

    void screenHome() {
        background();
        title(36, 84, 62);
        panel(36, 178, 500, 48);
        ui.text(F_SEMI, 15, 52, 186, rgb(K_TEXT2), "ANDROID VERSION \u00B7 BUILT FROM YOUR GAME FILE", 2);
        ui.text(F_REG, 13, 52, 206, rgb(K_MUTED), "PORT " + version, 1);

        float x = right() - 300, y = 120;
        if (playButton(x, y, 300, 76, "PLAY", 48, true)) actions.play();
        if (button(x, y + 100, 300, 48, "OPTIONS", IC_GEAR, K_BTN, 17)) screen = S_OPTIONS;
        if (button(x, y + 160, 145, 48, "CONTROLS", IC_PAD, K_BTN, 16)) screen = S_CONTROLS;
        if (button(x + 155, y + 160, 145, 48, "CREDITS", IC_INFO, K_BTN, 16)) screen = S_CREDITS;
        panel(x - 10, y + 222, 190, 30);
        if (link(x, y + 228, 14, "Forget my game data")) modal = M_FORGET;

        panel(36, 360, 540, 98);
        ui.outlined(F_BOLDIT, 15, 52, 370, rgb(K_SAND), "CREDITS", 2, 1);
        ui.textWrap(F_REG, 13, 52, 394, 510, 18, rgb(K_TEXT2),
                "Sonic Unleashed (Java) \u00A9 Gameloft. Sonic the Hedgehog \u00A9 SEGA. Runs on the "
                        + "AI-Decomps-or-Ports decompilation. Made with the help of AI (Claude by Anthropic, "
                        + "ChatGPT by OpenAI). Not affiliated with Gameloft or SEGA.",
                1);
    }

    // options: [label, prefs, key, values..., labels...]
    void screenOptions() {
        background();
        title(36, 70, 30);
        ui.outlined(F_BOLDIT, 26, right() - ui.textW(F_BOLDIT, 26, "OPTIONS", 0.5f), 74, rgb(K_SAND), "OPTIONS", 0.5f, 2);
        float x = 36, w = Math.min(640, ui.vw - 72), y = 128;
        ui.outlined(F_BOLDIT, 14, x, y, rgb(K_SAND), "DISPLAY", 2, 1);
        y += 26;
        String scaling = display.getString("scaling", "sharp");
        if (choice(x, y, w, "Scaling", "sharp".equals(scaling) ? "Sharp pixels" : "Smooth")) {
            display.edit().putString("scaling", "sharp".equals(scaling) ? "smooth" : "sharp").commit();
        }
        y += 48;
        boolean wide = display.getInt("width", 176) > 176;
        if (choice(x, y, w, "Widescreen", wide ? "On" : "Off (original 176x220)")) {
            display.edit().putInt("width", wide ? 176 : widescreenWidth()).commit();
        }
        y += 60;
        ui.outlined(F_BOLDIT, 14, x, y, rgb(K_SAND), "TOUCH CONTROLS", 2, 1);
        y += 26;
        String touch = input.getString("touch", "auto");
        String tl = "on".equals(touch) ? "Always" : "off".equals(touch) ? "Never" : "When no controller is connected";
        if (choice(x, y, w, "Show touch controls", tl)) {
            input.edit().putString("touch", "auto".equals(touch) ? "on" : "on".equals(touch) ? "off" : "auto").commit();
        }
        y += 48;
        int op = input.getInt("touch_opacity", 70);
        if (choice(x, y, w, "Touch controls opacity", op + "%")) {
            input.edit().putInt("touch_opacity", op >= 100 ? 30 : op + 10).commit();
        }
        y += 48;
        boolean vib = input.getBoolean("vibrate", true);
        if (choice(x, y, w, "Vibrate on button press", vib ? "On" : "Off")) input.edit().putBoolean("vibrate", !vib).commit();
        if (button(right() - 140, 432, 140, 44, "BACK", IC_BACK, K_BTN, 15)) screen = S_HOME;
    }

    /** The game width that fills this phone at 220 lines high (even, between 176 and 489). */
    int widescreenWidth() {
        float aspect = getWidth() / (float) Math.max(1, getHeight());
        int w = Math.round(220 * aspect) & ~1;
        return Math.max(176, Math.min(489, w));
    }

    void screenControls() {
        background();
        title(36, 70, 30);
        ui.outlined(F_BOLDIT, 26, right() - ui.textW(F_BOLDIT, 26, "CONTROLS", 0.5f), 74, rgb(K_SAND), "CONTROLS", 0.5f, 2);
        String[][] keys = {
            {"Move", "D-pad, left stick, or touch D-pad"},
            {"Jump / OK", "A (or touch JUMP)"},
            {"Pause / menu", "Start"},
            {"Back", "Select, B on menus, or the phone's Back"},
            {"Back to this launcher", "Press Back twice"},
            {"Controllers", "Retroid buttons and Bluetooth controllers work by themselves"},
        };
        float w = Math.min(820, ui.vw - 72);
        for (int i = 0; i < keys.length; i++) {
            float y = 128 + i * 44;
            ui.rect(41, y + 5, w, 36, rgba(K_DEEP, 140));
            ui.rect(36, y, w, 36, rgba(K_DEEP, 228));
            ui.text(F_SEMI, 16, 50, y + 8, rgb(0xFFFFFF), keys[i][0], 0);
            ui.text(F_BOLD, 16, 300, y + 8, rgb(K_SAND), keys[i][1], 0);
        }
        if (button(right() - 140, 432, 140, 44, "BACK", IC_BACK, K_BTN, 15)) screen = S_HOME;
    }

    void screenCredits() {
        background();
        title(36, 70, 30);
        ui.outlined(F_BOLDIT, 26, right() - ui.textW(F_BOLDIT, 26, "CREDITS", 0.5f), 74, rgb(K_SAND), "CREDITS", 0.5f, 2);
        float w = Math.min(860, ui.vw - 72);
        panel(36, 124, w, 300);
        String[][] rows = {
            {"ORIGINAL GAME", "Sonic Unleashed (Java, 2009) by Gameloft. Sonic the Hedgehog and Sonic Unleashed \u00A9 SEGA."},
            {"DECOMPILATION", "AI-Decomps-or-Ports/Java-Unleashed-Decomp: the game's code rebuilt and checked against the original."},
            {"THIS PORT", "Made for personal use with the help of AI: Claude (Anthropic) wrote most of the code, ChatGPT (OpenAI) helped with reviews and documentation."},
            {"FONTS", "Chakra Petch (Cadson Demak) and Saira Condensed (Omnibus-Type), SIL Open Font License 1.1."},
            {"DATA", "Your game's graphics, music and levels stay on this phone and are never shared."},
        };
        float y = 138;
        for (String[] r : rows) {
            ui.outlined(F_BOLDIT, 14, 52, y, rgb(K_SAND), r[0], 2, 1);
            y += 22;
            y += ui.textWrap(F_REG, 14, 52, y, w - 32, 18, rgb(K_TEXT2), r[1], 0.5f) + 8;
        }
        ui.text(F_REG, 13, 52, y + 2, rgb(K_MUTED), "Not affiliated with or endorsed by Gameloft or SEGA. Not for sale.", 0);
        if (button(right() - 140, 432, 140, 44, "BACK", IC_BACK, K_BTN, 15)) screen = S_HOME;
    }

    void drawModal() {
        ui.rect(0, 0, ui.vw, 540, rgba(K_DEEP, 170));
        float w = 540, h = modal == M_FORGET ? 230 : 210, x = (ui.vw - w) / 2, y = (540 - h) / 2;
        ui.rect(x, y + 6, w, h, rgb(K_DEEP));
        ui.rect(x, y, w, h, rgb(K_PANEL));
        if (modal == M_FORGET) {
            ui.outlined(F_BOLDIT, 22, x + 24, y + 20, rgb(0xFFFFFF), "FORGET THE GAME DATA?", 0, 1.5f);
            ui.textWrap(F_REG, 14, x + 24, y + 62, w - 48, 19, rgb(K_TEXT2),
                    "This removes the game's graphics, music and levels from this phone. Your saves are kept. "
                            + "To play again, choose your game file again.",
                    0);
            if (button(x + w - 24 - 150 - 20 - 120, y + h - 24 - 44, 120, 44, "CANCEL", -1, K_BTN, 15)) modal = M_NONE;
            if (button(x + w - 24 - 150, y + h - 24 - 44, 150, 44, "FORGET", IC_TRASH, K_CORAL, 15)) {
                modal = M_NONE;
                GameFile.deleteTree(gameDir);
                screen = S_SETUP;
                toast("Game data removed");
            }
        } else {
            ui.outlined(F_BOLDIT, 22, x + 24, y + 20, rgb(0xFFFFFF), modalTitle, 0, 1.5f);
            ui.textWrap(F_REG, 14, x + 24, y + 64, w - 48, 19, rgb(K_TEXT2), modalText, 0);
            if (button(x + w - 24 - 100, y + h - 24 - 44, 100, 44, "OK", -1, K_BTN, 15)) modal = M_NONE;
        }
    }

    void drawToast() {
        if (toast.isEmpty() || SystemClock.uptimeMillis() > toastUntil) return;
        float tw = ui.textW(F_BOLDIT, 16, toast, 0.5f);
        float x = (ui.vw - tw - 40) / 2, y = 420;
        ui.rect(x, y, tw + 40, 40, rgb(K_DEEP));
        ui.text(F_BOLDIT, 16, x + 20, y + 10, rgb(K_SAND), toast, 0.5f);
    }
}
