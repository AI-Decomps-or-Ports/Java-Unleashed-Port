package unleashed.editor;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;

/** The BUILD view's tools on the original stages of both builds. */
public class BuildProTest {
    static boolean haveBoth;

    @BeforeClass
    public static void install() throws Exception {
        boolean classic = EditorTest.installGameJar();
        File mobile = new File(System.getProperty("unleashed.mobileJar", "/home/claude/gamefiles/game_240x320_v125.jar"));
        haveBoth = classic && mobile.isFile();
        if (haveBoth) GameData.installAlternatePath(mobile);
    }

    @AfterClass
    public static void uninstall() {
        GameData.installAlternate(null);
        GameData.select(null);
    }

    /**
     * TIDY on an original stage moves (almost) nothing: each kind of ground part rests where the originals
     * put it (learned per kind and look), and the goal region is never dropped.
     */
    @Test
    public void tidyLeavesTheOriginalsAlone() throws Exception {
        Assume.assumeTrue("both jars needed", haveBoth);
        for (GameVariant v : GameVariant.values()) {
            int all = 0;
            List<String> moved = new ArrayList<String>();
            for (int level : v.dayStages()) {
                StageDoc d = StageDoc.fromOriginal(v, level);
                Editor e = new Editor(d);
                e.snap = 1;
                List<DocObject> parts = new ArrayList<DocObject>();
                for (DocObject o : d.sections.get(0).objects) if (Tidy.standsOnGround(o)) parts.add(o);
                all += parts.size();
                Tidy.Result r = Tidy.tidy(e, parts, DocBuilder.build(d));
                for (DocObject o : r.moved) moved.add(v.descriptionName() + " L" + level + " " + Palettes.name(o) + " @" + e.stagePos(o)[0] + "," + e.stagePos(o)[1]);
                e.history.undo();
            }
            assertTrue(v + ": " + moved.size() + " of " + all + " moved: " + moved, moved.isEmpty());
        }
    }

    /** PRO: test from here with speed, ground angles, markers, chunks, camera areas, on both builds. */
    @Test
    public void proModes() throws Exception {
        Assume.assumeTrue("both jars needed", haveBoth);
        for (GameVariant v : GameVariant.values()) {
            StageDoc d = StageDoc.fromOriginal(v, 0);
            Object[] st = d.starts().get(0);
            Section sec = (Section) st[0];
            DocObject o = (DocObject) st[1];
            int x = sec.px() + o.x, y = sec.py() + o.y;
            TestPlay.Run stand = EditorViews.runWithSpeed(d, x, y, EditorViews.Speed.STAND, false, false);
            TestPlay.Run boost = EditorViews.runWithSpeed(d, x, y, EditorViews.Speed.BOOST, false, false);
            for (int i = 0; i < 20; i++) {
                stand.tick();
                boost.tick();
            }
            assertTrue(v + ": boosting from the start goes further", boost.session.stage().player().x() > stand.session.stage().player().x() + 40);
            unleashed.advance.stage.Stage b = DocBuilder.build(d);
            List<int[]> a = EditorViews.angles(b, 0, d.tile, new int[] {0, 0, 2000, 2000});
            boolean flat = false, slope = false;
            for (int[] k : a) {
                flat |= k[2] == 0;
                slope |= k[2] != 0;
            }
            assertTrue(v + " has flat ground and slopes", flat && slope);
            List<String[]> m = EditorViews.markers(d);
            assertTrue(m.get(0)[0].startsWith("START"));
            assertTrue(m.get(m.size() - 1)[0].equals("GOAL"));
            assertTrue(EditorViews.chunks(d).size() > 10);
            assertTrue(EditorViews.chunkTiles(d) == (v == GameVariant.MOBILE ? 6 : 8));
            assertTrue(EditorViews.offers(EditorViews.View.PRO, "LOOP") && !EditorViews.offers(EditorViews.View.BUILD, "LOOP") && EditorViews.offers(EditorViews.View.BUILD, "OBJECT"));
        }
    }

