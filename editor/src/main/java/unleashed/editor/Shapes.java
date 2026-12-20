package unleashed.editor;

import unleashed.advance.stage.CollisionMap;

/**
 * Collision shapes of a cell (16 x 16 px). 0 to 2 are the original's tile codes; 3 takes the
 * ground the tile has in the original stages ({@link TileShapes}); the others are drawn shapes
 * of our own (hand-written, not game data). All non-original shapes are made into collision
 * pixels by the stage builder ({@link DocBuilder}).
 */
public final class Shapes {
    private Shapes() {}

    public static final int EMPTY = 0;
    /** Solid on both layers (original code 1). */
    public static final int SOLID = 1;
    /** Solid with a deadly floor on top: spike pits (original code 2; the player dies on touch). */
    public static final int DEADLY = 2;
    /** The tile's own ground, learned from the original stages (slopes, loop pieces, thin floors). */
    public static final int TILE = 3;
    /** A one-way floor: the whole cell, landed on from above only. */
    public static final int PLATFORM = 4;
    /** 45 degree slope rising to the right (solid below the diagonal). */
    public static final int SLOPE_UP = 5;
    /** 45 degree slope falling to the right. */
    public static final int SLOPE_DOWN = 6;
    /** 22.5 degree slope rising to the right, lower half (bottom 0 to 8 px). */
    public static final int SLOPE_UP_LOW = 7;
    /** 22.5 degree slope rising to the right, upper half (8 to 16 px). */
    public static final int SLOPE_UP_HIGH = 8;
    /** 22.5 degree slope falling to the right, upper half (16 to 8 px). */
    public static final int SLOPE_DOWN_HIGH = 9;
    /** 22.5 degree slope falling to the right, lower half (8 to 0 px). */
    public static final int SLOPE_DOWN_LOW = 10;
    /** Solid on layer 0 only (the rising side of a loop). */
    public static final int SOLID_L0 = 11;
    /** Solid on layer 1 only (the falling side of a loop). */
    public static final int SOLID_L1 = 12;
    public static final int COUNT = 13;

    public static final String[] NAMES = {
        "EMPTY", "SOLID", "DEADLY", "TILE", "PLATFORM", "SLOPE UP", "SLOPE DOWN", "SLOPE UP LOW", "SLOPE UP HIGH",
        "SLOPE DOWN HIGH", "SLOPE DOWN LOW", "SOLID L0", "SOLID L1",
    };

    /** The original tile code a shape becomes in the level grid (0 when the builder draws it itself). */
    public static int originalCode(int shape) {
        return shape == SOLID ? 1 : shape == DEADLY ? 2 : 0;
    }

    /** True for shapes the builder draws pixel by pixel (not an original code). */
    public static boolean drawn(int shape) {
        return shape >= TILE && shape < COUNT;
    }

    /** Height of the ground (solid pixels from the bottom) at column px 0..15 for the slope shapes, else -1. */
    static int slopeHeight(int shape, int px) {
        switch (shape) {
            case SLOPE_UP: return px + 1;
            case SLOPE_DOWN: return 16 - px;
            case SLOPE_UP_LOW: return (px + 2) / 2;
            case SLOPE_UP_HIGH: return 8 + (px + 2) / 2;
            case SLOPE_DOWN_HIGH: return 16 - px / 2;
            case SLOPE_DOWN_LOW: return 8 - px / 2;
            default: return -1;
        }
    }

    /**
     * The value of pixel (px, py) inside a cell (0..15) on {@code layer} for the drawn shapes other
     * than TILE (EMPTY, SOLID or TOP_ONLY). Flips mirror it (bit 0 x, bit 1 y).
     */
    public static int pixel(int shape, int px, int py, int layer, int flip) {
        if ((flip & 1) != 0) px = 15 - px;
        if ((flip & 2) != 0) py = 15 - py;
        switch (shape) {
            case SOLID:
            case DEADLY:
                return CollisionMap.SOLID;
            case PLATFORM:
                return CollisionMap.TOP_ONLY;
            case SOLID_L0:
                return layer == 0 ? CollisionMap.SOLID : CollisionMap.EMPTY;
            case SOLID_L1:
                return layer == 1 ? CollisionMap.SOLID : CollisionMap.EMPTY;
            default: {
                int h = slopeHeight(shape, px);
                if (h < 0) return CollisionMap.EMPTY;
                return py >= 16 - h ? CollisionMap.SOLID : CollisionMap.EMPTY;
            }
        }
    }
}
