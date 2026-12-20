package unleashed.advance.physics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static unleashed.advance.physics.Buttons.*;

import org.junit.Test;
import unleashed.advance.stage.CollisionMap;

/** Player engine on synthetic maps. Trajectory PNGs go to /tmp/adv-physics-*.png. */
public class PlayerTest {
    private static final int FLOOR = 300;
    private final Tuning t = Tuning.advance();
    private Player p;
    private ShapeMap map;
    private TrailPng trail;

    private void setup(ShapeMap m, int x, int y) {
        map = m;
        p = new Player(t);
        trail = new TrailPng();
        p.spawn(x, y);
        step(0);
    }

    private static ShapeMap flat() {
        return new ShapeMap(3000, 500).rect(0, FLOOR, 3000, 500, CollisionMap.SOLID);
    }

    private void step(int b) {
        p.update(b, map);
        trail.record(p);
        if (!p.isDead()) {
            assertTrue("centre inside solid at " + p.centerX() + "," + p.centerY(),
                    map.solid(p.centerX(), p.centerY(), p.layer()) != CollisionMap.SOLID);
        }
    }

    private void steps(int n, int b) { for (int i = 0; i < n; i++) step(b); }

    private void png(String name) { trail.write(map, "adv-physics-" + name); }

    // ------------------------------------------------------------------ ground

    @Test
    public void spawnLandsOnFlatGround() {
        setup(flat(), 100, FLOOR);
        assertTrue(p.isOnGround());
        assertEquals(FLOOR, p.y());
        assertEquals(100, p.x());
        assertEquals(0, p.angle());
        assertEquals(Player.AnimHint.IDLE, p.animHint());
    }

    @Test
    public void acceleratesToTopSpeedInSa2Time() {
        setup(flat(), 100, FLOOR);
        int frames = 0;
        while (p.groundSpeed() < t.topSpeed && frames < 1000) { step(RIGHT); frames++; }
        // SA2: 6.0 / (8/256) = 192 frames with 0 rings
        assertTrue("frames " + frames, frames >= 185 && frames <= 200);
        assertEquals(FLOOR, p.y());
        steps(30, RIGHT);
        assertEquals(t.topSpeed, p.groundSpeed());
        assertEquals(Player.AnimHint.DASH, p.animHint());
        png("accel");
    }

    @Test
    public void moreRingsAccelerateFaster() {
        setup(flat(), 100, FLOOR);
        p.setRings(150);
        int frames = 0;
        while (p.groundSpeed() < t.topSpeed && frames < 1000) { step(RIGHT); frames++; }
        // 6.0 / (18/256) = 86 frames
        assertTrue("frames " + frames, frames >= 80 && frames <= 90);
    }

    @Test
    public void boostModeAfterHoldingTopSpeed() {
        setup(new ShapeMap(9000, 400).rect(0, FLOOR, 9000, 400, CollisionMap.SOLID), 100, FLOOR);
        int frames = 0;
        while (!p.isBoostMode() && frames < 1000) { step(RIGHT); frames++; }
        // 192 frames to top speed, then counter 8.0 at 8/256 per frame = 256 frames
        assertTrue("frames " + frames, frames >= 440 && frames <= 460);
        steps(200, RIGHT);
        assertTrue(p.groundSpeed() > t.topSpeed);
        assertTrue(p.isAttacking());
        // letting go: friction slows down, boost mode ends below 4.5
        steps(400, 0);
        assertFalse(p.isBoostMode());
    }

    @Test
    public void frictionStops() {
        setup(flat(), 100, FLOOR);
        p.launch(t.topSpeed, 0);
        int frames = 0;
        while (p.groundSpeed() != 0 && frames < 1000) { step(0); frames++; }
        // 6.0 / (8/256) = 192 frames
        assertTrue("frames " + frames, frames >= 185 && frames <= 195);
        steps(20, 0);
        assertEquals(0, p.groundSpeed());
        assertEquals(Player.State.RUN, p.state());
    }

    @Test
    public void brakingSkidsAndTurnsAround() {
        setup(flat(), 100, FLOOR);
        p.launch(t.topSpeed, 0);
        step(LEFT);
        assertTrue(p.hasEvent(PlayerEvent.SKID_START));
        assertEquals(Player.AnimHint.SKID, p.animHint());
        int frames = 1;
        while (p.groundSpeed() > 0 && frames < 100) { step(LEFT); frames++; }
        // 6.0 / 0.25 = 24 frames
        assertTrue("frames " + frames, frames >= 22 && frames <= 26);
        steps(5, LEFT);
        assertTrue(p.groundSpeed() < 0);
        assertTrue(p.facingLeft());
    }

