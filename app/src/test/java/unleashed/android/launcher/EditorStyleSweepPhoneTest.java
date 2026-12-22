package unleashed.android.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.view.MotionEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;
import unleashed.editor.JavaStages;
import unleashed.editor.StageDoc;
import unleashed.editor.StyleSweep;
import unleashed.editor.StyleSwitch;

/**
 * STYLE's change-over on the phone (and the Duo's panel): the old picture until the new one is made, the front
 * sweeping tile column by tile column (new left of it, old right of it), a touch ending it at once, a second
 * switch going straight to its target, and the end the same as an instant switch. Needs both jars (as
 * EditorPhoneTest); frames are game art, written only where STYLE_SWEEP_FRAMES points (outside git).
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class EditorStyleSweepPhoneTest {
    static File frames;

    @BeforeClass
    public static void jars() throws Exception {
        EditorPhoneTest.jars();
        String dir = System.getenv("STYLE_SWEEP_FRAMES");
        if (dir != null && !dir.isEmpty()) {
            frames = new File(dir);
            frames.mkdirs();
        }
    }

    @AfterClass
    public static void done() {
        StyleSwitch.setStyle(null);
        GameData.installAlternate(null);
    }

    @After
    public void ownStyle() {
        StyleSwitch.setStyle(null);
    }

    static final class Host implements EditorView.Host {
        final File dir;

        Host(String name) {
            dir = new File(System.getProperty("java.io.tmpdir"), "style-sweep-" + name);
            dir.mkdirs();
        }

        @Override public void close() {}
        @Override public String save(StageDoc doc, String name) { return name; }
        @Override public List<String> files() { return new ArrayList<>(); }
        @Override public StageDoc open(String name) { return null; }
        @Override public String testPlay(StageDoc doc, int[] start) { return null; }
        @Override public void vibrate() {}
        @Override public void askText(String title, String value, java.util.function.Consumer<String> done) { done.accept(null); }
        @Override public File editorDir() { return dir; }
        @Override public boolean firstRun() { return false; }
    }

    /** A view on {@code doc} at w x h, zoom {@code zoom} (0: fit), the hint away. */
    static EditorView view(StageDoc doc, int w, int h, float zoom, float viewX, float viewY) {
        EditorView v = new EditorView(Robolectric.buildActivity(EditorPhoneTest.RecordingActivity.class).setup().get(), new Host("v"), doc);
        EditorPhoneTest.layout(v, w, h);
        EditorPhoneTest.frame(v);
        v.fit();
        if (zoom > 0) {
            v.zoom = zoom;
            int[] st = EditorPhoneTest.startOf(doc);
            v.centreOn(st[0], st[1]);
        }
        if (!Float.isNaN(viewX)) {
            v.viewX = viewX;
            v.viewY = viewY;
        }
        v.hintAt = android.os.SystemClock.uptimeMillis() - EditorView.HINT_MS - EditorView.HINT_SLIDE_MS - 1000;
        EditorPhoneTest.frame(v);
        return v;
    }

    /** The stage area clear of the toast at its bottom: {x0, y0, x1, y1} screen px. */
    static int[] stageBox(EditorView v) {
        float u = v.unit();
        return new int[] {Math.round((EditorView.TOOLS_W + 4) * u), Math.round((EditorView.TOP + 4) * u), v.getWidth() - 4,
            Math.round((v.stageBottom() - 70) * u)};
    }

    /** Pixels that differ between a and b in columns [x0, x1) of box. */
    static int differ(Bitmap a, Bitmap b, int[] box, int x0, int x1) {
        int n = 0;
        for (int y = box[1]; y < box[3]; y++) {
            for (int x = Math.max(box[0], x0); x < Math.min(box[2], x1); x++) if (a.getPixel(x, y) != b.getPixel(x, y)) n++;
        }
        return n;
    }

    /** Waits (the UI thread idle) until the other style is ready for the view's stage and its waiting tasks ran. */
    static void warm(EditorView v) throws Exception {
        v.styleWarm.start(v.editor.doc());
        for (int i = 0; i < 1200 && (!v.styleWarm.ready(v.editor.doc()) || v.styleWarm.loading()); i++) {
            Thread.sleep(25);
            ShadowLooper.idleMainLooper();
        }
        ShadowLooper.idleMainLooper();
        assertTrue("the other style got ready", v.styleWarm.ready(v.editor.doc()));
    }

    static void idle(long ms) {
        ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS);
    }

    static void touch(EditorView v, int action, float x, float y) {
        EditorPhoneTest.touch(v, action, x, y);
    }

    /** The old picture while the new one is made, then a sweep: new left of the front, old right of it; then as instant. */
    @Test
    public void sweepsThenAsInstant() throws Exception {
        Assume.assumeTrue("both jars", EditorPhoneTest.classic && EditorPhoneTest.mobile);
        for (float zoom : new float[] {3, 0}) {
            StageDoc d = JavaStages.open(2);
            EditorView v = view(d, 1600, 720, zoom, Float.NaN, Float.NaN);
            float vx = v.viewX, vy = v.viewY, z = v.zoom;
            warm(v);
            Bitmap before = EditorPhoneTest.frame(v);
            int[] box = stageBox(v);

            v.toggleStyle(GameVariant.CLASSIC);
            assertEquals("the style at once (editing goes on in it)", GameVariant.MOBILE, StyleSwitch.style());
            assertTrue(v.sweep.preparing());
            Bitmap preparing = EditorPhoneTest.frame(v);
            assertEquals("until the new pictures are made: the old picture", 0, differ(before, preparing, box, 0, v.getWidth()));

            ShadowLooper.idleMainLooper(); // the new pictures, then the sweep starts
            assertFalse(v.sweep.preparing());
            long start = android.os.SystemClock.uptimeMillis();
            assertTrue(v.sweep.active(start));

            // the end state, drawn by a view switched at once
            EditorView inst = view(d, 1600, 720, z, vx, vy);
            Bitmap instant = EditorPhoneTest.frame(inst);
            dump(before, "before-" + zoom);
            dump(instant, "instant-" + zoom);
            assertTrue("the styles look different", differ(before, instant, box, 0, v.getWidth()) > 1000);

            idle(StyleSweep.SWEEP_MS / 2);
            Bitmap mid = EditorPhoneTest.frame(v);
            float front = v.sweepFront(android.os.SystemClock.uptimeMillis());
            assertTrue("mid-way the front is in the view", front > box[0] + 100 && front < box[2] - 100);
            int margin = Math.round(2 * v.unit()) * 14; // the edge and the sparkles beside it
            assertEquals("left of the front: the new style", 0, differ(instant, mid, box, 0, Math.round(front) - margin));
            assertEquals("right of the front: the old one", 0, differ(before, mid, box, Math.round(front) + margin, v.getWidth()));
            int edge = 0;
            for (int y = box[1]; y < box[3]; y++) if (mid.getPixel(Math.round(front), y) == 0xFFFDF24C) edge++;
            assertTrue("the edge along the front", edge > (box[3] - box[1]) / 2);

            idle(StyleSweep.SWEEP_MS);
            assertFalse("over by itself", v.sweep.active(android.os.SystemClock.uptimeMillis()));
            Bitmap after = EditorPhoneTest.frame(v);
            assertEquals("the end: as an instant switch", 0, differ(instant, after, box, 0, v.getWidth()));
            StyleSwitch.setStyle(null);
        }
    }

    /** The 240x320 jar's files, noting which thread opens each. */
    static final class Recording implements unleashed.port.Host {
        final unleashed.port.Host files;
        final java.util.concurrent.ConcurrentLinkedQueue<String> threads = new java.util.concurrent.ConcurrentLinkedQueue<>();

        Recording(File jar) throws Exception {
            files = new GameData.FileHost(jar);
        }

        @Override public java.io.InputStream openResource(String path) {
            threads.add(Thread.currentThread().getName());
            return files.openResource(path);
        }

        @Override public int screenWidth() { return 0; }
        @Override public int screenHeight() { return 0; }
        @Override public void present(int[] argb, int width, int height) {}
        @Override public String appProperty(String key) { return null; }
        @Override public File storageDir() { return null; }
        @Override public unleashed.port.SoundPlayer createSoundPlayer(byte[] data, String mimeType) { return null; }
        @Override public void exit() {}

        int on(String thread) {
            int n = 0;
            for (String t : threads) if (t.equals(thread)) n++;
            return n;
        }
    }

    static File mobileJar() {
        String m = System.getenv("UNLEASHED_MOBILE_JAR");
        return new File(m == null || m.isEmpty() ? "/home/claude/gamefiles/game_240x320_v125.jar" : m);
    }

    /**
     * The first STYLE press before the other style is ready: the editor keeps working (no jar read on the UI thread),
     * the button says LOADING..., and the switch with its sweep comes once it is ready, ending as an instant switch.
     */
    @Test
    public void firstSwitchBeforeReady() throws Exception {
        Assume.assumeTrue("both jars", EditorPhoneTest.classic && EditorPhoneTest.mobile);
        Recording rec = new Recording(mobileJar());
        GameData.installAlternate(rec);
        try {
            StyleSwitch.clear();
            StageDoc d = JavaStages.open(2);
            EditorView v = view(d, 1600, 720, 3, Float.NaN, Float.NaN);
            int[] box = stageBox(v);
            String ui = Thread.currentThread().getName();
            rec.threads.clear();
            long t0 = System.nanoTime();
            v.toggleStyle(GameVariant.CLASSIC);
            long ms = (System.nanoTime() - t0) / 1_000_000;
            assertTrue("the press waits for the other style", v.styleLoading);
            assertNull("the style stays until it is ready", StyleSwitch.style());
            assertTrue("the press is quick: " + ms + " ms", ms < 300);
            // the editor goes on meanwhile: frames draw, a tool changes
            EditorPhoneTest.frame(v);
            v.setTool(EditorView.T_ERASE);
            EditorPhoneTest.frame(v);
            for (int i = 0; i < 1200 && v.styleLoading; i++) {
                Thread.sleep(25);
                ShadowLooper.idleMainLooper();
            }
            assertFalse("ready: the switch ran", v.styleLoading);
            assertEquals(GameVariant.MOBILE, StyleSwitch.style());
            ShadowLooper.idleMainLooper(); // the new pictures, then the sweep
            assertTrue(v.sweep.active(android.os.SystemClock.uptimeMillis()));
            idle(StyleSweep.SWEEP_MS / 2);
            EditorPhoneTest.frame(v);
            idle(StyleSweep.SWEEP_MS);
            v.hintAt = android.os.SystemClock.uptimeMillis() - EditorView.HINT_MS - EditorView.HINT_SLIDE_MS - 1000;
            Bitmap after = EditorPhoneTest.frame(v);
            assertTrue("the other jar was read in the background", rec.on("style-warm") > 0);
            assertEquals("never on the UI thread", 0, rec.on(ui));
            EditorView inst = view(d, 1600, 720, 3, v.viewX, v.viewY);
            inst.setTool(EditorView.T_ERASE);
            inst.hintAt = v.hintAt;
            assertEquals("the end: as an instant switch", 0, differ(EditorPhoneTest.frame(inst), after, box, 0, v.getWidth()));
        } finally {
            GameData.installAlternatePath(mobileJar());
        }
    }

    /** Two presses before it is ready: the style stays as it was, as two instant switches would leave it. */
    @Test
    public void twoPressesBeforeReady() throws Exception {
        Assume.assumeTrue("both jars", EditorPhoneTest.classic && EditorPhoneTest.mobile);
        StyleSwitch.clear();
        StageDoc d = JavaStages.open(2);
        EditorView v = view(d, 1600, 720, 3, Float.NaN, Float.NaN);
        v.toggleStyle(GameVariant.CLASSIC);
        assertTrue(v.styleLoading);
        v.toggleStyle(GameVariant.CLASSIC);
        assertFalse(v.styleLoading);
        for (int i = 0; i < 1200 && v.styleWarm.loading(); i++) {
            Thread.sleep(25);
            ShadowLooper.idleMainLooper();
        }
        ShadowLooper.idleMainLooper();
        assertNull("still its own style", StyleSwitch.style());
        assertFalse("no sweep", v.sweep.active(android.os.SystemClock.uptimeMillis()));
    }

    /** A touch (or a key) ends it at once: the new style everywhere; editing isn't held up. */
    @Test
    public void inputEndsItAtOnce() throws Exception {
        Assume.assumeTrue("both jars", EditorPhoneTest.classic && EditorPhoneTest.mobile);
        StageDoc d = JavaStages.open(2);
        EditorView v = view(d, 1600, 720, 3, Float.NaN, Float.NaN);
        float vx = v.viewX, vy = v.viewY;
        int[] box = stageBox(v);
        warm(v);
        v.toggleStyle(GameVariant.CLASSIC);
        ShadowLooper.idleMainLooper();
        idle(100);
        assertTrue(v.sweep.active(android.os.SystemClock.uptimeMillis()));
        float x = (EditorView.TOOLS_W + 200) * v.unit(), y = 200 * v.unit();
        touch(v, MotionEvent.ACTION_DOWN, x, y);
        assertFalse("a touch ends it", v.sweep.active(android.os.SystemClock.uptimeMillis()));
        touch(v, MotionEvent.ACTION_UP, x, y);
        Bitmap now = EditorPhoneTest.frame(v);
        EditorView inst = view(d, 1600, 720, 3, v.viewX, v.viewY);
        assertEquals("the tap didn't move the view", vx, v.viewX, 0.01f);
        assertEquals(vy, v.viewY, 0.01f);
        assertEquals("the new style everywhere at once", 0, differ(EditorPhoneTest.frame(inst), now, box, 0, v.getWidth()));

        // a key while the pictures are made: the sweep never starts
        v.toggleStyle(GameVariant.MOBILE);
        assertNull(StyleSwitch.style());
        assertTrue(v.sweep.preparing());
        v.onKeyDown(android.view.KeyEvent.KEYCODE_DPAD_RIGHT, new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DPAD_RIGHT));
        ShadowLooper.idleMainLooper();
        assertFalse("a key ends it before it starts", v.sweep.active(android.os.SystemClock.uptimeMillis()));
    }

    /** A second switch mid-sweep goes straight to its own target, cleanly, and ends as that instant switch. */
    @Test
    public void secondSwitchMidSweep() throws Exception {
        Assume.assumeTrue("both jars", EditorPhoneTest.classic && EditorPhoneTest.mobile);
        StageDoc d = JavaStages.open(2);
        EditorView v = view(d, 1600, 720, 3, Float.NaN, Float.NaN);
        int[] box = stageBox(v);
        warm(v);
        Bitmap own = EditorPhoneTest.frame(v);
        v.toggleStyle(GameVariant.CLASSIC);
        ShadowLooper.idleMainLooper();
        idle(200);
        EditorPhoneTest.frame(v);
        // the STYLE button again (the tap's touch ends the first sweep; toggleStyle on its own does too)
        v.toggleStyle(GameVariant.MOBILE);
        assertNull("straight to the new target", StyleSwitch.style());
        assertTrue(v.sweep.preparing());
        ShadowLooper.idleMainLooper();
        idle(StyleSweep.SWEEP_MS / 2);
        Bitmap mid = EditorPhoneTest.frame(v);
        float front = v.sweepFront(android.os.SystemClock.uptimeMillis());
        int margin = Math.round(2 * v.unit()) * 14; // the edge and the sparkles beside it
        assertEquals("left of the front: the stage's own style again", 0, differ(own, mid, box, 0, Math.round(front) - margin));
        assertTrue("right of it: the MOBILE picture, whole (not the half-swept one)", differ(own, mid, box, Math.round(front) + margin, v.getWidth()) > 500);
        idle(StyleSweep.SWEEP_MS);
        assertEquals("ends as its own style", 0, differ(own, EditorPhoneTest.frame(v), box, 0, v.getWidth()));
    }

    /** The Duo's panel sweeps along with the top screen, and a touch on it ends both. */
    @Test
    public void duoPanelSweepsAlong() throws Exception {
        Assume.assumeTrue("both jars", EditorPhoneTest.classic && EditorPhoneTest.mobile);
        EditorPhoneTest.RecordingActivity act = Robolectric.buildActivity(EditorPhoneTest.RecordingActivity.class).setup().get();
        StageDoc d = JavaStages.open(2);
        EditorView ed = new EditorView(act, new Host("duo"), d);
        EditorPhoneTest.layout(ed, 1920, 1080);
        EditorPhoneTest.frame(ed);
        ed.fit();
        ed.mapElsewhere = true;
        ed.tab = EditorView.TAB_TILES;
        EditorDuoScreen.MapView map = new EditorDuoScreen.MapView(act, ed);
        EditorPhoneTest.layout(map, 1080, 1240);
        ed.duoPanel = map;
        warm(ed);
        Bitmap old = EditorPhoneTest.frame(map);
        ed.toggleStyle(GameVariant.CLASSIC);
        EditorPhoneTest.frame(map); // it keeps its old picture
        ShadowLooper.idleMainLooper();
        idle(StyleSweep.SWEEP_MS / 2);
        Bitmap mid = EditorPhoneTest.frame(map);
        if (frames != null) {
            try (FileOutputStream o = new FileOutputStream(new File(frames, "duo-panel-mid-sweep.png"))) {
                mid.compress(Bitmap.CompressFormat.PNG, 100, o);
            }
        }
        int front = ed.sweep.front(android.os.SystemClock.uptimeMillis(), 0, 270, 8) * 4; // frame px (scale 4 on 1080 x 1240)
        assertTrue(front > 200 && front < 900);
        int right = 0, rightAll = 0;
        for (int y = 0; y < mid.getHeight(); y += 4) {
            for (int x = front + 80; x < mid.getWidth(); x += 4) {
                rightAll++;
                if (mid.getPixel(x, y) == old.getPixel(x, y)) right++;
            }
        }
        assertEquals("right of the front: the panel as it was", rightAll, right);
        Bitmap after;
        long t = android.os.SystemClock.uptimeMillis();
        map.onTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, 900, 1200, 0));
        map.onTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, 900, 1200, 0));
        assertFalse("a touch on the panel ends it", ed.sweep.active(android.os.SystemClock.uptimeMillis()));
        after = EditorPhoneTest.frame(map);
        assertTrue("the new style's tiles in the panel", differ(old, after, new int[] {0, 0, after.getWidth(), after.getHeight()}, 0, after.getWidth()) > 0);
    }

    /**
     * Frames of the switch both ways at 60 a second of the view's own clock (for the owner's clip), only where
     * STYLE_SWEEP_FRAMES points: CLASSIC to MOBILE, a pause, and back.
     */
    @Test
    public void framesForTheClip() throws Exception {
        Assume.assumeTrue("both jars", EditorPhoneTest.classic && EditorPhoneTest.mobile);
        Assume.assumeTrue("STYLE_SWEEP_FRAMES", frames != null);
        StageDoc d = JavaStages.open(2);
        EditorView v = view(d, 1600, 720, 3, Float.NaN, Float.NaN);
        int[] st = EditorPhoneTest.startOf(d);
        v.centreOn(st[0] + 200, st[1] - 24); // more of the stage than the start's left end
        warm(v);
        int[] n = {0};
        hold(v, 30, n);
        v.toggleStyle(GameVariant.CLASSIC);
        EditorPhoneTest.frame(v); // the frame the STYLE button is drawn in (its time isn't a frame of the clip)
        ShadowLooper.idleMainLooper();
        hold(v, 75, n);
        v.toggleStyle(GameVariant.MOBILE);
        EditorPhoneTest.frame(v); // the frame the STYLE button is drawn in (its time isn't a frame of the clip)
        ShadowLooper.idleMainLooper();
        hold(v, 75, n);
    }

    static void dump(Bitmap b, String name) throws Exception {
        String d = System.getenv("STYLE_SWEEP_DEBUG");
        if (d == null) return;
        try (FileOutputStream o = new FileOutputStream(new File(d, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    private static void hold(EditorView v, int count, int[] n) throws Exception {
        for (int i = 0; i < count; i++) {
            write(v, n);
            idle((n[0] * 1000L) / 60 - ((n[0] - 1) * 1000L) / 60); // 60 frames a second, exactly
        }
    }

    private static void write(EditorView v, int[] n) throws Exception {
        Bitmap b = EditorPhoneTest.frame(v);
        try (FileOutputStream o = new FileOutputStream(new File(frames, String.format("f%04d.png", n[0]++)))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }
}
