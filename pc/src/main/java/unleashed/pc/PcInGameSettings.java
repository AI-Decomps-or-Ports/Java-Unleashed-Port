package unleashed.pc;

import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Prefs;
import unleashed.port.InGameSettings;

/**
 * SETTINGS IN GAME on a PC (game process): the game's OPTIONS page and QUICK OPTIONS read and write
 * the launcher's settings files ({@link PcPrefs}); the launcher reads them again when the game ends.
 * Music and effects volumes and PIXELS change at once. There is no TOUCH row, and the launcher's KEYS &amp;
 * BUTTONS screen can't be opened from the game (it is the launcher's, in the other process), so
 * the game's pages have no KEYS row.
 */
final class PcInGameSettings implements InGameSettings.Platform {
    /** The game window, once open: WIDESCREEN uses its monitor's shape. */
    static volatile GameWindow window;

    private final Prefs prefs;
    private final boolean hasJar;
    private final PcSfx sfx;

    PcInGameSettings(Prefs prefs, boolean hasJar, PcSfx sfx) {
        this.prefs = prefs;
        this.hasJar = hasJar;
        this.sfx = sfx;
    }

    /** Sets the switch and the platform from the launcher's settings (before the game starts). */
    static void apply(Prefs prefs, boolean hasJar, PcSfx sfx) {
        InGameSettings.enabled = PrefKeys.settingsInGame(prefs);
        InGameSettings.platform = new PcInGameSettings(prefs, hasJar, sfx);
    }

    @Override
    public String getString(String file, String key, String def) {
        return prefs.getString(file, key, def);
    }

    @Override
    public int getInt(String file, String key, int def) {
        return prefs.getInt(file, key, def);
    }

    @Override
    public void putString(String file, String key, String value) {
        prefs.putString(file, key, value);
    }

    @Override
    public void putInt(String file, String key, int value) {
        prefs.putInt(file, key, value);
    }

    @Override
    public boolean getBoolean(String file, String key, boolean def) {
        return prefs.getBoolean(file, key, def);
    }

    @Override
    public void putBoolean(String file, String key, boolean value) {
        prefs.putBoolean(file, key, value);
    }

    /** PIXELS: the game window draws the next frame that way. */
    @Override
    public boolean pixelsChanged() {
        GameWindow w = window;
        if (w == null) return false;
        w.pixelsChanged();
        return true;
    }

    @Override
    public boolean hasHdJar() {
        return hasJar;
    }

    /** As the launcher's WIDESCREEN: the width that fills the game window's monitor (the main one before it opens) at 220 lines. */
    @Override
    public int wideWidth() {
        try {
            GameWindow w = window;
            Rectangle b = w != null ? w.screenBounds() : null;
            if (b == null) {
                b = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice()
                        .getDefaultConfiguration().getBounds();
            }
            return PrefKeys.widescreenWidth(b.width, b.height);
        } catch (RuntimeException | LinkageError e) {
            return PrefKeys.widescreenWidth(16, 9);
        }
    }

    @Override
    public void musicVolumeChanged() {
        MidiPlayer.volumeChanged();
    }

    @Override
    public void effectsVolumeChanged(int percent) {
        if (sfx != null) sfx.setVolume(percent);
    }
}