    @Test
    public void runsIntoWallAndStops() {
        ShapeMap m = flat().rect(600, 100, 640, FLOOR, CollisionMap.SOLID);
        setup(m, 100, FLOOR);
        p.launch(t.topSpeed, 0);
        boolean hit = false;
        for (int i = 0; i < 300; i++) {
            step(RIGHT);
            hit |= p.hasEvent(PlayerEvent.HIT_WALL);
            assertTrue("x " + p.centerX(), p.centerX() <= 600 - t.pushRadius);
        }
        assertTrue(hit);
        assertEquals(0, p.groundSpeed());
        assertEquals(600 - t.pushRadius, p.centerX());
        assertTrue(p.isOnGround());
        png("wall");
    }

    @Test
    public void smallStepIsClimbedAndTallStepBlocks() {
        ShapeMap m = flat().rect(400, FLOOR - 4, 3000, FLOOR, CollisionMap.SOLID)
                .rect(800, FLOOR - 30, 3000, FLOOR, CollisionMap.SOLID);
        setup(m, 100, FLOOR);
        p.launch(Tuning.q(4.0), 0);
        steps(120, RIGHT);
        assertEquals(FLOOR - 4, p.y());
        assertTrue(p.centerX() <= 800 - t.pushRadius);
        assertTrue(p.centerX() > 700);
    }

    // ------------------------------------------------------------------ slopes

    /** Flat, a 45 degree ramp up from x=400..600 (rising 200 px), plateau. */
    private static ShapeMap hill() {
        ShapeMap m = new ShapeMap(3000, 600);
        m.rect(0, 500, 400, 600, CollisionMap.SOLID);
        m.ramp(ShapeMap.BOTH, 400, 500, 600, 300, 600, CollisionMap.SOLID);
        m.rect(600, 300, 3000, 600, CollisionMap.SOLID);
        return m;
    }

    @Test
    public void uphillSlowsMoreThanFlat() {
        setup(hill(), 300, 500);
        p.launch(Tuning.q(9.0), 0);
        // run onto the ramp
        for (int i = 0; i < 100 && p.centerX() < 430; i++) step(0);
        assertTrue(p.isOnGround());
        int a = p.angle();
        assertTrue("angle " + a, a >= 28 && a <= 36);
        int g0 = p.groundSpeed();
        steps(10, 0);
        int lostSlope = g0 - p.groundSpeed();
        // flat: friction alone loses 80 in 10 frames; the slope adds 24*sin45*10 = 170
        assertTrue("lost " + lostSlope, lostSlope > 200);
        png("uphill");
    }

    @Test
    public void downhillSpeedsUpAndRollingIsStronger() {
        int run = downhillGain(false);
        int roll = downhillGain(true);
        assertTrue("run " + run, run > 0);
        assertTrue("roll " + roll + " run " + run, roll > run * 2);
    }

    private int downhillGain(boolean roll) {
        // mirrored hill: plateau on the left, ramp down to the right
        ShapeMap m = new ShapeMap(3000, 600);
        m.rect(0, 300, 400, 600, CollisionMap.SOLID);
        m.ramp(ShapeMap.BOTH, 400, 300, 600, 500, 600, CollisionMap.SOLID);
        m.rect(600, 500, 3000, 600, CollisionMap.SOLID);
        setup(m, 390, 300);
        p.launch(Tuning.q(2.0), 0);
        if (roll) step(DOWN);
        for (int i = 0; i < 100 && p.centerX() < 440; i++) step(0);
        assertTrue(p.isOnGround());
        assertEquals(roll ? Player.State.ROLL : Player.State.RUN, p.state());
        int a = p.angle();
        assertTrue("angle " + a, a >= 220 && a <= 228);
        int g0 = p.groundSpeed();
        steps(20, 0);
        png(roll ? "downhill-roll" : "downhill-run");
        return p.groundSpeed() - g0;
    }

    @Test
    public void standsStillOnGentleSlope() {
        ShapeMap m = new ShapeMap(1000, 600);
        m.ramp(ShapeMap.BOTH, 0, 500, 1000, 400, 600, CollisionMap.SOLID); // about 6 degrees
        setup(m, 500, 440);
        steps(60, 0);
        assertTrue(p.isOnGround());
        assertEquals(0, p.groundSpeed());
    }

