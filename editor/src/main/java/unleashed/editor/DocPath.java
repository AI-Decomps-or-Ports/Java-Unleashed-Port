package unleashed.editor;

import unleashed.advance.stage.LevelData;

/**
 * An original-style path (docs/ADVANCE.md, "Paths: the real ground"): a polyline with the path
 * flags of its header and the segment flags of each segment. Ground paths become ground bands,
 * loops split over the two layers with layer switches, rails and corkscrews become scripted
 * rides, all made by the stage builder exactly as for an original stage. Points are pixels
 * relative to the section.
 */
public final class DocPath {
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

    LevelData.Path toLevelPath(int dx, int dy) {
        LevelData.Path p = new LevelData.Path();
        p.id = id;
        p.flags = flags;
        int n = xs.length;
        p.xs = new int[n];
        p.ys = new int[n];
        for (int i = 0; i < n; i++) {
            p.xs[i] = xs[i] + dx;
            p.ys[i] = ys[i] + dy;
        }
        p.segFlags = new int[n - 1];
        p.rawSegFlags = new int[n - 1];
        for (int i = 0; i < n - 1; i++) {
            p.rawSegFlags[i] = segFlags[i];
            p.segFlags[i] = (flags & 0x8000) != 0 ? segFlags[i] : 0;
        }
        return p;
    }

    static DocPath fromLevelPath(LevelData.Path p) {
        return new DocPath(p.id, p.flags, p.xs.clone(), p.ys.clone(), p.rawSegFlags.clone());
    }
}
