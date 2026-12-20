package unleashed.advance.physics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static unleashed.advance.physics.Buttons.*;

import org.junit.Test;
import unleashed.advance.stage.CollisionMap;

/** Tuning.unleashed() and the drag-free launch. */
public class UnleashedTuningTest {
    private static final int FLOOR = 300;

    private static ShapeMap flat() {
        return new ShapeMap(4000, 500).rect(0, FLOOR, 4000, 500, CollisionMap.SOLID);
    }

    private static Player standing(Tuning t, ShapeMap m) {
        Player p = new Player(t);
        p.spawn(100, FLOOR);
        p.update(0, m);
        assertTrue(p.isOnGround());
        return p;
    }

    /** Frames from standing to {@code speed} holding right, and the distance covered. */
    private static int[] runUp(Tuning t, int speed) {
        ShapeMap m = flat();
        Player p = standing(t, m);
        int f = 0;
        while (p.groundSpeed() < speed && f < 2000) {
            p.update(RIGHT, m);
            f++;
        }
        return new int[] {f, p.x() - 100};
    }

    @Test
    public void unleashedAcceleratesTwiceAsFast() {
        int[] sa2 = runUp(Tuning.advance(), Tuning.q(5.0));
        int[] un = runUp(Tuning.unleashed(), Tuning.q(5.0));
        assertEquals(160, sa2[0], 2);
        assertEquals(80, un[0], 2);
        // level 5: the first loop is 260 px from the start and wants about 5 px/frame
        assertTrue("reaches 5 px/frame in " + un[1] + " px", un[1] < 260);
        assertTrue(sa2[1] > 260);
    }

    @Test
    public void unleashedKeepsTheAdvanceFeel() {
        Tuning a = Tuning.advance(), u = Tuning.unleashed();
        assertEquals(a.gravity, u.gravity);
        assertEquals(a.jumpSpeed, u.jumpSpeed);
        assertEquals(a.topSpeed, u.topSpeed);
        assertEquals(a.slopeRun, u.slopeRun);
        assertEquals(a.boostModeTopSpeed, u.boostModeTopSpeed);
        assertTrue(u.launchWithoutDrag);
        assertFalse(a.launchWithoutDrag);
    }

    /** A flat (-30, -10) per tick spring, converted: how far it carries. */
    private static int springDistance(Tuning t) {
        ShapeMap m = flat();
        Player p = standing(t, m);
        double k = Math.sqrt((t.gravity / 256.0) / 2.0);
        p.bounce((int) Math.round(30 * k * 256), (int) Math.round(-10 * k * 256), true);
        assertTrue(p.isDragFree() == t.launchWithoutDrag);
        int x0 = p.x();
        int f = 0;
        do {
            p.update(0, m);
            f++;
        } while (!p.isOnGround() && f < 1000);
        assertFalse(p.isDragFree());
        return p.x() - x0;
    }

    @Test
    public void flatSpringClearsTheSpikePitWithoutDrag() {
        int sa2 = springDistance(Tuning.advance());
        int un = springDistance(Tuning.unleashed());
        // The original sends the player about 250 px; the drag of SA2 cuts that short
        assertTrue("without drag " + un, un >= 240);
        assertTrue("with drag " + sa2, sa2 < un - 20);
    }

    @Test
    public void jumpKeepsTheDrag() {
        ShapeMap m = flat();
        Player p = standing(Tuning.unleashed(), m);
        p.launch(Tuning.q(6), 0);
        for (int i = 0; i < 20; i++) p.update(RIGHT, m);
        p.update(RIGHT | JUMP, m);
        assertFalse(p.isOnGround());
        assertFalse(p.isDragFree());
    }

    @Test
    public void enemyBounceIsNotDragFree() {
        ShapeMap m = flat();
        Player p = standing(Tuning.unleashed(), m);
        p.update(JUMP, m);
        p.bounce(0, -Tuning.q(4), false);
        assertFalse(p.isDragFree());
        p.launch(Tuning.q(5), -Tuning.q(5));
        assertTrue(p.isDragFree());
    }
}