    @Test
    public void landsOnSlope() {
        setup(hill(), 500, 300);
        // falls from y=300 onto the ramp (surface at x=500 is y=400)
        int frames = 0;
        while (!p.isOnGround() && frames < 200) { step(0); frames++; }
        assertTrue(p.isOnGround());
        assertTrue(p.hasEvent(PlayerEvent.LANDED));
        int a = p.angle();
        assertTrue("angle " + a, a >= 28 && a <= 36);
        // falling straight onto a slope rising to the right slides you down-left
        assertTrue("gs " + p.groundSpeed(), p.groundSpeed() < 0);
        int y = p.y();
        assertTrue("y " + y, Math.abs(y - (500 - (p.x() - 400))) <= 2);
        steps(30, 0);
        assertTrue(p.centerX() < 500);
        png("land-slope");
    }

    // ------------------------------------------------------------------ air

    @Test
    public void jumpHeightAndVariableJump() {
        setup(flat(), 100, FLOOR);
        int full = jumpPeak(1000);
        // SA2: 4.875^2 / (2 * 42/256) = 72 px
        assertTrue("full " + full, full >= 68 && full <= 76);
        setup(flat(), 100, FLOOR);
        int tap = jumpPeak(1);
        assertTrue("tap " + tap, tap < full * 6 / 10 && tap > 20);
        png("jump-tap");
    }

    private int jumpPeak(int holdFrames) {
        step(JUMP);
        assertTrue(p.hasEvent(PlayerEvent.JUMPED));
        assertFalse(p.isOnGround());
        assertEquals(Player.AnimHint.JUMP, p.animHint());
        int top = p.y();
        int f = 1;
        while (!p.isOnGround() && f < 300) {
            step(f < holdFrames ? JUMP : 0);
            top = Math.min(top, p.y());
            f++;
        }
        assertTrue(p.isOnGround());
        assertEquals(FLOOR, p.y());
        return FLOOR - top;
    }

    @Test
    public void airControlAndLanding() {
        setup(flat(), 100, FLOOR);
        step(JUMP);
        steps(20, JUMP | RIGHT);
        assertTrue(p.velX() > 0);
        assertFalse(p.facingLeft());
        int f = 0;
        while (!p.isOnGround() && f++ < 200) step(RIGHT);
        assertTrue(p.isOnGround());
        assertTrue(p.groundSpeed() > 0);
        assertEquals(Player.State.RUN, p.state());
    }

    @Test
    public void ceilingBonk() {
        ShapeMap m = flat().rect(0, FLOOR - 50, 3000, FLOOR - 40, CollisionMap.SOLID);
        setup(m, 100, FLOOR);
        step(JUMP);
        boolean bonk = false;
        for (int i = 0; i < 60 && !p.isOnGround(); i++) {
            step(JUMP);
            bonk |= p.hasEvent(PlayerEvent.HIT_CEILING);
            assertTrue(p.centerY() - t.rollHeightRadius >= FLOOR - 40);
        }
        assertTrue(bonk);
        assertTrue(p.isOnGround());
    }

    @Test
    public void runsOffLedgeAndFalls() {
        ShapeMap m = new ShapeMap(3000, 600).rect(0, 300, 500, 600, CollisionMap.SOLID).rect(0, 500, 3000, 600, CollisionMap.SOLID);
        setup(m, 400, 300);
        p.launch(Tuning.q(4.0), 0);
        boolean wasAir = false;
        for (int i = 0; i < 200; i++) {
            step(RIGHT);
            if (!p.isOnGround()) { wasAir = true; assertEquals(Player.AnimHint.FALL, p.animHint()); }
        }
        assertTrue(wasAir);
        assertTrue(p.isOnGround());
        assertEquals(500, p.y());
    }

    // ------------------------------------------------------------------ TOP_ONLY

    @Test
    public void topOnlyFromBelowAndAbove() {
        int plat = FLOOR - 50;
        ShapeMap m = flat().rect(0, plat, 3000, plat + 4, CollisionMap.TOP_ONLY);
        setup(m, 200, FLOOR);
        assertEquals(FLOOR, p.y());
        step(JUMP);
        boolean above = false;
        int f = 0;
        while (f++ < 200) {
            step(JUMP);
            if (p.y() < plat) above = true;
            if (p.isOnGround()) break;
        }
        assertTrue("passed up through it", above);
        assertTrue(p.isOnGround());
        assertEquals(plat, p.y());
        // walk along it
        p.launch(Tuning.q(3.0), 0);
        steps(60, RIGHT);
        assertTrue(p.isOnGround());
        assertEquals(plat, p.y());
        png("top-only");
    }

