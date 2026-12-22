package unleashed.port;

import javax.microedition.lcdui.Graphics;

/**
 * The gameplay switch (docs/ADVANCE.md): with {@link #advance} on (the default) the day stages
 * (levels 0, 2, 3 and 5) are played on the Advance engine (module {@code advance}, package
 * {@code unleashed.advance.game}); off, everything runs on the original code ("Classic"). Night
 * stages and bosses are always Classic.
 *
 * <p>The game only knows this interface: its hooks (game/AdvanceHooks, docs/GAME-CHANGES.md,
 * "Advance mode") start a {@link DayStage} through the {@link Factory} when a day stage begins,
 * feed it keys and frames, and hand its result to the original results screen. The factory is
 * found by name ({@code unleashed.advance.game.AdvanceFactory}) when the platform has not set one,
 * so a build without the advance module simply plays Classic.
 *
 * <p>The platform sets the fields before {@link Port#start} (Android: the launcher's GAMEPLAY
 * switch; desktop: {@code -Dunleashed.gameplay=classic|advance[,debug]}).
 */
public final class Gameplay {
    private Gameplay() {
    }

    /** True: day stages run on the Advance engine (default). False: Classic (the original game). */
    public static volatile boolean advance = true;
    /** Advance mode: draw the engine's speed, state and sensors over the stage (desktop testing). */
    public static volatile boolean debugOverlay;

    /**
     * Time Attack: the stage's best time (ms, 0 for none) and how the game's records show it, set by
     * the game's hook just before it starts a day stage (for the Extras best-time banner).
     */
    public static volatile int timeAttackBestMs;
    public static volatile String timeAttackBestText;

    /** {@link DayStage#status()}: still playing. */
    public static final int RUNNING = 0;
    /** The goal was reached: hand time and rings to the results. */
    public static final int CLEARED = 1;
    /** No lives left: the stage failed. */
    public static final int FAILED = 2;
    /** The player chose Quit in the pause overlay: back to the main menu. */
    public static final int QUIT = 3;

    /** One play of a day stage on the Advance engine. All calls come on the game's thread, except keyEvent. */
    public interface DayStage {
        /** A key went down or up (MIDP key codes, docs/KEYS.md). Any thread. */
        void keyEvent(int keyCode, boolean down);

        /**
         * One display frame: runs the engine's 60 Hz updates due by {@code nowMs} and draws the
         * stage, its HUD and any overlay into {@code g} ({@code width} x {@code height}, 176..528 x
         * 220). {@code displayFps} is the display rate (60: one update per frame; 120: one update
         * every second frame, drawn half way in between; other rates: interpolated).
         */
        void frame(Graphics g, int width, int height, long nowMs, int displayFps);

        /** Draws the last state again without updating (behind the results screen). */
        void redraw(Graphics g, int width, int height);

        /** Opens the pause overlay (the app went to the background). */
        void pause();

        /**
         * MENUS: NEW (InGameSettings): {@code true} = the game's own (restyled) pause menu is used.
         * The stage then opens no overlay of its own: the pause key, or {@link #pause()}, freezes it
         * and asks for the game's menu ({@link #takePauseRequest()}). Off by default (own overlay).
         */
        void useGamePauseMenu(boolean on);

        /** True once (then cleared) when the stage, frozen, asks for the game's pause menu. */
        boolean takePauseRequest();

        /** Back from the game's pause menu: carry on (keys pressed during the menu don't count). */
        void resume();

        /** The game's pause menu chose RESTART: the stage starts again (lives kept). */
        void restart();

        /** RUNNING, CLEARED, FAILED or QUIT. */
        int status();

        /** Stage time in ms (logic time: updates / 60). */
        long timeMs();

        int rings();

        int lives();

        /** Enemies destroyed and item boxes broken (the original's trick bonus counts). */
        int enemies();

        int items();

        /** The player's position in stage pixels (feet). */
        int playerX();

        int playerY();

        /** The stage is left for good: stop what it plays, free what it holds. */
        void dispose();
    }

    /** Starts day stages; implemented by the advance module. */
    public interface Factory {
        /**
         * Starts level {@code levelIndex} (0, 2, 3 or 5) with {@code lives} lives;
         * {@code soundOn}: the player answered yes to the game's sound question (sound effects
         * may play). Returns null if the stage cannot be built (then the game plays Classic).
         */
        DayStage start(int levelIndex, int lives, boolean timeAttack, boolean soundOn);
    }

    /** Set by the platform, or found by name on first use; null when the advance module is missing. */
    public static volatile Factory factory;
    private static boolean looked;

    /** The factory, or null if there is no advance module in this build. */
    public static synchronized Factory factory() {
        if (factory == null && !looked) {
            looked = true;
            try {
                factory = (Factory) Class.forName("unleashed.advance.game.AdvanceFactory").getConstructor().newInstance();
            } catch (Throwable e) {
                factory = null;
            }
        }
        return factory;
    }

    /** True for the day stages Advance mode takes over (levels 0, 2, 3 and 5). */
    public static boolean isDayStage(int levelIndex) {
        return levelIndex == 0 || levelIndex == 2 || levelIndex == 3 || levelIndex == 5;
    }

    /** Sets the switches from a comma-separated list: {@code classic}, {@code advance}, {@code debug}. */
    public static void configure(String list) {
        if (list == null) {
            return;
        }
        for (String raw : list.split(",")) {
            String name = raw.trim();
            if (name.equals("classic")) advance = false;
            else if (name.equals("advance")) advance = true;
            else if (name.equals("debug")) debugOverlay = true;
        }
    }

    static {
        try {
            configure(System.getProperty("unleashed.gameplay"));
        } catch (SecurityException ignored) {
            // no system properties here
        }
    }
}
