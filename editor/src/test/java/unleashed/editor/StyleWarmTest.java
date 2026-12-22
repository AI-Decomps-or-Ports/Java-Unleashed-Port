package unleashed.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;

/**
 * Getting the other style ready off the UI thread (StyleWarm, StyleSwitch.prepare): the other jar is read on the
 * background thread only, and a first switch afterwards reads nothing and draws no tile anew. Needs both jars.
 */
public class StyleWarmTest {
    static boolean haveBoth;
    static File mobileJar;

    /** The 240x320 jar's files, noting which thread opens each. */
    static final class Recording implements unleashed.port.Host {
        final unleashed.port.Host files;
        final ConcurrentLinkedQueue<String> threads = new ConcurrentLinkedQueue<String>();

        Recording(File jar) throws Exception {
            files = new GameData.FileHost(jar);
        }

        @Override public InputStream openResource(String path) {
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

    @BeforeClass
    public static void install() throws Exception {
        boolean classic = EditorTest.installGameJar();
        mobileJar = new File(System.getProperty("unleashed.mobileJar", "/home/claude/gamefiles/game_240x320_v125.jar"));
        haveBoth = classic && mobileJar.isFile() && GameVariant.current() == GameVariant.CLASSIC;
    }

    @AfterClass
    public static void uninstall() {
        StyleSwitch.setStyle(null);
        GameData.installAlternate(null);
        StyleSwitch.clear();
    }

    @After
    public void ownStyle() {
        StyleSwitch.setStyle(null);
    }

    static void waitReady(StyleWarm w, StageDoc d) throws Exception {
        for (int i = 0; i < 1200 && !w.ready(d); i++) Thread.sleep(25);
        assertTrue("ready within 30 s", w.ready(d));
    }

    /** The other jar is read on the background thread; the first switch after it reads nothing and makes no tile. */
    @Test
    public void readyOffTheUiThread() throws Exception {
        Assume.assumeTrue("both jars", haveBoth);
        Recording rec = new Recording(mobileJar);
        GameData.installAlternate(rec);
        StyleSwitch.clear();
        StageDoc d = JavaStages.open(2);
        ConcurrentLinkedQueue<Runnable> ui = new ConcurrentLinkedQueue<Runnable>();
        StyleWarm w = new StyleWarm(ui::add);
        assertFalse(w.ready(d));
        String me = Thread.currentThread().getName();
        rec.threads.clear();
        w.start(d);
        w.start(d); // once is enough
        assertEquals(1, w.started);
        assertTrue(w.loading());
        waitReady(w, d);
        for (int i = 0; i < 200 && w.loading(); i++) Thread.sleep(10);
        assertTrue("the other jar was read in the background", rec.on("style-warm") > 0);
        assertEquals("not on the calling (UI) thread", 0, rec.on(me));

        // the first switch: the stage, the tray's parts and tiles in the other style: nothing read, no tile made anew
        rec.threads.clear();
        int drawn = StyleSwitch.drawnCount();
        StyleSwitch.setStyle(GameVariant.MOBILE);
        ChunkRenderer r = new ChunkRenderer(64);
        for (int cy = 0; cy < 4; cy++) for (int cx = 0; cx < 8; cx++) r.piece(d, ChunkRenderer.PICTURE, cx, cy, null);
        Image img = Image.createImage(200, 200);
        Graphics g = img.getGraphics();
        for (Palettes.ObjectEntry e : Palettes.objects()) Art.paintObjectStyled(g, e.template, 100, 100);
        for (int t = 0; t < 255; t++) Art.paintTileStyled(g, d.tileset, 1, t, 0, 0, 0);
        assertEquals("the first switch read nothing of the other jar", 0, rec.threads.size());
        assertEquals("and made no tile anew", drawn, StyleSwitch.drawnCount());
    }

    /** Asked before it is ready: the task waits for the background thread, then runs once on the UI thread. */
    @Test
    public void whenReadyRunsOnTheUiThreadOnce() throws Exception {
        Assume.assumeTrue("both jars", haveBoth);
        GameData.installAlternatePath(mobileJar);
        StyleSwitch.clear();
        StageDoc d = JavaStages.open(0);
        ConcurrentLinkedQueue<Runnable> ui = new ConcurrentLinkedQueue<Runnable>();
        StyleWarm w = new StyleWarm(ui::add);
        List<String> ran = new ArrayList<String>();
        w.whenReady(d, () -> ran.add("a"));
        w.whenReady(d, () -> ran.add("b"));
        assertTrue("not ready yet: nothing ran", ran.isEmpty());
        assertEquals("one background thread for both", 1, w.started);
        for (int i = 0; i < 1200 && ui.isEmpty(); i++) Thread.sleep(25);
        assertTrue("handed to the UI thread", !ui.isEmpty());
        assertTrue("not run off the UI thread", ran.isEmpty());
        while (!ui.isEmpty()) ui.poll().run();
        assertEquals("[a, b]", ran.toString());
        // ready now: at once, here
        w.whenReady(d, () -> ran.add("c"));
        assertEquals("[a, b, c]", ran.toString());
        assertEquals(1, w.started);
    }

    /** Switching before it is ready ends where an instant switch does: the same style, the same pictures. */
    @Test
    public void sameFinalState() throws Exception {
        Assume.assumeTrue("both jars", haveBoth);
        GameData.installAlternatePath(mobileJar);
        StageDoc d = JavaStages.open(2);
        // an instant switch (whatever drawing makes, made on this thread)
        StyleSwitch.clear();
        StyleSwitch.setStyle(GameVariant.MOBILE);
        int[] instant = new ChunkRenderer(16).piece(d, ChunkRenderer.PICTURE, 2, 1, null).clone();
        StyleSwitch.setStyle(null);
        // got ready in the background first
        StyleSwitch.clear();
        ConcurrentLinkedQueue<Runnable> ui = new ConcurrentLinkedQueue<Runnable>();
        StyleWarm w = new StyleWarm(ui::add);
        StyleSweep sweep = new StyleSweep();
        boolean[] switched = {false};
        w.whenReady(d, () -> {
            sweep.ready(sweep.begin(GameVariant.MOBILE), 0);
            switched[0] = true;
        });
        assertEquals("the style waits for it", null, StyleSwitch.style());
        for (int i = 0; i < 1200 && ui.isEmpty(); i++) Thread.sleep(25);
        while (!ui.isEmpty()) ui.poll().run();
        assertTrue(switched[0]);
        assertFalse(sweep.active(StyleSweep.SWEEP_MS));
        assertEquals(GameVariant.MOBILE, StyleSwitch.style());
        int[] warmed = new ChunkRenderer(16).piece(d, ChunkRenderer.PICTURE, 2, 1, null);
        assertTrue("the same picture", java.util.Arrays.equals(instant, warmed));
    }
}
