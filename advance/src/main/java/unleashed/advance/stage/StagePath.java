package unleashed.advance.stage;

/**
 * A stretch of an original path that the Advance engine cannot run on as plain ground, so the
 * runner scripts it (see docs/ADVANCE.md, "Stage format"): a grind rail, a corkscrew, a
 * water-run surface. Points are in pixels, in the original's travel order (vertex 0 first); the
 * player's feet centre follows the polyline. A {@link StageObject} of kind OTHER with
 * {@code params[0] = behavior} and {@code params[1] = index in Stage.scriptedPaths()} marks its
 * start (vertex 0).
 */
public final class StagePath {
    /** One of StageObject.BEHAVIOR_*. */
    public final int behavior;
    /** Vertices in pixels. */
    public final int[] xs, ys;
    /** The original segment flags, one per segment (docs/ADVANCE.md lists the bits). */
    public final int[] segmentFlags;
    /** The original path's header id and flags. */
    public final int originalPathId, originalPathFlags;

    public StagePath(int behavior, int[] xs, int[] ys, int[] segmentFlags, int originalPathId, int originalPathFlags) {
        this.behavior = behavior;
        this.xs = xs;
        this.ys = ys;
        this.segmentFlags = segmentFlags;
        this.originalPathId = originalPathId;
        this.originalPathFlags = originalPathFlags;
    }

    public int segments() {
        return xs.length - 1;
    }

    /** Length of the polyline in pixels. */
    public double length() {
        double sum = 0;
        for (int i = 0; i < segments(); i++) {
            sum += Math.hypot(xs[i + 1] - xs[i], ys[i + 1] - ys[i]);
        }
        return sum;
    }
}
