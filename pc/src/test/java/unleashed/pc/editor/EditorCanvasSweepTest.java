package unleashed.pc.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;
import unleashed.editor.Editor;
import unleashed.editor.JavaStages;
import unleashed.editor.StageDoc;
import unleashed.editor.StyleSweep;
import unleashed.editor.StyleSwitch;

/**
 * STYLE's change-over on the PC canvas: the old picture until the new one is made, then new left of the front
 * and old right of it, input ending it at once, and the end the same as an instant switch. Needs both of the
 * player's jars (skipped without them); nothing is written.
 */
public class EditorCanvasSweepTest {
    static boolean both;

    @BeforeClass
    public static void jars() throws Exception {
        String c = System.getenv("UNLEASHED_GAME_JAR");
        if (c == null || c.isEmpty()) c = "/home/claude/gamefiles/game.jar";
        String m = System.getenv("UNLEASHED_MOBILE_JAR");
        if (m == null || m.isEmpty()) m = "/home/claude/gamefiles/game_240x320_v125.jar";
        both = new File(c).isFile() && new File(m).isFile();
        if (!both) return;
        GameData.installPath(new File(c));
        GameData.installAlternatePath(new File(m));
        JavaStages.install(null);
    }

    @AfterClass
    public static void done() {
        StyleSwitch.setStyle(null);
        if (both) GameData.installAlternate(null);
    }

    @After
    public void ownStyle() {
        StyleSwitch.setStyle(null);
    }

    static EditorCanvas canvas(StageDoc d) {
        EditorCanvas c;
        try {
            c = new EditorCanvas(new Editor(d));
        } catch (java.awt.HeadlessException e) {
            Assume.assumeNoException("no Swing here", e);
            return null;
        }
        c.setSize(960, 540);
        c.zoomIndex = 5; // 3x
        c.viewX = 200;
        c.viewY = 40;
        return c;
    }

    static BufferedImage paint(EditorCanvas c) {
        BufferedImage img = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        c.paint(g);
        g.dispose();
        return img;
    }

    static int differ(BufferedImage a, BufferedImage b, int x0, int x1) {
        int n = 0;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = Math.max(0, x0); x < Math.min(a.getWidth(), x1); x++) if (a.getRGB(x, y) != b.getRGB(x, y)) n++;
        }
        return n;
    }

    @Test
    public void sweepsThenAsInstant() {
        Assume.assumeTrue("both jars", both);
        StageDoc d = JavaStages.open(2);
        EditorCanvas c = canvas(d);
        long[] now = {1000};
        c.clock = () -> now[0];
        BufferedImage before = paint(c);

        c.keepOldPicture();
        int n = c.sweep.begin(GameVariant.MOBILE);
        c.renderer.clear();
        assertTrue(c.sweep.preparing());
        assertEquals("until the new pictures are made: the old picture", 0, differ(before, paint(c), 0, c.getWidth()));
        assertTrue(c.prepareSweep(n));
        assertFalse("only once", c.prepareSweep(n));

        EditorCanvas inst = canvas(d);
        BufferedImage instant = paint(inst);
        assertTrue("the styles look different", differ(before, instant, 0, c.getWidth()) > 1000);

        // half-way: new left of the front, old right of it
        now[0] += StyleSweep.SWEEP_MS / 2;
        BufferedImage mid = paint(c);
        int front = c.lastSweepFront;
        assertTrue("half-way the front is in the view: " + front, front > 200 && front < c.getWidth() - 200);
        int margin = 4 * 14; // the edge and the sparkles beside it (k at most 4)
        assertEquals("left of the front: the new style", 0, differ(instant, mid, 0, front - margin));
        assertEquals("right of the front: the old one", 0, differ(before, mid, front + margin, c.getWidth()));

        c.endSweep(); // a key, a click, the wheel or a pad button
        assertFalse(c.sweep.active(now[0]));
        assertEquals("the end: as an instant switch", 0, differ(instant, paint(c), 0, c.getWidth()));
        assertEquals(Integer.MIN_VALUE, c.lastSweepFront);
    }

    /** Left alone it ends by itself after the sweep's time, as an instant switch. */
    @Test
    public void endsByItself() {
        Assume.assumeTrue("both jars", both);
        StageDoc d = JavaStages.open(2);
        EditorCanvas c = canvas(d);
        long[] now = {5000};
        c.clock = () -> now[0];
        paint(c);
        c.keepOldPicture();
        int n = c.sweep.begin(GameVariant.MOBILE);
        c.renderer.clear();
        assertTrue(c.prepareSweep(n));
        int last = Integer.MIN_VALUE;
        for (long t = 0; t < StyleSweep.SWEEP_MS; t += 40) {
            now[0] = 5000 + t;
            paint(c);
            assertTrue("the front never goes back", c.lastSweepFront >= last);
            last = c.lastSweepFront;
        }
        now[0] = 5000 + StyleSweep.SWEEP_MS;
        BufferedImage end = paint(c);
        assertFalse(c.sweep.active(now[0]));
        assertEquals(0, differ(paint(canvas(d)), end, 0, c.getWidth()));
    }
}
