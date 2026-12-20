package unleashed.advance.physics;

/**
 * Bits in {@link Player#events()}: what happened during the last {@link Player#update} (or hook
 * call since it), for sounds and effects. Cleared at the start of every update.
 */
public final class PlayerEvent {
    public static final int JUMPED = 1;
    public static final int LANDED = 1 << 1;
    public static final int ROLL_START = 1 << 2;
    public static final int SKID_START = 1 << 3;
    /** Each JUMP press while charging (including the first). */
    public static final int SPINDASH_CHARGE = 1 << 4;
    public static final int SPINDASH_RELEASE = 1 << 5;
    /** Ring-energy boost started / ended. */
    public static final int BOOST_START = 1 << 6;
    public static final int BOOST_END = 1 << 7;
    /** Advance 2 boost mode reached (top speed raised). */
    public static final int BOOST_MODE_START = 1 << 8;
    public static final int HOMING_START = 1 << 9;
    /** The homing attack reached its target; {@link Player#lastHomingTarget()} says which. */
    public static final int HOMING_HIT = 1 << 10;
    public static final int AIR_DASH = 1 << 11;
    public static final int HURT = 1 << 12;
    public static final int DIED = 1 << 13;
    /** {@link Player#bounce} was applied. */
    public static final int BOUNCED = 1 << 14;
    /** {@link Player#launch} was applied. */
    public static final int LAUNCHED = 1 << 15;
    /** Ran or flew into a wall (speed into it was zeroed). */
    public static final int HIT_WALL = 1 << 16;
    /** Too slow on a wall or ceiling: dropped off. */
    public static final int SLIPPED = 1 << 17;
    /** Bumped the head on a ceiling. */
    public static final int HIT_CEILING = 1 << 18;

    private PlayerEvent() {}
}
