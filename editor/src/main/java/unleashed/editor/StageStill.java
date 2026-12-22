package unleashed.editor;

import java.util.List;

/**
 * A still of a stage's start as the game frames it (background, stage, objects), drawn from the
 * player's own game files at runtime with the editor's renderer: the picture behind the launcher's
 * touch-layout preview (OPTIONS > TOUCH). Nothing of the game is stored or shipped; without the game
 * files there is no still ({@link #render} gives null).
 */
public final class StageStill {
    /** Chun-Nan act 1 (a day stage) and Chun-Nan act 2 (the Werehog's). */
    public static final int DAY_LEVEL = 0, WEREHOG_LEVEL = 1;

    private StageStill() {}

    /**
     * Port level {@code javaLevel}'s start, {@code w} x {@code h} game pixels (ARGB, opaque), the player
     * about a third across and a little under the middle as the game's camera has it; null if the
     * game's files aren't there or the stage can't be read.
     */
    public static int[] render(int javaLevel, int w, int h) {
        if (w <= 0 || h <= 0 || !JavaStages.available(javaLevel)) return null;
        try {
            StageDoc doc = open(javaLevel);
            int stageW = doc.widthTiles() * doc.tile, stageH = doc.heightTiles() * doc.tile;
            int sx = stageW / 8, sy = stageH / 2;
            List<Object[]> starts = doc.starts();
            if (!starts.isEmpty()) {
                Section s = (Section) starts.get(0)[0];
                DocObject o = (DocObject) starts.get(0)[1];
                sx = s.px() + o.x;
                sy = s.py() + o.y;
            }
            if (!JavaStages.variant(javaLevel).isDayStage(JavaStages.buildLevel(javaLevel))) {
                // the editor marks a start with Sonic: on the Werehog's stage, no one stands there
                for (Section sec : doc.sections) sec.objects.removeIf(DocObject::isStart);
            }
            int camX = clamp(sx - w / 3, 0, Math.max(0, stageW - w));
            int camY = clamp(sy - h * 3 / 5, 0, Math.max(0, stageH - h));
            int[] out = new int[w * h];
            Backdrop bd = Backdrop.of(doc);
            if (bd != null) {
                int[] at = bd.place(camX, camY, w, h);
                for (int y = 0; y < h; y++) {
                    int by = camY + y - at[1];
                    for (int x = 0; x < w; x++) {
                        int bx = camX + x - at[0];
                        out[y * w + x] = backdrop(bd, bx, by);
                    }
                }
            }
            ChunkRenderer r = new ChunkRenderer(16);
            r.backdrop = bd != null;
            int n = ChunkRenderer.SIZE;
            for (int cy = Math.floorDiv(camY, n); cy * n < camY + h; cy++) {
                for (int cx = Math.floorDiv(camX, n); cx * n < camX + w; cx++) {
                    int[] p = r.piece(doc, ChunkRenderer.PICTURE, cx, cy, null);
                    if (p == null) continue;
                    for (int py = 0; py < n; py++) {
                        int y = cy * n + py - camY;
                        if (y < 0 || y >= h) continue;
                        for (int px = 0; px < n; px++) {
                            int x = cx * n + px - camX;
                            if (x < 0 || x >= w) continue;
                            int c = p[py * n + px];
                            if ((c >>> 24) != 0) out[y * w + x] = c | 0xFF000000;
                        }
                    }
                }
            }
            return out;
        } catch (Exception | LinkageError e) {
            System.err.println("stage still " + javaLevel + ": " + e);
            return null;
        }
    }

    /**
     * Port level {@code javaLevel} as a document to draw: a day stage as the editor opens it; another (the
     * Werehog's) the same way, only for drawing (the editor itself opens day stages only).
     */
    static StageDoc open(int javaLevel) {
        unleashed.advance.stage.GameVariant v = JavaStages.variant(javaLevel);
        int level = JavaStages.buildLevel(javaLevel);
        if (v.isDayStage(level)) return JavaStages.open(javaLevel);
        StageDoc.use(v);
        unleashed.advance.stage.LevelData d = StageDoc.level(v, level);
        StageDoc doc = new StageDoc();
        doc.setVariant(d.variant);
        doc.tileset = d.tileset;
        doc.name = "level " + level;
        doc.setBackground(d, true);
        doc.sections.add(StageDoc.importSection(v, "original", "STILL", level));
        return doc;
    }

    /** The backdrop's pixel at layer position (x, y): repeated, or its edge colours past its edges. */
    static int backdrop(Backdrop b, int x, int y) {
        if (b.wrapX) x = Math.floorMod(x, b.width);
        if (b.wrapY) y = Math.floorMod(y, b.height);
        if (x < 0) return b.fillLeft;
        if (x >= b.width) return b.fillRight;
        if (y < 0) return b.fillAbove;
        if (y >= b.height) return b.fillBelow;
        return b.px[y * b.width + x] | 0xFF000000;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
