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
import unleashed.advance.stage.StageLoader;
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
            o.x += x;
            o.y += y;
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

    /** Every object kind the day stages use (and the layer switch), in kind order. */
    public static synchronized List<ObjectEntry> objects() {
        if (objects != null) return objects;
        Map<String, ObjectEntry> byKey = new LinkedHashMap<String, ObjectEntry>();
        add(byKey, "PLAYER START", new DocObject(0, 0, 0, new int[] {0}));
        // the goal region: placed by its bottom centre
        add(byKey, "GOAL", new DocObject(102, -48, -128, new int[] {96, 128, 3}));
        add(byKey, "LAYER SWITCH", new DocObject(DocObject.SWITCH, 0, 0, new int[] {16, 80, 0, 1, 0}));
        for (int level : StageLoader.DAY_STAGES) {
            LevelData d = StageDoc.level(level);
            for (short[] r : d.records) {
                int k = r[0];
                if (k == LevelData.KIND_PATH_HEADER || k == LevelData.KIND_PATH_POINT || k == 104 || k == 103) continue;
                DocObject o = DocObject.fromRecord(r);
                if (o.type() == Kind.OTHER && k != 10 && k != 105 && k != 106 && !(k == 7 && o.param(1, 0) == 3)) continue;
                if (k == 102 && !o.isGoal()) continue;
                int[] reg = o.region();
                if (reg != null) {
                    o.x = -(reg[2] - reg[0]) / 2;
                    o.y = -(reg[3] - reg[1]);
                } else {
                    o.x = 0;
                    o.y = 0;
                }
                o.id = 0;
                o.activation = 0;
                if (k == 6 && o.params.length > 3) o.params[3] = 0; // one ring, not a row
                add(byKey, label(o), o);
            }
        }
        List<ObjectEntry> list = new ArrayList<ObjectEntry>(byKey.values());
        Collections.sort(list, new Comparator<ObjectEntry>() {
            @Override
            public int compare(ObjectEntry a, ObjectEntry b) {
                int k = a.template.type().ordinal() - b.template.type().ordinal();
                if (k != 0) return k;
                k = a.template.kind - b.template.kind;
                if (k != 0) return k;
                return a.template.anim() - b.template.anim();
            }
        });
        objects = Collections.unmodifiableList(list);
        return objects;
    }

    private static void add(Map<String, ObjectEntry> m, String name, DocObject o) {
        if (!m.containsKey(name)) m.put(name, new ObjectEntry(name, o));
    }

    /** A short name that tells the variants apart (also the palette's key: one entry per name). */
    static String label(DocObject o) {
        String flip = o.canFlip() && o.flipped() && !o.isStart() ? " L" : "";
        int v = o.param(1, 0);
        switch (o.type()) {
            case PLAYER_START: return "PLAYER START";
            case RING: return o.copies() > 0 ? "RINGS x" + (o.copies() + 1) : "RING";
            case ITEM_BOX: return "ITEM " + (v == 0 ? "RINGS" : v == 3 ? "BOOST" : v == 6 ? "SHIELD" : v == 10 ? "STAR" : "1UP");
            case SPRING: return (o.kind == 37 ? "BOUNCE PAD " : "SPRING ") + v + flip;
            case DASH_PANEL: return "DASH PANEL " + v + flip;
            case BOOST_RING: return "BOOST RING " + v + flip;
            case ENEMY: return (o.kind == 38 ? "FISH" : o.kind == 4 ? "ENEMY 4" : "ROBOT") + " " + v + flip;
            case CHECKPOINT: return "CHECKPOINT";
            case GOAL: return "GOAL";
            case LAYER_SWITCH: return "LAYER SWITCH";
            case DECORATION: return "DECOR " + o.kind + "." + o.anim() + flip;
            case HAZARD: return "SPIKES " + v + flip;
            case PLATFORM:
                if (o.kind == 13) return "BUBBLE LIFT";
                if (o.kind == 27) return "CRUSHER";
                return "PLATFORM " + o.param(0, 0) + (o.param(3, 0) == 1 ? " V" : " H");
            default:
                switch (o.kind) {
                    case 10: return "SWING";
                    case 105: return "WATER";
                    case 106: return "CAMERA AREA";
                    case 7: return "BIG RING";
                    case 102: return "TRIGGER";
                    case 103: return "STORY TRIGGER";
                    default: return "KIND " + o.kind;
                }
        }
    }

    /** Names of a record's params for the inspector (docs/STAGE-FORMAT.md, "Objects"). */
    public static String[] paramNames(DocObject o) {
        switch (o.kind) {
            case 0: case 19: return new String[] {"facing left"};
            case 1: case 37: return new String[] {"mirrored", "variant", "speed x", "speed y", "grounded", "flag 5", "flag 6"};
            case 4: case 38: case 39: return new String[] {"facing left", "variant", "box left", "box top", "box width", "box height", "p6", "p7", "p8", "hits"};
            case 6: return new String[] {"mirrored", "variant", "p2", "copies", "step x", "step y"};
            case 10: return new String[] {"mirrored", "variant", "p2", "segments", "palette", "start direction"};
            case 12: return new String[] {"variant", "p1", "p2", "axis (0 x, 1 y)", "speed", "wait", "travel"};
            case 13: return new String[] {"variant", "duration"};
            case 27: return new String[] {"mirrored", "box left", "box top", "box width", "box height", "axis", "direction", "speed"};
            case 28: return new String[] {"mirrored", "variant"};
            case 102: case 103: return new String[] {"width", "height", "action", "p3", "p4", "p5", "task"};
            case 104: return new String[] {"action"};
            case 105: return new String[] {"width", "height"};
            case 106: return new String[] {"width", "height", "flags"};
            case DocObject.SWITCH: return new String[] {"width", "height", "layer moving right", "layer moving left", "grounded only"};
            default: return new String[] {"mirrored", "variant"};
        }
    }

    /** The palette name of a placed object. */
    public static String name(DocObject o) {
        return label(o);
    }
}
