package unleashed.android;

import android.app.Activity;
import android.content.Context;
import android.graphics.Point;
import unleashed.launcher.PrefKeys;
import unleashed.port.InGameSettings;

/**
 * SETTINGS IN GAME on Android (game screen's process): the game's OPTIONS page and QUICK OPTIONS
 * read and write the launcher's SharedPreferences files (with commit(), as the launcher does); the
 * launcher reads them again when it comes back (LauncherView.reloadGameSettings). Music and effects
 * volumes and PIXELS change at once; TOUCH opens the touch controls' layout editor (when they are on).
 */
final class InGameSettingsStore implements InGameSettings.Platform {
    private final Context app;
    private final AndroidHost host;
    private final boolean hasJar;

    private InGameSettingsStore(Context app, AndroidHost host, boolean hasJar) {
        this.app = app;
        this.host = host;
        this.hasJar = hasJar;
    }

    /** Sets the switch and the platform from the launcher's settings (before the game starts). */
    static void apply(Activity a, AndroidHost host) {
        InGameSettings.enabled = a.getSharedPreferences(PrefKeys.ENHANCE, Context.MODE_PRIVATE)
                .getBoolean(PrefKeys.SETTINGS_IN_GAME, false);
        InGameSettings.platform = new InGameSettingsStore(a.getApplicationContext(), host, ArtSettings.hasJar(a));
    }

    private android.content.SharedPreferences p(String file) {
        return app.getSharedPreferences(file, Context.MODE_PRIVATE);
    }

    @Override
    public String getString(String file, String key, String def) {
        return p(file).getString(key, def);
    }

    @Override
    public int getInt(String file, String key, int def) {
        return p(file).getInt(key, def);
    }

    @Override
    public void putString(String file, String key, String value) {
        p(file).edit().putString(key, value).commit();
    }

    @Override
    public void putInt(String file, String key, int value) {
        p(file).edit().putInt(key, value).commit();
    }

    @Override
    public boolean getBoolean(String file, String key, boolean def) {
        return p(file).getBoolean(key, def);
    }

    @Override
    public void putBoolean(String file, String key, boolean value) {
        p(file).edit().putBoolean(key, value).commit();
    }

    @Override
    public boolean hasHdJar() {
        return hasJar;
    }

    /** As the launcher's WIDESCREEN: the width that fills this screen (landscape) at 220 lines. */
    @Override
    public int wideWidth() {
        Activity a = host.activity();
        Point size = new Point();
        if (a != null) {
            a.getWindowManager().getDefaultDisplay().getRealSize(size);
        }
        int w = Math.max(size.x, size.y), h = Math.min(size.x, size.y);
        return w > 0 && h > 0 ? PrefKeys.widescreenWidth(w, h) : PrefKeys.widescreenWidth(16, 9);
    }

    @Override
    public boolean canEditTouch() {
        Activity a = host.activity();
        return a instanceof GameActivity && ((GameActivity) a).canEditTouchLayout();
    }

    @Override
    public void editTouch() {
        Activity a = host.activity();
        if (a instanceof GameActivity) {
            ((GameActivity) a).editTouchLayout();
        }
    }

    /** PIXELS: the game view takes it at once. */
    @Override
    public boolean pixelsChanged() {
        Activity a = host.activity();
        if (a instanceof GameActivity) {
            ((GameActivity) a).pixelsChanged();
            return true;
        }
        return false;
    }

    @Override
    public void musicVolumeChanged() {
        host.musicVolumeChanged();
    }

    @Override
    public void effectsVolumeChanged(int percent) {
        host.effectsVolumeChanged(percent);
    }
}
