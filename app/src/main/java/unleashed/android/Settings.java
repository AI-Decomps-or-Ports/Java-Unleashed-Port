package unleashed.android;

import android.content.Context;
import android.content.SharedPreferences;

import unleashed.android.input.KeyMap;

/**
 * The settings the game screen reads, as the launcher's Options screen writes them
 * (SharedPreferences file, key, default):
 * <ul>
 *   <li>"display" "width" int [176]: screen width the game gets (height stays 220).</li>
 *   <li>"display" "scaling" "sharp" | "upscale" | "smooth" ["sharp"]: nearest neighbour; "Smooth" (a
 *       pixel-art upscaler, {@link unleashed.launcher.PixelScaler}, then bilinear); or "Soft" (bilinear only).</li>
 *   <li>"display" "integer_scale" boolean [false]: sharp mode only, whole-number scale.</li>
 *   <li>"input" "touch" "auto" | "on" | "off" ["auto": only without a controller/keyboard].</li>
 *   <li>"input" "touch_opacity" int 0..100 [70]; "input" "vibrate" boolean [true].</li>
 *   <li>"input" "touch_style" "classic" | "round" ["classic"]: pixel-art controls, or a ring D-pad
 *       and round bubble buttons.</li>
 *   <li>"input" "keymap" string [defaults]: {@link KeyMap#serialize()}.</li>
 *   <li>"enhance" "fast_spin_dash" boolean [false]: the spin dash released after a longer charge
 *       goes faster (game/Enhancements).</li>
 *   <li>"enhance" "ring_scatter" int 0 | 1 [0]: RING LOSS: SCATTER (unleashed.port.GameOptions).</li>
 *   <li>"enhance" "drown_warning" int 0 | 1 [0]: DROWN WARNING: ON (unleashed.port.GameOptions).</li>
 *   <li>"display" "menu_background", "menu_stage", "menu_stage_style", "menu_split_line", "menu_effects"
 *       strings [none: the original menus]: MENU BACKGROUND and MENU EFFECTS (tab MENUS,
 *       unleashed.port.MenuLook).</li>
 * </ul>
 */
public final class Settings {
    public static final String DISPLAY = "display";
    public static final String INPUT = "input";
    public static final String ENHANCE = "enhance";

    public static final String KEY_WIDTH = "width";
    /** "display" "fps" int [60]: 0 = the original 16 fps, otherwise 60 or 120 (smooth, interpolated). */
    public static final String KEY_FPS = "fps";
    public static final String KEY_SCALING = "scaling";
    public static final String KEY_INTEGER_SCALE = "integer_scale";
    public static final String KEY_FAST_SPIN_DASH = "fast_spin_dash";
    /** The launcher's RING LOSS and DROWN WARNING rows (unleashed.launcher.PrefKeys), ints 0 / 1. */
    public static final String KEY_RING_SCATTER = "ring_scatter", KEY_DROWN_WARNING = "drown_warning";
    public static final String KEY_TOUCH = "touch";
    public static final String KEY_TOUCH_OPACITY = "touch_opacity";
    public static final String KEY_VIBRATE = "vibrate";
    public static final String KEY_TOUCH_STYLE = "touch_style";
    /** BUTTON PROMPTS (boolean, default true: YOUR CONTROLS) and BUTTON STYLE ("auto" | "xbox" | "playstation"), unleashed.launcher.PrefKeys. */
    public static final String KEY_PROMPTS = "prompts", KEY_BUTTON_STYLE = "button_style";

    public static final int DEFAULT_WIDTH = 176;
    public static final int MIN_WIDTH = 176;
    public static final int MAX_WIDTH = 528;
    public static final int HEIGHT = 220;

    public static final String SCALING_SHARP = "sharp";
    /** Bilinear only (shown as "Soft"). */
    public static final String SCALING_SMOOTH = "smooth";
    /** Pixel-art upscaler then bilinear (shown as "Smooth"). */
    public static final String SCALING_UPSCALE = "upscale";

