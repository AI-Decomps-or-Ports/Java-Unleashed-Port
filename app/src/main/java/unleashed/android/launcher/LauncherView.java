package unleashed.android.launcher;

import static unleashed.android.launcher.Ui.*;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import unleashed.android.BuildConfig;

/**
 * The launcher's screens, in the look of the game's own menus: azure bars and buttons with a navy
 * outline, pale cyan panels, a yellow frame on the selected button, pixel lettering, over a night
 * sky with a bolt of light. Drawn at half resolution and scaled up with sharp pixels.
 * Screens: first-run AI disclosure, set up (choose your game file), unpacking, home, options,
 * controls, credits.
 */
final class LauncherView extends View {
    interface Actions {
        void chooseGameFile();

        void play();

        void quit();

        /** Opens the touch controls' layout editor. */
        void editTouchLayout();

        /** Opens the stage editor (docs/EDITOR.md). */
        default void openEditor() {}

        /** Launcher music should start or stop (setting changed, game data installed or removed). */
        void musicChanged();

        /** Extras sound test: plays track {@code track} of the game's sounds; -1 goes back to the launcher music. */
        default void playTrack(int track) {}

        /** Extras sound test: the track playing now, or -1. */
        default int playingTrack() {
            return -1;
        }
    }

    static final int S_SETUP = 0, S_WORK = 1, S_HOME = 2, S_OPTIONS = 3, S_CONTROLS = 4, S_CREDITS = 5;
    /** Extras (docs/EXTRAS.md): the EXTRAS screen and its sound test (LauncherExtras). */
    static final int S_EXTRAS = 6, S_SOUND_TEST = 7;
    static final int S_DISCLOSURE = 8;
    static final int M_NONE = 0, M_FORGET = 1, M_ERROR = 2;

    final Ui ui;
    final Actions actions;
    final File gameDir;
    final SharedPreferences display, input, launcher, enhance;
    final String version;

    int screen;
    private boolean disclosureFromCredits;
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

    /** The EXTRAS screen and its sound test (docs/EXTRAS.md). */
    final LauncherExtras extras;

    /** Gameplay footage or art for the background; null = the drawn night sky. */
    Bitmap background;

    // the half-resolution picture everything is drawn into, then scaled up with sharp pixels
    private Bitmap frame;
    private Canvas frameCanvas;
    private final Paint blit = new Paint();

