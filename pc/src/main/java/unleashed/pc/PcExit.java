package unleashed.pc;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Ends the game's process in bounded time, never on the Swing thread (docs/EDITOR.md "Test-play"; the
 * editor's test-play comes back only when the game's process has ended).
 *
 * <p>Before, the end ran on the Swing thread (the window's dispose, then System.exit), and the "quit
 * anyway after 3 seconds" when closing the window was a Swing timer on that same thread. If that thread
 * got stuck in the window's teardown (the render thread still flipping the window's buffers, the
 * controllers' SDL thread still running), nothing ended the process: the window would show "Not
 * Responding" and the editor would wait for the game for ever. Now:
 * <ol>
 * <li>each step registered with {@link #beforeExit} (stop drawing, stop the controllers, close the sound)
 * runs on its own daemon thread and is waited for at most {@code stepMs};</li>
 * <li>then System.exit, on a thread of its own;</li>
 * <li>and if the process still hasn't ended {@code haltMs} after the start, Runtime.halt ends it
 * (shutdown hooks that hang are skipped).</li>
 * </ol>
 * {@link #now} and {@link #after} return at once on any thread; only the first end counts.
 */
final class PcExit {
    /** What ends the process (the JVM's own in the app; a fake in the tests). */
    interface Ender {
        void exit(int code);

        void halt(int code);
    }

    static final long STEP_MS = 500, HALT_MS = 4000;

    private final Ender ender;
    private final long stepMs, haltMs;
    private final List<Runnable> steps = new CopyOnWriteArrayList<>();
    private final AtomicBoolean started = new AtomicBoolean();

    PcExit(Ender ender, long stepMs, long haltMs) {
        this.ender = ender;
        this.stepMs = stepMs;
        this.haltMs = haltMs;
    }

    /** The game process's own: System.exit, then Runtime.halt. */
    static PcExit forThisProcess() {
        return new PcExit(new Ender() {
            @Override
            public void exit(int code) {
                System.exit(code);
            }

            @Override
            public void halt(int code) {
                Runtime.getRuntime().halt(code);
            }
        }, STEP_MS, HALT_MS);
    }

    /** A step before the end, in the order added (each one bounded by stepMs). */
    void beforeExit(Runnable step) {
        steps.add(step);
    }

    /** True once {@link #now} was called. */
    boolean started() {
        return started.get();
    }

    /** Ends the process with {@code code} (see the class comment). Returns at once; any thread. */
    void now(int code) {
        if (!started.compareAndSet(false, true)) return;
        Thread watchdog = new Thread(() -> {
            try {
                Thread.sleep(haltMs);
            } catch (InterruptedException e) {
                return;
            }
            System.err.println("the game didn't end in " + haltMs + " ms: ending it now");
            ender.halt(code);
        }, "exit-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
        Thread end = new Thread(() -> {
            for (Runnable step : steps) runBounded(step);
            ender.exit(code);
        }, "game-exit");
        end.setDaemon(true); // System.exit doesn't wait for it; the watchdog stays the bound
        end.start();
    }

    /** {@link #now} after {@code ms} (a plain thread: it works even if the Swing thread is stuck). Returns at once. */
    void after(long ms, int code) {
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                return;
            }
            now(code);
        }, "exit-after");
        t.setDaemon(true);
        t.start();
    }

    private void runBounded(Runnable step) {
        Thread t = new Thread(() -> {
            try {
                step.run();
            } catch (RuntimeException | LinkageError e) {
                System.err.println("exit step failed: " + e);
            }
        }, "exit-step");
        t.setDaemon(true);
        t.start();
        try {
            t.join(stepMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
