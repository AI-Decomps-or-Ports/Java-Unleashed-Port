package unleashed.desktop;

import java.awt.event.KeyEvent;
import javax.microedition.lcdui.Canvas;

/**
 * Key names and keyboard keys to MIDP key codes, the way FreeJ2ME maps them by default (no
 * Nokia / Siemens / Motorola option): arrows are the number keys 2/8/4/6, Return is 5, q and w
 * are the soft keys (-6, -7), e and r are * and #, a and z are -1 and -2.
 */
final class Keys {
    private Keys() {
    }

    /** Script key name (xdotool's names, as play.sh passes them) to key code. */
    static int code(String name) {
        switch (name) {
            case "Up": return Canvas.KEY_NUM2;
            case "Down": return Canvas.KEY_NUM8;
            case "Left": return Canvas.KEY_NUM4;
            case "Right": return Canvas.KEY_NUM6;
            case "Return": return Canvas.KEY_NUM5;
            case "q": return -6;
            case "w": return -7;
            case "e": return Canvas.KEY_STAR;
            case "r": return Canvas.KEY_POUND;
            case "a": return -1;
            case "z": return -2;
            default:
                if (name.length() == 1 && name.charAt(0) >= '0' && name.charAt(0) <= '9') {
                    return Canvas.KEY_NUM0 + (name.charAt(0) - '0');
                }
                throw new IllegalArgumentException("unknown key name " + name);
        }
    }

    /** A keyboard key (AWT key code) to a MIDP key code, or 0 if it has none. */
    static int fromAwt(int vk) {
        switch (vk) {
            case KeyEvent.VK_UP: return Canvas.KEY_NUM2;
            case KeyEvent.VK_DOWN: return Canvas.KEY_NUM8;
            case KeyEvent.VK_LEFT: return Canvas.KEY_NUM4;
            case KeyEvent.VK_RIGHT: return Canvas.KEY_NUM6;
            case KeyEvent.VK_ENTER: return Canvas.KEY_NUM5;
            case KeyEvent.VK_Q: return -6;
            case KeyEvent.VK_W: return -7;
            case KeyEvent.VK_E: return Canvas.KEY_STAR;
            case KeyEvent.VK_R: return Canvas.KEY_POUND;
            case KeyEvent.VK_A: return -1;
            case KeyEvent.VK_Z: return -2;
            default:
                if (vk >= KeyEvent.VK_0 && vk <= KeyEvent.VK_9) {
                    return Canvas.KEY_NUM0 + (vk - KeyEvent.VK_0);
                }
                if (vk >= KeyEvent.VK_NUMPAD0 && vk <= KeyEvent.VK_NUMPAD9) {
                    return Canvas.KEY_NUM0 + (vk - KeyEvent.VK_NUMPAD0);
                }
                return 0;
        }
    }
}
