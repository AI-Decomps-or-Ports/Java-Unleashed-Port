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

    @Override public String getString(String file, String key, String def) { return p(file).getString(key, def); }
    @Override public int getInt(String file, String key, int def) { return p(file).getInt(key, def); }
    @Override public boolean getBoolean(String file, String key, boolean def) { return p(file).getBoolean(key, def); }
    @Override public boolean contains(String file, String key) { return p(file).contains(key); }
    @Override public boolean putString(String file, String key, String value) { return p(file).edit().putString(key, value).commit(); }
    @Override public boolean putInt(String file, String key, int value) { return p(file).edit().putInt(key, value).commit(); }
    @Override public boolean putBoolean(String file, String key, boolean value) { return p(file).edit().putBoolean(key, value).commit(); }
    @Override public boolean remove(String file, String key) { return p(file).edit().remove(key).commit(); }
}
