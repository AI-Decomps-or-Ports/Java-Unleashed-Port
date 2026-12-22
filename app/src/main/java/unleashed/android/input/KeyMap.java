package unleashed.android.input;

import android.view.KeyEvent;

import java.util.Map;
import java.util.TreeMap;

/**
 * The one table that turns Android key codes (keyboard, d-pad, gamepad buttons) into the game's
 * MIDP key codes. Analog sticks and hats are turned into {@code KEYCODE_DPAD_*} first, and analog
 * triggers into {@code KEYCODE_BUTTON_L2/R2}, so they follow this table too.
 *
 * <p>A controls screen can change it and save it with {@link #serialize()} (SharedPreferences
 * "input", key {@link #PREF_KEY}); {@link #parse} reads it back. Plain Java, so it is unit-tested.
 */
public final class KeyMap {
    /** SharedPreferences "input" key holding a serialized custom map; absent = {@link #defaults()}. */
    public static final String PREF_KEY = "keymap";

    /** Android key code → MIDP key code. */
    private final TreeMap<Integer, Integer> map = new TreeMap<>();

    public KeyMap() {}

    public KeyMap(KeyMap other) {
        map.putAll(other.map);
    }

    /**
     * The default controls. The game's jump is Up / 2 (1 and 3 jump diagonally) and its action key is
     * 5 (boost, homing attack, attacks; confirm in menus), so:
     * D-pad / stick → 2 8 4 6; A → 5 (confirm, boost); B, X and Y → 2 (jump; B also moves the cursor
     * up in menus); L1 / R1 → 7 / 9 (crouch left / right); Start → left soft key (select); Select →
     * right soft key (pause / back). (Before 0.3.5 X / Y were the diagonal jumps 1 / 3; they can still
     * be bound to them.)
     */
    public static KeyMap defaults() {
        KeyMap m = new KeyMap();
        // D-pad, also what sticks and hats are turned into.
        m.put(KeyEvent.KEYCODE_DPAD_UP, MidpKeys.KEY_NUM2);
        m.put(KeyEvent.KEYCODE_DPAD_DOWN, MidpKeys.KEY_NUM8);
        m.put(KeyEvent.KEYCODE_DPAD_LEFT, MidpKeys.KEY_NUM4);
        m.put(KeyEvent.KEYCODE_DPAD_RIGHT, MidpKeys.KEY_NUM6);
        m.put(KeyEvent.KEYCODE_DPAD_UP_LEFT, MidpKeys.KEY_NUM1);
        m.put(KeyEvent.KEYCODE_DPAD_UP_RIGHT, MidpKeys.KEY_NUM3);
        m.put(KeyEvent.KEYCODE_DPAD_DOWN_LEFT, MidpKeys.KEY_NUM7);
        m.put(KeyEvent.KEYCODE_DPAD_DOWN_RIGHT, MidpKeys.KEY_NUM9);
        m.put(KeyEvent.KEYCODE_DPAD_CENTER, MidpKeys.KEY_NUM5);

        // Gamepad.
        m.put(KeyEvent.KEYCODE_BUTTON_A, MidpKeys.KEY_NUM5);
        m.put(KeyEvent.KEYCODE_BUTTON_B, MidpKeys.KEY_NUM2);
        m.put(KeyEvent.KEYCODE_BUTTON_X, MidpKeys.KEY_NUM2);
        m.put(KeyEvent.KEYCODE_BUTTON_Y, MidpKeys.KEY_NUM2);
        m.put(KeyEvent.KEYCODE_BUTTON_L1, MidpKeys.KEY_NUM7);
        m.put(KeyEvent.KEYCODE_BUTTON_R1, MidpKeys.KEY_NUM9);
        m.put(KeyEvent.KEYCODE_BUTTON_L2, MidpKeys.KEY_NUM8);
        m.put(KeyEvent.KEYCODE_BUTTON_R2, MidpKeys.KEY_NUM5);
        m.put(KeyEvent.KEYCODE_BUTTON_START, MidpKeys.SOFT_LEFT);
        m.put(KeyEvent.KEYCODE_BUTTON_SELECT, MidpKeys.SOFT_RIGHT);

        // Keyboard: arrows are the d-pad above; the digit row and numpad are the phone's keypad.
        for (int i = 0; i <= 9; i++) {
            m.put(KeyEvent.KEYCODE_0 + i, MidpKeys.KEY_NUM0 + i);
            m.put(KeyEvent.KEYCODE_NUMPAD_0 + i, MidpKeys.KEY_NUM0 + i);
        }
        m.put(KeyEvent.KEYCODE_STAR, MidpKeys.KEY_STAR);
        m.put(KeyEvent.KEYCODE_NUMPAD_MULTIPLY, MidpKeys.KEY_STAR);
        m.put(KeyEvent.KEYCODE_POUND, MidpKeys.KEY_POUND);
        m.put(KeyEvent.KEYCODE_W, MidpKeys.KEY_NUM2);
        m.put(KeyEvent.KEYCODE_A, MidpKeys.KEY_NUM4);
        m.put(KeyEvent.KEYCODE_S, MidpKeys.KEY_NUM8);
        m.put(KeyEvent.KEYCODE_D, MidpKeys.KEY_NUM6);
        m.put(KeyEvent.KEYCODE_SPACE, MidpKeys.KEY_NUM2);
        m.put(KeyEvent.KEYCODE_Z, MidpKeys.KEY_NUM2);
        m.put(KeyEvent.KEYCODE_X, MidpKeys.KEY_NUM5);
        m.put(KeyEvent.KEYCODE_J, MidpKeys.KEY_NUM2);
        m.put(KeyEvent.KEYCODE_K, MidpKeys.KEY_NUM5);
        m.put(KeyEvent.KEYCODE_ENTER, MidpKeys.KEY_NUM5);
        m.put(KeyEvent.KEYCODE_NUMPAD_ENTER, MidpKeys.KEY_NUM5);
        m.put(KeyEvent.KEYCODE_SHIFT_LEFT, MidpKeys.KEY_NUM5);
        m.put(KeyEvent.KEYCODE_Q, MidpKeys.SOFT_LEFT);
        m.put(KeyEvent.KEYCODE_E, MidpKeys.SOFT_RIGHT);
        m.put(KeyEvent.KEYCODE_F1, MidpKeys.SOFT_LEFT);
        m.put(KeyEvent.KEYCODE_F2, MidpKeys.SOFT_RIGHT);
        m.put(KeyEvent.KEYCODE_ESCAPE, MidpKeys.SOFT_RIGHT);
        m.put(KeyEvent.KEYCODE_MENU, MidpKeys.SOFT_LEFT);
        // Back is handled by the activity (pause, hold to leave) but sends this code.
        m.put(KeyEvent.KEYCODE_BACK, MidpKeys.SOFT_RIGHT);
        return m;
    }

