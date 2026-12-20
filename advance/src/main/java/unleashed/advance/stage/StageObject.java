package unleashed.advance.stage;

/** One thing placed in a stage. Positions are in pixels, at the object's base (feet) centre. */
public final class StageObject {
    public enum Kind {
        PLAYER_START, RING, SPRING, DASH_PANEL, BOOST_RING, ITEM_BOX, ENEMY, CHECKPOINT, GOAL,
        LAYER_SWITCH, SPIKES, HAZARD, PLATFORM, DECORATION, OTHER
    }

    public final Kind kind;
    public final int x, y;
    /** The original game's actor type id, so the renderer can draw it with the original sprite. */
    public final int originalType;
    /** Kind-specific values (direction, strength, enemy type, target layer, ...); see docs/ADVANCE.md. */
    public final int[] params;

    public StageObject(Kind kind, int x, int y, int originalType, int[] params) {
        this.kind = kind; this.x = x; this.y = y; this.originalType = originalType;
        this.params = params == null ? new int[0] : params;
    }
}
