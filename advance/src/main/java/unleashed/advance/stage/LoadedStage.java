package unleashed.advance.stage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.util.Collections;
import java.util.List;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/** The Stage StageLoader builds. Tiles are decoded lazily, the first time a layer is drawn. */
final class LoadedStage implements Stage {
    /** Game: TEXT_FIRST_ZONE_NAME and the act names (TEXT_ZONE + 1 ...). */
    private static final int TEXT_FIRST_ZONE_NAME = 166;
    private static final int TEXT_ACT_1 = 162;

    private final LevelData data;
    private final PixelCollisionMap collision;
    private final List<StageObject> objects;
    private final List<StagePath> scripted;
    private final List<StagePath> ground;
    private OriginalSprite[] tilesets;
    private String name;

    LoadedStage(LevelData data, PixelCollisionMap collision, List<StageObject> objects, List<StagePath> scripted, List<StagePath> ground) {
        this.ground = Collections.unmodifiableList(ground);
        this.data = data;
        this.collision = collision;
        this.objects = Collections.unmodifiableList(objects);
        this.scripted = Collections.unmodifiableList(scripted);
    }

    /** The raw original data (for tools). */
    LevelData data() {
        return data;
    }

    @Override
    public int levelIndex() {
        return data.levelIndex;
    }

    @Override
    public synchronized String name() {
        if (name == null && data.name != null) {
            name = data.name;
        }
        if (name == null) {
            // Zone (tileset) name and act number as the stage select shows them: "Chun-Nan ACT 1".
            int act = 0;
            for (int l = 0; l < data.levelIndex; l++) {
                if (data.variant.tileset(l) == data.tileset) {
                    act++;
                }
            }
            String zone, actName;
            if (data.variant == GameVariant.MOBILE) {
                // the 240x320 text pack: 164 ACT 1 .. 166 ACT 3, 168 Chun-Nan, 169 Apotos, 170 Spagonia,
                // 171 Mazuri (its tilesets: 0 Chun-Nan, 1 Apotos, 2 Mazuri, 3 Spagonia)
                zone = text(new int[] {168, 169, 171, 170}[data.tileset & 3]);
                actName = text(164 + act);
            } else {
                zone = text(TEXT_FIRST_ZONE_NAME + data.tileset);
                actName = text(TEXT_ACT_1 + act);
            }
            name = (zone != null ? zone : "Zone " + (data.tileset + 1)) + " " + (actName != null ? actName : "ACT " + (act + 1));
        }
        return name;
    }

