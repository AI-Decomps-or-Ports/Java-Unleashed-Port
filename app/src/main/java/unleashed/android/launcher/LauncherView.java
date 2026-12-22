package unleashed.android.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import unleashed.android.ArtSettings;
import unleashed.android.BuildConfig;
import unleashed.launcher.BindTabs;
import unleashed.launcher.BugReport;
import unleashed.launcher.GameFile;
import unleashed.launcher.Launcher;
import unleashed.launcher.Platform;
import unleashed.launcher.Ui;

/**
 * The launcher's screen on Android: the shared launcher ({@link Launcher}, the same screens as the PC
 * version) drawn at half resolution into a bitmap and scaled up with sharp pixels, with touch,
 * keyboard and controller input. Everything the screens need from Android goes through
 * {@link Actions} (the activity) or this view's {@link Platform}.
 */
final class LauncherView extends View implements Platform {
    interface Actions {
        void chooseGameFile();

        void play();

        void quit();

        /** Opens the touch controls' layout editor. */
        void editTouchLayout();

        /** Opens the layout editor for the Werehog stages' layout or the day stages'. */
        default void editTouchLayout(boolean werehog) {
            editTouchLayout();
        }

        /** Opens the stage editor (the main menu's EDITOR drawer, OPEN EDITOR). */
        default void openEditor() {}

        /** Opens the file picker for the 240x320 jar (ART: MOBILE JAVA). */
        default void chooseHdArtJar() {}

        /** Opens an https address in the browser (REPORT BUG's OPEN GITHUB, and DISCORD after its question); an explicit user action. */
        default boolean openBugReport(String url) { return false; }

        default boolean copyBugReport(String report) { return false; }

        /** Launcher music should start or stop (setting changed, game data installed or removed). */
        void musicChanged();

        /** Plays one of the launcher's menu sounds (Ui.SND_*). */
        default void uiSound(int sound) {}

        /** Extras sound test: plays track {@code track} of the game's sounds; -1 goes back to the launcher music. */
        default void playTrack(int track) {}

        /** Extras sound test: the track playing now, or -1. */
        default int playingTrack() {
            return -1;
        }

        /** Standalone launcher updater, no game access. Defaults keep screenshot actions offline. */
        default void checkForUpdates() {}
        default void downloadUpdate() {}
        default void installUpdate() {}
        default void cancelUpdate() {}
        default void automaticUpdatesChanged(boolean enabled) {}
    }

    final Actions actions;
    final File gameDir;
    final String version;
    /** The shared launcher: its screens and state. */
    final Launcher launcher;
    private final SharedPrefs prefs;
    /** Its input and widgets (the activity sets {@code ui.back}). */
    final Ui ui;
    private final AndroidGfx gfx;
    /** OPTIONS > CONTROLLER's buttons, and OPTIONS > TOUCH's preview. */
    final AndroidPadBinds padBinds;
    final unleashed.android.touch.TouchPreview touchPreview;
    /** OPTIONS > TOUCH's preview box this frame (virtual units), drawn over the scaled picture; null if none. */
    private float[] previewBox;
    private boolean previewWerehog;

    // the half-resolution picture everything is drawn into, then scaled up with sharp pixels
    private Bitmap frame;
    private Canvas frameCanvas;
    private final Paint blit = new Paint();

    LauncherView(Context ctx, Actions actions, File gameDir, String version) {
        super(ctx);
        this.actions = actions;
        this.gameDir = gameDir;
        this.version = version;
        gfx = new AndroidGfx(ctx.getAssets());
        prefs = new SharedPrefs(ctx);
        padBinds = new AndroidPadBinds(ctx);
        touchPreview = new unleashed.android.touch.TouchPreview(ctx);
        launcher = new Launcher(this, prefs);
        ui = launcher.ui;
        setFocusable(true);
        setFocusableInTouchMode(true);
        blit.setFilterBitmap(false);
    }

