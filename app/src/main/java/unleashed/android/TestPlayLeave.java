package unleashed.android;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Leaving a stage editor test-play (docs/EDITOR.md "Test-play"), from any route: RETURN TO EDITOR or
 * EXIT in the game's pause menu (the game ends: AndroidHost.exit), Back held or pressed twice, the
 * system back. The game screen goes at once (the editor under it is shown again), the game is asked to
 * stop (so the test-play's trail is finished), and the test-play's ":game" process ends within
 * {@link #KILL_AFTER_MS} whatever it is doing: the system may otherwise keep a finished screen's process
 * running for a while (its onDestroy, which ends the process, can come seconds later), with the game
 * still playing in it. Nothing here waits: every call returns at once, the end runs on a thread of its
 * own, and only the first {@link #leave} counts.
 */
final class TestPlayLeave {
    /** The ":game" process ends this long after leaving, at the latest. */
    static final long KILL_AFTER_MS = 1500;

    private final Runnable stopGame, closeScreen, endProcess;
    private final long killAfterMs;
    private final AtomicBoolean left = new AtomicBoolean();

    /**
     * {@code stopGame}: ask the game to quit (Port.stop); {@code closeScreen}: finish the game screen (UI
     * thread); {@code endProcess}: end this process (Process.killProcess).
     */
    TestPlayLeave(Runnable stopGame, Runnable closeScreen, Runnable endProcess, long killAfterMs) {
        this.stopGame = stopGame;
        this.closeScreen = closeScreen;
        this.endProcess = endProcess;
        this.killAfterMs = killAfterMs;
    }

    /** True once {@link #leave} was called. */
    boolean left() {
        return left.get();
    }

    /** Leaves the test-play (see the class comment). Call on the UI thread; returns at once. */
    void leave() {
        if (!left.compareAndSet(false, true)) return;
        try {
            stopGame.run();
        } catch (RuntimeException ignored) {
            // the game has already gone
        }
        Thread end = new Thread(() -> {
            try {
                Thread.sleep(killAfterMs);
            } catch (InterruptedException e) {
                return;
            }
            endProcess.run();
        }, "test-play-end");
        end.setDaemon(true);
        end.start();
        closeScreen.run();
    }
}
