package unleashed.port;

/**
 * The port's optional extras (docs/EXTRAS.md): switches the platform sets before {@link Port#start}
 * and the game's extras hooks read. Every switch is off by default, and with all of them off the
 * game runs exactly as without the hooks.
 *
 * <p>The platform sets the fields (Android: from the launcher's EXTRAS screen). The desktop runner
 * and other tests can set them with the system property {@code unleashed.extras}, a comma-separated
 * list of names: {@code skipNight, unlockAll, sfx, aura, quickRestart, bestTime, ghost, logSfx, stages125, chunnan3}.
 *
 * <p>Sound effects: the game reports events with {@link #sfx(int)}; the platform plays them through
 * the {@link Sounds} it set in {@link #sounds} (sounds made by {@link ChipSfx}, not from any game).
 */
public final class Extras {
    private Extras() {
    }

    /** Story mode jumps over the Werehog (night) stages, counting them as cleared; the stage lists grey them out. */
    public static volatile boolean skipNightStages;
    /** Every stage selectable in Continue and Time Attack (the effect of debug code 77#, without changing the save). */
    public static volatile boolean unlockAllStages;
    /** Sound effects made by {@link ChipSfx}, reported by {@link #sfx(int)}. */
    public static volatile boolean soundEffects;
    /** A glow and after-images around Sonic while boosting. */
    public static volatile boolean boostAura;
    /** Restart in the pause menu restarts at once, without the yes/no question. */
    public static volatile boolean quickRestart;
    /** Time Attack: the stage's best time is shown for the first seconds of a run. */
    public static volatile boolean bestTimeBanner;
    /** Time Attack: a translucent Sonic replays the best run. */
    public static volatile boolean ghostRun;
    /**
     * The 240x320 build's stages the 176x220 game doesn't have (Mazuri act 1 first), played from the
     * player's own 240x320 jar; only with MOBILE JAVA art and that jar (docs/STAGES125.md).
     */
    public static volatile boolean stages125;
    /**
     * The 240x320 build's Chun-Nan act 3 (ZONE1's third act, in the story between Chun-Nan act 2 and
     * Apotos act 1), played from the player's own 240x320 jar; only with MOBILE JAVA art and that jar
     * (docs/STAGES125.md). Its own switch, independent of {@link #stages125} (Mazuri).
     */
    public static volatile boolean chunnan3;
    /** Desktop testing: print every sound effect event to standard output. */
    public static volatile boolean logSoundEffects;
    /** Music volume in percent (0 to 100), applied on top of the game's own volume. */
    public static volatile int musicVolume = 100;

    // ---- Sound effect events (what the game reports) ----

    public static final int SFX_JUMP = 0;
    public static final int SFX_RING = 1;
    public static final int SFX_RING_LOSS = 2;
    public static final int SFX_BOOST = 3;
    public static final int SFX_SPRING = 4;
    public static final int SFX_HOMING_HIT = 5;
    public static final int SFX_ENEMY = 6;
    public static final int SFX_ITEM = 7;
    public static final int SFX_HURT = 8;
    public static final int SFX_SPIN_DASH = 9;
    public static final int SFX_HOMING = 10;
    public static final int SFX_DEATH = 11;
    /** Number of sound effects. */
    public static final int SFX_COUNT = 12;

    /** Names of the effects, for logs and tests. */
    public static final String[] SFX_NAMES = {
        "jump", "ring", "ring loss", "boost", "spring", "homing hit", "enemy", "item", "hurt",
        "spin dash", "homing", "death",
    };

    /** Plays the sound effects; set by the platform. */
    public interface Sounds {
        /** Plays effect {@code effect} (an SFX_ value). Called on the game's thread; must not block. */
        void play(int effect);
    }

    /** Where {@link #sfx} sends effects (null: nowhere). */
    public static volatile Sounds sounds;

    /** The game reports a sound effect event. Does nothing unless {@link #soundEffects} is on. */
    public static void sfx(int effect) {
        if (!soundEffects || effect < 0 || effect >= SFX_COUNT) {
            return;
        }
        if (logSoundEffects) {
            System.out.println("sfx " + SFX_NAMES[effect]);
        }
        Sounds s = sounds;
        if (s != null) {
            try {
                s.play(effect);
            } catch (RuntimeException ignored) {
                // a sound that fails to play must not stop the game
            }
        }
    }

    /** Sets the switches from a comma-separated list of names (see the class comment). */
    public static void configure(String list) {
        if (list == null) {
            return;
        }
        for (String raw : list.split(",")) {
            String name = raw.trim();
            if (name.equals("skipNight")) skipNightStages = true;
            else if (name.equals("unlockAll")) unlockAllStages = true;
            else if (name.equals("sfx")) soundEffects = true;
            else if (name.equals("aura")) boostAura = true;
            else if (name.equals("quickRestart")) quickRestart = true;
            else if (name.equals("bestTime")) bestTimeBanner = true;
            else if (name.equals("ghost")) ghostRun = true;
            else if (name.equals("stages125")) stages125 = true;
            else if (name.equals("chunnan3")) chunnan3 = true;
            else if (name.equals("logSfx")) {
                logSoundEffects = true;
                soundEffects = true;
            }
        }
    }

    static {
        try {
            configure(System.getProperty("unleashed.extras"));
        } catch (SecurityException ignored) {
            // no system properties here
        }
    }
}
