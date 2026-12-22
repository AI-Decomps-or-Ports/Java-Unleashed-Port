package unleashed.launcher;

/**
 * The settings' files, keys and defaults, the same as the Android app's (unleashed.android.Settings,
 * ArtSettings, GameplaySettings, ExtrasSettings), so both platforms read and write the same names.
 * Platform-only keys are marked.
 */
public final class PrefKeys {
    private PrefKeys() {}

    // ---- "display" ----
    public static final String DISPLAY = "display";
    /** int [176]: the width the game draws (height stays 220); widescreen when above 176. */
    public static final String WIDTH = "width";
    /** int [60]: 0 = the original 16 fps, else 60 or 120 (in-between frames). */
    public static final String FPS = "fps";
    /** Android: "sharp" | "upscale" | "smooth". The PC is always sharp (no blur). */
    public static final String SCALING = "scaling";
    /** boolean: whole-number scale. PC default true (sharp whole pixels), Android default false. */
    public static final String INTEGER_SCALE = "integer_scale";
    /** PC: boolean [false]: borderless fullscreen (else a window). */
    public static final String FULLSCREEN = "fullscreen";
    public static final int DEFAULT_WIDTH = 176, MIN_WIDTH = 176, MAX_WIDTH = 528, HEIGHT = 220;

    // ---- "input" ----
    public static final String INPUT = "input";
    /** Android: touch controls "auto" | "on" | "off" and their look. */
    public static final String TOUCH = "touch", TOUCH_STYLE = "touch_style", TOUCH_OPACITY = "touch_opacity", VIBRATE = "vibrate";
    /** The key table, serialized by the platform's key map. */
    public static final String KEYMAP = "keymap";
    /** PC: boolean [true]: read game controllers. */
    public static final String GAMEPAD = "gamepad";
    /**
     * boolean [true]: BUTTON PROMPTS: YOUR CONTROLS (true: the game's texts name the player's own keys,
     * buttons or touch buttons, unleashed.port.KeyPrompts) or ORIGINAL (false: the phone's key numbers).
     */
    public static final String PROMPTS = "prompts";
    /** BUTTON STYLE of controller prompts: "auto" (from the controller used, the default), "xbox", "playstation". */
    public static final String BUTTON_STYLE = "button_style", STYLE_AUTO = "auto", STYLE_XBOX = "xbox",
            STYLE_PLAYSTATION = "playstation";
    public static final String PROMPTS_ON_TOAST = "BUTTON PROMPTS: YOUR CONTROLS",
            PROMPTS_ORIGINAL_TOAST = "BUTTON PROMPTS: ORIGINAL (THE PHONE'S KEY NUMBERS)";

    /** BUTTON PROMPTS: YOUR CONTROLS is chosen (the default). */
    public static boolean prompts(Prefs p) {
        return p.getBoolean(INPUT, PROMPTS, true);
    }

    /** BUTTON STYLE: "auto", "xbox" or "playstation" (anything else is auto). */
    public static String buttonStyle(Prefs p) {
        String s = p.getString(INPUT, BUTTON_STYLE, STYLE_AUTO);
        return STYLE_XBOX.equals(s) || STYLE_PLAYSTATION.equals(s) ? s : STYLE_AUTO;
    }

    /** The BUTTON STYLE after {@code s}: AUTO, XBOX, PLAYSTATION, AUTO ... */
    public static String nextButtonStyle(String s) {
        return STYLE_AUTO.equals(s) ? STYLE_XBOX : STYLE_XBOX.equals(s) ? STYLE_PLAYSTATION : STYLE_AUTO;
    }

    /** What BUTTON STYLE shows for {@code s}. */
    public static String buttonStyleLabel(String s) {
        return STYLE_XBOX.equals(s) ? "XBOX" : STYLE_PLAYSTATION.equals(s) ? "PLAYSTATION" : "AUTO";
    }

