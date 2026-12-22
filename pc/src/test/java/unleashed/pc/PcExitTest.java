package unleashed.pc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

/**
 * The game process's end (PcExit): bounded whatever hangs, never waiting on the caller's thread (the Swing
 * thread), steps first, one end only. The fake Ender stands in for System.exit and Runtime.halt.
 */
public class PcExitTest {
    private static final class Fake implements PcExit.Ender {
        final CountDownLatch exited = new CountDownLatch(1), halted = new CountDownLatch(1);
        final List<String> log = Collections.synchronizedList(new ArrayList<>());
        final boolean exitHangs;

        Fake(boolean exitHangs) {
            this.exitHangs = exitHangs;
        }

        @Override
        public void exit(int code) {
            log.add("exit " + code);
            exited.countDown();
            if (exitHangs) sleepForever(); // a shutdown that never finishes
        }

        @Override
        public void halt(int code) {
            log.add("halt " + code);
            halted.countDown();
        }
    }

    @Test
    public void stepsRunThenTheProcessEnds() throws Exception {
        Fake f = new Fake(false);
        PcExit e = new PcExit(f, 300, 5000);
        e.beforeExit(() -> f.log.add("stop drawing"));
        e.beforeExit(() -> f.log.add("stop controllers"));
        e.now(0);
        assertTrue(f.exited.await(2, TimeUnit.SECONDS));
        assertEquals(List.of("stop drawing", "stop controllers", "exit 0"), new ArrayList<>(f.log));
    }

    @Test
    public void nowNeverWaitsOnTheCallersThread() throws Exception {
        Fake f = new Fake(true);
        PcExit e = new PcExit(f, 1000, 3000);
        e.beforeExit(PcExitTest::sleepForever);
        long t0 = System.nanoTime();
        e.now(0); // called on the Swing thread in the app
        assertTrue("returns at once", (System.nanoTime() - t0) / 1_000_000 < 200);
        assertTrue(e.started());
    }

    @Test
    public void stuckStepsAndAStuckExitStillEndTheProcessInTime() throws Exception {
        Fake f = new Fake(true);
        PcExit e = new PcExit(f, 200, 1500);
        e.beforeExit(PcExitTest::sleepForever); // the render thread stuck in a buffer flip
        e.beforeExit(PcExitTest::sleepForever); // SDL stuck in a read
        long t0 = System.nanoTime();
        e.now(0);
        assertTrue("System.exit is reached after the stuck steps' time", f.exited.await(2, TimeUnit.SECONDS));
        assertTrue("halted when the exit itself hangs", f.halted.await(3, TimeUnit.SECONDS));
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertTrue("bounded: " + ms + " ms", ms < 2500);
    }

    @Test
    public void onlyTheFirstEndCounts() throws Exception {
        Fake f = new Fake(false);
        PcExit e = new PcExit(f, 100, 5000);
        e.now(0);
        e.now(1);
        e.after(10, 2);
        assertTrue(f.exited.await(2, TimeUnit.SECONDS));
        Thread.sleep(300);
        assertEquals(List.of("exit 0"), new ArrayList<>(f.log));
    }

    @Test
    public void afterEndsTheProcessWithoutTheSwingThread() throws Exception {
        Fake f = new Fake(false);
        PcExit e = new PcExit(f, 100, 5000);
        long t0 = System.nanoTime();
        e.after(300, 0); // closing the window: the game didn't quit in time
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 200);
        assertTrue(f.exited.await(2, TimeUnit.SECONDS));
        assertTrue((System.nanoTime() - t0) / 1_000_000 >= 300);
    }

    private static void sleepForever() {
        try {
            Thread.sleep(Long.MAX_VALUE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
