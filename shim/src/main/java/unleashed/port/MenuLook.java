package unleashed.port;

/**
 * MENU BACKGROUND and MENU EFFECTS (docs/GAME-CHANGES.md, "Menu backgrounds"): what the game's menus
 * show behind their buttons. Every choice is off by default (ORIGINAL, OFF): the game then draws its
 * own menu art exactly as the original (and the port's widescreen sides as before).
 *
 * <ul>
 *   <li>{@link #background}: ORIGINAL (the game's menu art), NIGHT CITY and DAY &amp; NIGHT (the port's
 *       own pixel art across the whole screen), STAGE (a stage's background from the player's own game
 *       file, slowly scrolling: {@link #stage} which one, {@link #stageStyle} by day, by night or split).</li>
 *   <li>{@link #effects}: widescreen with MENU BACKGROUND ORIGINAL only: what fills the screen at the
 *       sides of the menu art (OFF: the port's dimmed mirrored art, as before).</li>
 * </ul>
 *
 * <p>The platform sets the fields before {@link Port#start} (launcher: Android OPTIONS and PC SETTINGS,
 * tab MENUS; stored as strings in the "display" file under {@link #KEY_BACKGROUND},
 * {@link #KEY_STAGE}, {@link #KEY_STAGE_STYLE}, {@link #KEY_SPLIT_LINE}, {@link #KEY_EFFECTS}, the same names as
 * unleashed.launcher.PrefKeys); the game's OPTIONS page (MENUS: NEW) changes them while it runs.
 * Desktop runs and tests: the system property {@code unleashed.menulook}, a comma-separated list of
 * {@code key=value} with the stored names ({@code background=stage,stage=apotos,style=split,split=straight,effects=mosaic}; {@code pick=n} fixes CYCLE's pick).
 */
public final class MenuLook {
    private MenuLook() {
    }

    /** MENU BACKGROUND. */
    public static final int ORIGINAL = 0, NIGHT_CITY = 1, DAY_NIGHT = 2, STAGE = 3;
    /** MENU STAGE: CYCLE (another zone each time the main menu opens) or a zone. */
    public static final int CYCLE = 0, CHUN_NAN = 1, APOTOS = 2, SPAGONIA = 3, MAZURI = 4;
    /** The stage's STYLE: by day (as the stage draws it), by night (recoloured), or day | night. */
    public static final int DAY = 0, NIGHT = 1, SPLIT = 2;
    /** SPLIT LINE (DAY &amp; NIGHT, and a STAGE split): where day meets night. */
    public static final int STRAIGHT = 0, DIAGONAL = 1;
    /** MENU EFFECTS (widescreen, MENU BACKGROUND ORIGINAL). */
    public static final int OFF = 0, DARKENED = 1, PATTERN = 2, MOSAIC = 3, BLUE_MOSAIC = 4;

    public static volatile int background = ORIGINAL;
    public static volatile int stage = CYCLE;
    public static volatile int stageStyle = DAY;
    public static volatile int splitLine = DIAGONAL;
    public static volatile int effects = OFF;
    /**
     * MENU STAGE: CYCLE's pick for this start of the game (a new one each time the platform starts the
     * game: {@link #set}; the game takes it modulo the zones the player's files have).
     */
    public static volatile int cyclePick = newPick();

    private static int newPick() {
        return (int) ((System.nanoTime() ^ System.currentTimeMillis() * 31) >>> 3 & 0x7FFFFFFF) % 997;
    }

    // ---- stored names ("display" file, strings) ----

    public static final String FILE = "display";
    public static final String KEY_BACKGROUND = "menu_background", KEY_STAGE = "menu_stage",
            KEY_STAGE_STYLE = "menu_stage_style", KEY_SPLIT_LINE = "menu_split_line", KEY_EFFECTS = "menu_effects";
    /** Stored values, by the constants above. */
    public static final String[] BACKGROUND_NAMES = {"original", "night_city", "day_night", "stage"};
    public static final String[] STAGE_NAMES = {"cycle", "chun_nan", "apotos", "spagonia", "mazuri"};
    public static final String[] STYLE_NAMES = {"day", "night", "split"};
    public static final String[] SPLIT_LINE_NAMES = {"straight", "diagonal"};
    public static final String[] EFFECT_NAMES = {"off", "darkened", "pattern", "mosaic", "blue_mosaic"};
    /** What the launcher shows, by the constants above. */
    public static final String[] BACKGROUND_LABELS = {"ORIGINAL", "NIGHT CITY", "DAY & NIGHT", "STAGE"};
    public static final String[] STAGE_LABELS = {"CYCLE", "CHUN-NAN", "APOTOS", "SPAGONIA", "MAZURI"};
    public static final String[] STYLE_LABELS = {"DAY", "NIGHT", "SPLIT"};
    public static final String[] SPLIT_LINE_LABELS = {"STRAIGHT", "DIAGONAL"};
    public static final String[] EFFECT_LABELS = {"OFF", "DARKENED ART", "PIXEL PATTERN", "PIXEL MOSAIC", "BLUE MOSAIC"};

    /** The index of {@code name} in {@code names}, or {@code def} (null or unknown names). */
    public static int index(String[] names, String name, int def) {
        if (name != null) {
            for (int i = 0; i < names.length; i++) {
                if (names[i].equals(name)) {
                    return i;
                }
            }
        }
        return def;
    }

    /**
     * Sets the fields from stored names (null or unknown: the default). The platform calls it each time
     * it starts the game: MENU STAGE CYCLE then picks a new stage ({@link #cyclePick}).
     */
    public static void set(String background, String stage, String style, String splitLine, String effects) {
        MenuLook.background = index(BACKGROUND_NAMES, background, ORIGINAL);
        MenuLook.stage = index(STAGE_NAMES, stage, CYCLE);
        MenuLook.stageStyle = index(STYLE_NAMES, style, DAY);
        MenuLook.splitLine = index(SPLIT_LINE_NAMES, splitLine, DIAGONAL);
        MenuLook.effects = index(EFFECT_NAMES, effects, OFF);
        cyclePick = newPick();
    }

    /** All back to the defaults (the original game's look). */
    public static void reset() {
        set(null, null, null, null, null);
    }

    /** True when every choice is the default: the game draws its menus exactly as before. */
    public static boolean isDefault() {
        return background == ORIGINAL && effects == OFF;
    }

    /** Sets the fields from a comma-separated list of key=value (see the class comment). */
    public static void configure(String list) {
        if (list == null) {
            return;
        }
        for (String raw : list.split(",")) {
            int eq = raw.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String k = raw.substring(0, eq).trim(), v = raw.substring(eq + 1).trim();
            if (k.equals("background")) background = index(BACKGROUND_NAMES, v, background);
            else if (k.equals("stage")) stage = index(STAGE_NAMES, v, stage);
            else if (k.equals("style")) stageStyle = index(STYLE_NAMES, v, stageStyle);
            else if (k.equals("split")) splitLine = index(SPLIT_LINE_NAMES, v, splitLine);
            else if (k.equals("effects")) effects = index(EFFECT_NAMES, v, effects);
            else if (k.equals("pick")) cyclePick = Math.max(0, Integer.parseInt(v));
        }
    }

    static {
        try {
            configure(System.getProperty("unleashed.menulook"));
        } catch (SecurityException ignored) {
            // no system properties here
        }
    }
}
