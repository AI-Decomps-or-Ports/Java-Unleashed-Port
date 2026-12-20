package unleashed.advance.physics;

/**
 * Every physics constant of the Advance engine, in one place.
 *
 * <p>Units: positions and speeds are Q8 fixed point (256 = 1 pixel, or 1 pixel per frame);
 * accelerations are Q8 per frame. Sizes are whole pixels. Angles are 0..255 (64 = 90 degrees).
 * The engine runs one update per frame at 60 Hz, like Sonic Advance 2.
 *
 * <p>Sources: "SA2" means the value was read from the behaviour of the SAT-R/sa2 decompilation
 * (src/game/shared/stage/player.c and include/game/shared/parameters/characters.h); no code was
 * copied. "SPG" means the Sonic Physics Guide (info.sonicretro.org). "Ours" means a design choice
 * for this port (Unleashed moves that SA2 doesn't have), to be checked in the device play-test.
 *
 * <p>Fields are public and mutable so a debug menu can tweak them live; use {@link #advance()} or
 * {@link #rush()} for a fresh preset.
 */
public final class Tuning implements Cloneable {
    /** Q8 helper: {@code q(4.875)} = 1248. */
    public static int q(double v) { return (int) Math.round(v * 256.0); }

    // ---- Ground running ----
    /** Running acceleration by ring tier (SA2: playerBoostPhysicsTable[tier][0] = 8,12,14,16,18 /256). */
    public int[] ringAcceleration = {8, 12, 14, 16, 18};
    /** Ring counts where each tier starts (SA2: 0, 11, 50, 100, 150 rings). */
    public int[] ringTierStart = {0, 11, 50, 100, 150};
    /** Pressing against the motion (SA2: 64/256, the second column of playerBoostPhysicsTable). */
    public int deceleration = 64;
    /** No input on the ground (SA2: 8/256). */
    public int friction = 8;
    /** Speed after turning around through zero while braking (SPG: 0.5). */
    public int turnaroundSpeed = q(0.5);
    /** Input accelerates only below this (SA2: topSpeed 6.0). */
    public int topSpeed = q(6.0);
    /** Hard cap on |groundSpeed| and |velX| (SA2: PLAYER_AIR_SPEED_MAX 15.0, the boost maxSpeed). */
    public int speedCap = q(15.0);
    /** Skid animation starts when braking from at least this speed (SA2: braking from about 3.0). */
    public int skidMinSpeed = q(3.0);

    // ---- Slopes ----
    /** Slope gravity while running at sin = 1 (SA2: (sin*3)>>5 with a Q8 sine = 24/256). */
    public int slopeRun = 24;
    /** Slope gravity while rolling downhill (SA2: the sin*60 roll term; 60/256 at sin = 1). */
    public int slopeRollDown = 60;
    /** Slope gravity while rolling uphill (SA2: a quarter of the downhill term). */
    public int slopeRollUp = 15;
    /** Standing still, slope gravity smaller than this is ignored (SPG/S3K 13/256: you can stand on gentle slopes). */
    public int slopeIdleMin = 13;
    /** Below this |groundSpeed| you fall off walls and ceilings (SA2: 1.875). */
    public int minWallSpeed = q(1.875);
    /** Falling off starts at this angle from the floor (SA2 uses 45 deg = 32; we use 36 = 50.6 deg so pixel jitter on a 45 deg slope doesn't drop you). */
    public int slipAngle = 36;
    /** Slipping at this angle or steeper (vertical and beyond) drops you off; below it you slide (SPG/S3K: 0x40). */
    public int fallAngle = 64;
    /** Frames of ignored left/right after slipping (SA2: half a second). */
    public int controlLockFrames = 30;

