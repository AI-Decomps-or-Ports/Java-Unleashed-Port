package unleashed.pc;

import unleashed.launcher.GameFile;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Prefs;
import unleashed.port.Extras;
import unleashed.port.GameOptions;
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
 * (the app frames are in the logs folder, last-crash.txt, which REPORT BUG shows; the full trace in game.log).
 */
final class PcGame {
    static final int EXIT_NO_DATA = 3, EXIT_CRASH = 1;

    private PcGame() {}

    static void main() throws Exception {
        run(null, -1);
    }

    /**
     * The stage editor's test-play (PcMain --test-stage f --test-level n): the game as the player set it up,
     * with the player's stage file as level {@code level}, started from the main menu; nothing is saved
     * (unleashed.stages.pack.StageOverride.testPlay keeps the saves in memory). A 240x320 stage (8, 9) plays
     * with MOBILE JAVA art, which it needs.
     */
    static void testPlay(java.io.File stage, int level) throws Exception {
        run(stage, level);
    }

    private static void run(java.io.File testStage, int testLevel) throws Exception {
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
        java.awt.GraphicsConfiguration opening = GameWindow.openingScreen(prefs);
        int width = gameWidth(prefs, opening != null ? opening.getBounds() : null);
        int f = prefs.getInt(D, PrefKeys.FPS, 60);
        int fps = f <= 0 ? 0 : f >= 100 ? 120 : 60;

        // the same switches, in the same order, as the Android game screen (GameActivity, AndroidHost)
        callGame("FrameRate", "setTargetFps", int.class, fps);
        callGame("Enhancements", "setFasterSpinDash", boolean.class, prefs.getBoolean(PrefKeys.ENHANCE, PrefKeys.FAST_SPIN_DASH, false));
        GameOptions.ringScatter = PrefKeys.ringScatter(prefs);
        GameOptions.drownWarning = PrefKeys.drownWarning(prefs);
        GameOptions.backgroundParallax = PrefKeys.backgroundParallax(prefs);
        // MENU BACKGROUND, MENU EFFECTS (tab MENUS; defaults: the original menus); CYCLE picks its stage now
        unleashed.port.MenuLook.set(prefs.getString(D, PrefKeys.MENU_BACKGROUND, null), prefs.getString(D, PrefKeys.MENU_STAGE, null),
                prefs.getString(D, PrefKeys.MENU_STAGE_STYLE, null), prefs.getString(D, PrefKeys.MENU_SPLIT_LINE, null),
                prefs.getString(D, PrefKeys.MENU_EFFECTS, null));
        boolean hasJar = paths.hdJar.isFile();
        boolean mobileStage = testStage != null && testLevel >= unleashed.stages.pack.StageOverride.FIRST_MOBILE_LEVEL;
        HdJar.apply(paths.hdJar, mobileStage && hasJar || PrefKeys.mobileArt(prefs, hasJar), PrefKeys.mobileHud(prefs, hasJar));
        applyExtras(prefs);
        String X = PrefKeys.EXTRAS;
        Extras.musicVolume = PrefKeys.clampPercent(prefs.getInt(X, PrefKeys.MUSIC_VOLUME, PrefKeys.DEFAULT_MUSIC_VOLUME));
        PcAudio.useOutput(prefs.getString(PrefKeys.LAUNCHER, PcLauncher.OUTPUT, ""));
        PcAudio.usePhoneSound(!PrefKeys.pcMusicSound(prefs)); // MUSIC SOUND: PHONE (default) or PC
        PcSfx sfx = PcSfx.startIfWanted(Extras.soundEffects,
                PrefKeys.clampPercent(prefs.getInt(X, PrefKeys.SFX_VOLUME, PrefKeys.DEFAULT_SFX_VOLUME)));
        Gameplay.advance = PrefKeys.advance(prefs); // Classic (the original) unless Advance was chosen
        // the editor's test-play is Classic: the Advance runner reads levels through GameData, not the stage hook
        // (with ADVANCE it would play the original stage, not the player's)
        if (testStage != null) Gameplay.advance = false;
        PcInGameSettings.apply(prefs, hasJar, sfx); // SETTINGS IN GAME (off: the game's menus are the original's)

        PcHost host = new PcHost(paths.game, paths.saves, width, () -> Extras.musicVolume);
        HeldKeys held = new HeldKeys(Port::keyPressed, Port::keyReleased);
        boolean hires = unleashed.hdart.HdArt.hiresScreen();
        GameWindow window = GameWindow.open(prefs, paths, held, hires ? width * 5 / 4 : width, hires ? 275 : PrefKeys.HEIGHT);
        host.setScreen(window);
        PcInGameSettings.window = window; // WIDESCREEN in the game: the shape of the window's own monitor
        // BUTTON PROMPTS (docs/KEYS.md): the game's texts name these keys and buttons
        PcPrompts prompts = new PcPrompts(window.keys(), PadMap.parse(prefs.getString(PrefKeys.INPUT, PadMap.PREF_KEY, null)));
        prompts.reload(prefs);
        Gamepads pads = null;
        if (prefs.getBoolean(PrefKeys.INPUT, PrefKeys.GAMEPAD, true)) {
            pads = Gamepads.start(new Gamepads.Sink() {
                @Override
                public void game(String source, int code) {
                    held.set(source, code);
                }

                @Override
                public void nav(int navKey) {
                }

                @Override
                public void used(String type) {
                    prompts.controllerUsed(type);
                }
            }, prompts.pad());
            // the end: SDL is let go of on its own thread before the process ends (bounded, PcExit)
            final Gamepads started = pads;
            if (started != null) window.exit.beforeExit(() -> started.stopAndWait(PcExit.STEP_MS));
        }
        watchBindings(paths, prefs, prompts, window, pads);
        crashTestIfAsked();
        if (testStage != null) {
            unleashed.stages.pack.StageOverride.testPlay(testLevel, testStage); // the run's trail goes beside it (the editor's test folder)
        }
        Port.start(host);
    }

