package unleashed.advance.physics;

import unleashed.advance.stage.CollisionMap;

/**
 * Sonic Advance 2-style player engine, plus Unleashed's ring-energy boost and homing attack.
 *
 * <h3>Coordinates and units</h3>
 * Pixels, y grows downward. Internally everything is Q8 fixed point (256 = 1 pixel) and integer
 * math only (the sine table and atan2 use StrictMath, so results are the same on every JVM), so a
 * run is deterministic given the same inputs. The engine expects 60 updates per second.
 * <ul>
 * <li>{@link #x()}, {@link #y()}: the <b>feet</b> point, the centre of the bottom of the body. On a
 * wall or ceiling the "bottom" is the side touching the surface (it follows {@link #angle()}).
 * Standing on flat ground whose top solid pixel row is Y, y() == Y.</li>
 * <li>{@link #centerX()}, {@link #centerY()}: the body centre (the rotation pivot for drawing).</li>
 * <li>Angles 0..255: 0 = flat floor, 64 = right wall (running up it), 128 = ceiling, 192 = left
 * wall. Positive ground speed moves along (cos a, -sin a): right on the floor, up a right wall.</li>
 * </ul>
 *
 * <h3>Collision</h3>
 * Sensors read {@link CollisionMap#solid} on the player's current {@link #layer()}. Floor sensors
 * A/B (at +/- width radius), wall sensors (at the centre, lower on flat ground) and ceiling sensors
 * work in four angle modes (floor, right wall, ceiling, left wall) by rotating the map in 90 degree
 * steps. The surface angle is measured from two height probes, because the map has no angles.
 * TOP_ONLY pixels count only in floor mode, when landing from above or walking on them.
 * Movement is split into substeps of at most 4 pixels so fast motion can't tunnel.
 */
public final class Player {
    /** What the player is doing (one at a time). */
    public enum State { RUN, AIR, ROLL, SPINDASH, CROUCH, LOOKUP, BOOST, HOMING, HURT, DEAD }

    /** Which original animation the runner should show. */
    public enum AnimHint {
        IDLE, WALK, RUN, DASH, ROLL, JUMP, SPRING, FALL, SKID, CROUCH, LOOKUP, SPINDASH, BOOST,
        HOMING, HURT, DEAD
    }

    private enum Ground { RUN, ROLL, CROUCH, LOOKUP, SPINDASH }

    private static final int NO_HIT = Integer.MIN_VALUE;
    private static final int STEP_MAX = 4 << 8;
    /** Q12 sine, 256 steps per turn (counter-clockwise on screen). */
    private static final int[] SIN = new int[256];
    static {
        for (int i = 0; i < 256; i++) SIN[i] = (int) Math.round(4096.0 * StrictMath.sin(i * Math.PI / 128.0));
    }

    /** The tuning in effect: {@link #land}, or {@link #water} while under water. */
    private Tuning t;
    private final Tuning land;
    private Tuning water;
    private boolean underwater;
    private CollisionMap map;

    // Body
    private int cx, cy;          // centre, Q8 world
    private int vx, vy;          // air velocity, Q8/frame
    private int gs;              // ground speed, Q8/frame
    private int angle;           // 0..255
    private int mode;            // 0 floor, 1 right wall, 2 ceiling, 3 left wall
    private boolean onGround;
    private boolean curled;      // ball: rolling, jumping, spin dash, homing
    private Ground ground = Ground.RUN;
    private boolean facingLeft;
    private int layer;
    private int controlLock;
    private boolean skidding;

    // Air
    private boolean jumped;      // airborne from a jump: variable jump height applies
    private boolean springPose;
    private boolean launchPose;
    /** Launched by a spring/dash panel/boost ring with Tuning.launchWithoutDrag: no air drag until landing. */
    private boolean noDrag;
    private int straightFrames;
    private boolean airActionUsed;
    private int airDashTimer;

    // Moves
    private int spinCharge;
    private int rings;
    private int boostCounter;
    private boolean boostMode;
    private int boostEnergy;
    private boolean boosting;
    private boolean airBoostUsed;
    private int airBoostFloat;
    private HomingTargets targets;
    private int homingId = -1;
    private int homingTimer;
    private int lastHomingHit = -1;
    private final int[] tmp = new int[2];

    // Damage
    private boolean hurt;
    private boolean dead;
    private int invulnerable;

    // Frame
    private int buttons, prevButtons;
    private int events;

    public Player(Tuning tuning) {
        this.t = tuning == null ? Tuning.advance() : tuning;
        this.land = this.t;
    }

    public Tuning tuning() { return land; }

    /** Whether the player is under water (the runner sets it from the stage's water regions). */
    public boolean isUnderwater() { return underwater; }

    /**
     * Enters or leaves the water (SPG: under water acceleration, friction and top speed are halved,
     * gravity drops to 0.0625 of 0.21875, jumps to 3.5 of 6.5, see {@link Tuning#underwater}).
     * Diving in from the air halves the horizontal and quarters the vertical speed; leaving the
     * water while rising doubles the rise (SPG), at most to the land jump speed plus half.
     */
    public void setUnderwater(boolean in) {
        if (in == underwater) return;
        underwater = in;
        if (in) {
            if (water == null) water = Tuning.underwater(land);
            t = water;
            if (!onGround && !dead) {
                vx /= 2;
                vy /= 4;
            }
        } else {
            t = land;
            if (!onGround && !dead && vy < 0) vy = Math.max(vy * 2, -(land.jumpSpeed * 3 / 2));
        }
    }

    // ===================================================================== lifecycle

