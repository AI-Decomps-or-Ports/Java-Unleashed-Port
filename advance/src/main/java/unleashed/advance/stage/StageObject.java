package unleashed.advance.stage;

/**
 * One thing placed in a stage. Positions are in pixels, at the object's base (feet) centre.
 * For objects taken from an original actor record, (x, y) is the actor's original origin, which
 * the original also uses as the base of ground objects. For region objects (GOAL, LAYER_SWITCH,
 * SPIKES, OTHER regions) (x, y) is the bottom centre of the region and the params give its size.
 * The params of each kind are listed in docs/ADVANCE.md, "Stage format", and below.
 */
public final class StageObject {
    public enum Kind {
        PLAYER_START, RING, SPRING, DASH_PANEL, BOOST_RING, ITEM_BOX, ENEMY, CHECKPOINT, GOAL,
        LAYER_SWITCH, SPIKES, HAZARD, PLATFORM, DECORATION, OTHER
    }

    // ---- OTHER: params[0] is the behavior ----
    /** StagePath behavior of a plain ground stretch (Stage.groundPaths); never an object. */
    public static final int BEHAVIOR_GROUND = 0;
    /** OTHER: a grind rail; params {behavior, scripted path index}. Scripted (follow the path). */
    public static final int BEHAVIOR_GRIND_RAIL = 1;
    /** OTHER: a corkscrew/spiral run around a pillar; params {behavior, scripted path index}. Scripted. */
    public static final int BEHAVIOR_CORKSCREW = 2;
    /** OTHER: water surface Sonic can run on while fast; params {behavior, scripted path index, min speed}. */
    public static final int BEHAVIOR_WATER_RUN = 3;
    /** OTHER: a water region (slower physics, air timer); params {behavior, width, height}. */
    public static final int BEHAVIOR_WATER = 4;
    /** OTHER: a swinging pole/chain the player grabs; params {behavior, segments, palette, start direction}. */
    public static final int BEHAVIOR_SWING = 5;
    /** OTHER: an original trigger (tutorial text, enable/disable actors); params {behavior, original kind, action, width, height}. */
    public static final int BEHAVIOR_TRIGGER = 6;
    /** OTHER: a camera bounds region; params {behavior, width, height, flags}. */
    public static final int BEHAVIOR_CAMERA_REGION = 7;
    /** OTHER: a bar to hang from (Werehog only); params {behavior, scripted path index}. */
    public static final int BEHAVIOR_HANG = 8;
    /** OTHER: a tube that carries the player spinning (path flag 0x2000); params {behavior, scripted path index}. */
    public static final int BEHAVIOR_TUBE = 9;
    /** OTHER: a big ring that scatters a ring reward (original kind 7, variant 3); params {behavior}. */
    public static final int BEHAVIOR_RING_REWARD = 10;

    /**
     * OTHER: a ground path that starts (or ends) in mid air on a steep or vertical piece, so the
     * player can only get onto it the way the original does it, by being snapped to the path when
     * flying into it (usually from a spring). The runner should attach an airborne player that
     * crosses this end moving into the path: put the feet on the line and give it ground speed
     * along the path. params {behavior, ground path index (Stage.groundPaths), end (always 0:
     * the first vertex, where the original's travel enters), direction x, direction y (unit
     * vector * 256, along the path away from this end)}. (x, y) is the end vertex.
     */
    public static final int BEHAVIOR_ATTACH = 11;

    // ---- PLATFORM: params[0] is the mode ----
    /** PLATFORM: moves (or falls) along an axis; params {mode, axis, speed, wait, travel, variant}. */
    public static final int PLATFORM_MOVING = 1;
    /** PLATFORM: carries the player upward for a while (air bubble / lift); params {mode, duration, variant}. */
    public static final int PLATFORM_LIFT = 2;
    /** PLATFORM: moves back and forth inside a rectangle and can crush; params {mode, x0, y0, x1, y1, axis, direction, speed}. */
    public static final int PLATFORM_CRUSHER = 3;

    // ---- HAZARD: params[0] is the hazard type ----
    /**
     * HAZARD: a deadly floor (original collision code 2: spike pits and pit bottoms). The original
     * kills the player on touch, so the runner calls kill(); params {type, width, height}, region
     * as for other region objects (x, y = bottom centre). The tiles under it are SOLID.
     */
    public static final int HAZARD_DEADLY_FLOOR = 1;
    /** HAZARD: an original touch hazard (kind 28) that hurts; params {type, variant}. */
    public static final int HAZARD_TOUCH = 2;
    /**
     * HAZARD: a bottomless pit: the map's bottom row is empty here, and since the map is solid
     * outside, the runner must kill() a player that falls into it; params {type, width, height}.
     */
    public static final int HAZARD_PIT = 3;

