package unleashed.editor;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageLoader;

/**
 * The reviewer's checks of both builds in one process (GameData.installAlternate / select; the ground the style switch
 * stands on): two stages of different builds open side by side, edited, built, saved and undone in any order give the
 * same results as each alone; switching builds never changes a stage's data. Needs both jars; skipped without them.
 */
public class BothBuildsReviewTest {
    static boolean both;

    @BeforeClass
    public static void installBoth() throws Exception {
        both = EditorTest.installGameJar() && GameVariant.current() == GameVariant.CLASSIC;
        String m = System.getProperty("unleashed.mobileJar");
        File mobile = new File(m == null || m.isEmpty() ? "/home/claude/gamefiles/game_240x320_v125.jar" : m);
        both &= mobile.isFile();
        if (both) GameData.installAlternatePath(mobile);
        both &= GameData.available(GameVariant.MOBILE) && GameData.available(GameVariant.CLASSIC);
    }

    @AfterClass
    public static void putBack() throws Exception {
        GameData.installAlternate(null);
        GameData.select(null);
        EditorTest.installGameJar();
    }

    static Editor painted(StageDoc d, int[] at) {
        Editor e = new Editor(d);
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.PLATFORM;
        e.history.begin("paint");
        for (int i = 0; i < 4; i++) e.paint(at[0] + i, at[1]);
        e.history.end();
        return e;
    }

    /**
     * A 176x220 and a 240x320 stage open at once: edits, builds, saves and undos interleaved give each its own results.
     * REVIEWER FINDING (groundwork for M4): DocBuilder.build of a stage whose build isn't the selected one throws
     * (StageDescription.toLevel checks GameVariant.current()); the entry points that take a stage must use its build.
     * Remove @Ignore when fixed.
     */

    @Test
    public void twoBuildsSideBySide() throws Exception {
        Assume.assumeTrue("both jars", both);
        // each alone first
        StageDoc c = StageDoc.fromOriginal(GameVariant.CLASSIC, 2);
        byte[] cBefore = EditorTest.save(c);
        int[] cAt = UaStageFileTest.emptySpot(c.sections.get(0), 4);
        Editor ce = painted(c, cAt);
        byte[] cAfter = EditorTest.save(c);
        int cWidth = DocBuilder.build(c).width();

        StageDoc m = StageDoc.fromOriginal(GameVariant.MOBILE, 3);
        assertEquals(20, m.tile);
        byte[] mBefore = EditorTest.save(m);
        int[] mAt = UaStageFileTest.emptySpot(m.sections.get(0), 4);
        Editor me = painted(m, mAt);
        byte[] mAfter = EditorTest.save(m);
        int mWidth = DocBuilder.build(m).width();
        assertEquals(17600, mWidth);

        // now interleaved, whichever build was used last
        for (int round = 0; round < 2; round++) {
            assertEquals("176x220 stage built after the 240x320 one", cWidth, DocBuilder.build(c).width());
            assertEquals("240x320 stage built after the 176x220 one", mWidth, DocBuilder.build(m).width());
            assertArrayEquals(cAfter, EditorTest.save(c));
            assertArrayEquals(mAfter, EditorTest.save(m));
            ce.history.undo();
            assertArrayEquals("undo in the 176x220 stage while the 240x320 build was in use", cBefore, EditorTest.save(c));
            me.history.undo();
            assertArrayEquals("undo in the 240x320 stage", mBefore, EditorTest.save(m));
            ce.history.redo();
            me.history.redo();
            assertArrayEquals(cAfter, EditorTest.save(c));
            assertArrayEquals(mAfter, EditorTest.save(m));
        }
        // the painted 20 px platform is in the built 240x320 stage, the 16 px one in the 176x220 stage
        Stage ms = DocBuilder.build(m);
        Stage cs = DocBuilder.build(c);
        assertTrue(ms.collision().solid(mAt[0] * 20 + 30, mAt[1] * 20 + 2, 0) != unleashed.advance.stage.CollisionMap.EMPTY);
        assertTrue(cs.collision().solid(cAt[0] * 16 + 24, cAt[1] * 16 + 2, 0) != unleashed.advance.stage.CollisionMap.EMPTY);
        // the originals as the loader makes them, whichever build is selected
        GameData.select(GameVariant.MOBILE);
        EditorTest.assertSameStage(StageLoader.load(3), DocBuilder.build(StageDoc.fromOriginal(GameVariant.MOBILE, 3)));
        StageDoc c2 = StageDoc.fromOriginal(GameVariant.CLASSIC, 2);
        GameData.select(GameVariant.CLASSIC);
        EditorTest.assertSameStage(StageLoader.load(2), DocBuilder.build(c2));
    }

    /** A saved file of either build opens with the other build selected, and saves back byte for byte. */
    @Test
    public void filesOpenWhicheverBuildIsSelected() throws Exception {
        Assume.assumeTrue("both jars", both);
        byte[] cf = EditorTest.save(StageDoc.fromOriginal(GameVariant.CLASSIC, 5));
        byte[] mf = EditorTest.save(StageDoc.fromOriginal(GameVariant.MOBILE, 8));
        for (GameVariant sel : GameVariant.values()) {
            GameData.select(sel);
            StageDoc c = EditorTest.load(cf);
            assertEquals(16, c.tile);
            assertArrayEquals(cf, EditorTest.save(c));
            GameData.select(sel);
            StageDoc m = EditorTest.load(mf);
            assertEquals(20, m.tile);
            assertArrayEquals(mf, EditorTest.save(m));
        }
        assertFalse(new String(cf, "UTF-8").contains("\"game\""));
    }
}
