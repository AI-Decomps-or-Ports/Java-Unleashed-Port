package unleashed.android.touch;

import unleashed.android.input.MidpKeys;

/**
 * Which directions a finger on the D-pad presses (plain Java, unit-tested): 8 ways around the
 * centre, nothing inside a small dead zone. Straight left / right get wider sectors than the
 * diagonals, so a thumb running sideways doesn't jump (up) or crouch (down) by drifting a little;
 * straight up / down get a bit more than an even split too.
 */
public final class DpadDirections {
    private DpadDirections() {}

    public static final int UP = 1;
    public static final int DOWN = 2;
    public static final int LEFT = 4;
    public static final int RIGHT = 8;

    /** Inside this fraction of the radius nothing is pressed. */
    public static final float DEAD_ZONE = 0.22f;
    /** Up to this angle from the horizontal axis only left / right is pressed. */
    public static final double HORIZONTAL_HALF_ANGLE = 30;
    /** Up to this angle from the vertical axis only up / down is pressed. */
    public static final double VERTICAL_HALF_ANGLE = 25;

    /**
     * @param dx finger x minus the D-pad's centre x (screen pixels, right is positive)
     * @param dy finger y minus the centre y (down is positive, as on screen)
     * @param radius the D-pad's radius (half its drawn width)
     * @return a mask of {@link #UP}, {@link #DOWN}, {@link #LEFT}, {@link #RIGHT}
     */
    public static int of(float dx, float dy, float radius) {
        double dist = Math.hypot(dx, dy);
        if (radius <= 0 || dist < DEAD_ZONE * radius) {
            return 0;
        }
        // Angle from the horizontal axis, 0..90, in the finger's quadrant.
        double a = Math.toDegrees(Math.atan2(Math.abs(dy), Math.abs(dx)));
        int horizontal = dx < 0 ? LEFT : RIGHT;
        int vertical = dy < 0 ? UP : DOWN;
        if (a <= HORIZONTAL_HALF_ANGLE) {
            return horizontal;
        }
        if (a >= 90 - VERTICAL_HALF_ANGLE) {
            return vertical;
        }
        return horizontal | vertical;
    }

    /** The MIDP code of one direction bit. */
    public static int midpCode(int bit) {
        switch (bit) {
            case UP: return MidpKeys.UP;
            case DOWN: return MidpKeys.DOWN;
            case LEFT: return MidpKeys.LEFT;
            case RIGHT: return MidpKeys.RIGHT;
            default: throw new IllegalArgumentException("not a direction bit: " + bit);
        }
    }
}
