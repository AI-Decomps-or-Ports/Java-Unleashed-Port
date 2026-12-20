package javax.microedition.lcdui;

/**
 * Not MIDP: the shim's own entry points into the display, used by {@code unleashed.port.Port}.
 * Applications and platforms don't call this; platforms use Port.
 */
public final class DisplayAccess {
    private DisplayAccess() {
    }

    /** Sets the screen size before the application starts. */
    public static void init(int width, int height) {
        synchronized (Display.LOCK) {
            if (width <= 0 || height <= 0) {
                throw new IllegalArgumentException("screen size " + width + "x" + height);
            }
            Display.screenWidth = width;
            Display.screenHeight = height;
            Display.framebuffer = Display.newFramebuffer(width, height);
            Display.foreground = true;
        }
    }

    public static void startEventThread() {
        EventQueue.start();
    }

    public static void stopEventThread() {
        EventQueue.stop();
    }

    /** Runs {@code r} on the event thread, holding the display lock. */
    public static void post(Runnable r) {
        EventQueue.post(r);
    }

    /** True when the calling thread holds the display lock (it is painting or running an event). */
    public static boolean holdsLock() {
        return Thread.holdsLock(Display.LOCK);
    }

    /**
     * Waits until every event queued before this call has run on the event thread. Must not be
     * called on the event thread or while holding the display lock (it would wait for itself).
     * Returns at once when the event thread is not running (before the start, after the end).
     */
    public static void awaitEvents() throws InterruptedException {
        if (EventQueue.isEventThread() || holdsLock()) {
            throw new IllegalStateException("awaitEvents on the event thread or holding the display lock");
        }
        if (!EventQueue.isRunning()) {
            return;
        }
        final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        EventQueue.post(new Runnable() {
            public void run() {
                done.countDown();
            }
        });
        while (!done.await(50, java.util.concurrent.TimeUnit.MILLISECONDS)) {
            if (!EventQueue.isRunning()) {
                return; // stopped meanwhile
            }
        }
    }

    /** Queues a key press for the shown canvas. */
    public static void keyPressed(final int keyCode) {
        EventQueue.post(new Runnable() {
            public void run() {
                Display.deliverKey(0, keyCode);
            }
        });
    }

    /** Queues a key release for the shown canvas. */
    public static void keyReleased(final int keyCode) {
        EventQueue.post(new Runnable() {
            public void run() {
                Display.deliverKey(1, keyCode);
            }
        });
    }

    /** Call on the event thread: hideNotify (false) or sizeChanged-if-needed + showNotify (true). */
    public static void setForeground(boolean foreground) {
        synchronized (Display.LOCK) {
            Display.setForeground(foreground);
        }
    }

    /** Call on the event thread: the screen has a new size. */
    public static void resize(int width, int height) {
        synchronized (Display.LOCK) {
            Display.resize(width, height);
        }
    }

    public static int screenWidth() {
        return Display.screenWidth;
    }

    public static int screenHeight() {
        return Display.screenHeight;
    }
}
