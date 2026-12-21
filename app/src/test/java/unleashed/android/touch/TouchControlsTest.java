package unleashed.android.touch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import unleashed.android.GameView;
import unleashed.android.Settings;
import unleashed.android.Viewport;
import unleashed.android.input.MidpKeys;

/** The glue GameActivity uses: show / hide, long-press PAUSE opens the editor, its result is applied. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "w914dp-h411dp-land-420dpi")
public class TouchControlsTest {
    private final List<String> sent = new ArrayList<>();
    private Activity activity;
    private TouchControls touch;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        FrameLayout overlay = new FrameLayout(activity);
        GameView gameView = new GameView(activity);
        touch = new TouchControls(activity, Settings.load(activity), overlay, gameView,
                (code, down) -> sent.add((down ? "+" : "-") + MidpKeys.name(code)));
        // Attached to a window as in the game (View.postDelayed, used for the long press, needs it).
        activity.setContentView(overlay);
        assertEquals(View.GONE, touch.view().getVisibility()); // hidden until GameActivity shows it
        touch.setShown(true);
        shadowOf(Looper.getMainLooper()).idle();
        w = touch.view().getWidth();
        h = touch.view().getHeight();
        assertTrue(w > h && h > 0);
        touch.view().setViewport(Viewport.fit(w, h, 176, 220, false));
    }

    private int w;
    private int h;

    @Test
    public void hidingReleasesKeys() {
        assertEquals(View.VISIBLE, touch.view().getVisibility());
        TouchLayout.Bounds jump = touch.view().layout().bounds(TouchControl.JUMP, w, h);
        touch.view().tracker().pointerDown(0, jump.cx, jump.cy);
        touch.setShown(false); // a controller connected
        assertEquals(View.GONE, touch.view().getVisibility());
        assertEquals(Arrays.asList("+2", "-2"), sent);
    }

    @Test
    public void holdingPauseOpensTheEditor() {
        TouchLayout.Bounds pause = touch.view().layout().bounds(TouchControl.PAUSE, w, h);
        ShadowActivity sa = shadowOf(activity);

        // A tap is just the key.
        touch.view().tracker().pointerDown(0, pause.cx, pause.cy);
        touch.view().tracker().pointerUp(0);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(TouchControlsView.LONG_PRESS_MS + 100));
        assertNull(sa.getNextStartedActivityForResult());

        // Held: the key, then the editor (and the key is let go).
        touch.view().tracker().pointerDown(1, pause.cx, pause.cy);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(TouchControlsView.LONG_PRESS_MS + 100));
        ShadowActivity.IntentForResult started = sa.getNextStartedActivityForResult();
        assertNotNull(started);
        assertEquals(TouchControls.REQUEST_EDIT_LAYOUT, started.requestCode);
        assertEquals(TouchLayoutEditorActivity.class.getName(), started.intent.getComponent().getClassName());
        assertEquals(Arrays.asList("+Right soft", "-Right soft", "+Right soft", "-Right soft"), sent);
        assertFalse(touch.view().tracker().isPressed(TouchControl.PAUSE));
    }

    @Test
    public void editorResultIsApplied() {
        String moved = touch.view().layout().moved(TouchControl.JUMP, 1200, 540, w, h).serialize();
        Intent data = new Intent().putExtra(TouchLayoutEditorActivity.EXTRA_LAYOUT, moved);
        assertTrue(touch.onActivityResult(TouchControls.REQUEST_EDIT_LAYOUT, Activity.RESULT_OK, data));
        assertEquals(1200, touch.view().layout().bounds(TouchControl.JUMP, w, h).cx, 1);

        // Reset to the defaults (no layout in the result).
        assertTrue(touch.onActivityResult(TouchControls.REQUEST_EDIT_LAYOUT, Activity.RESULT_OK, new Intent()));
        assertTrue(touch.view().layout().bounds(TouchControl.JUMP, w, h).cx > w * 0.68f);

        // Cancel changes nothing; other requests aren't ours.
        assertTrue(touch.onActivityResult(TouchControls.REQUEST_EDIT_LAYOUT, Activity.RESULT_CANCELED, data));
        assertTrue(touch.view().layout().bounds(TouchControl.JUMP, w, h).cx > w * 0.68f);
        assertFalse(touch.onActivityResult(1, Activity.RESULT_OK, data));
    }

    @Test
    public void editorSavesToTheInputPreferences() {
        TouchLayoutEditorActivity editor = Robolectric.buildActivity(TouchLayoutEditorActivity.class,
                TouchLayoutEditorActivity.intent(activity)).setup().get();
        editor.save("1;jump:R0.3000:B0.3000:0.2000");
        assertEquals("1;jump:R0.3000:B0.3000:0.2000", activity.getSharedPreferences(Settings.INPUT, Context.MODE_PRIVATE)
                .getString(TouchLayout.PREF_KEY, null));
        assertEquals(Activity.RESULT_OK, shadowOf(editor).getResultCode());
        assertEquals("1;jump:R0.3000:B0.3000:0.2000",
                shadowOf(editor).getResultIntent().getStringExtra(TouchLayoutEditorActivity.EXTRA_LAYOUT));
        assertTrue(editor.isFinishing());

        TouchLayoutEditorActivity again = Robolectric.buildActivity(TouchLayoutEditorActivity.class,
                TouchLayoutEditorActivity.intent(activity)).setup().get();
        again.save(null); // reset: the defaults, nothing stored
        assertNull(activity.getSharedPreferences(Settings.INPUT, Context.MODE_PRIVATE).getString(TouchLayout.PREF_KEY, null));
    }

    @Test
    public void viewportFromTheGameOnlyForTheSameScreenSize() {
        Settings s = Settings.load(activity);
        int[] vp = {700, 0, 1000, 1080};
        int[] screen = {2400, 1080};
        assertEquals(new Viewport(700, 0, 1000, 1080), TouchLayoutEditorActivity.viewportFor(s, vp, screen, 2400, 1080));
        assertEquals(Viewport.fit(1920, 1080, s.width, 220, false), TouchLayoutEditorActivity.viewportFor(s, vp, screen, 1920, 1080));
        assertEquals(Viewport.fit(2400, 1080, s.width, 220, false), TouchLayoutEditorActivity.viewportFor(s, null, null, 2400, 1080));
    }
}
