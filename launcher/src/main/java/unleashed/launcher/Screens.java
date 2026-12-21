package unleashed.launcher;

/**
 * A platform's own screens (the PC's main menu, settings and key bindings): asked first on every
 * frame and on BACK. Screen numbers of the platform's own screens start at {@link #FIRST}.
 */
public interface Screens {
    int FIRST = 100;

    /** Draws screen {@code screen} if this platform has its own; false to use the shared one. */
    boolean draw(int screen);

    /** BACK on screen {@code screen}; true if handled here, false for the shared handling. */
    boolean back(int screen);
}
