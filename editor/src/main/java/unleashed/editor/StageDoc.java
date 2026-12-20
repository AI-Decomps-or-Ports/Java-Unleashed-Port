package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.LevelData;
import unleashed.advance.stage.StageLoader;

/**
 * A stage being edited, in the shape of the stage description format (docs/STAGE-FORMAT.md):
 * name, music, tileset, the repeating background, and sections. {@link DocFormat} reads and
 * writes it through {@link unleashed.advance.stage.StageDescription}; {@link DocBuilder} builds
 * it with {@code StageDescription.toLevel} and {@code StageLoader.load(LevelData)}, like the Redux
 * build does.
 */
public final class StageDoc {
    public String name;
    /** Sound pack "/3" entry of the theme, or -1 for the first import's. */
    public int music = -1;
    /** Tileset the tile ids refer to (0 Chun-Nan, 1 Apotos, 2 Spagonia). */
    public int tileset;
    /** The background layer: repeats in x and y. */
    public int bgCols, bgRows;
    public int[] bgTiles, bgFlips;
    /** The level whose background this is unchanged (not written to the file), or -1. */
    int bgFrom = -1;
    private int[] bgBaseTiles, bgBaseFlips;
    public final List<Section> sections = new ArrayList<Section>();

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

    public Section sectionAt(int tx, int ty) {
        for (Section s : sections) {
            if (tx >= s.ox && ty >= s.oy && tx < s.ox + s.cols && ty < s.oy + s.rows) return s;
        }
        return null;
    }

    public Section sectionAtColumn(int tx) {
        for (Section s : sections) if (tx >= s.ox && tx < s.ox + s.cols) return s;
        return null;
    }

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

    /** The original level the stage is based on: the first import, or a day stage of the tileset. */
    public int sourceLevel() {
        for (Section s : sections) if (s.imported != null) return s.imported.level;
        for (int l : StageLoader.DAY_STAGES) if ((l == 0 ? 0 : l <= 3 ? 1 : 2) == tileset) return l;
        return 0;
    }

    /** A section id not used yet ("section-2", ...). */
    public String newSectionId() {
        for (int n = sections.size() + 1;; n++) {
            String id = "section-" + n;
            boolean used = false;
            for (Section s : sections) used |= id.equals(s.id);
            if (!used) return id;
        }
    }

    /** Every object matching, with its section: {section, object}. */
    public List<Object[]> all(java.util.function.Predicate<DocObject> p) {
        List<Object[]> out = new ArrayList<Object[]>();
        for (Section s : sections) for (DocObject o : s.objects) if (p.test(o)) out.add(new Object[] {s, o});
        return out;
    }

    public List<Object[]> starts() {
        return all(DocObject::isStart);
    }

    public List<Object[]> goals() {
        return all(DocObject::isGoal);
    }

    /** True if the background is still the one of level {@link #bgFrom} (then it is not written). */
    boolean backgroundUnchanged() {
        return bgFrom >= 0 && java.util.Arrays.equals(bgTiles, bgBaseTiles) && java.util.Arrays.equals(bgFlips, bgBaseFlips);
    }

    void setBackground(LevelData d, boolean asBase) {
        bgCols = d.cols[0];
        bgRows = d.rows[0];
        bgTiles = new int[bgCols * bgRows];
        bgFlips = new int[bgCols * bgRows];
        for (int y = 0; y < bgRows; y++) {
            for (int x = 0; x < bgCols; x++) {
                int t = d.tile(0, x, y);
                bgTiles[x + y * bgCols] = t == 255 ? -1 : t;
                bgFlips[x + y * bgCols] = t == 255 ? 0 : d.tileFlag(0, x, y);
            }
        }
        if (asBase) {
            bgFrom = d.levelIndex;
            bgBaseTiles = bgTiles.clone();
            bgBaseFlips = bgFlips.clone();
        } else {
            bgFrom = -1;
        }
    }

    static LevelData level(int level) {
        try {
            return LevelData.load(level);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** A section importing original level {@code level}, filled from it (its unchanged state is the import's). */
    static Section importSection(String id, String name, int level) {
        LevelData d = level(level);
        Section s = new Section(id, name, d.widthTiles(), d.heightTiles());
        for (int y = 0; y < s.rows; y++) {
            for (int x = 0; x < s.cols; x++) {
                int i = x + y * s.cols;
                int t = d.tile(1, x, y);
                s.tiles[i] = t == 255 ? -1 : t;
                s.flips[i] = t == 255 ? 0 : d.tileFlag(1, x, y);
                int c = d.collisionCode(x, y);
                s.coll[i] = c == 1 ? Shapes.SOLID : c == 2 ? Shapes.DEADLY : Shapes.EMPTY;
            }
        }
        for (short[] r : d.records) {
            if (r[0] != LevelData.KIND_PATH_HEADER && r[0] != LevelData.KIND_PATH_POINT) s.objects.add(DocObject.fromRecord(r));
        }
        for (LevelData.Path p : d.paths) {
            int[] f = new int[p.xs.length - 1];
            for (int i = 0; i < f.length; i++) f[i] = i < p.rawSegFlags.length ? p.rawSegFlags[i] : 0;
            s.paths.add(new DocPath(p.id, p.flags, p.xs.clone(), p.ys.clone(), f));
        }
        s.imported = new Section.Imported(level, s);
        return s;
    }

    /**
     * An original day stage (0, 2, 3 or 5) as a document: one section importing it. Saved
     * unchanged it is only that import; built it is the same stage as {@code StageLoader.load(level)}.
     */
    public static StageDoc fromOriginal(int level) {
        if (!StageLoader.isDayStage(level)) throw new IllegalArgumentException("level " + level + " is not a day stage");
        LevelData d = level(level);
        StageDoc doc = new StageDoc();
        doc.tileset = d.tileset;
        doc.name = StageLoader.load(level).name();
        doc.setBackground(d, true);
        doc.sections.add(importSection("original", doc.name.toUpperCase(java.util.Locale.ROOT), level));
        return doc;
    }

    /** An empty stage with an original stage's tileset, background and music. */
    public static StageDoc blank(int sourceLevel, int cols, int rows) {
        LevelData d = level(sourceLevel);
        StageDoc doc = new StageDoc();
        doc.tileset = d.tileset;
        doc.name = "New stage";
        doc.music = StageLoader.load(sourceLevel).musicId();
        doc.setBackground(d, false);
        doc.sections.add(new Section("section-1", "SECTION 1", cols, rows));
        return doc;
    }
}
