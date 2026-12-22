package unleashed.editor;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Draws a document in {@link #SIZE} px square pieces of ARGB pixels at 1:1, for the editors to
 * scale and show: the picture (background, stage tiles, object sprites), the collision overlay
 * (the cells' shapes) and the layer overlay (the built stage's two collision layers). A piece is
 * kept until what it shows changes (checked with a cheap hash of the cells and objects it covers),
 * so painting redraws only the pieces it touches.
 */
public final class ChunkRenderer {
    public static final int SIZE = 128;
    /** Colour of the space outside every section. */
    public static final int OUTSIDE = 0xFF1A1A22;
    private static final int SKY = 0xFF0E1A40;

    private final Image scratch = Image.createImage(SIZE, SIZE);
    private final int[] buf = new int[SIZE * SIZE];

    private static final class Entry {
        long hash;
        int[] px;
    }

    private int max;
    private final Map<Long, Entry> cache;

    /** Keeps up to {@code maxPieces} pieces (64 KB each). */
    public ChunkRenderer(int maxPieces) {
        this.max = Math.max(16, maxPieces);
        cache = new LinkedHashMap<Long, Entry>(max * 2, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, Entry> e) {
                return size() > max;
            }
        };
    }

    public static final int PICTURE = 0, COLLISION = 1, LAYERS = 2;

    /** Which parts the picture shows. */
    public boolean showBackground = true, showStage = true, showObjects = true;
    /**
     * The host draws the background itself, once behind the whole view as the game scrolls it
     * ({@link Backdrop}): the picture then leaves the background out and its sky see-through. Off: the
     * background is drawn into each piece (pieces repeat it per piece, F-ED5).
     */
    public boolean backdrop;

    /** True when this piece's picture leaves the background to the host's backdrop. */
    public boolean backdropShown(StageDoc doc) {
        return backdrop && showBackground && !StyleSwitch.other();
    }

    public void clear() {
        cache.clear();
    }

    /** The most pieces it may keep at once: never fewer than this view needs, or every frame would draw them all again. */
    public static final int MAX_PIECES = 400;

    /**
     * Keeps at least {@code pieces} pieces (at most {@link #MAX_PIECES}): the host asks for what one frame
     * shows, so a frame never pushes out the pieces it is about to draw (a zoomed-out view showing more
     * pieces than the cache held drew every piece afresh on every frame).
     */
    public void ensureCapacity(int pieces) {
        max = Math.max(max, Math.min(MAX_PIECES, pieces));
    }

    /** The most pieces kept now. */
    public int capacity() {
        return max;
    }

    /**
     * True if {@link #piece} would answer at once from what is kept (the piece is drawn and still current):
     * a host can leave a piece that needs drawing for its next frame (drawing progressively, never all at once).
     */
    public boolean ready(StageDoc doc, int view, int cx, int cy, Stage built) {
        StageDoc.use(doc.variant);
        long key = ((long) view << 56) ^ ((long) (cy & 0xFFFFFF) << 28) ^ (cx & 0xFFFFFFF);
        Entry e = cache.get(key);
        if (e == null) return false;
        long h = view == LAYERS ? (built == null ? 0 : System.identityHashCode(built)) : hash(doc, view, cx, cy);
        return e.hash == h;
    }

    /**
     * Piece (cx, cy) (stage pixels cx * SIZE, cy * SIZE) of one view: PICTURE (opaque; with {@link #backdrop} its sky see-through),
     * COLLISION or LAYERS (see-through; LAYERS needs the built stage, else null). The array is
     * the renderer's own: copy it if it must be kept.
     */
    public int[] piece(StageDoc doc, int view, int cx, int cy, Stage built) {
        StageDoc.use(doc.variant); // the stage's own build's files (both builds may be loaded)
        long key = ((long) view << 56) ^ ((long) (cy & 0xFFFFFF) << 28) ^ (cx & 0xFFFFFFF);
        long h = view == LAYERS ? (built == null ? 0 : System.identityHashCode(built)) : hash(doc, view, cx, cy);
        Entry e = cache.get(key);
        if (e != null && e.hash == h) return e.px;
        if (e == null) {
            e = new Entry();
            cache.put(key, e);
        }
        e.hash = h;
        e.px = view == PICTURE ? picture(doc, cx, cy) : view == COLLISION ? collision(doc, cx, cy) : layers(built, cx, cy);
        return e.px;
    }

    private long hash(StageDoc doc, int view, int cx, int cy) {
        long h = 1469598103934665603L ^ view;
        h = mix(h, doc.tileset);
        if (view == PICTURE) h = mix(h, (showBackground ? 1 : 0) | (showStage ? 2 : 0) | (showObjects ? 4 : 0)
                | (unleashed.hdart.HdArt.active() ? 8 : 0) | (StyleSwitch.other() ? 16 + StyleSwitch.style().ordinal() * 32 : 0)
                | (backdrop ? 128 : 0));
        final int T = doc.tile;
        h = mix(h, T);
        int t0x = Math.floorDiv(cx * SIZE, T), t0y = Math.floorDiv(cy * SIZE, T);
        int t1x = Math.floorDiv(cx * SIZE + SIZE - 1, T), t1y = Math.floorDiv(cy * SIZE + SIZE - 1, T);
        for (int ty = t0y; ty <= t1y; ty++) {
            for (int tx = t0x; tx <= t1x; tx++) {
                Section s = doc.sectionAt(tx, ty);
                if (s == null) {
                    h = mix(h, -7);
                    continue;
                }
                int i = (tx - s.ox) + (ty - s.oy) * s.cols;
                if (view == PICTURE) {
                    h = mix(h, s.tiles[i] * 8 + s.flips[i]);
                    if (showBackground && doc.bgCols > 0) {
                        int b = Math.floorMod(tx, doc.bgCols) + Math.floorMod(ty, doc.bgRows) * doc.bgCols;
                        h = mix(h, doc.bgTiles[b] * 8 + doc.bgFlips[b]);
                    }
                } else {
                    h = mix(h, s.coll[i]);
                    if (s.coll[i] == Shapes.TILE) h = mix(h, s.tiles[i] * 8 + s.flips[i]);
                }
            }
        }
        if (view == PICTURE && showObjects) {
            int l = cx * SIZE, t = cy * SIZE;
            for (Section s : doc.sections) {
                for (DocObject o : s.objects) {
                    int[] b = Art.bounds(o);
                    int x = s.px() + o.x, y = s.py() + o.y;
                    if (x + b[2] < l || x + b[0] >= l + SIZE || y + b[3] < t || y + b[1] >= t + SIZE) continue;
                    h = mix(h, x);
                    h = mix(h, y);
                    h = mix(h, o.kind);
                    h = mix(h, o.anim() * 2 + (o.flipped() ? 1 : 0));
                    h = mix(h, o.param(0, 0));
                    h = mix(h, o.param(3, 0) * 31 + o.param(4, 0) * 7 + o.param(5, 0));
                }
            }
        }
        return h;
    }

    private static long mix(long h, int v) {
        h ^= v;
        h *= 1099511628211L;
        return h;
    }

    private int[] picture(StageDoc doc, int cx, int cy) {
        Graphics g = scratch.getGraphics();
        final int T = doc.tile;
        int l = cx * SIZE, t = cy * SIZE;
        g.setColor(OUTSIDE & 0xFFFFFF);
        g.fillRect(0, 0, SIZE, SIZE);
        for (Section s : doc.sections) {
            int x0 = Math.max(l, s.px()), y0 = Math.max(t, s.py());
            int x1 = Math.min(l + SIZE, s.px() + s.widthPx()), y1 = Math.min(t + SIZE, s.py() + s.heightPx());
            if (x0 >= x1 || y0 >= y1) continue;
            g.setClip(x0 - l, y0 - t, x1 - x0, y1 - y0);
            g.setColor(SKY & 0xFFFFFF);
            g.fillRect(0, 0, SIZE, SIZE);
            // ART: MOBILE JAVA on a 176x220 stage: v1.2.5's painted background (the art switch); a 240x320
            // stage draws its own background layer below
            if (backdropShown(doc)) {
                // the host's backdrop shows through the sky (the stage tiles below)
            } else {
                javax.microedition.lcdui.Image hdBg = showBackground && doc.variant == unleashed.advance.stage.GameVariant.CLASSIC
                        && !StyleSwitch.other() ? unleashed.hdart.MapObjects.backgroundImage(doc.sourceLevel()) : null;
                if (showBackground && StyleSwitch.other() && StyleSwitch.paintBackground(g, doc, x0, y0, x1, y1, l, t)) {
                    // STYLE: the other build's background of the same zone, with its own scroll rule
                } else if (hdBg != null) {
                    // repeated across, its top at the stage's top and its bottom row carried down (in play it scrolls with the camera)
                    int bw = hdBg.getWidth(), bh = hdBg.getHeight();
                    for (int x = Math.floorDiv(x0, bw) * bw; x < x1; x += bw) {
                        g.drawImage(hdBg, x - l, -t, 0);
                        if (y1 > bh) {
                            for (int y = Math.max(bh, y0); y < y1; y++) g.drawRegion(hdBg, 0, bh - 1, bw, 1, 0, x - l, y - t, 0);
                        }
                    }
                } else if (showBackground && doc.bgCols > 0 && doc.variant == unleashed.advance.stage.GameVariant.MOBILE) {
                    paintClampedBackground(g, doc, x0, y0, x1, y1, l, t);
                } else if (showBackground && doc.bgCols > 0) {
                    for (int ty = Math.floorDiv(y0, T); ty <= Math.floorDiv(y1 - 1, T); ty++) {
                        for (int tx = Math.floorDiv(x0, T); tx <= Math.floorDiv(x1 - 1, T); tx++) {
                            int b = Math.floorMod(tx, doc.bgCols) + Math.floorMod(ty, doc.bgRows) * doc.bgCols;
                            if (doc.bgTiles[b] >= 0) Art.paintTileStyled(g, doc.tileset, 0, doc.bgTiles[b], doc.bgFlips[b], tx * T - l, ty * T - t);
                        }
                    }
                }
            }
            if (showStage) {
                for (int ty = Math.floorDiv(y0, T); ty <= Math.floorDiv(y1 - 1, T); ty++) {
                    for (int tx = Math.floorDiv(x0, T); tx <= Math.floorDiv(x1 - 1, T); tx++) {
                        int tile = s.tile(tx - s.ox, ty - s.oy);
                        if (tile >= 0) Art.paintTileStyled(g, doc.tileset, 1, tile, s.flip(tx - s.ox, ty - s.oy), tx * T - l, ty * T - t);
                    }
                }
            }
        }
        g.setClip(0, 0, SIZE, SIZE);
        if (showObjects) {
            // decorations first, as the runner draws them
            for (int pass = 0; pass < 2; pass++) {
                for (Section s : doc.sections) {
                    for (DocObject o : s.objects) {
                        if ((o.type() == Kind.DECORATION) != (pass == 0)) continue;
                        int[] b = Art.bounds(o);
                        int x = s.px() + o.x, y = s.py() + o.y;
                        if (x + b[2] < l || x + b[0] >= l + SIZE || y + b[3] < t || y + b[1] >= t + SIZE) continue;
                        Art.paintObjectStyled(g, o, x - l, y - t);
                    }
                }
            }
        }
        scratch.getRGB(buf, 0, SIZE, 0, 0, SIZE, SIZE);
        int[] out = new int[SIZE * SIZE];
        boolean clearSky = backdropShown(doc);
        for (int i = 0; i < out.length; i++) {
            int c = buf[i] | 0xFF000000;
            out[i] = clearSky && c == SKY ? 0 : c;
        }
        return out;
    }

    /** The 240x320 build's view (its background scroll rule works on it). */
    public static final int MOBILE_VIEW_W = 240, MOBILE_VIEW_H = 320;

    /**
     * Where the 240x320 build's background layer starts for a camera at {@code cam}: min(cam * layer / level,
     * layer - view), never below 0; it stops there and never wraps (docs/UNLEASHED-STAGES.md, the 240x320
     * build's own rule).
     */
    public static int clampedOffset(int cam, int layerPx, int levelPx, int viewPx) {
        if (levelPx <= 0) return 0;
        long o = (long) Math.max(0, cam) * layerPx / levelPx;
        return (int) Math.max(0, Math.min(o, layerPx - viewPx));
    }

    /**
     * The background of a 240x320 stage as the game shows it, one 240 x 320 screen at a time (the camera at
     * each screen's top-left): unscaled pixels, the layer clamped, never repeated.
     */
    private static void paintClampedBackground(Graphics g, StageDoc doc, int x0, int y0, int x1, int y1, int l, int t) {
        final int T = doc.tile, lw = doc.bgCols * T, lh = doc.bgRows * T;
        int W = doc.widthTiles() * T, H = doc.heightTiles() * T;
        for (int wy = Math.floorDiv(y0, MOBILE_VIEW_H) * MOBILE_VIEW_H; wy < y1; wy += MOBILE_VIEW_H) {
            int oy = clampedOffset(wy, lh, H, MOBILE_VIEW_H);
            for (int wx = Math.floorDiv(x0, MOBILE_VIEW_W) * MOBILE_VIEW_W; wx < x1; wx += MOBILE_VIEW_W) {
                int ox = clampedOffset(wx, lw, W, MOBILE_VIEW_W);
                int cx0 = Math.max(x0, wx), cy0 = Math.max(y0, wy), cx1 = Math.min(x1, wx + MOBILE_VIEW_W), cy1 = Math.min(y1, wy + MOBILE_VIEW_H);
                if (cx0 >= cx1 || cy0 >= cy1) continue;
                int[] keep = {g.getClipX(), g.getClipY(), g.getClipWidth(), g.getClipHeight()};
                g.clipRect(cx0 - l, cy0 - t, cx1 - cx0, cy1 - cy0);
                // stage px (sx, sy) shows layer px (ox + sx - wx, oy + sy - wy)
                int dx = wx - ox, dy = wy - oy;
                for (int ty = Math.max(0, Math.floorDiv(cy0 - dy, T)); ty <= Math.min(doc.bgRows - 1, Math.floorDiv(cy1 - 1 - dy, T)); ty++) {
                    for (int tx = Math.max(0, Math.floorDiv(cx0 - dx, T)); tx <= Math.min(doc.bgCols - 1, Math.floorDiv(cx1 - 1 - dx, T)); tx++) {
                        int b = tx + ty * doc.bgCols;
                        if (doc.bgTiles[b] >= 0) Art.paintTile(g, doc.tileset, 0, doc.bgTiles[b], doc.bgFlips[b], tx * T + dx - l, ty * T + dy - t);
                    }
                }
                g.setClip(keep[0], keep[1], keep[2], keep[3]);
            }
        }
    }

    /** Overlay colours: solid, one-way, deadly, layer 0 only, layer 1 only. */
    public static final int C_SOLID = 0x90E03030, C_TOP = 0xA0F8E030, C_DEADLY = 0xB0F030F0, C_L0 = 0xA0FF8C00, C_L1 = 0xA028FF28;

    private int[] collision(StageDoc doc, int cx, int cy) {
        int[] out = new int[SIZE * SIZE];
        int l = cx * SIZE, t = cy * SIZE;
        TileShapes learned = null;
        final int T = doc.tile;
        for (int ty = Math.floorDiv(t, T); ty <= Math.floorDiv(t + SIZE - 1, T); ty++) {
            for (int tx = Math.floorDiv(l, T); tx <= Math.floorDiv(l + SIZE - 1, T); tx++) {
                Section s = doc.sectionAt(tx, ty);
                if (s == null) continue;
                int i = (tx - s.ox) + (ty - s.oy) * s.cols;
                int sh = s.coll[i];
                if (sh == Shapes.EMPTY) continue;
                int ox = tx * T - l, oy = ty * T - t;
                if (sh == Shapes.SOLID || sh == Shapes.DEADLY) {
                    int c = sh == Shapes.DEADLY ? C_DEADLY : C_SOLID;
                    for (int py = 0; py < T; py++) {
                        if (oy + py < 0 || oy + py >= SIZE) continue;
                        for (int px = 0; px < T; px++) {
                            if (ox + px < 0 || ox + px >= SIZE) continue;
                            out[(ox + px) + (oy + py) * SIZE] = px == 0 || py == 0 ? (c & 0xFF000000) | ((c >> 1) & 0x7F7F7F) : c;
                        }
                    }
                    continue;
                }
                if (!Shapes.painted(sh)) continue;
                if (sh == Shapes.TILE && learned == null) learned = TileShapes.of(doc);
                // the ground band under each piece of painted ground (as the loader makes it), inside the cell
                for (int[] p : Ground.cellPieces(s, tx - s.ox, ty - s.oy, learned)) {
                    double dx = p[2] - p[0], dy = p[3] - p[1], len = Math.hypot(dx, dy);
                    if (len < 0.5) continue;
                    double ux = dx / len, uy = dy / len, nx = -uy, ny = ux;
                    int c = Math.abs(dy) > Math.abs(dx) || (p[4] & 0x8000) != 0 ? C_SOLID : C_TOP;
                    int lx = (tx - s.ox) * T, ly = (ty - s.oy) * T;
                    for (int py = 0; py < T; py++) {
                        if (oy + py < 0 || oy + py >= SIZE) continue;
                        for (int px = 0; px < T; px++) {
                            if (ox + px < 0 || ox + px >= SIZE) continue;
                            double qx = lx + px - p[0], qy = ly + py - p[1];
                            double along = qx * ux + qy * uy, dist = qx * nx + qy * ny;
                            if (along >= 0 && along <= len && dist > 0.5 && dist <= 16.5) {
                                out[(ox + px) + (oy + py) * SIZE] = dist <= 2 ? 0xF0FFFFFF : c;
                            }
                        }
                    }
                }
            }
        }
        return out;
    }

    static int colour(int a, int b) {
        if (a == CollisionMap.EMPTY && b == CollisionMap.EMPTY) return 0;
        if (a == b) return a == CollisionMap.SOLID ? C_SOLID : C_TOP;
        if (b == CollisionMap.EMPTY) return C_L0;
        if (a == CollisionMap.EMPTY) return C_L1;
        return C_SOLID;
    }

    private int[] layers(Stage built, int cx, int cy) {
        if (built == null) return null;
        int[] out = new int[SIZE * SIZE];
        CollisionMap m = built.collision();
        int l = cx * SIZE, t = cy * SIZE;
        for (int y = 0; y < SIZE; y++) {
            int wy = t + y;
            if (wy < 0 || wy >= m.height()) continue;
            for (int x = 0; x < SIZE; x++) {
                int wx = l + x;
                if (wx < 0 || wx >= m.width()) continue;
                out[x + y * SIZE] = colour(m.solid(wx, wy, 0), m.solid(wx, wy, 1));
            }
        }
        return out;
    }
}
