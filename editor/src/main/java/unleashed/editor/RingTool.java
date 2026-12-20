package unleashed.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * Rings in shapes: a line, an arc (through two ends, bowed by a height) or a circle, with the
 * rings evenly spaced about {@code spacing} px apart along it (stage pixels). The editors place
 * them with {@link Editor#placeAll} as one undo step.
 */
public final class RingTool {
    public enum Shape { LINE, ARC, CIRCLE }

    /** The default gap between rings (the original stages' rows use 16 to 24 px). */
    public static final int SPACING = 24;

    private RingTool() {}

    /** Rings from (x0, y0) to (x1, y1), both ends included. */
    public static List<int[]> line(int x0, int y0, int x1, int y1, int spacing) {
        double len = Math.hypot(x1 - x0, y1 - y0);
        int n = Math.max(1, (int) Math.round(len / Math.max(4, spacing)));
        List<int[]> out = new ArrayList<int[]>();
        if (len < 1) {
            out.add(new int[] {x0, y0});
            return out;
        }
        for (int i = 0; i <= n; i++) out.add(new int[] {(int) Math.round(x0 + (x1 - x0) * i / (double) n), (int) Math.round(y0 + (y1 - y0) * i / (double) n)});
        return out;
    }

    /**
     * Rings along an arc from (x0, y0) to (x1, y1) whose middle is {@code bow} px off the straight
     * line (negative: up for a left-to-right arc, like a jump), ends included.
     */
    public static List<int[]> arc(int x0, int y0, int x1, int y1, int bow, int spacing) {
        if (Math.abs(bow) < 2) return line(x0, y0, x1, y1, spacing);
        // a quadratic curve through the ends whose middle point is bow px off the chord
        double mx = (x0 + x1) / 2.0, my = (y0 + y1) / 2.0;
        double dx = x1 - x0, dy = y1 - y0, len = Math.max(1, Math.hypot(dx, dy));
        double nx = -dy / len, ny = dx / len; // left-hand normal (up for a left-to-right chord)
        double px = mx + nx * bow * 2, py = my + ny * bow * 2; // control point: the curve's middle is half way to it
        int samples = 200;
        double[] cum = new double[samples + 1];
        double[][] pt = new double[samples + 1][];
        for (int i = 0; i <= samples; i++) {
            double t = i / (double) samples, u = 1 - t;
            pt[i] = new double[] {u * u * x0 + 2 * u * t * px + t * t * x1, u * u * y0 + 2 * u * t * py + t * t * y1};
            if (i > 0) cum[i] = cum[i - 1] + Math.hypot(pt[i][0] - pt[i - 1][0], pt[i][1] - pt[i - 1][1]);
        }
        return along(pt, cum, spacing, false);
    }

    /** Rings around a circle of radius {@code r} centred at (cx, cy), starting at its top. */
    public static List<int[]> circle(int cx, int cy, int r, int spacing) {
        int n = Math.max(3, (int) Math.round(2 * Math.PI * r / Math.max(4, spacing)));
        List<int[]> out = new ArrayList<int[]>();
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * i / n;
            out.add(new int[] {(int) Math.round(cx + Math.sin(a) * r), (int) Math.round(cy - Math.cos(a) * r)});
        }
        return out;
    }

    /** Points evenly spaced along a sampled curve (by arc length), ends included. */
    static List<int[]> along(double[][] pt, double[] cum, int spacing, boolean closed) {
        double total = cum[cum.length - 1];
        int n = Math.max(1, (int) Math.round(total / Math.max(4, spacing)));
        List<int[]> out = new ArrayList<int[]>();
        int j = 0;
        for (int i = 0; i <= n; i++) {
            double want = total * i / n;
            while (j < cum.length - 2 && cum[j + 1] < want) j++;
            double seg = cum[j + 1] - cum[j], t = seg <= 0 ? 0 : (want - cum[j]) / seg;
            out.add(new int[] {(int) Math.round(pt[j][0] + (pt[j + 1][0] - pt[j][0]) * t), (int) Math.round(pt[j][1] + (pt[j + 1][1] - pt[j][1]) * t)});
        }
        return out;
    }

    /** The shape's rings for a drag from (x0, y0) to (x1, y1): a line, an arc bowed up by a third of its length, or a circle of that radius. */
    public static List<int[]> forDrag(Shape shape, int x0, int y0, int x1, int y1, int bow, int spacing) {
        switch (shape) {
            case ARC: return arc(x0, y0, x1, y1, bow, spacing);
            case CIRCLE: return circle(x0, y0, (int) Math.round(Math.hypot(x1 - x0, y1 - y0)), spacing);
            default: return line(x0, y0, x1, y1, spacing);
        }
    }
}
