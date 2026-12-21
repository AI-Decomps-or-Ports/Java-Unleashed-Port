package unleashed.android.touch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import unleashed.android.Viewport;
import unleashed.android.input.MidpKeys;

/**
 * Renders the touch overlay and the layout editor to PNG (build/touch-shots, or -Dtouch.shots.dir)
 * at 2400x1080 and 1920x1080 for looking at, and drives both views with real MotionEvents.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w914dp-h411dp-land-420dpi")
public class TouchShotTest {
    private final List<String> sent = new ArrayList<>();

    private static File dir() {
        File d = new File(System.getProperty("touch.shots.dir", "build/touch-shots"));
        d.mkdirs();
        return d;
    }

    private static void layout(View v, int w, int h) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
    }

    private static void save(Bitmap b, String name) throws Exception {
        try (FileOutputStream o = new FileOutputStream(new File(dir(), name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    /** A made-up bright level (sky, clouds, checkered ground) in the picture's place, to judge contrast. */
    private static void fakeGame(Canvas c, Viewport vp) {
        Paint p = new Paint();
        c.drawColor(0xFF000000);
        int px = Math.max(1, vp.height / 220);
        int[] sky = {0xFF2058E8, 0xFF3070F0, 0xFF4890F8, 0xFF68B0F8, 0xFF90D0F8};
        for (int i = 0; i < sky.length; i++) {
            p.setColor(sky[i]);
            c.drawRect(vp.left, vp.top + i * vp.height * 0.13f, vp.left + vp.width, vp.top + (i + 1) * vp.height * 0.13f, p);
        }
        p.setColor(0xFFF8F8F8);
        for (int i = 0; i < 4; i++) {
            float cx = vp.left + vp.width * (0.15f + 0.25f * i);
            c.drawRect(cx - 18 * px, vp.top + (30 + 12 * (i % 2)) * px, cx + 18 * px, vp.top + (38 + 12 * (i % 2)) * px, p);
            c.drawRect(cx - 10 * px, vp.top + (26 + 12 * (i % 2)) * px, cx + 10 * px, vp.top + (30 + 12 * (i % 2)) * px, p);
        }
        float ground = vp.top + vp.height * 0.65f;
        p.setColor(0xFF30B830);
        c.drawRect(vp.left, ground, vp.left + vp.width, ground + 10 * px, p);
        int sq = 16 * px;
        for (float y = ground + 10 * px; y < vp.top + vp.height; y += sq) {
            for (float x = vp.left; x < vp.left + vp.width; x += sq) {
                boolean odd = ((int) ((x - vp.left) / sq) + (int) ((y - ground) / sq)) % 2 == 1;
                p.setColor(odd ? 0xFFB86818 : 0xFFD08830);
                c.drawRect(x, y, Math.min(x + sq, vp.left + vp.width), Math.min(y + sq, vp.top + vp.height), p);
            }
        }
        p.setColor(0xFFF8D800); // a few rings
        for (int i = 0; i < 5; i++) {
            float x = vp.left + vp.width * (0.3f + i * 0.08f);
            c.drawRect(x, ground - 40 * px, x + 6 * px, ground - 34 * px, p);
        }
    }

    private TouchControlsView overlay(Context ctx, int w, int h, int gameWidth) {
        TouchControlsView v = new TouchControlsView(ctx, (code, down) -> sent.add((down ? "+" : "-") + MidpKeys.name(code)));
        v.setOpacity(70);
        v.setViewport(Viewport.fit(w, h, gameWidth, 220, false));
        layout(v, w, h);
        return v;
    }

    private void shotOverlay(TouchControlsView v, String name) throws Exception {
        int w = v.getWidth();
        int h = v.getHeight();
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        fakeGame(c, v.viewport());
        v.draw(c);
        save(b, name);
    }

    @Test
    public void overlayShots() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        TouchControlsView v = overlay(ctx, 2400, 1080, 176);
        shotOverlay(v, "overlay-2400x1080");
        TouchLayout l = v.layout();
        TouchLayout.Bounds dpad = l.bounds(TouchControl.DPAD, 2400, 1080);
        TouchLayout.Bounds jump = l.bounds(TouchControl.JUMP, 2400, 1080);
        v.tracker().pointerDown(0, dpad.cx + 80, dpad.cy - 80);
        v.tracker().pointerDown(1, jump.cx, jump.cy);
        shotOverlay(v, "overlay-2400x1080-pressed");

        shotOverlay(overlay(ctx, 1920, 1080, 176), "overlay-1920x1080");
        shotOverlay(overlay(ctx, 1920, 1080, 352), "overlay-1920x1080-widescreen-game");
        shotOverlay(overlay(ctx, 2400, 1080, 384), "overlay-2400x1080-widescreen-game");

        TouchControlsView hog = overlay(ctx, 2400, 1080, 176);
        hog.setWerehog(true);
        shotOverlay(hog, "overlay-2400x1080-werehog");
        TouchControlsView hog2 = overlay(ctx, 1920, 1080, 352);
        hog2.setWerehog(true);
        shotOverlay(hog2, "overlay-1920x1080-widescreen-werehog");
    }

    @Test
    public void roundOverlayShots() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        TouchControlsView v = overlay(ctx, 2400, 1080, 176);
        v.setRoundStyle(true);
        shotOverlay(v, "round-overlay-2400x1080");
        TouchLayout l = v.layout();
        TouchLayout.Bounds dpad = l.bounds(TouchControl.DPAD, 2400, 1080);
        TouchLayout.Bounds jump = l.bounds(TouchControl.JUMP, 2400, 1080);
        TouchLayout.Bounds boost = l.bounds(TouchControl.BOOST, 2400, 1080);
        v.tracker().pointerDown(0, dpad.cx + 80, dpad.cy - 80); // up-right
        v.tracker().pointerDown(1, jump.cx, jump.cy);
        v.tracker().pointerDown(2, boost.cx, boost.cy);
        shotOverlay(v, "round-overlay-2400x1080-pressed");
        v.releaseAll();

        TouchControlsView w = overlay(ctx, 2400, 1080, 489);
        w.setRoundStyle(true);
        shotOverlay(w, "round-overlay-2400x1080-widescreen-game");
        w.setOpacity(30);
        shotOverlay(w, "round-overlay-2400x1080-widescreen-game-30");
        TouchControlsView s = overlay(ctx, 1920, 1080, 176);
        s.setRoundStyle(true);
        shotOverlay(s, "round-overlay-1920x1080");
        TouchControlsView rh = overlay(ctx, 2400, 1080, 176);
        rh.setRoundStyle(true);
        rh.setWerehog(true);
        shotOverlay(rh, "round-overlay-2400x1080-werehog");

        String[] r = new String[2];
        TouchLayoutEditorView e = editor(ctx, null, 2400, 1080, r);
        e.setRoundStyle(true);
        e.selected = TouchControl.BOOST;
        shot(e, "round-editor-2400x1080-selected");
    }

    /** Two controls at once in the Round style: the D-pad (moving between directions) and JUMP + BOOST. */
    @Test
    public void roundOverlayHandlesMultiTouch() {
        TouchControlsView v = overlay(RuntimeEnvironment.getApplication(), 2400, 1080, 176);
        v.setRoundStyle(true);
        TouchLayout.Bounds dpad = v.layout().bounds(TouchControl.DPAD, 2400, 1080);
        TouchLayout.Bounds jump = v.layout().bounds(TouchControl.JUMP, 2400, 1080);
        TouchLayout.Bounds boost = v.layout().bounds(TouchControl.BOOST, 2400, 1080);
        float[] onRight = {dpad.cx + 90, dpad.cy};
        float[] onJump = {jump.cx, jump.cy};
        float[] onBoost = {boost.cx, boost.cy};
        v.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0, new float[][] {onRight}, new int[] {0}));
        v.onTouchEvent(event(MotionEvent.ACTION_POINTER_DOWN, 1, new float[][] {onRight, onJump}, new int[] {0, 1}));
        v.onTouchEvent(event(MotionEvent.ACTION_POINTER_DOWN, 2, new float[][] {onRight, onJump, onBoost}, new int[] {0, 1, 2}));
        assertEquals(Arrays.asList("+Right", "+2", "+5"), sent);
        v.onTouchEvent(event(MotionEvent.ACTION_POINTER_UP, 1, new float[][] {onRight, onJump, onBoost}, new int[] {0, 1, 2}));
        v.onTouchEvent(event(MotionEvent.ACTION_POINTER_UP, 1, new float[][] {onRight, onBoost}, new int[] {0, 2}));
        v.onTouchEvent(event(MotionEvent.ACTION_UP, 0, new float[][] {onRight}, new int[] {0}));
        assertEquals(Arrays.asList("+Right", "+2", "+5", "-2", "-5", "-Right"), sent);
    }

    private TouchLayoutEditorView editor(Context ctx, String saved, int w, int h, String[] result) {
        TouchLayoutEditorView e = new TouchLayoutEditorView(ctx, saved, 70,
                (vw, vh) -> Viewport.fit(vw, vh, 176, 220, false), new TouchLayoutEditorView.Actions() {
                    @Override
                    public void save(String layout) {
                        result[0] = "save";
                        result[1] = layout;
                    }

                    @Override
                    public void cancel() {
                        result[0] = "cancel";
                    }
                });
        layout(e, w, h);
        return e;
    }

    private static void shot(View v, String name) throws Exception {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        save(b, name);
    }

    @Test
    public void editorShots() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        String[] r = new String[2];
        TouchLayoutEditorView e = editor(ctx, null, 2400, 1080, r);
        shot(e, "editor-2400x1080");
        e.selected = TouchControl.JUMP;
        shot(e, "editor-2400x1080-selected");
        TouchLayoutEditorView e2 = editor(ctx, null, 1920, 1080, r);
        e2.selected = TouchControl.DPAD;
        shot(e2, "editor-1920x1080-selected");
    }

    // ---- Driving the views with MotionEvents ----

    private static MotionEvent event(int action, int index, float[][] pointers, int[] ids) {
        int n = pointers.length;
        MotionEvent.PointerProperties[] props = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] coords = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            props[i] = new MotionEvent.PointerProperties();
            props[i].id = ids[i];
            props[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            coords[i] = new MotionEvent.PointerCoords();
            coords[i].x = pointers[i][0];
            coords[i].y = pointers[i][1];
            coords[i].pressure = 1;
            coords[i].size = 1;
        }
        int a = action | (index << MotionEvent.ACTION_POINTER_INDEX_SHIFT);
        return MotionEvent.obtain(0, 0, a, n, props, coords, 0, 0, 1, 1, 0, 0, 0, 0);
    }

    @Test
    public void overlayHandlesMultiTouchEvents() {
        TouchControlsView v = overlay(RuntimeEnvironment.getApplication(), 2400, 1080, 176);
        TouchLayout.Bounds dpad = v.layout().bounds(TouchControl.DPAD, 2400, 1080);
        TouchLayout.Bounds jump = v.layout().bounds(TouchControl.JUMP, 2400, 1080);
        float[] onLeft = {dpad.cx - 90, dpad.cy};
        float[] onJump = {jump.cx, jump.cy};
        v.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0, new float[][] {onLeft}, new int[] {0}));
        v.onTouchEvent(event(MotionEvent.ACTION_POINTER_DOWN, 1, new float[][] {onLeft, onJump}, new int[] {0, 1}));
        float[] onUp = {dpad.cx, dpad.cy - 90};
        v.onTouchEvent(event(MotionEvent.ACTION_MOVE, 0, new float[][] {onUp, onJump}, new int[] {0, 1}));
        v.onTouchEvent(event(MotionEvent.ACTION_POINTER_UP, 0, new float[][] {onUp, onJump}, new int[] {0, 1}));
        assertEquals(Arrays.asList("+Left", "+2", "-Left", "+Up", "-Up"), sent);
        v.onTouchEvent(event(MotionEvent.ACTION_UP, 0, new float[][] {onJump}, new int[] {1}));
        assertEquals("-2", sent.get(sent.size() - 1));

        sent.clear();
        v.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0, new float[][] {onJump}, new int[] {7}));
        v.onTouchEvent(event(MotionEvent.ACTION_CANCEL, 0, new float[][] {onJump}, new int[] {7}));
        assertEquals(Arrays.asList("+2", "-2"), sent);
    }

    private static void tap(View v, float x, float y) {
        v.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0, new float[][] {{x, y}}, new int[] {0}));
        v.onTouchEvent(event(MotionEvent.ACTION_UP, 0, new float[][] {{x, y}}, new int[] {0}));
    }

    @Test
    public void editorDragPinchAndSave() {
        String[] r = new String[2];
        int w = 2400;
        int h = 1080;
        TouchLayoutEditorView e = editor(RuntimeEnvironment.getApplication(), null, w, h, r);
        TouchLayout.Bounds jump = e.current().bounds(TouchControl.JUMP, w, h);

        // Drag JUMP 300 px left and 100 px up.
        float[] a = {jump.cx + 10, jump.cy};
        e.onTouchEvent(event(MotionEvent.ACTION_DOWN, 0, new float[][] {a}, new int[] {0}));
        float[] a2 = {a[0] - 300, a[1] - 100};
        e.onTouchEvent(event(MotionEvent.ACTION_MOVE, 0, new float[][] {a2}, new int[] {0}));
        // A second finger 200 px away, pulled to 300 px: 1.5x bigger.
        float[] b = {a2[0], a2[1] - 200};
        e.onTouchEvent(event(MotionEvent.ACTION_POINTER_DOWN, 1, new float[][] {a2, b}, new int[] {0, 1}));
        float[] b2 = {a2[0], a2[1] - 300};
        e.onTouchEvent(event(MotionEvent.ACTION_MOVE, 0, new float[][] {a2, b2}, new int[] {0, 1}));
        e.onTouchEvent(event(MotionEvent.ACTION_POINTER_UP, 1, new float[][] {a2, b2}, new int[] {0, 1}));
        e.onTouchEvent(event(MotionEvent.ACTION_UP, 0, new float[][] {a2}, new int[] {0}));
        assertEquals(TouchControl.JUMP, e.selected);

        TouchLayout.Bounds moved = e.current().bounds(TouchControl.JUMP, w, h);
        assertEquals(jump.cx - 300, moved.cx, 1);
        assertEquals(jump.cy - 100, moved.cy, 1);
        assertEquals(jump.halfH * 1.5f, moved.halfH, 1);

        // "+" makes it bigger again.
        Rect plus = e.buttonRect(TouchLayoutEditorView.B_BIGGER);
        tap(e, plus.exactCenterX(), plus.exactCenterY());
        assertEquals(jump.halfH * 1.5f * 1.1f, e.current().bounds(TouchControl.JUMP, w, h).halfH, 1);

        Rect save = e.buttonRect(TouchLayoutEditorView.B_SAVE);
        tap(e, save.exactCenterX(), save.exactCenterY());
        assertEquals("save", r[0]);
        TouchLayout saved = TouchLayout.parse(r[1], TouchLayout.defaults(w, h, null, 1));
        assertNotNull(saved);
        assertEquals(moved.cx, saved.bounds(TouchControl.JUMP, w, h).cx, 1);
    }

    @Test
    public void editorResetSavesTheDefaultsAndCancelCancels() {
        String[] r = new String[2];
        TouchLayoutEditorView e = editor(RuntimeEnvironment.getApplication(), "1;jump:R0.5000:B0.5000:0.3000", 1920, 1080, r);
        assertEquals(0.5f, e.current().get(TouchControl.JUMP).x, 1e-4);
        e.press(TouchLayoutEditorView.B_RESET);
        assertTrue(e.current().get(TouchControl.JUMP).x < 0.3f);
        e.press(TouchLayoutEditorView.B_SAVE);
        assertEquals("save", r[0]);
        assertNull(r[1]); // the defaults: nothing stored

        TouchLayoutEditorView e2 = editor(RuntimeEnvironment.getApplication(), "1;jump:R0.5000:B0.5000:0.3000", 1920, 1080, r);
        e2.press(TouchLayoutEditorView.B_SAVE); // unchanged: the saved layout as it was
        assertEquals("1;jump:R0.5000:B0.5000:0.3000", r[1]);
        Rect cancel = e2.buttonRect(TouchLayoutEditorView.B_CANCEL);
        tap(e2, cancel.exactCenterX(), cancel.exactCenterY());
        assertEquals("cancel", r[0]);
    }
}
