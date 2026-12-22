package unleashed.android.launcher;

import unleashed.launcher.PrefKeys;
import unleashed.launcher.Launcher;
import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class BugReportViewTest {
    private static final class Actions implements LauncherView.Actions {
        String copied, opened;
        public void chooseGameFile() {}
        public void play() {}
        public void quit() {}
        public void editTouchLayout() {}
        public void musicChanged() {}
        @Override public boolean copyBugReport(String body) { copied = body; return true; }
        @Override public boolean openBugReport(String url) { opened = url; return true; }
    }

    private static void tap(LauncherView view, Canvas canvas, float x, float y) {
        for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent e = MotionEvent.obtain(0, 0, action, x, y, 0);
            view.onTouchEvent(e);
            e.recycle();
        }
        view.draw(canvas);
    }

    @Test public void previewRequiresExplicitOpenOrCopyAndBackReturnsToSetup() {
        Context c = RuntimeEnvironment.getApplication();
        Actions actions = new Actions();
        // the first-run AI notice was already accepted (AiDisclosureTest covers it)
        c.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean(PrefKeys.AI_ACKNOWLEDGED, true).commit();
        LauncherView v = new LauncherView(c, actions, new File(c.getFilesDir(), "not-installed"), "0.1");
        // Use the UI's virtual screen size directly to exercise the touch hit rectangles.
        int w = 960, h = 540;
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Canvas canvas = new Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888));
        v.draw(canvas);
        tap(v, canvas, 480, 505); // setup's central REPORT BUG button
        assertEquals(Launcher.S_BUG_REPORT, v.launcher.screen);
        v.draw(canvas);
        assertNull(actions.copied);
        assertNull(actions.opened);

        tap(v, canvas, 820, 395); // next page; does not open or copy
        assertNull(actions.copied);
        assertNull(actions.opened);
        tap(v, canvas, 340, 446); // COPY
        assertNotNull(actions.copied);
        assertNull(actions.opened);
        tap(v, canvas, 620, 446); // OPEN GITHUB
        assertNotNull(actions.opened);
        assertEquals(actions.copied, Uri.parse(actions.opened).getQueryParameter("body"));

        v.onKeyDown(KeyEvent.KEYCODE_BUTTON_B, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_B));
        v.draw(canvas);
        assertEquals(Launcher.S_SETUP, v.launcher.screen);
    }
}