    @Test
    public void topOnlyIsNotAWall() {
        ShapeMap m = flat().rect(500, FLOOR - 20, 520, FLOOR, CollisionMap.TOP_ONLY);
        setup(m, 400, FLOOR);
        p.launch(Tuning.q(3.0), 0);
        steps(60, RIGHT);
        assertTrue(p.centerX() > 560);
        assertEquals(FLOOR, p.y());
    }

    // ------------------------------------------------------------------ roll and spin dash

    @Test
    public void rollsAndUnrolls() {
        setup(flat(), 100, FLOOR);
        p.launch(Tuning.q(4.0), 0);
        step(DOWN);
        assertTrue(p.hasEvent(PlayerEvent.ROLL_START));
        assertEquals(Player.State.ROLL, p.state());
        assertTrue(p.isAttacking());
        assertEquals(FLOOR, p.y());
        int f = 0;
        while (p.state() == Player.State.ROLL && f++ < 1000) step(0);
        // (4.0 - 0.5) / (8/256) = 112 frames
        assertTrue("frames " + f, f >= 105 && f <= 120);
        assertEquals(0, p.groundSpeed());
        assertEquals(FLOOR, p.y());
    }

    @Test
    public void spinDashMinimumRelease() {
        setup(flat(), 100, FLOOR);
        step(DOWN);
        assertEquals(Player.State.CROUCH, p.state());
        step(DOWN | JUMP);
        assertEquals(Player.State.SPINDASH, p.state());
        assertTrue(p.hasEvent(PlayerEvent.SPINDASH_CHARGE));
        steps(5, DOWN);
        step(0);
        assertTrue(p.hasEvent(PlayerEvent.SPINDASH_RELEASE));
        assertEquals(Player.State.ROLL, p.state());
        // SA2: sSpinDashSpeeds[0] = 6.0, minus one frame of roll friction
        assertTrue("gs " + p.groundSpeed(), Math.abs(p.groundSpeed() - Tuning.q(6.0)) <= 8);
    }

    @Test
    public void spinDashFullCharge() {
        setup(flat(), 100, FLOOR);
        step(DOWN);
        step(DOWN | JUMP);
        for (int i = 0; i < 6; i++) { step(DOWN); step(DOWN | JUMP); }
        step(DOWN);
        step(0);
        assertTrue(p.hasEvent(PlayerEvent.SPINDASH_RELEASE));
        // charge capped at 8.0, minus 2 frames of 1/32 decay = level 7: 8.625
        int gs = p.groundSpeed();
        assertTrue("gs " + gs, gs >= Tuning.q(8.625) - 8 && gs <= Tuning.q(9.0));
    }

    @Test
    public void spinDashLeft() {
        setup(flat(), 1000, FLOOR);
        step(LEFT);
        steps(20, 0);
        assertTrue(p.facingLeft());
        step(DOWN);
        step(DOWN | JUMP);
        step(0);
        assertTrue(p.groundSpeed() < -Tuning.q(5.9));
    }

    // ------------------------------------------------------------------ loop

    private static final int LOOP_CX = 800, LOOP_R = 64, LOOP_CY = FLOOR - LOOP_R;

    /** A loop: layer 0 has the right half (entry), layer 1 the left half (exit). */
    private static ShapeMap loop() {
        ShapeMap m = flat();
        m.ring(ShapeMap.L0, LOOP_CX, LOOP_CY, LOOP_R, LOOP_R + 24, CollisionMap.SOLID, (x, y) -> x >= LOOP_CX);
        m.ring(ShapeMap.L1, LOOP_CX, LOOP_CY, LOOP_R, LOOP_R + 24, CollisionMap.SOLID, (x, y) -> x < LOOP_CX);
        return m;
    }

    @Test
    public void fullLoopWithLayerSwitch() {
        setup(loop(), 500, FLOOR);
        p.launch(Tuning.q(7.0), 0);
        boolean[] modes = new boolean[4];
        boolean switched = false, exited = false;
        int minY = FLOOR;
        for (int i = 0; i < 400; i++) {
            step(RIGHT);
            if (p.isOnGround()) modes[(p.angle() + 32) / 64 & 3] = true;
            minY = Math.min(minY, p.centerY());
            // the LAYER_SWITCH trigger at the top of the loop
            if (!switched && p.centerY() < LOOP_CY && p.centerX() < LOOP_CX + 8) { p.setLayer(1); switched = true; }
            if (switched && p.isOnGround() && p.centerX() > LOOP_CX + LOOP_R + 60 && p.angle() == 0) { exited = true; break; }
        }
        png("loop");
        assertTrue("switched", switched);
        assertTrue("went round: floor/right/ceiling/left " + java.util.Arrays.toString(modes),
                modes[0] && modes[1] && modes[2] && modes[3]);
        assertTrue("minY " + minY, minY < LOOP_CY - LOOP_R + 20);
        assertTrue("exited, x=" + p.centerX() + " y=" + p.y(), exited);
        assertEquals(FLOOR, p.y());
    }

