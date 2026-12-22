package unleashed.android.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.KeyEvent;
import unleashed.android.Settings;
import unleashed.android.input.KeyMap;
import unleashed.launcher.BindTabs;

/**
 * OPTIONS > CONTROLLER's view of the controller buttons in the app's {@link KeyMap} (SharedPreferences
 * "input" / "keymap", read by the game screen when it starts): each of the page's button names is one
 * Android key code. The D-pad's codes are also the keyboard's arrow keys (Android sends both the same).
 * Every change is written at once; RESET puts back only the controller's codes.
 */
final class AndroidPadBinds implements BindTabs.PadBinds {
    /** The page's buttons ({@link BindTabs#PAD}) and their Android key codes. */
    static final int[] CODES = {KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X,
        KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_L2,
        KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT,
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT};

    private final Context context;
    private KeyMap map;
    private String read;

    AndroidPadBinds(Context context) {
        this.context = context;
    }

    private SharedPreferences prefs() {
        return context.getSharedPreferences(Settings.INPUT, Context.MODE_PRIVATE);
    }

    /** The map as saved now (read again when the saved form changed). */
    KeyMap map() {
        String s = prefs().getString(KeyMap.PREF_KEY, null);
        if (map == null || (s == null ? read != null : !s.equals(read))) {
            map = KeyMap.parse(s);
            read = s;
        }
        return map;
    }

    /** The page's button name for an Android key code, or null for a key that isn't one of them. */
    static String button(int keyCode) {
        for (int i = 0; i < CODES.length; i++) if (CODES[i] == keyCode) return BindTabs.PAD[i];
        return null;
    }

    static int code(String button) {
        for (int i = 0; i < CODES.length; i++) if (BindTabs.PAD[i].equals(button)) return CODES[i];
        return 0;
    }

    @Override
    public int get(String button) {
        int c = code(button);
        return c == 0 ? 0 : map().get(c);
    }

    @Override
    public void put(String button, int midp) {
        int c = code(button);
        if (c == 0) return;
        KeyMap m = new KeyMap(map());
        m.put(c, midp);
        save(m);
    }

    @Override
    public void reset() {
        KeyMap m = new KeyMap(map()), d = KeyMap.defaults();
        for (int c : CODES) m.put(c, d.get(c));
        save(m);
    }

    private void save(KeyMap m) {
        String s = m.serialize();
        prefs().edit().putString(KeyMap.PREF_KEY, s).commit();
        map = m;
        read = s;
    }
}
