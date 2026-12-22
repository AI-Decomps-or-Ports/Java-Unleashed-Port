package unleashed.editor;

/**
 * Collision shapes of a cell (16 x 16 px, or 20 x 20 for the 240x320 build's stages). 0 to 2 are the stage description's collision codes
 * (the original's); the others are the editor's painted ground, which it saves as codes plus
 * ground paths ({@link Ground}): the tile's own ground as the original stages have it, a one-way
 * floor, and slopes (our own hand-written shapes, not game data).
 */
public final class Shapes {
    private Shapes() {}

    public static final int EMPTY = 0;
    /** Solid on both layers (code 1). */
    public static final int SOLID = 1;
    /** Solid, kills on touch: spike pits (code 2). */
    public static final int DEADLY = 2;
    /** The tile's own ground (path pieces) as the original stages have it ({@link TileShapes}). */
    public static final int TILE = 16;
    /** A one-way floor along the cell's top. */
    public static final int PLATFORM = 17;
    /** 45 degree slope rising to the right. */
    public static final int SLOPE_UP = 18;
    /** 45 degree slope falling to the right. */
    public static final int SLOPE_DOWN = 19;
    /** 22.5 degree slope rising to the right, lower half (0 to 8 px) and upper half (8 to 16 px). */
    public static final int SLOPE_UP_LOW = 20, SLOPE_UP_HIGH = 21;
    /** 22.5 degree slope falling to the right, upper half (16 to 8 px) and lower half (8 to 0 px). */
    public static final int SLOPE_DOWN_HIGH = 22, SLOPE_DOWN_LOW = 23;

    /** The shapes, in palette order. */
    public static final int[] LIST = {EMPTY, SOLID, DEADLY, TILE, PLATFORM, SLOPE_UP, SLOPE_DOWN, SLOPE_UP_LOW, SLOPE_UP_HIGH, SLOPE_DOWN_HIGH, SLOPE_DOWN_LOW};

    public static String name(int shape) {
        switch (shape) {
            case EMPTY: return "EMPTY";
            case SOLID: return "SOLID";
            case DEADLY: return "DEADLY";
            case TILE: return "TILE";
            case PLATFORM: return "PLATFORM";
            case SLOPE_UP: return "SLOPE UP";
            case SLOPE_DOWN: return "SLOPE DOWN";
            case SLOPE_UP_LOW: return "SLOPE UP LOW";
            case SLOPE_UP_HIGH: return "SLOPE UP HIGH";
            case SLOPE_DOWN_HIGH: return "SLOPE DOWN HIGH";
            case SLOPE_DOWN_LOW: return "SLOPE DOWN LOW";
            default: return "CODE " + shape;
        }
    }

    /** The collision code a shape is saved as (painted ground is code 0 plus a path). */
    public static int code(int shape) {
        return shape == SOLID ? 1 : shape == DEADLY ? 2 : 0;
    }

    /** A shape painted as ground paths. */
    public static boolean painted(int shape) {
        return shape >= TILE && shape <= SLOPE_DOWN_LOW;
    }

    /**
     * The ground line of a drawn shape in cell pixels {x0, y0, x1, y1}, left to right, on the last
     * empty row above the surface (as path points are); null for the others.
     */
    static int[] line(int shape) {
        return line(shape, 16);
    }

    /** {@link #line(int)} for a cell of {@code tile} px (the half-height slopes meet at tile / 2). */
    static int[] line(int shape, int tile) {
        int[] l = line16(shape);
        if (l == null || tile == 16) return l;
        int[] o = new int[4];
        for (int i = 0; i < 4; i++) {
            int v = l[i];
            o[i] = v == 16 ? tile : v == 15 ? tile - 1 : v == 7 ? tile / 2 - 1 : v;
        }
        return o;
    }

    private static int[] line16(int shape) {
        switch (shape) {
            case PLATFORM: return new int[] {0, -1, 16, -1};
            case SLOPE_UP: return new int[] {0, 15, 16, -1};
            case SLOPE_DOWN: return new int[] {0, -1, 16, 15};
            case SLOPE_UP_LOW: return new int[] {0, 15, 16, 7};
            case SLOPE_UP_HIGH: return new int[] {0, 7, 16, -1};
            case SLOPE_DOWN_HIGH: return new int[] {0, -1, 16, 7};
            case SLOPE_DOWN_LOW: return new int[] {0, 7, 16, 15};
            default: return null;
        }
    }

    /** A 16 x 16 ARGB picture of a shape for the palettes (the overlay's colours). */
    public static int[] picture(int shape) {
        int[] px = new int[256];
        int[] l = line(shape);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int c = 0;
                if (shape == SOLID) c = ChunkRenderer.C_SOLID | 0xFF000000;
                else if (shape == DEADLY) c = ChunkRenderer.C_DEADLY | 0xFF000000;
                else if (shape == TILE) c = (x + y) % 4 == 0 ? 0xFF30E0FF : 0;
                else if (l != null) {
                    double dx = l[2] - l[0], dy = l[3] - l[1], len = Math.hypot(dx, dy);
                    double dist = ((x - l[0]) * -dy / len) + ((y - l[1]) * dx / len);
                    if (dist > 0.5) c = dist <= 2 ? 0xFFFFFFFF : 0xFFF8E030;
                }
                px[x + y * 16] = c;
            }
        }
        return px;
    }
}
