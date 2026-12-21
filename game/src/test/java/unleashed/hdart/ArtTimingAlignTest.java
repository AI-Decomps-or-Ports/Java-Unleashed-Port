package unleashed.hdart;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** F-ART1/2/3 (own clock), F-ART7 (feet), F-ART9 (vine ball): the drawing rules, on invented sprites. */
public class ArtTimingAlignTest {
    /** A sprite with the given animations: frames[anim] = times of its frames (frame ids are made up). */
    static SpriteView fake(final int[][] times) {
        return new SpriteView() {
            @Override public int moduleCount() { return 1; }
            @Override public int frameCount() { return 64; }
            @Override public int animCount() { return times.length; }
            @Override public int aframeCount(int anim) { return times[anim].length; }
            @Override public int aframeTime(int anim, int aframe) { return times[anim][aframe]; }
            @Override public int aframeFrame(int anim, int aframe) { return aframe; }
            @Override public int aframeX(int anim, int aframe) { return 0; }
            @Override public int aframeY(int anim, int aframe) { return 0; }
            @Override public int aframeFlags(int anim, int aframe) { return 0; }
            @Override public int paletteCount() { return 1; }
            @Override public int frameRectCount(int frame) { return 0; }
            @Override public int[] frameBounds(int frame, int dx, int dy, int flipFlags) { return new int[] {0, 0, 4, 4}; }
            @Override public int[] renderFrame(int frame, int palette, int dx, int dy, int flipFlags, int[] box) { return new int[16]; }
        };
    }

    @Test
    public void oneFrameClassicAnimationsPlayTheMobileAnimationOnItsOwnClock() {
        SpriteView classic = fake(new int[][] {{1}, {2, 2}});
        SpriteView hd = fake(new int[][] {{1, 1, 1, 1}, {1, 1}});
        Binding b = Binding.to("7", 6).withHd(hd);
        assertTrue("a 1-frame Classic ring spins", b.playsOnOwnClock(classic, 0, 0));
        assertFalse("multi-frame Classic: stretched over the Classic frames", b.playsOnOwnClock(classic, 1, 1));
        // 62 ms per time unit, looping over 4 frames
        int u = Binding.HD_TIME_UNIT_MS;
        assertEquals(0, b.ownClockAFrame(0, 0));
        assertEquals(1, b.ownClockAFrame(0, u));
        assertEquals(3, b.ownClockAFrame(0, 3 * u + 10));
        assertEquals(0, b.ownClockAFrame(0, 4 * u));
        assertFalse(Binding.to("7", 6).withHd(hd).noAutoOwnTime().playsOnOwnClock(classic, 0, 0));
    }

    @Test
    public void pinnedStillFramesStayStill() {
        SpriteView classic = fake(new int[][] {{1}, {1}});
        SpriteView hd = fake(new int[][] {{1, 1, 1}, {1, 1, 1}});
        Binding b = Binding.to("7", 6).withHd(hd).aframes(0, 0).aframes(1, 0).ownTime(1);
        assertFalse("a 1-frame Classic animation pinned to a v1.2.5 frame doesn't loop", b.playsOnOwnClock(classic, 0, 0));
        assertTrue("unless it is listed with ownTime", b.playsOnOwnClock(classic, 1, 1));
        Binding rings = new MapObjects().bind("7", 6);
        assertTrue("F-ART1: the ring (7/6 anim 8) spins on its own clock", rings.ownTime[8]);
        assertFalse("the still emerald (anim 31) is not on the own clock", rings.ownTime[31]);
    }

    @Test
    public void levelTimeStopsWithTheLevel() {
        HdArt.enterLevel();
        long t0 = HdArt.animClockMs();
        HdArt.levelUpdate();
        assertEquals("no time passes without level updates", t0, HdArt.animClockMs());
        HdArt.leaveLevel();
    }

    @Test
    public void runsShowEveryMobileFrameAtItsOwnPace() {
        SpriteView classic = fake(new int[][] {{1, 1, 1, 1}});
        int[] ten = new int[10];
        java.util.Arrays.fill(ten, 1);
        SpriteView hd = fake(new int[][] {ten});
        Binding b = Binding.to("7", 0).withHd(hd).ownTime(0);
        assertTrue(b.playsOnOwnClock(classic, 0, 0));
        boolean[] seen = new boolean[10];
        for (int t = 0; t < 10 * Binding.HD_TIME_UNIT_MS; t += 16) {
            seen[b.ownClockAFrame(0, t)] = true;
        }
        for (boolean s : seen) {
            assertTrue("all 10 frames show in one cycle", s);
        }
    }

    @Test
    public void feetMeetTheClassicFeet() {
        Binding.Unit u = new Binding.Unit();
        u.x = -10; u.y = -40; u.w = 20; u.h = 44; // drawn box (with 4 transparent rows under the feet)
        u.opaque = new int[] {-8, -40, 8, 0};   // the feet's lowest row ends at y 0
        Binding.Unit m = Binding.aligned(null, u, Binding.ALIGN_FEET, new int[] {-6, -30, 10, 3});
        assertEquals("bottom rows meet", 3, m.opaque[3]);
        assertEquals("centred across", (-6 + 10) / 2, (m.opaque[0] + m.opaque[2]) / 2);
        assertArrayEquals(new int[] {m.x - u.x, m.y - u.y}, new int[] {m.opaque[0] - u.opaque[0], m.opaque[1] - u.opaque[1]});
    }

    @Test
    public void opaqueBoxIgnoresClearPixels() {
        int[] px = new int[5 * 4];
        px[1 * 5 + 2] = 0xFF000000;
        px[3 * 5 + 3] = 0xFF00FF00;
        px[0] = 0x40FFFFFF; // mostly clear: not part of the shape
        assertArrayEquals(new int[] {12, 21, 14, 24}, Binding.opaqueBox(px, 5, 4, 10, 20));
        assertNull(Binding.opaqueBox(new int[4], 2, 2, 0, 0));
    }

    @Test
    public void sonicTables() {
        Binding sonic = new MapCharacters().bind("7", 0);
        for (int a = 70; a <= 77; a++) {
            assertEquals("F-ART9: sloped grind (vines) draws the ball", a - 26, sonic.animTable[a]);
            assertEquals(Binding.ALIGN_CENTER, sonic.alignRule(a));
        }
        assertEquals("flat grind keeps v1.2.5's grind pose", Binding.AUTO, sonic.animTable[69]);
        for (int a : new int[] {0, 2, 3, 4, 17, 24, 26, 33, 35, 42}) {
            assertEquals("F-ART7: feet on the ground, anim " + a, Binding.ALIGN_FEET, sonic.alignRule(a));
        }
        for (int a : new int[] {2, 3, 4, 17, 30, 42}) {
            assertTrue("F-ART3: own clock, anim " + a, sonic.ownTime[a]);
        }
    }
}
