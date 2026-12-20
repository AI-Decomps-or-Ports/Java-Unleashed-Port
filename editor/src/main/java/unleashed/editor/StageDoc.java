package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.LevelData;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageBuilder;
import unleashed.advance.stage.StageLoader;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * A stage being edited: sections of tiles, collision shapes, objects and paths, plus the
 * repeating background layer, all by id and position. The tiles' pictures, the objects' sprites
 * and the learned tile ground come from the player's game files when the stage is drawn or built
 * ({@link DocBuilder}); a saved document ({@link DocFormat}) holds no game data.
 */
public final class StageDoc {
    public String name;
    /** The original level this stage is based on: music, palette, dialogs (0, 2, 3 or 5). */
    public int sourceLevel;
    /** Tileset the tile ids refer to (0 Chun-Nan, 1 Apotos, 2 Spagonia). */
    public int tileset;
    /** The background layer (original layer 0): repeats in x and y, scrolls with the camera. */
    public int bgCols, bgRows;
    public int[] bgTiles, bgFlips;
    public final List<Section> sections = new ArrayList<Section>();

    /** Stage width in tiles (sections are placed from x 0). */
    public int widthTiles() {
        int w = 0;
        for (Section s : sections) w = Math.max(w, s.ox + s.cols);
        return w;
    }

    public int heightTiles() {
        int h = 0;
        for (Section s : sections) h = Math.max(h, s.oy + s.rows);
        return h;
    }

    /** The section holding stage tile (tx, ty), or null. */
    public Section sectionAt(int tx, int ty) {
        for (Section s : sections) {
            if (tx >= s.ox && ty >= s.oy && tx < s.ox + s.cols && ty < s.oy + s.rows) return s;
        }
        return null;
    }

    /** The section whose columns hold stage tile column tx (nearest one vertically), or null. */
    public Section sectionAtColumn(int tx) {
        for (Section s : sections) if (tx >= s.ox && tx < s.ox + s.cols) return s;
        return null;
    }

    /** Moves all sections so the smallest x and y are 0 (contents are section-relative, so nothing else moves). */
    public void normalize() {
        if (sections.isEmpty()) return;
        int mx = Integer.MAX_VALUE, my = Integer.MAX_VALUE;
        for (Section s : sections) {
            mx = Math.min(mx, s.ox);
            my = Math.min(my, s.oy);
        }
        for (Section s : sections) {
            s.ox -= mx;
            s.oy -= my;
        }
    }

    /** One more than the largest object or path id. */
    public int nextId() {
        int id = 0;
        for (Section s : sections) {
            for (DocObject o : s.objects) id = Math.max(id, o.id + 1);
            for (DocPath p : s.paths) id = Math.max(id, p.id + 1);
        }
        return id;
    }

    /** Every object of a kind with its section, in section order. */
    public List<Object[]> all(Kind kind) {
        List<Object[]> out = new ArrayList<Object[]>();
        for (Section s : sections) for (DocObject o : s.objects) if (o.kind == kind) out.add(new Object[] {s, o});
        return out;
    }

    /** An empty document using an original stage's tileset, background and music. */
    public static StageDoc blank(int sourceLevel, int cols, int rows) {
        StageDoc d = fromOriginal(sourceLevel);
        d.sections.clear();
        d.sections.add(new Section("SECTION 1", cols, rows));
        d.name = "New stage";
        return d;
    }

    /**
     * Converts an original day stage (0, 2, 3 or 5) into a document: its whole content becomes
     * section 1. Built back with {@link DocBuilder} it gives the same stage as {@link StageLoader}.
     */
    public static StageDoc fromOriginal(int level) {
        if (!StageLoader.isDayStage(level)) throw new IllegalArgumentException("level " + level + " is not a day stage");
        LevelData d;
        try {
            d = LevelData.load(level);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        StageDoc doc = new StageDoc();
        doc.sourceLevel = level;
        doc.tileset = d.tileset;
        Stage loaded = StageLoader.load(level);
        doc.name = loaded.name();
        doc.bgCols = d.cols[0];
        doc.bgRows = d.rows[0];
        doc.bgTiles = new int[doc.bgCols * doc.bgRows];
        doc.bgFlips = new int[doc.bgCols * doc.bgRows];
        for (int y = 0; y < doc.bgRows; y++) {
            for (int x = 0; x < doc.bgCols; x++) {
                int t = d.tile(0, x, y);
                doc.bgTiles[x + y * doc.bgCols] = t == 255 ? -1 : t;
                doc.bgFlips[x + y * doc.bgCols] = d.tileFlag(0, x, y);
            }
        }
        Section s = new Section(loaded.name().toUpperCase(java.util.Locale.ROOT), d.widthTiles(), d.heightTiles());
        for (int y = 0; y < s.rows; y++) {
            for (int x = 0; x < s.cols; x++) {
                int i = x + y * s.cols;
                int t = d.tile(1, x, y);
                s.tiles[i] = t == 255 ? -1 : t;
                s.flips[i] = d.tileFlag(1, x, y);
                int c = d.collisionCode(x, y);
                s.coll[i] = c == 1 ? Shapes.SOLID : c == 2 ? Shapes.DEADLY : Shapes.EMPTY;
            }
        }
        for (LevelData.Path p : d.paths) s.paths.add(DocPath.fromLevelPath(p));
        for (StageObject o : StageBuilder.recordObjects(level)) s.objects.add(DocObject.fromStage(o, 0, 0));
        doc.sections.add(s);
        return doc;
    }
}
