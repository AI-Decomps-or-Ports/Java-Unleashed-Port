package unleashed.advance.game;

import javax.microedition.lcdui.Graphics;
import unleashed.advance.physics.Player;
import unleashed.advance.stage.OriginalSprite;

/**
 * Sonic drawn with the original game's own frames (sprite pack "/7" entry 0). Animation numbers
 * are the decomp's (Player.java ANIM_*); the original has no look-up, roll or skid frames of its
 * own beyond these, so the nearest ones stand in (docs/ADVANCE.md, "Optional sprite pack").
 *
 * <p>Slopes and loops: the original has each running animation pre-drawn in 8 rotations (walk
 * 17-24, run 26-33, dash 35-42), 40 degrees apart (the original's slopeStep 1..8; 0 and 9 are
 * upright), mirrored for facing left. They are picked from the surface angle the same way, so
 * Sonic turns with the ground without any rotation of our own.
 */
final class OriginalSonicSkin implements SonicSkin {
    static final int IDLE = 0, LOOK = 1, WALK = 2, RUN = 3, DASH = 4, ARMS_OUT = 5, SPIN = 6, SPIN_DASH = 7,
            BALL_FALL = 9, TILTED_IDLE_A = 10, TILTED_IDLE_B = 11, BRAKE = 12, BRAKE_FAST = 13, CROUCH_START = 14,
            CROUCH = 15, WALK_SLOPED = 17, RUN_SLOPED = 26, DASH_SLOPED = 35, SPRING_UP = 54, BOOST = 68,
            GRIND = 69, HURT = 79, DEATH = 80, SWING = 81, LIFT = 160;

    private final OriginalSprite sprite;
    private final int animCount;
    private int anim = -1, aframe, timer3; // timer in thirds of a ms
    private boolean holdLast;

    OriginalSonicSkin(OriginalSprite sprite) {
        this.sprite = sprite;
        this.animCount = sprite.animCount();
    }

    /** The slope variant index 1..8 for a surface angle (0..255), or 0 for upright. */
    static int slopeStep(int angle, boolean facingLeft) {
        int deg = (angle & 255) * 360 / 256;
        int k = (deg + 20) / 40; // 0..9
        if (k >= 9) k = 0;
        if (facingLeft && k != 0) k = 9 - k;
        return k;
    }

    /** The original animation for a pose (and whether it plays once). */
    int animFor(Pose p) {
        if (p.scriptAnim >= 0) return p.scriptAnim;
        int k = p.onGround ? slopeStep(p.angle, p.facingLeft) : 0;
        switch (p.hint) {
            case IDLE: return k == 0 ? IDLE : TILTED_IDLE_A;
            case WALK: return k == 0 ? WALK : WALK_SLOPED + k - 1;
            case RUN: return k == 0 ? RUN : RUN_SLOPED + k - 1;
            case DASH:
                if (!p.onGround && p.launchAnim >= 0) return p.launchAnim;
                return k == 0 ? DASH : DASH_SLOPED + k - 1;
            case BOOST: return k == 0 ? BOOST : DASH_SLOPED + k - 1;
            case ROLL: case JUMP: case HOMING: return SPIN;
            case SPINDASH: return SPIN_DASH;
            case SPRING: return p.launchAnim >= 0 ? p.launchAnim : SPRING_UP;
            case FALL: return p.launchAnim >= 0 ? p.launchAnim : RUN;
            case SKID: return Math.abs(p.speed) >= Tuning6 ? BRAKE_FAST : BRAKE;
            case CROUCH: return p.hintFrames < 4 ? CROUCH_START : CROUCH;
            case LOOKUP: return LOOK;
            case HURT: return HURT;
            case DEAD: return DEATH;
            default: return IDLE;
        }
    }

    private static final int Tuning6 = 6 * 256;

    @Override
    public void step(Pose p) {
        int a = animFor(p);
        if (a < 0 || a >= animCount) a = IDLE;
        if (a != anim) {
            boolean sameFamily = family(a) == family(anim);
            anim = a;
            holdLast = a == DEATH || a == CROUCH_START || (a >= 52 && a <= 67) || a == HURT;
            if (!sameFamily) {
                aframe = 0;
                timer3 = 0;
            }
            int n = sprite.aframeCount(anim);
            if (aframe >= n) aframe = 0;
        }
        if (p.scriptAnim >= 0) {
            aframe = Math.max(0, Math.min(sprite.aframeCount(anim) - 1, p.scriptFrame));
            return;
        }
        int n = sprite.aframeCount(anim);
        if (n <= 1) return;
        // 1000/60 ms per update; running animations speed up with the speed (Advance style)
        int rate = 3 * 1000 / 60;
        int s = Math.abs(p.speed);
        if (p.hint == Player.AnimHint.WALK) rate = rate * Math.max(128, Math.min(512, s * 256 / (3 * 256))) / 256;
        else if (p.hint == Player.AnimHint.ROLL || p.hint == Player.AnimHint.JUMP) rate = rate * Math.max(256, Math.min(768, s * 256 / (4 * 256))) / 256;
        timer3 += rate;
        int dur = Math.max(1, sprite.aframeTimeMs(anim, aframe)) * 3;
        while (timer3 >= dur) {
            timer3 -= dur;
            if (aframe + 1 >= n) {
                if (!holdLast) aframe = 0;
            } else {
                aframe++;
            }
            dur = Math.max(1, sprite.aframeTimeMs(anim, aframe)) * 3;
        }
    }

    /** Animations that share frame timing (a slope variant keeps the run cycle going). */
    private static int family(int a) {
        if (a == WALK || (a >= WALK_SLOPED && a < WALK_SLOPED + 8)) return WALK;
        if (a == RUN || (a >= RUN_SLOPED && a < RUN_SLOPED + 8)) return RUN;
        if (a == DASH || a == BOOST || (a >= DASH_SLOPED && a < DASH_SLOPED + 8)) return DASH;
        return a;
    }

    @Override
    public void draw(Graphics g, Pose p, int x, int y) {
        if (p.hidden || anim < 0) return;
        sprite.paintAFrame(g, anim, Math.min(aframe, sprite.aframeCount(anim) - 1), x, y, p.facingLeft ? 1 : 0);
    }

    @Override
    public String credits() {
        return null;
    }

    /** The animation frame shown now (the ghost records it). */
    int aframe() {
        return anim < 0 ? 0 : Math.min(aframe, sprite.aframeCount(anim) - 1);
    }

    OriginalSprite sprite() {
        return sprite;
    }

    /** The animation shown now (for tests and the debug overlay). */
    int anim() {
        return anim;
    }
}
