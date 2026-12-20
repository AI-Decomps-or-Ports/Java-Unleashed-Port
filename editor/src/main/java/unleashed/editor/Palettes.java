package unleashed.editor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import unleashed.advance.stage.LevelData;
import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.StageBuilder;
import unleashed.advance.stage.StageLoader;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * What the editors paint and place with: every tile of a tileset (with the ground it brings,
 * {@link TileShapes}) and every kind of object the day stages use, each with the default params
 * of its first use in an original stage and its original sprite. Worked out at run time from the
 * player's game files.
 */
public final class Palettes {
    private Palettes() {}

    /** A tile to paint: id, flips, and the collision shape painted with it. */
    public static final class TileEntry {
        public final int tile, layer, shape, uses;

        TileEntry(int tile, int layer, int shape, int uses) {
            this.tile = tile;
            this.layer = layer;
            this.shape = shape;
            this.uses = uses;
        }
    }

    /** An object to place: a template whose position params are relative to (0, 0). */
    public static final class ObjectEntry {
        public final String name;
        public final DocObject template;

        ObjectEntry(String name, DocObject template) {
            this.name = name;
            this.template = template;
        }

        /** A new object at section position (x, y). */
        public DocObject at(int x, int y) {
            DocObject o = template.copy();
            o.shift(x, y);
            return o;
        }
    }

    private static final Map<Integer, List<TileEntry>> TILES = new LinkedHashMap<Integer, List<TileEntry>>();
    private static List<ObjectEntry> objects;

