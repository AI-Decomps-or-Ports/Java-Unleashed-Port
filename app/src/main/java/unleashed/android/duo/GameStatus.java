package unleashed.android.duo;

/**
 * What the second screen shows about the running game. The game side (through the port) writes
 * these; the second screen reads them every frame. Plain volatile fields: one writer, one reader.
 * Until the game fills them in, {@link #active} stays false and the screen shows a waiting card.
 */
public final class GameStatus {
    private GameStatus() {}

    /** True while a stage is being played (not in menus). */
    public static volatile boolean active;
    /** The stage's name, as the game shows it ("LV1 - CHUN-NAN"), or null. */
    public static volatile String stageName;
    /** Time in the stage, in milliseconds. */
    public static volatile long timeMs;
    /** Rings held. */
    public static volatile int rings;
    /** Lives left. */
    public static volatile int lives;
    /** The player's position and the stage's size, in pixels (for the map's dot). */
    public static volatile int playerX, playerY, stageWidth, stageHeight;
    /**
     * A small picture of the stage's layout (ARGB, mapWidth x mapHeight), or null. Replaced as a whole
     * when a stage loads; never changed in place.
     */
    public static volatile int[] map;
    public static volatile int mapWidth, mapHeight;

    /** Clears everything (back to menus, or the game ended). */
    public static void clear() {
        active = false;
        stageName = null;
        timeMs = 0;
        rings = 0;
        lives = 0;
        playerX = playerY = stageWidth = stageHeight = 0;
        map = null;
        mapWidth = mapHeight = 0;
    }
}
