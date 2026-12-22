package unleashed.port;

import java.io.File;
import java.io.InputStream;

/**
 * What a platform (the Android app, or the desktop test runner) provides to the game.
 *
 * <p>The shim (javax.microedition.* in this module) draws every frame in software into an ARGB
 * framebuffer and hands it to {@link #present}; the platform only scales it onto its screen. All
 * other phone services the game uses go through here too.
 */
public interface Host {
    /** Width of the game's screen in pixels (176 on the original phone; wider for widescreen). */
    int screenWidth();

    /** Height of the game's screen in pixels (220 on the original phone). */
    int screenHeight();

    /**
     * A frame is finished. {@code argb} is {@code width * height} pixels, row by row; the array is
     * reused for the next frame, so copy what you keep. Called on the game's thread.
     */
    void present(int[] argb, int width, int height);

    /**
     * PORT (HUD = MOBILE with the CLASSIC art, docs/ART.md "HUD layer"): only for a platform that called
     * {@code DisplayAccess.setHudLayerSupported(true)}. Called right before each {@link #present}: the
     * MOBILE HUD to draw over that frame, {@code width x height} ARGB (5/4 the frame, alpha 0 =
     * see-through, the array reused), or null for none. The platform scales it at its own pixels and
     * places it on the frame as {@link HudLayerFit} says; never blurred.
     */
    default void presentHud(int[] argb, int width, int height) {
    }

    /** Opens one of the game's data files by its path in the jar ("/0", "/EN", ...), or null. */
    InputStream openResource(String path);

    /** A property from the game's jar manifest (for example "MIDlet-Version"), or null. */
    String appProperty(String key);

    /** Folder where saves (RecordStores) are kept. */
    File storageDir();

    /** Creates a sound for {@code data} (the game uses "audio/midi"); never null. */
    SoundPlayer createSoundPlayer(byte[] data, String mimeType);

    /** The game asked to quit (MIDlet.notifyDestroyed). */
    void exit();
}
