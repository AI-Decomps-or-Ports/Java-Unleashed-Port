package unleashed.hdart;

/**
 * Scales Mobile Java art by a ratio nearest-neighbour: every output pixel is one source pixel, so
 * the art stays sharp (owner rule: no smoothing anywhere). Used only where the art can't be drawn at
 * its own pixel size (the screen isn't drawn at 5/4, or the art is screen art made for 240 px).
 */
public final class Resample {
    private Resample() {}

    /** Result: ARGB pixels of the scaled image, its size, and its top-left in scaled coordinates. */
    public static final class Out {
        public int[] argb;
        public int x, y, w, h;
    }

    /**
     * Scales {@code src} ({@code sw} x {@code sh}, top-left at source coordinates sx, sy) by
     * num/den, aligned to the scaled grid: scaled pixel i takes the source pixel under its centre,
     * floor((i + 1/2) * den / num).
     */
    public static Out scale(int[] src, int sw, int sh, int sx, int sy, int num, int den) {
        Out o = new Out();
        int x0 = floorDiv(sx * num, den);
        int y0 = floorDiv(sy * num, den);
        int x1 = ceilDiv((sx + sw) * num, den);
        int y1 = ceilDiv((sy + sh) * num, den);
        o.x = x0;
        o.y = y0;
        o.w = Math.max(0, x1 - x0);
        o.h = Math.max(0, y1 - y0);
        o.argb = new int[o.w * o.h];
        if (num == den) {
            for (int j = 0; j < sh; j++) {
                System.arraycopy(src, j * sw, o.argb, j * o.w, sw);
            }
            return o;
        }
        int[] col = new int[o.w];
        for (int i = 0; i < o.w; i++) {
            col[i] = floorDiv((2 * (x0 + i) + 1) * den, 2 * num) - sx;
        }
        for (int j = 0; j < o.h; j++) {
            int py = floorDiv((2 * (y0 + j) + 1) * den, 2 * num) - sy;
            if (py < 0 || py >= sh) {
                continue;
            }
            for (int i = 0; i < o.w; i++) {
                int px = col[i];
                if (px >= 0 && px < sw) {
                    o.argb[j * o.w + i] = src[py * sw + px];
                }
            }
        }
        return o;
    }

    static int floorDiv(int a, int b) {
        int q = a / b;
        return (a % b != 0 && ((a < 0) != (b < 0))) ? q - 1 : q;
    }

    static int ceilDiv(int a, int b) {
        return -floorDiv(-a, b);
    }

    static int gcd(int a, int b) {
        return b == 0 ? Math.abs(a) : gcd(b, a % b);
    }
}