    // ---- Air ----
    /** Gravity (SA2: PLAYER_GRAVITY 42/256). */
    public int gravity = 42;
    /** Gravity while rising. SA2 has a variant that halves it while rising (21); the plain one is 42. Open question, see docs. */
    public int risingGravity = 42;
    /** Max fall speed (SA2: PLAYER_AIR_SPEED_MAX 15.0). */
    public int maxFallSpeed = q(15.0);
    /** Jump impulse along the surface normal (SA2: PLAYER_JUMP_HEIGHT 4.875). */
    public int jumpSpeed = q(4.875);
    /** Releasing jump while rising clamps upward speed to this (SA2: PLAYER_MAX_NOT_HELD_JUMP_FORCE 3.0). */
    public int jumpReleaseSpeed = q(3.0);
    /** Air acceleration = running acceleration times this (SPG: 2x). */
    public int airAccelerationFactor = 2;
    /** Air drag: while -4 < velY < 0, velX -= velX / 32 each frame (SPG). */
    public int airDragMaxRise = q(4.0);
    public int airDragDivisor = 32;

    // ---- Rolling and spin dash ----
    /** Roll starts with DOWN at this speed or more (SA2: 0.5). */
    public int rollMinSpeed = q(0.5);
    /** Roll ends below this speed (SA2: 0.5). */
    public int unrollSpeed = q(0.5);
    /** Rolling friction (SA2: 8/256). */
    public int rollFriction = 8;
    /** Rolling against the motion (SA2: 0.09375 = 24/256). */
    public int rollDeceleration = 24;
    /** Speed after reversing through zero while rolling (SA2: 0.375). */
    public int rollTurnSpeed = q(0.375);
    /** Spin dash release speeds by charge level (SA2: sSpinDashSpeeds 6.0 + n * 0.375, n = 0..8). */
    public int[] spinDashSpeeds = {q(6.0), q(6.375), q(6.75), q(7.125), q(7.5), q(7.875), q(8.25), q(8.625), q(9.0)};
    /** Charge added per JUMP press (SA2: 2.0). Charge level = charge >> 8. */
    public int spinDashPress = q(2.0);
    /** Charge cap (SA2: 8.0, the last table index). */
    public int spinDashMaxCharge = q(8.0);
    /** Charge decays by charge >> this each frame (SPG/S2: 1/32). */
    public int spinDashDecayShift = 5;

    // ---- Advance 2 boost mode (top speed rises after running at top speed for a while) ----
    /** Boost counter (it grows by the running acceleration each frame at top speed) needed, by ring tier (SA2: playerBoostThresholdTable 8.0, 7.96875, 6.5625, 5.625, 4.21875). */
    public int[] boostModeThreshold = {q(8.0), q(7.96875), q(6.5625), q(5.625), q(4.21875)};
    /** Top speed in boost mode (SA2: 12.0). */
    public int boostModeTopSpeed = q(12.0);
    /** Boost mode ends on the ground below this (SA2: 4.5). */
    public int boostModeEndSpeed = q(4.5);
    /** Boost mode breaks enemies on contact (SA2 behaviour as remembered; check in play-test). */
    public boolean boostModeAttacks = true;

    // ---- Unleashed ring-energy boost (ours) ----
    /** Full gauge. */
    public int boostEnergyMax = 1000;
    /** Drained per frame while boosting (1000 / 5 = 200 frames = 3.3 s of a full gauge). */
    public int boostDrain = 5;
    /** Energy needed to start a boost. */
    public int boostStartMin = 50;
    /** Ground boost speed (ours: 10 px/frame, between SA2 top speed 6 and boost mode 12). */
    public int boostSpeed = q(10.0);
    /** Ground boost: speed kicks to at least this on start... */
    public int boostKickSpeed = q(6.0);
    /** ...then rises by this per frame up to boostSpeed. */
    public int boostAcceleration = q(0.5);
    /** Air boost: horizontal speed. */
    public int boostAirSpeed = q(9.0);
    /** Air boost: frames without gravity after starting it (once per airtime). */
    public int boostAirFloatFrames = 20;

