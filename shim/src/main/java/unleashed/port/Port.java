package unleashed.port;

/**
 * Starts and drives the game on a {@link Host}. Platforms only talk to this class and Host.
 *
 * <p>Key codes are MIDP's: {@code Canvas.KEY_NUM0..9}, {@code KEY_STAR}, {@code KEY_POUND}, and the
 * negative phone codes the game understands (see docs/KEYS.md once written).
 */
public final class Port {
    private static Host host;

    private Port() {}

    /** The platform the game runs on (set by {@link #start}). */
    public static Host host() {
        return host;
    }

    /** Starts the game (creates the MIDlet and calls startApp). Returns at once; the game runs on its own thread. */
    public static void start(Host h) {
        host = h;
        throw new UnsupportedOperationException("not implemented yet (helper 1)");
    }

    /** A key went down. Safe to call from any thread. */
    public static void keyPressed(int keyCode) {
        throw new UnsupportedOperationException("not implemented yet (helper 1)");
    }

    /** A key went up. Safe to call from any thread. */
    public static void keyReleased(int keyCode) {
        throw new UnsupportedOperationException("not implemented yet (helper 1)");
    }

    /** The app went to the background (calls hideNotify and pauseApp). */
    public static void pause() {
        throw new UnsupportedOperationException("not implemented yet (helper 1)");
    }

    /** The app came back (calls startApp and showNotify). */
    public static void resume() {
        throw new UnsupportedOperationException("not implemented yet (helper 1)");
    }
}