    /** Puts the player's feet at pixel (x, y), standing, in the air until the first update finds ground. */
    public void spawn(int x, int y) {
        onGround = false; curled = false; ground = Ground.RUN;
        cx = x << 8;
        cy = (y - t.standHeightRadius) << 8;
        vx = vy = gs = 0; angle = 0; mode = 0;
        facingLeft = false; controlLock = 0; skidding = false;
        jumped = springPose = launchPose = airActionUsed = noDrag = false; airDashTimer = 0;
        spinCharge = 0; boostCounter = 0; boostMode = false; boosting = false;
        airBoostUsed = false; airBoostFloat = 0; homingId = -1; homingTimer = 0; lastHomingHit = -1;
        hurt = dead = false; invulnerable = 0; prevButtons = buttons = 0; events = 0;
    }

    /** One frame. {@code buttons} is a set of {@link Buttons} bits. */
    public void update(int buttons, CollisionMap map) {
        this.map = map;
        this.buttons = buttons;
        int pressed = buttons & ~prevButtons;
        prevButtons = buttons;
        events = 0;
        if (dead) {
            vy = Math.min(vy + t.gravity, t.maxFallSpeed);
            cx += vx; cy += vy;
            return;
        }
        if (invulnerable > 0) invulnerable--;
        if (airDashTimer > 0) airDashTimer--;
        ringBoost(pressed);
        if (onGround) groundStep(pressed);
        else airStep(pressed);
        boostModeStep();
    }

    // ===================================================================== ground

    private void groundStep(int pressed) {
        boolean locked = controlLock > 0;
        if (locked) controlLock--;
        boolean l = !locked && (buttons & Buttons.LEFT) != 0;
        boolean r = !locked && (buttons & Buttons.RIGHT) != 0;
        if (l && r) { l = false; r = false; }
        boolean down = (buttons & Buttons.DOWN) != 0;
        boolean up = (buttons & Buttons.UP) != 0;
        boolean jumpPressed = (pressed & Buttons.JUMP) != 0;

        switch (ground) {
            case SPINDASH:
                if (down) {
                    if (jumpPressed) {
                        spinCharge = Math.min(t.spinDashMaxCharge, spinCharge + t.spinDashPress);
                        events |= PlayerEvent.SPINDASH_CHARGE;
                    }
                    spinCharge -= spinCharge >> t.spinDashDecayShift;
                    gs = 0;
                } else {
                    int idx = Math.min(t.spinDashSpeeds.length - 1, spinCharge >> 8);
                    gs = facingLeft ? -t.spinDashSpeeds[idx] : t.spinDashSpeeds[idx];
                    spinCharge = 0;
                    ground = Ground.ROLL;
                    events |= PlayerEvent.SPINDASH_RELEASE;
                }
                break;
            case CROUCH:
                if (!down || gs != 0 || boosting) ground = Ground.RUN;
                else if (jumpPressed) {
                    ground = Ground.SPINDASH;
                    spinCharge = 0;
                    setCurled(true);
                    events |= PlayerEvent.SPINDASH_CHARGE;
                    jumpPressed = false;
                }
                break;
            case LOOKUP:
                if (!up || gs != 0 || boosting) ground = Ground.RUN;
                break;
            default:
                break;
        }

        if (jumpPressed && ground != Ground.SPINDASH && ground != Ground.CROUCH) {
            jump();
            airMove();
            return;
        }

        if (ground == Ground.RUN && !boosting) {
            if (down && !l && !r && Math.abs(gs) >= t.rollMinSpeed) {
                ground = Ground.ROLL;
                setCurled(true);
                events |= PlayerEvent.ROLL_START;
            } else if (down && gs == 0 && !l && !r) {
                ground = Ground.CROUCH;
            } else if (up && gs == 0 && !l && !r) {
                ground = Ground.LOOKUP;
            }
        }

        boolean skidNow = false;
        if (boosting) {
            boostGroundSpeed();
        } else {
            switch (ground) {
                case RUN: {
                    int term = mulQ12(t.slopeRun, SIN[angle]);
                    if (gs != 0 || Math.abs(term) >= t.slopeIdleMin) gs -= term;
                    skidNow = runInput(l, r);
                    break;
                }
                case ROLL: {
                    int s = SIN[angle];
                    boolean uphill = gs != 0 && Integer.signum(gs) == Integer.signum(s);
                    gs -= mulQ12(uphill ? t.slopeRollUp : t.slopeRollDown, s);
                    rollInput(l, r);
                    if (Math.abs(gs) < t.unrollSpeed) {
                        gs = 0;
                        ground = Ground.RUN;
                        setCurled(false);
                    }
                    break;
                }
                default:
                    gs = 0;
                    break;
            }
        }
        if (skidNow && !skidding) events |= PlayerEvent.SKID_START;
        skidding = skidNow;
        gs = clamp(gs, t.speedCap);

        groundMove();

        if (onGround && !boosting && controlLock == 0 && Math.abs(gs) < t.minWallSpeed
                && angle >= t.slipAngle && angle <= 256 - t.slipAngle) {
            controlLock = t.controlLockFrames;
            events |= PlayerEvent.SLIPPED;
            if (angle >= t.fallAngle && angle <= 256 - t.fallAngle) {
                // wall or ceiling: drop off (SA2 zeroes the ground speed and goes airborne)
                gs = 0;
                ground = Ground.RUN;
                if (curled) setCurled(false);
                leaveGround(0, 0);
            } else if (ground != Ground.ROLL) {
                // steep slope short of vertical: stay on it and slide down with left/right locked (SPG/S3K)
                ground = Ground.RUN;
            }
        }
    }

