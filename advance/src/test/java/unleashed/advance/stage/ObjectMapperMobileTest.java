package unleashed.advance.stage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import unleashed.advance.stage.StageObject.Kind;

/**
 * The 240x320 build's (v1.2.5) loader differences (ObjectMapper.mapMobile), on hand-made records (no
 * game data): {kind, id, x, y, activation, p0, p1, p2, ...}.
 */
public class ObjectMapperMobileTest {
    private static short[] rec(int kind, int... p) {
        short[] r = new short[5 + p.length];
        r[0] = (short) kind;
        r[2] = 100;
        r[3] = 200;
        r[4] = 1;
        for (int i = 0; i < p.length; i++) r[5 + i] = (short) p[i];
        return r;
    }

    @Test
    public void launchersStayLaunchersExceptTheVineCreatures() {
        // springs, drums and boost rings use the common mapping
        for (int v : new int[] {16, 17, 18, 19, 21, 23, 54, 55, 60, 32, 33, 34, 36, 37, 38, 39}) {
            assertSame("launcher p1 " + v, ObjectMapper.NOT_DIFFERENT, ObjectMapper.mapMobile(rec(1, 0, v, 10, -20, 1, 0, 0), 1, 100, 200));
            assertSame("drum p1 " + v, ObjectMapper.NOT_DIFFERENT, ObjectMapper.mapMobile(rec(37, 0, v, 0, -23, 1, 0, 0), 37, 100, 200));
        }
        // 73-77: the plant creatures on vines, which the original's launcher update skips (no throw)
        for (int v = 73; v <= 77; v++) {
            StageObject o = ObjectMapper.mapMobile(rec(1, 0, v, 20, -16, 1, 0, 0), 1, 100, 200);
            assertEquals(Kind.OTHER, o.kind);
            assertEquals(v, o.param(2, -1));
        }
    }

    @Test
    public void enemiesByVariant() {
        StageObject fish = ObjectMapper.mapMobile(rec(4, 1, 0, -140, -30, 140, 60, 10, -1, 1, 1), 4, 100, 200);
        assertEquals(Kind.ENEMY, fish.kind);
        assertEquals(38, fish.param(0, -1));
        for (int v : new int[] {5, 13, 19, 33, 62, 80, 105, 119}) {
            StageObject robot = ObjectMapper.mapMobile(rec(4, 1, v, -70, -30, 140, 30, 20, -1, 1, 1), 4, 100, 200);
            assertEquals(Kind.ENEMY, robot.kind);
            assertEquals(4, robot.param(0, -1));
            assertEquals(v, robot.param(1, -1));
        }
        assertEquals(Kind.OTHER, ObjectMapper.mapMobile(rec(4, 1, 116, -160, 40, 200, 20, 10, -1, 1, 1), 4, 100, 200).kind);
        assertEquals(Kind.DECORATION, ObjectMapper.mapMobile(rec(38, 1, 1, 10), 38, 100, 200).kind);
    }

    @Test
    public void recordsTheOriginalCreatesNothingFor() {
        assertNull(ObjectMapper.mapMobile(rec(5, 0, 140), 5, 100, 200));
        assertNull(ObjectMapper.mapMobile(rec(5, 0, 150), 5, 100, 200));
        assertSame(ObjectMapper.NOT_DIFFERENT, ObjectMapper.mapMobile(rec(5, 0, 139), 5, 100, 200));
        assertNull(ObjectMapper.mapMobile(rec(32, 0, 50), 32, 100, 200));
        assertSame(ObjectMapper.NOT_DIFFERENT, ObjectMapper.mapMobile(rec(32, 0, 57), 32, 100, 200));
        assertNull(ObjectMapper.mapMobile(rec(12, 27, 0), 12, 100, 200));
        assertSame(ObjectMapper.NOT_DIFFERENT, ObjectMapper.mapMobile(rec(12, 6, 0), 12, 100, 200));
    }

    @Test
    public void dashPanelsFireInAnyState() {
        // this build's launcher update fires dash panels in the air too: params[3] = 1 (the 176x220 build's
        // common mapping has only {vx, vy, variant})
        for (int v = 40; v <= 47; v++) {
            StageObject o = ObjectMapper.mapMobile(rec(1, 0, v, 6400, 0, 1, 0, 0), 1, 100, 200);
            assertEquals(Kind.DASH_PANEL, o.kind);
            assertEquals(6400 * 95 / 100, o.param(0, -1));
            assertEquals(v, o.param(2, -1));
            assertEquals(1, o.param(3, -1));
        }
    }

