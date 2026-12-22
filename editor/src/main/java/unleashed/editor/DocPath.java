package unleashed.editor;

/**
 * A path of the stage description format (docs/STAGE-FORMAT.md, "Paths"; the original's path
 * model, docs/ADVANCE.md "Paths: the real ground"): a polyline with the path flags and the
 * segment flags of each segment. Ground paths become ground bands, loops split over the two
 * layers with layer switches, rails and corkscrews become rides, all by the Advance loader as for
 * an original stage. Points are pixels relative to the section.
 */
public final class DocPath {
    /** Paths the editor makes from painted ground (Ground) get ids from here up; they are not edited as paths. */
    public static final int GENERATED_ID = 28672;

    public int id;
    public int flags;
    public int[] xs, ys;
    /** One per segment (xs.length - 1). */
    public int[] segFlags;

    public DocPath(int id, int flags, int[] xs, int[] ys, int[] segFlags) {
        this.id = id;
        this.flags = flags;
        this.xs = xs;
        this.ys = ys;
        this.segFlags = segFlags;
    }

    public DocPath copy() {
        return new DocPath(id, flags, xs.clone(), ys.clone(), segFlags.clone());
    }

    public int points() {
        return xs.length;
    }

    public void shift(int dx, int dy) {
        for (int i = 0; i < xs.length; i++) {
            xs[i] += dx;
            ys[i] += dy;
        }
    }

    public boolean sameAs(DocPath p) {
        return p != null && id == p.id && flags == p.flags && java.util.Arrays.equals(xs, p.xs) && java.util.Arrays.equals(ys, p.ys)
                && java.util.Arrays.equals(segFlags, p.segFlags);
    }

    /** The part from point {@code from} to point {@code to} (inclusive). */
    public DocPath sub(int from, int to) {
        int n = to - from + 1;
        int[] x = new int[n], y = new int[n], f = new int[n - 1];
        for (int i = 0; i < n; i++) {
            x[i] = xs[from + i];
            y[i] = ys[from + i];
            if (i < n - 1) f[i] = segFlags[from + i];
        }
        return new DocPath(id, flags, x, y, f);
    }

    /** From StageDescription's resolved form: [0] = {flags, id}, then {x, y, segFlags}. */
    static DocPath fromResolved(int[][] p) {
        int n = p.length - 1;
        int[] x = new int[n], y = new int[n], f = new int[Math.max(0, n - 1)];
        for (int i = 0; i < n; i++) {
            x[i] = p[1 + i][0];
            y[i] = p[1 + i][1];
            if (i < n - 1) f[i] = p[1 + i][2];
        }
        return new DocPath(p[0].length > 1 ? p[0][1] : 0, p[0][0], x, y, f);
    }
}