    /** Running input; returns true while braking against the motion. */
    private boolean runInput(boolean l, boolean r) {
        int acc = acceleration(), top = topSpeed();
        int before = Math.abs(gs);
        if (l) {
            if (gs > 0) {
                gs -= t.deceleration;
                if (gs <= 0) gs = -t.turnaroundSpeed;
                return skidding || before >= t.skidMinSpeed;
            }
            if (gs > -top) { gs -= acc; if (gs < -top) gs = -top; }
            facingLeft = true;
        } else if (r) {
            if (gs < 0) {
                gs += t.deceleration;
                if (gs >= 0) gs = t.turnaroundSpeed;
                return skidding || before >= t.skidMinSpeed;
            }
            if (gs < top) { gs += acc; if (gs > top) gs = top; }
            facingLeft = false;
        } else {
            gs -= Integer.signum(gs) * Math.min(Math.abs(gs), t.friction);
        }
        return false;
    }

    private void rollInput(boolean l, boolean r) {
        if (l && gs > 0) {
            gs -= t.rollDeceleration;
            if (gs < 0) gs = -t.rollTurnSpeed;
        } else if (r && gs < 0) {
            gs += t.rollDeceleration;
            if (gs > 0) gs = t.rollTurnSpeed;
        }
        gs -= Integer.signum(gs) * Math.min(Math.abs(gs), t.rollFriction);
        if (gs != 0) facingLeft = gs < 0;
    }

    private void boostGroundSpeed() {
        int dir = facingLeft ? -1 : 1;
        int along = gs * dir;
        if (along < t.boostSpeed) {
            along = Math.min(t.boostSpeed, Math.max(along, 0) + t.boostAcceleration);
            gs = along * dir;
        }
    }

    private void jump() {
        int s = SIN[angle], c = COS(angle);
        if (!curled) setCurled(true);
        int nvx = mulQ12(gs, c) - mulQ12(t.jumpSpeed, s);
        int nvy = -mulQ12(gs, s) - mulQ12(t.jumpSpeed, c);
        ground = Ground.RUN;
        leaveGround(nvx, nvy);
        jumped = true;
        events |= PlayerEvent.JUMPED;
    }

    /** Moves along the surface in substeps: wall push, then floor snap (which updates the angle). */
    private void groundMove() {
        int total = gs;
        int n = Math.max(1, (Math.abs(total) + STEP_MAX - 1) / STEP_MAX);
        int done = 0;
        for (int i = 1; i <= n; i++) {
            int part = (int) ((long) total * i / n) - done;
            done += part;
            cx += mulQ12(part, COS(angle));
            cy -= mulQ12(part, SIN[angle]);
            boolean stopped = groundWalls();
            if (!groundSnap()) {
                leaveGround(mulQ12(gs, COS(angle)), -mulQ12(gs, SIN[angle]));
                return;
            }
            if (stopped) return; // the wall took the rest of this frame's motion
        }
    }

    /** Wall push in the current mode. Returns true if a wall stopped the motion. */
    private boolean groundWalls() {
        int u = toU(mode, cx, cy), w = toW(mode, cx, cy);
        int hr = hr();
        int rayH = angle == mode * 64 ? Math.min(t.wallRayLow, hr) : hr;
        int row = (w + ((hr - rayH) << 8)) >> 8;
        int[] res = pushOut(u, row);
        boolean stopped = false;
        if (res[0] != u) {
            boolean into = (res[1] > 0 && gs > 0) || (res[1] < 0 && gs < 0);
            if (into && mode != 0) {
                // concave corner leading back toward the floor (wall -> floor, ceiling -> wall):
                // the "wall" is the next surface, so turn onto it instead of stopping
                int m2 = (mode + res[1]) & 3;
                if (m2 == 0 || mode == 2) {
                    mode = m2;
                    angle = m2 * 64;
                    return false;
                }
            }
            if (into) {
                gs = 0;
                stopped = true;
                events |= PlayerEvent.HIT_WALL;
                if (boostMode) { boostMode = false; boostCounter = 0; }
            }
            u = res[0];
            cx = toX(mode, u, w); cy = toY(mode, u, w);
        }
        return stopped;
    }

    private final int[] pushRes = new int[2];

    /**
     * Horizontal (local) push-out at local row {@code row}. Returns {newU, side}: side +1 if a wall
     * on the +u side pushed back, -1 for the -u side, 0 for none.
     */
    private int[] pushOut(int u, int row) {
        int pr = t.pushRadius << 8;
        int col0 = u >> 8;
        int side = 0;
        int maxCol = (u + pr - 1) >> 8;
        for (int c = col0 + 1; c <= maxCol; c++) {
            if (solidLocal(c, row, false)) {
                int nu = (c << 8) - pr;
                if (nu < u) { u = nu; side = 1; }
                break;
            }
        }
        col0 = u >> 8;
        int minCol = (u - pr) >> 8;
        for (int c = col0 - 1; c >= minCol; c--) {
            if (solidLocal(c, row, false)) {
                int nu = ((c + 1) << 8) + pr;
                if (nu > u) { u = nu; side = -1; }
                break;
            }
        }
        pushRes[0] = u; pushRes[1] = side;
        return pushRes;
    }

    /** Floor sensors A/B in the current mode: snap to the surface and measure the angle. */
    private boolean groundSnap() {
        int u = toU(mode, cx, cy), w = toW(mode, cx, cy);
        int foot = w + (hr() << 8);
        int wr = wr() << 8;
        int colA = (u - wr) >> 8, colB = (u + wr - 1) >> 8;
        int maxDown = Math.min((Math.abs(gs) >> 8) + 4, t.snapDownMax);
        int topMin = (foot >> 8) - t.topOnlyStep;
        int dA = probe(colA, foot, t.snapUp, maxDown, topMin);
        int dB = probe(colB, foot, t.snapUp, maxDown, topMin);
        int d = minHit(dA, dB);
        if (d == NO_HIT) return false;
        w += d; foot += d;
        int local = measureAngle(u, foot, topMin, (angle - mode * 64) & 255);
        if (local != NO_HIT) {
            int a = (local + mode * 64) & 255;
            int diff = (byte) (a - angle); // signed difference, -128..127
            // more than ~56 degrees in one substep is a probe artefact (a step or a gap): keep the old angle
            if (Math.abs(diff) <= t.maxAngleStep) angle = a;
        }
        cx = toX(mode, u, w); cy = toY(mode, u, w);
        mode = modeFor(angle);
        return true;
    }