    // ---- "enhance" ----
    public static final String ENHANCE = "enhance";
    public static final String FAST_SPIN_DASH = "fast_spin_dash";
    /**
     * int [0]: RING LOSS (unleashed.port.GameOptions.ringScatter): 0 ONE RING, the 176x220 original's one
     * ring worth them all; 1 SCATTER, every ring on its own as the 240x320 build (Classic, VERSION: CLASSIC).
     * An int, not a boolean, so the game's OPTIONS page (InGameSettings.Platform: strings and ints) reads it too.
     */
    public static final String RING_SCATTER = "ring_scatter";
    /** int [0]: DROWN WARNING (unleashed.port.GameOptions.drownWarning): 1 = the air countdown above Sonic. */
    public static final String DROWN_WARNING = "drown_warning";
    /** What RING LOSS and DROWN WARNING say when they change (Android and PC). */
    public static final String RING_SCATTER_TOAST = "RING LOSS: EVERY RING FLIES OUT (CLASSIC VERSION)",
            RING_ONE_TOAST = "RING LOSS: ONE RING WORTH THEM ALL, AS THE 176x220 GAME",
            DROWN_WARNING_ON_TOAST = "DROWN WARNING: A COUNTDOWN ABOVE SONIC UNDER WATER";

    /** RING LOSS: SCATTER is chosen. */
    public static boolean ringScatter(Prefs p) {
        return p.getInt(ENHANCE, RING_SCATTER, 0) != 0;
    }

    /** DROWN WARNING: ON is chosen. */
    public static boolean drownWarning(Prefs p) {
        return p.getInt(ENHANCE, DROWN_WARNING, 0) != 0;
    }
    /**
     * boolean [false]: the launcher's MENUS row (ORIGINAL / NEW): NEW puts the port's settings in the
     * game's own OPTIONS and pause menus, in their new style ("settings in game").
     */
    public static final String SETTINGS_IN_GAME = "settings_in_game";
    /** What MENUS says when it changes (Android and PC). */
    public static final String MENUS_NEW_TOAST = "MENUS: NEW - OPTIONS AND PAUSE IN THE NEW STYLE",
            MENUS_ORIGINAL_TOAST = "MENUS: ORIGINAL - AS THE JAVA GAME";

    // ---- "launcher" ----
    public static final String LAUNCHER = "launcher";
    /** boolean [true]: the title music in the launcher. */
    public static final String MUSIC = "music";
    /** boolean: the AI notice was read (versioned: a changed notice is shown again). */
    public static final String AI_ACKNOWLEDGED = "ai_disclosure_acknowledged_v1";

    // ---- "art" (VERSION: CLASSIC / MOBILE, and the HUD) ----
    /**
     * VERSION (players see this name; it was called ART before 0.3.0, and the file and key keep that
     * name so saved settings carry over): "classic" the 176x220 v1.2.9 look (default), "mobile" the
     * 240x320 v1.2.5 look from the player's own 240x320 jar.
     */
    public static final String ART = "art";
    public static final String KEY_ART = "art", KEY_HUD = "hud";
    public static final String CLASSIC = "classic", MOBILE = "mobile";
    /** What VERSION says when it changes (Android and PC). */
    public static final String VERSION_MOBILE_TOAST = "VERSION: MOBILE (240x320)",
            VERSION_CLASSIC_TOAST = "VERSION: CLASSIC (176x220)";

    // ---- "gameplay" ----
    public static final String GAMEPLAY = "gameplay";
    public static final String MODE = "mode";
    public static final String ADVANCE = "advance";

    // ---- "extras" (docs/EXTRAS.md) ----
    public static final String EXTRAS = "extras";
    public static final String SKIP_NIGHT = "skip_night", UNLOCK_ALL = "unlock_all", SFX = "sfx",
            SFX_VOLUME = "sfx_volume", MUSIC_VOLUME = "music_volume", AURA = "aura",
            QUICK_RESTART = "quick_restart", BEST_TIME = "best_time", GHOST = "ghost",
            LAUNCHER_TRACK = "launcher_track";
    /**
     * The 240x320 build's extra stages (docs/STAGES125.md): "stages125" Mazuri act 1, "chunnan3" Chun-Nan
     * act 3; both off by default, and both need the player's 240x320 jar and VERSION: MOBILE. On the
     * launcher they are the 240x320 STAGES rows next to VERSION.
     */
    public static final String STAGES125 = "stages125", CHUNNAN3 = "chunnan3";
    /**
     * MUSIC SOUND, the synthesizer the game's MIDI music plays with: "phone" (the default: Android's own
     * MIDI synthesizer, Sonivox EAS, closest to the 2009 phones) or "pc" (Java's Gervill, the PC
     * version's sound). Shown where the platform has both ({@link Platform#musicSounds}).
     */
    public static final String MUSIC_SOUND = "music_sound", SOUND_PHONE = "phone", SOUND_PC = "pc";
    public static final String MUSIC_SOUND_PHONE_TOAST = "MUSIC SOUND: PHONE (ANDROID'S MIDI SYNTH)",
            MUSIC_SOUND_PC_TOAST = "MUSIC SOUND: PC (JAVA'S MIDI SYNTH)";
    public static final int DEFAULT_SFX_VOLUME = 70, DEFAULT_MUSIC_VOLUME = 100;

