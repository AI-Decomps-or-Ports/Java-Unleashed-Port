package unleashed.hdart;

/**
 * Read-only view of one decoded sprite (the game's own Sprite class, through HdArtBridge in the
 * unnamed package). Used both for the v1.2.9 ("Classic") sprite being drawn and for its v1.2.5
 * ("Mobile Java") counterpart. Coordinates are in that sprite's own pixels.
 */
public interface SpriteView {
    int moduleCount();
    int frameCount();
    int animCount();
    int aframeCount(int anim);
    /** Duration of an animation frame in frame-time units (40 ms). */
    int aframeTime(int anim, int aframe);
    int aframeFrame(int anim, int aframe);
    int aframeX(int anim, int aframe);
    int aframeY(int anim, int aframe);
    int aframeFlags(int anim, int aframe);
    int paletteCount();
    int frameRectCount(int frame);

    /**
     * Box (min x, min y, max x, max y) of frame {@code frame} drawn at 0, 0 with
     * {@code flipFlags}, offset by (dx, dy) first; null when the frame draws nothing.
     */
    int[] frameBounds(int frame, int dx, int dy, int flipFlags);

    /**
     * Draws frame {@code frame} with palette {@code palette} and {@code flipFlags} at (dx, dy) into a
     * new ARGB buffer covering {@code box} (from {@link #frameBounds}).
     */
    int[] renderFrame(int frame, int palette, int dx, int dy, int flipFlags, int[] box);

    /** The number of modules (or nested frames) frame {@code frame} draws one after the other; 0 if unknown. */
    default int frameModuleCount(int frame) {
        return 0;
    }

    /** As {@link #frameBounds}, for the {@code index}th module of frame {@code frame} alone; null if unknown or empty. */
    default int[] frameModuleBounds(int frame, int index, int dx, int dy, int flipFlags) {
        return null;
    }

    /** As {@link #renderFrame}, for the {@code index}th module of frame {@code frame} alone. */
    default int[] renderFrameModule(int frame, int index, int palette, int dx, int dy, int flipFlags, int[] box) {
        return null;
    }
}
