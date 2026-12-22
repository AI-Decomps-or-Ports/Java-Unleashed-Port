package unleashed.port;

/**
 * SETTINGS IN GAME (docs/GAME-CHANGES.md, "Settings in game"): the launcher switch that puts the
 * port's settings in the game's own menus (a new OPTIONS page and a restyled pause menu with QUICK
 * OPTIONS), and what the platform gives those menus. Off by default; off, the game's menus are the
 * original's.
 *
 * <p>The platform sets {@link #enabled} and {@link #platform} before {@link Port#start} (the
 * launcher's row MENUS: ORIGINAL / NEW, NEW = on; Android: OPTIONS, PC: SETTINGS, GAME; both store it as {@link #FILE_ENHANCE} /
 * {@link #KEY_ENABLED}). The desktop runner and other tests use the system property
 * {@code unleashed.ingame} ({@code on} / {@code off}).
 *
 * <p>The menus read and write the launcher's own settings through {@link Platform}, with the same
 * files, keys and values as the launcher (unleashed.launcher.PrefKeys; a test in the pc module
 * checks they are the same), so a change in one shows in the other.
 */
public final class InGameSettings {
    private InGameSettings() {
    }

    /** The switch: the game's menus show the port's settings. */
    public static volatile boolean enabled;

    /** Where the settings are stored, and the platform's actions; null: the menus show nothing that needs it. */
    public static volatile Platform platform;

    // ---- the settings' files and keys (the same as unleashed.launcher.PrefKeys) ----

    public static final String FILE_ENHANCE = "enhance", KEY_ENABLED = "settings_in_game";
    /** RING LOSS and DROWN WARNING ({@link GameOptions}): ints 0 / 1 in {@link #FILE_ENHANCE}. */
    public static final String KEY_RING_SCATTER = "ring_scatter", KEY_DROWN_WARNING = "drown_warning";
    public static final String FILE_EXTRAS = "extras", KEY_MUSIC_VOLUME = "music_volume", KEY_SFX_VOLUME = "sfx_volume";
    public static final int DEFAULT_MUSIC_VOLUME = 100, DEFAULT_SFX_VOLUME = 70;
    public static final String FILE_ART = "art", KEY_ART = "art", KEY_HUD = "hud", CLASSIC = "classic", MOBILE = "mobile";
    /** BACKGROUND SCROLL ({@link GameOptions#backgroundParallax}): int 0 ORIGINAL / 1 PARALLAX in {@link #FILE_ART}. */
    public static final String KEY_BG_SCROLL = "bg_scroll";
    public static final String FILE_DISPLAY = "display", KEY_WIDTH = "width";
    /**
     * PIXELS (a boolean in {@link #FILE_DISPLAY}: true WHOLE, false FILL, the default) and SCALING
     * (Android and PC: "sharp", the default, "upscale" or "smooth"; PIXELS is for a sharp picture only).
     */
    public static final String KEY_INTEGER_SCALE = "integer_scale", KEY_SCALING = "scaling",
            SCALING_UPSCALE = "upscale", SCALING_SOFT = "smooth";
    public static final int ORIGINAL_WIDTH = 176;
    public static final String FILE_GAMEPLAY = "gameplay", KEY_MODE = "mode", ADVANCE = "advance";

    /**
     * The platform's side: the settings store (the launcher's files) and what only the platform can
     * do. Called on the game's thread; a call must not block for long (a small file write is fine).
     */
    public interface Platform {
        String getString(String file, String key, String def);

        int getInt(String file, String key, int def);

        void putString(String file, String key, String value);

        void putInt(String file, String key, int value);

        /** A boolean setting (PIXELS). */
        boolean getBoolean(String file, String key, boolean def);

        void putBoolean(String file, String key, boolean value);

        /** True if the player's 240x320 jar is installed (ART and HUD can be MOBILE). */
        boolean hasHdJar();

        /** The game width SCREEN: WIDE stores: the width that fills this screen at 220 lines (176 to 528). */
        int wideWidth();

        /** True if the touch controls' layout editor can be opened from the game (Android, touch controls on). */
        default boolean canEditTouch() {
            return false;
        }

        /** Opens the touch controls' layout editor (the game pauses while it is open). */
        default void editTouch() {
        }

        /**
         * PIXELS changed: true if the picture takes it at once; false if it applies when the game
         * starts again.
         */
        default boolean pixelsChanged() {
            return false;
        }

        /** {@link Extras#musicVolume} changed: playing music takes the new volume. */
        default void musicVolumeChanged() {
        }

        /** The effects volume (percent) changed: the port's sound effects take it. */
        default void effectsVolumeChanged(int percent) {
        }
    }

    /** "on" / "true" switches the menus on, "off" / "false" off; anything else changes nothing. */
    public static void configure(String value) {
        if (value == null) {
            return;
        }
        String v = value.trim();
        if (v.equals("on") || v.equals("true")) {
            enabled = true;
        } else if (v.equals("off") || v.equals("false")) {
            enabled = false;
        }
    }

    static {
        try {
            configure(System.getProperty("unleashed.ingame"));
        } catch (SecurityException ignored) {
            // no system properties here
        }
    }
}
