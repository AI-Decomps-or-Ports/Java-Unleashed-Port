package unleashed.android;

import android.content.Context;
import android.content.SharedPreferences;
import unleashed.launcher.PrefKeys;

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
 *   <li>"music_sound" "phone" | "pc" ["phone"]: MUSIC SOUND, the synthesizer of the game's MIDI music:
 *   Android's own (Sonivox EAS) or the PC version's (Gervill, {@code unleashed.android.pcsound}).</li>
 *   <li>"stages125" boolean [false]: the 240x320 build's Mazuri act 1 as a fourth zone and in the story
 *   (docs/STAGES125.md); needs the player's 240x320 jar and ART: MOBILE JAVA.</li>
 *   <li>"chunnan3" boolean [false]: the 240x320 build's Chun-Nan act 3 as ZONE1's third act and in the
 *   story between Chun-Nan act 2 and Apotos act 1 (docs/STAGES125.md); same needs.</li>
 * </ul>
 * The game screen runs in its own process and reads the file when it starts, so the launcher
 * writes with commit().
 */
public final class ExtrasSettings {
    public static final String FILE = PrefKeys.EXTRAS;

    public static final String KEY_SKIP_NIGHT = PrefKeys.SKIP_NIGHT;
    public static final String KEY_UNLOCK_ALL = PrefKeys.UNLOCK_ALL;
    public static final String KEY_SFX = PrefKeys.SFX;
    public static final String KEY_SFX_VOLUME = PrefKeys.SFX_VOLUME;
    public static final String KEY_MUSIC_VOLUME = PrefKeys.MUSIC_VOLUME;
    public static final String KEY_AURA = PrefKeys.AURA;
    public static final String KEY_QUICK_RESTART = PrefKeys.QUICK_RESTART;
    public static final String KEY_BEST_TIME = PrefKeys.BEST_TIME;
    public static final String KEY_GHOST = PrefKeys.GHOST;
    public static final String KEY_LAUNCHER_TRACK = PrefKeys.LAUNCHER_TRACK;
    public static final String KEY_STAGES125 = PrefKeys.STAGES125;
    public static final String KEY_CHUNNAN3 = PrefKeys.CHUNNAN3;

    public static final int DEFAULT_SFX_VOLUME = PrefKeys.DEFAULT_SFX_VOLUME;
    public static final int DEFAULT_MUSIC_VOLUME = PrefKeys.DEFAULT_MUSIC_VOLUME;

    /** The game's sounds, what each is, and the launcher's choices: the shared launcher's tables. */
    public static final String[] TRACKS = PrefKeys.TRACKS;
    public static final String[] TRACK_INFO = PrefKeys.TRACK_INFO;
    public static final int[] LAUNCHER_TRACKS = PrefKeys.LAUNCHER_TRACKS;

    /** The tracks that loop as music (the others are short jingles). */
    public static boolean isMusic(int track) {
        return PrefKeys.isMusic(track);
    }

    public final boolean skipNight, unlockAll, sfx, aura, quickRestart, bestTime, ghost, stages125, chunnan3;
    public final int sfxVolume, musicVolume, launcherTrack;
    /** MUSIC SOUND: PC (Gervill) instead of PHONE (Android's own MIDI synthesizer, the default). */
    public final boolean pcMusicSound;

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
        pcMusicSound = PrefKeys.SOUND_PC.equals(p.getString(PrefKeys.MUSIC_SOUND, PrefKeys.SOUND_PHONE));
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
        return PrefKeys.clampPercent(v);
    }

    /** A track the launcher can play; anything else is the title music. */
    public static int validLauncherTrack(int t) {
        return PrefKeys.validLauncherTrack(t);
    }

    /** The launcher track after {@code t} in {@link #LAUNCHER_TRACKS}. */
    public static int nextLauncherTrack(int t) {
        return PrefKeys.nextLauncherTrack(t);
    }

    /** The next step of a volume setting: up by 10, then back to 0 after 100. */
    public static int nextVolume(int v) {
        return PrefKeys.nextVolume(v);
    }
}
