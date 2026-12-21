package unleashed.pc;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The KEYS & BUTTONS screen's rules: which game actions can be bound, what is bound to each, and
 * binding with conflicts handled (a key or button bound to a new action is taken from the action it
 * had, and the player is told which). Keys reserved for the program (F11 fullscreen, F12 screenshot)
 * can't be bound. Plain logic, unit-tested.
 */
final class Bindings {
    /** The game's actions (MIDP key codes) the screen lists, and their names. */
    static final int[] ACTIONS = {50, 56, 52, 54, 53, 49, 51, 55, 57, PcKeyMap.SOFT_LEFT, PcKeyMap.SOFT_RIGHT};
    static final String[] NAMES = {"UP / JUMP", "DOWN / CROUCH", "LEFT", "RIGHT", "BOOST / ATTACK / OK",
        "JUMP UP-LEFT", "JUMP UP-RIGHT", "CROUCH LEFT", "CROUCH RIGHT", "SELECT", "PAUSE / BACK"};

    private Bindings() {}

    /** The name of the action a MIDP code belongs to ("KEYPAD 0" for the ones not listed). */
    static String actionName(int midp) {
        for (int i = 0; i < ACTIONS.length; i++) if (ACTIONS[i] == midp) return NAMES[i];
        if (midp >= PcKeyMap.KEY_NUM0 && midp <= PcKeyMap.KEY_NUM0 + 9) return "KEYPAD " + (midp - PcKeyMap.KEY_NUM0);
        return midp == PcKeyMap.KEY_STAR ? "KEYPAD *" : midp == PcKeyMap.KEY_POUND ? "KEYPAD #" : "KEY " + midp;
    }

    static boolean reserved(int vk) {
        return vk == KeyEvent.VK_F11 || vk == KeyEvent.VK_F12 || vk == KeyEvent.VK_ALT || vk == KeyEvent.VK_ALT_GRAPH
                || vk == KeyEvent.VK_WINDOWS || vk == KeyEvent.VK_UNDEFINED;
    }

    static String keyName(int vk) {
        switch (vk) {
            // Java names the numpad's arrows (Num Lock off) like the arrow keys
            case KeyEvent.VK_KP_UP: return "NUMPAD UP";
            case KeyEvent.VK_KP_DOWN: return "NUMPAD DOWN";
            case KeyEvent.VK_KP_LEFT: return "NUMPAD LEFT";
            case KeyEvent.VK_KP_RIGHT: return "NUMPAD RIGHT";
            default: return KeyEvent.getKeyText(vk).toUpperCase(Locale.ROOT);
        }
    }

    /** The keys bound to {@code midp}, in key-code order. */
    static List<Integer> keysFor(PcKeyMap m, int midp) {
        List<Integer> r = new ArrayList<>();
        for (Map.Entry<Integer, Integer> e : m.entries().entrySet()) if (e.getValue() == midp) r.add(e.getKey());
        return r;
    }

    static List<String> buttonsFor(PadMap m, int midp) {
        List<String> r = new ArrayList<>();
        for (String b : PadMap.BUTTONS) if (m.get(b) == midp) r.add(b);
        return r;
    }

    /**
     * Binds key {@code vk} to {@code midp}. Returns the name of the action it was taken from, "" if it
     * was free or already there, or null if the key is reserved (nothing changed).
     */
    static String bindKey(PcKeyMap m, int vk, int midp) {
        if (reserved(vk)) return null;
        int old = m.get(vk);
        m.put(vk, midp);
        return old == 0 || old == midp ? "" : actionName(old);
    }

    /** Binds a controller button; returns the action it was taken from, or "". */
    static String bindButton(PadMap m, String button, int midp) {
        int old = m.get(button);
        m.put(button, midp);
        return old == 0 || old == midp ? "" : actionName(old);
    }

    static void clearKeys(PcKeyMap m, int midp) {
        for (int vk : keysFor(m, midp)) m.put(vk, 0);
    }

    static void clearButtons(PadMap m, int midp) {
        for (String b : buttonsFor(m, midp)) m.put(b, 0);
    }

    /** "UP, W, SPACE" for the keys of {@code midp}, or "-" for none. */
    static String keysText(PcKeyMap m, int midp) {
        StringBuilder sb = new StringBuilder();
        for (int vk : keysFor(m, midp)) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(keyName(vk));
        }
        return sb.length() == 0 ? "-" : sb.toString();
    }

    static String buttonsText(PadMap m, int midp) {
        List<String> b = buttonsFor(m, midp);
        return b.isEmpty() ? "-" : String.join(", ", b);
    }
}
