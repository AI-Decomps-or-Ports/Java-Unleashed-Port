package unleashed.pc;

import java.io.File;
import java.util.Locale;
import java.util.Map;

/**
 * Where the PC version keeps its files, per user, in each system's usual place:
 * <ul>
 *   <li>Windows: settings and saves in {@code %APPDATA%\SonicUnleashedJava}; the unpacked game data,
 *       the 240x320 jar and logs in {@code %LOCALAPPDATA%\SonicUnleashedJava} (not roamed).</li>
 *   <li>macOS: {@code ~/Library/Application Support/SonicUnleashedJava}; logs in
 *       {@code ~/Library/Logs/SonicUnleashedJava}.</li>
 *   <li>Linux and others: settings in {@code $XDG_CONFIG_HOME/sonic-unleashed-java} (~/.config), saves
 *       and data in {@code $XDG_DATA_HOME/sonic-unleashed-java} (~/.local/share), logs in
 *       {@code $XDG_STATE_HOME/sonic-unleashed-java} (~/.local/state).</li>
 * </ul>
 * {@code UNLEASHED_PC_HOME} (environment) puts everything in one folder instead: for a portable copy
 * and for tests. Nothing is ever written next to the program itself.
 */
public final class PcPaths {
    public static final String NAME = "SonicUnleashedJava";
    public static final String XDG_NAME = "sonic-unleashed-java";

    /** Settings (the .properties files). */
    public final File settings;
    /** The game's saves (RecordStore files). */
    public final File saves;
    /** The unpacked game data (GameFile.install). */
    public final File game;
    /** The player's 240x320 jar, kept unchanged (ART: MOBILE JAVA). */
    public final File hdJar;
    /** Logs and the last crash. */
    public final File logs;

    PcPaths(File settings, File saves, File data, File logs) {
        this.settings = settings;
        this.saves = saves;
        this.game = new File(data, "game");
        this.hdJar = new File(new File(data, "hdart"), "game_240x320.jar");
        this.logs = logs;
    }

    public static PcPaths forThisUser() {
        return of(System.getenv(), System.getProperty("os.name", ""), System.getProperty("user.home", "."));
    }

    /** The folders for an environment, system name and home folder (unit-tested). */
    static PcPaths of(Map<String, String> env, String osName, String home) {
        String portable = env.get("UNLEASHED_PC_HOME");
        if (portable != null && !portable.trim().isEmpty()) {
            File root = new File(portable.trim());
            return new PcPaths(new File(root, "settings"), new File(root, "saves"), root, new File(root, "logs"));
        }
        String os = osName.toLowerCase(Locale.ROOT);
        if (os.startsWith("windows")) {
            File roaming = dir(env.get("APPDATA"), new File(home, "AppData/Roaming"));
            File local = dir(env.get("LOCALAPPDATA"), new File(home, "AppData/Local"));
            File r = new File(roaming, NAME), l = new File(local, NAME);
            return new PcPaths(new File(r, "settings"), new File(r, "saves"), l, new File(l, "logs"));
        }
        if (os.startsWith("mac") || os.startsWith("darwin")) {
            File root = new File(home, "Library/Application Support/" + NAME);
            return new PcPaths(new File(root, "settings"), new File(root, "saves"), root,
                    new File(home, "Library/Logs/" + NAME));
        }
        File config = new File(dir(env.get("XDG_CONFIG_HOME"), new File(home, ".config")), XDG_NAME);
        File data = new File(dir(env.get("XDG_DATA_HOME"), new File(home, ".local/share")), XDG_NAME);
        File state = new File(dir(env.get("XDG_STATE_HOME"), new File(home, ".local/state")), XDG_NAME);
        return new PcPaths(config, new File(data, "saves"), data, state);
    }

    /** An absolute folder from the environment, else the fallback (relative values are ignored, as XDG says). */
    private static File dir(String value, File fallback) {
        if (value != null && !value.trim().isEmpty() && new File(value.trim()).isAbsolute()) return new File(value.trim());
        return fallback;
    }
}