    @Test
    public void tooSlowFallsOffLoop() {
        setup(loop(), 740, FLOOR);
        p.launch(Tuning.q(5.0), 0);
        boolean slipped = false, ceiling = false;
        for (int i = 0; i < 300; i++) {
            step(0);
            slipped |= p.hasEvent(PlayerEvent.SLIPPED);
            if (p.isOnGround() && p.angle() > 96 && p.angle() < 160) ceiling = true;
        }
        png("loop-slow");
        assertTrue("slipped off", slipped);
        assertFalse("never ran on the ceiling", ceiling);
        assertTrue(p.isOnGround());
        assertTrue(p.centerX() < LOOP_CX + LOOP_R);
        assertEquals(0, p.layer());
    }

    // ------------------------------------------------------------------ boosts

    @Test
    public void ringBoostDrainsAndRaisesSpeed() {
        setup(flat(), 100, FLOOR);
        p.addBoostEnergy(1000);
        assertEquals(t.boostEnergyMax, p.boostEnergy());
        step(BOOST);
        assertTrue(p.hasEvent(PlayerEvent.BOOST_START));
        assertEquals(Player.State.BOOST, p.state());
        assertTrue(p.isAttacking());
        steps(30, BOOST);
        assertEquals(t.boostSpeed, p.groundSpeed());
        assertTrue(p.groundSpeed() > t.topSpeed);
        assertEquals(t.boostEnergyMax - 31 * t.boostDrain, p.boostEnergy());
        int f = 0;
        boolean ended = false;
        while (f++ < 400) { step(BOOST); if (p.hasEvent(PlayerEvent.BOOST_END)) { ended = true; break; } }
        assertTrue(ended);
        assertEquals(0, p.boostEnergy());
        steps(10, BOOST | RIGHT);
        assertEquals(Player.State.RUN, p.state());
        assertTrue(p.groundSpeed() < t.boostSpeed);
        png("boost");
    }

    @Test
    public void boostReleaseStopsAndNeedsEnergy() {
        setup(flat(), 100, FLOOR);
        step(BOOST);
        assertFalse(p.isBoosting());
        p.addBoostEnergy(500);
        step(0);
        step(BOOST);
        assertTrue(p.isBoosting());
        step(0);
        assertFalse(p.isBoosting());
        assertTrue(p.hasEvent(PlayerEvent.BOOST_END));
    }

    @Test
    public void airBoostFloats() {
        setup(flat(), 100, FLOOR);
        p.addBoostEnergy(1000);
        step(JUMP);
        steps(10, JUMP);
        int y0 = p.centerY();
        step(BOOST);
        assertTrue(p.isBoosting());
        assertEquals(t.boostAirSpeed, p.velX());
        steps(10, BOOST);
        assertEquals(y0, p.centerY());
        assertEquals(t.boostAirSpeed, p.velX());
        int f = 0;
        while (!p.isOnGround() && f++ < 200) step(BOOST);
        assertTrue(p.isOnGround());
        assertTrue(p.isBoosting());
        png("air-boost");
    }

    // ------------------------------------------------------------------ homing

    private static final class OneTarget implements HomingTargets {
        int x, y; boolean alive = true; int finds;
        OneTarget(int x, int y) { this.x = x; this.y = y; }
        @Override public int find(int px, int py, boolean left, int range, int[] out) {
            finds++;
            if (!alive || !HomingTargets.inCone(px, py, left, range, x, y)) return -1;
            out[0] = x; out[1] = y;
            return 7;
        }
        @Override public boolean position(int id, int[] out) {
            if (!alive || id != 7) return false;
            out[0] = x; out[1] = y;
            return true;
        }
    }

    @Test
    public void homingLocksOnAndHits() {
        setup(flat(), 100, FLOOR);
        OneTarget target = new OneTarget(190, FLOOR - 40);
        p.setHomingTargets(target);
        step(JUMP);
        steps(12, JUMP);
        step(0);
        step(JUMP);
        assertTrue(p.hasEvent(PlayerEvent.HOMING_START));
        assertEquals(Player.State.HOMING, p.state());
        assertEquals(7, p.homingTarget());
        assertTrue(p.isAttacking());
        boolean hit = false;
        for (int i = 0; i < 40 && !hit; i++) {
            step(0);
            hit = p.hasEvent(PlayerEvent.HOMING_HIT);
        }
        assertTrue(hit);
        assertEquals(7, p.lastHomingTarget());
        assertTrue(Math.abs(p.centerX() - target.x) <= t.homingHitRadius + 1);
        assertTrue(Math.abs(p.centerY() - target.y) <= t.homingHitRadius + 1);
        assertTrue(p.velY() < 0);
        assertEquals(Player.State.AIR, p.state());
        target.alive = false;
        png("homing");
    }

