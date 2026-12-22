package unleashed.editor;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.advance.stage.GameVariant;

/**
 * The stage's background drawn once behind the whole editor view, the way the game scrolls it (F-ED5:
 * drawn into each 128 px piece it repeated in slabs). The host draws the layer's picture at
 * {@link #place} for its view, repeats it where {@link #wrapX} / {@link #wrapY} say and, where a layer
 * that isn't repeated doesn't reach, fills the rest with the colour its edge mostly has
 * ({@link #fillAbove} ...). Whole pixels, nearest neighbour only. Use it with {@link ChunkRenderer#backdrop} on.
 *
 * <p>The rules are the game's own (the Java port, which test-play runs), with the part of the editor's view
 * over the stage as the game's picture (the editor's view is wider than a phone's screen, so it follows
 * the game's widescreen rules):
 * <ul>
 * <li>{@link #TILED}: the 176x220 build's background layer, scrolled 1:1 with the stage and repeated both
 * ways (Entity.setLayerScroll).</li>
 * <li>{@link #PAINTED}: the art switch's painted picture on a 176x220 stage (MOBILE JAVA): across at the
 * share of the stage its width is, from the view's left, repeating; down proportional over the stage's
 * height (MapObjects.drawBackground).</li>
 * <li>{@link #MOBILE}: the 240x320 build's layer (its stages, Mazuri and Chun-Nan 3 too, and the MOBILE
 * style): across at its rate (layer / stage) from that build's camera centred on the view, and in a view
 * wider than that build's 240 px screen repeating on past the layer's end, as the game draws it in
 * widescreen since the fix-bg change (Entity.drawHdLayer); down clamped to the layer, never repeated.
 * Before, the editor kept the layer clamped to its end, and the MOBILE style drew it one 240 x 320
 * screen at a time: every screen began the picture again (the background looked duplicated).</li>
 * </ul>
 * In the other style ({@link StyleSwitch}) the backdrop is the other build's background of the same zone
 * with that build's rule; where it has none (Mazuri in CLASSIC) the stage's own.
 *
 * <p>BACKGROUND SCROLL: PARALLAX (unleashed.port.GameOptions.backgroundParallax, as the game): the 240x320 art's
 * backgrounds (PAINTED and MOBILE) also move down at the rate they move across, from where ORIGINAL has them
 * with the camera at the stage's start (its PLAYER START), and past the picture its top and bottom rows go on
 * ({@link #repeatRows}: the hosts draw those rows stretched, nearest only). The game anchors on the camera the
 * stage starts with, so a test-play started elsewhere than the start places it from there.
 */
public final class Backdrop {
    /** How the layer scrolls: see the class comment. */
    public static final int TILED = 0, PAINTED = 1, MOBILE = 2;

    /** The layer's picture (opaque ARGB), width x height pixels. */
    public final int width, height;
    public final int[] px;
    /** Repeated across / down; false: not repeated, the edge colours past it. */
    public final boolean wrapX, wrapY;
    /** Where the layer doesn't reach (not repeated): the colour its first / last column, first / last row mostly has. */
    public final int fillLeft, fillRight, fillAbove, fillBelow;
    /** {@link #TILED}, {@link #PAINTED} or {@link #MOBILE}. */
    public final int rule;
    /** BACKGROUND SCROLL: PARALLAX: placed down by the parallax rule; above and below the picture its top and bottom rows go on. */
    public final boolean repeatRows;
    private final int stageW, stageH;
    /** PARALLAX's anchor: the camera's top (stage px) with the player at the stage's start. */
    private int anchor;

    private Backdrop(int width, int height, int[] px, int rule, int stageW, int stageH) {
        this.width = width;
        this.height = height;
        this.px = px;
        this.rule = rule;
        this.repeatRows = rule != TILED && unleashed.port.GameOptions.backgroundParallax;
        this.wrapX = true;
        this.wrapY = rule == TILED;
        this.stageW = stageW;
        this.stageH = stageH;
        fillLeft = common(px, width, 0, 0, 0, 1, height);
        fillRight = common(px, width, width - 1, 0, 0, 1, height);
        fillAbove = common(px, width, 0, 0, 1, 0, width);
        fillBelow = common(px, width, 0, height - 1, 1, 0, width);
    }

