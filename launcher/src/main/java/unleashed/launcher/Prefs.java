package unleashed.launcher;

/**
 * The launcher's settings, in named files with typed keys: the same files, keys and defaults as the
 * Android app's SharedPreferences ("display", "input", "launcher", "enhance", "art", "gameplay",
 * "extras"; see {@link PrefKeys}). Android backs it with SharedPreferences, the PC with small
 * properties files in the per-user settings folder. A write is saved at once (the game runs in its
 * own process and reads the files when it starts); it returns false if it could not be saved.
 */
public interface Prefs {
    String getString(String file, String key, String def);

    int getInt(String file, String key, int def);

    boolean getBoolean(String file, String key, boolean def);

    boolean contains(String file, String key);

    boolean putString(String file, String key, String value);

    boolean putInt(String file, String key, int value);

    boolean putBoolean(String file, String key, boolean value);

    boolean remove(String file, String key);
}
