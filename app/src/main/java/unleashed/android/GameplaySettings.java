package unleashed.android;

import android.content.Context;
import android.content.SharedPreferences;

import unleashed.port.Gameplay;

/**
 * The gameplay switch (docs/ADVANCE.md), in its own SharedPreferences file "gameplay":
 * "mode" "advance" | "classic" [the app's default: BuildConfig.DEFAULT_ADVANCE, set per flavor]: the day stages on the Advance engine, or everything on
 * the original code. Set on the launcher's OPTIONS screen (left soft key), handed to the game in
 * {@link Gameplay#advance} before it starts. The game screen runs in its own process, so the
 * launcher writes with commit().
 */
public final class GameplaySettings {
    public static final String FILE = "gameplay";
    public static final String KEY_MODE = "mode";
    public static final String ADVANCE = "advance";
    public static final String CLASSIC = "classic";

    public final boolean advance;

    GameplaySettings(SharedPreferences p) {
        advance = ADVANCE.equals(p.getString(KEY_MODE, BuildConfig.DEFAULT_ADVANCE ? ADVANCE : CLASSIC));
    }

    public static GameplaySettings load(Context c) {
        return new GameplaySettings(prefs(c));
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    /** Flips Advance / Classic and saves it. Returns the new mode. */
    public static boolean toggle(Context c) {
        boolean advance = !load(c).advance;
        prefs(c).edit().putString(KEY_MODE, advance ? ADVANCE : CLASSIC).commit();
        return advance;
    }

    /** The soft key label for the launcher. */
    public static String label(Context c) {
        return load(c).advance ? "GAMEPLAY: ADVANCE" : "GAMEPLAY: CLASSIC";
    }

    public void apply() {
        Gameplay.advance = advance;
    }
}
