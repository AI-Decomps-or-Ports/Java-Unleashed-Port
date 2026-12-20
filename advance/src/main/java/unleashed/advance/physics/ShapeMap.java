package unleashed.advance.physics;

import unleashed.advance.stage.CollisionMap;

/**
 * A small in-memory {@link CollisionMap} built from shapes or ASCII art, for tests and debug rooms.
 * Layer masks: 1 = layer 0, 2 = layer 1, 3 = both. Outside the map everything is SOLID.
 */
public final class ShapeMap implements CollisionMap {
    public static final int L0 = 1, L1 = 2, BOTH = 3;

    /** A pixel predicate for {@link #fill}. */
    public interface Shape { boolean contains(int x, int y); }

    private final int w, h;
    private final byte[][] px;

    public ShapeMap(int width, int height) {
        w = width; h = height;
        px = new byte[2][width * height];
    }

    @Override public int width() { return w; }
    @Override public int height() { return h; }

    @Override public int solid(int x, int y, int layer) {
        if (x < 0 || y < 0 || x >= w || y >= h) return SOLID;
        return px[layer & 1][y * w + x];
    }

    public ShapeMap set(int x, int y, int layers, int kind) {
        if (x < 0 || y < 0 || x >= w || y >= h) return this;
        if ((layers & L0) != 0) px[0][y * w + x] = (byte) kind;
        if ((layers & L1) != 0) px[1][y * w + x] = (byte) kind;
        return this;
    }

    /** Fills [x0, x1) x [y0, y1) on both layers. */
    public ShapeMap rect(int x0, int y0, int x1, int y1, int kind) { return rect(BOTH, x0, y0, x1, y1, kind); }

    public ShapeMap rect(int layers, int x0, int y0, int x1, int y1, int kind) {
        for (int y = Math.max(0, y0); y < Math.min(h, y1); y++)
            for (int x = Math.max(0, x0); x < Math.min(w, x1); x++) set(x, y, layers, kind);
        return this;
    }

    /** Fills every pixel whose centre is inside {@code shape}, within the bounding box [x0,x1) x [y0,y1). */
    public ShapeMap fill(int layers, int kind, int x0, int y0, int x1, int y1, Shape shape) {
        for (int y = Math.max(0, y0); y < Math.min(h, y1); y++)
            for (int x = Math.max(0, x0); x < Math.min(w, x1); x++)
                if (shape.contains(x, y)) set(x, y, layers, kind);
        return this;
    }

    /**
     * A straight ramp, solid below the line from (x0, y0) to (x1, y1) down to {@code bottom}
     * (y grows downward, so y1 < y0 is a ramp rising to the right).
     */
    public ShapeMap ramp(int layers, int x0, int y0, int x1, int y1, int bottom, int kind) {
        for (int x = Math.min(x0, x1); x < Math.max(x0, x1); x++) {
            double f = (x + 0.5 - x0) / (double) (x1 - x0);
            int top = (int) Math.round(y0 + f * (y1 - y0));
            for (int y = top; y < bottom; y++) set(x, y, layers, kind);
        }
        return this;
    }

    /**
     * A ring between radii r0 and r1 around (cx, cy), only where {@code part} also holds (for
     * example the right half of a loop on one layer).
     */
    public ShapeMap ring(int layers, int cx, int cy, int r0, int r1, int kind, Shape part) {
        long a = (long) r0 * r0, b = (long) r1 * r1;
        return fill(layers, kind, cx - r1 - 1, cy - r1 - 1, cx + r1 + 2, cy + r1 + 2, (x, y) -> {
            double dx = x + 0.5 - cx, dy = y + 0.5 - cy;
            double d = dx * dx + dy * dy;
            return d >= a && d < b && (part == null || part.contains(x, y));
        });
    }

    /**
     * ASCII art, one character per {@code cell} x {@code cell} block: '#' solid on both layers,
     * '=' TOP_ONLY on both, '0' solid on layer 0 only, '1' solid on layer 1 only, anything else empty.
     */
    public static ShapeMap fromAscii(int cell, String... rows) {
        int cols = 0;
        for (String r : rows) cols = Math.max(cols, r.length());
        ShapeMap m = new ShapeMap(cols * cell, rows.length * cell);
        for (int j = 0; j < rows.length; j++) {
            for (int i = 0; i < rows[j].length(); i++) {
                char c = rows[j].charAt(i);
                int layers = 0, kind = SOLID;
                if (c == '#') layers = BOTH;
                else if (c == '=') { layers = BOTH; kind = TOP_ONLY; }
                else if (c == '0') layers = L0;
                else if (c == '1') layers = L1;
                if (layers != 0) m.rect(layers, i * cell, j * cell, (i + 1) * cell, (j + 1) * cell, kind);
            }
        }
        return m;
    }
}
