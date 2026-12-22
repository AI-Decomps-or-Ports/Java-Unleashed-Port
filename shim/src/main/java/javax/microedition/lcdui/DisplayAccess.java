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
            Display.framebuffer = Display.newFramebuffer(Display.devSize(width), Display.devSize(height));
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

    /**
     * PORT (ART: MOBILE JAVA): draw the screen at {@code num/den} times the game's size (call before
     * the game starts; 1/1 = plain). The game keeps its own coordinates; Host.present gets the bigger
     * frame.
     */
    public static void setRenderScale(int num, int den) {
        synchronized (Display.LOCK) {
            if (num <= 0 || den <= 0) {
                throw new IllegalArgumentException("render scale " + num + "/" + den);
            }
            Display.renderNum = num;
            Display.renderDen = den;
            Display.framebuffer = Display.newFramebuffer(Display.devSize(Display.screenWidth), Display.devSize(Display.screenHeight));
        }
    }

    /**
     * Tools: a mutable image that stands in for the screen at the current render scale (its
     * Graphics takes game coordinates for a {@code width x height} game screen; its pixels are the
     * device pixels).
     */
    public static Image createScreenImage(int width, int height) {
        Image img = Image.createImage(Display.devSize(width), Display.devSize(height));
        img.renderNum = Display.renderNum;
        img.renderDen = Display.renderDen;
        return img;
    }

    /**
     * PORT (SETTINGS IN GAME): copies the screen's pixels (device pixels: what was drawn last) into
     * {@code into}, or into a new array when it is null or another size; returns the array. Call
     * while painting (on the game's thread).
     */
    public static int[] copyScreen(int[] into) {
        synchronized (Display.LOCK) {
            int[] fb = Display.framebuffer;
            int[] out = into != null && into.length == fb.length ? into : new int[fb.length];
            System.arraycopy(fb, 0, out, 0, fb.length);
            return out;
        }
    }

    /**
     * PORT (SETTINGS IN GAME): puts pixels saved by {@link #copyScreen} back on the screen; false
     * (nothing drawn) if the screen's size changed since. Call while painting.
     */
    public static boolean restoreScreen(int[] pixels) {
        synchronized (Display.LOCK) {
            int[] fb = Display.framebuffer;
            if (pixels == null || pixels.length != fb.length) {
                return false;
            }
            System.arraycopy(pixels, 0, fb, 0, fb.length);
            return true;
        }
    }

    public static int renderScaleNum() {
        return Display.renderNum;
    }

    public static int renderScaleDen() {
        return Display.renderDen;
    }

    public static int screenWidth() {
        return Display.screenWidth;
    }

    public static int screenHeight() {
        return Display.screenHeight;
    }
}
