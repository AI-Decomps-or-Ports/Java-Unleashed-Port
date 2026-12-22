package unleashed.android.launcher;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import unleashed.advance.stage.GameData;
import unleashed.launcher.GameFile;
import unleashed.stages.pack.StageOverride;
import unleashed.stages.pack.TestPlayTrail;

/**
 * Coming back to the phone editor from a test-play without blocking the UI thread ("isn't
 * responding" after EXIT in the game, seen on a phone): the real EditorActivity, made again from its saved state as when the
 * system let its process go during the test-play, and resumed as when it wasn't.
 * <ul>
 * <li>The game's files, the stage and the art are read on a thread of their own while LOADING shows; the
 * lifecycle calls, each piece of work the UI thread then does and every frame stay far under the 5 s of an
 * "isn't responding" (asserted under 1 s each here, on this computer's speed; the numbers are printed).</li>
 * <li>The stage is drawn over a few frames, never all at once; the trail is read off the UI thread and drawn.</li>
 * </ul>
 * Needs the player's game file (skipped without it); its data goes into Robolectric's throwaway files folder.
 * A picture of the LOADING screen only where EDITOR_EXIT_SHOTS points.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class EditorReturnTest {
    /** Each piece of main-thread work, at this computer's speed (ms). */
    static final long MAX_MAIN_MS = 1000;

    /**
     * Robolectric's own first-time costs (its graphics, fonts, the first activity) out of the way, so the
     * times below are the editor's: a plain activity with text drawn, nothing of the editor's art.
     */
    private static boolean warmed;

    private static void warmRobolectric() {
        if (warmed) return;
        warmed = true;
        android.app.Activity a = Robolectric.buildActivity(android.app.Activity.class).setup().get();
        EditorLoadingView l = new EditorLoadingView(a);
        a.setContentView(l);
        EditorPhoneTest.layout(l, 2400, 1080);
        Bitmap b = Bitmap.createBitmap(2400, 1080, Bitmap.Config.ARGB_8888);
        for (int i = 0; i < 3; i++) l.draw(new Canvas(b));
        new EditorUi(a.getAssets());
    }

    @AfterClass
    public static void done() {
        GameData.installAlternate(null);
        StageOverride.clear();
    }

    private static File jar() {
        String c = System.getProperty("unleashed.gameJar");
        if (c == null || c.isEmpty()) c = System.getenv("UNLEASHED_GAME_JAR");
        if (c == null || c.isEmpty()) c = "/home/claude/gamefiles/game.jar";
        return new File(c);
    }

    /** The launcher's own install of the game file into the app's (throwaway) files folder. */
    private static void install() throws Exception {
        warmRobolectric();
        File jar = jar();
        Assume.assumeTrue("game jar", jar.isFile());
        Application app = RuntimeEnvironment.getApplication();
        File gameDir = new File(app.getFilesDir(), unleashed.android.AndroidHost.GAME_DIR);
        if (GameFile.installed(gameDir)) return;
        GameFile.Check ck;
        try (InputStream in = new FileInputStream(jar)) {
            ck = GameFile.check(in);
        }
        assertTrue(ck.message, ck.ok);
        assertNull(GameFile.install(ck, gameDir, new GameFile.Progress() {
            @Override public void update(int step, double frac, String status) {}
            @Override public boolean cancelled() { return false; }
        }));
        app.getSharedPreferences("editor", Context.MODE_PRIVATE).edit().putBoolean("tourOffered", true).commit();
    }

    /**
     * Runs the main looper until the editor has taken the screen from LOADING (the loading thread done); the
     * longest single piece of main-thread work on the way goes into {@code longest[0]} (ms).
     */
    static EditorView awaitEditor(EditorActivity act, long[] longest) throws Exception {
        for (int k = 0; k < 3000; k++) {
            long t = System.nanoTime();
            ShadowLooper.idleMainLooper();
            if (longest != null) longest[0] = Math.max(longest[0], (System.nanoTime() - t) / 1_000_000);
            View c = ((ViewGroup) act.findViewById(android.R.id.content)).getChildAt(0);
            if (c instanceof EditorView) return (EditorView) c;
            Thread.sleep(20);
        }
        throw new AssertionError("the editor didn't load in 60 s");
    }

    static EditorView awaitEditor(EditorActivity act) throws Exception {
        return awaitEditor(act, null);
    }

    /** A trail as the game writes it, for level 0, newer than {@code since}. */
    private static void writeTrail(File dir) throws Exception {
        StringBuilder b = new StringBuilder(TestPlayTrail.HEADER + "\nL 0 16\n");
        for (int i = 0; i < 4000; i++) b.append("P ").append(80 + i).append(' ').append(160).append('\n');
        b.append("D 4100 160\n");
        dir.mkdirs();
        Files.write(new File(dir, TestPlayTrail.FILE).toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static long ms(long t0) {
        return (System.nanoTime() - t0) / 1_000_000;
    }

    @Test
    public void madeAgainAfterATestPlayTheUiThreadIsNeverBlocked() throws Exception {
        install();
        Application app = RuntimeEnvironment.getApplication();
        writeTrail(EditorActivity.testPlayDir(app));
        // the state EditorActivity saved when the game started (the stage of the game's level 0, unchanged)
        Bundle state = new Bundle();
        state.putInt("ed.level", 0);
        state.putString("ed.fileName", null);
        state.putBoolean("ed.dirty", false);
        state.putLong("ed.playLaunched", System.currentTimeMillis() - 5000);
        state.putFloatArray("ed.view", new float[] {0, 0, 1f, 0});

        // the loading thread is held until the screen is up: the lifecycle calls are timed alone, and LOADING seen
        java.util.concurrent.CountDownLatch gate = new java.util.concurrent.CountDownLatch(1);
        EditorActivity.loadGate = gate;
        long t0 = System.nanoTime();
        ActivityController<EditorActivity> c;
        try {
            c = Robolectric.buildActivity(EditorActivity.class).create(state).start()
                    .restoreInstanceState(state).postCreate(state).resume().visible();
        } finally {
            EditorActivity.loadGate = null;
        }
        long lifecycle = ms(t0);
        EditorActivity act = c.get();
        View first = ((ViewGroup) act.findViewById(android.R.id.content)).getChildAt(0);
        boolean loadingShown = first instanceof EditorLoadingView;
        if (loadingShown) loadingShot((EditorLoadingView) first);
        gate.countDown();

        long[] longest = {0};
        long t1 = System.nanoTime();
        EditorView v = awaitEditor(act, longest);
        assertTrue("the editor is on the screen", v.isAttachedToWindow());
        long loadWait = ms(t1);
        assertNotNull(EditorActivity.loadThread);
        assertNotSame("the game's files and the stage are read off the UI thread", Looper.getMainLooper().getThread(), EditorActivity.loadThread);

        // the first frames on a 2400 x 1080 screen: each one bounded, the stage complete after a few
        EditorPhoneTest.layout(v, 2400, 1080);
        long worstFrame = 0, total = 0;
        int frames = 0;
        Bitmap b = Bitmap.createBitmap(2400, 1080, Bitmap.Config.ARGB_8888);
        do {
            long t = System.nanoTime();
            v.draw(new Canvas(b));
            long f = ms(t);
            worstFrame = Math.max(worstFrame, f);
            total += f;
            frames++;
        } while (v.piecesPending && frames < 500);
        // the trail: read off the UI thread, then drawn
        for (int k = 0; k < 500 && v.trail.isEmpty(); k++) {
            ShadowLooper.idleMainLooper();
            Thread.sleep(10);
        }
        System.out.printf("editor made again after a test-play: lifecycle calls %d ms on the UI thread, LOADING for %d ms"
                + " (longest UI-thread piece %d ms), %d frames to the whole stage (worst %d ms, %d ms in all)%n",
                lifecycle, loadWait, longest[0], frames, worstFrame, total);
        assertTrue("LOADING shows while the editor loads", loadingShown);
        assertTrue("the lifecycle calls return at once: " + lifecycle + " ms", lifecycle < MAX_MAIN_MS);
        assertTrue("no long piece of UI-thread work: " + longest[0] + " ms", longest[0] < MAX_MAIN_MS);
        assertTrue("no long frame: " + worstFrame + " ms", worstFrame < MAX_MAIN_MS);
        assertTrue("the stage was drawn whole", !v.piecesPending);
        assertTrue("the trail came back", !v.trail.isEmpty());
        c.pause().stop().destroy();
    }

    @Test
    public void backWithoutBeingMadeAgainReadsTheTrailOffTheUiThread() throws Exception {
        install();
        ActivityController<EditorActivity> c = Robolectric.buildActivity(EditorActivity.class).setup();
        EditorActivity act = c.get();
        EditorView v = awaitEditor(act);
        EditorPhoneTest.layout(v, 2400, 1080);
        EditorPhoneTest.frame(v);
        c.pause().stop();
        // the game ran and wrote its trail
        java.lang.reflect.Field f = EditorActivity.class.getDeclaredField("playLaunched");
        f.setAccessible(true);
        f.setLong(act, System.currentTimeMillis() - 5000);
        writeTrail(EditorActivity.testPlayDir(act));
        long t0 = System.nanoTime();
        c.restart().start().resume();
        long resume = ms(t0);
        long t1 = System.nanoTime();
        Bitmap b = EditorPhoneTest.frame(v);
        long frame = ms(t1);
        for (int k = 0; k < 500 && v.trail.isEmpty(); k++) {
            ShadowLooper.idleMainLooper();
            Thread.sleep(10);
        }
        System.out.printf("back to the editor (not made again): resume %d ms on the UI thread, first frame %d ms%n", resume, frame);
        assertNotNull(b);
        assertTrue("resume returns at once: " + resume + " ms", resume < MAX_MAIN_MS);
        assertTrue("the trail came back", !v.trail.isEmpty());
    }

    private static void loadingShot(EditorLoadingView l) throws Exception {
        String dir = System.getenv("EDITOR_EXIT_SHOTS");
        EditorPhoneTest.layout(l, 2400, 1080);
        Bitmap b = Bitmap.createBitmap(2400, 1080, Bitmap.Config.ARGB_8888);
        l.draw(new Canvas(b));
        if (dir == null || dir.isEmpty()) return;
        File d = new File(dir);
        d.mkdirs();
        try (FileOutputStream o = new FileOutputStream(new File(d, "8-editor-loading-screen.png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }
}
