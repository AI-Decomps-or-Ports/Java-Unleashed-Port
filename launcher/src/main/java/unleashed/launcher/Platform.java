package unleashed.launcher;

import java.io.File;

/**
 * What a platform does for the launcher ({@link Launcher}): files, the file picker, starting the
 * game, sound. Called on the launcher's UI thread. Actions that open windows (the file picker) or
 * start things must not block: they run later, and report back through the launcher's methods
 * ({@link Launcher#fileChosen}, {@link Launcher#hdJarChosen}) on the UI thread.
 */
public interface Platform {
    /** "PC" or "Android": used in the launcher's words ("this PC port"). */
    String name();

    /** "computer" or "phone". */
    String device();

    /** The port's version ("0.3.0") and the git commit it was built from (or null). */
    String version();

    String commit();

    /** A clock for the animations, in milliseconds. */
    long uptimeMillis();

    /** Where the unpacked game data lives (GameFile.install writes it). */
    File gameDir();

    /** Opens the file picker for the 1.2.9 game file; later calls {@link Launcher#fileChosen}. */
    void chooseGameFile();

    /** Opens the file picker for the 240x320 jar; later calls {@link Launcher#hdJarChosen}. */
    void chooseHdJar();

    /** True if the player's 240x320 jar is installed (ART: MOBILE JAVA can be chosen). */
    boolean hasHdJar();

    /** Removes the 240x320 jar (the prefs go back to JAVA CLASSIC: the launcher does that). */
    void forgetHdJar();

    /** Starts the game (the launcher hides until it ends). */
    void play();

    /** Leaves the launcher. */
    void quit();

    /** The title music should start or stop (setting changed, game data installed or removed). */
    void musicChanged();

    /** Sound test: plays track {@code track} (-1 back to the launcher music, -2 silence). */
    void playTrack(int track);

    /** Sound test: the track playing now, or -1. */
    int playingTrack();

    /** The game width that fills this screen at 220 lines high (even, 176 to 528). */
    int widescreenWidth();

    /** True for a touch screen (Android): the OPTIONS screen shows the touch controls' rows. */
    boolean touchScreen();

    /** PC: the window / fullscreen setting changed (the launcher window follows it). */
    void displayChanged();

    /** The keys and buttons for the CONTROLS screen: {what, keys}. */
    String[][] controls();
}
