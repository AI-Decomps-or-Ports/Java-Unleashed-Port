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
        // whole device pixels on high-DPI screens: no fractional scaling (it would make uneven or soft pixels).
        // dpiaware: AWT tells Windows (per monitor) that the program draws at the screen's own pixels, so
        // Windows never stretches (blurs) the window at 125 % / 150 %; the launcher's manifest says so too.
        System.setProperty("sun.java2d.uiScale", "1");
        System.setProperty("sun.java2d.dpiaware", "true");
        System.setProperty("sun.java2d.uiScale.enabled", "false");
        if (args.length == 1 && args[0].equals("--play")) {
            PcGame.main();
        } else if (args.length == 1 && args[0].equals("--editor")) {
            PcEditor.main(); // the main menu's EDITOR drawer, OPEN EDITOR (docs/EDITOR.md)
        } else if (args.length == 4 && args[0].equals("--test-stage") && args[2].equals("--test-level")) {
            PcGame.testPlay(new java.io.File(args[1]), Integer.parseInt(args[3])); // the editor's PLAY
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

    /** This build's version code (a positive integer, larger for every release), or -1 if unknown. */
    static long versionCode() {
        try {
            return Long.parseLong(build().getProperty("versionCode", "-1").trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static String commit() {
        return build().getProperty("commit", "unknown");
    }
}
