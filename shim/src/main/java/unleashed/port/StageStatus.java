package unleashed.port;

/**
 * What the game reports about the stage being played, for a platform's extra displays (the
 * Retroid Pocket Duo's second screen). Not part of MIDP: the port's game code fills one instance
 * through read-only hooks (game/StatusReport, docs/GAME-CHANGES.md "Status for the second
 * screen") and hands it to {@link #listener} once per game update, on the game thread.
 *
 * <p>With no listener set (the default) the game does not even look at its state for this.
 * The listener must copy what it needs and return quickly: the instance is reused, and the call
 * is made with the game's frame lock held (like {@link Host#present}).
 */
public final class StageStatus {
    /** Gets the status after each game update. */
    public interface Listener {
        void onStageStatus(StageStatus status);
    }

    /** Set by the platform; null for none. */
    public static volatile Listener listener;

    /** True while a stage is being played or is paused (not in menus, loading or results). */
    public boolean active;
    /** The stage's title as the game's stage menus show it, or null if it has none. */
    public String stageName;
    /** The stage's number (the game's level index, from 0), or -1. */
    public int stageIndex = -1;
    /** Time on the stage's clock, in milliseconds. */
    public long timeMs;
    public int rings;
    public int lives;
    /** The player's centre and the stage's size, in pixels. */
    public int playerX, playerY, stageWidth, stageHeight;

    /**
     * The stage's collision map: {@code collisionWidth} x {@code collisionHeight} tiles of 16 x 16
     * pixels, 2 bits per tile, 4 tiles per byte from the lowest bits up, row by row (tile index
     * {@code x + y * collisionWidth}). Codes: 0 empty, 1 solid, 2 and 3 other shapes (slopes and
     * platforms). The game's own array: read it, never change it. Null when not in a stage.
     */
    public byte[] collision;
    public int collisionWidth, collisionHeight;
    /** Changes whenever {@link #collision} is a new map (a stage was loaded). */
    public int collisionSerial;

    /** The code of tile ({@code x}, {@code y}) in {@link #collision}; 1 (solid) outside it. */
    public int tile(int x, int y) {
        if (collision == null || x < 0 || y < 0 || x >= collisionWidth || y >= collisionHeight) {
            return 1;
        }
        int i = x + y * collisionWidth;
        if (i / 4 >= collision.length) {
            return 0;
        }
        return (collision[i / 4] >> ((i % 4) * 2)) & 3;
    }
}
