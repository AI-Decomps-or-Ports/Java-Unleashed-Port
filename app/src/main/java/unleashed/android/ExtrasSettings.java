package unleashed.android;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The extras the launcher's EXTRAS screen sets (docs/EXTRAS.md), in their own SharedPreferences
 * file, "extras" (key, default):
 * <ul>
 *   <li>"skip_night" boolean [false]: story mode jumps over the Werehog stages.</li>
 *   <li>"unlock_all" boolean [false]: every stage in Continue and Time Attack.</li>
 *   <li>"sfx" boolean [false], "sfx_volume" int 0..100 [70]: the port's own sound effects.</li>
 *   <li>"music_volume" int 0..100 [100]: the game's music, on top of its own volume.</li>
 *   <li>"aura" boolean [false]: glow and after-images while boosting.</li>
 *   <li>"quick_restart" boolean [false]: Restart in the pause menu doesn't ask.</li>
 *   <li>"best_time" boolean [false], "ghost" boolean [false]: Time Attack best time and ghost run.</li>
 *   <li>"launcher_track" int [0]: the game's sound played in the launcher (see {@link #TRACKS}).</li>
 *   <li>"stages125" boolean [false]: the 240x320 build's Mazuri act 1 as a fourth zone and in the story
 *   (docs/STAGES125.md); needs the player's 240x320 jar and ART: MOBILE JAVA.</li>
 *   <li>"chunnan3" boolean [false]: the 240x320 build's Chun-Nan act 3 as ZONE1's third act and in the
 *   story between Chun-Nan act 2 and Apotos act 1 (docs/STAGES125.md); same needs.</li>
 * </ul>
 * The game screen runs in its own process and reads the file when it starts, so the launcher
 * writes with commit().
 */
public final class ExtrasSettings {
    public static final String FILE = "extras";

    public static final String KEY_SKIP_NIGHT = "skip_night";
    public static final String KEY_UNLOCK_ALL = "unlock_all";
    public static final String KEY_SFX = "sfx";
    public static final String KEY_SFX_VOLUME = "sfx_volume";
    public static final String KEY_MUSIC_VOLUME = "music_volume";
    public static final String KEY_AURA = "aura";
    public static final String KEY_QUICK_RESTART = "quick_restart";
    public static final String KEY_BEST_TIME = "best_time";
    public static final String KEY_GHOST = "ghost";
    public static final String KEY_LAUNCHER_TRACK = "launcher_track";
    public static final String KEY_STAGES125 = "stages125";
    public static final String KEY_CHUNNAN3 = "chunnan3";

    public static final int DEFAULT_SFX_VOLUME = 70;
    public static final int DEFAULT_MUSIC_VOLUME = 100;

    /**
     * The game's sounds (pack "3", entries 0 to 9), named by what plays them in the game code:
     * the menus' sounds, then the music, named after the stages that load it
     * (Game.loadLevelMusic; zones as the stage selection names them).
     */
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
    /** The tracks that loop as music (the others are short jingles). */
    public static boolean isMusic(int track) {
        return track == 0 || track >= 4 && track <= 9;
    }

    /** The tracks the launcher can play, in the order the setting cycles through them. */
    public static final int[] LAUNCHER_TRACKS = {0, 7, 6, 5, 8, 4, 9};

    public final boolean skipNight, unlockAll, sfx, aura, quickRestart, bestTime, ghost, stages125, chunnan3;
    public final int sfxVolume, musicVolume, launcherTrack;

    ExtrasSettings(SharedPreferences p) {
        skipNight = p.getBoolean(KEY_SKIP_NIGHT, false);
        unlockAll = p.getBoolean(KEY_UNLOCK_ALL, false);
        sfx = p.getBoolean(KEY_SFX, false);
        aura = p.getBoolean(KEY_AURA, false);
        quickRestart = p.getBoolean(KEY_QUICK_RESTART, false);
        bestTime = p.getBoolean(KEY_BEST_TIME, false);
        ghost = p.getBoolean(KEY_GHOST, false);
        stages125 = p.getBoolean(KEY_STAGES125, false);
        chunnan3 = p.getBoolean(KEY_CHUNNAN3, false);
        sfxVolume = clampPercent(p.getInt(KEY_SFX_VOLUME, DEFAULT_SFX_VOLUME));
        musicVolume = clampPercent(p.getInt(KEY_MUSIC_VOLUME, DEFAULT_MUSIC_VOLUME));
        launcherTrack = validLauncherTrack(p.getInt(KEY_LAUNCHER_TRACK, 0));
    }

    public static ExtrasSettings load(Context c) {
        return new ExtrasSettings(c.getSharedPreferences(FILE, Context.MODE_PRIVATE));
    }

    /** Hands the switches to the game (before it starts). */
    public void apply() {
        unleashed.port.Extras.skipNightStages = skipNight;
        unleashed.port.Extras.unlockAllStages = unlockAll;
        unleashed.port.Extras.soundEffects = sfx;
        unleashed.port.Extras.boostAura = aura;
        unleashed.port.Extras.quickRestart = quickRestart;
        unleashed.port.Extras.bestTimeBanner = bestTime;
        unleashed.port.Extras.ghostRun = ghost;
        unleashed.port.Extras.stages125 = stages125; // the game also needs the 240x320 jar and MOBILE JAVA art (Stages125.available)
        unleashed.port.Extras.chunnan3 = chunnan3; // likewise
        unleashed.port.Extras.musicVolume = musicVolume;
    }

    static int clampPercent(int v) {
        return Math.max(0, Math.min(100, v));
    }

    /** A track the launcher can play; anything else is the title music. */
    public static int validLauncherTrack(int t) {
        for (int x : LAUNCHER_TRACKS) {
            if (x == t) {
                return t;
            }
        }
        return 0;
    }

    /** The launcher track after {@code t} in {@link #LAUNCHER_TRACKS}. */
    public static int nextLauncherTrack(int t) {
        for (int i = 0; i < LAUNCHER_TRACKS.length; i++) {
            if (LAUNCHER_TRACKS[i] == t) {
                return LAUNCHER_TRACKS[(i + 1) % LAUNCHER_TRACKS.length];
            }
        }
        return LAUNCHER_TRACKS[0];
    }

    /** The next step of a volume setting: up by 10, then back to 0 after 100. */
    public static int nextVolume(int v) {
        return v >= 100 ? 0 : Math.min(100, (v / 10 + 1) * 10);
    }
}
