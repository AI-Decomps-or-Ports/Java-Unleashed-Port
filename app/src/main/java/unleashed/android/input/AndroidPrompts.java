package unleashed.android.input;

import android.view.InputDevice;
import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import unleashed.port.KeyPrompts;
import unleashed.port.PromptNames;

/**
 * BUTTON PROMPTS on Android (unleashed.port.KeyPrompts, docs/KEYS.md): what the game's texts name, from the
 * key map in use (read each time a text is shown, so a changed map shows at once) and the touch controls'
 * style. The game screen tells it which device was used last ({@link #keyUsed}, {@link #motionUsed},
 * {@link #touchUsed}).
 */
public final class AndroidPrompts implements KeyPrompts.Source {
    /** The key map in use (the controller input's, live). */
    public interface Keys {
        KeyMap keyMap();
    }

    private final Keys keys;
    private volatile boolean round;
    /** BUTTON STYLE: "auto", "xbox" or "playstation". */
    private volatile String style = "auto";
    private volatile boolean lastPadPlaystation;

    public AndroidPrompts(Keys keys) {
        this.keys = keys;
    }

    /** The touch controls' style changed (ROUND or CLASSIC). */
    public void setRound(boolean round) {
        this.round = round;
    }

    /** BUTTON STYLE changed ("auto", "xbox", "playstation"). */
    public void setStyle(String style) {
        this.style = style == null ? "auto" : style;
        applyStyle();
    }

    private void applyStyle() {
        String s = style;
        KeyPrompts.playstation = "playstation".equals(s) || "auto".equals(s) && lastPadPlaystation;
    }

    /** A key went down: a controller's (its buttons, or any key from a gamepad or joystick) or a keyboard's. */
    public void keyUsed(KeyEvent e) {
        int src = e.getSource();
        boolean pad = KeyEvent.isGamepadButton(e.getKeyCode())
                || (src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
        if (pad) {
            controllerUsed(e.getDevice());
        } else {
            KeyPrompts.used(KeyPrompts.KEYBOARD);
        }
    }

    /** A stick, hat or trigger moved. */
    public void motionUsed(InputDevice d) {
        controllerUsed(d);
    }

    /** An on-screen touch control was pressed. */
    public void touchUsed() {
        KeyPrompts.used(KeyPrompts.TOUCH);
    }

    /** A controller was used; {@code vendorId} and {@code name} say whose (BUTTON STYLE: AUTO). */
    public void controllerUsed(int vendorId, String name) {
        lastPadPlaystation = PromptNames.playstationVendor(vendorId) || PromptNames.playstationController(name);
        KeyPrompts.used(KeyPrompts.CONTROLLER);
        applyStyle();
    }

    private void controllerUsed(InputDevice d) {
        if (d != null) {
            controllerUsed(d.getVendorId(), d.getName());
        } else {
            KeyPrompts.used(KeyPrompts.CONTROLLER);
            applyStyle();
        }
    }

    @Override
    public String[] bound(int device, int midp, boolean werehog) {
        if (device == KeyPrompts.TOUCH) {
            return PromptNames.touch(round ? "round" : "classic", midp, werehog);
        }
        KeyMap m = keys.keyMap();
        if (m == null) {
            return null;
        }
        List<String> names = new ArrayList<>();
        for (Map.Entry<Integer, Integer> e : m.entries().entrySet()) {
            if (e.getValue() != midp) {
                continue;
            }
            String n = device == KeyPrompts.CONTROLLER ? padName(e.getKey()) : keyName(e.getKey());
            if (n != null && !names.contains(n)) {
                names.add(n);
            }
        }
        return device == KeyPrompts.CONTROLLER ? PromptNames.pad(names, midp) : PromptNames.keys(names, midp);
    }

    /** The controller button an Android key code is ({@link PromptNames#PAD} names), or null for keyboard keys. */
    static String padName(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A: return "A";
            case KeyEvent.KEYCODE_BUTTON_B: return "B";
            case KeyEvent.KEYCODE_BUTTON_X: return "X";
            case KeyEvent.KEYCODE_BUTTON_Y: return "Y";
            case KeyEvent.KEYCODE_BUTTON_L1: return "LB";
            case KeyEvent.KEYCODE_BUTTON_R1: return "RB";
            case KeyEvent.KEYCODE_BUTTON_L2: return "LT";
            case KeyEvent.KEYCODE_BUTTON_R2: return "RT";
            case KeyEvent.KEYCODE_BUTTON_START: return "START";
            case KeyEvent.KEYCODE_BUTTON_SELECT: return "BACK";
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return "L3";
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return "R3";
            case KeyEvent.KEYCODE_DPAD_UP: return "UP";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "DOWN";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "LEFT";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "RIGHT";
            default: return null;
        }
    }