    /** Text {@code id} of the English text pack "/EN", or null. */
    public static String text(int id) {
        try {
            byte[] b = Pack.open("/EN").entry(0);
            int count = Pack.s32(b, 0);
            if (id < 0 || id >= count) {
                return null;
            }
            int base = 4 + 4 * count;
            int start = id == 0 ? 0 : Pack.s32(b, 4 + 4 * (id - 1));
            int end = Pack.s32(b, 4 + 4 * id);
            return end > start ? new String(b, base + start, end - start, Charset.forName("UTF-8")) : null;
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public CollisionMap collision() {
        return collision;
    }

    @Override
    public List<StageObject> objects() {
        return objects;
    }

    @Override
    public List<StagePath> scriptedPaths() {
        return scripted;
    }

    @Override
    public List<StagePath> groundPaths() {
        return ground;
    }

    @Override
    public int musicId() {
        return data.variant.dayMusic[data.tileset];
    }

    private synchronized OriginalSprite tileset(int layer) {
        if (tilesets == null) {
            try {
                Pack p = Pack.open("/" + (LevelData.TILESET_PACK_BASE + data.tileset));
                int palette = data.variant.isWerehog(data.levelIndex) ? 1 : 0;
                OriginalSprite[] t = new OriginalSprite[2];
                for (int i = 0; i < 2; i++) {
                    t[i] = OriginalSprite.load(p.entry(i), 1 << palette);
                    t[i].setPalette(palette);
                }
                tilesets = t;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return tilesets[layer];
    }

    /**
     * Draws layer 0 (the repeating background layer, scrolled 1:1 with the camera like the
     * original) or layer 1 (the stage) so that map pixel (cameraX, cameraY) lands at (0, 0) of
     * {@code g}'s current translation. Any view size works; the caller sets the clip.
     */
    @Override
    public void drawLayer(Graphics g, int layer, int cameraX, int cameraY, int viewWidth, int viewHeight) {
        if (layer != 0 && layer != 1) {
            return;
        }
        // ART: MOBILE JAVA: v1.2.5's painted background in place of layer 0
        if (layer == 0 && unleashed.hdart.MapObjects.drawBackground(g, data.levelIndex, cameraX, cameraY, 0, 0, viewWidth, viewHeight,
                data.cols[1] * data.tile, data.rows[1] * data.tile)) {
            return;
        }
        if (!chunkCache) {
            drawTiles(g, layer, cameraX, cameraY, viewWidth, viewHeight);
            return;
        }
        int c0 = Math.floorDiv(cameraX, CHUNK), c1 = Math.floorDiv(cameraX + viewWidth - 1, CHUNK);
        int r0 = Math.floorDiv(cameraY, CHUNK), r1 = Math.floorDiv(cameraY + viewHeight - 1, CHUNK);
        int w = layer == 1 ? data.cols[1] * data.tile : Integer.MAX_VALUE, h = data.rows[layer] * data.tile;
        for (int r = r0; r <= r1; r++) {
            if (layer == 1 && (r < 0 || r * CHUNK >= h)) continue;
            for (int c = c0; c <= c1; c++) {
                if (layer == 1 && (c < 0 || c * CHUNK >= w)) continue;
                Image img = chunk(layer, c, r);
                if (img != null) g.drawImage(img, c * CHUNK - cameraX, r * CHUNK - cameraY, Graphics.TOP | Graphics.LEFT);
            }
        }
    }

    // ---- tile chunks: CHUNK x CHUNK pieces of a layer drawn once and kept (most recently used first)

    /** Draw the layers from cached chunks (false: tile by tile, for comparisons). */
    public static boolean chunkCache = true;
    static final int CHUNK = 128;
    /** Chunks kept: 64 of 128 x 128 (4 MB), about twice what a 528 x 188 view shows of both layers. */
    static final int MAX_CHUNKS = 64;
    private static final Image EMPTY = null;
    private final java.util.LinkedHashMap<Long, Image> chunks = new java.util.LinkedHashMap<Long, Image>(MAX_CHUNKS * 2, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Long, Image> e) {
            return size() > MAX_CHUNKS;
        }
    };
    private Image scratch;
    private int[] pxBlack, pxWhite;

    private Image chunk(int layer, int c, int r) {
        Long key = ((long) layer << 48) ^ ((long) (r & 0xFFFFFF) << 24) ^ (c & 0xFFFFFF);
        if (chunks.containsKey(key)) return chunks.get(key);
        Image img = renderChunk(layer, c * CHUNK, r * CHUNK);
        chunks.put(key, img);
        return img;
    }

    /**
     * Draws a chunk's tiles twice, over black and over white: where the two differ the tiles are
     * see-through, and by how much gives the alpha, so the chunk keeps the tiles' transparency
     * exactly (the mutable images of MIDP have no alpha of their own). Null when nothing is drawn.
     */
    private Image renderChunk(int layer, int x0, int y0) {
        if (scratch == null) {
            scratch = Image.createImage(CHUNK, CHUNK);
            pxBlack = new int[CHUNK * CHUNK];
            pxWhite = new int[CHUNK * CHUNK];
        }
        Graphics g = scratch.getGraphics();
        g.setColor(0x000000);
        g.fillRect(0, 0, CHUNK, CHUNK);
        drawTiles(g, layer, x0, y0, CHUNK, CHUNK);
        scratch.getRGB(pxBlack, 0, CHUNK, 0, 0, CHUNK, CHUNK);
        g.setColor(0xFFFFFF);
        g.fillRect(0, 0, CHUNK, CHUNK);
        drawTiles(g, layer, x0, y0, CHUNK, CHUNK);
        scratch.getRGB(pxWhite, 0, CHUNK, 0, 0, CHUNK, CHUNK);
        int[] out = new int[CHUNK * CHUNK];
        boolean any = false;
        for (int i = 0; i < out.length; i++) {
            int b = pxBlack[i], wh = pxWhite[i];
            if (b == wh) { out[i] = b | 0xFF000000; any = true; continue; }
            // white - black = 255 - alpha, per channel; the black render is colour x alpha
            int a = 255 - (((wh >> 8) & 255) - ((b >> 8) & 255));
            if (a <= 0) { out[i] = 0; continue; }
            any = true;
            int rr = Math.min(255, ((b >> 16) & 255) * 255 / a), gg = Math.min(255, ((b >> 8) & 255) * 255 / a), bb = Math.min(255, (b & 255) * 255 / a);
            out[i] = a << 24 | rr << 16 | gg << 8 | bb;
        }
        return any ? Image.createRGBImage(out, CHUNK, CHUNK, true) : EMPTY;
    }

    /** The tiles of a layer, one by one (what the chunks are made of). */
    private void drawTiles(Graphics g, int layer, int cameraX, int cameraY, int viewWidth, int viewHeight) {
        OriginalSprite ts = tileset(layer);
        int cols = data.cols[layer], rows = data.rows[layer];
        boolean wrap = layer == 0;
        final int t = data.tile;
        int firstCol = Math.floorDiv(cameraX, t), lastCol = Math.floorDiv(cameraX + viewWidth - 1, t);
        int firstRow = Math.floorDiv(cameraY, t), lastRow = Math.floorDiv(cameraY + viewHeight - 1, t);
        for (int row = firstRow; row <= lastRow; row++) {
            int r = wrap ? Math.floorMod(row, rows) : row;
            if (r < 0 || r >= rows) {
                continue;
            }
            for (int col = firstCol; col <= lastCol; col++) {
                int c = wrap ? Math.floorMod(col, cols) : col;
                if (c < 0 || c >= cols) {
                    continue;
                }
                int tile = data.tile(layer, c, r);
                if (tile != 255) {
                    ts.paintTile(g, tile, col * t - cameraX, row * t - cameraY, data.tileFlag(layer, c, r));
                }
            }
        }
    }
}