    @Test
    public void homingIgnoresTargetBehind() {
        setup(flat(), 300, FLOOR);
        OneTarget target = new OneTarget(250, FLOOR - 40);
        p.setHomingTargets(target);
        step(JUMP);
        steps(12, JUMP);
        step(0);
        step(JUMP);
        assertFalse(p.hasEvent(PlayerEvent.HOMING_START));
        assertTrue(p.hasEvent(PlayerEvent.AIR_DASH));
        assertTrue(Math.abs(t.airDashSpeed - p.velX()) <= t.airDashSpeed / 16);
        assertEquals(Player.AnimHint.HOMING, p.animHint());
        // only once per airtime
        step(0);
        step(JUMP);
        assertFalse(p.hasEvent(PlayerEvent.AIR_DASH));
    }

    // ------------------------------------------------------------------ hooks

    @Test
    public void springBounceAndPose() {
        setup(flat(), 100, FLOOR);
        p.bounce(0, -Tuning.q(10.0), true);
        assertTrue(p.hasEvent(PlayerEvent.BOUNCED));
        step(0);
        assertFalse(p.isOnGround());
        assertEquals(Player.AnimHint.SPRING, p.animHint());
        assertFalse(p.isAttacking());
        int f = 0;
        while (p.velY() < 0 && f++ < 200) step(0);
        assertEquals(Player.AnimHint.FALL, p.animHint());
    }

    @Test
    public void dashPanelSetsGroundSpeed() {
        setup(flat(), 100, FLOOR);
        p.launch(Tuning.q(12.0), 0);
        assertTrue(p.hasEvent(PlayerEvent.LAUNCHED));
        assertTrue(p.isOnGround());
        assertEquals(Tuning.q(12.0), p.groundSpeed());
    }

    @Test
    public void hurtKnockbackThenInvulnerable() {
        setup(flat(), 300, FLOOR);
        assertTrue(p.hurt(false));
        assertEquals(Player.State.HURT, p.state());
        assertFalse(p.isAttacking());
        step(RIGHT);
        assertTrue(p.velX() < 0);
        int f = 0;
        while (!p.isOnGround() && f++ < 200) step(RIGHT);
        assertTrue(p.isOnGround());
        assertEquals(0, p.groundSpeed());
        assertTrue(p.isInvulnerable());
        assertFalse(p.hurt(true));
        steps(t.invulnerableFrames, 0);
        assertFalse(p.isInvulnerable());
        assertTrue(p.hurt(true));
    }

    @Test
    public void killFallsThroughEverything() {
        setup(flat(), 300, FLOOR);
        p.kill();
        steps(120, 0);
        assertEquals(Player.State.DEAD, p.state());
        assertTrue(p.y() > FLOOR + 100);
    }

    @Test
    public void deterministic() {
        int[] a = runScript(), b = runScript();
        assertEquals(java.util.Arrays.toString(a), java.util.Arrays.toString(b));
    }

    private int[] runScript() {
        setup(loop(), 300, FLOOR);
        int[] out = new int[600];
        for (int i = 0; i < 300; i++) {
            int b = (i % 97 < 60 ? RIGHT : LEFT) | (i % 41 == 0 ? JUMP : 0) | (i % 53 < 5 ? DOWN : 0);
            step(b);
            out[i * 2] = p.centerXSub();
            out[i * 2 + 1] = p.centerYSub();
        }
        return out;
    }

    // ------------------------------------------------------------------ stress

