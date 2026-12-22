package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.GameVariant;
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
    /**
     * The build whose levels, tilesets and sprites the stage uses (description field "game"): the
     * 176x220 build (16 px tiles) or the 240x320 one (20 px tiles).
     */
    public GameVariant variant = GameVariant.current();
    /** Tile size in pixels, the variant's (16 or 20). */
    public int tile = variant.tile;
    /**
     * Tileset the tile ids refer to (176x220: 0 Chun-Nan, 1 Apotos, 2 Spagonia; 240x320: 0 Chun-Nan,
     * 1 Apotos, 2 Mazuri, 3 Spagonia).
     */
    public int tileset;
    /** The background layer: repeats in x and y. */
    public int bgCols, bgRows;
    public int[] bgTiles, bgFlips;
    /** The level whose background this is unchanged (not written to the file), or -1. */
    int bgFrom = -1;
    private int[] bgBaseTiles, bgBaseFlips;
    public final List<Section> sections = new ArrayList<Section>();
    /**
     * The Java port's level this stage is played as (its pack is replaced in test-play): 0-7 the 176x220
     * game's levels, 8 Mazuri 1, 9 Chun-Nan 3 (the 240x320 stages, {@link JavaStages}); -1 not known
     * (then the first import's level, or the first day stage of the tileset). Saved as the editor's own
     * field "javaLevel".
     */
    public int javaLevel = -1;
    /**
     * Level pack entries the description doesn't hold (level tasks, entry 6, header bytes) of a stage read
     * from a player's own file with no original to import ({@link #fromLevel}); null otherwise.
     */
    public byte[][] rawEntries;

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
        for (int l : variant.dayStages()) if (variant.tileset(l) == tileset) return l;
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
        return level(GameVariant.current(), level);
    }

    /**
     * Makes the readers use build {@code v}'s game files (the installed ones or the alternate ones,
     * {@link unleashed.advance.stage.GameData#installAlternate}); the editors call it for the stage
     * they open. Throws with a message for the player if that build's files are not there.
     */
    public static void use(GameVariant v) {
        if (v == GameVariant.current()) return;
        if (!unleashed.advance.stage.GameData.available(v)) throw new IllegalStateException(missing(v));
        unleashed.advance.stage.GameData.select(v);
    }

    /** What to tell the player when a build's files are missing. */
    public static String missing(GameVariant v) {
        return v == GameVariant.MOBILE ? "THIS STAGE IS MADE OF THE 240x320 GAME'S LEVELS, BUT ONLY THE 176x220 GAME'S FILES ARE HERE: ADD YOUR 240x320 JAR FIRST"
                : "THIS STAGE IS MADE OF THE 176x220 GAME'S LEVELS, BUT ONLY THE 240x320 GAME'S FILES ARE HERE: ADD YOUR 176x220 GAME FILES FIRST";
    }

    /** Level {@code level} of a build (its files must be in use: {@link #use}). */
    static LevelData level(GameVariant v, int level) {
        if (v != GameVariant.current()) use(v);
        try {
            return LevelData.load(level);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** A section importing original level {@code level}, filled from it (its unchanged state is the import's). */
    static Section importSection(String id, String name, int level) {
        return importSection(GameVariant.current(), id, name, level);
    }

    static Section importSection(GameVariant v, String id, String name, int level) {
        LevelData d = level(v, level);
        Section s = levelSection(d, id, name);
        s.imported = new Section.Imported(level, s);
        return s;
    }

    /** A section holding all of level {@code d} (no import). */
    static Section levelSection(LevelData d, String id, String name) {
        Section s = new Section(id, name, d.widthTiles(), d.heightTiles(), d.tile);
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
        return s;
    }

    /**
     * A stage read from a player's own file ({@link JavaStageSource#read}) as a document: one section with
     * all of its data (it imports nothing), played as Java level {@code javaLevel}. The entries the
     * description doesn't hold (the level tasks) are kept in {@link #rawEntries}.
     */
    public static StageDoc fromLevel(LevelData d, int javaLevel) {
        use(d.variant);
        StageDoc doc = new StageDoc();
        doc.setVariant(d.variant);
        doc.tileset = d.tileset;
        doc.name = d.name != null ? d.name : StageLoader.load(d).name();
        doc.music = StageLoader.load(d).musicId();
        doc.setBackground(d, false);
        doc.sections.add(levelSection(d, "stage", doc.name.toUpperCase(java.util.Locale.ROOT)));
        doc.javaLevel = javaLevel;
        doc.rawEntries = d.rawEntries;
        return doc;
    }

    /** Sets the build (and with it the tile size). */
    void setVariant(GameVariant v) {
        variant = v;
        tile = v.tile;
    }

    /** A new section with the stage's tile size. */
    public Section newSection(String id, String name, int cols, int rows) {
        return new Section(id, name, cols, rows, tile);
    }

    /**
     * An original day stage (176x220: 0, 2, 3 or 5; 240x320: 0, 2, 3, 4, 6 or 8) as a document: one section importing it. Saved
     * unchanged it is only that import; built it is the same stage as {@code StageLoader.load(level)}.
     */
    public static StageDoc fromOriginal(int level) {
        return fromOriginal(GameVariant.current(), level);
    }

    public static StageDoc fromOriginal(GameVariant v, int level) {
        if (!v.isDayStage(level)) throw new IllegalArgumentException("level " + level + " is not a day stage");
        use(v);
        LevelData d = level(v, level);
        StageDoc doc = new StageDoc();
        doc.setVariant(d.variant);
        doc.tileset = d.tileset;
        doc.name = StageLoader.load(level).name();
        doc.setBackground(d, true);
        doc.sections.add(importSection(v, "original", doc.name.toUpperCase(java.util.Locale.ROOT), level));
        doc.javaLevel = JavaStages.javaLevel(v, level);
        return doc;
    }

    /** An empty stage with an original stage's tileset, background and music. */
    public static StageDoc blank(int sourceLevel, int cols, int rows) {
        return blank(GameVariant.current(), sourceLevel, cols, rows);
    }

    public static StageDoc blank(GameVariant v, int sourceLevel, int cols, int rows) {
        use(v);
        LevelData d = level(v, sourceLevel);
        StageDoc doc = new StageDoc();
        doc.setVariant(d.variant);
        doc.tileset = d.tileset;
        doc.name = "New stage";
        doc.music = StageLoader.load(sourceLevel).musicId();
        doc.setBackground(d, false);
        doc.sections.add(doc.newSection("section-1", "SECTION 1", cols, rows));
        return doc;
    }
}
