package unleashed.android.touch;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Arrays;

import unleashed.android.Viewport;
import unleashed.port.KeyPrompts;

/**
 * BUTTON PROMPTS on the touch buttons (TouchFaces): YOUR CONTROLS shows the buttons' pictures, ORIGINAL their
 * key numbers, in both styles and for the Werehog. Also renders full screens for looking at, with a real game
 * frame behind when one is given: environment TOUCH_FACE_FRAME_DAY / TOUCH_FACE_FRAME_WERE (PNG, 176x220 or
 * wider), output to TOUCH_FACE_SHOTS_DIR (default build/touch-face-shots). Game frames stay outside git.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w914dp-h411dp-land-420dpi")
public class TouchFaceShotTest {
    @After
    public void reset() {
        KeyPrompts.enabled = false;
        TouchFaces.werehog = false;
    }

    private static File dir() {
        String d = System.getenv("TOUCH_FACE_SHOTS_DIR");
        File f = new File(d != null ? d : "build/touch-face-shots");
        f.mkdirs();
        return f;
    }

    private static TouchControlsView overlay(Context ctx, int w, int h, int gameWidth, boolean round, boolean werehog) {
        TouchControlsView v = new TouchControlsView(ctx, (code, down) -> { });
        v.setOpacity(70);
        v.setRoundStyle(round);
        v.setViewport(Viewport.fit(w, h, gameWidth, 220, false));
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        v.setWerehog(werehog);
        return v;
    }

    /** The screen with the game frame (nearest, whole pixels) and the controls over it. */
    private static Bitmap render(TouchControlsView v, Bitmap frame) {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(0xFF000000);
        Viewport vp = v.viewport();
        Paint p = new Paint();
        p.setFilterBitmap(false);
        if (frame != null) {
            c.drawBitmap(frame, null, new Rect(vp.left, vp.top, vp.left + vp.width, vp.top + vp.height), p);
        } else {
            p.setColor(0xFF4890F8);
            c.drawRect(vp.left, vp.top, vp.left + vp.width, vp.top + vp.height, p);
        }
        v.draw(c);
        return b;
    }

    private static int[] region(Bitmap b, TouchLayout.Bounds r) {
        int x = Math.round(r.cx - r.halfW), y = Math.round(r.cy - r.halfH), w = Math.round(2 * r.halfW), h = Math.round(2 * r.halfH);
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, x, y, w, h);
        return px;
    }

    @Test
    public void facesReplaceTheNumbersOnlyWithYourControls() {
        Context ctx = RuntimeEnvironment.getApplication();
        for (boolean round : new boolean[] {false, true}) {
            KeyPrompts.enabled = false;
            TouchControlsView off = overlay(ctx, 2400, 1080, 176, round, false);
            Bitmap a = render(off, null);
            KeyPrompts.enabled = true;
            TouchControlsView on = overlay(ctx, 2400, 1080, 176, round, false);
            Bitmap b = render(on, null);
            TouchLayout.Bounds jump = on.layout().bounds(TouchControl.JUMP, 2400, 1080);
            TouchLayout.Bounds pause = on.layout().bounds(TouchControl.PAUSE, 2400, 1080);
            assertFalse((round ? "round" : "classic") + " JUMP shows a picture with YOUR CONTROLS",
                    Arrays.equals(region(a, jump), region(b, jump)));
            assertTrue("PAUSE has no face: the same either way", Arrays.equals(region(a, pause), region(b, pause)));
        }
    }

    @Test
    public void theWerehogHasHisOwnFaces() {
        KeyPrompts.enabled = true;
        TouchFaces.werehog = false;
        int[] day = TouchFaces.picture(TouchControl.BOOST, "classic", "C1");
        TouchFaces.werehog = true;
        int[] were = TouchFaces.picture(TouchControl.BOOST, "classic", "C1");
        assertNotNull(day);
        assertNotNull(were);
        assertFalse("his 5 is his attack", Arrays.equals(day, were));
        assertNull("the D-pad keeps its arrows", TouchFaces.picture(TouchControl.DPAD, "classic", "C1"));
        KeyPrompts.enabled = false;
        assertNull("ORIGINAL: the numbers", TouchFaces.picture(TouchControl.JUMP, "classic", "C1"));
    }

    @Test
    public void screens() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        Bitmap day = load(System.getenv("TOUCH_FACE_FRAME_DAY"));
        Bitmap were = load(System.getenv("TOUCH_FACE_FRAME_WERE"));
        int[][] sizes = {{2400, 1080}, {1920, 1080}};
        for (int[] s : sizes) {
            for (boolean round : new boolean[] {true, false}) {
                for (boolean hog : new boolean[] {false, true}) {
                    Bitmap frame = hog ? were : day;
                    int gw = frame != null ? frame.getWidth() : 176;
                    for (boolean on : new boolean[] {true, false}) {
                        KeyPrompts.enabled = on;
                        TouchControlsView v = overlay(ctx, s[0], s[1], gw, round, hog);
                        String name = (round ? "round" : "classic") + "-" + (hog ? "werehog" : "day") + "-"
                                + (on ? "your-controls" : "original") + "-" + s[0] + "x" + s[1];
                        save(render(v, frame), name);
                    }
                }
            }
        }
    }

    private static Bitmap load(String path) {
        if (path == null || !new File(path).isFile()) return null;
        return BitmapFactory.decodeFile(path);
    }

    private static void save(Bitmap b, String name) throws Exception {
        try (FileOutputStream o = new FileOutputStream(new File(dir(), name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }
}
