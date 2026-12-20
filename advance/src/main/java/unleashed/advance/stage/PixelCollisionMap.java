package unleashed.advance.stage;

/**
 * A {@link CollisionMap} stored as one byte per pixel: bits 0-1 are layer 0's value, bits 2-3
 * layer 1's. Built by {@link StageLoader}; also handy for synthetic test maps.
 */
public final class PixelCollisionMap implements CollisionMap {
    private final int width, height;
    private final byte[] cells;

    public PixelCollisionMap(int width, int height) {
        this.width = width;
        this.height = height;
        this.cells = new byte[width * height];
    }

    @Override
    public int width() {
        return width;
    }

    @Override
    public int height() {
        return height;
    }

    @Override
    public int solid(int x, int y, int layer) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            return SOLID;
        }
        return (cells[x + y * width] >> (layer == 1 ? 2 : 0)) & 3;
    }

    /** Sets pixel (x, y) on one layer (outside the map is ignored). */
    public void set(int x, int y, int layer, int value) {
        if (x < 0 || y < 0 || x >= width || y >= height) {
            return;
        }
        int i = x + y * width;
        int shift = layer == 1 ? 2 : 0;
        cells[i] = (byte) ((cells[i] & ~(3 << shift)) | (value & 3) << shift);
    }

    /**
     * Raises pixel (x, y) on the layers in {@code layerMask} (bit 0 = layer 0, bit 1 = layer 1)
     * to at least {@code value}, where SOLID beats TOP_ONLY beats EMPTY.
     */
    public void merge(int x, int y, int layerMask, int value) {
        for (int layer = 0; layer < 2; layer++) {
            if ((layerMask >> layer & 1) != 0 && rank(value) > rank(solid(x, y, layer))) {
                set(x, y, layer, value);
            }
        }
    }

    /** Fills a rectangle on the layers in {@code layerMask} (overwrites). */
    public void fillRect(int x, int y, int w, int h, int layerMask, int value) {
        for (int yy = Math.max(0, y); yy < Math.min(height, y + h); yy++) {
            for (int xx = Math.max(0, x); xx < Math.min(width, x + w); xx++) {
                for (int layer = 0; layer < 2; layer++) {
                    if ((layerMask >> layer & 1) != 0) {
                        set(xx, yy, layer, value);
                    }
                }
            }
        }
    }

    private static int rank(int v) {
        return v == SOLID ? 2 : v == TOP_ONLY ? 1 : 0;
    }
}
