package unleashed.android.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import unleashed.android.BuildConfig;
import unleashed.android.ExtrasSettings;
import unleashed.android.GameplaySettings;
import unleashed.android.LastCrash;
import unleashed.android.Settings;

/** A fixed allowlist of diagnostic fields; never enumerates preferences or user files. */
final class BugReport {
    static final String TITLE = "Bug report";
    static final String ISSUE_URL = "https://github.com/AI-Decomps-or-Ports/Java-Unleashed-Port/issues/new";
    static final int MAX_URL = 6000;
    final String body;
    final String url;

    private BugReport(String diagnostics, String crash) {
        String head = "## Describe the problem\n\n"
                + "## Steps to reproduce\n\n"
                + "## Expected behavior\n\n"
                + "## Diagnostics\n\n";
        String prefix = head + "```text\n" + diagnostics
                + "\nLast crash (app frames only; may be from an older build/process):\n";
        String details = crash.isEmpty() ? "None recorded.\n" : crash;
        String candidate = prefix + details + "```\n";
        // Bound the actual encoded URL. Trim complete crash lines, never encoded bytes.
        while (issueUrl(candidate).length() > MAX_URL && !details.isEmpty()) {
            int last = details.lastIndexOf('\n', details.length() - 2);
            details = last < 0 ? "" : details.substring(0, last + 1);
            candidate = prefix + details + "[Crash excerpt shortened.]\n```\n";
        }
        // Fixed fields and bounded values are deliberately much smaller than the URL budget.
        // If that assumption changes, prefer copying the full report into a blank issue.
        body = candidate;
        String encoded = issueUrl(body);
        url = encoded.length() <= MAX_URL ? encoded : null;
    }

    static String issueUrl(String body) {
        return ISSUE_URL + "?title=" + encode(TITLE) + "&body=" + encode(body);
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException impossible) {
            throw new AssertionError(impossible);
        }
    }

    /** OS/build metadata, not any device identifier. Reject disallowed punctuation/control chars. */
    static String safeLabel(String value) {
        return value != null && value.length() <= 64 && value.matches("[A-Za-z0-9][A-Za-z0-9 _().+,-]{0,63}")
                ? value : "unknown";
    }

    static BugReport collect(Context c) {
        String commit = BuildConfig.GIT_COMMIT;
        String build = "Version: " + safeLabel(BuildConfig.VERSION_NAME)
                + " (code " + BuildConfig.VERSION_CODE + ")\nCommit: "
                + (commit != null && commit.matches("[0-9a-fA-F]{4,40}") ? commit : "unknown")
                + "\nDevice manufacturer: " + safeLabel(Build.MANUFACTURER)
                + "\nDevice model: " + safeLabel(Build.MODEL)
                + "\nAndroid: " + safeLabel(Build.VERSION.RELEASE) + " (API " + Build.VERSION.SDK_INT + ")\n";
        return new BugReport(build + settings(c), LastCrash.read(c.getNoBackupFilesDir()));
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
                + "\nGameplay: " + choice(gameplay, GameplaySettings.KEY_MODE, modeDefault,
                GameplaySettings.ADVANCE, GameplaySettings.CLASSIC)
                + "\nArt: " + (art.mobile ? "mobile" : "classic") + " (240x320 file: " + (unleashed.android.ArtSettings.hasJar(c) ? "yes" : "no") + ")"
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
                + "\n240x320 stages: " + bool(extras, ExtrasSettings.KEY_STAGES125, false)
                + "\nChun-Nan 3: " + bool(extras, ExtrasSettings.KEY_CHUNNAN3, false)
                + "\nLauncher track: " + ExtrasSettings.validLauncherTrack(number(extras, ExtrasSettings.KEY_LAUNCHER_TRACK, 0))
                + "\nLauncher music: " + bool(launcher, "music", true) + "\n";
    }
}
