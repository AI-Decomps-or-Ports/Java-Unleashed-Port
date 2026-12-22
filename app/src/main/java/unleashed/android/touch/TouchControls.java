package unleashed.android.touch;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.Toast;

import unleashed.android.GameView;
import unleashed.android.R;
import unleashed.android.Settings;

/**
 * The touch controls on the game screen: puts a {@link TouchControlsView} in the touch overlay,
 * keeps it in step with where the game picture is, shows or hides it, and opens the layout editor
 * when PAUSE is held. GameActivity calls {@link #setShown}, {@link #releaseAll} and
 * {@link #onActivityResult}.
 */
public final class TouchControls {
    /** Request code GameActivity's onActivityResult sees for the editor. */
    public static final int REQUEST_EDIT_LAYOUT = 0x7A11;
    /** Our own small state file in the game's process ("hint shown"). */
    private static final String STATE_PREFS = "touch_state";

    private final Activity activity;
    private final GameView gameView;
    private final TouchControlsView view;
    private boolean shown;

    public TouchControls(Activity activity, Settings settings, FrameLayout overlay, GameView gameView,
            TouchTracker.Sink sink) {
        this.activity = activity;
        this.gameView = gameView;
        view = new TouchControlsView(activity, sink);
        view.setId(R.id.touch_controls);
        view.setOpacity(settings.touchOpacity);
        view.setVibrate(settings.vibrate);
        view.setRoundStyle(settings.touchRound);
        SharedPreferences in = activity.getSharedPreferences(Settings.INPUT, Context.MODE_PRIVATE);
        view.setSavedLayouts(in.getString(TouchLayouts.DAY_KEY, null), in.getString(TouchLayouts.WEREHOG_KEY, null));
        view.setViewport(gameView.viewport());
        view.setOnEditRequested(this::openEditor);
        view.setVisibility(View.GONE);
        overlay.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // The picture's place is known once the first frame is in (and changes if the frame size
        // does): check before each draw, which the game view asks for every display frame.
        overlay.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                view.setViewport(TouchControls.this.gameView.viewport());
                view.setWerehog(unleashed.port.TouchHints.werehogInPlay);
                return true;
            }
        });
    }


    public TouchControlsView view() {
        return view;
    }

    /** Shows or hides the controls (hiding lets go of anything held). */
    public void setShown(boolean show) {
        if (show == shown) {
            return;
        }
        shown = show;
        if (!show) {
            view.releaseAll();
        }
        view.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            showHintOnce();
        }
    }

    public boolean isShown() {
        return shown;
    }

    /** Lets go of every held control (the screen lost focus or paused). */
    public void releaseAll() {
        view.releaseAll();
    }

    /** Opens the layout editor (held PAUSE, or the game's TOUCH row with SETTINGS IN GAME) for the layout in play. */
    public void openEditor() {
        Intent i = TouchLayoutEditorActivity.intent(activity, view.viewport(), view.getWidth(), view.getHeight(),
                view.werehogLayout());
        activity.startActivityForResult(i, REQUEST_EDIT_LAYOUT);
    }

    /** Takes the editor's result; returns false for other requests. */
    public boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_EDIT_LAYOUT) {
            return false;
        }
        if (resultCode == Activity.RESULT_OK && data != null) {
            // The editor runs in the launcher's process and saved the layout there; this process's
            // cached preferences don't see that, so the layout comes back in the result.
            boolean werehog = data.getBooleanExtra(TouchLayoutEditorActivity.EXTRA_WEREHOG, false);
            view.setSavedLayout(werehog, data.getStringExtra(TouchLayoutEditorActivity.EXTRA_LAYOUT));
            if (!werehog && data.hasExtra(TouchLayoutEditorActivity.EXTRA_WEREHOG_KEPT)) {
                // the day layout's first change also kept the Werehog's places as they were
                view.setSavedLayout(true, data.getStringExtra(TouchLayoutEditorActivity.EXTRA_WEREHOG_KEPT));
            }
        }
        return true;
    }

    private void showHintOnce() {
        SharedPreferences p = activity.getSharedPreferences(STATE_PREFS, Context.MODE_PRIVATE);
        if (!p.getBoolean("edit_hint_shown", false)) {
            p.edit().putBoolean("edit_hint_shown", true).apply();
            Toast.makeText(activity, R.string.touch_edit_hint, Toast.LENGTH_LONG).show();
        }
    }
}
