package unleashed.editor;

import java.util.HashMap;
import java.util.Map;
import javax.microedition.lcdui.Image;
import unleashed.advance.stage.StageObject.Kind;

/**
 * A small picture of the whole stage, one pixel per tile (16 or 20 px): each tile's average colour (from
 * the player's tileset), solid ground without a tile in grey, deadly ground in magenta, the space
 * outside the sections dark; and the start, goal, checkpoints, enemies and springs as dots. For the
 * editors' minimap (on the Duo it can go on the second screen).
 */
public final class Minimap {
    public final int width, height;
    /** ARGB, row-major. */
    public final int[] px;

    private static final Map<Integer, Integer> AVERAGE = new HashMap<Integer, Integer>();

    private Minimap(int w, int h) {
        width = w;
        height = h;
        px = new int[w * h];
    }

    /** The average colour of a stage tile (cached), or 0 for an empty one. */
    static synchronized int average(int tileset, int tile, int flip) {
        if (tile < 0) return 0;
        unleashed.advance.stage.GameVariant build = unleashed.advance.stage.GameVariant.current();
        int key = build.ordinal() << 24 | tileset << 16 | tile;
        Integer c = AVERAGE.get(key);
        if (c != null) return c;
        final int T = build.tile;
        Image img = Image.createImage(T, T);
        javax.microedition.lcdui.Graphics g = img.getGraphics();
        g.setColor(0xFF00FF);
        g.fillRect(0, 0, T, T);
        Art.paintTile(g, tileset, 1, tile, 0, 0, 0);
        int[] p = new int[T * T];
        img.getRGB(p, 0, T, 0, 0, T, T);
        long r = 0, gg = 0, b = 0;
        int n = 0;
        for (int v : p) {
            if ((v & 0xFFFFFF) == 0xFF00FF) continue;
            r += (v >> 16) & 0xFF;
            gg += (v >> 8) & 0xFF;
            b += v & 0xFF;
            n++;
        }
        int col = n < T * T * 3 / 32 ? 0 : 0xFF000000 | (int) (r / n) << 16 | (int) (gg / n) << 8 | (int) (b / n);
        AVERAGE.put(key, col);
        return col;
    }

    public static final int SKY = 0xFF14244E, OUTSIDE = 0xFF0A0A12, GROUND = 0xFF9098A8, DEADLY = 0xFFE030E0;

    /** The minimap of a document. */
    public static Minimap of(StageDoc doc) {
        StageDoc.use(doc.variant); // the stage's own build's files (both builds may be loaded)
        int w = Math.max(1, doc.widthTiles()), h = Math.max(1, doc.heightTiles());
        Minimap m = new Minimap(w, h);
        java.util.Arrays.fill(m.px, OUTSIDE);
        for (Section s : doc.sections) {
            for (int y = 0; y < s.rows; y++) {
                for (int x = 0; x < s.cols; x++) {
                    int i = x + y * s.cols;
                    int c = average(doc.tileset, s.tiles[i], s.flips[i]);
                    if (c == 0) c = s.coll[i] == Shapes.DEADLY ? DEADLY : s.coll[i] != Shapes.EMPTY ? GROUND : SKY;
                    else if (s.coll[i] == Shapes.EMPTY) c = blend(c, SKY);
                    int sx = s.ox + x, sy = s.oy + y;
                    if (sx < w && sy < h) m.px[sx + sy * w] = c;
                }
            }
        }
        return m;
    }

    static int blend(int a, int b) {
        return 0xFF000000 | (((a >> 16 & 0xFF) + (b >> 16 & 0xFF)) / 2) << 16 | (((a >> 8 & 0xFF) + (b >> 8 & 0xFF)) / 2) << 8 | ((a & 0xFF) + (b & 0xFF)) / 2;
    }

    /** The colour of an object's dot, or 0 for none. */
    public static int dot(DocObject o) {
        Kind k = o.type();
        switch (k) {
            case PLAYER_START: return 0xFF30FF60;
            case GOAL: return 0xFFFFE020;
            case CHECKPOINT: return 0xFF40C0FF;
            case ENEMY: return 0xFFFF3030;
            case SPRING: case BOOST_RING: case DASH_PANEL: return 0xFFFF9020;
            default: return 0;
        }
    }
}
