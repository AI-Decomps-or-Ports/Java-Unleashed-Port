package unleashed.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

/**
 * Leaving a test-play on the phone (TestPlayLeave): every route goes through leave(), which never waits on the
 * UI thread, closes the game screen at once, asks the game to stop, and ends the ":game" process in bounded time
 * even when the game is stuck; a second route (the game's own exit after Back, say) does nothing more.
 */
public class TestPlayLeaveTest {
    @Test
    public void leavesAtOnceAndEndsTheProcessInTime() throws Exception {
        List<String> log = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch ended = new CountDownLatch(1);
        TestPlayLeave l = new TestPlayLeave(() -> log.add("stop game"), () -> log.add("close screen"), () -> {
            log.add("end process");
            ended.countDown();
        }, 300);
        long t0 = System.nanoTime();
        l.leave();
        long ms = (System.nanoTime() - t0) / 1_000_000;
        assertTrue("never waits on the UI thread: " + ms + " ms", ms < 150);
        assertEquals(List.of("stop game", "close screen"), new ArrayList<>(log));
        assertTrue("the process ends within the bound", ended.await(2, TimeUnit.SECONDS));
        assertEquals(List.of("stop game", "close screen", "end process"), new ArrayList<>(log));
    }

    @Test
    public void everyRouteAfterTheFirstDoesNothing() throws Exception {
        List<String> log = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch ended = new CountDownLatch(1);
        TestPlayLeave l = new TestPlayLeave(() -> log.add("stop"), () -> log.add("close"), () -> {
            log.add("end");
            ended.countDown();
        }, 100);
        l.leave(); // Back pressed twice
        l.leave(); // then the game's own exit (AndroidHost.exit -> onGameExit)
        l.leave(); // and the system back
        assertTrue(l.left());
        assertTrue(ended.await(2, TimeUnit.SECONDS));
        Thread.sleep(200);
        assertEquals(List.of("stop", "close", "end"), new ArrayList<>(log));
    }

    @Test
    public void aGameThatIsAlreadyGoneStillLeaves() throws Exception {
        CountDownLatch ended = new CountDownLatch(1), closed = new CountDownLatch(1);
        TestPlayLeave l = new TestPlayLeave(() -> {
            throw new IllegalStateException("the game has ended");
        }, closed::countDown, ended::countDown, 50);
        l.leave();
        assertTrue(closed.await(1, TimeUnit.SECONDS));
        assertTrue(ended.await(2, TimeUnit.SECONDS));
    }
}