    @Test
    public void breakablesContactAnimatedAndWindows() {
        StageObject trunk = ObjectMapper.mapMobile(rec(11, 0, 2), 11, 100, 200);
        assertEquals(Kind.OTHER, trunk.kind);
        assertEquals(ObjectMapper.TYPE_BREAKABLE, trunk.originalType);
        assertEquals(11, trunk.param(1, -1));
        assertEquals(2, trunk.param(2, -1));
        assertEquals(1, trunk.param(3, -1));
        StageObject flower = ObjectMapper.mapMobile(rec(9, 0, 3), 9, 100, 200);
        assertEquals(Kind.DECORATION, flower.kind);
        assertTrue(flower.isLiveDecoration());
        assertEquals(3, flower.param(0, -1));

        short[] window = rec(31, 1, 2, 0, 7);
        short[] pane = rec(18, 0, 16);
        pane[1] = 7;
        pane[2] = 130;
        pane[3] = 180;
        short[] other = rec(18, 0, 16);
        other[1] = 8;
        short[] farPane = rec(18, 0, 16);   // the same id in another section of a stage description: not this one
        farPane[1] = 7;
        farPane[2] = 3000;
        ObjectMapper.sWindowLinks = ObjectMapper.windowLinks(java.util.Arrays.asList(farPane, window, pane, other));
        try {
            StageObject w = ObjectMapper.mapMobile(window, 31, 100, 200);
            assertTrue(w.isLiveDecoration());
            assertEquals(2, w.param(0, -1));
            assertEquals(130, w.param(2, 0));
            assertEquals(180, w.param(3, 0));
            assertEquals(16, w.param(4, 0));
            assertTrue(ObjectMapper.mapMobile(pane, 18, 130, 180).isLiveDecoration());
            assertSame(ObjectMapper.NOT_DIFFERENT, ObjectMapper.mapMobile(other, 18, 100, 200));
            assertSame(ObjectMapper.NOT_DIFFERENT, ObjectMapper.mapMobile(farPane, 18, 3000, 200));
            // a window without a link
            assertEquals(-1, ObjectMapper.mapMobile(rec(31, 0, 2, 0, 99), 31, 100, 200).param(2, 0));
        } finally {
            ObjectMapper.sWindowLinks = new java.util.IdentityHashMap<short[], short[]>();
        }
    }

    @Test
    public void spikeStripsHurt() {
        StageObject a = ObjectMapper.mapMobile(rec(36, 0, 1), 36, 100, 200);
        assertEquals(Kind.DECORATION, a.kind);
        assertEquals(StageObject.DECORATION_HURTS_LIVE, a.param(1, 0));   // animated, its box following (drawn live)
        assertTrue(a.isLiveDecoration());
        StageObject b = ObjectMapper.mapMobile(rec(5, 0, 69), 5, 100, 200);
        assertEquals(StageObject.DECORATION_HURTS, b.param(1, 0));
        assertTrue(!b.isLiveDecoration());
        assertSame(ObjectMapper.NOT_DIFFERENT, ObjectMapper.mapMobile(rec(5, 0, 68), 5, 100, 200));
    }

    @Test
    public void threeDObjects() {
        StageObject pillar = ObjectMapper.mapMobile(rec(107, 960, 790, 1, 1, 10), 107, 2286, 638);
        assertEquals(Kind.OTHER, pillar.kind);
        assertEquals(43, pillar.originalType);
        assertEquals(107, pillar.param(1, -1));
        assertEquals(1, pillar.param(5, -1));
        StageObject tower = ObjectMapper.mapMobile(rec(109, 1000, 550, 1, 0, 10), 109, 5541, 199);
        assertEquals(57, tower.originalType);
        assertEquals(1000, tower.param(2, -1));
        assertEquals(0, tower.param(5, -1));
        StageObject column = ObjectMapper.mapMobile(rec(108, 40, 160, 0, 0, 1, 10, 1), 108, 1397, 1400);
        assertEquals(47, column.originalType);
        assertEquals(40, column.param(2, -1));
        assertEquals(160, column.param(3, -1));
        assertEquals(1, column.param(6, -1));
        assertEquals(1, column.param(7, -1));
    }

    @Test
    public void boxRuleOfTheOriginal() {
        // Actor.updateBoundingBox: rect 0 for these types, the drawn bounds for the others (launchers, 9, 31, ...)
        StageObject o = new StageObject(Kind.OTHER, 0, 0, ObjectMapper.TYPE_LEAPING_ENEMY, null);
        assertTrue(!ObjectMapper.boxFromRect(o, 4));
        o = new StageObject(Kind.ENEMY, 0, 0, ObjectMapper.TYPE_ENEMY, null);
        assertTrue(ObjectMapper.boxFromRect(o, 4));
        for (int k : new int[] {6, 11, 12, 13, 27, 28, 36}) assertTrue("kind " + k, ObjectMapper.boxFromRect(o, k));
        for (int k : new int[] {1, 37, 7, 9, 10, 26, 31, 38}) assertTrue("kind " + k, !ObjectMapper.boxFromRect(o, k));
        o.originalAnim = 69;
        assertTrue(ObjectMapper.boxFromRect(o, 5));
    }
}
