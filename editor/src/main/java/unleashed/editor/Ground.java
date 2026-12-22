package unleashed.editor;

import java.util.ArrayList;
import java.util.List;

/**
 * Painted ground as the stage description format can hold it: cells with a painted shape
 * ({@link Shapes#painted}) save as collision code 0 plus ground paths. Each cell gives its pieces
 * (the tile's learned pieces, or the drawn shape's line, all with the solid side right of travel);
 * pieces that meet end to start (within 2 px) are joined into one path, so the loader rounds the
 * corners and runs loops as for an original stage. The paths get ids from
 * {@link DocPath#GENERATED_ID} up; the cells' shapes are saved beside them (editor field
 * "editorShapes", ignored by other readers), so the editor can paint them again.
 */
public final class Ground {
    private Ground() {}

    /** The pieces of one cell in section pixels {x0, y0, x1, y1, segFlags}. */
    static List<int[]> cellPieces(Section s, int cx, int cy, TileShapes learned) {
        List<int[]> out = new ArrayList<int[]>();
        int i = cx + cy * s.cols;
        int sh = s.coll[i];
        int[][] ps;
        if (sh == Shapes.TILE) {
            ps = learned.pieces(s.tiles[i], s.flips[i] & 3);
        } else {
            int[] l = Shapes.line(sh, s.tile);
            ps = l == null ? new int[0][] : new int[][] {{l[0], l[1], l[2], l[3], 0}};
        }
        final int t = s.tile;
        for (int[] p : ps) out.add(new int[] {p[0] + cx * t, p[1] + cy * t, p[2] + cx * t, p[3] + cy * t, p[4]});
        return out;
    }

    /** The ground paths of a section's painted cells (section pixels), the tile ground learned from the stage's own build. */
    public static List<DocPath> paths(Section s, StageDoc doc) {
        return paths(s, null, doc);
    }

    private static List<DocPath> paths(Section s, TileShapes known, StageDoc doc) {
        List<int[]> segs = new ArrayList<int[]>();
        TileShapes learned = known;
        for (int cy = 0; cy < s.rows; cy++) {
            for (int cx = 0; cx < s.cols; cx++) {
                int sh = s.coll[cx + cy * s.cols];
                if (!Shapes.painted(sh)) continue;
                if (sh == Shapes.TILE && learned == null) learned = TileShapes.of(doc);
                segs.addAll(cellPieces(s, cx, cy, learned));
            }
        }
        return chain(segs);
    }

    static boolean meets(int[] a, int[] b) {
        return Math.abs(a[2] - b[0]) <= 2 && Math.abs(a[3] - b[1]) <= 2;
    }

    /** Joins pieces that meet end to start into polylines; straight runs with the same flags become one segment. */
    static List<DocPath> chain(List<int[]> segs) {
        int n = segs.size();
        int[] next = new int[n], prev = new int[n];
        java.util.Arrays.fill(next, -1);
        java.util.Arrays.fill(prev, -1);
        // index by start cell (16 px buckets) for speed
        java.util.Map<Long, List<Integer>> byStart = new java.util.HashMap<Long, List<Integer>>();
        for (int i = 0; i < n; i++) {
            int[] s = segs.get(i);
            long k = ((long) Math.floorDiv(s[0], 4) << 32) ^ (Math.floorDiv(s[1], 4) & 0xFFFFFFFFL);
            List<Integer> l = byStart.get(k);
            if (l == null) byStart.put(k, l = new ArrayList<Integer>());
            l.add(i);
        }
        for (int i = 0; i < n; i++) {
            int[] a = segs.get(i);
            int bx = Math.floorDiv(a[2], 4), by = Math.floorDiv(a[3], 4);
            for (int dx = -1; dx <= 1 && next[i] < 0; dx++) {
                for (int dy = -1; dy <= 1 && next[i] < 0; dy++) {
                    List<Integer> l = byStart.get(((long) (bx + dx) << 32) ^ ((by + dy) & 0xFFFFFFFFL));
                    if (l == null) continue;
                    for (int j : l) {
                        if (j != i && prev[j] < 0 && meets(a, segs.get(j))) {
                            next[i] = j;
                            prev[j] = i;
                            break;
                        }
                    }
                }
            }
        }
        List<DocPath> out = new ArrayList<DocPath>();
        boolean[] used = new boolean[n];
        int id = DocPath.GENERATED_ID;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < n; i++) {
                if (used[i] || pass == 0 && prev[i] >= 0) continue; // heads first, then loops that close on themselves
                List<int[]> run = new ArrayList<int[]>();
                for (int k = i; k >= 0 && !used[k]; k = next[k]) {
                    used[k] = true;
                    run.add(segs.get(k));
                }
                out.add(toPath(run, id++));
            }
        }
        return out;
    }

    private static DocPath toPath(List<int[]> run, int id) {
        List<int[]> pts = new ArrayList<int[]>(); // {x, y, flags of the segment starting here}
        int[] first = run.get(0);
        pts.add(new int[] {first[0], first[1], first[4]});
        for (int k = 0; k < run.size(); k++) {
            int[] s = run.get(k);
            int[] last = pts.get(pts.size() - 1);
            last[2] = s[4];
            // drop the joint when this piece goes straight on from the last one with the same flags
            if (pts.size() >= 2) {
                int[] before = pts.get(pts.size() - 2);
                long cross = (long) (last[0] - before[0]) * (s[3] - last[1]) - (long) (last[1] - before[1]) * (s[2] - last[0]);
                long dot = (long) (last[0] - before[0]) * (s[2] - last[0]) + (long) (last[1] - before[1]) * (s[3] - last[1]);
                if (cross == 0 && dot > 0 && before[2] == s[4]) pts.remove(pts.size() - 1);
            }
            pts.add(new int[] {s[2], s[3], 0});
        }
        int m = pts.size();
        int[] xs = new int[m], ys = new int[m], f = new int[m - 1];
        boolean any = false;
        for (int i = 0; i < m; i++) {
            xs[i] = pts.get(i)[0];
            ys[i] = pts.get(i)[1];
            if (i < m - 1) {
                f[i] = pts.get(i)[2];
                any |= f[i] != 0;
            }
        }
        return new DocPath(id, any ? 0x8000 : 0, xs, ys, f);
    }
}