    /** Local slope angle (relative to the mode) from two probes around the contact point; NO_HIT if unclear. */
    private int measureAngle(int u, int foot, int topMin, int expect) {
        int span = t.angleSpan, range = 4 * span;
        int c0 = u >> 8, c1 = c0 - span, c2 = c0 + span;
        int s0 = probe(c0, foot, range, range, topMin);
        int s1 = probe(c1, foot, range, range, topMin);
        int s2 = probe(c2, foot, range, range, topMin);
        if (s0 == NO_HIT || s1 == NO_HIT || s2 == NO_HIT) return NO_HIT;
        // a ledge or step under one probe bends the line sharply: not a slope, keep the old angle
        int a = atan2Hex(s1 - s2, (c2 - c1) << 8);
        if (Math.abs((s1 - s0) - (s0 - s2)) > (t.angleSmooth << 8)) {
            // unless it continues the current angle (a tight curve, not a step)
            if (expect == NO_HIT || Math.abs((byte) (a - expect)) > t.angleSmoothKeep) return NO_HIT;
        }
        return a;
    }

    private void leaveGround(int nvx, int nvy) {
        vx = nvx; vy = nvy;
        onGround = false;
        // keep the body where it is, but from now on "down" is +y
        angle = 0; mode = 0;
        skidding = false;
        if (ground != Ground.RUN) ground = Ground.RUN;
    }

    // ===================================================================== air

    private void airStep(int pressed) {
        boolean l = (buttons & Buttons.LEFT) != 0, r = (buttons & Buttons.RIGHT) != 0;
        if (l && r) { l = false; r = false; }

        if (hurt) {
            vy = Math.min(vy + t.hurtGravity, t.maxFallSpeed);
            airMove();
            return;
        }

        if (homingId >= 0) {
            homingStep();
            if (homingId >= 0 || (events & PlayerEvent.HOMING_HIT) != 0) {
                airMove();
                return;
            }
        }

        if (straightFrames > 0) {
            straightFrames--;
            airMove();
            if ((events & (PlayerEvent.HIT_WALL | PlayerEvent.HIT_CEILING)) != 0) straightFrames = 0;
            return;
        }

        if ((pressed & Buttons.JUMP) != 0 && !airActionUsed && !boosting) {
            airAction();
            if (homingId >= 0) { airMove(); return; }
        }

        if (jumped && (buttons & Buttons.JUMP) == 0 && vy < -t.jumpReleaseSpeed) vy = -t.jumpReleaseSpeed;

        if (boosting) {
            int dir = facingLeft ? -1 : 1;
            if (vx * dir < t.boostAirSpeed) vx = dir * t.boostAirSpeed;
            if (airBoostFloat > 0) { airBoostFloat--; vy = 0; }
            else vy = Math.min(vy + t.gravity, t.maxFallSpeed);
            airMove();
            return;
        }

        int acc = acceleration() * t.airAccelerationFactor, top = topSpeed();
        if (l) {
            if (vx > -top) { vx -= acc; if (vx < -top) vx = -top; }
            facingLeft = true;
        } else if (r) {
            if (vx < top) { vx += acc; if (vx > top) vx = top; }
            facingLeft = false;
        }
        if (!noDrag && vy < 0 && vy > -t.airDragMaxRise) vx -= vx / t.airDragDivisor;

        vy = Math.min(vy + (vy < 0 ? t.risingGravity : t.gravity), t.maxFallSpeed);
        airMove();
    }

    /** JUMP in the air: homing attack on a target, or a forward air dash. */
    private void airAction() {
        airActionUsed = true;
        jumped = false;
        if (targets != null) {
            int id = targets.find(cx >> 8, cy >> 8, facingLeft, t.homingRange, tmp);
            if (id >= 0) {
                homingId = id;
                homingTimer = 0;
                springPose = launchPose = false;
                if (!curled) setCurled(true);
                events |= PlayerEvent.HOMING_START;
                homingStep();
                return;
            }
        }
        vx = facingLeft ? -t.airDashSpeed : t.airDashSpeed;
        if (vy > 0) vy = 0;
        airDashTimer = t.airDashFrames;
        events |= PlayerEvent.AIR_DASH;
    }

    /** Steers toward the homing target, or ends the attack (hit, target gone, timeout). */
    private void homingStep() {
        if (homingTimer++ >= t.homingMaxFrames || !targets.position(homingId, tmp)) {
            homingId = -1;
            return;
        }
        long dx = ((long) tmp[0] << 8) - cx, dy = ((long) tmp[1] << 8) - cy;
        double dist = Math.sqrt((double) (dx * dx + dy * dy));
        if (dx != 0) facingLeft = dx < 0;
        if (dist <= (t.homingHitRadius << 8)) {
            homingHit();
            return;
        }
        double sp = t.homingSpeed;
        if (dist < sp + (t.homingHitRadius << 8)) sp = Math.max(256, dist - ((t.homingHitRadius - 2) << 8));
        vx = (int) Math.round(dx * sp / dist);
        vy = (int) Math.round(dy * sp / dist);
    }

    private void homingHit() {
        lastHomingHit = homingId;
        homingId = -1;
        events |= PlayerEvent.HOMING_HIT;
        vx = 0;
        vy = -t.homingBounceSpeed;
        airActionUsed = false;   // chain into the next target
        jumped = false;
    }

