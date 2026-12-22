package unleashed.android.duo;

import android.app.Activity;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.view.KeyEvent;
import android.view.WindowManager;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

/**
 * The second screen's window (Retroid Pocket Duo bottom screen): Back and the controller's keys that
 * reach it go to the game, and Back does not close it; it never takes the keys from the game.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DuoScreenTest {
    /** Stands for GameActivity: records the keys it is given. */
    public static class RecordingActivity extends Activity {
        final List<KeyEvent> keys = new ArrayList<>();

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            keys.add(event);
            return true;
        }
    }

    @Test
    public void backAndControllerKeysGoToTheGameAndTheMapStaysOpen() {
        RecordingActivity game = Robolectric.buildActivity(RecordingActivity.class).setup().get();
        Display display = ((DisplayManager) game.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY);
        DuoScreen.Screen screen = new DuoScreen.Screen(game, display);
        screen.show();
        assertTrue(screen.isShowing());

        KeyEvent[] events = {
            new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, 0),
            new KeyEvent(0, 0, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK, 0),
            new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_B, 0),
            new KeyEvent(0, 0, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_B, 0),
            new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_START, 0),
            new KeyEvent(0, 0, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_START, 0),
        };
        for (KeyEvent e : events) {
            assertTrue(screen.dispatchKeyEvent(e));
        }
        assertEquals("every key reached the game, once", events.length, game.keys.size());
        for (int i = 0; i < events.length; i++) {
            assertEquals(events[i], game.keys.get(i));
        }

        // Back as the system delivers it when nothing used the key: still not closed
        screen.onBackPressed();
        assertTrue("Back does not close the map", screen.isShowing());
        ShadowDialog shadow = shadowOf(screen);
        assertFalse("not cancelable", shadow.isCancelable());

        // never focusable: a tap on the bottom screen leaves the keys with the game's window
        int flags = screen.getWindow().getAttributes().flags;
        assertTrue((flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0);
        assertTrue((flags & WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL) != 0);
        screen.dismiss();
    }
}
