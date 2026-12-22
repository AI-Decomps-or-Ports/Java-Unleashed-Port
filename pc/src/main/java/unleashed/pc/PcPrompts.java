package unleashed.pc;

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Prefs;
import unleashed.port.KeyPrompts;
import unleashed.port.PromptNames;

/**
 * BUTTON PROMPTS on the PC (unleashed.port.KeyPrompts, docs/KEYS.md): what the game's texts name, from the
 * player's own key table and controller map, read each time a text is shown, so a changed binding shows at
 * once ({@link #setKeys} / {@link #setPad}, and {@link #reload} when the settings file changes).
 */
final class PcPrompts implements KeyPrompts.Source {
    private volatile PcKeyMap keys;
    private volatile PadMap pad;
    /** BUTTON STYLE: "auto", "xbox" or "playstation". */
    private volatile String style = PrefKeys.STYLE_AUTO;
    /** The type or name of the controller used last (for AUTO). */
    private volatile boolean lastPadPlaystation;

    PcPrompts(PcKeyMap keys, PadMap pad) {
        this.keys = keys;
        this.pad = pad;
    }

    void setKeys(PcKeyMap k) {
        keys = k;
    }

    void setPad(PadMap p) {
        pad = p;
    }

    /** Reads BUTTON PROMPTS, BUTTON STYLE and the bindings from {@code prefs} and makes them the game's. */
    void reload(Prefs prefs) {
        keys = PcKeyMap.parse(prefs.getString(PrefKeys.INPUT, PrefKeys.KEYMAP, null));
        pad = PadMap.parse(prefs.getString(PrefKeys.INPUT, PadMap.PREF_KEY, null));
        style = PrefKeys.buttonStyle(prefs);
        KeyPrompts.enabled = PrefKeys.prompts(prefs);
        applyStyle();
        KeyPrompts.source = this;
    }

    PcKeyMap keys() {
        return keys;
    }

    PadMap pad() {
        return pad;
    }

    /** A key was pressed: prompts name keys. */
    void keyboardUsed() {
        KeyPrompts.used(KeyPrompts.KEYBOARD);
    }

    /** A controller button went down; {@code type}: its SDL type or name (null if not known). */
    void controllerUsed(String type) {
        if (type != null) lastPadPlaystation = PromptNames.playstationController(type);
        KeyPrompts.used(KeyPrompts.CONTROLLER);
        applyStyle();
    }

    private void applyStyle() {
        String s = style;
        KeyPrompts.playstation = PrefKeys.STYLE_PLAYSTATION.equals(s)
                || PrefKeys.STYLE_AUTO.equals(s) && lastPadPlaystation;
    }

    @Override
    public String[] bound(int device, int midp, boolean werehog) {
        if (device == KeyPrompts.CONTROLLER) {
            PadMap p = pad;
            List<String> names = new ArrayList<>();
            for (String b : PadMap.BUTTONS) if (p.get(b) == midp) names.add(b);
            return PromptNames.pad(names, midp);
        }
        if (device == KeyPrompts.TOUCH) return null; // no touch controls on the PC
        List<String> names = new ArrayList<>();
        for (java.util.Map.Entry<Integer, Integer> e : keys.entries().entrySet()) {
            if (e.getValue() == midp) names.add(keyName(e.getKey()));
        }
        return PromptNames.keys(names, midp);
    }

    /** The prompt name of AWT key {@code vk} (unleashed.port.PromptNames: SPACE, ENTER, ESC, NUM5, A ...). */
    static String keyName(int vk) {
        if (vk >= KeyEvent.VK_A && vk <= KeyEvent.VK_Z) return String.valueOf((char) vk);
        if (vk >= KeyEvent.VK_0 && vk <= KeyEvent.VK_9) return String.valueOf((char) vk);
        if (vk >= KeyEvent.VK_NUMPAD0 && vk <= KeyEvent.VK_NUMPAD9) return "NUM" + (vk - KeyEvent.VK_NUMPAD0);
        if (vk >= KeyEvent.VK_F1 && vk <= KeyEvent.VK_F12) return "F" + (vk - KeyEvent.VK_F1 + 1);
        switch (vk) {
            case KeyEvent.VK_SPACE: return "SPACE";
            case KeyEvent.VK_ENTER: return "ENTER";
            case KeyEvent.VK_ESCAPE: return "ESC";
            case KeyEvent.VK_SHIFT: return "SHIFT";
            case KeyEvent.VK_CONTROL: return "CTRL";
            case KeyEvent.VK_TAB: return "TAB";
            case KeyEvent.VK_BACK_SPACE: return "BKSP";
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
            default: return KeyEvent.getKeyText(vk).toUpperCase(Locale.ROOT).replace(" ", "");
        }
    }
}
