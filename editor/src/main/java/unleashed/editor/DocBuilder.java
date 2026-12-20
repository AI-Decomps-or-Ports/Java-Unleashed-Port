package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.LevelData;
import unleashed.advance.stage.PixelCollisionMap;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageBuilder;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Turns a {@link StageDoc} into an Advance {@link Stage} (through {@link StageBuilder}, the
 * loader's own rules), for test-play, validation and export. The sections are put together on
 * one grid; cells no section covers are empty.
 */
public final class DocBuilder {
    private DocBuilder() {}

    public static Stage build(StageDoc doc) {
        return build(doc, null);
    }

    /**
     * Builds the stage; with {@code start} = {x, y} (stage pixels) the player starts there instead
     * (moved up out of the ground if the point is inside it), facing the first start's way.
     */
    public static Stage build(StageDoc doc, int[] start) {
        doc.normalize();
        final int cols = Math.max(1, doc.widthTiles()), rows = Math.max(1, doc.heightTiles());
        StageBuilder.Spec s = new StageBuilder.Spec();
        s.name = doc.name;
        s.sourceLevel = doc.sourceLevel;
        s.tileset = doc.tileset;
        s.cols = cols;
        s.rows = rows;
        s.tiles = new byte[cols * rows];
        s.flips = new byte[cols * rows];
        final int[] shapes = new int[cols * rows];
        final int[] tileIds = new int[cols * rows];
        java.util.Arrays.fill(s.tiles, (byte) 255);
        java.util.Arrays.fill(tileIds, -1);
        boolean anyDrawn = false;
        for (Section sec : doc.sections) {
            for (int y = 0; y < sec.rows; y++) {
                for (int x = 0; x < sec.cols; x++) {
                    int gx = sec.ox + x, gy = sec.oy + y;
                    int i = gx + gy * cols, j = x + y * sec.cols;
                    int t = sec.tiles[j];
                    s.tiles[i] = (byte) (t < 0 ? 255 : t);
                    s.flips[i] = (byte) sec.flips[j];
                    tileIds[i] = t;
                    shapes[i] = sec.coll[j];
                    anyDrawn |= Shapes.drawn(sec.coll[j]);
                }
            }
        }
        s.bgCols = Math.max(1, doc.bgCols);
        s.bgRows = Math.max(1, doc.bgRows);
        s.bgTiles = new byte[s.bgCols * s.bgRows];
        s.bgFlips = new byte[s.bgCols * s.bgRows];
        java.util.Arrays.fill(s.bgTiles, (byte) 255);
        if (doc.bgTiles != null) {
            for (int i = 0; i < doc.bgTiles.length && i < s.bgTiles.length; i++) {
                s.bgTiles[i] = (byte) (doc.bgTiles[i] < 0 ? 255 : doc.bgTiles[i]);
                s.bgFlips[i] = (byte) doc.bgFlips[i];
            }
        }
        s.codes = (tx, ty) -> Shapes.originalCode(shapes[tx + ty * cols]);
        if (anyDrawn) {
            final TileShapes learned = TileShapes.of(doc.tileset);
            final byte[] flips = s.flips;
            s.extra = map -> drawShapes(map, cols, rows, shapes, tileIds, flips, learned);
        }
        StageObject firstStart = null;
        for (Section sec : doc.sections) {
            for (DocPath p : sec.paths) {
                if (p.points() >= 2) s.paths.add(p.toLevelPath(sec.px(), sec.py()));
            }
            for (DocObject o : sec.objects) {
                StageObject so = o.toStage(sec.px(), sec.py());
                StageBuilder.measureBox(so);
                if (so.kind == Kind.PLAYER_START) {
                    if (firstStart != null) continue; // one start
                    firstStart = so;
                }
                s.objects.add(so);
            }
        }
        if (start != null) {
            boolean left = firstStart != null && firstStart.param(0, 0) != 0;
            s.objects.remove(firstStart);
            s.objects.add(0, new StageObject(Kind.PLAYER_START, start[0], start[1], firstStart != null ? firstStart.originalType : 196608,
                    new int[] {left ? 1 : 0}));
        }
        Stage stage = StageBuilder.build(s);
        if (start != null) {
            StageObject st = stage.first(Kind.PLAYER_START);
            int y = freeSpot(stage.collision(), st.x, st.y);
            if (y != st.y) {
                // inside the ground: build again with the start moved up (the stage's lists are read-only)
                s.objects.set(0, new StageObject(Kind.PLAYER_START, st.x, y, st.originalType, st.params));
                stage = StageBuilder.build(s);
            }
        }
        return stage;
    }

    /** Feet y at or above (x, y) where a standing body (12 x 28) is free on layer 0. */
    static int freeSpot(CollisionMap map, int x, int y) {
        for (int yy = y; yy > 30; yy--) {
            boolean free = true;
            for (int k = 1; k <= 28 && free; k += 3) {
                for (int dx = -6; dx <= 6 && free; dx += 6) {
                    if (map.solid(x + dx, yy - k, 0) == CollisionMap.SOLID) free = false;
                }
            }
            if (free) return yy;
        }
        return y;
    }

    private static void drawShapes(PixelCollisionMap map, int cols, int rows, int[] shapes, int[] tiles, byte[] flips, TileShapes learned) {
        for (int ty = 0; ty < rows; ty++) {
            for (int tx = 0; tx < cols; tx++) {
                int i = tx + ty * cols;
                int sh = shapes[i];
                if (!Shapes.drawn(sh)) continue;
                int f = flips[i] & 3;
                for (int layer = 0; layer < 2; layer++) {
                    for (int py = 0; py < 16; py++) {
                        for (int px = 0; px < 16; px++) {
                            int v = sh == Shapes.TILE ? learned.pixel(tiles[i], px, py, layer, f) : Shapes.pixel(sh, px, py, layer, f);
                            if (v != CollisionMap.EMPTY) map.merge(tx * 16 + px, ty * 16 + py, 1 << layer, v);
                        }
                    }
                }
            }
        }
    }

    /** The stage-pixel bounds {left, top, right, bottom} of a section. */
    public static int[] bounds(Section s) {
        return new int[] {s.px(), s.py(), s.px() + s.widthPx(), s.py() + s.heightPx()};
    }

    /** Converts a LevelData path list for tests. */
    static List<LevelData.Path> paths(StageDoc doc) {
        List<LevelData.Path> out = new ArrayList<LevelData.Path>();
        for (Section sec : doc.sections) for (DocPath p : sec.paths) out.add(p.toLevelPath(sec.px(), sec.py()));
        return out;
    }
}
