package unleashed.advance.physics;

/**
 * Supplied by the game so the homing attack can find something to hit. Positions are in pixels.
 * Ids are the game's own (an index into its object list, for example).
 */
public interface HomingTargets {
    /**
     * Picks the target for a homing attack started at (x, y), the player's centre: normally the
     * nearest live enemy or box within {@code range} pixels in a forward cone (see {@link #inCone}).
     * Writes the target's centre into out[0], out[1] and returns its id (0 or more), or returns -1.
     */
    int find(int x, int y, boolean facingLeft, int range, int[] out);

    /** The current centre of target {@code id} into out[0], out[1]; false if it's gone. */
    boolean position(int id, int[] out);

    /**
     * The standard cone test, for implementations of {@link #find}: the target must be in front,
     * no more than 45 degrees above the horizontal (anything below is fine), and within range.
     */
    static boolean inCone(int x, int y, boolean facingLeft, int range, int tx, int ty) {
        int fwd = facingLeft ? x - tx : tx - x;
        int dy = ty - y;
        if (fwd <= 0) return false;
        if (dy < -fwd) return false;
        return (long) fwd * fwd + (long) dy * dy <= (long) range * range;
    }
}
