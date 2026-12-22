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

    /** True if the player's 240x320 jar is installed (VERSION: MOBILE can be chosen). */
    boolean hasHdJar();

    /** Removes the 240x320 jar (the prefs go back to VERSION: CLASSIC: the launcher does that). */
    void forgetHdJar();

    /** Starts the game (the launcher hides until it ends). */
    void play();

    /** Leaves the launcher. */
    void quit();

    /** The title music should start or stop (setting changed, game data installed or removed). */
    void musicChanged();

    /** Sound test: plays track {@code track} (-1 back to the launcher music, -2 silence). */
    void playTrack(int track);

    /**
     * True where both MUSIC SOUND choices can be played here: PHONE (the phones' MIDI sound, Android's
     * own synthesizer) and PC (Java's Gervill, the PC version's). Only then does SOUND show the row.
     */
    default boolean musicSounds() {
        return false;
    }

    /** Sound test: the track playing now, or -1. */
    int playingTrack();

    /** The launcher's own menu sounds ({@link Ui#SND_MOVE} and the others): plays one at once, over the music. */
    default void uiSound(int sound) {}

    /**
     * The main menu's picture: the game's logo from the player's own 240x320 jar, in whole launcher pixels, in
     * the middle of the box {@code x, y, w, h} (virtual units). False without that jar (nothing is drawn).
     */
    default boolean drawTitle(Gfx g, float x, float y, float w, float h) {
        return false;
    }

    /** The game width that fills this screen at 220 lines high (even, 176 to 528). */
    int widescreenWidth();

    /** True for a touch screen (Android): the OPTIONS screen shows the touch controls' rows. */
    boolean touchScreen();

    /** PC: the window / fullscreen setting changed (the launcher window follows it). */
    void displayChanged();

    /** The keys and buttons for the CONTROLS screen: {what, keys}. */
    String[][] controls();

    /** The app's name ("Sonic Unleashed") and the build kind for the credits' version line (null: none). */
    String appName();

    String versionKind();

    /** Android: opens the touch controls' layout editor. */
    default void editTouchLayout() {}

    /** Android: opens the layout editor for the Werehog stages' layout ({@code werehog}) or the day stages'. */
    default void editTouchLayout(boolean werehog) {
        editTouchLayout();
    }

    /** Android: that touch layout back to its first places and sizes. */
    default void resetTouchLayout(boolean werehog) {}

    /**
     * Android (OPTIONS > TOUCH): draws a preview of a touch layout in the box {@code x, y, w, h} (virtual
     * units): a screen of this device's shape with the buttons where they are saved, in the chosen style
     * and opacity.
     */
    default void drawTouchPreview(Gfx g, float x, float y, float w, float h, boolean werehog) {}

    /**
     * The controller's buttons for OPTIONS > CONTROLLER (Android; the PC draws its own SETTINGS), or null
     * where controllers aren't read.
     */
    default BindTabs.PadBinds padBinds() {
        return null;
    }

    // ---- REPORT BUG (nothing is sent unless the player chooses to) ----

    /** A freshly collected report: the platform's fixed diagnostics and the last crash. */
    BugReport bugReport();

    /** Copies text to the clipboard; false if that isn't possible. */
    boolean copyText(String text);

    /** Opens an https address in the browser; false if there is none. */
    boolean openUrl(String url);

    // ---- UPDATES (docs/UPDATES.md); the platform reports back through Launcher.updates.set ----

    default void checkForUpdates() {}

    default void downloadUpdate() {}

    default void installUpdate() {}

    default void cancelUpdate() {}

    default void automaticUpdatesChanged(boolean enabled) {}

    /** True if an update is downloaded and installed in the app (Android); false: its release page is opened (PC). */
    boolean updatesInstallInApp();

    // ---- the desktop style (the PC); a phone never takes these paths ----

    /**
     * True for a desktop computer: a hint bar with keys ([Esc] BACK, [Tab] ...) instead of the phone's
     * soft-key bar, and leaving asks first.
     */
    default boolean desktop() {
        return false;
    }

    /**
     * BUTTON STYLE: AUTO: the controller used last (or, before one is used, a connected one) is a
     * PlayStation controller, so CONTROLLER shows its CROSS CIRCLE SQUARE TRIANGLE glyphs.
     */
    default boolean playstationPad() {
        return false;
    }

    /** Desktop: the last input came from a controller (hints show its buttons). */
    default boolean padInUse() {
        return false;
    }

    /** Desktop: the hint bar's FULLSCREEN was chosen. */
    default void toggleFullscreen() {}

    /** Screens the platform draws itself (or draws its own way), or null. */
    default Screens screens() {
        return null;
    }

    /**
     * True if this platform has the stage editor and it can open now (the game file is installed): the
     * main menu then shows the EDITOR drawer ({@link EditorDrawer}). The launcher is the only way in; the
     * game never opens it.
     */
    default boolean hasEditor() {
        return false;
    }

    /** Opens the stage editor (only when {@link #hasEditor}). */
    default void openEditor() {
    }
}
