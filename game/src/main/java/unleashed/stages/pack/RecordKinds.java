package unleashed.stages.pack;

import java.util.HashMap;
import java.util.Map;

/**
 * What each record kind is, as the 176x220 game's loader makes it (Game.parseLevelActorData and
 * instantiateLevelActor, Actor.initTypeParams and the actors' updates; docs/STAGE-FORMAT.md,
 * "Record kinds"). Names are for people (the editor's lists); the parameter names are known only
 * where the code that reads them was followed, the others are "p&lt;n&gt;". Kinds 107-109 exist only in
 * the 240x320 build's stages.
 */
public final class RecordKinds {
    private RecordKinds() {}

    public static final int PLAYER = 0, LAUNCHER = 1, ENEMY = 4, COLLECTIBLE = 6, SWING = 10, PLATFORM = 12, CHECKPOINT = 26,
            CRUSHER = 27, TOUCH_HAZARD = 28, CHIP = 41, PLAYER_WEREHOG = 19;
    public static final int PATH_HEADER = 100, PATH_POINT = 101, REGION_TRIGGER = 102, REGION_TASK_TRIGGER = 103,
            STATE_TRIGGER = 104, LEVEL_REGION = 105, CAMERA_REGION = 106;

    /** Camera region limit bits (parameter p2 of a {@link #CAMERA_REGION}; Actor.CAMERA_LIMIT_*). */
    public static final int CAMERA_LEFT = 1, CAMERA_TOP = 2, CAMERA_RIGHT = 4, CAMERA_BOTTOM = 8;

    /** One kind. */
    public static final class Kind {
        public final int kind;
        public final String name;
        /** Parameter names, p0 first (a record may have more parameters than names). */
        public final String[] params;
        /** Parameters that hold another record's id (-1: none). */
        public final int[] idParams;
        /** Parameters that hold a level task number (-1: none). */
        public final int[] taskParams;

        Kind(int kind, String name, String[] params, int[] idParams, int[] taskParams) {
            this.kind = kind;
            this.name = name;
            this.params = params;
            this.idParams = idParams;
            this.taskParams = taskParams;
        }

        /** The name of parameter {@code i}. */
        public String param(int i) {
            return i < params.length ? params[i] : "p" + i;
        }
    }

    private static final Map<Integer, Kind> KINDS = new HashMap<Integer, Kind>();
    private static final int[] NONE = {};
    private static final String[] SPRITE = {"facing", "anim", "layer"};

    private static void add(int kind, String name, String[] params, int[] ids, int[] tasks) {
        KINDS.put(Integer.valueOf(kind), new Kind(kind, name, params, ids, tasks));
    }

    private static void add(int kind, String name, String... params) {
        add(kind, name, params, NONE, NONE);
    }

