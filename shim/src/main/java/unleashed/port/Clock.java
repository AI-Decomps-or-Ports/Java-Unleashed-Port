package unleashed.port;

/**
 * Not MIDP: the time the game and the shim see. By default this is exactly
 * {@link System#currentTimeMillis()} and {@link Thread#sleep(long)} (Android and the normal
 * desktop runs). A test runner can install a {@link Source}, such as the desktop runner's fixed
 * clock ({@code --fixed-clock}), in which time only moves when the game sleeps, so a run is the
 * same frame for frame every time.
 *
 * <p>Every time source the game uses goes through here (the game's calls are listed in
 * docs/GAME-CHANGES.md, "Clock"); the shim's own (the stale-repaint age, RecordStore's
 * last-modified time) too.
 */
public final class Clock {
    /** Where the time comes from. */
    public interface Source {
        /** The current time in milliseconds. */
        long millis();

        /** Waits {@code ms} milliseconds (the thread may hold the display lock: see {@link #sleep}). */
        void sleep(long ms) throws InterruptedException;
    }

    private static volatile Source source;

    private Clock() {
    }

    /** Installs a source; null goes back to the system clock. Set it before {@link Port#start}. */
    public static void setSource(Source s) {
        source = s;
    }

    /** True when a source other than the system clock is installed. */
    public static boolean isVirtual() {
        return source != null;
    }

    /** The current time in milliseconds: {@code System.currentTimeMillis()} unless a source is installed. */
    public static long millis() {
        Source s = source;
        return s == null ? System.currentTimeMillis() : s.millis();
    }

    /**
     * Sleeps {@code ms} milliseconds: {@code Thread.sleep(ms)} unless a source is installed. The game
     * also sleeps inside a paint (holding the display lock), so a source must not wait there for the
     * event thread.
     */
    public static void sleep(long ms) throws InterruptedException {
        Source s = source;
        if (s == null) {
            Thread.sleep(ms);
        } else {
            s.sleep(ms);
        }
    }
}