    // ---- Homing attack and air dash (ours, Rush/Unleashed style) ----
    /** Search range in pixels from the player's centre. */
    public int homingRange = 112;
    /** Homing flight speed. */
    public int homingSpeed = q(9.0);
    /** Counts as a hit within this many pixels of the target centre. */
    public int homingHitRadius = 10;
    /** Give up after this many frames. */
    public int homingMaxFrames = 45;
    /** Upward speed after a homing hit. */
    public int homingBounceSpeed = q(4.5);
    /** Air dash speed when there is no target. */
    public int airDashSpeed = q(6.0);
    /** Frames the air dash keeps the HOMING animation hint. */
    public int airDashFrames = 12;

    // ---- Hurt / death / springs ----
    /** Knockback (SPG: 2.0 away from the hazard, 4.0 up, gravity 0.1875 while hurt). */
    public int hurtSpeedX = q(2.0);
    public int hurtSpeedY = q(4.0);
    public int hurtGravity = 48;
    /** Invulnerability after a hit (SPG: 120 frames). */
    public int invulnerableFrames = 120;
    /** Death hop (SPG: 7.0). */
    public int deathSpeedY = q(7.0);
    /** Left/right lock after a horizontal spring on the ground (SPG/S2: 16 frames). */
    public int springLockFrames = 16;
    /**
     * Springs, dash panels and boost rings that throw the player into the air switch the air drag
     * off until the player lands (ours: the original stages are laid out for drag-free launches;
     * level 0's spring at x 454 must clear a 250 px spike pit). SA2 keeps the drag: false.
     */
    public boolean launchWithoutDrag = false;

    // ---- Body and sensors (pixels) ----
    /** Standing half-width and half-height (SA2: 6 and 14). */
    public int standWidthRadius = 6;
    public int standHeightRadius = 14;
    /** Rolling / jumping ball (ours; SA2 value not found; SPG ratio 7/14 vs 9/19). */
    public int rollWidthRadius = 6;
    public int rollHeightRadius = 9;
    /** Wall sensor reach from the centre (SA2: width offset + 2 or 3 = 9). */
    public int pushRadius = 9;
    /** On flat ground the wall ray sits this many pixels above the feet so low steps block (SPG: centre + 8). */
    public int wallRayLow = 6;
    /** Floor sensors snap up at most this much (SPG: 14). */
    public int snapUp = 14;
    /** Floor sensors snap down at most min(|speed| + 4, this) (SPG/S2: 14). */
    public int snapDownMax = 14;
    /** Half the distance between the two angle probes. */
    public int angleSpan = 8;
    /** The angle probes (centre and +/- angleSpan) must lie on a line to within this many pixels, or the angle is kept. */
    public int angleSmooth = 4;
    /** ...except when the new angle is within this of the current one (tight curves like small loops). */
    public int angleSmoothKeep = 12;
    /** Largest believable angle change in one 4 px substep (40 = 56 deg); bigger jumps keep the old angle. */
    public int maxAngleStep = 40;
    /** Walking on a TOP_ONLY surface you may step up at most this much per substep. */
    public int topOnlyStep = 6;
    /** Hitbox half-width for objects (half-height is the current body half-height). */
    public int hitboxHalfWidth = 8;

    // ---- Animation hint thresholds ----
    public int animRunSpeed = q(3.0);
    public int animDashSpeed = q(6.0);

