package unleashed.pc;

import java.io.InputStream;
import java.util.Properties;

/**
 * The PC version's entry point. Without arguments it opens the launcher; the launcher starts the game
 * as a second process of the same program with {@code --play} ({@link PcGame}). There are no other
 * options: the developer test runner with its flags is the separate desktop module.
 */
public final class PcMain {
    private static Properties build;

    private PcMain() {}

    public static void main(String[] args) throws Exception {
        // whole device pixels on high-DPI screens: no fractional scaling (it would make uneven or soft pixels)
        System.setProperty("sun.java2d.uiScale", "1");
        System.setProperty("sun.java2d.uiScale.enabled", "false");
        if (args.length == 1 && args[0].equals("--play")) {
            PcGame.main();
        } else {
            PcLauncher.main();
        }
    }

    private static synchronized Properties build() {
        if (build == null) {
            build = new Properties();
            try (InputStream in = PcMain.class.getResourceAsStream("/unleashed/pc/build.properties")) {
                if (in != null) build.load(in);
            } catch (Exception ignored) {
                // unknown version
            }
        }
        return build;
    }

    static String version() {
        return build().getProperty("version", "dev");
    }

    static String commit() {
        return build().getProperty("commit", "unknown");
    }
}
