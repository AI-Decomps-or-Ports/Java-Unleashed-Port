package unleashed.editor;

import java.util.HashMap;
import java.util.Map;
import javax.microedition.lcdui.Graphics;
import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.Pack;

/**
 * The original pictures the editors draw with, decoded at run time from the player's game files
 * (nothing is stored): the tilesets (pack "/8" + tileset: entry 0 background, 1 stage) and the
 * object sprites (pack "/7", entry = the object's original kind; Sonic is entry 0).
 */
public final class Art {
    private static final Map<Integer, OriginalSprite> SPRITES = new HashMap<Integer, OriginalSprite>();
    private static final Map<Integer, OriginalSprite> TILESETS = new HashMap<Integer, OriginalSprite>();
    private static Pack objects;
    private static unleashed.advance.stage.GameVariant variant;

    private Art() {}

    /** Sprite pack "/7" entry {@code kind} (palette 0), or null. */
    public static synchronized OriginalSprite sprite(int kind) {
        if (variant != unleashed.advance.stage.GameVariant.current()) {
            // another build's files were installed (tests): its own sprites
            SPRITES.clear();
            objects = null;
            variant = unleashed.advance.stage.GameVariant.current();
        }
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
        int key = unleashed.advance.stage.GameVariant.current().ordinal() * 64 + tileset * 2 + layer;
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

    /** Draws one tile at (x, y) (its cell's top-left: 16 or 20 px), as the stages draw it. */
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

    /**
     * {@link #paintTile} in the editor's chosen style ({@link StyleSwitch}): the other build's counterpart
     * tile scaled to the cell (nearest only), or the tile greyed when there is none. For the editors' views
     * and palettes; files and checks use {@link #paintTile}.
     */
    public static void paintTileStyled(Graphics g, int tileset, int layer, int tile, int flip, int x, int y) {
        if (!StyleSwitch.paintTile(g, tileset, layer, tile, flip, x, y, unleashed.advance.stage.GameVariant.current().tile)) {
            paintTile(g, tileset, layer, tile, flip, x, y);
        }
    }

    /** {@link #paintObject} in the editor's chosen style (the other build's sprite, or this one greyed with a badge). */
    public static boolean paintObjectStyled(Graphics g, DocObject o, int x, int y) {
        return StyleSwitch.paintObject(g, o, x, y) || paintObject(g, o, x, y);
    }

    /** {sprite, anim} an object is drawn with, or null if it has no picture (regions, switches). */
    public static int[] look(DocObject o) {
        int sprite = o.sprite();
        if (sprite < 0 || sprite >= 42) return null;
        OriginalSprite s = sprite(sprite);
        if (s == null || s.animCount() == 0) return null;
        int anim = o.anim();
        if (anim < 0 || anim >= s.animCount()) anim = 0;
        if (s.aframeCount(anim) == 0) return null;
        return new int[] {sprite, anim};
    }

    /** Draws an object's first frame with its base at (x, y) (and its copies, for a row of rings). Returns false if it has no picture. */
    public static boolean paintObject(Graphics g, DocObject o, int x, int y) {
        int[] l = look(o);
        if (l == null) return false;
        try {
            for (int c = 0; c <= o.copies(); c++) {
                sprite(l[0]).paintAFrame(g, l[1], 0, x + c * o.param(4, 0), y + c * o.param(5, 0), o.flipped() ? 1 : 0);
            }
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * The box an object covers relative to its base: {minX, minY, maxX, maxY}. Its picture's
     * bounds (with its copies), a region's rectangle, or a 16 x 16 box.
     */
    public static int[] bounds(DocObject o) {
        int[] r = o.region();
        if (r != null) return new int[] {r[0] - o.x, r[1] - o.y, r[2] - o.x, r[3] - o.y};
        int[] l = look(o);
        int[] b = {-8, -16, 8, 0};
        if (l != null) {
            int[] f = new int[4];
            try {
                sprite(l[0]).aframeBounds(l[1], 0, o.flipped() ? 1 : 0, f);
                if (f[0] <= f[2] && f[0] != Integer.MAX_VALUE && f[2] - f[0] < 400 && f[3] - f[1] < 400) b = f;
            } catch (RuntimeException e) {
                // the small box then
            }
        }
        int n = o.copies();
        if (n > 0) {
            int ex = n * o.param(4, 0), ey = n * o.param(5, 0);
            b = new int[] {Math.min(b[0], b[0] + ex), Math.min(b[1], b[1] + ey), Math.max(b[2], b[2] + ex), Math.max(b[3], b[3] + ey)};
        }
        return b;
    }

    /**
     * The box an object's picture covers as the editor draws it, in the chosen style ({@link StyleSwitch}):
     * the other build's sprite where it is drawn with one, else {@link #bounds}. For drawing only (which
     * pieces show it, thumbnails, ghosts, the selection box); files, checks and tidying use {@link #bounds},
     * which never depends on the style.
     */
    public static int[] drawnBounds(DocObject o) {
        if (o.region() != null) return bounds(o);
        int[] b = StyleSwitch.objectBounds(o);
        return b != null ? b : bounds(o);
    }
}
