package unleashed.android;

import android.content.Context;
import android.content.SharedPreferences;

import unleashed.android.input.KeyMap;

/**
 * The settings the game screen reads, as the launcher's Options screen writes them
 * (SharedPreferences file, key, default):
 * <ul>
 *   <li>"display" "width" int [176]: screen width the game gets (height stays 220).</li>
 *   <li>"display" "scaling" "sharp" | "smooth" ["sharp"]: nearest neighbour or bilinear.</li>
 *   <li>"display" "integer_scale" boolean [false]: sharp mode only, whole-number scale.</li>
 *   <li>"input" "touch" "auto" | "on" | "off" ["auto": only without a controller/keyboard].</li>
 *   <li>"input" "touch_opacity" int 0..100 [70]; "input" "vibrate" boolean [true].</li>
 *   <li>"input" "keymap" string [defaults]: {@link KeyMap#serialize()}.</li>
 * </ul>
 */
public final class Settings {
    public static final String DISPLAY = "display";
    public static final String INPUT = "input";

    public static final String KEY_WIDTH = "width";
    /** "display" "fps" int [60]: 0 = the original 16 fps, otherwise 60 or 120 (smooth, interpolated). */
    public static final String KEY_FPS = "fps";
    public static final String KEY_SCALING = "scaling";
    public static final String KEY_INTEGER_SCALE = "integer_scale";
    public static final String KEY_TOUCH = "touch";
    public static final String KEY_TOUCH_OPACITY = "touch_opacity";
    public static final String KEY_VIBRATE = "vibrate";

    public static final int DEFAULT_WIDTH = 176;
    public static final int MIN_WIDTH = 176;
    public static final int MAX_WIDTH = 528;
    public static final int HEIGHT = 220;

    public static final String SCALING_SHARP = "sharp";
    public static final String SCALING_SMOOTH = "smooth";

    public static final String TOUCH_AUTO = "auto";
    public static final String TOUCH_ON = "on";
    public static final String TOUCH_OFF = "off";

    public final int width;
    public final int fps;
    public final boolean smooth;
    public final boolean integerScale;
    public final String touch;
    public final int touchOpacity;
    public final boolean vibrate;
    public final KeyMap keyMap;

    private Settings(Context c) {
        SharedPreferences d = c.getSharedPreferences(DISPLAY, Context.MODE_PRIVATE);
        SharedPreferences in = c.getSharedPreferences(INPUT, Context.MODE_PRIVATE);
        width = clampWidth(d.getInt(KEY_WIDTH, DEFAULT_WIDTH));
        int f = d.getInt(KEY_FPS, 60);
        fps = f <= 0 ? 0 : f >= 100 ? 120 : 60;
        smooth = SCALING_SMOOTH.equals(d.getString(KEY_SCALING, SCALING_SHARP));
        integerScale = d.getBoolean(KEY_INTEGER_SCALE, false);
        String t = in.getString(KEY_TOUCH, TOUCH_AUTO);
        touch = TOUCH_ON.equals(t) || TOUCH_OFF.equals(t) ? t : TOUCH_AUTO;
        touchOpacity = Math.max(0, Math.min(100, in.getInt(KEY_TOUCH_OPACITY, 70)));
        vibrate = in.getBoolean(KEY_VIBRATE, true);
        keyMap = KeyMap.parse(in.getString(KeyMap.PREF_KEY, null));
    }

    public static Settings load(Context c) {
        return new Settings(c);
    }

    /** Widths outside what the game can use fall back into range (wider than 21:9 is capped). */
    static int clampWidth(int w) {
        if (w < MIN_WIDTH) {
            return DEFAULT_WIDTH;
        }
        return Math.min(w, MAX_WIDTH);
    }
}
