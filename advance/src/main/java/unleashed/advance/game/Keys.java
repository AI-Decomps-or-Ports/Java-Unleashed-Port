package unleashed.advance.game;

import unleashed.advance.physics.Buttons;

/**
 * The game's keys (MIDP key codes, docs/KEYS.md) as Advance {@link Buttons}, so touch, controllers
 * and keyboards work unchanged: Up / 2 jump, 1 / 3 jump left / right, 4 / 6 (and the d-pad) run,
 * 8 / 7 / 9 down (7 and 9 with left / right), 5 / fire boost. The soft keys are reported apart
 * ({@link #SOFT_LEFT}, {@link #SOFT_RIGHT}). Keys arrive on another thread; a tap shorter than one
 * update still counts once.
 */
final class Keys {
    /** Extra bits next to the Buttons bits. */
    static final int SOFT_LEFT = 1 << 10, SOFT_RIGHT = 1 << 11, MENU_UP = 1 << 12, MENU_DOWN = 1 << 13, SELECT = 1 << 14;

    private int held;    // bits of the keys down now
    private int tapped;  // bits pressed since the last poll
    private final int[] down = new int[128]; // per key code + 10: down or not

    /** Buttons and extra bits for one MIDP key code (0 if the game ignores it). */
    static int bitsFor(int code) {
        switch (code) {
            case -1: case 50: return Buttons.JUMP | MENU_UP;
            case 49: return Buttons.JUMP | Buttons.LEFT;
            case 51: return Buttons.JUMP | Buttons.RIGHT;
            case -2: case 56: return Buttons.DOWN | MENU_DOWN;
            case 55: return Buttons.DOWN | Buttons.LEFT;
            case 57: return Buttons.DOWN | Buttons.RIGHT;
            case -3: case 52: return Buttons.LEFT;
            case -4: case 54: return Buttons.RIGHT;
            case -5: case 53: return Buttons.BOOST | SELECT;
            case 42: return Buttons.UP; // * looks up
            case 48: return Buttons.ACTION;
            case -6: return SOFT_LEFT | SELECT;
            case -7: return SOFT_RIGHT;
            default: return 0;
        }
    }

    synchronized void event(int code, boolean isDown) {
        int i = code + 10;
        if (i < 0 || i >= down.length) return;
        int bits = bitsFor(code);
        if (bits == 0) return;
        if (isDown) {
            if (down[i] == 0) tapped |= bits;
            down[i] = 1;
        } else {
            down[i] = 0;
        }
        int h = 0;
        for (int c = 0; c < down.length; c++) {
            if (down[c] != 0) h |= bitsFor(c - 10);
        }
        held = h;
    }

    /** Held keys plus anything tapped since the last poll; clears the taps. */
    synchronized int poll() {
        int b = held | tapped;
        tapped = 0;
        return b;
    }

    /** Forgets everything (after a pause or restart, keys must be pressed again). */
    synchronized void clear() {
        java.util.Arrays.fill(down, 0);
        held = tapped = 0;
    }
}