    /** The colour most of n pixels from (x, y) in steps (dx, dy) have. */
    private static int common(int[] px, int w, int x, int y, int dx, int dy, int n) {
        java.util.HashMap<Integer, Integer> count = new java.util.HashMap<Integer, Integer>();
        int best = 0xFF0E1A40, most = 0;
        for (int i = 0; i < n; i++) {
            int c = px[(x + dx * i) + (y + dy * i) * w];
            Integer k = count.get(c);
            int v = k == null ? 1 : k + 1;
            count.put(c, v);
            if (v > most) {
                most = v;
                best = c;
            }
        }
        return best;
    }

    /** A key that changes when the backdrop would (the background cells, the art switch, the style, the stage's size). */
    public static long key(StageDoc doc) {
        long h = 1469598103934665603L;
        h = mix(h, doc.tileset);
        h = mix(h, doc.variant.ordinal());
        h = mix(h, doc.bgCols * 31 + doc.bgRows);
        h = mix(h, doc.widthTiles() * 7919 + doc.heightTiles());
        h = mix(h, unleashed.hdart.HdArt.active() ? 1 : 0);
        h = mix(h, StyleSwitch.other() ? 2 + StyleSwitch.style().ordinal() : 0);
        h = mix(h, unleashed.port.GameOptions.backgroundParallax ? 1 : 0);
        for (Object[] st : doc.starts()) h = mix(h, ((Section) st[0]).py() + ((DocObject) st[1]).y);
        if (doc.bgTiles != null) for (int i = 0; i < doc.bgTiles.length; i++) h = mix(h, doc.bgTiles[i] * 8 + doc.bgFlips[i]);
        return h;
    }

    private static long mix(long h, int v) {
        return (h ^ v) * 1099511628211L;
    }

    /** The backdrop of {@code doc} in the editor's style, or null if it has none. */
    public static Backdrop of(StageDoc doc) {
        Backdrop b = build(doc);
        if (b != null && b.repeatRows) {
            // the camera with the player at the stage's start: that build's (its 320 px screen centred on him) or
            // the 176x220 game's (him two thirds down its 220 px screen)
            int y = b.stageH / 2;
            java.util.List<Object[]> starts = doc.starts();
            if (!starts.isEmpty()) y = ((Section) starts.get(0)[0]).py() + ((DocObject) starts.get(0)[1]).y;
            int view = b.rule == MOBILE ? ChunkRenderer.MOBILE_VIEW_H : 220;
            int cam = b.rule == MOBILE ? y - view / 2 : y - view * 2 / 3;
            b.anchor = Math.max(0, Math.min(cam, b.stageH - view));
        }
        return b;
    }