    /** The game's sounds (pack "3", entries 0 to 9), named after what plays them. */
    public static final String[] TRACKS = {
        "TITLE", "MENU OK", "LEVEL CLEAR", "LEVEL FAILED", "BOSS", "SPAGONIA", "APOTOS", "CHUN-NAN",
        "NIGHT STAGES", "FINAL BOSS",
    };
    /** What each track is, for the sound test. */
    public static final String[] TRACK_INFO = {
        "Title screen and menus", "Menu confirm jingle", "Stage clear jingle", "Stage failed jingle",
        "Apotos boss, and big enemies", "Spagonia act 1", "Apotos acts 1 and 2", "Chun-Nan act 1",
        "Werehog stages", "Spagonia boss (the last stage)",
    };
    /** The tracks the launcher can play, in the order the setting cycles through them. */
    public static final int[] LAUNCHER_TRACKS = {0, 7, 6, 5, 8, 4, 9};

    /** The tracks that loop as music (the others are short jingles). */
    public static boolean isMusic(int track) {
        return track == 0 || track >= 4 && track <= 9;
    }

    /** A track the launcher can play; anything else is the title music. */
    public static int validLauncherTrack(int t) {
        for (int x : LAUNCHER_TRACKS) if (x == t) return t;
        return 0;
    }

    public static int nextLauncherTrack(int t) {
        for (int i = 0; i < LAUNCHER_TRACKS.length; i++) {
            if (LAUNCHER_TRACKS[i] == t) return LAUNCHER_TRACKS[(i + 1) % LAUNCHER_TRACKS.length];
        }
        return LAUNCHER_TRACKS[0];
    }

    /** The next step of a volume setting: up by 10, then back to 0 after 100. */
    public static int nextVolume(int v) {
        return v >= 100 ? 0 : Math.min(100, (v / 10 + 1) * 10);
    }

    public static int clampPercent(int v) {
        return Math.max(0, Math.min(100, v));
    }

    /** Widths outside what the game can use fall back into range. */
    public static int clampWidth(int w) {
        return w < MIN_WIDTH ? DEFAULT_WIDTH : Math.min(w, MAX_WIDTH);
    }

    /** The game width for a screen of this aspect (even, 176 to 528), as the Android launcher picks it. */
    public static int widescreenWidth(int screenW, int screenH) {
        float aspect = screenW / (float) Math.max(1, screenH);
        int w = Math.round(220 * aspect) & ~1;
        return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, w));
    }

    // ---- VERSION and HUD, as ArtSettings reads them ----

    /** VERSION: MOBILE (only with the 240x320 jar). */
    public static boolean mobileArt(Prefs p, boolean hasJar) {
        return hasJar && MOBILE.equals(p.getString(ART, KEY_ART, CLASSIC));
    }

    /** HUD: MOBILE (only with the jar; follows the art until chosen). */
    public static boolean mobileHud(Prefs p, boolean hasJar) {
        if (!hasJar) return false;
        String hud = p.getString(ART, KEY_HUD, null);
        return hud == null ? mobileArt(p, true) : MOBILE.equals(hud);
    }

    /** MUSIC SOUND: PC (else PHONE, the default). */
    public static boolean pcMusicSound(Prefs p) {
        return SOUND_PC.equals(p.getString(EXTRAS, MUSIC_SOUND, SOUND_PHONE));
    }

    /** MENUS: NEW (settings in game); off by default: the game's menus are the original's. */
    public static boolean settingsInGame(Prefs p) {
        return p.getBoolean(ENHANCE, SETTINGS_IN_GAME, false);
    }

    /** Gameplay: Advance (else Classic, the original). Default Classic. */
    public static boolean advance(Prefs p) {
        return ADVANCE.equals(p.getString(GAMEPLAY, MODE, CLASSIC));
    }
}
