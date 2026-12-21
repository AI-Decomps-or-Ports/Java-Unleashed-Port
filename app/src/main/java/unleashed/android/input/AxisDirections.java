package unleashed.android.input;

import android.view.KeyEvent;

/**
 * Turns analog stick / hat positions into d-pad directions (plain Java, unit-tested). A direction is
 * on when its axis is past the dead zone; diagonals are both of their directions.
 */
public final class AxisDirections {
    private AxisDirections() {}

    public static final int UP = 1;
    public static final int DOWN = 2;
    public static final int LEFT = 4;
    public static final int RIGHT = 8;

    /** Stick dead zone used when the device reports a smaller "flat" range. */
    public static final float STICK_DEAD_ZONE = 0.45f;
    /** Hats report -1, 0 or 1, but some report fractions; anything past this counts. */
    public static final float HAT_DEAD_ZONE = 0.5f;
    /** Analog triggers count as pressed past this. */
    public static final float TRIGGER_THRESHOLD = 0.5f;

    /** The directions (bits above) for axis values {@code x}, {@code y} (-1..1, y down positive). */
    public static int fromAxes(float x, float y, float deadZone) {
        int dirs = 0;
        if (x <= -deadZone) {
            dirs |= LEFT;
        } else if (x >= deadZone) {
            dirs |= RIGHT;
        }
        if (y <= -deadZone) {
            dirs |= UP;
        } else if (y >= deadZone) {
            dirs |= DOWN;
        }
        return dirs;
    }

    /** The KeyEvent d-pad code for one direction bit. */
    public static int keyCode(int dirBit) {
        switch (dirBit) {
            case UP: return KeyEvent.KEYCODE_DPAD_UP;
            case DOWN: return KeyEvent.KEYCODE_DPAD_DOWN;
            case LEFT: return KeyEvent.KEYCODE_DPAD_LEFT;
            case RIGHT: return KeyEvent.KEYCODE_DPAD_RIGHT;
            default: throw new IllegalArgumentException("direction " + dirBit);
        }
    }

    /** The four direction bits, in a fixed order. */
    public static final int[] ALL = {UP, DOWN, LEFT, RIGHT};
}
