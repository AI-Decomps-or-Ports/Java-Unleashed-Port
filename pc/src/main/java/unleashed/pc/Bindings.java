package unleashed.pc;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import unleashed.launcher.BindTabs;

/**
 * The rules of SETTINGS > KEYBOARD and CONTROLLER (the pages are the shared launcher's
 * {@link BindTabs}): which game actions can be bound, what is bound to each, and binding with
 * conflicts handled (a key or button bound to a new action is taken from the action it had, and the
 * player is told which). Keys reserved for the program (F11 fullscreen, F12 screenshot) can't be
 * bound. Plain logic, unit-tested; {@link #keys} and {@link #pad} give the pages these maps.
 */
final class Bindings {
    /** The game's actions (MIDP key codes) the pages list, and their names. */
    static final int[] ACTIONS = BindTabs.ACTIONS;
    static final String[] NAMES = BindTabs.NAMES;

    private Bindings() {}

    /** The name of the action a MIDP code belongs to ("KEYPAD 0" for the ones not listed). */
    static String actionName(int midp) {
        return BindTabs.actionName(midp);
    }

    /**
     * The key's name in the button art ("key:" + this): A-Z, 0-9, SPACE ENTER SHIFT ESC TAB BKSP CTRL ALT
     * DEL INS HOME END PGUP PGDN, F1-F12, UP DOWN LEFT RIGHT, NUM0-NUM9 NUM* NUM/ NUM- NUM+ NUM. and the
     * numpad's arrows NUMUP ..., the punctuation keys by their character; any other key by its name.
     */
    static String glyphName(int vk) {
        if (vk >= KeyEvent.VK_A && vk <= KeyEvent.VK_Z) return String.valueOf((char) vk);
        if (vk >= KeyEvent.VK_0 && vk <= KeyEvent.VK_9) return String.valueOf((char) vk);
        if (vk >= KeyEvent.VK_NUMPAD0 && vk <= KeyEvent.VK_NUMPAD9) return "NUM" + (vk - KeyEvent.VK_NUMPAD0);
        if (vk >= KeyEvent.VK_F1 && vk <= KeyEvent.VK_F12) return "F" + (vk - KeyEvent.VK_F1 + 1);
        switch (vk) {
            case KeyEvent.VK_SPACE: return "SPACE";
            case KeyEvent.VK_ENTER: return "ENTER";
            case KeyEvent.VK_SHIFT: return "SHIFT";
            case KeyEvent.VK_ESCAPE: return "ESC";
            case KeyEvent.VK_TAB: return "TAB";
            case KeyEvent.VK_BACK_SPACE: return "BKSP";
            case KeyEvent.VK_CONTROL: return "CTRL";
            case KeyEvent.VK_ALT: return "ALT";
            case KeyEvent.VK_DELETE: return "DEL";
            case KeyEvent.VK_INSERT: return "INS";
            case KeyEvent.VK_HOME: return "HOME";
            case KeyEvent.VK_END: return "END";
            case KeyEvent.VK_PAGE_UP: return "PGUP";
            case KeyEvent.VK_PAGE_DOWN: return "PGDN";
            case KeyEvent.VK_UP: return "UP";
            case KeyEvent.VK_DOWN: return "DOWN";
            case KeyEvent.VK_LEFT: return "LEFT";
            case KeyEvent.VK_RIGHT: return "RIGHT";
            case KeyEvent.VK_KP_UP: return "NUMUP";
            case KeyEvent.VK_KP_DOWN: return "NUMDOWN";
            case KeyEvent.VK_KP_LEFT: return "NUMLEFT";
            case KeyEvent.VK_KP_RIGHT: return "NUMRIGHT";
            case KeyEvent.VK_MULTIPLY: return "NUM*";
            case KeyEvent.VK_DIVIDE: return "NUM/";
            case KeyEvent.VK_SUBTRACT: return "NUM-";
            case KeyEvent.VK_ADD: return "NUM+";
            case KeyEvent.VK_DECIMAL: return "NUM.";
            case KeyEvent.VK_COMMA: return ",";
            case KeyEvent.VK_PERIOD: return ".";
            case KeyEvent.VK_SLASH: return "/";
            case KeyEvent.VK_SEMICOLON: return ";";
            case KeyEvent.VK_QUOTE: return "'";
            case KeyEvent.VK_OPEN_BRACKET: return "[";
            case KeyEvent.VK_CLOSE_BRACKET: return "]";
            case KeyEvent.VK_BACK_SLASH: return "\\";
            case KeyEvent.VK_EQUALS: return "=";
            case KeyEvent.VK_MINUS: return "-";
            case KeyEvent.VK_BACK_QUOTE: return "`";
            case KeyEvent.VK_NUMBER_SIGN: return "#";
            case KeyEvent.VK_PLUS: return "+";
            case KeyEvent.VK_ASTERISK: return "*";
            default: return keyName(vk).replace(' ', '-');
        }
    }

    /** The keyboard map as the KEYBOARD page sees it; changes are saved with {@code save}. */
    static BindTabs.KeyBinds keys(final PcKeyMap m, final Runnable save) {
        return new BindTabs.KeyBinds() {
            @Override public List<Integer> keys(int midp) { return keysFor(m, midp); }
            @Override public String glyphName(int code) { return Bindings.glyphName(code); }
            @Override public String keyName(int code) { return Bindings.keyName(code); }

            @Override
            public String bind(int code, int midp) {
                String r = bindKey(m, code, midp);
                if (r != null) save.run();
                return r;
            }

            @Override
            public void clear(int midp) {
                clearKeys(m, midp);
                save.run();
            }

            @Override
            public void reset() {
                for (int vk : m.entries().keySet()) m.put(vk, 0);
                for (Map.Entry<Integer, Integer> e : PcKeyMap.defaults().entries().entrySet()) m.put(e.getKey(), e.getValue());
                save.run();
            }
        };
    }

    /** The controller map as the CONTROLLER page sees it; changes are saved with {@code save}. */
    static BindTabs.PadBinds pad(final PadMap m, final Runnable save) {
        return new BindTabs.PadBinds() {
            @Override public int get(String button) { return PadMap.known(button) ? m.get(button) : 0; }

            @Override
            public void put(String button, int midp) {
                if (!PadMap.known(button)) return;
                m.put(button, midp);
                save.run();
            }

            @Override
            public void reset() {
                PadMap d = PadMap.defaults();
                for (String b : PadMap.BUTTONS) m.put(b, d.get(b));
                save.run();
            }
        };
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