    /** The launcher comes back from the game: read again what the game's menus may have changed. */
    void reloadGameSettings() {
        prefs.reload(SharedPrefs.GAME_WRITES);
        invalidate();
    }

    void toast(String s) {
        launcher.toast(s);
    }

    void error(String title, String text) {
        launcher.error(title, text);
    }

    /** The 240x320 jar was checked and installed (null) or refused (the reason). UI thread. */
    void hdArtJarChosen(String why) {
        launcher.hdJarChosen(why);
        invalidate();
    }

    /** The picker returned a file (called on the UI thread with the check already done). */
    void fileChosen(String name, GameFile.Check c) {
        launcher.fileChosen(name, c);
    }

    // ---------------- input ----------------

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        int action = a == MotionEvent.ACTION_DOWN ? Ui.P_DOWN : a == MotionEvent.ACTION_UP ? Ui.P_UP
                : a == MotionEvent.ACTION_CANCEL ? Ui.P_CANCEL : Ui.P_MOVE;
        ui.pointer(action, e.getX(), e.getY(), false);
        invalidate();
        return true;
    }

    /** The launcher's navigation key for an Android key code, or -1. */
    static int navKey(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP: return Ui.NAV_UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Ui.NAV_DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Ui.NAV_LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Ui.NAV_RIGHT;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_BUTTON_START:
                return Ui.NAV_OK;
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_ESCAPE:
                return Ui.NAV_BACK;
            // OPTIONS and EXTRAS: the previous / next category tab
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_PAGE_UP:
                return Ui.NAV_PREV_TAB;
            case KeyEvent.KEYCODE_BUTTON_R1:
            case KeyEvent.KEYCODE_PAGE_DOWN:
                return Ui.NAV_NEXT_TAB;
            // the main menu's STAGE EDITOR drawer (docs/EDITOR.md)
            case KeyEvent.KEYCODE_BUTTON_Y:
            case KeyEvent.KEYCODE_E:
                return Ui.NAV_EDITOR;
            default:
                return -1;
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (launcher.binds.capturingButton()) {
            // OPTIONS > CONTROLLER waits for a button: Back (or Esc) cancels, a controller button is bound
            if (event.getRepeatCount() == 0) {
                String b = AndroidPadBinds.button(keyCode);
                if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) launcher.binds.cancel();
                else if (b != null) launcher.binds.buttonPressed(padBinds, b);
            }
            invalidate();
            return true;
        }
        String pad = AndroidPadBinds.button(keyCode);
        if (pad != null && event.getDevice() != null) lastPad = event.getDevice(); // BUTTON STYLE: AUTO
        if (pad != null && event.getRepeatCount() == 0 && launcher.screen() == Launcher.S_OPTIONS
                && launcher.optionsTab == Launcher.OT_CONTROLLER) {
            launcher.binds.buttonPressed(padBinds, pad); // lights the button up on the picture
        }
        int nav = navKey(keyCode);
        if (nav >= 0 && ui.nav(nav)) {
            invalidate();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    /** The controller a button came from last (BUTTON STYLE: AUTO), or null before one is used. */
    private android.view.InputDevice lastPad;

    /**
     * BUTTON STYLE: AUTO: the controller used last, or before one is used the first connected gamepad, is a
     * PlayStation controller (Sony's vendor id or its name), as the game's prompts decide (AndroidPrompts).
     */
    @Override
    public boolean playstationPad() {
        android.view.InputDevice d = lastPad;
        if (d == null) {
            for (int id : android.view.InputDevice.getDeviceIds()) {
                android.view.InputDevice c = android.view.InputDevice.getDevice(id);
                if (c != null && (c.getSources() & android.view.InputDevice.SOURCE_GAMEPAD) == android.view.InputDevice.SOURCE_GAMEPAD) {
                    d = c;
                    break;
                }
            }
        }
        return d != null && (unleashed.port.PromptNames.playstationVendor(d.getVendorId())
                || unleashed.port.PromptNames.playstationController(d.getName()));
    }

    /** Analog triggers while OPTIONS > CONTROLLER waits for a button: they bind LT / RT. */
    @Override
    public boolean onGenericMotionEvent(MotionEvent e) {
        if (launcher.binds.capturingButton() && e.getAction() == MotionEvent.ACTION_MOVE) {
            float l = Math.max(e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE));
            float r = Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS));
            if (l >= 0.5f || r >= 0.5f) {
                launcher.binds.buttonPressed(padBinds, l >= r ? "LT" : "RT");
                invalidate();
                return true;
            }
        }
        return super.onGenericMotionEvent(e);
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
        float draw = fh / 540f;
        previewBox = null;
        gfx.begin(frameCanvas, draw);
        launcher.frame(gfx, fw / draw, vh / 540f);
        gfx.end();
        canvas.drawBitmap(frame, new Rect(0, 0, fw, fh), new Rect(0, 0, vwPx, vh), blit);
        if (previewBox != null) {
            // OPTIONS > TOUCH: the preview at full resolution, its buttons as sharp as in the game
            float sx = vwPx / (fw / draw), sy = vh / 540f;
            float[] b = previewBox;
            touchPreview.draw(canvas, b[0] * sx, b[1] * sy, b[2] * sx, b[3] * sy, Math.max(vwPx, vh), Math.min(vwPx, vh),
                    previewWerehog);
        }
        postInvalidateOnAnimation(); // the background moves
    }

    // ---------------- Platform ----------------

    @Override public String name() { return "Android"; }
    @Override public String device() { return "phone"; }
    @Override public String version() { return version; }
    @Override public String commit() { return BuildConfig.GIT_COMMIT; }
    @Override public String appName() { return getContext().getString(unleashed.android.R.string.app_name); }
    @Override public String versionKind() { return null; }
    @Override public long uptimeMillis() { return SystemClock.uptimeMillis(); }
    @Override public File gameDir() { return gameDir; }
    @Override public void chooseGameFile() { actions.chooseGameFile(); }
    @Override public void chooseHdJar() { actions.chooseHdArtJar(); }
    @Override public boolean hasHdJar() { return ArtSettings.hasJar(getContext()); }
    @Override public void forgetHdJar() { ArtSettings.forget(getContext()); }
    @Override public void play() { actions.play(); }
    @Override public void quit() { actions.quit(); }
    @Override public void musicChanged() { actions.musicChanged(); }
    @Override public void playTrack(int track) { actions.playTrack(track); }
    @Override public int playingTrack() { return actions.playingTrack(); }
    @Override public boolean touchScreen() { return true; }
    @Override public void uiSound(int sound) { actions.uiSound(sound); }

    /** The logo from the player's own 240x320 jar: read once on a thread, again when that jar changes. */
    private volatile Bitmap title;
    private long titleOf = -1;

    @Override
    public boolean drawTitle(unleashed.launcher.Gfx g, float x, float y, float w, float h) {
        File jar = ArtSettings.jar(getContext());
        long stamp = jar.isFile() ? jar.lastModified() ^ jar.length() : 0;
        if (stamp != titleOf) {
            titleOf = stamp;
            title = null;
            if (stamp != 0) {
                Thread t = new Thread(() -> {
                    unleashed.hdart.TitleLogo l = unleashed.hdart.TitleLogo.load(jar);
                    if (l != null) title = Bitmap.createBitmap(l.argb, l.width, l.height, Bitmap.Config.ARGB_8888);
                }, "title-picture");
                t.setDaemon(true);
                t.start();
            }
        }
        Bitmap b = title;
        Canvas c = gfx.canvas();
        if (b == null || c == null) return false;
        // whole launcher pixels (2 units each), never blurred
        int s = (int) Math.floor(Math.min(w / 2 / b.getWidth(), h / 2 / b.getHeight()));
        if (s < 1) return false;
        float dw = b.getWidth() * s * 2, dh = b.getHeight() * s * 2;
        float dx = Math.round((x + (w - dw) / 2) / 2) * 2, dy = Math.round((y + (h - dh) / 2) / 2) * 2;
        c.drawBitmap(b, null, new android.graphics.RectF(dx, dy, dx + dw, dy + dh), blit);
        return true;
    }
    /** MUSIC SOUND: PHONE (Android's own MIDI synthesizer) and PC (Gervill, unleashed.android.pcsound). */
    @Override public boolean musicSounds() { return true; }
    @Override public void displayChanged() {}
    @Override public void editTouchLayout() { actions.editTouchLayout(); }
    @Override public void editTouchLayout(boolean werehog) { actions.editTouchLayout(werehog); }
    @Override public BindTabs.PadBinds padBinds() { return padBinds; }

    @Override
    public void resetTouchLayout(boolean werehog) {
        unleashed.android.touch.TouchLayouts.store(getContext().getSharedPreferences(unleashed.android.Settings.INPUT,
                Context.MODE_PRIVATE), werehog, null);
    }

    /**
     * OPTIONS > TOUCH's preview, drawn in the launcher picture's own pixels for a game screen the shape
     * of this one (the launcher fills the same screen the game uses; on the Retroid Pocket Duo the top one).
     */
    @Override
    public void drawTouchPreview(unleashed.launcher.Gfx g, float x, float y, float w, float h, boolean werehog) {
        if (launcher.modal == Launcher.M_NONE) {
            // drawn after the picture is scaled up, at the screen's own resolution (onDraw)
            previewBox = new float[] {x, y, w, h};
            previewWerehog = werehog;
            return;
        }
        // a dialog is open over it: in the launcher picture, so the dialog's shade covers it
        android.graphics.Canvas c = gfx.canvas();
        if (c == null) return;
        float k = 270f / 540f; // the launcher picture: 270 pixels for 540 units
        c.save();
        c.scale(1 / k, 1 / k);
        int sw = getWidth() > 0 ? getWidth() : getResources().getDisplayMetrics().widthPixels;
        int sh = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
        touchPreview.draw(c, x * k, y * k, w * k, h * k, Math.max(sw, sh), Math.min(sw, sh), werehog);
        c.restore();
    }
    /** The stage editor (the main menu's EDITOR drawer): it needs the game file installed. */
    @Override public boolean hasEditor() { return unleashed.launcher.GameFile.installed(gameDir); }
    @Override public void openEditor() { actions.openEditor(); }
    @Override public BugReport bugReport() { return AndroidBugReport.collect(getContext()); }
    @Override public boolean copyText(String text) { return actions.copyBugReport(text); }
    @Override public boolean openUrl(String url) { return actions.openBugReport(url); }
    @Override public void checkForUpdates() { actions.checkForUpdates(); }
    @Override public void downloadUpdate() { actions.downloadUpdate(); }
    @Override public void installUpdate() { actions.installUpdate(); }
    @Override public void cancelUpdate() { actions.cancelUpdate(); }
    @Override public void automaticUpdatesChanged(boolean enabled) { actions.automaticUpdatesChanged(enabled); }
    @Override public boolean updatesInstallInApp() { return true; }

    /** The game width that fills this phone at 220 lines high (even, between 176 and 528). */
    @Override
    public int widescreenWidth() {
        return unleashed.launcher.PrefKeys.widescreenWidth(getWidth(), getHeight());
    }

    @Override
    public String[][] controls() {
        return new String[][] {
            {"MOVE", "D-PAD, STICK OR TOUCH D-PAD"},
            {"JUMP", "B, X, Y, UP OR THE TOUCH JUMP BUTTON"},
            {"BOOST / ATTACK / OK", "A OR THE TOUCH BOOST BUTTON"},
            {"DIAGONAL JUMP", "LEFT / RIGHT AND JUMP; WEREHOG: HIS TOUCH DIAGONALS"},
            {"CROUCH", "DOWN, L1 / R1"},
            {"PAUSE / BACK", "SELECT OR THE PHONE'S BACK"},
            {"LEAVE THE GAME", "HOLD BACK OR PRESS IT TWICE"},
        };
    }
}
