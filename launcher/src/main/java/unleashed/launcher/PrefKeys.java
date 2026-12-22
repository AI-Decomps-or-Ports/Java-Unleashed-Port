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
    /**
     * SCALING, Android and PC: "sharp" (SHARP PIXELS, the default) | "upscale" (SMOOTH) | "smooth"
     * (SOFT). The MOBILE art and HUD are always sharp ({@link #sharpPicture}).
     */
    public static final String SCALING = "scaling";
    /**
     * boolean [false]: PIXELS: WHOLE (true: the largest whole-number scale that fits, black around it)
     * or FILL (the picture as big as the screen). FILL by default on both platforms. Only for a sharp
     * picture ({@link #sharpPicture}).
     */
    public static final String INTEGER_SCALE = "integer_scale";
    /** The {@link #SCALING} values: nearest neighbour (the default), the pixel-art upscaler, bilinear. */
    public static final String SCALING_SHARP = "sharp", SCALING_UPSCALE = "upscale", SCALING_SOFT = "smooth";
    /** PC: boolean [false]: borderless fullscreen (else a window). */
    public static final String FULLSCREEN = "fullscreen";
    public static final int DEFAULT_WIDTH = 176, MIN_WIDTH = 176, MAX_WIDTH = 528, HEIGHT = 220;
    /**
     * Strings, tab MENUS (unleashed.port.MenuLook reads the same names; a test in the pc module checks
     * they match): MENU BACKGROUND [original], MENU STAGE [cycle], its STYLE [day], SPLIT LINE [diagonal],
     * MENU EFFECTS [off]. The stored values are the *_NAMES below, by the index of their label.
     */
    public static final String MENU_BACKGROUND = "menu_background", MENU_STAGE = "menu_stage",
            MENU_STAGE_STYLE = "menu_stage_style", MENU_SPLIT_LINE = "menu_split_line", MENU_EFFECTS = "menu_effects";
    public static final String[] MENU_BACKGROUND_NAMES = {"original", "night_city", "day_night", "stage"},
            MENU_BACKGROUND_LABELS = {"ORIGINAL", "NIGHT CITY", "DAY & NIGHT", "STAGE"};
    public static final int MB_ORIGINAL = 0, MB_NIGHT_CITY = 1, MB_DAY_NIGHT = 2, MB_STAGE = 3;
    /** MENU STAGE: CYCLE (a new stage each time the game starts) or a zone; MAZURI needs VERSION MOBILE and the 240x320 file. */
    public static final String[] MENU_STAGE_NAMES = {"cycle", "chun_nan", "apotos", "spagonia", "mazuri"},
            MENU_STAGE_LABELS = {"CYCLE", "CHUN-NAN", "APOTOS", "SPAGONIA", "MAZURI"};
    public static final String[] MENU_STYLE_NAMES = {"day", "night", "split"}, MENU_STYLE_LABELS = {"DAY", "NIGHT", "SPLIT"};
    public static final int MS_SPLIT = 2;
    public static final String[] MENU_SPLIT_LINE_NAMES = {"straight", "diagonal"}, MENU_SPLIT_LINE_LABELS = {"STRAIGHT", "DIAGONAL"};
    public static final int DEFAULT_SPLIT_LINE = 1;
    public static final String[] MENU_EFFECT_NAMES = {"off", "darkened", "pattern", "mosaic", "blue_mosaic"},
            MENU_EFFECT_LABELS = {"OFF", "DARKENED ART", "PIXEL PATTERN", "PIXEL MOSAIC", "BLUE MOSAIC"};

    /** The index of the stored string {@code file}/{@code key} in {@code names}, or {@code def}. */
    public static int choiceIndex(Prefs p, String file, String key, String[] names, int def) {
        String v = p.getString(file, key, null);
        if (v != null) {
            for (int i = 0; i < names.length; i++) {
                if (names[i].equals(v)) return i;
            }
        }
        return def;
    }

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

    /**
     * int [0] in {@link #ART}: BACKGROUND SCROLL (unleashed.port.GameOptions.backgroundParallax), VERSION tab:
     * 0 ORIGINAL, the 240x320 art's backgrounds stay put up and down as in v1.2.5; 1 PARALLAX, they move up and
     * down too. An int, so the game's OPTIONS page reads it (InGameSettings.KEY_BG_SCROLL).
     */
    public static final String BG_SCROLL = "bg_scroll";
    public static final String BG_PARALLAX_TOAST = "BACKGROUND SCROLL: 240x320 BACKGROUNDS MOVE UP AND DOWN TOO",
            BG_ORIGINAL_TOAST = "BACKGROUND SCROLL: AS THE 240x320 GAME (STILL UP AND DOWN)";

    /** BACKGROUND SCROLL: PARALLAX is chosen. */
    public static boolean backgroundParallax(Prefs p) {
        return p.getInt(ART, BG_SCROLL, 0) != 0;
    }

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
    /** boolean: the launcher's own menu sounds; until it is set, on when {@link #MUSIC} is ({@link #launcherSounds}). */
    public static final String UI_SOUNDS = "ui_sounds";

    /** LAUNCHER SOUND: the menu sounds are on. */
    public static boolean launcherSounds(Prefs p) {
        return p.getBoolean(LAUNCHER, UI_SOUNDS, p.getBoolean(LAUNCHER, MUSIC, true));
    }

    /** What the DISPLAY rows say when they change (Android and PC). */
    public static final String SCALING_SHARP_TOAST = "SHARP PIXELS: NO BLUR, AS ON THE PHONE",
            SCALING_SMOOTH_TOAST = "SMOOTH: ROUNDED EDGES, A LITTLE SOFT",
            SCALING_SOFT_TOAST = "SOFT: BLURRED PIXELS",
            PIXELS_FILL_TOAST = "PIXELS: THE PICTURE FILLS THE SCREEN",
            PIXELS_WHOLE_TOAST = "PIXELS: ALL THE SAME SIZE, WITH A BORDER",
            WIDESCREEN_ON_TOAST = "WIDESCREEN: SEE MORE OF THE STAGE",
            WIDESCREEN_OFF_TOAST = "WIDESCREEN OFF: THE PHONE'S OWN SHAPE",
            FPS_ORIGINAL_TOAST = "FRAME RATE: AS THE PHONE GAME",
            FPS_60_TOAST = "FRAME RATE: SMOOTH 60", FPS_120_TOAST = "FRAME RATE: 120, FOR FAST SCREENS",
            FAST_DASH_ON_TOAST = "FAST SPIN DASH: HOLD LONGER, LAUNCH FASTER";

    /** What FRAME RATE says for {@code fps} (0: ORIGINAL). */
    public static String fpsToast(int fps) {
        return fps <= 0 ? FPS_ORIGINAL_TOAST : fps >= 100 ? FPS_120_TOAST : FPS_60_TOAST;
    }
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

    /** PIXELS: WHOLE (else FILL, the default). */
    public static boolean wholePixels(Prefs p) {
        return p.getBoolean(DISPLAY, INTEGER_SCALE, false);
    }

    /**
     * True if the game's picture is drawn sharp (nearest neighbour), so PIXELS applies: SCALING: SHARP
     * PIXELS, or the MOBILE art or HUD, which are never blurred whatever SCALING says (Android's
     * GameActivity, the PC's GameWindow).
     */
    public static boolean sharpPicture(Prefs p, boolean hasJar) {
        return SCALING_SHARP.equals(pictureScaling(p, hasJar));
    }

    /**
     * How the game's picture is scaled, as both platforms draw it: {@link #SCALING_SHARP},
     * {@link #SCALING_UPSCALE} (SMOOTH) or {@link #SCALING_SOFT}; always sharp with the MOBILE art or
     * HUD (never blurred) and for an unknown value.
     */
    public static String pictureScaling(Prefs p, boolean hasJar) {
        String scaling = p.getString(DISPLAY, SCALING, SCALING_SHARP);
        boolean filtered = SCALING_UPSCALE.equals(scaling) || SCALING_SOFT.equals(scaling);
        return !filtered || mobileArt(p, hasJar) || mobileHud(p, hasJar) ? SCALING_SHARP : scaling;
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