    /** Air movement in substeps: x then wall push, y then floor (falling) or ceiling (rising). */
    private void airMove() {
        int tx = vx, ty = vy;
        int n = Math.max(1, (Math.max(Math.abs(tx), Math.abs(ty)) + STEP_MAX - 1) / STEP_MAX);
        int footStart = cy + (hr() << 8);
        int topMin = (footStart + 255) >> 8;
        int doneX = 0, doneY = 0;
        boolean xBlocked = false, yBlocked = false;
        for (int i = 1; i <= n; i++) {
            int px = (int) ((long) tx * i / n) - doneX;
            int py = (int) ((long) ty * i / n) - doneY;
            doneX += px; doneY += py;
            if (!xBlocked) {
                cx += px;
                if (airWalls()) xBlocked = true;
            }
            if (!yBlocked) cy += py;
            if (vy >= 0) {
                if (tryLand(topMin)) return;
            } else if (tryCeiling()) {
                if (onGround) return;
                yBlocked = true;
            }
        }
    }

    private boolean airWalls() {
        int[] res = pushOut(cx, cy >> 8);
        if (res[0] == cx) return false;
        cx = res[0];
        boolean into = (res[1] > 0 && vx > 0) || (res[1] < 0 && vx < 0);
        if (into) {
            vx = 0;
            events |= PlayerEvent.HIT_WALL;
            homingId = -1;
        }
        return into;
    }

    private boolean tryLand(int topMin) {
        mode = 0;
        int foot = cy + (hr() << 8);
        int wr = wr() << 8;
        int colA = (cx - wr) >> 8, colB = (cx + wr - 1) >> 8;
        int maxUp = 16;
        int d = minHit(probe(colA, foot, maxUp, 0, topMin), probe(colB, foot, maxUp, 0, topMin));
        if (d == NO_HIT) return false;
        cy += d; foot += d;
        int a = measureAngle(cx, foot, topMin, NO_HIT);
        a = a == NO_HIT ? 0 : a & 255;
        int sa = a > 128 ? a - 256 : a;
        int abs = Math.abs(sa);
        int ngs;
        if (abs <= 16) ngs = vx;
        else if (abs <= 32) ngs = Math.abs(vx) > vy ? vx : -Integer.signum(SIN[a]) * (vy / 2);
        else ngs = Math.abs(vx) > vy ? vx : -Integer.signum(SIN[a]) * vy;
        angle = a;
        mode = modeFor(a);
        gs = clamp(ngs, t.speedCap);
        land();
        return true;
    }

    /** Ceiling sensors while rising: bonk, or attach to a steep ceiling (upper loop quarters). */
    private boolean tryCeiling() {
        int u = toU(2, cx, cy), w = toW(2, cx, cy);
        int head = w + (hr() << 8);
        int wr = wr() << 8;
        int colA = (u - wr) >> 8, colB = (u + wr - 1) >> 8;
        int savedMode = mode;
        mode = 2;
        int d = minHit(probe(colA, head, 16, 0, 0), probe(colB, head, 16, 0, 0));
        if (d == NO_HIT) { mode = savedMode; return false; }
        w += d; head += d;
        int la = measureAngle(u, head, 0, NO_HIT);
        int a = ((la == NO_HIT ? 0 : la) + 128) & 255;
        cx = toX(2, u, w); cy = toY(2, u, w);
        if (!hurt && homingId < 0 && ((a > 64 && a <= 96) || (a >= 160 && a < 192))) {
            angle = a;
            mode = modeFor(a);
            gs = clamp(-Integer.signum(SIN[a]) * vy, t.speedCap);
            // feet are on the ceiling now: keep the centre, the snap above put the head on it
            land();
            return true;
        }
        mode = savedMode;
        vy = 0;
        homingId = -1;
        events |= PlayerEvent.HIT_CEILING;
        return true;
    }

    private void land() {
        onGround = true;
        straightFrames = 0;
        jumped = springPose = launchPose = false;
        noDrag = false;
        airActionUsed = false;
        airBoostUsed = false; airBoostFloat = 0; airDashTimer = 0;
        homingId = -1;
        ground = Ground.RUN;
        if (hurt) { hurt = false; gs = 0; }
        if (curled) {
            if ((buttons & Buttons.DOWN) != 0 && Math.abs(gs) >= t.rollMinSpeed && !boosting) ground = Ground.ROLL;
            else setCurled(false);
        }
        if (gs != 0) facingLeft = gs < 0;
        events |= PlayerEvent.LANDED;
    }

    // ===================================================================== boosts

    private void ringBoost(int pressed) {
        boolean held = (buttons & Buttons.BOOST) != 0;
        if (!boosting) {
            if ((pressed & Buttons.BOOST) != 0 && boostEnergy >= t.boostStartMin && !hurt && homingId < 0
                    && ground != Ground.SPINDASH) {
                boosting = true;
                events |= PlayerEvent.BOOST_START;
                int dir = facingLeft ? -1 : 1;
                if (onGround) {
                    ground = Ground.RUN;
                    if (curled) setCurled(false);
                    if (gs * dir < t.boostKickSpeed) gs = dir * t.boostKickSpeed;
                } else if (!airBoostUsed) {
                    airBoostUsed = true;
                    airBoostFloat = t.boostAirFloatFrames;
                    vy = 0;
                    jumped = false;
                }
            }
        } else if (!held || boostEnergy <= 0 || hurt) {
            stopBoost();
        }
        if (boosting) boostEnergy = Math.max(0, boostEnergy - t.boostDrain);
    }

    private void stopBoost() {
        if (!boosting) return;
        boosting = false;
        airBoostFloat = 0;
        events |= PlayerEvent.BOOST_END;
    }