    @Test
    public void lapsInsideClosedCircle() {
        for (int r : new int[] {40, 64, 100}) {
            for (int speed : new int[] {7, 10, 15}) {
                int c = 300;
                ShapeMap m = new ShapeMap(600, 600);
                m.rect(0, 0, 600, 600, CollisionMap.SOLID);
                m.fill(ShapeMap.BOTH, CollisionMap.EMPTY, 0, 0, 600, 600, (x, y) -> {
                    double dx = x + 0.5 - c, dy = y + 0.5 - c;
                    return dx * dx + dy * dy < (double) r * r;
                });
                setup(m, c, c + r);
                assertTrue(p.isOnGround());
                p.launch(Tuning.q(speed), 0);
                int laps = 0, lastQuadrant = 0;
                for (int i = 0; i < 600; i++) {
                    step(RIGHT);
                    double dx = p.centerX() - c, dy = p.centerY() - c;
                    assertTrue("r=" + r + " v=" + speed + " outside", Math.sqrt(dx * dx + dy * dy) < r);
                    int q = p.isOnGround() ? (p.angle() + 32) / 64 & 3 : lastQuadrant;
                    if (lastQuadrant == 3 && q == 0) laps++;
                    lastQuadrant = q;
                }
                if (r == 64 && speed == 10) png("circle");
                assertTrue("r=" + r + " v=" + speed + " laps " + laps, laps >= 3);
            }
        }
    }

    @Test
    public void bumpyTerrainAtBoostSpeed() {
        ShapeMap m = new ShapeMap(9000, 600);
        m.fill(ShapeMap.BOTH, CollisionMap.SOLID, 0, 0, 9000, 600,
                (x, y) -> y >= 400 + 40 * Math.sin(x / 70.0) + 15 * Math.sin(x / 23.0));
        setup(m, 100, 300);
        p.addBoostEnergy(1000);
        steps(30, 0);
        int air = 0;
        for (int i = 0; i < 1000; i++) {
            step((i % 200 < 150 ? BOOST : 0) | RIGHT);
            if (i % 200 == 199) p.addBoostEnergy(1000);
            if (!p.isOnGround()) air++;
        }
        png("bumpy");
        assertTrue("x " + p.centerX(), p.centerX() > 5000);
        assertTrue(p.y() > 330 && p.y() < 470);
    }

    @Test
    public void halfPipeRollDownAndBack() {
        int c = 400, r = 200;
        ShapeMap m = new ShapeMap(800, 600);
        m.fill(ShapeMap.BOTH, CollisionMap.SOLID, 0, 0, 800, 600, (x, y) -> {
            double dx = x + 0.5 - c, dy = y + 0.5 - 300;
            return y >= 300 && dx * dx + dy * dy >= (double) r * r;
        });
        setup(m, c - 150, 300 + 132);
        assertTrue(p.isOnGround());
        p.launch(Tuning.q(1.0), 0);
        step(DOWN);
        assertEquals(Player.State.ROLL, p.state());
        int crossings = 0, lastSign = 0;
        for (int i = 0; i < 1200; i++) {
            step(0);
            int s = Integer.signum(p.centerX() - c);
            if (s != 0 && lastSign != 0 && s != lastSign) crossings++;
            if (s != 0) lastSign = s;
        }
        png("halfpipe");
        // rolls across, unrolls at the turnaround (below 0.5), runs back and stops on a gentle
        // part (standing still ignores slopes under ~33 deg)
        assertTrue("crossings " + crossings, crossings >= 2);
        assertTrue(p.isOnGround());
        assertEquals(0, p.groundSpeed());
        assertTrue(Math.abs(p.centerX() - c) < 110);
    }

    @Test
    public void jumpOffWallGoesAwayFromIt() {
        int c = 300, r = 100;
        ShapeMap m = new ShapeMap(600, 600);
        m.rect(0, 0, 600, 600, CollisionMap.SOLID);
        m.fill(ShapeMap.BOTH, CollisionMap.EMPTY, 0, 0, 600, 600, (x, y) -> {
            double dx = x + 0.5 - c, dy = y + 0.5 - c;
            return dx * dx + dy * dy < (double) r * r;
        });
        setup(m, c, c + r);
        p.launch(Tuning.q(9.0), 0);
        int f = 0;
        while (!(p.isOnGround() && p.angle() >= 56 && p.angle() <= 72) && f++ < 100) step(RIGHT);
        assertTrue("reached the right wall", f < 100);
        step(JUMP);
        assertTrue(p.hasEvent(PlayerEvent.JUMPED));
        assertTrue("vx " + p.velX(), p.velX() < -Tuning.q(3.0));
    }

    @Test
    public void slowOnSteepRampSlidesBack() {
        ShapeMap m = new ShapeMap(2000, 600);
        m.rect(0, 500, 2000, 600, CollisionMap.SOLID);
        m.ramp(ShapeMap.BOTH, 400, 500, 500, 330, 600, CollisionMap.SOLID); // about 60 degrees
        m.rect(500, 330, 2000, 600, CollisionMap.SOLID);
        setup(m, 340, 500);
        p.launch(Tuning.q(4.0), 0);
        int maxX = 0;
        for (int i = 0; i < 300; i++) { step(0); maxX = Math.max(maxX, p.centerX()); }
        png("steep");
        assertTrue(p.isOnGround());
        assertEquals(500, p.y());
        assertTrue(p.centerX() < 400);
        assertTrue(maxX < 500);
    }

