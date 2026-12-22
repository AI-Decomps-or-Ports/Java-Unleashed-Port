package unleashed.android.launcher;

import android.content.Context;
import unleashed.launcher.Prefs;

/**
 * The shared launcher's {@link Prefs} over the app's SharedPreferences files ("display", "input",
 * "launcher", ...). Every write uses commit(): the game screen runs in its own process and reads the
 * files when it starts.
 */
final class SharedPrefs implements Prefs {
    private final Context context;

    SharedPrefs(Context context) {
        this.context = context;
    }

    private android.content.SharedPreferences p(String file) {
        return context.getSharedPreferences(file, Context.MODE_PRIVATE);
    }

    /** The files the game screen can write (SETTINGS IN GAME): read again when the launcher comes back. */
    static final String[] GAME_WRITES = {
        unleashed.launcher.PrefKeys.EXTRAS, unleashed.launcher.PrefKeys.ART, unleashed.launcher.PrefKeys.DISPLAY,
        unleashed.launcher.PrefKeys.GAMEPLAY,
    };

    /**
     * Reads {@code files} again if another process (the game screen) changed them since they were
     * read here: this process keeps each file in memory, so without this the launcher would show,
     * and later write back, the old values.
     */
    @SuppressWarnings("deprecation") // MODE_MULTI_PROCESS: still the platform's way to ask for that check
    void reload(String... files) {
        for (String f : files) {
            context.getSharedPreferences(f, Context.MODE_MULTI_PROCESS);
        }
    }

    @Override public String getString(String file, String key, String def) { return p(file).getString(key, def); }
    @Override public int getInt(String file, String key, int def) { return p(file).getInt(key, def); }
    @Override public boolean getBoolean(String file, String key, boolean def) { return p(file).getBoolean(key, def); }
    @Override public boolean contains(String file, String key) { return p(file).contains(key); }
    @Override public boolean putString(String file, String key, String value) { return p(file).edit().putString(key, value).commit(); }
    @Override public boolean putInt(String file, String key, int value) { return p(file).edit().putInt(key, value).commit(); }
    @Override public boolean putBoolean(String file, String key, boolean value) { return p(file).edit().putBoolean(key, value).commit(); }
    @Override public boolean remove(String file, String key) { return p(file).edit().remove(key).commit(); }
}