    /** The keyboard key an Android key code is (unleashed.port.PromptNames names), or null for controller buttons. */
    static String keyName(int code) {
        if (code >= KeyEvent.KEYCODE_A && code <= KeyEvent.KEYCODE_Z) {
            return String.valueOf((char) ('A' + code - KeyEvent.KEYCODE_A));
        }
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
            return String.valueOf((char) ('0' + code - KeyEvent.KEYCODE_0));
        }
        if (code >= KeyEvent.KEYCODE_NUMPAD_0 && code <= KeyEvent.KEYCODE_NUMPAD_9) {
            return "NUM" + (code - KeyEvent.KEYCODE_NUMPAD_0);
        }
        if (code >= KeyEvent.KEYCODE_F1 && code <= KeyEvent.KEYCODE_F12) {
            return "F" + (code - KeyEvent.KEYCODE_F1 + 1);
        }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: return "UP";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "DOWN";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "LEFT";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "RIGHT";
            case KeyEvent.KEYCODE_SPACE: return "SPACE";
            case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: return "ENTER";
            case KeyEvent.KEYCODE_SHIFT_LEFT: case KeyEvent.KEYCODE_SHIFT_RIGHT: return "SHIFT";
            case KeyEvent.KEYCODE_ESCAPE: return "ESC";
            case KeyEvent.KEYCODE_TAB: return "TAB";
            case KeyEvent.KEYCODE_DEL: return "BKSP";
            case KeyEvent.KEYCODE_FORWARD_DEL: return "DEL";
            case KeyEvent.KEYCODE_CTRL_LEFT: case KeyEvent.KEYCODE_CTRL_RIGHT: return "CTRL";
            case KeyEvent.KEYCODE_STAR: return "*";
            case KeyEvent.KEYCODE_POUND: return "#";
            case KeyEvent.KEYCODE_NUMPAD_MULTIPLY: return "NUM*";
            case KeyEvent.KEYCODE_MOVE_HOME: return "HOME";
            case KeyEvent.KEYCODE_MOVE_END: return "END";
            case KeyEvent.KEYCODE_PAGE_UP: return "PGUP";
            case KeyEvent.KEYCODE_PAGE_DOWN: return "PGDN";
            case KeyEvent.KEYCODE_INSERT: return "INS";
            case KeyEvent.KEYCODE_COMMA: return ",";
            case KeyEvent.KEYCODE_PERIOD: return ".";
            case KeyEvent.KEYCODE_SLASH: return "/";
            case KeyEvent.KEYCODE_SEMICOLON: return ";";
            case KeyEvent.KEYCODE_APOSTROPHE: return "'";
            case KeyEvent.KEYCODE_LEFT_BRACKET: return "[";
            case KeyEvent.KEYCODE_RIGHT_BRACKET: return "]";
            case KeyEvent.KEYCODE_BACKSLASH: return "\\";
            case KeyEvent.KEYCODE_EQUALS: return "=";
            case KeyEvent.KEYCODE_MINUS: return "-";
            case KeyEvent.KEYCODE_GRAVE: return "`";
            case KeyEvent.KEYCODE_MENU: return "MENU";
            default: return null; // controller buttons, BACK and keys with no name of their own
        }
    }
}