    LauncherView(Context ctx, Actions actions, File gameDir, String version) {
        super(ctx);
        this.actions = actions;
        this.gameDir = gameDir;
        this.version = version;
        ui = new Ui(ctx.getAssets());
        display = ctx.getSharedPreferences("display", Context.MODE_PRIVATE);
        input = ctx.getSharedPreferences("input", Context.MODE_PRIVATE);
        launcher = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE);
        enhance = ctx.getSharedPreferences("enhance", Context.MODE_PRIVATE);
        screen = launcher.getBoolean(AiDisclosure.ACKNOWLEDGED, false)
                ? initialMenu() : S_DISCLOSURE;
        setFocusable(true);
        setFocusableInTouchMode(true);
        blit.setFilterBitmap(false);
        extras = new LauncherExtras(this, ctx.getSharedPreferences(unleashed.android.ExtrasSettings.FILE, Context.MODE_PRIVATE));
    }

    private int initialMenu() {
        return GameFile.installed(gameDir) ? S_HOME : S_SETUP;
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
        else if (screen == S_DISCLOSURE) leaveDisclosure();
        else if (screen == S_OPTIONS || screen == S_CONTROLS || screen == S_CREDITS) screen = S_HOME;
        else if (screen == S_EXTRAS || screen == S_SOUND_TEST) extras.back();
        else if (screen == S_WORK) jobCancel = true;
        else actions.quit();
    }

    // ---------------- frame ----------------

    @Override
    protected void onDraw(Canvas canvas) {
        int vh = getHeight(), vwPx = getWidth();
        if (vh <= 0 || vwPx <= 0) return;
        int fh = 270, fw = Math.max(1, Math.round(270f * vwPx / vh));
        if (frame == null || frame.getWidth() != fw || frame.getHeight() != fh) {
            frame = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888);
            frameCanvas = new Canvas(frame);
        }
        ui.begin(frameCanvas, fw, fh, vh);
        boolean back = ui.back;
        if (modal != M_NONE) {
            ui.inert = true; // the screen behind a dialog doesn't take input
            drawScreen();
            ui.inert = false;
            drawModal();
        } else {
            drawScreen();
        }
        drawToast();
        ui.end();
        canvas.drawBitmap(frame, new Rect(0, 0, fw, fh), new Rect(0, 0, vwPx, vh), blit);
        if (back) handleBack();
        postInvalidateOnAnimation(); // the background moves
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
            case S_EXTRAS: extras.screenExtras(); break;
            case S_SOUND_TEST: extras.screenSoundTest(); break;
            default: break;
        }
    }

    // ---------------- the game's menu pieces ----------------

    /** Night sky: deep indigo to violet, a flickering bolt of light in the middle, drifting sparks. */
    void background() {
        float W = ui.vw;
        long now = SystemClock.uptimeMillis();
        if (background != null) {
            float bw = background.getWidth(), bh = background.getHeight();
            float sc = Math.max(W / bw, 540f / bh);
            float dw = bw * sc, dh = bh * sc;
            ui.c.drawBitmap(background, new Rect(0, 0, (int) bw, (int) bh),
                    new RectF((W - dw) / 2, (540 - dh) / 2, (W + dw) / 2, (540 + dh) / 2), null);
            return;
        }
        int[] sky = {K_NIGHT, 0x0A0C5A, 0x1A1080, K_VIOLET, 0x3A1CA0, K_VIOLET2, 0x3A1CA0, K_VIOLET, 0x1A1080};
        float bandH = 540f / sky.length;
        for (int i = 0; i < sky.length; i++) ui.rect(0, i * bandH, W, bandH + 2, rgb(sky[i]));
        // a column of light down the middle with ragged, flickering edges (like the title screen's)
        float cx = W * 0.5f;
        int seed = (int) (now / 110);
        for (int k = 1; k <= 4; k++) ui.rect(cx - 50 * k, 0, 100 * k, 540, rgba(K_LILAC, 12));
        for (float y = 0; y < 540; y += 12) {
            int j = (int) (y / 12);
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
            float sy = 540 - ((now / 1000f * sp + hash(i, 11) % 540) % 600);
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

    /**
     * An azure bar like the game's: navy outline, light top edge, darker lower band. The ends can be
     * cut at 45 degrees ({@code cutL}, {@code cutR}: 0 = square, else the cut's width).
     */
    void bar(float x, float y, float w, float h, float cutL, float cutR) {
        ui.quad(x + cutL - 2, y - 2, x + w + 2, y - 2, x + w - cutR + 2, y + h + 2, x - 2, y + h + 2, rgb(K_NAVY));
        ui.quad(x + cutL, y, x + w, y, x + w - cutR, y + h, x, y + h, rgb(K_AZURE));
        float k = h * 0.62f; // lower band
        ui.quad(x + cutL * (1 - 0.62f), y + k, x + w - cutR * 0.62f, y + k, x + w - cutR, y + h, x, y + h, rgb(K_AZURE_DK));
        ui.quad(x + cutL, y, x + w, y, x + w - cutR * 2f / h, y + 2, x + cutL - cutL * 2f / h, y + 2, rgb(0xA9D6FD));
    }

    /** The header across the top: the game's name on the left, the screen's name on the right. */
    void header(String name) {
        float W = ui.vw;
        bar(-10, 10, W * 0.62f, 52, 0, 40);
        bar(W * 0.62f - 26, 10, W * 0.38f + 40, 34, 0, 0);
        ui.outlined(F_BOLD, 32, 28, 18, rgb(K_TEXT_Y), "SONIC UNLEASHED", 2, 2, 0x000000);
        if (name != null) {
            float tw = ui.textW(F_BOLD, 16, name, 1);
            ui.outlined(F_BOLD, 16, W - 32 - tw, 18, rgb(0xFFFFFF), name, 1, 2, K_NAVY);
        }
    }

    /**
     * The bottom bar with the phone's two soft keys, like the game's SELECT tab: tapping a label
     * works like pressing that key. Returns 1 if the left one was tapped, 2 for the right one.
     */
    int softKeys(String left, String right) {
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
        return r;
    }

    /** A pale cyan panel between two azure strips, like the game's "DO YOU WANT SOUND?" box. */
    void panel(float x, float y, float w, float h) {
        ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        ui.rect(x, y, w, h, rgb(K_PALE));
        // top strip with a step down on the left, bottom strip with a step up on the right
        bar(x, y, w, 18, 0, 0);
        ui.quad(x, y + 18, x + w * 0.18f, y + 18, x + w * 0.18f - 12, y + 30, x, y + 30, rgb(K_AZURE));
        ui.rect(x, y + 30, w * 0.18f - 12, 2, rgb(K_NAVY));
        bar(x, y + h - 18, w, 18, 0, 0);
        ui.quad(x + w * 0.82f + 12, y + h - 30, x + w, y + h - 30, x + w, y + h - 18, x + w * 0.82f, y + h - 18, rgb(K_AZURE));
        ui.rect(x + w * 0.82f + 12, y + h - 32, w * 0.18f - 12, 2, rgb(K_NAVY));
    }

    /** A heading in yellow with a black outline (the game's prompts). */
    void heading(float x, float y, String s) {
        ui.outlined(F_BOLD, 16, x, y, rgb(K_TEXT_Y), s, 0.5f, 2, 0x000000);
    }

    /** A centred heading. */
    void headingC(float cx, float y, String s) {
        heading(cx - ui.textW(F_BOLD, 16, s, 0.5f) / 2, y, s);
    }

    /**
     * A menu button like the game's: azure with a light bevel and navy outline; the selected one
     * (touched, or chosen with the controller) gets the game's thick navy-and-yellow frame.
     */
    boolean button(float x, float y, float w, float h, String label) {
        return button(x, y, w, h, label, true, false);
    }

    boolean button(float x, float y, float w, float h, String label, boolean enabled, boolean big) {
        int s = enabled ? ui.widget(x, y, w, h) : 0;
        boolean sel = (s & 1) != 0;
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

    /** The game's little up and down arrows above and below a menu. */
    void menuArrows(float cx, float top, float bottom) {
        ui.quad(cx, top - 18, cx + 16, top - 2, cx + 16, top - 2, cx - 16, top - 2, rgb(K_AZURE));
        ui.quad(cx - 16, bottom + 2, cx + 16, bottom + 2, cx, bottom + 18, cx, bottom + 18, rgb(K_AZURE));
    }

    /** A settings row: an azure bar with the setting's name and its value; pressing changes it. */
    boolean choice(float x, float y, float w, String label, String value) {
        int s = ui.widget(x, y, w, 40);
        boolean sel = (s & 1) != 0;
        if (sel) ui.rect(x - 6, y - 6, w + 12, 52, rgb(K_YELLOW));
        ui.rect(x - 2, y - 2, w + 4, 44, rgb(K_NAVY));
        ui.rect(x, y, w, 40, rgb(K_AZURE));
        ui.rect(x, y + 28, w, 12, rgb(K_AZURE_DK));
        ui.outlined(F_BOLD, 16, x + 16, y + 10, rgb(0xFFFFFF), label, 1, 2, K_NAVY);
        float vw = ui.textW(F_BOLD, 16, value, 1);
        ui.outlined(F_BOLD, 16, x + w - 44 - vw, y + 10, rgb(K_TEXT_Y), value, 1, 2, K_NAVY);
        ui.quad(x + w - 30, y + 10, x + w - 14, y + 20, x + w - 14, y + 20, x + w - 30, y + 30, rgb(sel ? K_TEXT_Y : 0xFFFFFF));
        return (s & 2) != 0;
    }

    /** Body text on a pale panel (navy). */
    float body(float x, float y, float w, String s) {
        return ui.textWrap(F_REG, 16, x, y, w, 22, rgb(K_INK), s, 0);
    }

    /** Right edge for right-aligned layouts (wide phones get more room in the middle). */
    float right() {
        return ui.vw - 36;
    }

    // ---------------- screens ----------------

    /** Show the same notice on first launch and again from Credits. */
    private void screenDisclosure() {
        background();
        header("AI DISCLOSURE");
        float w = Math.min(840, ui.vw - 60), x = (ui.vw - w) / 2;
        panel(x, 82, w, 390);
        headingC(ui.vw / 2, 124, AiDisclosure.TITLE);
        String[] paragraphs = {AiDisclosure.DEVELOPMENT, AiDisclosure.SHOWCASE, AiDisclosure.YOUR_COPY};
        float bodyW = w - 64, size = 18, lineH = 24, gap = 12;
        // Fit all three paragraphs above the action button on both 16:9 and wider screens.
        // Narrower windows use the same words at a smaller size, rather than hiding any notice.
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

        // This is the first widget; it can be activated by A/Enter immediately after the screen draws.
        if (ui.focus < 0) ui.focus = 0;
        float bw = Math.min(280, w - 40);
        boolean reviewing = disclosureFromCredits;
        String label = reviewing ? "BACK TO CREDITS" : "CONTINUE";
        if (button((ui.vw - bw) / 2, 406, bw, 46, label) && !ui.back) {
            if (reviewing) leaveDisclosure();
            else if (launcher.edit().putBoolean(AiDisclosure.ACKNOWLEDGED, true).commit()) {
                screen = initialMenu();
            } else {
                toast("COULDN'T SAVE PREFERENCE");
            }
        }
        if (softKeys(null, reviewing ? null : "EXIT") == 2) leaveDisclosure();
    }

    private float disclosureHeight(String[] paragraphs, float width, float size, float lineH, float gap) {
        float height = -gap;
        for (String text : paragraphs) height += ui.textLines(F_REG, size, width, text, 0) * lineH + gap;
        return height;
    }

    /** Back from the first-run notice exits without recording an acknowledgment. */
    private void leaveDisclosure() {
        if (disclosureFromCredits) {
            disclosureFromCredits = false;
            screen = S_CREDITS;
        } else {
            actions.quit();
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
        if (button(bx, ty + 10, bw, 48, fileName == null ? "CHOOSE FILE" : "CHOOSE ANOTHER")) actions.chooseGameFile();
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
        if (sk == 2) actions.quit();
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
        header("LOADING");
        int done = jobDone, step = jobStep;
        double frac = jobFrac;
        float w = Math.min(760, ui.vw - 80), x = (ui.vw - w) / 2, y = 82;
        panel(x, y, w, 390);
        headingC(ui.vw / 2, y + 44, done == -1 ? "SOMETHING WENT WRONG" : "UNPACKING THE GAME...");
        // the game's loading bar: pink in a navy frame, with the percentage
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
                float a = SystemClock.uptimeMillis() / 160f;
                for (int k = 0; k < 8; k++) {
                    float aa = a + k * 0.785f;
                    ui.rect(bx + 10 + 8 * (float) Math.cos(aa) - 2, ry + 9 + 8 * (float) Math.sin(aa) - 2, 4, 4,
                            rgba(K_AZURE, 60 + k * 24));
                }
            }
            ui.text(isCur ? F_BOLD : F_REG, 16, bx + 34, ry, rgb(col), GameFile.STEPS[i].toUpperCase(), 1);
        }
        if (done == -1) {
            ui.textWrap(F_REG, 16, bx, by + 210, bw, 22, rgb(0xA01818), jobError, 1);
            if (softKeys(null, "BACK") == 2) screen = S_SETUP;
            return;
        }
        if (done == -2) {
            screen = GameFile.installed(gameDir) ? S_HOME : S_SETUP;
            toast("CANCELLED");
            return;
        }
        if (done == 1) {
            screen = S_HOME;
            check = null;
            fileName = null;
            toast("READY. HAVE FUN!");
            actions.musicChanged();
            return;
        }
        if (softKeys(null, jobCancel ? null : "CANCEL") == 2) jobCancel = true;
    }

    void screenHome() {
        background();
        header("MAIN MENU");
        // the menu on the right, like the game's main menu
        float bw = 360, bh = 48, gap = 13, x = right() - bw - 20, y = 100;
        menuArrows(x + bw / 2, y - 10, y + 6 * (bh + gap) - gap + 10);
        if (button(x, y, bw, bh, "PLAY", true, true)) actions.play();
        if (button(x, y + (bh + gap), bw, bh, "OPTIONS")) screen = S_OPTIONS;
        if (button(x, y + 2 * (bh + gap), bw, bh, "EXTRAS")) screen = S_EXTRAS;
        if (button(x, y + 3 * (bh + gap), bw, bh, "STAGE EDITOR")) actions.openEditor();
        if (button(x, y + 4 * (bh + gap), bw, bh, "CONTROLS")) screen = S_CONTROLS;
        if (button(x, y + 5 * (bh + gap), bw, bh, "CREDITS")) screen = S_CREDITS;
        // what's installed, on the left
        float pw = Math.min(520, x - 80);
        if (pw > 300) {
            panel(36, 96, pw, 300);
            heading(60, 140, "READY TO PLAY");
            float ty = 176;
            ty += body(60, ty, pw - 48, "Built from your game file (1.2.9, English, 176x220).");
            ty += body(60, ty + 6, pw - 48, "Port " + version + " for Android, with controller and touch controls.") + 6;
            ty += body(60, ty + 6, pw - 48, "Sonic Unleashed (Java) by Gameloft. Sonic (c) SEGA. Made with the help of AI.");
        }
        int sk = softKeys("SELECT", "EXIT");
        if (sk == 1) actions.play();
        if (sk == 2) actions.quit();
        if (pw > 300) {
            float lw = ui.textW(F_BOLD, 16, "FORGET MY GAME DATA", 1);
            int s = ui.widget(60, 352, lw, 26);
            ui.text(F_BOLD, 16, 60, 354, rgb((s & 1) != 0 ? 0xE83070 : K_AZURE_DK2), "FORGET MY GAME DATA", 1);
            ui.rect(60, 374, lw, 2, rgb((s & 1) != 0 ? 0xE83070 : K_AZURE_DK2));
            if ((s & 2) != 0) modal = M_FORGET;
        }
    }

    void screenOptions() {
        background();
        header("OPTIONS");
        float w = Math.min(820, ui.vw - 80), x = (ui.vw - w) / 2, y = 82;
        panel(x, y, w, 404);
        float rx = x + 30, rw = w - 60, ry = y + 40;
        heading(rx, ry, "DISPLAY");
        ry += 28;
        // Sharp (nearest) -> Smooth (pixel-art upscaler) -> Soft (bilinear) -> Sharp.
        String scaling = display.getString("scaling", "sharp");
        boolean up = "upscale".equals(scaling), soft = "smooth".equals(scaling);
        if (choice(rx, ry, rw, "SCALING", up ? "SMOOTH" : soft ? "SOFT" : "SHARP PIXELS")) {
            display.edit().putString("scaling", up ? "smooth" : soft ? "sharp" : "upscale").commit();
        }
        ry += 46;
        boolean wide = display.getInt("width", 176) > 176;
        float dh = (rw - 20) / 2;
        if (choice(rx, ry, dh, "WIDESCREEN", wide ? "ON" : "OFF")) {
            display.edit().putInt("width", wide ? 176 : widescreenWidth()).commit();
        }
        int fps = display.getInt("fps", 60);
        if (choice(rx + dh + 20, ry, dh, "FRAME RATE", fps <= 0 ? "ORIGINAL" : fps >= 100 ? "120 FPS" : "60 FPS")) {
            display.edit().putInt("fps", fps <= 0 ? 60 : fps < 100 ? 120 : 0).commit();
        }
        ry += 52;
        heading(rx, ry, "TOUCH CONTROLS");
        ry += 28;
        String touch = input.getString("touch", "auto");
        String tl = "on".equals(touch) ? "ALWAYS" : "off".equals(touch) ? "NEVER" : "AUTO";
        float third = (rw - 40) / 3;
        if (choice(rx, ry, third, "SHOW", tl)) {
            input.edit().putString("touch", "auto".equals(touch) ? "on" : "on".equals(touch) ? "off" : "auto").commit();
        }
        boolean round = "round".equals(input.getString("touch_style", "classic"));
        if (choice(rx + third + 20, ry, third, "STYLE", round ? "ROUND" : "CLASSIC")) {
            input.edit().putString("touch_style", round ? "classic" : "round").commit();
        }
        if (choice(rx + 2 * (third + 20), ry, third, "LAYOUT", "EDIT")) actions.editTouchLayout();
        ry += 46;
        int op = input.getInt("touch_opacity", 70);
        boolean vib = input.getBoolean("vibrate", true);
        float half = (rw - 20) / 2;
        if (choice(rx, ry, half, "OPACITY", op + "%")) input.edit().putInt("touch_opacity", op >= 100 ? 30 : op + 10).commit();
        if (choice(rx + half + 20, ry, half, "VIBRATE", vib ? "ON" : "OFF")) input.edit().putBoolean("vibrate", !vib).commit();

        ry += 52;
        float col = (rw - 20) / 2;
        heading(rx, ry, "ENHANCEMENTS");
        heading(rx + col + 20, ry, "LAUNCHER");
        ry += 28;
        boolean fastDash = enhance.getBoolean("fast_spin_dash", false);
        if (choice(rx, ry, col, "FASTER SPIN DASH", fastDash ? "ON" : "OFF")) {
            enhance.edit().putBoolean("fast_spin_dash", !fastDash).commit();
        }
        boolean music = launcher.getBoolean("music", true);
        if (choice(rx + col + 20, ry, col, "TITLE MUSIC", music ? "ON" : "OFF")) {
            launcher.edit().putBoolean("music", !music).commit();
            actions.musicChanged();
        }
        // Gameplay switch (docs/ADVANCE.md) on the left soft key: Advance / Classic
        int sk = softKeys(unleashed.android.GameplaySettings.label(getContext()), "BACK");
        if (sk == 1) toast(unleashed.android.GameplaySettings.toggle(getContext()) ? "DAY STAGES: ADVANCE ENGINE" : "CLASSIC: THE ORIGINAL GAME");
        if (sk == 2) screen = S_HOME;
    }

    /** The game width that fills this phone at 220 lines high (even, between 176 and 528). */
    int widescreenWidth() {
        float aspect = getWidth() / (float) Math.max(1, getHeight());
        int w = Math.round(220 * aspect) & ~1;
        return Math.max(176, Math.min(528, w));
    }

    void screenControls() {
        background();
        header("CONTROLS");
        String[][] keys = {
            {"MOVE", "D-PAD, STICK OR TOUCH D-PAD"},
            {"JUMP", "B, UP OR TOUCH JUMP"},
            {"BOOST / ATTACK / OK", "A OR TOUCH BOOST"},
            {"DIAGONAL JUMP", "X / Y"},
            {"CROUCH", "DOWN, L1 / R1"},
            {"PAUSE / BACK", "SELECT OR THE PHONE'S BACK"},
            {"LEAVE THE GAME", "HOLD BACK OR PRESS IT TWICE"},
        };
        float w = Math.min(900, ui.vw - 80), x = (ui.vw - w) / 2, y = 82;
        panel(x, y, w, 396);
        for (int i = 0; i < keys.length; i++) {
            float ry = y + 46 + i * 46;
            ui.rect(x + 30, ry - 6, w - 60, 38, rgb(i % 2 == 0 ? 0xC8F4FF : K_PALE));
            ui.text(F_BOLD, 16, x + 44, ry + 4, rgb(K_INK), keys[i][0], 1);
            ui.outlined(F_BOLD, 16, x + w * 0.44f, ry + 4, rgb(K_TEXT_Y), keys[i][1], 1, 2, 0x000000);
        }
        if (softKeys(null, "BACK") == 2) screen = S_HOME;
    }

    void screenCredits() {
        background();
        header("ABOUT");
        float w = Math.min(1040, ui.vw - 60), x = (ui.vw - w) / 2, y = 78;
        panel(x, y, w, 402);
        // heading on the left, text on the right (Credits: the sprite pack's row only when one is loaded);
        // the text gets smaller if it would not fit above the version line (narrow screens)
        String[][] rows = Credits.rows(Credits.spritePackLoaded);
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
        // which app, version and build this is
        String line = Credits.versionLine(getContext().getString(unleashed.android.R.string.app_name), version,
                null, BuildConfig.GIT_COMMIT);
        ui.text(F_BOLD, 16, hx, y + 402 - 44, rgb(K_NAVY), line, 0.5f);
        int sk = softKeys("AI INFO", "BACK");
        if (sk == 1) {
            disclosureFromCredits = true;
            screen = S_DISCLOSURE;
            ui.focus = 0;
        }
        if (sk == 2) screen = S_HOME;
    }

    void drawModal() {
        ui.rect(0, 0, ui.vw, 540, rgba(K_NIGHT, 170));
        float w = 620, h = 300, x = (ui.vw - w) / 2, y = (540 - h) / 2;
        panel(x, y, w, h);
        if (modal == M_FORGET) {
            headingC(ui.vw / 2, y + 44, "FORGET THE GAME DATA?");
            body(x + 40, y + 78, w - 80, "This removes the game's graphics, music and levels from this phone. "
                    + "Your saves are kept. To play again, choose your game file again.");
            if (button(ui.vw / 2 - 170, y + h - 92, 150, 48, "NO")) modal = M_NONE;
            if (button(ui.vw / 2 + 20, y + h - 92, 150, 48, "YES")) {
                modal = M_NONE;
                GameFile.deleteTree(gameDir);
                actions.musicChanged();
                screen = S_SETUP;
                toast("GAME DATA REMOVED");
            }
        } else {
            headingC(ui.vw / 2, y + 44, modalTitle);
            body(x + 40, y + 78, w - 80, modalText);
            if (button(ui.vw / 2 - 75, y + h - 92, 150, 48, "OK")) modal = M_NONE;
        }
    }

    void drawToast() {
        if (toast.isEmpty() || SystemClock.uptimeMillis() > toastUntil) return;
        float tw = ui.textW(F_BOLD, 16, toast, 1);
        float x = (ui.vw - tw - 48) / 2, y = 426;
        bar(x, y, tw + 48, 40, 14, 14);
        ui.outlined(F_BOLD, 16, x + 24, y + 12, rgb(K_TEXT_Y), toast, 1, 2, K_NAVY);
    }
}