    /** Advance 2 boost mode: hold top speed long enough and top speed rises. */
    private void boostModeStep() {
        if (!onGround) return;
        int a = Math.abs(gs);
        if (boostMode) {
            if (a < t.boostModeEndSpeed || ground != Ground.RUN && ground != Ground.ROLL) {
                boostMode = false;
                boostCounter = 0;
            }
            return;
        }
        boolean forward = (gs > 0 && (buttons & Buttons.RIGHT) != 0) || (gs < 0 && (buttons & Buttons.LEFT) != 0);
        if (ground == Ground.RUN && !boosting && a >= t.topSpeed && forward) {
            boostCounter += acceleration();
            if (boostCounter >= t.boostModeThreshold[tier()]) {
                boostMode = true;
                events |= PlayerEvent.BOOST_MODE_START;
            }
        } else if (a < t.topSpeed) {
            boostCounter = 0;
        }
    }

    // ===================================================================== hooks

    /** Spring or enemy bounce, keeping the pose: curled stays curled (enemy), otherwise SPRING. Q8 speeds. */
    public void bounce(int vx, int vy) { bounce(vx, vy, !curled); }

    /**
     * Sets the velocity (Q8 per frame) from a spring or an enemy bounce, and re-arms the air actions.
     * With {@code vy == 0} while on the ground (a horizontal spring) it sets the ground speed instead
     * and locks left/right briefly. {@code springPose} uncurls and shows the SPRING animation.
     */
    public void bounce(int vx, int vy, boolean springPose) {
        if (dead) return;
        homingId = -1; airDashTimer = 0;
        events |= PlayerEvent.BOUNCED;
        if (onGround && vy == 0) {
            gs = clamp(vx, t.speedCap);
            if (vx != 0) facingLeft = vx < 0;
            controlLock = t.springLockFrames;
            if (ground != Ground.ROLL) ground = Ground.RUN;
            return;
        }
        if (springPose && curled) setCurled(false);
        if (onGround) leaveGround(0, 0);
        this.vx = clamp(vx, t.speedCap);
        this.vy = clamp(vy, t.speedCap);
        if (vx != 0) facingLeft = vx < 0;
        this.springPose = springPose;
        launchPose = false;
        noDrag = springPose && t.launchWithoutDrag;
        jumped = false;
        airActionUsed = false;
        airBoostUsed = false;
    }

    /**
     * Dash panel or boost ring (Q8 speeds). On the ground with {@code vy == 0}: sets the ground speed
     * (rolling stays rolling). Otherwise launches into the air in the DASH pose.
     */
    /**
     * A launch in a straight line: no gravity and no air control for up to {@code frames} updates,
     * until the player lands, hits a wall or a ceiling, or is launched again (the original's boost
     * rings with the no-gravity, no-control flags, Player AIR_NO_GRAVITY | AIR_NO_CONTROL_*).
     */
    public void launchStraight(int vx, int vy, int frames) {
        if (dead) return;
        launch(vx, vy);
        if (!onGround) straightFrames = frames;
    }

    /** Updates of straight-line flight left (0: none). */
    public int straightFrames() { return straightFrames; }

    public void launch(int vx, int vy) {
        if (dead) return;
        straightFrames = 0;
        homingId = -1; airDashTimer = 0;
        events |= PlayerEvent.LAUNCHED;
        if (onGround && vy == 0) {
            gs = clamp(vx, t.speedCap);
            if (vx != 0) facingLeft = vx < 0;
            if (ground != Ground.ROLL) ground = Ground.RUN;
            return;
        }
        if (curled) setCurled(false);
        if (onGround) leaveGround(0, 0);
        this.vx = clamp(vx, t.speedCap);
        this.vy = clamp(vy, t.speedCap);
        if (vx != 0) facingLeft = vx < 0;
        launchPose = true;
        springPose = false;
        noDrag = t.launchWithoutDrag;
        jumped = false;
        airActionUsed = false;
        airBoostUsed = false;
    }

    /**
     * Knockback from a hazard on the left ({@code fromLeft}) or right. Returns false (and does
     * nothing) while invulnerable, already hurt, or dead. The game handles rings and death.
     */
    public boolean hurt(boolean fromLeft) {
        if (dead || hurt || invulnerable > 0) return false;
        stopBoost();
        boostMode = false; boostCounter = 0;
        homingId = -1; airDashTimer = 0; spinCharge = 0;
        if (curled) setCurled(false);
        if (onGround) leaveGround(0, 0);
        ground = Ground.RUN;
        vx = fromLeft ? t.hurtSpeedX : -t.hurtSpeedX;
        vy = -t.hurtSpeedY;
        facingLeft = fromLeft;
        hurt = true;
        jumped = springPose = launchPose = noDrag = false;
        invulnerable = t.invulnerableFrames;
        events |= PlayerEvent.HURT;
        return true;
    }

    /** Dies: hops up and falls through everything. Final until {@link #spawn}. */
    public void kill() {
        if (dead) return;
        stopBoost();
        if (onGround) leaveGround(0, 0);
        dead = true; hurt = false;
        boostMode = false; homingId = -1;
        vx = 0; vy = -t.deathSpeedY;
        events |= PlayerEvent.DIED;
    }

    /** Shifts the body by (dx, dy) Q8 without collision checks (carried by a moving platform). */
    public void moveBy(int dx, int dy) {
        cx += dx;
        cy += dy;
    }

    /**
     * Scripted motion (rails, corkscrews, lifts, swings): puts the feet at (feetX, feetY) Q8 in the
     * air with velocity (vx, vy) Q8, curled or not, without collision checks. Rings, energy, layer,
     * invulnerability and the boost are kept; homing, the air dash and the air boost float end and
     * the air actions are re-armed. The next {@link #update} carries on from there as a normal
     * airborne player (the runner skips update while it drives the player).
     */
    public void setAirborne(int feetX, int feetY, int vx, int vy, boolean curled) {
        if (dead) return;
        if (onGround) leaveGround(0, 0);
        if (curled != this.curled) setCurled(curled);
        ground = Ground.RUN;
        cx = feetX;
        cy = feetY - (hr() << 8);
        this.vx = clamp(vx, t.speedCap);
        this.vy = clamp(vy, t.speedCap);
        if (vx != 0) facingLeft = vx < 0;
        homingId = -1; airDashTimer = 0; airBoostFloat = 0;
        jumped = springPose = launchPose = false;
        noDrag = false; hurt = false;
        airActionUsed = false;
        airBoostUsed = false;
    }