    /** The defaults before 0.3.5: the same, but X / Y the diagonal jumps 1 / 3. */
    static KeyMap legacyDefaults() {
        KeyMap m = defaults();
        m.put(KeyEvent.KEYCODE_BUTTON_X, MidpKeys.KEY_NUM1);
        m.put(KeyEvent.KEYCODE_BUTTON_Y, MidpKeys.KEY_NUM3);
        return m;
    }

    /** The MIDP code for {@code androidKeyCode}, or 0 if it isn't mapped. */
    public int get(int androidKeyCode) {
        Integer v = map.get(androidKeyCode);
        return v == null ? 0 : v;
    }

    /** Maps {@code androidKeyCode} to {@code midpCode}; 0 removes it. */
    public void put(int androidKeyCode, int midpCode) {
        if (midpCode == 0) {
            map.remove(androidKeyCode);
        } else if (MidpKeys.isValid(midpCode)) {
            map.put(androidKeyCode, midpCode);
        } else {
            throw new IllegalArgumentException("not a MIDP key code: " + midpCode);
        }
    }

    public boolean contains(int androidKeyCode) {
        return map.containsKey(androidKeyCode);
    }

    /** A copy of the table, ordered by Android key code. */
    public Map<Integer, Integer> entries() {
        return new TreeMap<>(map);
    }

    /** "androidCode:midpCode,..." (stable order). */
    public String serialize() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : map.entrySet()) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    /**
     * Reads {@link #serialize()}'s format. Bad entries are skipped; null or blank gives
     * {@link #defaults()}, and so does a saved map that is exactly the old defaults
     * ({@link #legacyDefaults()}: never changed by the player).
     */
    public static KeyMap parse(String s) {
        if (s == null || s.trim().isEmpty()) {
            return defaults();
        }
        KeyMap m = new KeyMap();
        for (String part : s.split(",")) {
            int colon = part.indexOf(':');
            if (colon <= 0) {
                continue;
            }
            try {
                int from = Integer.parseInt(part.substring(0, colon).trim());
                int to = Integer.parseInt(part.substring(colon + 1).trim());
                if (MidpKeys.isValid(to)) {
                    m.map.put(from, to);
                }
            } catch (NumberFormatException ignored) {
                // skip
            }
        }
        return m.equals(legacyDefaults()) ? defaults() : m;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof KeyMap && ((KeyMap) o).map.equals(map);
    }

    @Override
    public int hashCode() {
        return map.hashCode();
    }
}
