package unleashed.pc.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;

/** Back from test-play only once the game's process has ended. */
public class TestPlayWatchTest {
    /** A game process that runs until {@link #end}. */
    static final class FakeGame extends Process {
        volatile boolean alive = true;
        final CompletableFuture<Process> exit = new CompletableFuture<>();

        void end() {
            alive = false;
            exit.complete(this);
        }

        @Override public OutputStream getOutputStream() { return OutputStream.nullOutputStream(); }
        @Override public InputStream getInputStream() { return InputStream.nullInputStream(); }
        @Override public InputStream getErrorStream() { return InputStream.nullInputStream(); }
        @Override public int waitFor() { exit.join(); return 0; }
        @Override public int exitValue() { if (alive) throw new IllegalThreadStateException(); return 0; }
        @Override public void destroy() { end(); }
        @Override public boolean isAlive() { return alive; }
        @Override public CompletableFuture<Process> onExit() { return exit; }
    }

    @Test
    public void notOverWhileTheGameRuns() {
        TestPlayWatch w = new TestPlayWatch();
        assertFalse("nothing started", w.over());
        FakeGame g = new FakeGame();
        AtomicInteger ended = new AtomicInteger();
        w.started(g, ended::incrementAndGet);
        assertFalse("the editor got the focus while the game runs: not back yet", w.over());
        assertTrue(w.running());
        assertEquals(0, ended.get());
        g.end();
        assertEquals("the end is told once", 1, ended.get());
        assertTrue("the game ended: back", w.over());
        assertFalse(w.running());
        w.takenBack();
        assertFalse("taken back: the next focus gain does nothing", w.over());
    }

    @Test
    public void aSecondPlayWaitsForItsOwnGame() {
        TestPlayWatch w = new TestPlayWatch();
        FakeGame first = new FakeGame(), second = new FakeGame();
        w.started(first, null);
        w.started(second, null);
        first.end();
        assertFalse("the first game's end isn't the second's", w.over());
        second.end();
        assertTrue(w.over());
    }

    @Test
    public void unknownProcessIsOverAtOnce() {
        TestPlayWatch w = new TestPlayWatch();
        w.started(null, null);
        assertTrue(w.over());
    }
}
