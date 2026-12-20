package unleashed.advance.stage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.util.Collections;
import java.util.List;
import javax.microedition.lcdui.Graphics;

/** The Stage StageLoader builds. Tiles are decoded lazily, the first time a layer is drawn. */
final class LoadedStage implements Stage {
    /** Game: MUSIC_TILESET0..2 (sound pack "/3" slots) for the day stages of each tileset. */
    private static final int[] DAY_MUSIC = {7, 6, 5};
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
        if (name == null) {
            // Zone (tileset) name and act number as the stage select shows them: "Chun-Nan ACT 1".
            int act = 0;
            for (int l = 0; l < data.levelIndex; l++) {
                if ((LevelData.STAGE_TYPE_FLAGS[l] & 0xFF) == data.tileset) {
                    act++;
                }
            }
            String zone = text(TEXT_FIRST_ZONE_NAME + data.tileset);
            String actName = text(TEXT_ACT_1 + act);
            name = (zone != null ? zone : "Zone " + (data.tileset + 1)) + " " + (actName != null ? actName : "ACT " + (act + 1));
        }
        return name;
    }

    /** Text {@code id} of the English text pack "/EN", or null. */
    private static String text(int id) {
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
        return DAY_MUSIC[data.tileset];
    }

    private synchronized OriginalSprite tileset(int layer) {
        if (tilesets == null) {
            try {
                Pack p = Pack.open("/" + (LevelData.TILESET_PACK_BASE + data.tileset));
                int palette = LevelData.isWerehog(data.levelIndex) ? 1 : 0;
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
        OriginalSprite ts = tileset(layer);
        int cols = data.cols[layer], rows = data.rows[layer];
        boolean wrap = layer == 0;
        int firstCol = Math.floorDiv(cameraX, 16), lastCol = Math.floorDiv(cameraX + viewWidth - 1, 16);
        int firstRow = Math.floorDiv(cameraY, 16), lastRow = Math.floorDiv(cameraY + viewHeight - 1, 16);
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
                    ts.paintTile(g, tile, col * 16 - cameraX, row * 16 - cameraY, data.tileFlag(layer, c, r));
                }
            }
        }
    }
}