    /** Turns the player to face left or right. */
    public void setFacingLeft(boolean left) { facingLeft = left; }

    /** Collision layer 0 or 1 (LAYER_SWITCH objects call this). */
    public void setLayer(int layer) { this.layer = layer & 1; }
    public int layer() { return layer; }
    public int getLayer() { return layer; }

    public void setHomingTargets(HomingTargets targets) { this.targets = targets; }

    /** Ring count, for Advance 2's acceleration and boost-mode tiers. */
    public void setRings(int rings) { this.rings = rings; }

    public void addBoostEnergy(int amount) { boostEnergy = Math.max(0, Math.min(t.boostEnergyMax, boostEnergy + amount)); }
    public void setBoostEnergy(int energy) { boostEnergy = Math.max(0, Math.min(t.boostEnergyMax, energy)); }
    public int boostEnergy() { return boostEnergy; }
    public int boostEnergyMax() { return t.boostEnergyMax; }

    // ===================================================================== getters

    /** Feet x/y in pixels (see class doc). */
    public int x() { return feetXSub() >> 8; }
    public int y() { return feetYSub() >> 8; }
    public int xSub() { return feetXSub(); }
    public int ySub() { return feetYSub(); }
    public int centerX() { return cx >> 8; }
    public int centerY() { return cy >> 8; }
    public int centerXSub() { return cx; }
    public int centerYSub() { return cy; }

    private int feetXSub() { return cx + mulQ12(hr() << 8, onGround ? SIN[angle] : 0); }
    private int feetYSub() { return cy + mulQ12(hr() << 8, onGround ? COS(angle) : 4096); }

    /** World velocity, Q8 per frame (on the ground: ground speed along the surface). */
    public int velX() { return onGround ? mulQ12(gs, COS(angle)) : vx; }
    public int velY() { return onGround ? -mulQ12(gs, SIN[angle]) : vy; }
    /** Signed speed along the ground, Q8 (0 in the air). */
    public int groundSpeed() { return onGround ? gs : 0; }
    /** 0..255, 0 = flat (always 0 in the air). */
    public int angle() { return onGround ? angle : 0; }
    public boolean facingLeft() { return facingLeft; }
    public boolean isOnGround() { return onGround; }
    public boolean isCurled() { return curled; }
    /** Advance 2 boost mode (raised top speed): draw the afterimage/flame effect. */
    public boolean isBoostMode() { return boostMode; }
    /** Unleashed ring-energy boost active. */
    public boolean isBoosting() { return boosting; }
    /** In the air from a spring, dash panel or boost ring with air drag off (Tuning.launchWithoutDrag). */
    public boolean isDragFree() { return noDrag && !onGround; }
    public boolean isInvulnerable() { return invulnerable > 0; }
    public int invulnerableFrames() { return invulnerable; }
    public boolean isDead() { return dead; }
    /** Spin dash charge (Q8, level = charge >> 8). */
    public int spinDashCharge() { return spinCharge; }

    /** Rolling, jumping, spin dashing, homing or boosting (and boost mode if tuned): breaks enemies and boxes. */
    public boolean isAttacking() {
        if (dead || hurt) return false;
        return curled || homingId >= 0 || boosting || (boostMode && t.boostModeAttacks);
    }

    public State state() {
        if (dead) return State.DEAD;
        if (hurt) return State.HURT;
        if (homingId >= 0) return State.HOMING;
        if (boosting) return State.BOOST;
        if (!onGround) return State.AIR;
        switch (ground) {
            case ROLL: return State.ROLL;
            case SPINDASH: return State.SPINDASH;
            case CROUCH: return State.CROUCH;
            case LOOKUP: return State.LOOKUP;
            default: return State.RUN;
        }
    }

    public AnimHint animHint() {
        if (dead) return AnimHint.DEAD;
        if (hurt) return AnimHint.HURT;
        if (homingId >= 0 || airDashTimer > 0) return AnimHint.HOMING;
        if (boosting) return AnimHint.BOOST;
        if (!onGround) {
            if (curled) return AnimHint.JUMP;
            if (launchPose) return AnimHint.DASH;
            if (springPose && vy < 0) return AnimHint.SPRING;
            return AnimHint.FALL;
        }
        switch (ground) {
            case ROLL: return AnimHint.ROLL;
            case SPINDASH: return AnimHint.SPINDASH;
            case CROUCH: return AnimHint.CROUCH;
            case LOOKUP: return AnimHint.LOOKUP;
            default: break;
        }
        if (skidding) return AnimHint.SKID;
        int a = Math.abs(gs);
        if (a == 0) return AnimHint.IDLE;
        if (boostMode || a >= t.animDashSpeed) return AnimHint.DASH;
        if (a >= t.animRunSpeed) return AnimHint.RUN;
        return AnimHint.WALK;
    }

    /** {@link PlayerEvent} bits from the last update (plus hook calls since). */
    public int events() { return events; }
    public boolean hasEvent(int ev) { return (events & ev) != 0; }
    /** The id of the target hit by the homing attack (meaningful when HOMING_HIT is set). */
    public int lastHomingTarget() { return lastHomingHit; }
    /** The current homing target id, or -1. */
    public int homingTarget() { return homingId; }

