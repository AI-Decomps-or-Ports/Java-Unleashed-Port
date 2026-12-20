package unleashed.port;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.Test;

/** Port's lifecycle and threading with a game-like MIDlet (one test: Port starts once per process). */
public class PortTest {
    static final class TestHost implements Host {
        volatile int width = 176;
        volatile int height = 220;
        volatile int presented;
        volatile int lastW;
        volatile int lastFirstPixel;
        volatile String presentThread;
        final CountDownLatch exited = new CountDownLatch(1);

        public int screenWidth() {
            return width;
        }

        public int screenHeight() {
            return height;
        }

        public void present(int[] argb, int w, int h) {
            presented++;
            lastW = w;
            lastFirstPixel = argb[0];
            presentThread = Thread.currentThread().getName();
        }

        public InputStream openResource(String path) {
            return new ByteArrayInputStream(new byte[0]);
        }

        public String appProperty(String key) {
            return key.equals("MIDlet-1") ? "Test, /icon.png, unleashed.port.TestMIDlet" : null;
        }

        public File storageDir() {
            return new File(System.getProperty("java.io.tmpdir"));
        }

        public SoundPlayer createSoundPlayer(byte[] data, String mimeType) {
            return null;
        }

        public void exit() {
            exited.countDown();
        }
    }

    private static void waitFor(String what, java.util.concurrent.Callable<Boolean> cond) throws Exception {
        long end = System.currentTimeMillis() + 5000;
        while (!cond.call()) {
            if (System.currentTimeMillis() > end) {
                throw new AssertionError("timed out waiting for " + what + "; log " + TestMIDlet.logCopy());
            }
            Thread.sleep(5);
        }
    }

    private static int indexOf(List<String> log, String entry) {
        return log.indexOf(entry);
    }

    @Test
    public void lifecycleKeysAndFrames() throws Exception {
        final TestHost host = new TestHost();
        Port.start(host);
        waitFor("frames", () -> host.presented > 5);
        assertEquals(176, host.lastW);
        assertEquals("frames are presented on the game's thread", "game", host.presentThread);
        assertTrue((host.lastFirstPixel >>> 24) == 0xFF);
        List<String> log = TestMIDlet.logCopy();
        assertEquals("startApp@events", log.get(0));
        assertEquals("showNotify@events", log.get(1));

        // Keys go to the canvas on the event thread, never during a paint.
        for (int i = 0; i < 200; i++) {
            Port.keyPressed(53);
            Port.keyReleased(53);
        }
        Port.keyPressed(-6);
        waitFor("keys", () -> TestMIDlet.instance.canvas.lastKey == -6);
        assertFalse("a key event overlapped a paint", TestMIDlet.instance.canvas.overlap);
        assertTrue(TestMIDlet.logCopy().contains("keyPressed 53@events"));

        // Pause: hideNotify, pauseApp; no frames while paused.
        Port.pause();
        waitFor("pause", () -> TestMIDlet.logCopy().contains("pauseApp@events"));
        log = TestMIDlet.logCopy();
        assertTrue(indexOf(log, "hideNotify@events") < indexOf(log, "pauseApp@events"));
        int before = host.presented;
        Thread.sleep(100);
        assertEquals("no frames in the background", before, host.presented);
        Port.keyPressed(50); // dropped: not shown
        Thread.sleep(50);
        assertFalse(TestMIDlet.logCopy().contains("keyPressed 50@events"));

        // Resume: startApp, then showNotify; frames again.
        Port.resume();
        waitFor("resumed frames", () -> host.presented > before + 3);
        log = TestMIDlet.logCopy();
        int resumeStart = log.lastIndexOf("startApp@events");
        assertTrue(resumeStart > indexOf(log, "pauseApp@events"));
        assertTrue(log.lastIndexOf("showNotify@events") > resumeStart);

        // Size change: sizeChanged on the event thread, frames at the new size.
        host.width = 300;
        Port.sizeChanged();
        waitFor("resize", () -> host.lastW == 300);
        assertTrue(TestMIDlet.logCopy().contains("sizeChanged 300x220@events"));

        // Stop: destroyApp, the loop ends and calls notifyDestroyed, which calls Host.exit.
        Port.stop();
        assertTrue("Host.exit was called", host.exited.await(5, TimeUnit.SECONDS));
        assertTrue(TestMIDlet.logCopy().contains("destroyApp@events"));
    }
}
