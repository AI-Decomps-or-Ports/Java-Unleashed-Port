package unleashed.android.input;

/**
 * The MIDP key codes the game understands (what {@code Port.keyPressed} takes).
 *
 * <p>From the game's {@code Game.mapKeyCodeToMask}: the keypad codes are {@code Canvas.KEY_NUM0..9},
 * {@code KEY_STAR} and {@code KEY_POUND}; the negative codes are the usual phone codes for the d-pad
 * and soft keys. What each does, from {@code Game} and {@code Player}:
 * <ul>
 *   <li>2 / up: jump (in play), cursor up (menus). 1 / 3: jump up-left / up-right.</li>
 *   <li>8 / down: crouch (spin dash); 7 / 9: crouch facing left / right.</li>
 *   <li>4 / 6, left / right: run.</li>
 *   <li>5 / fire: boost, homing attack, werehog attacks and grab; confirm in menus.</li>
 *   <li>Left soft key: select / confirm in menus, skip some scenes.</li>
 *   <li>Right soft key: pause in play, back in menus.</li>
 *   <li>* and #: only the debug codes.</li>
 * </ul>
 */
public final class MidpKeys {
    private MidpKeys() {}

    public static final int KEY_NUM0 = 48;
    public static final int KEY_NUM1 = 49;
    public static final int KEY_NUM2 = 50;
    public static final int KEY_NUM3 = 51;
    public static final int KEY_NUM4 = 52;
    public static final int KEY_NUM5 = 53;
    public static final int KEY_NUM6 = 54;
    public static final int KEY_NUM7 = 55;
    public static final int KEY_NUM8 = 56;
    public static final int KEY_NUM9 = 57;
    public static final int KEY_STAR = 42;
    public static final int KEY_POUND = 35;

    public static final int UP = -1;
    public static final int DOWN = -2;
    public static final int LEFT = -3;
    public static final int RIGHT = -4;
    public static final int FIRE = -5;
    /** Left soft key: select / confirm. */
    public static final int SOFT_LEFT = -6;
    /** Right soft key: pause in play, back in menus. */
    public static final int SOFT_RIGHT = -7;

    /** True if the game knows {@code code}. */
    public static boolean isValid(int code) {
        return (code >= KEY_NUM0 && code <= KEY_NUM9) || code == KEY_STAR || code == KEY_POUND
                || (code <= UP && code >= SOFT_RIGHT);
    }

    /** A short name for a controls screen ("5", "Left soft", ...). */
    public static String name(int code) {
        if (code >= KEY_NUM0 && code <= KEY_NUM9) {
            return String.valueOf(code - KEY_NUM0);
        }
        switch (code) {
            case KEY_STAR: return "*";
            case KEY_POUND: return "#";
            case UP: return "Up";
            case DOWN: return "Down";
            case LEFT: return "Left";
            case RIGHT: return "Right";
            case FIRE: return "Fire";
            case SOFT_LEFT: return "Left soft";
            case SOFT_RIGHT: return "Right soft";
            default: return "?" + code;
        }
    }
}