    // ---- ITEM_BOX: params[0] is the reward (the original's reward codes) ----
    public static final int REWARD_RING = 1;
    public static final int REWARD_BOOST = 2;
    public static final int REWARD_RING_BUNDLE = 4;
    public static final int REWARD_INVINCIBLE = 8;
    public static final int REWARD_SHIELD = 16;
    public static final int REWARD_EXTRA_LIFE = 32;

    public final Kind kind;
    public final int x, y;
    /** The original game's actor type id, so the renderer can draw it with the original sprite. */
    public final int originalType;
    /** Kind-specific values (direction, strength, enemy type, target layer, ...); see docs/ADVANCE.md. */
    public final int[] params;
    /**
     * The original record's kind, which is also its sprite index in sprite pack "/7" (-1 for
     * objects made by the loader, such as layer switches). The animation is {@link #originalAnim}.
     */
    public int originalKind = -1;
    /**
     * Whether the original's level loader (Game.instantiateLevelActor) creates an actor for a
     * record of this kind. It creates nothing for 2, 3, 21, 29, 35 and 41..99 (and kinds it has no
     * case for), so those never show in the game and must not be drawn: kind 41 was a stray pink
     * figure near the start of Chun-Nan 1 and Spagonia 1. 100..106 (paths, regions, triggers) and
     * 0 / 19 (the player) count as created.
     */
    public static boolean originalCreatesActor(int kind) {
        switch (kind) {
            case 2:
            case 3:
            case 21:
            case 29:
            case 35:
                return false;
            default:
                return kind >= 0 && kind <= 40 || kind >= 100 && kind <= 106;
        }
    }

    /** The original's animation number for this object (its record's variant p[1]); -1 if none. */
    public int originalAnim = -1;
    /** True if the original draws it mirrored (record p[0] != 0). */
    public boolean originalFlip;
    /** The original record's actor id (-1 for loader-made objects). */
    public int originalId = -1;
    /**
     * Touch box relative to (x, y), in pixels: the original sprite's first collision rectangle for
     * {@link #originalAnim} (frame 0), or the frame's drawn bounds if it has none. All 0 when
     * unknown (loader-made objects; use the params region instead).
     */
    public int boxX, boxY, boxW, boxH;

    /**
     * params[1] of a {@link Kind#DECORATION} that the 240x320 build animates or hides (contact-animated kind 9,
     * breaking windows kind 31 and the panes they hide): drawn by the game, so never baked into the stage art.
     */
    public static final int DECORATION_LIVE = 1;

    /**
     * params[1] of a {@link Kind#DECORATION} that the 240x320 build makes solid on top and both sides and that hurts
     * the player on contact (flags FLAG_HURTS_ON_CONTACT | solid: the spike strips, kind 36 and kind 5 p1 69); still
     * baked into the stage art (it does not animate).
     */
    public static final int DECORATION_HURTS = 2;

    /** params[1] of a hurting decoration that the game draws (its animation loops and its box follows it: kind 36). */
    public static final int DECORATION_HURTS_LIVE = 3;

    /** A decoration the game draws itself (params[1] = {@link #DECORATION_LIVE} or {@link #DECORATION_HURTS_LIVE}) rather than one baked in. */
    public boolean isLiveDecoration() {
        return kind == Kind.DECORATION && (param(1, 0) == DECORATION_LIVE || param(1, 0) == DECORATION_HURTS_LIVE);
    }

    public StageObject(Kind kind, int x, int y, int originalType, int[] params) {
        this.kind = kind; this.x = x; this.y = y; this.originalType = originalType;
        this.params = params == null ? new int[0] : params;
    }

    /** params[i], or {@code otherwise} if there is no such value. */
    public int param(int i, int otherwise) {
        return i < params.length ? params[i] : otherwise;
    }

    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        sb.append(kind).append('@').append(x).append(',').append(y).append(" type=").append(originalType).append(" p=[");
        for (int i = 0; i < params.length; i++) {
            sb.append(i == 0 ? "" : ",").append(params[i]);
        }
        return sb.append(']').toString();
    }
}
