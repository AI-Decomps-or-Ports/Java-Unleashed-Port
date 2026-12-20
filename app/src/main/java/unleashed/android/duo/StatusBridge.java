package unleashed.android.duo;

import unleashed.port.StageStatus;

/**
 * Copies what the game reports ({@link StageStatus}, once per game update on the game thread)
 * into {@link GameStatus} for the second screen, and makes the stage's map picture when a new
 * stage's collision map comes in. Installed only while a second screen is shown.
 */
public final class StatusBridge implements StageStatus.Listener {
    /** Longest side of the map picture, in pixels (one pixel per 16x16 tile up to this). */
    static final int MAX_MAP_SIZE = 512;
    public static final int SOLID = 0xFF2A6AD0;
    public static final int SURFACE = 0xFF8FD3FF;
    public static final int OTHER = 0xFF4F8EE0;

    private int mapSerial = -1;

    @Override
    public void onStageStatus(StageStatus s) {
        if (s.active && s.collisionSerial != mapSerial) {
            mapSerial = s.collisionSerial;
            int[] size = new int[2];
            int[] map = buildMap(s, size);
            GameStatus.map = null; // so the reader never pairs the new size with the old picture
            GameStatus.mapWidth = size[0];
            GameStatus.mapHeight = size[1];
            GameStatus.map = map;
        }
        GameStatus.stageName = s.stageName;
        GameStatus.timeMs = s.timeMs;
        GameStatus.rings = s.rings;
        GameStatus.lives = s.lives;
        GameStatus.playerX = s.playerX;
        GameStatus.playerY = s.playerY;
        GameStatus.stageWidth = s.stageWidth;
        GameStatus.stageHeight = s.stageHeight;
        GameStatus.active = s.active;
    }

    /**
     * The stage's layout as a small ARGB picture (size into {@code size}): empty tiles clear,
     * solid tiles azure with their top surfaces light, other shapes (slopes, platforms) between.
     * A stage wider or taller than {@link #MAX_MAP_SIZE} tiles is shrunk by a whole factor, a
     * block of tiles showing its most solid tile.
     */
    static int[] buildMap(StageStatus s, int[] size) {
        int tw = s.collisionWidth, th = s.collisionHeight;
        int k = Math.max(1, (Math.max(tw, th) + MAX_MAP_SIZE - 1) / MAX_MAP_SIZE);
        int w = (tw + k - 1) / k, h = (th + k - 1) / k;
        // 0 empty, 1 other, 2 solid, per picture pixel.
        byte[] kind = new byte[w * h];
        for (int ty = 0; ty < th; ty++) {
            int row = ty / k * w;
            for (int tx = 0; tx < tw; tx++) {
                int code = s.tile(tx, ty);
                int v = code == 1 ? 2 : code == 0 ? 0 : 1;
                int i = row + tx / k;
                if (v > kind[i]) kind[i] = (byte) v;
            }
        }
        int[] argb = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int v = kind[y * w + x];
                if (v == 0) continue;
                boolean top = y == 0 || kind[(y - 1) * w + x] == 0;
                argb[y * w + x] = top ? SURFACE : v == 2 ? SOLID : OTHER;
            }
        }
        size[0] = w;
        size[1] = h;
        return argb;
    }
}
