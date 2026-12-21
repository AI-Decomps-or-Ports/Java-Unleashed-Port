package unleashed.advance.physics;

/** The buttons the Advance engine reads each frame, as bits. The app maps keys, pads and touch to these. */
public final class Buttons {
    public static final int LEFT = 1, RIGHT = 2, UP = 4, DOWN = 8;
    /** Jump (also homing attack in the air). */
    public static final int JUMP = 16;
    /** Unleashed boost (uses ring energy). */
    public static final int BOOST = 32;
    /** Quick step / spare action button. */
    public static final int ACTION = 64;
    private Buttons() {}
}
