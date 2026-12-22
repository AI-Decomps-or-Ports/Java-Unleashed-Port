package unleashed.android.touch;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Toast;

import unleashed.android.R;
import unleashed.android.Settings;
import unleashed.android.Viewport;

/**
 * The touch layout editor: move and resize the on-screen controls, then Save, Reset or Cancel.
 *
 * <p>Open it with {@link #intent(Context)} (from the launcher's Options) or, from the game screen,
 * {@link #intent(Context, Viewport, int, int)} with startActivityForResult. It runs in the
 * launcher's (main) process, so it writes the "input" preferences through the same cache as the
 * launcher's Options screen; on Save it also returns the layout in {@link #EXTRA_LAYOUT} (absent =
 * the defaults) for a game screen that is already running in its own process.
 */
public final class TouchLayoutEditorActivity extends Activity implements TouchLayoutEditorView.Actions {
    /**
     * Result: the layout as stored ({@link TouchLayouts}: a {@link TouchLayout#serialize} form, null for
     * the day layout's defaults, {@link TouchLayouts#DEFAULTS} for the Werehog's).
     */
    public static final String EXTRA_LAYOUT = "unleashed.android.touch.LAYOUT";
    /** Request and result: the layout edited is the Werehog stages' (true) or the day stages' (false). */
    public static final String EXTRA_WEREHOG = "unleashed.android.touch.WEREHOG";
    /** Result, on the day layout's first change: the Werehog layout as it was kept (stored value). */
    public static final String EXTRA_WEREHOG_KEPT = "unleashed.android.touch.WEREHOG_KEPT";
    /** Optional: where the game picture is ({left, top, width, height}) on a screen of {@link #EXTRA_SCREEN}. */
    public static final String EXTRA_VIEWPORT = "unleashed.android.touch.VIEWPORT";
    /** Optional: the game screen's size ({width, height}) that {@link #EXTRA_VIEWPORT} is for. */
    public static final String EXTRA_SCREEN = "unleashed.android.touch.SCREEN";

    private TouchLayoutEditorView view;
    private boolean werehog;

    /** Opens the editor for the day stages' layout; the game picture's place comes from the display settings. */
    public static Intent intent(Context c) {
        return intent(c, false);
    }

    /** Opens the editor for the Werehog stages' layout ({@code werehog}) or the day stages'. */
    public static Intent intent(Context c, boolean werehog) {
        return new Intent(c, TouchLayoutEditorActivity.class).putExtra(EXTRA_WEREHOG, werehog);
    }

    /** Opens the editor for a layout, showing the game picture where it is on the game screen. */
    public static Intent intent(Context c, Viewport vp, int screenW, int screenH, boolean werehog) {
        Intent i = intent(c, werehog);
        if (vp != null && vp.width > 0) {
            i.putExtra(EXTRA_VIEWPORT, new int[] {vp.left, vp.top, vp.width, vp.height});
            i.putExtra(EXTRA_SCREEN, new int[] {screenW, screenH});
        }
        return i;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setUpWindow();
        Settings settings = Settings.load(this);
        final int[] vpExtra = getIntent().getIntArrayExtra(EXTRA_VIEWPORT);
        final int[] screenExtra = getIntent().getIntArrayExtra(EXTRA_SCREEN);
        werehog = getIntent().getBooleanExtra(EXTRA_WEREHOG, false);
        String saved = TouchLayouts.saved(this, werehog);
        view = new TouchLayoutEditorView(this, saved, settings.touchOpacity,
                (w, h) -> viewportFor(settings, vpExtra, screenExtra, w, h), this);
        view.setRoundStyle(settings.touchRound);
        view.setWerehog(werehog);
        setContentView(view);
        view.requestFocus();
    }

    /**
     * The game picture's place: as the game screen reported it if this screen is the same size,
     * else worked out from the display settings as the game view does.
     */
    static Viewport viewportFor(Settings s, int[] vp, int[] screen, int w, int h) {
        if (vp != null && vp.length == 4 && screen != null && screen.length == 2 && screen[0] == w && screen[1] == h) {
            return new Viewport(vp[0], vp[1], vp[2], vp[3]);
        }
        return Viewport.fit(w, h, s.width, Settings.HEIGHT, !s.smooth && s.integerScale);
    }

    @Override
    public void save(String layout) {
        SharedPreferences p = getSharedPreferences(Settings.INPUT, Context.MODE_PRIVATE);
        boolean keptBefore = p.contains(TouchLayouts.WEREHOG_KEY);
        if (!TouchLayouts.store(p, werehog, layout)) {
            Toast.makeText(this, R.string.touch_layout_not_saved, Toast.LENGTH_LONG).show();
            return;
        }
        Intent result = new Intent();
        result.putExtra(EXTRA_WEREHOG, werehog);
        result.putExtra(EXTRA_LAYOUT, TouchLayouts.storedValue(p, werehog));
        if (!werehog && !keptBefore) result.putExtra(EXTRA_WEREHOG_KEPT, TouchLayouts.storedValue(p, true));
        setResult(RESULT_OK, result);
        finish();
    }

    @Override
    public void cancel() {
        setResult(RESULT_CANCELED);
        finish();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
        }
    }

    // Same window as the game screen, so the editor's screen is the same size as the game's.
    private void setUpWindow() {
        Window w = getWindow();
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
}
