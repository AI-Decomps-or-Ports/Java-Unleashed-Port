package unleashed.editor;

import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * A placed object, as a {@link StageObject} with positions relative to its section: kind, the
 * base (feet) centre, the kind's params (docs/ADVANCE.md, "Objects"), and the original sprite it
 * is drawn with (pack "/7" entry {@link #sprite}, animation {@link #anim}). Params that are
 * positions (an enemy's patrol box, a goal region, a crusher's rectangle) are section-relative
 * too, see {@link #coordParams}.
 */
public final class DocObject {
    public Kind kind;
    public int x, y;
    /** The original runtime type (StageObject.originalType). */
    public int type;
    public int[] params;
    /** StageObject.originalKind (its sprite in pack "/7"), -1 none. */
    public int sprite = -1;
    /** StageObject.originalAnim, -1 none. */
    public int anim = -1;
    public boolean flip;
    /** StageObject.originalId: checkpoints are ordered by it; -1 none. */
    public int id = -1;

    public DocObject(Kind kind, int x, int y, int type, int[] params) {
        this.kind = kind;
        this.x = x;
        this.y = y;
        this.type = type;
        this.params = params == null ? new int[0] : params;
    }

    public DocObject copy() {
        DocObject o = new DocObject(kind, x, y, type, params.clone());
        o.sprite = sprite;
        o.anim = anim;
        o.flip = flip;
        o.id = id;
        return o;
    }

    public int param(int i, int otherwise) {
        return i < params.length ? params[i] : otherwise;
    }

    /**
     * Indices of the params that are x positions ({@code [0]}) and y positions ({@code [1]}): they
     * move with the object.
     */
    public static int[][] coordParams(Kind kind, int[] params) {
        switch (kind) {
            case ENEMY: return new int[][] {{2, 4}, {3, 5}};
            case GOAL: return new int[][] {{0, 2}, {1, 3}};
            case PLATFORM:
                if (params.length > 0 && params[0] == StageObject.PLATFORM_CRUSHER) return new int[][] {{1, 3}, {2, 4}};
                return new int[][] {{}, {}};
            case LAYER_SWITCH: return new int[][] {{5}, {6}};
            default: return new int[][] {{}, {}};
        }
    }

    /** Moves the object and its position params by (dx, dy) pixels. */
    public void shift(int dx, int dy) {
        x += dx;
        y += dy;
        int[][] c = coordParams(kind, params);
        for (int i : c[0]) if (i < params.length && params[i] != -1) params[i] += dx;
        for (int i : c[1]) if (i < params.length && params[i] != -1) params[i] += dy;
    }

    /** A StageObject at stage position (section left + x, section top + y). */
    public StageObject toStage(int dx, int dy) {
        DocObject m = copy();
        m.shift(dx, dy);
        StageObject o = new StageObject(kind, m.x, m.y, type, m.params);
        o.originalKind = sprite;
        o.originalAnim = anim;
        o.originalFlip = flip;
        o.originalId = id;
        return o;
    }

    /** From a stage object at stage position, made relative to a section at (dx, dy) pixels. */
    public static DocObject fromStage(StageObject s, int dx, int dy) {
        DocObject o = new DocObject(s.kind, s.x, s.y, s.originalType, s.params.clone());
        o.sprite = s.originalKind;
        o.anim = s.originalAnim;
        o.flip = s.originalFlip;
        o.id = s.originalId;
        o.shift(-dx, -dy);
        return o;
    }

    /** A region's rectangle {left, top, right, bottom} relative to the section, or null if it is not a region. */
    public int[] region() {
        switch (kind) {
            case GOAL: return new int[] {param(0, x), param(1, y), param(2, x), param(3, y)};
            case LAYER_SWITCH: return new int[] {x - param(0, 16) / 2, y - param(1, 64), x + param(0, 16) / 2, y};
            case HAZARD:
                if (param(0, 0) == StageObject.HAZARD_DEADLY_FLOOR) return new int[] {x - param(1, 16) / 2, y - param(2, 16), x + param(1, 16) / 2, y};
                return null;
            case OTHER: {
                int b = param(0, -1);
                if (b == StageObject.BEHAVIOR_WATER || b == StageObject.BEHAVIOR_CAMERA_REGION) {
                    return new int[] {x - param(1, 0) / 2, y - param(2, 0), x + param(1, 0) / 2, y};
                }
                if (b == StageObject.BEHAVIOR_TRIGGER && param(3, 0) > 0) {
                    return new int[] {x - param(3, 0) / 2, y - param(4, 0), x + param(3, 0) / 2, y};
                }
                return null;
            }
            default: return null;
        }
    }

    @Override
    public String toString() {
        return kind + "@" + x + "," + y;
    }
}
