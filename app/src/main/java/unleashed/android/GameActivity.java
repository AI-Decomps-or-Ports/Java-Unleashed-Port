package unleashed.android;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.hardware.input.InputManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import unleashed.android.input.ControllerInput;
import unleashed.android.input.InputRouter;
import unleashed.android.launcher.LauncherActivity;
import unleashed.android.touch.TouchControls;
import unleashed.port.Port;

/**
 * The game screen: fullscreen, landscape, the game's frames in a {@link GameView}, keys from
 * keyboards and controllers, and a {@link #touchOverlay()} layer above the game for touch controls.
 *
 * <p>It runs in its own process (":game", see the manifest): the game keeps its state in static
 * fields and starts once per process, so when the game screen closes the process ends and the next
 * game starts clean. The launcher stays in the main process.
 */
public final class GameActivity extends Activity implements InputManager.InputDeviceListener {
    private static final String TAG = "UnleashedGame";
    /** Our own small state file (the launcher's "display" / "input" files are only read here). */
    private static final String STATE_PREFS = "game_screen";

    /** The game's host; one per process, as the game itself (see the class comment). */
    private static AndroidHost host;

    private Settings settings;
    private GameView gameView;
    private FrameLayout touchOverlay;
    private InputRouter router;
    private ControllerInput controllers;
    private TouchControls touch;
    private boolean pausedGame;
    private unleashed.android.duo.DuoScreen duo; // the second screen on dual-screen handhelds
    /** A stage editor test-play's way out (every route), bounded (TestPlayLeave). */
    private final TestPlayLeave testLeave = new TestPlayLeave(
            Port::stop, this::finish, () -> android.os.Process.killProcess(android.os.Process.myPid()), TestPlayLeave.KILL_AFTER_MS);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!AndroidHost.hasGameData(this)) {
            Toast.makeText(this, R.string.game_data_missing, Toast.LENGTH_LONG).show();
            backToLauncher();
            return;
        }
        settings = Settings.load(this);
        setUpWindow();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        gameView = new GameView(this);
        applyScaling(settings);
        root.addView(gameView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        touchOverlay = new FrameLayout(this);
        touchOverlay.setId(R.id.touch_overlay);
        root.addView(touchOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        gameView.requestFocus();

        router = new InputRouter(GameActivity::sendToGame);
        controllers = new ControllerInput(router, settings.keyMap, this::leaveGame);
        startPrompts();

        InputManager im = (InputManager) getSystemService(Context.INPUT_SERVICE);
        if (im != null) {
            im.registerInputDeviceListener(this, null);
        }

        createTouchControls();
        startGame();
        duo = new unleashed.android.duo.DuoScreen(this);
        duo.start();
        showBackHintOnce();
    }

    /**
     * Smooth frame rate (game/FrameRate, which draws in-between frames; the game's own updates stay
     * at the original 16 per second). 120 is used only if the screen can show it; the window asks
     * for that refresh rate. The game classes are in the default package, hence reflection.
     */
    private void applyFrameRate(int fps) {
        int target = fps;
        if (target >= 100) {
            float max = 60;
            android.view.Display d = getWindowManager().getDefaultDisplay();
            if (Build.VERSION.SDK_INT >= 23) {
                for (android.view.Display.Mode m : d.getSupportedModes()) max = Math.max(max, m.getRefreshRate());
            } else {
                max = d.getRefreshRate();
            }
            target = max >= 110 ? 120 : 60;
        }
        if (target > 0) {
            android.view.WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.preferredRefreshRate = target;
            getWindow().setAttributes(lp);
        }
        try {
            Class.forName("FrameRate").getMethod("setTargetFps", int.class).invoke(null, target);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Log.w(TAG, "frame rate setting not available in this build", e);
        }
    }

    /** The Enhancements options (game/Enhancements, default package, hence reflection), RING LOSS, DROWN WARNING, the menus' look. */
    private void applyEnhancements() {
        unleashed.port.GameOptions.ringScatter = settings.ringScatter;
        unleashed.port.GameOptions.drownWarning = settings.drownWarning;
        // MENU BACKGROUND, MENU EFFECTS (tab MENUS; defaults: the original menus); CYCLE picks its stage now
        unleashed.port.MenuLook.set(settings.menuBackground, settings.menuStage, settings.menuStageStyle, settings.menuSplitLine, settings.menuEffects);
        try {
            Class.forName("Enhancements").getMethod("setFasterSpinDash", boolean.class)
                    .invoke(null, settings.fastSpinDash);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Log.w(TAG, "enhancements not available in this build", e);
        }
    }

    private void startGame() {
        boolean test = AndroidHost.editorTest(this);
        if (test && host != null) {
            // a game is still running in this process: a test-play needs a fresh one
            Toast.makeText(this, "LEAVE THE GAME FIRST, THEN PLAY THE STAGE AGAIN", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        try {
            if (host == null) {
                host = new AndroidHost(this, gameView, settings.width);
                applyFrameRate(settings.fps);
                applyEnhancements();
                // the game view draws the MOBILE HUD as its own layer (HUD layer, docs/ART.md): the CLASSIC art keeps the plain screen
                javax.microedition.lcdui.DisplayAccess.setHudLayerSupported(true);
                ArtSettings.load(this).apply(this); // ART: JAVA CLASSIC / MOBILE JAVA
                InGameSettingsStore.apply(this, host); // SETTINGS IN GAME (off: the game's menus are the original's)
                if (test) {
                    try {
                        startTestPlay();
                    } catch (java.io.IOException | RuntimeException e) {
                        Log.w(TAG, "test-play: the stage can't be played", e);
                        Toast.makeText(this, "COULDN'T PLAY THE STAGE: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        host.onDestroy();
                        host = null;
                        finish();
                        return;
                    }
                }
                Port.start(host);
            } else {
                // The system recreated this screen while the game kept running in this process.
                host.attach(this, gameView);
            }
        } catch (Throwable t) {
            try {
                unleashed.launcher.LastCrash.record(getNoBackupFilesDir(), t);
            } catch (Throwable ignored) {
                // A failure to collect diagnostics must not replace the existing startup error.
            }
            Log.e(TAG, "the game could not start", t);
            if (host != null) {
                host.onDestroy();
                host = null;
            }
            Toast.makeText(this, getString(R.string.game_start_failed, String.valueOf(t.getMessage())),
                    Toast.LENGTH_LONG).show();
            backToLauncher();
        }
    }

    /**
     * Test-play from the stage editor: the game plays the player's edited stage (the intent's STAGE file)
     * as level LEVEL, starting straight into it from the main menu, with the original gameplay (the
     * editor's stages are the Java port's), and keeps its save writes in memory (StageOverride.testPlay;
     * AndroidHost also points the saves at a throwaway folder).
     */
    private void startTestPlay() throws java.io.IOException {
        Intent i = getIntent();
        int level = i.getIntExtra(unleashed.android.launcher.EditorActivity.EXTRA_LEVEL, -1);
        String path = i.getStringExtra(unleashed.android.launcher.EditorActivity.EXTRA_STAGE);
        if (level < 0 || path == null) throw new java.io.IOException("no stage to test-play");
        unleashed.port.Gameplay.advance = false;
        // the run's trail goes beside the stage, in files/editor/testplay (never the player's saves)
        unleashed.stages.pack.StageOverride.testPlay(level, new java.io.File(path));
    }

    /**
     * The on-screen touch controls ({@link TouchControls}): added to {@link #touchOverlay()}, they
     * press keys with {@link #sendKey}. Settings: {@link Settings#touch} ("auto" = only when
     * {@link #touchControlsWanted()}), {@link Settings#touchOpacity}, {@link Settings#vibrate}.
     * Not created at all with touch "off".
     */
    private void createTouchControls() {
        if (Settings.TOUCH_OFF.equals(settings.touch)) {
            return;
        }
        touch = new TouchControls(this, settings, touchOverlay, gameView, (code, down) -> {
            if (down && prompts != null) {
                prompts.touchUsed(); // BUTTON PROMPTS name the touch buttons now
            }
            sendKey(code, down);
        });
        touch.setShown(touchControlsWanted());
    }

    /** SETTINGS IN GAME: the TOUCH row can open the layout editor (the touch controls are on). */
    boolean canEditTouchLayout() {
        return touch != null;
    }

    /** SETTINGS IN GAME: opens the touch controls' layout editor (from the game's thread). */
    void editTouchLayout() {
        runOnUiThread(() -> {
            if (touch != null) {
                touch.openEditor();
            }
        });
    }

    /**
     * SCALING and PIXELS as {@code s} says. The MOBILE art and HUD are never blurred: sharp nearest
     * scaling whatever SCALING says (and then PIXELS applies too).
     */
    private void applyScaling(Settings s) {
        ArtSettings art = ArtSettings.load(this);
        boolean mobileArt = art.mobile || art.mobileHud;
        gameView.setScaling(s.smooth && !mobileArt, s.integerScale);
        gameView.setUpscale(s.upscale && !mobileArt);
    }

    /** SETTINGS IN GAME: PIXELS changed (from the game's thread): the picture takes it at once. */
    void pixelsChanged() {
        runOnUiThread(() -> {
            if (gameView != null) {
                applyScaling(Settings.load(this));
            }
        });
    }

    /** The layer above the game view for touch controls (a FrameLayout filling the screen). */
    public FrameLayout touchOverlay() {
        return touchOverlay;
    }

    /** The game view (its {@link GameView#viewport()} says where the picture is). */
    public GameView gameView() {
        return gameView;
    }

    /** The settings read when the screen opened. */
    public Settings settings() {
        return settings;
    }

    /** True if touch controls should be shown: "on", or "auto" without a controller or keyboard. */
    public boolean touchControlsWanted() {
        if (Settings.TOUCH_ON.equals(settings.touch)) {
            return true;
        }
        if (Settings.TOUCH_OFF.equals(settings.touch)) {
            return false;
        }
        return !ControllerInput.hasPhysicalController();
    }

    /**
     * Presses ({@code down}) or releases a game key (MIDP code, see
     * {@link unleashed.android.input.MidpKeys}). For touch controls; merges with controller input,
     * so both holding the same key don't release each other. Any thread.
     */
    public void sendKey(int midpCode, boolean down) {
        if (router == null) {
            return;
        }
        long source = InputRouter.touchSource(midpCode);
        if (down) {
            router.press(source, midpCode);
        } else {
            router.release(source);
        }
    }

    private static void sendToGame(int midpCode, boolean down) {
        if (host == null) {
            return;
        }
        try {
            if (down) {
                Port.keyPressed(midpCode);
            } else {
                Port.keyReleased(midpCode);
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "key not delivered", e);
        }
    }

    // ---- Keys and controllers ----

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (controllers != null && controllers.onKeyEvent(event)) {
            if (prompts != null && event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                prompts.keyUsed(event); // BUTTON PROMPTS name this keyboard's keys or this controller's buttons
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (controllers != null && controllers.onGenericMotionEvent(event)) {
            if (prompts != null && clearlyMoved(event)) {
                prompts.motionUsed(event.getDevice());
            }
            return true;
        }
        return super.dispatchGenericMotionEvent(event);
    }

    /** A stick, hat or trigger pushed well past its middle (not drift): the controller is in use. */
    private static boolean clearlyMoved(MotionEvent e) {
        int[] axes = {MotionEvent.AXIS_X, MotionEvent.AXIS_Y, MotionEvent.AXIS_HAT_X, MotionEvent.AXIS_HAT_Y,
            MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER};
        for (int a : axes) {
            if (Math.abs(e.getAxisValue(a)) > 0.6f) {
                return true;
            }
        }
        return false;
    }

    // ---- BUTTON PROMPTS (unleashed.port.KeyPrompts, docs/KEYS.md) ----

    private unleashed.android.input.AndroidPrompts prompts;
    /** Kept so it isn't collected (SharedPreferences hold listeners weakly). */
    private android.content.SharedPreferences.OnSharedPreferenceChangeListener inputListener;

    /**
     * The game's texts name the player's own controls (BUTTON PROMPTS: YOUR CONTROLS), from the key map in
     * use and the touch style; a change to the "input" settings (bindings, BUTTON PROMPTS, BUTTON STYLE,
     * touch style) shows at once.
     */
    private void startPrompts() {
        prompts = new unleashed.android.input.AndroidPrompts(() -> controllers.keyMap());
        prompts.setRound(settings.touchRound);
        prompts.setStyle(settings.buttonStyle);
        unleashed.port.KeyPrompts.enabled = settings.prompts;
        unleashed.port.KeyPrompts.source = prompts;
        android.content.SharedPreferences in = getSharedPreferences(Settings.INPUT, Context.MODE_PRIVATE);
        inputListener = (p, key) -> {
            if (key == null) {
                return;
            }
            switch (key) {
                case Settings.KEY_PROMPTS:
                    unleashed.port.KeyPrompts.enabled = p.getBoolean(key, true);
                    break;
                case Settings.KEY_BUTTON_STYLE:
                    prompts.setStyle(p.getString(key, "auto"));
                    break;
                case Settings.KEY_TOUCH_STYLE:
                    prompts.setRound(Settings.TOUCH_STYLE_ROUND.equals(p.getString(key, Settings.TOUCH_STYLE_CLASSIC)));
                    break;
                case unleashed.android.input.KeyMap.PREF_KEY:
                    controllers.setKeyMap(unleashed.android.input.KeyMap.parse(p.getString(key, null)));
                    break;
                default:
                    return;
            }
            View v = findViewById(R.id.touch_controls);
            if (v != null) {
                v.invalidate(); // the buttons' faces follow BUTTON PROMPTS
            }
        };
        in.registerOnSharedPreferenceChangeListener(inputListener);
    }

    @Override
    public void onInputDeviceAdded(int deviceId) {
        onControllersChanged();
    }

    @Override
    public void onInputDeviceRemoved(int deviceId) {
        // A controller went away while keys were held: let go of everything.
        router.releaseAll();
        controllers.reset();
        if (touch != null) {
            touch.releaseAll(); // the router let go of touch keys too
        }
        onControllersChanged();
    }

    @Override
    public void onInputDeviceChanged(int deviceId) {
        onControllersChanged();
    }

    /**
     * A controller or keyboard was connected or disconnected: with touch "auto", hide the touch
     * controls while one is connected and show them again when it's gone.
     */
    private void onControllersChanged() {
        if (touch != null) {
            touch.setShown(touchControlsWanted());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (touch != null && touch.onActivityResult(requestCode, resultCode, data)) {
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    /** Held Back or double Back: back to the launcher. */
    private void leaveGame() {
        backToLauncher();
    }

    private void backToLauncher() {
        if (AndroidHost.editorTest(this)) {
            if (host == null) {
                finish(); // no game in this process (it couldn't start): just back to the editor
            } else {
                testLeave.leave(); // back to the stage editor under it at once; the game's process ends soon after
            }
            return;
        }
        Intent i = new Intent(this, LauncherActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(i);
        finish();
    }

    /** Called by {@link AndroidHost#exit} (the game quit). */
    void onGameExit() {
        backToLauncher();
    }

    /**
     * The system's Back when it isn't a key the controllers took (Back is handled as a key, see
     * ControllerInput): a test-play leaves for the editor as by its other routes (TestPlayLeave); the
     * game's screen otherwise as before.
     */
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (AndroidHost.editorTest(this)) {
            backToLauncher();
            return;
        }
        super.onBackPressed();
    }

    // ---- Lifecycle ----

    @Override
    protected void onResume() {
        super.onResume();
        if (host == null) {
            return;
        }
        hideSystemBars();
        gameView.setRunning(true);
        host.onResume();
        if (pausedGame) {
            pausedGame = false;
            try {
                Port.resume();
            } catch (RuntimeException e) {
                Log.w(TAG, "resume failed", e);
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (host == null) {
            return;
        }
        router.releaseAll();
        controllers.reset();
        if (touch != null) {
            touch.releaseAll();
        }
        gameView.setRunning(false);
        host.onPause();
        if (!pausedGame) {
            pausedGame = true;
            try {
                Port.pause();
            } catch (RuntimeException e) {
                Log.w(TAG, "pause failed", e);
            }
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
        } else if (router != null) {
            router.releaseAll(); // keys going up while a dialog has focus never reach us
            controllers.reset();
            if (touch != null) {
                touch.releaseAll();
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (duo != null) duo.stop();
        super.onDestroy();
        InputManager im = (InputManager) getSystemService(Context.INPUT_SERVICE);
        if (im != null && router != null) {
            im.unregisterInputDeviceListener(this);
        }
        if (isFinishing() && host != null && host.isAttachedTo(this)) {
            // The game can't be restarted in this process (static state): end the ":game" process.
            try {
                host.onDestroy();
            } finally {
                host = null;
                android.os.Process.killProcess(android.os.Process.myPid());
            }
        }
    }

    // ---- Window ----

    private void setUpWindow() {
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            w.setDecorFitsSystemWindows(false);
        }
        w.getDecorView(); // makes the decor, which getInsetsController() needs (else it throws)
        hideSystemBars();
    }

    @SuppressWarnings("deprecation")
    private void hideSystemBars() {
        Window w = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN);
        }
    }

    private void showBackHintOnce() {
        if (host == null) {
            return;
        }
        SharedPreferences p = getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
        if (!p.getBoolean("back_hint_shown", false)) {
            p.edit().putBoolean("back_hint_shown", true).apply();
            Toast.makeText(this, R.string.hold_back_to_quit, Toast.LENGTH_LONG).show();
        }
    }
}
