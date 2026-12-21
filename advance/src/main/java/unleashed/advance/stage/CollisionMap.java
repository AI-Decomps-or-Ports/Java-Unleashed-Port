package unleashed.advance.stage;

/**
 * Solid ground of a stage, one value per pixel, the way Sonic Advance-style sensors read it.
 * Two layers let loops work: the player collides with one layer at a time and layer-switch
 * triggers (StageObject.Kind.LAYER_SWITCH) change it. Outside the map everything is SOLID.
 */
public interface CollisionMap {
    int EMPTY = 0;
    /** Solid from every side. */
    int SOLID = 1;
    /** Solid only for something landing on it from above (thin platforms, one-way ledges). */
    int TOP_ONLY = 2;

    int width();   // pixels
    int height();  // pixels

    /** EMPTY, SOLID or TOP_ONLY at pixel (x, y) on layer 0 or 1. */
    int solid(int x, int y, int layer);
}
