package unleashed.android.duo;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.WindowManager;

/**
 * The second screen on dual-screen handhelds (the Retroid Pocket Duo's bottom screen): shows the
 * stage map with the player's position, the time, rings and lives. Appears when a second display
 * is there (also if it is connected later) and goes away with it. Does nothing on a phone. While
 * it is shown, the game reports its stage through {@link StatusBridge} into {@link GameStatus}.
 */
public final class DuoScreen implements DisplayManager.DisplayListener {
    private final Activity activity;
    private final DisplayManager displays;
    private Presentation shown;

    public DuoScreen(Activity activity) {
        this.activity = activity;
        displays = (DisplayManager) activity.getSystemService(Context.DISPLAY_SERVICE);
    }

    /** Call from onCreate (or onStart). */
    public void start() {
        if (displays == null) return;
        displays.registerDisplayListener(this, new Handler(Looper.getMainLooper()));
        update();
    }

    /** Call from onDestroy (or onStop). */
    public void stop() {
        if (displays != null) displays.unregisterDisplayListener(this);
        dismiss();
    }

    private void update() {
        Display target = secondDisplay();
        if (shown != null && (target == null || shown.getDisplay().getDisplayId() != target.getDisplayId())) dismiss();
        if (shown == null && target != null && !activity.isFinishing()) {
            Presentation p = new Screen(activity, target);
            try {
                p.show();
                shown = p;
                // Only now does the game report its stage (StageStatus is ignored with no listener).
                unleashed.port.StageStatus.listener = new StatusBridge();
            } catch (WindowManager.InvalidDisplayException | IllegalStateException e) {
                shown = null; // the display went away while we were opening on it
            }
        }
    }

    private Display secondDisplay() {
        Display[] list = displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
        for (Display d : list) {
            if (d.getDisplayId() != Display.DEFAULT_DISPLAY && d.isValid()) return d;
        }
        return null;
    }

    private void dismiss() {
        if (shown != null) {
            unleashed.port.StageStatus.listener = null;
            GameStatus.clear();
            try {
                shown.dismiss();
            } catch (RuntimeException ignored) {
                // already gone with its display
            }
            shown = null;
        }
    }

    @Override
    public void onDisplayAdded(int displayId) {
        update();
    }

    @Override
    public void onDisplayRemoved(int displayId) {
        update();
    }

    @Override
    public void onDisplayChanged(int displayId) {
        update();
    }

    /**
     * The window on the second display. It only shows: it never takes the keys (not focusable), so a
     * tap on that screen leaves the controller, Back included, with the game; Back never closes it
     * (not cancelable); and any key or stick event that still reaches it goes on to the game's screen
     * (0.2.4 to 0.3.0: once the bottom screen had been touched, the keys went to it, the game got none
     * and Back closed the map until the game was started again).
     */
    static final class Screen extends Presentation {
        private final Activity game;

        Screen(Activity game, Display display) {
            super(game, display);
            this.game = game;
            setCancelable(false);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        }

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            setContentView(new unleashed.android.launcher.DuoView(getContext()));
        }

        @Override
        public boolean dispatchKeyEvent(android.view.KeyEvent event) {
            return game.dispatchKeyEvent(event);
        }

        @Override
        public boolean dispatchGenericMotionEvent(android.view.MotionEvent event) {
            return game.dispatchGenericMotionEvent(event);
        }

        @Override
        public void onBackPressed() {
            // never closes the map (the game's own Back handling has the key, see dispatchKeyEvent)
        }
    }
}
