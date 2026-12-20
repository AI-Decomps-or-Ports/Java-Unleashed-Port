package unleashed.port;

import javax.microedition.lcdui.DisplayAccess;

/**
 * Starts and drives the game on a {@link Host}. Platforms only talk to this class and Host.
 *
 * <p>Threads: the game runs its own loop thread (it paints each frame there and calls
 * {@link Host#present} from it). The shim has one more thread, the event thread, which runs the
 * MIDlet's lifecycle calls and delivers keys. Every method here only queues work for the event
 * thread and returns at once, so it is safe to call from any thread (an Android UI thread, for
 * example), including from inside {@link Host#present}.
 *
 * <p>Key codes are MIDP's: {@code Canvas.KEY_NUM0..9} (48..57), {@code KEY_STAR} (42),
 * {@code KEY_POUND} (35), and the phone codes the game understands; see docs/KEYS.md.
 *
 * <p>The game keeps its state in static fields, so it can be started once per process.
 */
public final class Port {
    private static volatile Host host;

    private Port() {}

    /** The platform the game runs on (set by {@link #start}). */
    public static Host host() {
        return host;
    }

    /**
     * Starts the game: creates the MIDlet named by the manifest's MIDlet-1 (GloftSOUN) and calls
     * startApp on the event thread. Returns at once; the game then runs on its own thread.
     * The screen size is read from the host now (see {@link #sizeChanged}).
     */
    public static void start(Host h) {
        if (h == null) {
            throw new NullPointerException("host");
        }
        synchronized (Port.class) {
            if (host != null) {
                throw new IllegalStateException("the game was already started in this process");
            }
            host = h;
        }
        Shim.start(h);
    }

    /** A key went down. Safe to call from any thread. */
    public static void keyPressed(int keyCode) {
        DisplayAccess.keyPressed(keyCode);
    }

    /** A key went up. Safe to call from any thread. */
    public static void keyReleased(int keyCode) {
        DisplayAccess.keyReleased(keyCode);
    }

    /**
     * For test runners: waits until every call made so far (keys, pause, resume, ...) has been
     * delivered to the game. Not from the event thread or while painting (inside {@link Host#present}).
     */
    public static void awaitEvents() throws InterruptedException {
        DisplayAccess.awaitEvents();
    }

    /** For test runners: true while the calling thread is painting or delivering an event. */
    public static boolean inGameCallback() {
        return DisplayAccess.holdsLock();
    }

    /**
     * The app went to the background: started sounds are stopped (to be resumed), the canvas gets
     * hideNotify and the MIDlet pauseApp, and no frames are presented until {@link #resume}.
     */
    public static void pause() {
        Shim.pause();
    }

    /** The app came back: startApp, then showNotify (and sizeChanged if the size changed), sounds resume. */
    public static void resume() {
        Shim.resume();
    }

    /**
     * The host's {@link Host#screenWidth()} / {@link Host#screenHeight()} changed: the framebuffer
     * is resized and the shown canvas gets sizeChanged (the game itself decides what to do).
     */
    public static void sizeChanged() {
        Shim.sizeChanged();
    }

    /**
     * Asks the game to quit (MIDlet.destroyApp(true)). The game loop then ends and calls
     * notifyDestroyed, which calls {@link Host#exit}.
     */
    public static void stop() {
        Shim.stop();
    }
}