    /**
     * The EXTRAS switches the launcher saved, for the game (game process, before it starts): the same as
     * the Android game screen's (ExtrasSettings). The 240x320 stages also need the jar and MOBILE art
     * (HdJar.apply; Stages125.available).
     */
    static void applyExtras(Prefs prefs) {
        String X = PrefKeys.EXTRAS;
        Extras.skipNightStages = prefs.getBoolean(X, PrefKeys.SKIP_NIGHT, false);
        Extras.unlockAllStages = prefs.getBoolean(X, PrefKeys.UNLOCK_ALL, false);
        Extras.soundEffects = prefs.getBoolean(X, PrefKeys.SFX, false);
        Extras.boostAura = prefs.getBoolean(X, PrefKeys.AURA, false);
        Extras.quickRestart = prefs.getBoolean(X, PrefKeys.QUICK_RESTART, false);
        Extras.bestTimeBanner = prefs.getBoolean(X, PrefKeys.BEST_TIME, false);
        Extras.ghostRun = prefs.getBoolean(X, PrefKeys.GHOST, false);
        // the 240x320 build's stages (docs/STAGES125.md); the game also needs the jar and MOBILE JAVA art (Stages125.available)
        Extras.stages125 = prefs.getBoolean(X, PrefKeys.STAGES125, false);
        Extras.chunnan3 = prefs.getBoolean(X, PrefKeys.CHUNNAN3, false);
    }

    /**
     * Changed bindings, BUTTON PROMPTS or BUTTON STYLE (the "input" settings saved again while the game runs)
     * take effect at once: the keys, the controller map and the prompts the game's texts show.
     */
    private static void watchBindings(PcPaths paths, Prefs prefs, PcPrompts prompts, GameWindow window, Gamepads pads) {
        java.io.File input = new java.io.File(paths.settings, PrefKeys.INPUT + ".properties");
        Thread t = new Thread(() -> {
            long seen = input.lastModified();
            while (true) {
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    return;
                }
                long now = input.lastModified();
                if (now == seen) continue;
                seen = now;
                if (prefs instanceof PcPrefs) ((PcPrefs) prefs).reload();
                prompts.reload(prefs);
                window.setKeys(prompts.keys());
                if (pads != null) pads.setMap(prompts.pad());
            }
        }, "bindings-watch");
        t.setDaemon(true);
        t.start();
    }

    /**
     * The game's width: the original 176, or with WIDESCREEN on the shape of the monitor the game
     * window opens on (that monitor's, not the one the setting was chosen on, so fullscreen has no
     * bars at the sides; the saved setting is left as it is).
     */
    static int gameWidth(Prefs prefs, java.awt.Rectangle screen) {
        int saved = PrefKeys.clampWidth(prefs.getInt(PrefKeys.DISPLAY, PrefKeys.WIDTH, PrefKeys.DEFAULT_WIDTH));
        if (saved <= PrefKeys.DEFAULT_WIDTH || screen == null) return saved;
        return PrefKeys.widescreenWidth(screen.width, screen.height);
    }

    /**
     * Test switch, for checking crash help on screen: with UNLEASHED_PC_CRASH_TEST=<seconds> in the
     * environment (the launcher passes its environment on to the game), the game process throws after
     * that many seconds, as a real crash would. Never set by the app itself.
     */
    private static void crashTestIfAsked() {
        String v = System.getenv("UNLEASHED_PC_CRASH_TEST");
        if (v == null || !v.matches("[0-9]{1,3}")) return;
        long ms = Long.parseLong(v) * 1000L;
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                return;
            }
            throw new IllegalStateException("crash test");
        }, "crash-test");
        t.setDaemon(true);
        t.start();
    }

    /** A static method of the game's own classes (the default package, so only by name). */
    private static void callGame(String cls, String method, Class<?> type, Object arg) {
        try {
            Class.forName(cls).getMethod(method, type).invoke(null, arg);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            System.err.println(cls + "." + method + " not available: " + e);
        }
    }

    /**
     * A crash: the app frames only, without messages, in logs/last-crash.txt (what REPORT BUG shows,
     * as on Android); the full stack trace goes to logs/game.log, which stays on this computer.
     */
    private static void recordCrash(PcPaths paths, Thread t, Throwable e) {
        unleashed.launcher.LastCrash.record(paths.logs, e);
        System.err.println("crash in thread " + t.getName());
        e.printStackTrace();
    }
}