    /**
     * The tiles of a tileset's layer (1 stage, 0 background): every id the original stages of that
     * tileset use and every frame of the tileset sprite, most used first within the stage layer's
     * ground kinds (ground tiles, then the rest).
     */
    public static synchronized List<TileEntry> tiles(int tileset, int layer) {
        int key = tileset * 2 + layer;
        List<TileEntry> out = TILES.get(key);
        if (out != null) return out;
        TreeSet<Integer> ids = new TreeSet<Integer>();
        final int[] uses = new int[256];
        try {
            for (int level : TileShapes.SOURCES[tileset]) {
                LevelData d = LevelData.load(level);
                for (int y = 0; y < d.rows[layer]; y++) {
                    for (int x = 0; x < d.cols[layer]; x++) {
                        int t = d.tile(layer, x, y);
                        if (t != 255) {
                            ids.add(t);
                            uses[t]++;
                        }
                    }
                }
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        OriginalSprite ts = Art.tileset(tileset, layer);
        if (ts != null) for (int i = 0; i < Math.min(255, ts.frameCount()); i++) ids.add(i);
        TileShapes shapes = layer == 1 ? TileShapes.of(tileset) : null;
        out = new ArrayList<TileEntry>();
        for (int id : ids) out.add(new TileEntry(id, layer, shapes == null ? Shapes.EMPTY : shapes.defaultShape(id), uses[id]));
        out = Collections.unmodifiableList(out);
        TILES.put(key, out);
        return out;
    }

    /** The entry for a tile id, or a plain one. */
    public static TileEntry tile(int tileset, int layer, int id) {
        for (TileEntry e : tiles(tileset, layer)) if (e.tile == id) return e;
        return new TileEntry(id, layer, layer == 1 ? TileShapes.of(tileset).defaultShape(id) : Shapes.EMPTY, 0);
    }

    /** Every object kind the day stages use (and a few the editor adds), in kind order. */
    public static synchronized List<ObjectEntry> objects() {
        if (objects != null) return objects;
        Map<String, ObjectEntry> byKey = new LinkedHashMap<String, ObjectEntry>();
        // made-up ones first, so a stage always has these
        add(byKey, "PLAYER START", obj(Kind.PLAYER_START, 196608, 0, -1, new int[] {0}));
        add(byKey, "GOAL", obj(Kind.GOAL, 37, -1, -1, new int[] {-48, -128, 48, 0}));
        add(byKey, "LAYER SWITCH", obj(Kind.LAYER_SWITCH, -1, -1, -1, new int[] {16, 80, 0, 1, 0, -1, -1}));
        add(byKey, "DEADLY FLOOR", obj(Kind.HAZARD, -1, -1, -1, new int[] {StageObject.HAZARD_DEADLY_FLOOR, 32, 16}));
        for (int level : StageLoader.DAY_STAGES) {
            for (StageObject s : StageBuilder.recordObjects(level)) {
                if (!placeable(s)) continue;
                DocObject o = DocObject.fromStage(s, 0, 0);
                o.shift(-o.x, -o.y);
                o.id = -1;
                add(byKey, label(o), o);
            }
        }
        List<ObjectEntry> list = new ArrayList<ObjectEntry>(byKey.values());
        Collections.sort(list, new Comparator<ObjectEntry>() {
            @Override
            public int compare(ObjectEntry a, ObjectEntry b) {
                int k = a.template.kind.ordinal() - b.template.kind.ordinal();
                if (k != 0) return k;
                k = a.template.sprite - b.template.sprite;
                if (k != 0) return k;
                return a.template.anim - b.template.anim;
            }
        });
        objects = Collections.unmodifiableList(list);
        return objects;
    }

    private static DocObject obj(Kind k, int type, int sprite, int anim, int[] params) {
        DocObject o = new DocObject(k, 0, 0, type, params);
        o.sprite = sprite;
        o.anim = anim;
        return o;
    }

    private static boolean placeable(StageObject s) {
        if (s.kind == Kind.OTHER) {
            int b = s.param(0, -1);
            return b == StageObject.BEHAVIOR_SWING || b == StageObject.BEHAVIOR_WATER || b == StageObject.BEHAVIOR_RING_REWARD
                    || b == StageObject.BEHAVIOR_CAMERA_REGION;
        }
        return true;
    }

    private static void add(Map<String, ObjectEntry> m, String name, DocObject o) {
        if (!m.containsKey(name)) m.put(name, new ObjectEntry(name, o));
    }

    /** A short name that tells the variants apart (also the palette's key: one entry per name). */
    static String label(DocObject o) {
        String flip = o.flip ? " L" : "";
        switch (o.kind) {
            case RING: return "RING";
            case ITEM_BOX: return "ITEM " + reward(o.param(0, 0));
            case SPRING: return (o.sprite == 37 ? "BOUNCE PAD " : "SPRING ") + o.anim + flip;
            case DASH_PANEL: return "DASH PANEL " + o.anim + flip;
            case BOOST_RING: return "BOOST RING " + o.anim + flip;
            case ENEMY: return (o.sprite == 38 ? "FISH" : o.sprite == 4 ? "ENEMY 4" : "ROBOT") + " " + o.param(1, 0);
            case CHECKPOINT: return "CHECKPOINT";
            case GOAL: return "GOAL";
            case PLAYER_START: return "PLAYER START";
            case DECORATION: return "DECOR " + o.sprite + "." + o.anim + flip;
            case HAZARD:
                return o.param(0, 0) == StageObject.HAZARD_TOUCH ? "SPIKES " + o.param(1, 0) + flip : "DEADLY FLOOR";
            case PLATFORM:
                switch (o.param(0, 0)) {
                    case StageObject.PLATFORM_LIFT: return "BUBBLE LIFT";
                    case StageObject.PLATFORM_CRUSHER: return "CRUSHER";
                    default: return "PLATFORM " + o.param(5, 0) + (o.param(1, 0) == 1 ? " V" : " H");
                }
            case OTHER:
                switch (o.param(0, -1)) {
                    case StageObject.BEHAVIOR_SWING: return "SWING";
                    case StageObject.BEHAVIOR_WATER: return "WATER";
                    case StageObject.BEHAVIOR_RING_REWARD: return "BIG RING";
                    case StageObject.BEHAVIOR_CAMERA_REGION: return "CAMERA AREA";
                    case StageObject.BEHAVIOR_TRIGGER: return o.param(1, 0) == 103 ? "STORY TRIGGER" : "TRIGGER " + o.param(1, 0);
                    default: return "OTHER " + o.param(0, -1);
                }
            default: return o.kind.name().replace('_', ' ');
        }
    }

    static String reward(int r) {
        switch (r) {
            case StageObject.REWARD_RING_BUNDLE: return "RINGS";
            case StageObject.REWARD_BOOST: return "BOOST";
            case StageObject.REWARD_SHIELD: return "SHIELD";
            case StageObject.REWARD_INVINCIBLE: return "STAR";
            case StageObject.REWARD_EXTRA_LIFE: return "1UP";
            default: return "" + r;
        }
    }

    /** Names of an object's params for the inspector (docs/ADVANCE.md, "Objects"). */
    public static String[] paramNames(DocObject o) {
        switch (o.kind) {
            case PLAYER_START: return new String[] {"facing left"};
            case SPRING: return new String[] {"speed x", "speed y", "variant", "grounded", "flag 5", "flag 6"};
            case DASH_PANEL: return new String[] {"speed x", "speed y", "variant"};
            case BOOST_RING: return new String[] {"speed x", "speed y", "variant", "no gravity", "no control"};
            case ENEMY: return new String[] {"kind", "variant", "box left", "box top", "box right", "box bottom", "hits"};
            case ITEM_BOX: return new String[] {"reward (1,2,4,8,16,32)"};
            case GOAL: return new String[] {"left", "top", "right", "bottom"};
            case LAYER_SWITCH: return new String[] {"width", "height", "layer moving right", "layer moving left", "grounded only", "loop x", "loop y"};
            case HAZARD:
                return o.param(0, 0) == StageObject.HAZARD_TOUCH ? new String[] {"type", "variant"} : new String[] {"type", "width", "height"};
            case PLATFORM:
                switch (o.param(0, 0)) {
                    case StageObject.PLATFORM_LIFT: return new String[] {"mode", "duration", "variant"};
                    case StageObject.PLATFORM_CRUSHER: return new String[] {"mode", "left", "top", "right", "bottom", "axis", "direction", "speed"};
                    default: return new String[] {"mode", "axis (0 x, 1 y)", "speed", "wait", "travel", "variant"};
                }
            case DECORATION: return new String[] {"variant"};
            case OTHER:
                switch (o.param(0, -1)) {
                    case StageObject.BEHAVIOR_SWING: return new String[] {"behavior", "segments", "palette", "start direction"};
                    case StageObject.BEHAVIOR_WATER: return new String[] {"behavior", "width", "height"};
                    case StageObject.BEHAVIOR_CAMERA_REGION: return new String[] {"behavior", "width", "height", "flags"};
                    case StageObject.BEHAVIOR_TRIGGER: return new String[] {"behavior", "kind", "action", "width", "height", "task"};
                    default: return new String[] {"behavior"};
                }
            default: return new String[0];
        }
    }

    /** The palette name of a placed object. */
    public static String name(DocObject o) {
        return label(o);
    }
}
