package unleashed.editor;

/**
 * Ground lines drawn as paths (stage pixels), for the SLOPE, CURVE and LOOP tools. A ground
 * path is the original's ground model: the loader puts a 16 px band on its solid side, which is
 * on the right of travel, so a floor runs left to right; it rounds the corners, and a run that
 * goes over the top against the floor direction becomes a loop with its three layer switches
 * (docs/ADVANCE.md, "Layers and loops"). Points are on the last empty row above the surface.
 */
public final class PathTools {
    private PathTools() {}

    /** Segment flags (docs/STAGE-FORMAT.md, "Paths"). */
    public static final int SEG_ACCEL = 0x800, SEG_UPSIDE_DOWN = 0x8000, SEG_JUMP_UP = 0x2000;
    /** Path flags: segment flags present, route tags on. */
    public static final int PATH_SEGFLAGS = 0x8000, PATH_ROUTE = 1;

    /** A straight floor from one point to another (put left to right, so it is walked on from above). */
    public static DocPath slope(int x0, int y0, int x1, int y1) {
        if (x1 < x0) {
            int t = x0; x0 = x1; x1 = t;
            t = y0; y0 = y1; y1 = t;
        }
        return new DocPath(0, 0, new int[] {x0, x1}, new int[] {y0, y1}, new int[] {0});
    }

    /**
     * A curved floor from (x0, y0) to (x1, y1) through the curve's middle {@code bow} px above
     * (negative: below) the straight line, as points about every 16 px (left to right).
     */
    public static DocPath curve(int x0, int y0, int x1, int y1, int bow) {
        if (x1 < x0) {
            int t = x0; x0 = x1; x1 = t;
            t = y0; y0 = y1; y1 = t;
        }
        double len = Math.hypot(x1 - x0, y1 - y0);
        int n = Math.max(2, (int) Math.round(len / 16));
        double mx = (x0 + x1) / 2.0, my = (y0 + y1) / 2.0;
        double dx = x1 - x0, dy = y1 - y0, l = Math.max(1, len);
        double nx = dy / l, ny = -dx / l; // points up for a left-to-right line
        double px = mx + nx * bow * 2, py = my + ny * bow * 2;
        int[] xs = new int[n + 1], ys = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n, u = 1 - t;
            xs[i] = (int) Math.round(u * u * x0 + 2 * u * t * px + t * t * x1);
            ys[i] = (int) Math.round(u * u * y0 + 2 * u * t * py + t * t * y1);
        }
        return new DocPath(0, 0, xs, ys, new int[n]);
    }

    /** The original loops' size: radius 55 to 64 px. */
    public static final int LOOP_RADIUS = 60, MIN_RADIUS = 40, MAX_RADIUS = 128;

    /**
     * A loop standing on a floor at height {@code floorY} (the path row), its bottom at x
     * {@code cx}, for a stage running right: a flat lead-in of {@code lead} px, the circle
     * (counter-clockwise on screen: up the right side, over the top, down the left side) and a
     * flat lead-out of {@code lead} px, with the original loops' segment flags (accelerate on the
     * loop, upside down over the top half, route tags after the top). The loader makes the
     * layer split and the three layer switches from it.
     */
    public static DocPath loop(int cx, int floorY, int radius, int lead) {
        int r = Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, radius));
        int cy = floorY - r;
        int steps = Math.max(8, Math.min(24, (int) Math.round(2 * Math.PI * r / 40)));
        // the loop's bottom points sit a little apart, as in the original (enter right of the exit)
        int enterX = cx + r / 8, exitX = cx - r / 8;
        int m = steps + 3;
        int[] xs = new int[m], ys = new int[m], f = new int[m - 1];
        xs[0] = exitX - lead;
        ys[0] = floorY;
        xs[1] = enterX;
        ys[1] = floorY;
        // the circle from just right of the bottom, round, to just left of the bottom
        double a0 = Math.asin(Math.min(1, (enterX - cx) / (double) r)), a1 = 2 * Math.PI - Math.asin(Math.min(1, (cx - exitX) / (double) r));
        for (int i = 1; i < steps; i++) {
            double a = a0 + (a1 - a0) * i / steps;
            // angle from the bottom, going counter-clockwise on screen (right side first)
            xs[1 + i] = (int) Math.round(cx + Math.sin(a) * r);
            ys[1 + i] = (int) Math.round(cy + Math.cos(a) * r);
        }
        xs[steps + 1] = exitX;
        ys[steps + 1] = floorY;
        xs[steps + 2] = enterX + lead;
        ys[steps + 2] = floorY;
        boolean pastTop = false;
        for (int k = 0; k < m - 1; k++) {
            if (k == 0 || k == m - 2) {
                f[k] = 0;
                continue;
            }
            double midY = (ys[k] + ys[k + 1]) / 2.0, midX = (xs[k] + xs[k + 1]) / 2.0;
            int fl = SEG_ACCEL;
            if (midY < cy) fl |= SEG_UPSIDE_DOWN;
            if (midX < cx && midY < cy) pastTop = true;
            if (pastTop) fl |= PATH_ROUTE;
            if (k == m - 3) fl |= SEG_JUMP_UP;
            f[k] = fl;
        }
        return new DocPath(0, PATH_SEGFLAGS | PATH_ROUTE, xs, ys, f);
    }
}