    static {
        add(PLAYER, "player start (Sonic)", "facing");
        add(PLAYER_WEREHOG, "player start (Werehog)", "facing");
        add(LAUNCHER, "launcher (spring, dash panel, boost ring)", "facing", "variant", "speed x", "speed y", "layer", "p5", "p6");
        add(37, "launcher (alternate kind)", "facing", "variant", "speed x", "speed y", "layer", "p5", "p6");
        add(ENEMY, "enemy", "facing", "variant", "box x", "box y", "box w", "box h", "layer", "group", "order", "hits");
        add(39, "enemy (alternate)", "facing", "variant", "box x", "box y", "box w", "box h", "layer", "group", "order", "hits");
        add(38, "leaping enemy");
        add(COLLECTIBLE, "ring or item box", "facing", "variant", "layer", "copies", "copy step x", "copy step y");
        add(5, "scenery", SPRITE);
        add(7, "sprite (goal sign; variant 3: ring reward)", SPRITE);
        add(8, "scenery", SPRITE);
        add(9, "proximity-animated sprite (lanterns, banners)", SPRITE);
        add(SWING, "swinging pole or chain", "anim", "p1", "layer", "segments", "palette", "direction");
        add(11, "breakable", "facing", "anim");
        add(PLATFORM, "platform", "anim", "p1", "p2", "axis", "speed", "wait", "travel");
        add(13, "lift");
        add(14, "boss (laser)");
        add(15, "scenery", SPRITE);
        add(16, "scenery", SPRITE);
        add(17, "player link");
        add(18, "scenery", SPRITE);
        add(20, "encounter zone");
        add(22, "sign", SPRITE);
        add(23, "scenery", SPRITE);
        add(24, "scenery", SPRITE);
        add(25, "region hazard");
        add(CHECKPOINT, "checkpoint");
        add(CRUSHER, "crusher", "p0", "box x", "box y", "box w", "box h", "axis", "direction", "speed", "layer");
        add(TOUCH_HAZARD, "touch hazard (flame jet)", "facing", "anim", "layer");
        add(30, "boss (scrolling; anim 25: parallax sprite)");
        add(31, "inert sprite");
        add(32, "scenery", SPRITE);
        add(33, "scenery", SPRITE);
        add(34, "encounter switch");
        add(36, "scenery (no collision)", SPRITE);
        add(40, "sprite (no collision)");
        add(CHIP, "Chip (loads his sprite for the dialogs; makes nothing)", SPRITE);
        add(PATH_HEADER, "path start (activation: path flags)", new String[] {"first point id"}, new int[] {0}, NONE);
        add(PATH_POINT, "path point (activation: segment flags)", new String[] {"next point id"}, new int[] {0}, NONE);
        add(REGION_TRIGGER, "region trigger (actors)",
                new String[] {"w", "h", "action", "watched id 1", "watched id 2", "watched id 3", "target id 1", "target id 2", "target id 3"},
                new int[] {3, 4, 5, 6, 7, 8}, NONE);
        add(REGION_TASK_TRIGGER, "region trigger (level tasks)",
                new String[] {"w", "h", "action", "watched id 1", "watched id 2", "watched id 3", "task 1", "task 2", "task 3"},
                new int[] {3, 4, 5}, new int[] {6, 7, 8});
        add(STATE_TRIGGER, "state trigger",
                new String[] {"condition", "watched id 1", "watched id 2", "watched id 3", "target 1", "target 2", "target 3"},
                new int[] {1, 2, 3}, NONE);
        add(LEVEL_REGION, "level region", "w", "h");
        add(CAMERA_REGION, "camera region", "w", "h", "limits", "trigger x", "trigger y", "trigger w", "trigger h");
        add(107, "3D dragon pillar (240x320 only)", "w", "h", "p2", "mirror", "layer");
        add(108, "3D toppling column (240x320 only)");
        add(109, "kind 109 (240x320 only)");
    }

    /** The kind's description, or null for a kind the 176x220 loader makes nothing of. */
    public static Kind of(int kind) {
        return KINDS.get(Integer.valueOf(kind));
    }

    /** The kind's name, or "kind n". */
    public static String name(int kind) {
        Kind k = of(kind);
        return k != null ? k.name : "kind " + kind;
    }

    /**
     * True for the record kinds that are not drawn objects: paths, triggers, regions, camera regions.
     */
    public static boolean isLogic(int kind) {
        return kind >= PATH_HEADER && kind <= CAMERA_REGION;
    }

    /**
     * The record ids {@code r} names in its parameters (path links, trigger watches and targets). A
     * state trigger's targets are record ids only for its conditions 0-2 (3-5 start level tasks).
     */
    public static int[] linkedIds(StageRecord r) {
        Kind k = of(r.kind);
        if (k == null) {
            return NONE;
        }
        int[] idx = k.idParams;
        if (r.kind == STATE_TRIGGER && r.param(0) % 10 <= 2 /* as Actor.updateActorStateTrigger */) {
            idx = new int[] {1, 2, 3, 4, 5, 6};
        }
        int n = 0;
        int[] out = new int[idx.length];
        for (int i : idx) {
            if (i < r.params.length && r.params[i] >= 0) {
                out[n++] = r.params[i];
            }
        }
        return java.util.Arrays.copyOf(out, n);
    }
}