    public static final String TOUCH_STYLE_CLASSIC = "classic";
    public static final String TOUCH_STYLE_ROUND = "round";

    public static final String TOUCH_AUTO = "auto";
    public static final String TOUCH_ON = "on";
    public static final String TOUCH_OFF = "off";

    public final int width;
    public final int fps;
    /** Filtered scaling (Soft or Smooth); false for sharp pixels. */
    public final boolean smooth;
    /** Smooth: the pixel-art upscaler before the bilinear scaling. */
    public final boolean upscale;
    public final boolean integerScale;
    public final String touch;
    public final int touchOpacity;
    public final boolean vibrate;
    /** Touch style Round (else Classic). */
    public final boolean touchRound;
    public final KeyMap keyMap;
    /** BUTTON PROMPTS: YOUR CONTROLS (else ORIGINAL, the phone's key numbers). */
    public final boolean prompts;
    /** BUTTON STYLE: "auto", "xbox" or "playstation". */
    public final String buttonStyle;
    /** Enhancement: faster spin dash (off = the original). */
    public final boolean fastSpinDash;
    /** RING LOSS: SCATTER (off = the original's one ring). */
    public final boolean ringScatter;
    /** DROWN WARNING: ON. */
    public final boolean drownWarning;
    /** MENU BACKGROUND, MENU STAGE, its style, SPLIT LINE, MENU EFFECTS as stored (null: the default). */
    public final String menuBackground, menuStage, menuStageStyle, menuSplitLine, menuEffects;

    private Settings(Context c) {
        SharedPreferences d = c.getSharedPreferences(DISPLAY, Context.MODE_PRIVATE);
        SharedPreferences in = c.getSharedPreferences(INPUT, Context.MODE_PRIVATE);
        width = clampWidth(d.getInt(KEY_WIDTH, DEFAULT_WIDTH));
        int f = d.getInt(KEY_FPS, 60);
        fps = f <= 0 ? 0 : f >= 100 ? 120 : 60;
        String scaling = d.getString(KEY_SCALING, SCALING_SHARP);
        upscale = SCALING_UPSCALE.equals(scaling);
        smooth = upscale || SCALING_SMOOTH.equals(scaling);
        integerScale = d.getBoolean(KEY_INTEGER_SCALE, false);
        String t = in.getString(KEY_TOUCH, TOUCH_AUTO);
        touch = TOUCH_ON.equals(t) || TOUCH_OFF.equals(t) ? t : TOUCH_AUTO;
        touchOpacity = Math.max(0, Math.min(100, in.getInt(KEY_TOUCH_OPACITY, 70)));
        vibrate = in.getBoolean(KEY_VIBRATE, true);
        touchRound = TOUCH_STYLE_ROUND.equals(in.getString(KEY_TOUCH_STYLE, TOUCH_STYLE_CLASSIC));
        keyMap = KeyMap.parse(in.getString(KeyMap.PREF_KEY, null));
        prompts = in.getBoolean(KEY_PROMPTS, true);
        buttonStyle = in.getString(KEY_BUTTON_STYLE, "auto");
        SharedPreferences e = c.getSharedPreferences(ENHANCE, Context.MODE_PRIVATE);
        fastSpinDash = e.getBoolean(KEY_FAST_SPIN_DASH, false);
        ringScatter = e.getInt(KEY_RING_SCATTER, 0) != 0;
        drownWarning = e.getInt(KEY_DROWN_WARNING, 0) != 0;
        menuBackground = d.getString(unleashed.port.MenuLook.KEY_BACKGROUND, null);
        menuStage = d.getString(unleashed.port.MenuLook.KEY_STAGE, null);
        menuStageStyle = d.getString(unleashed.port.MenuLook.KEY_STAGE_STYLE, null);
        menuSplitLine = d.getString(unleashed.port.MenuLook.KEY_SPLIT_LINE, null);
        menuEffects = d.getString(unleashed.port.MenuLook.KEY_EFFECTS, null);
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
