package unleashed.editor;

import java.util.HashMap;
import java.util.Map;
import javax.microedition.lcdui.Graphics;
import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.Pack;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * The original pictures the editors draw with, decoded at run time from the player's game files
 * (nothing is stored): the tilesets (pack "/8" + tileset: entry 0 background, 1 stage) and the
 * object sprites (pack "/7", entry = the object's original kind; Sonic is entry 0).
 */
public final class Art {
    private static final Map<Integer, OriginalSprite> SPRITES = new HashMap<Integer, OriginalSprite>();
    private static final Map<Integer, OriginalSprite> TILESETS = new HashMap<Integer, OriginalSprite>();
    private static Pack objects;

    private Art() {}

    /** Sprite pack "/7" entry {@code kind} (palette 0), or null. */
    public static synchronized OriginalSprite sprite(int kind) {
        if (SPRITES.containsKey(kind)) return SPRITES.get(kind);
        OriginalSprite s = null;
        try {
            if (objects == null) objects = Pack.open("/7");
            if (kind >= 0 && kind < objects.size()) {
                byte[] data = objects.entry(kind);
                if (data.length > 0) {
                    s = OriginalSprite.load(data, 1);
                    s.setPalette(0);
                }
            }
        } catch (Exception e) {
            s = null;
        }
        SPRITES.put(kind, s);
        return s;
    }

    /** The tileset sprite of layer 0 (background) or 1 (stage) for a day tileset. */
    public static synchronized OriginalSprite tileset(int tileset, int layer) {
        int key = tileset * 2 + layer;
        if (TILESETS.containsKey(key)) return TILESETS.get(key);
        OriginalSprite s = null;
        try {
            s = OriginalSprite.load(Pack.open("/" + (8 + tileset)).entry(layer), 1);
            s.setPalette(0);
        } catch (Exception e) {
            s = null;
        }
        TILESETS.put(key, s);
        return s;
    }

    /** Draws one tile at (x, y) (its 16 x 16 cell's top-left), as the stages draw it. */
    public static void paintTile(Graphics g, int tileset, int layer, int tile, int flip, int x, int y) {
        OriginalSprite ts = tileset(tileset, layer);
        if (ts != null && tile >= 0 && tile < 255) {
            try {
                ts.paintTile(g, tile, x, y, flip);
            } catch (RuntimeException e) {
                // an id the tileset doesn't have: nothing
            }
        }
    }

    /** {sprite, anim} an object is drawn with, or null if it has no picture (regions, switches). */
    public static int[] look(DocObject o) {
        int sprite = o.kind == Kind.PLAYER_START ? 0 : o.sprite;
        if (sprite < 0 || sprite >= 42) return null;
        int anim = o.anim;
        if (o.kind == Kind.PLAYER_START || o.kind == Kind.ENEMY) anim = 0;
        if (o.kind == Kind.ITEM_BOX) anim = rewardAnim(o.param(0, 0));
        if (o.kind == Kind.OTHER && o.param(0, -1) == StageObject.BEHAVIOR_RING_REWARD) anim = 3;
        if (o.kind == Kind.OTHER && o.param(0, -1) == StageObject.BEHAVIOR_SWING) anim = 0;
        OriginalSprite s = sprite(sprite);
        if (s == null || s.animCount() == 0) return null;
        if (anim < 0 || anim >= s.animCount()) anim = 0;
        if (s.aframeCount(anim) == 0) return null;
        return new int[] {sprite, anim};
    }

    /** The monitor animation of an item box by reward (as the runner's). */
    static int rewardAnim(int reward) {
        switch (reward) {
            case StageObject.REWARD_BOOST: return 3;
            case StageObject.REWARD_SHIELD: return 6;
            case StageObject.REWARD_INVINCIBLE: return 10;
            case StageObject.REWARD_EXTRA_LIFE: return 13;
            default: return 0;
        }
    }

    /** Draws an object's first frame with its base at (x, y). Returns false if it has no picture. */
    public static boolean paintObject(Graphics g, DocObject o, int x, int y) {
        int[] l = look(o);
        if (l == null) return false;
        try {
            boolean mirror = o.kind == Kind.PLAYER_START ? o.param(0, 0) != 0 : o.flip;
            sprite(l[0]).paintAFrame(g, l[1], 0, x, y, mirror ? 1 : 0);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * The box an object covers relative to its base: {minX, minY, maxX, maxY}. Its picture's
     * bounds, a region's rectangle, or a 16 x 16 box.
     */
    public static int[] bounds(DocObject o) {
        int[] r = o.region();
        if (r != null) return new int[] {r[0] - o.x, r[1] - o.y, r[2] - o.x, r[3] - o.y};
        int[] l = look(o);
        if (l != null) {
            int[] b = new int[4];
            try {
                sprite(l[0]).aframeBounds(l[1], 0, o.flip ? 1 : 0, b);
                if (b[0] <= b[2] && b[0] != Integer.MAX_VALUE && b[2] - b[0] < 400 && b[3] - b[1] < 400) return b;
            } catch (RuntimeException e) {
                // fall through
            }
        }
        return new int[] {-8, -16, 8, 0};
    }
}