    /** Hitbox in pixels: left, top, width, height (rotated with wall modes). */
    public void getHitbox(int[] out) {
        int hw = t.hitboxHalfWidth, hh = hr();
        if (onGround && (mode == 1 || mode == 3)) { int s = hw; hw = hh; hh = s; }
        out[0] = (cx >> 8) - hw; out[1] = (cy >> 8) - hh; out[2] = hw * 2; out[3] = hh * 2;
    }
    public int hitLeft() { int[] o = new int[4]; getHitbox(o); return o[0]; }
    public int hitTop() { int[] o = new int[4]; getHitbox(o); return o[1]; }
    public int hitWidth() { int[] o = new int[4]; getHitbox(o); return o[2]; }
    public int hitHeight() { int[] o = new int[4]; getHitbox(o); return o[3]; }

    // ===================================================================== helpers

    private int hr() { return curled ? t.rollHeightRadius : t.standHeightRadius; }
    private int wr() { return curled ? t.rollWidthRadius : t.standWidthRadius; }

    private int acceleration() { return t.ringAcceleration[tier()]; }
    private int topSpeed() { return boostMode ? t.boostModeTopSpeed : t.topSpeed; }

    private int tier() {
        int k = 0;
        int n = Math.min(t.ringTierStart.length, Math.min(t.ringAcceleration.length, t.boostModeThreshold.length));
        for (int i = 0; i < n; i++) if (rings >= t.ringTierStart[i]) k = i;
        return k;
    }

    /** Changes the ball state keeping the feet where they are. */
    private void setCurled(boolean c) {
        if (curled == c) return;
        int diff = (t.standHeightRadius - t.rollHeightRadius) << 8;
        if (!c) diff = -diff;
        int m = onGround ? mode : 0;
        // move the centre toward the feet (down in the current mode) when curling
        switch (m) {
            case 0: cy += diff; break;
            case 1: cx += diff; break;
            case 2: cy -= diff; break;
            default: cx -= diff; break;
        }
        curled = c;
    }

    private static int modeFor(int a) {
        a &= 255;
        if (a <= 32 || a >= 224) return 0;
        if (a < 96) return 1;
        if (a <= 160) return 2;
        return 3;
    }

    private static int COS(int a) { return SIN[(a + 64) & 255]; }

    static int sinQ12(int a) { return SIN[a & 255]; }
    static int cosQ12(int a) { return SIN[(a + 64) & 255]; }

    private static int mulQ12(int a, int b) {
        long p = (long) a * b;
        return (int) (p >= 0 ? (p + 2048) >> 12 : -((-p + 2048) >> 12));
    }

    private static int clamp(int v, int cap) { return v > cap ? cap : (v < -cap ? -cap : v); }

    private static int minHit(int a, int b) {
        if (a == NO_HIT) return b;
        if (b == NO_HIT) return a;
        return Math.min(a, b);
    }

    static int atan2Hex(int y, int x) {
        return ((int) Math.round(StrictMath.atan2(y, x) * 128.0 / Math.PI)) & 255;
    }

    // ---- rotated ("local") frame: mode m turns the map so the current surface is a floor ----
    // continuous point: floor (x, y); right wall u=-y, w=x; ceiling u=-x, w=-y; left wall u=y, w=-x

    private static int toU(int m, int x, int y) {
        switch (m) { case 0: return x; case 1: return -y; case 2: return -x; default: return y; }
    }
    private static int toW(int m, int x, int y) {
        switch (m) { case 0: return y; case 1: return x; case 2: return -y; default: return -x; }
    }
    private static int toX(int m, int u, int w) {
        switch (m) { case 0: return u; case 1: return w; case 2: return -u; default: return -w; }
    }
    private static int toY(int m, int u, int w) {
        switch (m) { case 0: return w; case 1: return -u; case 2: return -w; default: return u; }
    }

    /** Map value at local pixel (col, row) in the current mode. */
    private int localPixel(int col, int row) {
        int wx, wy;
        switch (mode) {
            case 0: wx = col; wy = row; break;
            case 1: wx = row; wy = -col - 1; break;
            case 2: wx = -col - 1; wy = -row - 1; break;
            default: wx = -row - 1; wy = col; break;
        }
        return map.solid(wx, wy, layer);
    }

    private boolean solidLocal(int col, int row, boolean topOnly) {
        int v = localPixel(col, row);
        return v == CollisionMap.SOLID || (topOnly && mode == 0 && v == CollisionMap.TOP_ONLY);
    }

    /**
     * Floor-style height probe at local column {@code col} from foot position {@code foot} (Q8):
     * the signed distance (Q8) to the top of the surface (negative = inside it), or NO_HIT. Scans
     * up at most maxUp rows (deeper = a wall: no hit) and down at most maxDown rows. A TOP_ONLY
     * surface counts only in floor mode and only if its top row is at or below {@code topOnlyMinRow}.
     */
    private int probe(int col, int foot, int maxUp, int maxDown, int topOnlyMinRow) {
        int d = probe(col, foot, maxUp, maxDown, true);
        if (d != NO_HIT && mode == 0) {
            int s = (foot + d) >> 8;
            if (localPixel(col, s) == CollisionMap.TOP_ONLY && s < topOnlyMinRow) {
                d = probe(col, foot, maxUp, maxDown, false);
            }
        }
        return d;
    }

    private int probe(int col, int foot, int maxUp, int maxDown, boolean topOnly) {
        int row = foot >> 8;
        if (solidLocal(col, row, topOnly)) {
            int r = row;
            for (int k = 0; k < maxUp && solidLocal(col, r - 1, topOnly); k++) r--;
            if (solidLocal(col, r - 1, topOnly)) return NO_HIT;
            return (r << 8) - foot;
        }
        for (int k = 1; k <= maxDown; k++) {
            if (solidLocal(col, row + k, topOnly)) return ((row + k) << 8) - foot;
        }
        return NO_HIT;
    }
}
