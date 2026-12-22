package unleashed.editor;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.advance.stage.GameVariant;

/**
 * The stage's background drawn once behind the whole editor view, the way the game scrolls it (F-ED5:
 * drawn into each 128 px piece it repeated in slabs). The host draws the layer's picture at
 * {@link #place} for its view and, where the layer doesn't reach, repeats it ({@link #wrapX} /
 * {@link #wrapY}: the 176x220 build repeats its background layer and scrolls it 1:1) or carries its
 * edge rows and columns on (the 240x320 build's layer is clamped, never repeated). Whole pixels,
 * nearest neighbour only. Use it with {@link ChunkRenderer#backdrop} on.
 */
public final class Backdrop {
    /** The layer's picture (opaque ARGB), width x height pixels. */
    public final int width, height;
    public final int[] px;
    /** Repeated across / down (1:1 with the stage); false: not repeated, its edges carried on. */
    public final boolean wrapX, wrapY;
    private final boolean clamped;
    private final int stageW, stageH;

    private Backdrop(int width, int height, int[] px, boolean wrapX, boolean wrapY, boolean clamped, int stageW, int stageH) {
        this.width = width;
        this.height = height;
        this.px = px;
        this.wrapX = wrapX;
        this.wrapY = wrapY;
        this.clamped = clamped;
        this.stageW = stageW;
        this.stageH = stageH;
    }

    /** A key that changes when the backdrop would (the background cells, the art switch, the stage's size). */
    public static long key(StageDoc doc) {
        long h = 1469598103934665603L;
        h = mix(h, doc.tileset);
        h = mix(h, doc.variant.ordinal());
        h = mix(h, doc.bgCols * 31 + doc.bgRows);
        h = mix(h, doc.widthTiles() * 7919 + doc.heightTiles());
        h = mix(h, unleashed.hdart.HdArt.active() ? 1 : 0);
        if (doc.bgTiles != null) for (int i = 0; i < doc.bgTiles.length; i++) h = mix(h, doc.bgTiles[i] * 8 + doc.bgFlips[i]);
        return h;
    }

    private static long mix(long h, int v) {
        return (h ^ v) * 1099511628211L;
    }

    /** The backdrop of {@code doc}, or null if it has none. */
    public static Backdrop of(StageDoc doc) {
        StageDoc.use(doc.variant);
        final int T = doc.tile;
        int W = Math.max(T, doc.widthTiles() * T), H = Math.max(T, doc.heightTiles() * T);
        if (doc.variant == GameVariant.CLASSIC) {
            // ART: MOBILE JAVA on a 176x220 stage: v1.2.5's painted picture, repeated across, its top at the
            // stage's top and its bottom row carried down
            Image hd = unleashed.hdart.MapObjects.backgroundImage(doc.sourceLevel());
            if (hd != null) {
                int w = hd.getWidth(), h = hd.getHeight();
                int[] p = new int[w * h];
                hd.getRGB(p, 0, w, 0, 0, w, h);
                for (int i = 0; i < p.length; i++) p[i] |= 0xFF000000;
                return new Backdrop(w, h, p, true, false, false, W, H);
            }
        }
        if (doc.bgCols <= 0 || doc.bgRows <= 0 || doc.bgTiles == null) return null;
        int w = doc.bgCols * T, h = doc.bgRows * T;
        Image img = Image.createImage(w, h);
        Graphics g = img.getGraphics();
        g.setColor(0x0E1A40);
        g.fillRect(0, 0, w, h);
        for (int ty = 0; ty < doc.bgRows; ty++) {
            for (int tx = 0; tx < doc.bgCols; tx++) {
                int b = tx + ty * doc.bgCols;
                if (doc.bgTiles[b] >= 0) Art.paintTileStyled(g, doc.tileset, 0, doc.bgTiles[b], doc.bgFlips[b], tx * T, ty * T);
            }
        }
        int[] p = new int[w * h];
        img.getRGB(p, 0, w, 0, 0, w, h);
        for (int i = 0; i < p.length; i++) p[i] |= 0xFF000000;
        boolean mobile = doc.variant == GameVariant.MOBILE;
        return new Backdrop(w, h, p, !mobile, !mobile, mobile, W, H);
    }

    /**
     * Where the layer's pixel (0, 0) sits (stage pixels) for a view whose top-left is (camX, camY) and
     * that shows viewW x viewH stage pixels: 1:1 with the stage (repeated), or, for the 240x320 build,
     * its clamped scroll with the view as the game's screen (never wrapped).
     */
    public int[] place(int camX, int camY, int viewW, int viewH) {
        if (!clamped) return new int[] {0, 0};
        int ox = ChunkRenderer.clampedOffset(camX, width, stageW, Math.min(viewW, width));
        int oy = ChunkRenderer.clampedOffset(camY, height, stageH, Math.min(viewH, height));
        return new int[] {camX - ox, camY - oy};
    }
}
