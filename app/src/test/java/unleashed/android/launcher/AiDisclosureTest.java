package unleashed.android.launcher;

import unleashed.launcher.Texts;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Launcher;
import unleashed.launcher.GameFile;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.io.IOException;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** Tests the real Canvas-based launcher transitions, without a retail game file. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class AiDisclosureTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();

    private Context context;
    private File gameDir;
    private int quitCount;
    private int chooseCount;
    private int playCount;
    private final LauncherView.Actions actions = new LauncherView.Actions() {
        public void chooseGameFile() { chooseCount++; }
        public void play() { playCount++; }
        public void quit() { quitCount++; }
        public void editTouchLayout() {}
        public void musicChanged() {}
    };

    @Before
    public void setUp() throws IOException {
        context = RuntimeEnvironment.getApplication();
        assertTrue(context.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit()
                .remove(PrefKeys.AI_ACKNOWLEDGED).commit());
        gameDir = temporary.newFolder("game");
    }

    private LauncherView freshView() {
        return new LauncherView(context, actions, gameDir, "test");
    }

    private boolean acknowledged() {
        return context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
                .getBoolean(PrefKeys.AI_ACKNOWLEDGED, false);
    }

    private static void frame(LauncherView view, int width) {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, width, 540);
        Bitmap bitmap = Bitmap.createBitmap(width, 540, Bitmap.Config.ARGB_8888);
        try {
            view.draw(new Canvas(bitmap));
        } finally {
            bitmap.recycle();
        }
    }

    private static void tapWidget(LauncherView view, int widget) {
        float[] r = view.ui.widgetRect(widget);
        float x = (r[0] + r[2]) / 2 * view.ui.pointerScale();
        float y = (r[1] + r[3]) / 2 * view.ui.pointerScale();
        MotionEvent down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent up = MotionEvent.obtain(0, 1, MotionEvent.ACTION_UP, x, y, 0);
        try {
            assertTrue(view.onTouchEvent(down));
            assertTrue(view.onTouchEvent(up));
        } finally {
            down.recycle();
            up.recycle();
        }
        frame(view, view.getWidth());
    }

    private static void key(LauncherView view, int keyCode) {
        assertTrue(view.onKeyDown(keyCode, new KeyEvent(KeyEvent.ACTION_DOWN, keyCode)));
        frame(view, view.getWidth());
    }

    @Test
    public void firstRunContinueIsPersistedAndReturnsToSetup() {
        LauncherView view = freshView();
        assertEquals(Launcher.S_DISCLOSURE, view.launcher.screen);
        assertFalse(acknowledged());

        frame(view, 960); // 16:9
        assertEquals(2, view.ui.widgetCount()); // Continue and Exit
        tapWidget(view, 0);
        assertTrue(acknowledged());
        assertEquals(Launcher.S_SETUP, view.launcher.screen);
        assertEquals(0, chooseCount); // acknowledgment must not also open the file picker
        assertEquals(0, playCount);
        assertEquals(Launcher.S_SETUP, freshView().launcher.screen);
    }

    @Test
    public void firstRunBackDoesNotAcknowledgeAndCanBeReopened() {
        LauncherView view = freshView();
        frame(view, 1200);
        key(view, KeyEvent.KEYCODE_BUTTON_B);
        assertEquals(1, quitCount);
        assertFalse(acknowledged());
        assertEquals(Launcher.S_DISCLOSURE, freshView().launcher.screen);

        // The launcher also handles the phone's Back key through the same path.
        view = freshView();
        frame(view, 960);
        key(view, KeyEvent.KEYCODE_BACK);
        assertEquals(2, quitCount);
        assertFalse(acknowledged());
    }

    @Test
    public void existingInstallationGetsNoticeOnceAndCreditsCanReopenIt() throws IOException {
        // Empty marker files exercise GameFile.installed's path check, not actual game data.
        for (String path : GameFile.REQUIRED) {
            File marker = new File(gameDir, path);
            assertTrue(marker.getParentFile().isDirectory() || marker.getParentFile().mkdirs());
            assertTrue(marker.createNewFile());
        }
        assertTrue(GameFile.installed(gameDir));
        LauncherView view = freshView();
        assertEquals(Launcher.S_DISCLOSURE, view.launcher.screen);
        frame(view, 1200); // wide phone
        key(view, KeyEvent.KEYCODE_BUTTON_A);
        assertTrue(acknowledged());
        assertEquals(Launcher.S_HOME, view.launcher.screen);
        assertEquals(0, playCount);
        assertEquals(Launcher.S_HOME, freshView().launcher.screen);

        // The normal home menu still opens Credits. Its first soft key is AI INFO.
        frame(view, 960);
        tapWidget(view, 4); // fifth home button: Credits (PLAY, OPTIONS, EXTRAS, CONTROLS, CREDITS, REPORT BUG)
        assertEquals(Launcher.S_CREDITS, view.launcher.screen);
        frame(view, 960);
        tapWidget(view, 0);
        assertEquals(Launcher.S_DISCLOSURE, view.launcher.screen);
        frame(view, 960);
        assertEquals(1, view.ui.widgetCount()); // Back to Credits, no first-run Exit
        key(view, KeyEvent.KEYCODE_BUTTON_B);
        assertEquals(Launcher.S_CREDITS, view.launcher.screen);
        assertEquals(0, quitCount);
        assertTrue(acknowledged());

        frame(view, 960);
        key(view, KeyEvent.KEYCODE_BUTTON_A); // focused AI Info
        assertEquals(Launcher.S_DISCLOSURE, view.launcher.screen);
        frame(view, 960);
        tapWidget(view, 0); // Back to Credits
        assertEquals(Launcher.S_CREDITS, view.launcher.screen);
    }

    @Test
    public void noticeAndCreditsExplicitlyDescribeAiAndShowcaseDisclosure() {
        String notice = Texts.aiDevelopment("Android") + " " + Texts.AI_SHOWCASE + " " + Texts.AI_YOUR_COPY;
        assertTrue(notice.contains("decompilation"));
        assertTrue(notice.contains("Android port"));
        assertTrue(notice.contains("Claude (Anthropic)"));
        assertTrue(notice.contains("ChatGPT (OpenAI)"));
        assertTrue(notice.contains("stream"));
        assertTrue(notice.contains("YouTube"));
        assertTrue(notice.contains("showcase"));
        assertTrue(notice.contains("please mention"));
        assertTrue(notice.contains("unofficial"));
        assertTrue(notice.contains("your own copy"));
        boolean creditFound = false;
        for (String[] row : Texts.credits("phone", false)) {
            if ("AI DISCLOSURE".equals(row[0])) {
                creditFound = true;
                assertTrue(row[1].contains("Claude (Anthropic)"));
                assertTrue(row[1].contains("ChatGPT (OpenAI)"));
                assertTrue(row[1].contains("AI INFO"));
            }
        }
        assertTrue(creditFound);
    }
}
