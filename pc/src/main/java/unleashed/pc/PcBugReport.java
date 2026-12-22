package unleashed.pc;

import java.util.Locale;
import unleashed.launcher.BugReport;
import unleashed.launcher.LastCrash;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Prefs;

/**
 * What the PC version puts in a bug report (the same rules as the Android app's): a fixed allowlist of
 * fields, values reduced to their effective choices, no file names, paths, user names or key tables,
 * and the last crash as {@link LastCrash} keeps it (app frames only, no messages). Shown on REPORT BUG
 * first; nothing is sent unless the player copies it or opens the pre-filled GitHub issue.
 */
final class PcBugReport {
    private PcBugReport() {}

    static BugReport collect(PcPaths paths, Prefs p) {
        String commit = PcMain.commit();
        String build = "Version: " + BugReport.safeLabel(PcMain.version()) + " (code " + PcMain.versionCode() + ")"
                + "\nCommit: " + (commit != null && commit.matches("[0-9a-fA-F]{4,40}") ? commit : "unknown")
                + "\nPlatform: PC"
                + "\nOS: " + BugReport.safeLabel(System.getProperty("os.name")) + " "
                + BugReport.safeLabel(System.getProperty("os.version"))
                + " (" + BugReport.safeLabel(System.getProperty("os.arch")) + ")"
                + "\nJava: " + BugReport.safeLabel(System.getProperty("java.version")) + "\n";
        return BugReport.of(build + settings(p, paths.hdJar.isFile()), LastCrash.read(paths.logs));
    }

    /** The effective settings (as the game reads them), never the raw files. */
    static String settings(Prefs p, boolean hasJar) {
        String D = PrefKeys.DISPLAY, X = PrefKeys.EXTRAS;
        int fps = p.getInt(D, PrefKeys.FPS, 60);
        String keymap = p.getString(PrefKeys.INPUT, PrefKeys.KEYMAP, null);
        return "\nSettings:\n"
                + "Width: " + PrefKeys.clampWidth(p.getInt(D, PrefKeys.WIDTH, PrefKeys.DEFAULT_WIDTH))
                + "\nFrame rate: " + (fps <= 0 ? "original" : fps >= 100 ? "120" : "60")
                + "\nScreen: " + PcWindows.mode(p)
                + "\nV-Sync: " + p.getBoolean(D, PcWindows.VSYNC, true)
                + "\nScaling: " + PrefKeys.pictureScaling(p, hasJar)
                + "\nPixels: " + (GameWindow.wholePixels(p) ? "whole" : "fill")
                + "\nController: " + p.getBoolean(PrefKeys.INPUT, PrefKeys.GAMEPAD, true)
                + "\nKeys: " + (keymap == null || keymap.trim().isEmpty() ? "default" : "changed")
                + "\nFast spin dash: " + p.getBoolean(PrefKeys.ENHANCE, PrefKeys.FAST_SPIN_DASH, false)
                + "\nRing loss: " + (PrefKeys.ringScatter(p) ? "scatter" : "one ring")
                + "\nDrown warning: " + PrefKeys.drownWarning(p)
                + "\nGameplay: " + (PrefKeys.advance(p) ? "advance" : "classic")
                + "\nVersion: " + (PrefKeys.mobileArt(p, hasJar) ? "mobile" : "classic") + " (240x320 file: " + (hasJar ? "yes" : "no") + ")"
                + "\nHUD: " + (PrefKeys.mobileHud(p, hasJar) ? "mobile" : "classic")
                + "\nSkip night: " + p.getBoolean(X, PrefKeys.SKIP_NIGHT, false)
                + "\nUnlock all: " + p.getBoolean(X, PrefKeys.UNLOCK_ALL, false)
                + "\nSFX: " + p.getBoolean(X, PrefKeys.SFX, false)
                + "\nSFX volume: " + PrefKeys.clampPercent(p.getInt(X, PrefKeys.SFX_VOLUME, PrefKeys.DEFAULT_SFX_VOLUME))
                + "\nMusic volume: " + PrefKeys.clampPercent(p.getInt(X, PrefKeys.MUSIC_VOLUME, PrefKeys.DEFAULT_MUSIC_VOLUME))
                + "\nBoost aura: " + p.getBoolean(X, PrefKeys.AURA, false)
                + "\nQuick restart: " + p.getBoolean(X, PrefKeys.QUICK_RESTART, false)
                + "\nBest time banner: " + p.getBoolean(X, PrefKeys.BEST_TIME, false)
                + "\nGhost run: " + p.getBoolean(X, PrefKeys.GHOST, false)
                + "\nMazuri: " + p.getBoolean(X, PrefKeys.STAGES125, false)
                + "\nChun-Nan 3: " + p.getBoolean(X, PrefKeys.CHUNNAN3, false)
                + "\nLauncher track: " + PrefKeys.validLauncherTrack(p.getInt(X, PrefKeys.LAUNCHER_TRACK, 0))
                + "\nLauncher music: " + p.getBoolean(PrefKeys.LAUNCHER, PrefKeys.MUSIC, true)
                + "\nUpdate check at start: " + p.getBoolean(PrefKeys.LAUNCHER, unleashed.launcher.LauncherUpdates.AUTO_KEY, true)
                + "\n";
    }

    /**
     * Only the project's GitHub https addresses (REPORT BUG and UPDATES) and its Discord invite
     * (unleashed.launcher.Links.DISCORD, exactly) are opened in the browser.
     */
    static boolean allowedUrl(String url) {
        if (url == null) return false;
        if (url.equals(unleashed.launcher.Links.DISCORD)) return true;
        String u = url.toLowerCase(Locale.ROOT);
        return u.startsWith("https://github.com/" + unleashed.launcher.ReleaseUpdate.REPOSITORY.toLowerCase(Locale.ROOT) + "/");
    }
}
