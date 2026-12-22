package unleashed.android.touch;

import android.content.Context;
import android.content.SharedPreferences;

import unleashed.android.Settings;

/**
 * The two touch layouts (docs/KEYS.md, "Touch layouts"): one for the day stages (Sonic: D-pad, JUMP, BOOST, PAUSE, OK)
 * and one for the Werehog stages (D-pad, JUMP, attack, his up-left / up-right jumps 1 and 3, PAUSE, OK),
 * each with its own saved places and sizes ({@link TouchLayout}). The game picks the layout by what is
 * played ({@code unleashed.port.TouchHints.werehogInPlay}).
 *
 * <p>Saved in SharedPreferences "input": the day layout under {@link #DAY_KEY} (the key the single
 * layout always had, so a player's layout becomes their day layout), the Werehog's under
 * {@link #WEREHOG_KEY}. A Werehog layout never saved starts from the day one (the same places, his
 * buttons where they were); once the day layout changes, the Werehog's keeps what it had. After a
 * RESET of the Werehog layout it is {@link #DEFAULTS}: its own first places, not the day layout's.
 * Plain rules here are unit-tested; how the buttons look (BUTTON PROMPTS faces) is drawn elsewhere.
 */
public final class TouchLayouts {
    public static final String DAY_KEY = TouchLayout.PREF_KEY;
    public static final String WEREHOG_KEY = "touch_layout_werehog";
    /** The Werehog layout's value meaning "its own defaults". */
    public static final String DEFAULTS = "defaults";

    private TouchLayouts() {}

    /** The preference key of a layout. */
    public static String key(boolean werehog) {
        return werehog ? WEREHOG_KEY : DAY_KEY;
    }

    /**
     * The saved form a layout is read from ({@link TouchLayout#parse}), from the two stored values;
     * null means the defaults.
     */
    public static String source(String day, String werehog, boolean forWerehog) {
        if (!forWerehog) return day;
        if (werehog == null) return day; // never saved: starts from the day layout
        return DEFAULTS.equals(werehog) ? null : werehog;
    }

    /** True if layout {@code werehog} has control {@code c}: the day stages have no 1 and 3. */
    public static boolean has(TouchControl c, boolean werehog) {
        return werehog || !c.werehogOnly;
    }

    /** The layout's saved form as read now (null: the defaults). */
    public static String saved(Context c, boolean werehog) {
        SharedPreferences p = c.getSharedPreferences(Settings.INPUT, Context.MODE_PRIVATE);
        return source(p.getString(DAY_KEY, null), p.getString(WEREHOG_KEY, null), werehog);
    }

    /**
     * Stores layout {@code layout} (null: the defaults) as the Werehog's or the day one. Changing the
     * day layout first gives a Werehog layout that was never saved the places it had until now.
     */
    public static boolean store(SharedPreferences p, boolean werehog, String layout) {
        SharedPreferences.Editor e = p.edit();
        String day = p.getString(DAY_KEY, null);
        if (!werehog && !p.contains(WEREHOG_KEY)) e.putString(WEREHOG_KEY, day == null ? DEFAULTS : day);
        if (werehog) e.putString(WEREHOG_KEY, layout == null ? DEFAULTS : layout);
        else if (layout == null) e.remove(DAY_KEY);
        else e.putString(DAY_KEY, layout);
        return e.commit();
    }

    /** The stored value the game screen should take after an edit ({@link #source} of it). */
    public static String storedValue(SharedPreferences p, boolean werehog) {
        return p.getString(key(werehog), null);
    }
}
