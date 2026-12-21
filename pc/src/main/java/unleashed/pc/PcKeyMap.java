package unleashed.pc;

import java.awt.event.KeyEvent;
import java.util.Map;
import java.util.TreeMap;

/**
 * Keyboard keys (AWT key codes) to the game's MIDP key codes. The defaults follow the Android app's
 * keyboard table (unleashed.android.input.KeyMap): arrows and WASD move (2 8 4 6), Space / Z / J jump
 * (2), X / K / Enter / Shift boost and confirm (5), the digit row and numpad are the phone's keypad,
 * Q / F1 is the left soft key (select) and E / F2 / Esc the right soft key (pause, back).
 * The table can be changed and is saved in the "input" settings, key "keymap", as
 * "awtCode:midpCode,..." ({@link #serialize}); a CONTROLS screen to change it comes later (docs/PC.md).
 */
public final class PcKeyMap {
    public static final int KEY_NUM0 = 48, KEY_STAR = 42, KEY_POUND = 35, SOFT_LEFT = -6, SOFT_RIGHT = -7;
    private static final int K2 = 50, K4 = 52, K5 = 53, K6 = 54, K8 = 56;

    private final TreeMap<Integer, Integer> map = new TreeMap<>();

    public static PcKeyMap defaults() {
        PcKeyMap m = new PcKeyMap();
        m.put(KeyEvent.VK_UP, K2);
        m.put(KeyEvent.VK_DOWN, K8);
        m.put(KeyEvent.VK_LEFT, K4);
        m.put(KeyEvent.VK_RIGHT, K6);
        m.put(KeyEvent.VK_KP_UP, K2);
        m.put(KeyEvent.VK_KP_DOWN, K8);
        m.put(KeyEvent.VK_KP_LEFT, K4);
        m.put(KeyEvent.VK_KP_RIGHT, K6);
        for (int i = 0; i <= 9; i++) {
            m.put(KeyEvent.VK_0 + i, KEY_NUM0 + i);
            m.put(KeyEvent.VK_NUMPAD0 + i, KEY_NUM0 + i);
        }
        m.put(KeyEvent.VK_MULTIPLY, KEY_STAR);
        m.put(KeyEvent.VK_W, K2);
        m.put(KeyEvent.VK_A, K4);
        m.put(KeyEvent.VK_S, K8);
        m.put(KeyEvent.VK_D, K6);
        m.put(KeyEvent.VK_SPACE, K2);
        m.put(KeyEvent.VK_Z, K2);
        m.put(KeyEvent.VK_X, K5);
        m.put(KeyEvent.VK_J, K2);
        m.put(KeyEvent.VK_K, K5);
        m.put(KeyEvent.VK_ENTER, K5);
        m.put(KeyEvent.VK_SHIFT, K5);
        m.put(KeyEvent.VK_Q, SOFT_LEFT);
        m.put(KeyEvent.VK_F1, SOFT_LEFT);
        m.put(KeyEvent.VK_E, SOFT_RIGHT);
        m.put(KeyEvent.VK_F2, SOFT_RIGHT);
        m.put(KeyEvent.VK_ESCAPE, SOFT_RIGHT);
        return m;
    }

    /** True for a code the game knows (keypad 0-9, * and #, the d-pad and soft keys -1 to -7). */
    public static boolean isValid(int code) {
        return (code >= KEY_NUM0 && code <= KEY_NUM0 + 9) || code == KEY_STAR || code == KEY_POUND
                || (code <= -1 && code >= SOFT_RIGHT);
    }

    /** The MIDP code for an AWT key code, or 0. */
    public int get(int awtKey) {
        Integer v = map.get(awtKey);
        return v == null ? 0 : v;
    }

    /** Maps a key; 0 removes it. */
    public void put(int awtKey, int midp) {
        if (midp == 0) map.remove(awtKey);
        else if (isValid(midp)) map.put(awtKey, midp);
        else throw new IllegalArgumentException("not a MIDP key code: " + midp);
    }

    public Map<Integer, Integer> entries() {
        return new TreeMap<>(map);
    }

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : map.entrySet()) {
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    /** Reads {@link #serialize}'s format; bad entries are skipped; null or blank gives the defaults. */
    public static PcKeyMap parse(String s) {
        if (s == null || s.trim().isEmpty()) return defaults();
        PcKeyMap m = new PcKeyMap();
        for (String part : s.split(",")) {
            int colon = part.indexOf(':');
            if (colon <= 0) continue;
            try {
                int from = Integer.parseInt(part.substring(0, colon).trim());
                int to = Integer.parseInt(part.substring(colon + 1).trim());
                if (isValid(to)) m.map.put(from, to);
            } catch (NumberFormatException ignored) {
                // skip
            }
        }
        return m.map.isEmpty() ? defaults() : m;
    }
}
