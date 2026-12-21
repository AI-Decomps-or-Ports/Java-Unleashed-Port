package unleashed.pc;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import unleashed.launcher.GameFile;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Prefs;
import unleashed.port.Extras;
import unleashed.port.Gameplay;
import unleashed.port.Port;

/**
 * The game process: started by the launcher (the same program with {@code --play}), it reads the
 * settings the launcher saved, opens the {@link GameWindow} and runs the game. The game keeps its
 * state in static fields and starts once per process, so each game gets a fresh process, as on
 * Android (its game screen runs in a process of its own); when the game ends, the process ends and
 * the launcher comes back.
 *
 * <p>Exit codes: 0 the game ended; 3 no game data (the launcher shows its set-up screen); 1 a crash
 * (its stack trace is in the logs folder, last-crash.txt).
 */
final class PcGame {
    static final int EXIT_NO_DATA = 3, EXIT_CRASH = 1;

    private PcGame() {}

    static void main() throws Exception {
        PcPaths paths = PcPaths.forThisUser();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            recordCrash(paths, t, e);
            System.exit(EXIT_CRASH);
        });
        if (!GameFile.installed(paths.game)) {
            System.err.println("no game data in " + paths.game);
            System.exit(EXIT_NO_DATA);
        }
        Prefs prefs = new PcPrefs(paths.settings);
        String D = PrefKeys.DISPLAY;
        int width = PrefKeys.clampWidth(prefs.getInt(D, PrefKeys.WIDTH, PrefKeys.DEFAULT_WIDTH));
        int f = prefs.getInt(D, PrefKeys.FPS, 60);
        int fps = f <= 0 ? 0 : f >= 100 ? 120 : 60;

        // the same switches, in the same order, as the Android game screen (GameActivity, AndroidHost)
        callGame("FrameRate", "setTargetFps", int.class, fps);
        callGame("Enhancements", "setFasterSpinDash", boolean.class, prefs.getBoolean(PrefKeys.ENHANCE, PrefKeys.FAST_SPIN_DASH, false));
        boolean hasJar = paths.hdJar.isFile();
        HdJar.apply(paths.hdJar, PrefKeys.mobileArt(prefs, hasJar), PrefKeys.mobileHud(prefs, hasJar));
        String X = PrefKeys.EXTRAS;
        Extras.skipNightStages = prefs.getBoolean(X, PrefKeys.SKIP_NIGHT, false);
        Extras.unlockAllStages = prefs.getBoolean(X, PrefKeys.UNLOCK_ALL, false);
        Extras.soundEffects = prefs.getBoolean(X, PrefKeys.SFX, false);
        Extras.boostAura = prefs.getBoolean(X, PrefKeys.AURA, false);
        Extras.quickRestart = prefs.getBoolean(X, PrefKeys.QUICK_RESTART, false);
        Extras.bestTimeBanner = prefs.getBoolean(X, PrefKeys.BEST_TIME, false);
        Extras.ghostRun = prefs.getBoolean(X, PrefKeys.GHOST, false);
        Extras.musicVolume = PrefKeys.clampPercent(prefs.getInt(X, PrefKeys.MUSIC_VOLUME, PrefKeys.DEFAULT_MUSIC_VOLUME));
        PcSfx.startIfWanted(Extras.soundEffects,
                PrefKeys.clampPercent(prefs.getInt(X, PrefKeys.SFX_VOLUME, PrefKeys.DEFAULT_SFX_VOLUME)));
        Gameplay.advance = PrefKeys.advance(prefs); // Classic (the original) unless Advance was chosen

        PcHost host = new PcHost(paths.game, paths.saves, width, () -> Extras.musicVolume);
        HeldKeys held = new HeldKeys(Port::keyPressed, Port::keyReleased);
        boolean hires = unleashed.hdart.HdArt.hiresScreen();
        GameWindow window = GameWindow.open(prefs, held, hires ? width * 5 / 4 : width, hires ? 275 : PrefKeys.HEIGHT);
        host.setScreen(window);
        if (prefs.getBoolean(PrefKeys.INPUT, PrefKeys.GAMEPAD, true)) {
            Gamepads.start(new Gamepads.Sink() {
                @Override
                public void game(String source, int code) {
                    held.set(source, code);
                }

                @Override
                public void nav(int navKey) {
                }
            });
        }
        Port.start(host);
    }

    /** A static method of the game's own classes (the default package, so only by name). */
    private static void callGame(String cls, String method, Class<?> type, Object arg) {
        try {
            Class.forName(cls).getMethod(method, type).invoke(null, arg);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            System.err.println(cls + "." + method + " not available: " + e);
        }
    }

    static File crashFile(PcPaths paths) {
        return new File(paths.logs, "last-crash.txt");
    }

    private static void recordCrash(PcPaths paths, Thread t, Throwable e) {
        try {
            paths.logs.mkdirs();
            try (PrintStream out = new PrintStream(new FileOutputStream(crashFile(paths)), true, StandardCharsets.UTF_8.name())) {
                out.println("Sonic Unleashed (Java) PC " + PcMain.version() + " (" + PcMain.commit() + "), "
                        + System.getProperty("os.name") + " " + System.getProperty("os.arch") + ", Java "
                        + System.getProperty("java.version"));
                out.println("thread " + t.getName());
                e.printStackTrace(out);
            }
        } catch (Exception ignored) {
            // nothing more to do
        }
        e.printStackTrace();
    }
}