    /**
     * The default for Advance mode: the Advance 2 feel (gravity, jump, slopes, rolling, spin dash,
     * boost mode are SA2's) tuned for the original Unleashed stage layouts, which are built
     * around fast starts and the boost (see docs/ADVANCE.md, "Tuning for these stages"):
     * <ul>
     * <li>Acceleration doubled (16/256 at 0 rings, up to 24/256): level 5's first loop is 260 px
     *     from the start; at SA2's 8/256 the player reaches it at 4 px/frame and falls off, at
     *     16/256 at 5.7 px/frame and runs it. Unleashed's own run gets to top speed in about 1.8 s;
     *     SA2 takes 3.2 s.</li>
     * <li>Springs, dash panels and boost rings launch without air drag until landing
     *     ({@link #launchWithoutDrag}).</li>
     * <li>The boost gauge works like the original's energy meter (0..100 there, x10 here): a ring
     *     adds 10, the boost item 300, the stage starts at 300, and the boost drains 3 per frame,
     *     so a full gauge lasts 5.6 s (the original: 100 updates, 6.2 s). The boost needs only 20 to
     *     start and kicks to 7 px/frame, so it is the move for getting going and for loops.</li>
     * </ul>
     */
    public static Tuning unleashed() {
        Tuning t = new Tuning();
        t.ringAcceleration = new int[] {16, 18, 20, 22, 24};
        t.launchWithoutDrag = true;
        t.boostDrain = 3;
        t.boostStartMin = 20;
        t.boostKickSpeed = q(7.0);
        return t;
    }

    /** A copy of every value (arrays copied too). */
    public Tuning copy() {
        try {
            Tuning c = (Tuning) clone();
            c.ringAcceleration = ringAcceleration.clone();
            c.ringTierStart = ringTierStart.clone();
            c.spinDashSpeeds = spinDashSpeeds.clone();
            c.boostModeThreshold = boostModeThreshold.clone();
            return c;
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }

    /**
     * Under water, from the land tuning {@code t}, with the Sonic Physics Guide's ratios
     * ("Underwater" section; S1-S3K): acceleration, deceleration, friction, top speed and rolling
     * friction halved (air acceleration follows the running acceleration); gravity 0.0625 instead
     * of 0.21875 (x 2/7); jump 3.5 instead of 6.5 and the early-release cap 2 instead of 4; the
     * hurt knockback halved. Springs, the spin dash, the homing attack and the Unleashed boost
     * are unchanged (the boost is how the original's water sections are crossed fast).
     */
    public static Tuning underwater(Tuning t) {
        Tuning w = t.copy();
        for (int i = 0; i < w.ringAcceleration.length; i++) w.ringAcceleration[i] = Math.max(1, t.ringAcceleration[i] / 2);
        w.deceleration = t.deceleration / 2;
        w.friction = Math.max(1, t.friction / 2);
        w.topSpeed = t.topSpeed / 2;
        w.boostModeTopSpeed = t.boostModeTopSpeed / 2;
        w.rollFriction = Math.max(1, t.rollFriction / 2);
        w.gravity = Math.max(1, t.gravity * 2 / 7);
        w.risingGravity = Math.max(1, t.risingGravity * 2 / 7);
        w.jumpSpeed = t.jumpSpeed * 7 / 13;
        w.jumpReleaseSpeed = t.jumpReleaseSpeed / 2;
        w.hurtSpeedX = t.hurtSpeedX / 2;
        w.hurtSpeedY = t.hurtSpeedY / 2;
        w.hurtGravity = Math.max(1, t.hurtGravity * 2 / 7);
        return w;
    }

    /** The default: Sonic Advance 2 numbers plus our Unleashed moves. */
    public static Tuning advance() { return new Tuning(); }

    /**
     * A faster, more forgiving preset in the spirit of Sonic Rush (not sourced: Rush isn't decompiled;
     * guessed from feel). Quicker acceleration, earlier boost mode, stronger boost.
     */
    public static Tuning rush() {
        Tuning t = new Tuning();
        t.ringAcceleration = new int[] {12, 14, 16, 18, 20};
        t.topSpeed = q(7.0);
        t.boostModeThreshold = new int[] {q(4.0), q(3.5), q(3.0), q(2.5), q(2.0)};
        t.boostSpeed = q(11.0);
        t.boostDrain = 4;
        t.homingSpeed = q(10.0);
        return t;
    }
}
