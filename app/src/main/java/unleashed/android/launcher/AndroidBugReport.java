package unleashed.android.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import unleashed.android.BuildConfig;
import unleashed.android.ExtrasSettings;
import unleashed.android.GameplaySettings;
import unleashed.android.Settings;
import unleashed.launcher.BugReport;
import unleashed.launcher.LastCrash;

/**
 * What the Android app puts in a bug report (unleashed.launcher.BugReport makes and shows it): a
 * fixed allowlist of diagnostic fields; never enumerates preferences or user files.
 */
final class AndroidBugReport {
    private AndroidBugReport() {}

    /** The report: build, device, Android version, effective settings, and the last crash (app frames). */
    static BugReport collect(Context c) {
        String commit = BuildConfig.GIT_COMMIT;
        String build = "Version: " + BugReport.safeLabel(BuildConfig.VERSION_NAME)
                + " (code " + BuildConfig.VERSION_CODE + ")\nCommit: "
                + (commit != null && commit.matches("[0-9a-fA-F]{4,40}") ? commit : "unknown")
                + "\nDevice manufacturer: " + BugReport.safeLabel(Build.MANUFACTURER)
                + "\nDevice model: " + BugReport.safeLabel(Build.MODEL)
                + "\nAndroid: " + BugReport.safeLabel(Build.VERSION.RELEASE) + " (API " + Build.VERSION.SDK_INT + ")\n";
        return BugReport.of(build + settings(c), LastCrash.read(c.getNoBackupFilesDir()));
    }

    private static SharedPreferences prefs(Context c, String file) {
        return c.getSharedPreferences(file, Context.MODE_PRIVATE);
    }

    private static boolean bool(SharedPreferences p, String key, boolean fallback) {
        try { return p.getBoolean(key, fallback); } catch (ClassCastException ignored) { return fallback; }
    }

    private static int number(SharedPreferences p, String key, int fallback) {
        try { return p.getInt(key, fallback); } catch (ClassCastException ignored) { return fallback; }
    }

    private static String choice(SharedPreferences p, String key, String fallback, String... allowed) {
        try {
            String value = p.getString(key, fallback);
            for (String valid : allowed) if (valid.equals(value)) return valid;
        } catch (ClassCastException ignored) {}
        return fallback;
    }

    private static int percent(SharedPreferences p, String key, int fallback) {
        return Math.max(0, Math.min(100, number(p, key, fallback)));
    }

    static String settings(Context c) {
        SharedPreferences d = prefs(c, Settings.DISPLAY);
        SharedPreferences in = prefs(c, Settings.INPUT);
        SharedPreferences enhance = prefs(c, Settings.ENHANCE);
        SharedPreferences gameplay = prefs(c, GameplaySettings.FILE);
        SharedPreferences extras = prefs(c, ExtrasSettings.FILE);
        SharedPreferences launcher = prefs(c, "launcher");
        int width = number(d, Settings.KEY_WIDTH, Settings.DEFAULT_WIDTH);
        width = width < Settings.MIN_WIDTH ? Settings.DEFAULT_WIDTH : Math.min(width, Settings.MAX_WIDTH);
        int fps = number(d, Settings.KEY_FPS, 60);
        unleashed.android.ArtSettings art = unleashed.android.ArtSettings.load(c);
        String modeDefault = BuildConfig.DEFAULT_ADVANCE ? GameplaySettings.ADVANCE : GameplaySettings.CLASSIC;
        // Match Settings/GameplaySettings/ExtrasSettings' effective values, not raw arbitrary prefs.
        return "\nSettings:\n"
                + "Width: " + width + "\nFrame rate: " + (fps <= 0 ? "original" : fps >= 100 ? "120" : "60")
                + "\nScaling: " + choice(d, Settings.KEY_SCALING, Settings.SCALING_SHARP,
                Settings.SCALING_SHARP, Settings.SCALING_SMOOTH, Settings.SCALING_UPSCALE)
                + "\nInteger scale: " + bool(d, Settings.KEY_INTEGER_SCALE, false)
                + "\nTouch: " + choice(in, Settings.KEY_TOUCH, Settings.TOUCH_AUTO,
                Settings.TOUCH_AUTO, Settings.TOUCH_ON, Settings.TOUCH_OFF)
                + "\nTouch style: " + choice(in, Settings.KEY_TOUCH_STYLE, Settings.TOUCH_STYLE_CLASSIC,
                Settings.TOUCH_STYLE_CLASSIC, Settings.TOUCH_STYLE_ROUND)
                + "\nTouch opacity: " + percent(in, Settings.KEY_TOUCH_OPACITY, 70)
                + "\nVibrate: " + bool(in, Settings.KEY_VIBRATE, true)
                + "\nFast spin dash: " + bool(enhance, Settings.KEY_FAST_SPIN_DASH, false)
                + "\nRing loss: " + (number(enhance, Settings.KEY_RING_SCATTER, 0) != 0 ? "scatter" : "one ring")
                + "\nDrown warning: " + (number(enhance, Settings.KEY_DROWN_WARNING, 0) != 0)
                + "\nGameplay: " + choice(gameplay, GameplaySettings.KEY_MODE, modeDefault,
                GameplaySettings.ADVANCE, GameplaySettings.CLASSIC)
                + "\nVersion: " + (art.mobile ? "mobile" : "classic") + " (240x320 file: " + (unleashed.android.ArtSettings.hasJar(c) ? "yes" : "no") + ")"
                + "\nHUD: " + (art.mobileHud ? "mobile" : "classic")
                + "\nSkip night: " + bool(extras, ExtrasSettings.KEY_SKIP_NIGHT, false)
                + "\nUnlock all: " + bool(extras, ExtrasSettings.KEY_UNLOCK_ALL, false)
                + "\nSFX: " + bool(extras, ExtrasSettings.KEY_SFX, false)
                + "\nSFX volume: " + percent(extras, ExtrasSettings.KEY_SFX_VOLUME, ExtrasSettings.DEFAULT_SFX_VOLUME)
                + "\nMusic volume: " + percent(extras, ExtrasSettings.KEY_MUSIC_VOLUME, ExtrasSettings.DEFAULT_MUSIC_VOLUME)
                + "\nBoost aura: " + bool(extras, ExtrasSettings.KEY_AURA, false)
                + "\nQuick restart: " + bool(extras, ExtrasSettings.KEY_QUICK_RESTART, false)
                + "\nBest time banner: " + bool(extras, ExtrasSettings.KEY_BEST_TIME, false)
                + "\nGhost run: " + bool(extras, ExtrasSettings.KEY_GHOST, false)
                + "\nMazuri: " + bool(extras, ExtrasSettings.KEY_STAGES125, false)
                + "\nChun-Nan 3: " + bool(extras, ExtrasSettings.KEY_CHUNNAN3, false)
                + "\nLauncher track: " + ExtrasSettings.validLauncherTrack(number(extras, ExtrasSettings.KEY_LAUNCHER_TRACK, 0))
                + "\nLauncher music: " + bool(launcher, "music", true) + "\n";
    }
}