    private static Backdrop build(StageDoc doc) {
        StageDoc.use(doc.variant);
        final int T = doc.tile;
        int W = Math.max(T, doc.widthTiles() * T), H = Math.max(T, doc.heightTiles() * T);
        if (StyleSwitch.other()) {
            // STYLE: the other build's background of the same zone at its own tile size, with its rule
            GameVariant to = StyleSwitch.style();
            int[][] pic = StyleSwitch.backgroundPicture(doc.variant, doc.tileset, to);
            if (pic != null) return new Backdrop(pic[0][0], pic[0][1], pic[1], to == GameVariant.MOBILE ? MOBILE : TILED, W, H);
            // none there (Mazuri in CLASSIC): the stage's own below
        }
        if (doc.variant == GameVariant.CLASSIC && !StyleSwitch.other()) {
            // ART: MOBILE JAVA on a 176x220 stage: v1.2.5's painted picture, placed as the game places it
            Image hd = unleashed.hdart.MapObjects.backgroundImage(doc.sourceLevel());
            if (hd != null) {
                int w = hd.getWidth(), h = hd.getHeight();
                int[] p = new int[w * h];
                hd.getRGB(p, 0, w, 0, 0, w, h);
                for (int i = 0; i < p.length; i++) p[i] |= 0xFF000000;
                return new Backdrop(w, h, p, PAINTED, W, H);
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
        return new Backdrop(w, h, p, doc.variant == GameVariant.MOBILE ? MOBILE : TILED, W, H);
    }

    /**
     * Where the layer's pixel (0, 0) sits (stage pixels) for a view whose top-left is (camX, camY) and
     * that shows viewW x viewH stage pixels. The part of the view over the stage is the game's picture (a
     * view past the stage's edges would put the picture off the stage).
     */
    public int[] place(int camX, int camY, int viewW, int viewH) {
        if (rule == TILED) return new int[] {0, 0};
        int x0 = Math.max(0, camX), y0 = Math.max(0, camY);
        int w = Math.max(1, Math.min(camX + viewW, stageW) - x0), h = Math.max(1, Math.min(camY + viewH, stageH) - y0);
        if (rule == PAINTED) {
            // MapObjects.drawBackground: across camX * picture / stage, repeating; down proportional over
            // the stage's height so the picture covers the view (or its bottom at the view's bottom)
            long sx = (long) x0 * width / Math.max(1, stageW);
            long sy = cover(y0, h);
            // PARALLAX: down at the rate across from where it is at the stage's start
            if (repeatRows) sy = cover(anchor, h) + Math.floorDiv((long) (y0 - anchor) * width, Math.max(1, stageW));
            return new int[] {(int) (x0 - sx), (int) (y0 - sy)};
        }
        int oy = ChunkRenderer.clampedOffset(y0, height, stageH, Math.min(h, height));
        if (repeatRows) {
            // PARALLAX (Entity.stages125BackgroundAt): the jar's rule at the start's camera, then down at the rate across
            oy = ChunkRenderer.clampedOffset(anchor, height, stageH, ChunkRenderer.MOBILE_VIEW_H)
                    + (int) Math.floorDiv((long) (y0 - anchor) * width, Math.max(1, stageW));
        }
        return new int[] {mobileOriginX(x0, w, width, stageW), y0 - oy};
    }

    private long cover(int camY, int h) {
        return stageH > h && height > h ? (long) Math.max(0, Math.min(camY, stageH - h)) * (height - h) / (stageH - h) : height - h;
    }

    /**
     * The 240x320 build's layer across (Entity.drawHdLayer, docs/STAGES125.md): the stage x where layer pixel
     * 0 sits for a picture [x0, x0 + w) of a stage {@code stageW} wide. That build's camera is centred on the
     * picture; the layer is at camera x layer / stage, never below 0. In its own 240 px screen (or a
     * narrower one) the layer stops at its end; in a wider picture it goes on past its end (repeating), as the
     * game draws widescreen: placed from that build's camera, the layer stopped at its end and the
     * rest of a wider picture showed the start of it again.
     */
    public static int mobileOriginX(int x0, int w, int layerW, int stageW) {
        int cam = x0 + w / 2 - ChunkRenderer.MOBILE_VIEW_W / 2;
        long s = Math.max(0, Math.floorDiv((long) cam * layerW, Math.max(1, stageW)));
        if (w <= ChunkRenderer.MOBILE_VIEW_W) s = Math.max(0, Math.min(s, layerW - ChunkRenderer.MOBILE_VIEW_W));
        return (int) (cam - s);
    }

    /**
     * Layer pixel (x, y) of what stage pixel (sx, sy) shows with the layer's (0, 0) at {@code at}, or -1 where
     * a layer that isn't repeated doesn't reach (the hosts fill those with the edge colours). For the
     * pieces' own background and tests.
     */
    public int sourceAt(int[] at, int sx, int sy) {
        int x = sx - at[0], y = sy - at[1];
        if (wrapX) x = Math.floorMod(x, width);
        if (wrapY) y = Math.floorMod(y, height);
        if (repeatRows) y = Math.max(0, Math.min(height - 1, y)); // its top and bottom rows go on
        if (x < 0 || x >= width || y < 0 || y >= height) return -1;
        return x + y * width;
    }

    /** The colour stage pixel (sx, sy) shows with the layer's (0, 0) at {@code at}: the layer's, or its edge colour past it. */
    public int colourAt(int[] at, int sx, int sy) {
        int i = sourceAt(at, sx, sy);
        if (i >= 0) return px[i];
        int y = sy - at[1];
        if (!wrapY && y < 0) return fillAbove;
        if (!wrapY && y >= height) return fillBelow;
        return sx - at[0] < 0 ? fillLeft : fillRight;
    }
}