    @Test
    public void attachesToSteepCeilingButBonksFlatOne() {
        int c = 300, r = 100;
        ShapeMap m = new ShapeMap(600, 600);
        m.rect(0, 0, 600, 600, CollisionMap.SOLID);
        m.fill(ShapeMap.BOTH, CollisionMap.EMPTY, 0, 0, 600, 600, (x, y) -> {
            double dx = x + 0.5 - c, dy = y + 0.5 - c;
            return dx * dx + dy * dy < (double) r * r;
        });
        // steep: hits the upper-right quarter where it is still more wall than ceiling
        setup(m, c, c + r);
        p.bounce(Tuning.q(5.0), -Tuning.q(10.0), false);
        boolean attached = false;
        for (int i = 0; i < 40 && !attached; i++) {
            step(0);
            attached = p.isOnGround() && p.angle() > 64 && p.angle() < 128;
        }
        assertTrue(attached);
        assertTrue("runs on up the curve, gs " + p.groundSpeed(), p.groundSpeed() > 0);
        // flatter: a head bump
        setup(m, c, c + r);
        p.bounce(Tuning.q(2.0), -Tuning.q(10.0), false);
        boolean bonk = false;
        for (int i = 0; i < 40 && !bonk; i++) { step(0); bonk = p.hasEvent(PlayerEvent.HIT_CEILING); }
        assertTrue(bonk);
        assertFalse(p.isOnGround());
        assertTrue(p.velY() >= 0);
    }

    @Test
    public void leftAndRightAreMirrored() {
        // a symmetric bump in the middle of a flat floor
        ShapeMap m = flat();
        m.fill(ShapeMap.BOTH, CollisionMap.SOLID, 0, 0, 3000, FLOOR, (x, y) -> {
            double dx = x + 0.5 - 1500;
            return Math.abs(dx) < 120 && y + 0.5 >= FLOOR - 40 * Math.cos(dx / 120 * Math.PI / 2);
        });
        setup(m, 1200, FLOOR);
        int[] right = new int[300];
        for (int i = 0; i < 300; i++) { step(RIGHT | (i == 150 ? JUMP : 0)); right[i] = p.centerXSub() - (1200 << 8); }
        setup(m, 1800, FLOOR);
        for (int i = 0; i < 300; i++) {
            step(LEFT | (i == 150 ? JUMP : 0));
            int left = (1800 << 8) - p.centerXSub();
            assertTrue("frame " + i + " right " + right[i] + " left " + left, Math.abs(right[i] - left) <= 256);
        }
    }

    // ------------------------------------------------------------------ water

    private int jumpHeight() {
        int y0 = p.y(), top = y0;
        step(JUMP);
        while (!p.isOnGround()) { step(JUMP); top = Math.min(top, p.y()); }
        return y0 - top;
    }

    @Test
    public void underwaterRunsAtHalfSpeedAndJumpsAsHighButSlower() {
        setup(flat(), 100, FLOOR);
        int landJump = jumpHeight();
        p.setUnderwater(true);
        assertTrue(p.isUnderwater());
        steps(600, RIGHT);
        assertEquals("top speed halved", t.topSpeed / 2, p.groundSpeed());
        steps(200, 0);
        int air = 0, y0 = p.y(), top = y0;
        step(JUMP);
        while (!p.isOnGround()) { step(JUMP); top = Math.min(top, p.y()); air++; }
        int waterJump = y0 - top;
        // SPG: 3.5^2 / 0.0625 vs 6.5^2 / 0.21875: about the same height, about twice the air time
        assertTrue("water jump " + waterJump + " vs land " + landJump, Math.abs(waterJump - landJump) <= landJump / 6);
        assertTrue("slower: " + air + " frames", air > 2 * landJump / 3);
        png("underwater-jump");
    }

    @Test
    public void divingInSlowsAndLeavingWhileRisingDoubles() {
        setup(flat(), 100, FLOOR);
        steps(100, RIGHT);
        step(JUMP);
        int vx = p.velX();
        p.setUnderwater(true);
        assertEquals(vx / 2, p.velX());
        steps(5, JUMP);
        int vy = p.velY();
        assertTrue(vy < 0);
        p.setUnderwater(false);
        assertEquals(vy * 2, p.velY());
    }
}