    /** COLLISION A / B angles: a painted 45 degree slope rising to the right reads +45, falling -45, flat 0; at 16 and 20 px. */
    @Test
    public void anglesOnBothTileSizes() throws Exception {
        Assume.assumeTrue("both jars needed", haveBoth);
        for (GameVariant v : GameVariant.values()) {
            StageDoc d = StageDoc.blank(v, 0, 24, 12);
            Editor e = new Editor(d);
            e.layer = Editor.Layer.COLLISION;
            for (int x = 0; x < 24; x++) {
                e.collisionShape = Shapes.SOLID;
                e.paint(x, 11);
            }
            e.collisionShape = Shapes.SLOPE_UP;
            e.paint(6, 10);
            e.collisionShape = Shapes.SLOPE_DOWN;
            e.paint(14, 10);
            int t = d.tile;
            List<int[]> a = EditorViews.angles(DocBuilder.build(d), 0, t, new int[] {0, 0, 24 * t, 12 * t});
            int up = Integer.MIN_VALUE, down = Integer.MIN_VALUE, flat = Integer.MIN_VALUE;
            for (int[] k : a) {
                if (k[0] == 6 && k[1] == 10) up = k[2];
                if (k[0] == 14 && k[1] == 10) down = k[2];
                if (k[0] == 2 && k[1] == 11) flat = k[2];
            }
            org.junit.Assert.assertEquals(v + " slope up", 45, up, 3);
            org.junit.Assert.assertEquals(v + " slope down", -45, down, 3);
            org.junit.Assert.assertEquals(v + " flat", 0, flat);
            org.junit.Assert.assertEquals(v == GameVariant.MOBILE ? 6 : 8, EditorViews.chunkTiles(d));
            int[] ch = EditorViews.chunkAt(d, 3 * t, 3 * t);
            org.junit.Assert.assertArrayEquals(new int[] {0, 0, EditorViews.chunkTiles(d) - 1, EditorViews.chunkTiles(d) - 1}, ch);
        }
    }

    /** MARKERS: checkpoints numbered left to right, whatever order the records are in. */
    @Test
    public void markersNumberedLeftToRight() throws Exception {
        Assume.assumeTrue("both jars needed", haveBoth);
        StageDoc d = StageDoc.blank(GameVariant.CLASSIC, 0, 60, 12);
        Editor e = new Editor(d);
        Palettes.ObjectEntry cp = null;
        for (Palettes.ObjectEntry o : Palettes.objects()) if (o.name.equals("CHECKPOINT")) cp = o;
        e.place(cp, 700, 150);
        e.place(cp, 100, 150);
        e.place(cp, 400, 150);
        List<String[]> m = EditorViews.markers(d);
        int n = 0;
        int last = Integer.MIN_VALUE;
        for (String[] k : m) {
            if (!k[0].startsWith("CHECKPOINT")) continue;
            n++;
            org.junit.Assert.assertEquals("CHECKPOINT " + n, k[0]);
            org.junit.Assert.assertTrue(Integer.parseInt(k[1]) > last);
            last = Integer.parseInt(k[1]);
        }
        org.junit.Assert.assertEquals(3, n);
    }

    /** PLACE FEEL: the squash steps end at the part's own size; squashed pixels are source pixels (nearest only); the blip is short. */
    @Test
    public void placeFeel() {
        org.junit.Assert.assertArrayEquals(new int[] {10, 6}, PlaceFeel.squash(0));
        org.junit.Assert.assertArrayEquals(new int[] {8, 8}, PlaceFeel.squash(150));
        org.junit.Assert.assertNull(PlaceFeel.squash(PlaceFeel.POP_MS));
        int[] px = new int[12 * 10];
        for (int i = 0; i < px.length; i++) px[i] = 0xFF000000 | i * 977;
        java.util.Set<Integer> src = new java.util.HashSet<Integer>();
        for (int v : px) src.add(v);
        int[] size = new int[2];
        for (long t : new long[] {0, 70, 130}) {
            for (int v : PlaceFeel.squashed(px, 12, 10, PlaceFeel.squash(t), size)) org.junit.Assert.assertTrue(src.contains(v));
        }
        short[] b = PlaceFeel.blip();
        org.junit.Assert.assertTrue(b.length < PlaceFeel.RATE / 10);
    }
}
