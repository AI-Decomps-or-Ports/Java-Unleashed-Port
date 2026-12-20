package unleashed.desktop;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import unleashed.port.Clock;
import unleashed.port.Port;

/**
 * The desktop runner's deterministic clock ({@code --fixed-clock}): a virtual clock that only moves
 * when the game sleeps, by exactly the time it asked for. The game loop measures its frame, finds
 * that no time has passed, and sleeps the whole frame period (62 ms in the original pacing, the
 * display period in smooth mode), so every frame is exactly one frame period after the previous one,
 * however fast or slow the machine is.
 *
 * <p>The script runs on the game's own thread, inside its sleeps: an action due before the end of a
 * sleep is done at its time (keys, shots, pause...), and the runner waits until the shim has
 * delivered it before time moves on. So keys reach the game at the same frame every run. Sleeps
 * the game makes while painting (holding the display lock) only move the time; actions due then
 * wait for the next sleep outside the paint.
 *
 * <p>Time starts at {@link #EPOCH}, so the game's random seed (the time when its loop starts) is
 * the same every run too.
 */
final class FixedClock implements Clock.Source {
    /** The virtual time at start: 2009-01-01 00:00:00 UTC. */
    static final long EPOCH = 1230768000000L;

    /** One thing the script does at a virtual time (ms after the start). */
    static final class Action {
        final long atMs;
        final Runnable run;

        Action(long atMs, Runnable run) {
            this.atMs = atMs;
            this.run = run;
        }
    }

    private final List<Action> timeline = new ArrayList<>();
    private final CountDownLatch finished = new CountDownLatch(1);
    private volatile long now = EPOCH;
    private int next;
    private Thread driver;
    private volatile Throwable failure;

    /** Adds an action; actions must be added in time order (ties keep the order added), before the start. */
    void at(long msAfterStart, Runnable r) {
        if (!timeline.isEmpty() && msAfterStart < timeline.get(timeline.size() - 1).atMs) {
            throw new IllegalArgumentException("actions out of order at " + msAfterStart + " ms");
        }
        timeline.add(new Action(msAfterStart, r));
    }

    /** Ends the run at this time: the game is held in its next sleep and {@link #awaitEnd} returns. */
    void endAt(long msAfterStart) {
        at(msAfterStart, finished::countDown);
    }

    /** Milliseconds since the start. */
    long elapsedMs() {
        return now - EPOCH;
    }

    /** Waits (in real time) for the end of the script, or the game exiting, at most realMs. */
    boolean awaitEnd(DesktopHost host, long realMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + realMs;
        while (System.currentTimeMillis() < deadline) {
            if (finished.await(20, java.util.concurrent.TimeUnit.MILLISECONDS) || host.hasExited()) {
                return true;
            }
            if (failure != null) {
                return true;
            }
        }
        return false;
    }

    Throwable failure() {
        return failure;
    }

    @Override
    public long millis() {
        return now;
    }

    @Override
    public void sleep(long ms) throws InterruptedException {
        if (ms < 0) {
            throw new IllegalArgumentException("negative sleep");
        }
        Thread me = Thread.currentThread();
        synchronized (this) {
            if (driver == null) {
                driver = me; // the game loop: the first thread that sleeps
            }
        }
        if (me != driver) {
            // Another thread: wait until the game loop has moved the time on.
            long target = now + ms;
            synchronized (this) {
                while (now < target) {
                    wait();
                }
            }
            return;
        }
        long target = now + ms;
        if (!Port.inGameCallback()) {
            Port.awaitEvents(); // what the game and the platform queued so far has been delivered
            while (next < timeline.size() && EPOCH + timeline.get(next).atMs <= target) {
                Action a = timeline.get(next++);
                advanceTo(Math.max(now, EPOCH + a.atMs));
                try {
                    a.run.run();
                } catch (Throwable t) {
                    failure = t;
                    finished.countDown();
                }
                Port.awaitEvents();
                if (finished.getCount() == 0) {
                    holdForever();
                }
            }
        }
        advanceTo(target);
    }

    private synchronized void advanceTo(long t) {
        if (t > now) {
            now = t;
            notifyAll();
        }
    }

    /** The run is over: keep the game loop here (no more frames) until the process exits. */
    private static void holdForever() throws InterruptedException {
        Object never = new Object();
        synchronized (never) {
            while (true) {
                never.wait();
            }
        }
    }
}
