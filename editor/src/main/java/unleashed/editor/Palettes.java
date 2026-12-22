package unleashed.editor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import unleashed.advance.stage.GameVariant;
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

    /**
     * The groups of the object palette, in palette order (docs/EDITOR.md, "Objects"). Every
     * object the four day stages use is in one of them.
     */
    public enum Category {
        PLAYER("PLAYER"),
        RINGS("RINGS & ITEMS"),
        LAUNCHERS("SPRINGS & BOOSTERS"),
        ENEMIES("ENEMIES"),
        HAZARDS("HAZARDS"),
        PLATFORMS("PLATFORMS & MOVING THINGS"),
        TRIGGERS("TRIGGERS & LAYERS"),
        GOAL("CHECKPOINTS & GOAL"),
        DECORATION("DECORATION");

        public final String title;

        Category(String title) {
            this.title = title;
        }
    }

    /** An object to place: a template whose position params are relative to (0, 0). */
    public static final class ObjectEntry {
        public final String name;
        public final DocObject template;
        public final Category category;
        /** A short line saying what it does (palette tooltips, the phone's tray hint). */
        public final String help;

        ObjectEntry(String name, DocObject template) {
            this.name = name;
            this.template = template;
            this.category = category(template);
            this.help = help(template);
        }

        /** A new object at section position (x, y). */
        public DocObject at(int x, int y) {
            DocObject o = template.copy();
            o.x += x;
            o.y += y;
            return o;
        }

        /** True if every word of {@code query} is in the name, the group or the help (case ignored). */
        public boolean matches(String query) {
            if (query == null || query.trim().isEmpty()) return true;
            String hay = (name + " " + category.title + " " + help).toUpperCase(java.util.Locale.ROOT);
            for (String w : query.trim().toUpperCase(java.util.Locale.ROOT).split("\\s+")) if (!hay.contains(w)) return false;
            return true;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    /** The palette entries matching a search (all of them for an empty one), in palette order. */
    public static List<ObjectEntry> filter(String query) {
        List<ObjectEntry> out = new ArrayList<ObjectEntry>();
        for (ObjectEntry e : objects()) if (e.matches(query)) out.add(e);
        return out;
    }

    /** The palette entries of one group. */
    public static List<ObjectEntry> inCategory(Category c) {
        List<ObjectEntry> out = new ArrayList<ObjectEntry>();
        for (ObjectEntry e : objects()) if (e.category == c) out.add(e);
        return out;
    }

    /** The group an object belongs to. */
    public static Category category(DocObject o) {
        switch (o.type()) {
            case PLAYER_START: return Category.PLAYER;
            case RING: case ITEM_BOX: return Category.RINGS;
            case SPRING: case DASH_PANEL: case BOOST_RING: return Category.LAUNCHERS;
            case ENEMY: return Category.ENEMIES;
            case HAZARD: return Category.HAZARDS;
            case PLATFORM: return o.kind == 27 ? Category.HAZARDS : Category.PLATFORMS;
            case CHECKPOINT: case GOAL: return Category.GOAL;
            case LAYER_SWITCH: return Category.TRIGGERS;
            case DECORATION: return o.kind == 7 ? Category.GOAL : Category.DECORATION;
            default:
                if (o.kind == 10 || o.kind == 107) return Category.PLATFORMS; // swing; the 240x320 3D pillar
                if (o.kind == 11) return Category.HAZARDS; // breakable (240x320)
                if (o.kind == 108 || o.kind == 109) return Category.DECORATION;
                if (o.kind == 7) return Category.RINGS; // the big ring
                return Category.TRIGGERS;
        }
    }

    private static final Map<String, List<TileEntry>> TILES = new LinkedHashMap<String, List<TileEntry>>();
    private static final Map<GameVariant, List<ObjectEntry>> OBJECTS = new java.util.EnumMap<GameVariant, List<ObjectEntry>>(GameVariant.class);

    /** The tile palette's filter chips: what a tile's ground does. */
    public enum TileGroup {
        ALL("ALL"),
        SOLID("SOLID"),
        SLOPES("SLOPES"),
        DEADLY("DEADLY"),
        DECOR("DECOR");

        public final String title;

        TileGroup(String title) {
            this.title = title;
        }
    }

    /** The one-line legend for the tile palette's corner marks. */
    public static final String LEGEND = "RED: SOLID  CYAN: SHAPED (SLOPE, LINE)  MAGENTA: DEADLY  NONE: NO GROUND";

    /** The corner mark colour (ARGB) of a tile's shape, or 0 for none (no ground). */
    public static int markColour(int shape) {
        if (shape == Shapes.EMPTY) return 0;
        return shape == Shapes.DEADLY ? 0xFFF030F0 : shape == Shapes.SOLID ? 0xFFE03030 : 0xFF30E0FF;
    }

    /** The group of a tile of tileset {@code tileset} (stage layer; background tiles are DECOR). */
    public static TileGroup group(int tileset, TileEntry e) {
        if (e.layer != 1 || e.shape == Shapes.EMPTY) return TileGroup.DECOR;
        if (e.shape == Shapes.DEADLY) return TileGroup.DEADLY;
        if (e.shape == Shapes.SOLID || e.shape == Shapes.PLATFORM) return TileGroup.SOLID;
        if (e.shape == Shapes.TILE) {
            // the tile's own ground lines: flat ones are floors, the rest slopes and curves
            int[][] ps = TileShapes.of(GameVariant.current(), tileset).pieces(e.tile, 0);
            boolean flat = ps.length > 0;
            for (int[] p : ps) flat &= p[1] == p[3];
            return flat ? TileGroup.SOLID : TileGroup.SLOPES;
        }
        return TileGroup.SLOPES;
    }

    /** The tiles of a layer in one group (all of them for ALL), in palette order. */
    public static List<TileEntry> tiles(int tileset, int layer, TileGroup g) {
        if (g == null || g == TileGroup.ALL) return tiles(tileset, layer);
        List<TileEntry> out = new ArrayList<TileEntry>();
        for (TileEntry e : tiles(tileset, layer)) if (group(tileset, e) == g) out.add(e);
        return out;
    }

    /** A tile's line for a caption or tooltip: "TILE 42: SLOPE, USED 18 TIMES". */
    public static String groundLine(int tileset, TileEntry e) {
        if (e.layer != 1) return "BACKGROUND TILE " + e.tile + (e.uses > 0 ? ", USED " + e.uses + (e.uses == 1 ? " TIME" : " TIMES") : "");
        String ground;
        switch (group(tileset, e)) {
            case SOLID: ground = e.shape == Shapes.TILE ? "FLOOR (ITS OWN LINE)" : "SOLID GROUND"; break;
            case SLOPES: ground = "SLOPE OR CURVE"; break;
            case DEADLY: ground = "DEADLY"; break;
            default: ground = "NO GROUND"; break;
        }
        return "TILE " + e.tile + ": " + ground + (e.uses > 0 ? ", USED " + e.uses + (e.uses == 1 ? " TIME" : " TIMES") : ", NOT USED IN THE ORIGINALS");
    }

    /**
     * The tiles of a tileset's layer (1 stage, 0 background): every id the original stages of that
     * tileset use and every frame of the tileset sprite, most used first within the stage layer's
     * ground kinds (ground tiles, then the rest).
     */
    public static synchronized List<TileEntry> tiles(int tileset, int layer) {
        GameVariant v = GameVariant.current();
        String key = v.name() + (tileset * 2 + layer);
        List<TileEntry> out = TILES.get(key);
        if (out != null) return out;
        TreeSet<Integer> ids = new TreeSet<Integer>();
        final int[] uses = new int[256];
        try {
            for (int level : TileShapes.sources(v, tileset)) {
                LevelData d = StageDoc.level(v, level);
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
        } catch (java.io.UncheckedIOException e) {
            throw e;
        }
        OriginalSprite ts = Art.tileset(tileset, layer);
        if (ts != null) for (int i = 0; i < Math.min(255, ts.frameCount()); i++) ids.add(i);
        TileShapes shapes = layer == 1 ? TileShapes.of(v, tileset) : null;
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
        GameVariant build = GameVariant.current();
        List<ObjectEntry> objects = OBJECTS.get(build);
        if (objects != null) return objects;
        Map<String, ObjectEntry> byKey = new LinkedHashMap<String, ObjectEntry>();
        add(byKey, "PLAYER START", new DocObject(0, 0, 0, new int[] {0}));
        // the goal region: placed by its bottom centre
        add(byKey, "GOAL", new DocObject(102, -48, -128, new int[] {96, 128, 3}));
        if (EditorFeatures.ADVANCE) add(byKey, "LAYER SWITCH", new DocObject(DocObject.SWITCH, 0, 0, new int[] {16, 80, 0, 1, 0})); // the Java game has no layer-switch record
        for (int level : build.dayStages()) {
            LevelData d = StageDoc.level(build, level);
            for (short[] r : d.records) {
                int k = r[0];
                if (k == LevelData.KIND_PATH_HEADER || k == LevelData.KIND_PATH_POINT || k == 104 || k == 103) continue;
                DocObject o = DocObject.fromRecord(r);
                if (makesNothing(build, level, o)) continue;
                boolean mobileOnly = build == GameVariant.MOBILE && (k == 11 || k >= 107 && k <= 109);
                if (o.type() == Kind.OTHER && k != 10 && k != 105 && k != 106 && !(k == 7 && o.param(1, 0) == 3) && !mobileOnly) continue;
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
                // the activation word stays the first use's: the Java game wakes an actor only with its bit 1
                // (Actor.setActivationFlags; 0 made placed parts that never showed up in the game)
                if (k == 6 && o.params.length > 3) o.params[3] = 0; // one ring, not a row
                add(byKey, label(o), o);
            }
        }
        // the item boxes the day stages don't use but the game has (Advance maps them all)
        ObjectEntry box = byKey.get("ITEM BOX: RINGS");
        if (box != null) {
            for (int v : new int[] {6, 10}) {
                DocObject o = box.template.copy();
                o.params[1] = v;
                add(byKey, label(o), o);
            }
        }
        List<ObjectEntry> list = new ArrayList<ObjectEntry>(byKey.values());
        Collections.sort(list, new Comparator<ObjectEntry>() {
            @Override
            public int compare(ObjectEntry a, ObjectEntry b) {
                int k = a.category.ordinal() - b.category.ordinal();
                if (k != 0) return k;
                k = a.template.type().ordinal() - b.template.type().ordinal();
                if (k != 0) return k;
                k = a.template.kind - b.template.kind;
                if (k != 0) return k;
                return a.template.anim() - b.template.anim();
            }
        });
        objects = Collections.unmodifiableList(list);
        OBJECTS.put(build, objects);
        return objects;
    }

    /** Apotos 1 of the 240x320 build goes on as the Werehog after its goal (x 13219): nothing past it is offered. */
    static final int MOBILE_AP1 = 3, MOBILE_AP1_GOAL_X = 13219;

    /**
     * Records the 240x320 game makes nothing of (docs/OBJECTS-V125.md): scenery 5 with look 140-150, 32 with
     * 50-56, platform 12 with variant 27, the plant creatures on vines (launchers 73-77), and Apotos 1's
     * Werehog part.
     */
    static boolean makesNothing(GameVariant build, int level, DocObject o) {
        if (build != GameVariant.MOBILE) return false;
        int v = o.param(1, 0);
        if (level == MOBILE_AP1 && o.x > MOBILE_AP1_GOAL_X) return true;
        switch (o.kind) {
            case 5: return v >= 140 && v <= 150;
            case 32: return v >= 50 && v <= 56;
            case 12: return o.param(0, 0) == 27;
            case 1: case 37: return v >= 73 && v <= 77;
            default: return false;
        }
    }

    private static void add(Map<String, ObjectEntry> m, String name, DocObject o) {
        if (!m.containsKey(name)) m.put(name, new ObjectEntry(name, o));
    }

    /** The eight directions, for launchers: from a speed (x, y), y down. */
    static String direction(int vx, int vy) {
        if (vx == 0 && vy == 0) return "";
        double a = Math.toDegrees(Math.atan2(-vy, vx));
        int i = Math.floorMod((int) Math.round(a / 45.0), 8);
        return new String[] {"RIGHT", "UP-RIGHT", "UP", "UP-LEFT", "LEFT", "DOWN-LEFT", "DOWN", "DOWN-RIGHT"}[i];
    }

    /** What the enemy record kinds are (named after their sprites in pack /7). */
    public static String enemyName(int kind) {
        switch (kind) {
            case 4: return "EGG FIGHTER";
            case 39: return "RED CRAWLER";
            case 38: return "PIRANHA";
            default: return "ENEMY " + kind;
        }
    }

    /** A short name that tells the variants apart (also the palette's key: one entry per name). */
    static String label(DocObject o) {
        boolean left = o.canFlip() && o.flipped() && !o.isStart();
        String flip = left ? " L" : "";
        int v = o.param(1, 0);
        if (GameVariant.current() == GameVariant.MOBILE) {
            String m = mobileLabel(o, v, left, flip);
            if (m != null) return m;
        }
        switch (o.type()) {
            case PLAYER_START: return "PLAYER START";
            case RING: return o.copies() > 0 ? "RINGS x" + (o.copies() + 1) : "RING";
            case ITEM_BOX: return "ITEM BOX: " + (v == 0 ? "RINGS" : v == 3 ? "BOOST" : v == 6 ? "SHIELD" : v == 10 ? "INVINCIBLE" : "1-UP");
            case SPRING:
                if (o.kind == 37) return "BOUNCE DRUM" + (v != 2 ? " " + v : "");
                return "SPRING " + direction(o.param(2, 0), o.param(3, 0)) + (v == 16 || v == 20 ? " (GROUND)" : "") + (left ? " (MIRRORED)" : "");
            case DASH_PANEL: return "DASH PANEL " + direction(o.param(2, 0), 0) + (v != 40 ? " " + v : "");
            case BOOST_RING: return "BOOST RING " + direction(o.param(2, 0), o.param(3, 0)) + (o.param(5, 0) == 1 ? "" : " (ARC)") + (left ? " (MIRRORED)" : "");
            case ENEMY: return enemyName(o.kind) + (v != 0 ? " " + v : "") + (left ? " FACING LEFT" : "");
            case CHECKPOINT: return "CHECKPOINT";
            case GOAL: return "GOAL";
            case LAYER_SWITCH: return "LAYER SWITCH";
            case DECORATION:
                switch (o.kind) {
                    case 5: return "VINE " + v + flip;
                    case 7: return "END SIGN";
                    case 15: return "PILLAR MARK " + v + flip;
                    case 22: return "ARROW SIGN " + v + flip;
                    case 41: return "START MARKER" + flip;
                    case 6: return "ITEM " + v;
                    default: return "DECOR " + o.kind + "." + o.anim() + flip;
                }
            case HAZARD: return "TOUCH HAZARD " + v + flip;
            case PLATFORM:
                if (o.kind == 13) return "BUBBLE LIFT " + o.param(1, 0);
                if (o.kind == 27) return "CRUSHER BLOCK";
                {
                    int pv = o.param(0, 0);
                    String look = pv <= 2 ? "WOOD" : pv == 3 || pv == 15 || pv == 21 ? "CRUMBLING" : "STONE";
                    String move = o.param(6, 0) == 0 ? "" : o.param(3, 0) == 1 ? " UP-DOWN" : " SIDEWAYS";
                    return look + " PLATFORM" + move + (pv != 0 && pv != 3 ? " " + pv : "");
                }
            default:
                switch (o.kind) {
                    case 10: return "SWING POLE" + (v != 0 ? " " + v : "");
                    case 105: return "WATER AREA";
                    case 106: return "CAMERA AREA";
                    case 7: return "BIG RING";
                    case 102: return "TRIGGER";
                    case 103: return "STORY TRIGGER";
                    case 104: return "STATE TRIGGER";
                    default: return "KIND " + o.kind;
                }
        }
    }

    /** The 240x320 build's own names where its kinds differ (docs/OBJECTS-V125.md; ours, no names are in the game). */
    static String mobileLabel(DocObject o, int v, boolean left, String flip) {
        switch (o.kind) {
            case 4: return (v == 0 ? "LEAPING FISH" : "PATROL ROBOT " + v) + (left ? " FACING LEFT" : "");
            case 37: return "UMBRELLA DRUM" + (v != 2 ? " " + v : "");
            case 5: return "SCENERY " + v + flip;
            case 8: return "SCENERY B " + v + flip;
            case 9: return "TOUCH SCENERY " + v + flip;
            case 11: return "BREAKABLE " + v + flip;
            case 28: return "TOUCH HAZARD " + v + flip;
            case 36: return "SOLID SCENERY " + v + flip;
            case 31: return "STATIC SPRITE " + v + flip;
            case 107: return "3D PILLAR";
            case 108: return "3D OBJECT (MAZURI)";
            case 109: return "3D OBJECT (SPAGONIA)";
            case 22: return "HINT ICON " + v + flip;
            case 15: case 16: case 18: case 23: case 24: case 32: case 33: return "SCENERY " + o.kind + "-" + v + flip;
            default: return null;
        }
    }

    /** One line about what an object does. */
    public static String help(DocObject o) {
        if (GameVariant.current() == GameVariant.MOBILE) {
            switch (o.kind) {
                case 9: return "Scenery that plays its touch animation when Sonic touches it.";
                case 11: return "Breaks when Sonic hits it (its next look is the broken one).";
                case 36: return "Solid scenery: Sonic stands on it and can't pass it.";
                case 37: return "An umbrella drum: bounces Sonic up.";
                case 107: return "A turning 3D pillar (Chun-Nan): carries Sonic round it. Its box is where it acts.";
                case 108: case 109: return "A 3D object of the 240x320 game (being worked out by the objects team).";
                default: break;
            }
        }
        switch (o.type()) {
            case PLAYER_START: return "Where Sonic starts. One per stage; FLIP makes him face left.";
            case RING: return "A ring. Use the RING tool for lines, arcs and circles.";
            case ITEM_BOX: return "An item box (monitor): opened by touch.";
            case SPRING: return o.kind == 37 ? "A drum: bounces Sonic up." : "Throws Sonic; the arc shows where he goes.";
            case DASH_PANEL: return "Speeds Sonic up along the ground.";
            case BOOST_RING: return "Shoots Sonic in a straight line (or an arc).";
            case ENEMY:
                return o.kind == 38 ? "Leaps out when Sonic is in its box (badnik, enemy)."
                        : "Patrols its box and charges when Sonic is ahead (badnik, enemy).";
            case HAZARD: return "Hurts Sonic on touch.";
            case PLATFORM:
                if (o.kind == 13) return "An air bubble: carries Sonic up for a while.";
                if (o.kind == 27) return "A block that moves in its box and crushes.";
                return "A platform; its line shows where it travels.";
            case CHECKPOINT: return "Saves the time; Sonic comes back here.";
            case GOAL: return "Touching it ends the stage. One per stage.";
            case LAYER_SWITCH: return "Moves Sonic to collision layer 0 or 1 (for loops, crossings).";
            case DECORATION: return o.kind == 7 ? "The END sign behind the goal." : "Only a picture.";
            default:
                switch (o.kind) {
                    case 10: return "A pole Sonic grabs and swings from.";
                    case 105: return "Water: slow physics and an air count.";
                    case 106: return "Holds the camera inside its box.";
                    case 7: return "Gives rings when touched.";
                    default: return "A trigger region.";
                }
        }
    }

    /**
     * Names of a record's params for the inspector. "draw layer" is the order the game draws the actor in
     * (10 in front, -10 behind the ground), not a collision layer (F-ED10: it showed as "LAYER 10").
     */
    public static String[] paramNames(DocObject o) {
        switch (o.kind) {
            case 0: case 19: return new String[] {"facing left"};
            case 1: case 37: return new String[] {"mirrored", "variant (look)", "speed x", "speed y", "draw layer", "no gravity", "no control"};
            case 4: case 39: return new String[] {"facing left", "variant", "box left", "box top", "box width", "box height", "draw layer", "group", "order", "hits"};
            case 38: return new String[] {"facing left", "variant", "box left", "box top", "box width", "box height", "draw layer"};
            case 6: return new String[] {"mirrored", "variant", "draw layer", "copies", "step x", "step y"};
            case 10: return new String[] {"base look", "variant", "draw layer", "segments", "palette", "start direction"};
            case 12: return new String[] {"variant", "p1", "p2", "axis (0 x, 1 y)", "speed", "wait", "travel (px)"};
            case 26: return new String[] {"mirrored", "variant", "draw layer"};
            case 13: return new String[] {"variant", "duration"};
            case 27: return new String[] {"mirrored", "box left", "box top", "box width", "box height", "axis", "direction", "speed"};
            case 28: return new String[] {"mirrored", "variant"};
            case 9: return new String[] {"mirrored", "look (touched: look + 1)"};
            case 11: return new String[] {"mirrored", "look (broken: look + 1)"};
            case 107: return new String[] {"width", "height"};
            case 102: case 103: return new String[] {"width", "height", "action", "p3", "p4", "p5", "task"};
            case 104: return new String[] {"action"};
            case 105: return new String[] {"width", "height"};
            case 106: return new String[] {"width", "height", "flags"};
            case DocObject.SWITCH: return new String[] {"width", "height", "layer moving right", "layer moving left", "grounded only"};
            default: return new String[] {"mirrored", "variant", "draw layer"};
        }
    }

    /** The palette name of a placed object. */
    public static String name(DocObject o) {
        return label(o);
    }
}
