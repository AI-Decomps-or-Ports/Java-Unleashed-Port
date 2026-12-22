package unleashed.stages.pack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A path as the game builds it from records (Game.buildPathSegments; docs/STAGE-FORMAT.md, "Paths"):
 * a path start record (kind 100) whose p0 names its first point, and point records (kind 101) each
 * naming the next point in p0 (-1 ends the path). The player runs along paths: they are the
 * stage's slopes, loops, corkscrews and rails.
 *
 * <p>A view over the stage's own records: changing a point's {@code x} or {@code y} (or a segment's
 * flags, {@link StageRecord#activation}) changes the stage. The start's {@code activation} is the
 * path flags (0x8000: the segments' flags are used); a point's {@code activation} is the flags of
 * the segment from it to the next point (the last point's is not used).
 */
public final class StagePath {
    /** Path flags bit: each segment's flags (its first point's activation word) are used. */
    public static final int FLAG_SEGMENT_FLAGS = 0x8000;

    /** The path start record (kind 100). */
    public final StageRecord start;
    /** The points in order (kind 101 records), as the links give them. */
    public final List<StageRecord> points;
    /**
     * True when the links do not end cleanly: a point names an id no point has, or the chain comes
     * back to a point it already passed (the game would loop for ever on that).
     */
    public final boolean broken;

    StagePath(StageRecord start, List<StageRecord> points, boolean broken) {
        this.start = start;
        this.points = Collections.unmodifiableList(points);
        this.broken = broken;
    }

    /** The path flags (the start record's activation word, 16 bits). */
    public int flags() {
        return start.activation & 0xFFFF;
    }

    /** Number of segments (points - 1, at least 0). */
    public int segments() {
        return Math.max(0, points.size() - 1);
    }

    /** Builds the paths of {@code records}, in the order their start records come. */
    static List<StagePath> build(List<StageRecord> records) {
        java.util.Map<Integer, StageRecord> pointsById = new java.util.HashMap<Integer, StageRecord>();
        for (StageRecord r : records) {
            if (r.kind == RecordKinds.PATH_POINT || r.kind == RecordKinds.PATH_HEADER) {
                Integer key = Integer.valueOf(r.id);
                if (!pointsById.containsKey(key)) {
                    pointsById.put(key, r); // the game links to the first record with that id
                }
            }
        }
        List<StagePath> out = new ArrayList<StagePath>();
        for (StageRecord r : records) {
            if (r.kind != RecordKinds.PATH_HEADER) {
                continue;
            }
            List<StageRecord> pts = new ArrayList<StageRecord>();
            java.util.Set<StageRecord> seen = new java.util.HashSet<StageRecord>();
            boolean broken = false;
            int next = r.param(0);
            while (next != -1) {
                StageRecord p = pointsById.get(Integer.valueOf(next));
                if (p == null || !seen.add(p)) {
                    broken = true;
                    break;
                }
                pts.add(p);
                next = p.param(0);
            }
            out.add(new StagePath(r, pts, broken));
        }
        return out;
    }
}
