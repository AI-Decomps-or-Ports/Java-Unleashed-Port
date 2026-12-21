package unleashed.android.touch;

import unleashed.android.input.MidpKeys;

/**
 * The on-screen controls. The D-pad sends the MIDP direction codes (up = jump, down = crouch,
 * diagonals press two directions); the others send one key each:
 * <ul>
 *   <li>JUMP: 2 (jump in play).</li>
 *   <li>BOOST: 5 (boost, homing attack, werehog attack; also confirm in menus).</li>
 *   <li>JUMP_LEFT / JUMP_RIGHT: 1 and 3 (jump up and left / right), shown only while the Werehog is
 *       played (unleashed.port.TouchHints): his texts name them.</li>
 *   <li>PAUSE: right soft key (pause in play, back in menus). Holding it opens the layout editor.</li>
 *   <li>SELECT ("OK"): left soft key, which some screens need and 5 doesn't do (stage results
 *       "Next", reward screens, skipping cutscenes and level tasks).</li>
 * </ul>
 * The round buttons are labelled with the keypad numbers the game's own texts use ("Press 5 to
 * attack", "press 1 or 3 to make Werehog jump left or right").
 */
public enum TouchControl {
    DPAD("dpad", 0, Shape.CROSS, 1f, 0.20f, 0.70f),
    JUMP("jump", MidpKeys.KEY_NUM2, Shape.ROUND, 1f, 0.10f, 0.45f),
    BOOST("boost", MidpKeys.KEY_NUM5, Shape.ROUND, 1f, 0.10f, 0.45f),
    JUMP_LEFT("jump1", MidpKeys.KEY_NUM1, Shape.ROUND, 1f, 0.08f, 0.40f, true),
    JUMP_RIGHT("jump3", MidpKeys.KEY_NUM3, Shape.ROUND, 1f, 0.08f, 0.40f, true),
    PAUSE("pause", MidpKeys.SOFT_RIGHT, Shape.PILL, 1.5f, 0.06f, 0.25f),
    SELECT("select", MidpKeys.SOFT_LEFT, Shape.PILL, 1.5f, 0.06f, 0.25f);

    public enum Shape { CROSS, ROUND, PILL }

    /** Name in the saved layout. */
    public final String id;
    /** The MIDP key it sends (0 for the D-pad, which sends directions). */
    public final int midpCode;
    public final Shape shape;
    /** Width / height. */
    public final float aspect;
    /** Smallest and largest height, in units of the screen's short side. */
    public final float minSize;
    public final float maxSize;
    /** Shown in play only while the Werehog is played (always shown in the layout editor). */
    public final boolean werehogOnly;

    TouchControl(String id, int midpCode, Shape shape, float aspect, float minSize, float maxSize) {
        this(id, midpCode, shape, aspect, minSize, maxSize, false);
    }

    TouchControl(String id, int midpCode, Shape shape, float aspect, float minSize, float maxSize, boolean werehogOnly) {
        this.id = id;
        this.midpCode = midpCode;
        this.shape = shape;
        this.aspect = aspect;
        this.minSize = minSize;
        this.maxSize = maxSize;
        this.werehogOnly = werehogOnly;
    }

    /** The text drawn on it (null: an icon or the D-pad). */
    public String label() {
        switch (this) {
            case JUMP: return "2";
            case BOOST: return "5";
            case JUMP_LEFT: return "1";
            case JUMP_RIGHT: return "3";
            case SELECT: return "OK";
            default: return null;
        }
    }

    static TouchControl byId(String id) {
        for (TouchControl c : values()) {
            if (c.id.equals(id)) {
                return c;
            }
        }
        return null;
    }
}
