package unleashed.editor;

/**
 * The live limits meter (docs/EDITOR.md, "Limits"): how much of each of the Java game's tables the
 * stage uses, counted on the level as it will be saved with the same counting as the level-pack
 * check ({@code unleashed.stages.pack.Stage.tableCounts}): parts (records, ring copies included),
 * path records, paths, camera regions and level regions. A table is {@link Level#NEAR} from
 * {@link #NEAR_PERCENT}% and {@link Level#OVER} past its limit (a 176x220 level over a limit can't load).
 */
public final class Budget {
    /** The tables, in the meter's order: the short label and the 176x220 game's limit. */
    public enum Table {
        PARTS("PARTS", unleashed.stages.pack.Stage.TABLE_LIMITS[0]),
        PATH_POINTS("PATH PTS", unleashed.stages.pack.Stage.TABLE_LIMITS[1]),
        PATHS("PATHS", unleashed.stages.pack.Stage.TABLE_LIMITS[2]),
        CAMERAS("CAM", unleashed.stages.pack.Stage.TABLE_LIMITS[3]),
        AREAS("AREAS", unleashed.stages.pack.Stage.TABLE_LIMITS[4]);

        public final String label;
        public final int limit;

        Table(String label, int limit) {
            this.label = label;
            this.limit = limit;
        }
    }

    /** How full a table is. */
    public enum Level { OK, NEAR, OVER }

    /** From this share of a limit a bar turns yellow. */
    public static final int NEAR_PERCENT = 90;
    /** Bar colours (ARGB): fine, near the limit, over it. */
    public static final int OK_COLOUR = 0xFF2EC4B6, NEAR_COLOUR = 0xFFF2C14E, OVER_COLOUR = 0xFFE4572E;

    /** A meter with nothing known (no stage, or one the game can't make a level of). */
    public static final Budget NONE = new Budget(new int[Table.values().length], false, false);

    private final int[] used;
    /** False if the counts could not be made (then every count is 0). */
    public final boolean known;
    /**
     * True for a 176x220 stage, where a table over its limit keeps the level from loading. False for a
     * 240x320 stage: the level check holds it to none of these limits (its originals have far more
     * parts), so the meter shows the counts only, with no bars.
     */
    public final boolean hard;

    Budget(int[] used, boolean known, boolean hard) {
        this.used = used;
        this.known = known;
        this.hard = hard;
    }

    public int used(Table t) {
        return used[t.ordinal()];
    }

    public int limit(Table t) {
        return t.limit;
    }

    /** OVER past the limit, NEAR from {@link #NEAR_PERCENT}%; always OK when the limits aren't the game's ({@link #hard} false). */
    public Level level(Table t) {
        if (!hard) return Level.OK;
        int u = used(t);
        if (u > t.limit) return Level.OVER;
        return u * 100 >= t.limit * NEAR_PERCENT ? Level.NEAR : Level.OK;
    }

    /** The fullest table's level. */
    public Level worst() {
        Level w = Level.OK;
        for (Table t : Table.values()) if (level(t).ordinal() > w.ordinal()) w = level(t);
        return w;
    }

    /** Share of the limit used, 0..1 (more when over); 0 when the limits aren't the game's ({@link #hard} false). */
    public float fill(Table t) {
        return hard ? used(t) / (float) t.limit : 0f;
    }

    /** The bar colour of a table. */
    public int colour(Table t) {
        Level l = level(t);
        return l == Level.OVER ? OVER_COLOUR : l == Level.NEAR ? NEAR_COLOUR : OK_COLOUR;
    }

    /** "PARTS 212/360" ("PARTS 1310" where the 176x220 limits don't hold: a 240x320 stage). */
    public String line(Table t) {
        return t.label + " " + used(t) + (hard ? "/" + t.limit : "");
    }

    /** Every table on one line: "PARTS 212/360  PATH PTS 140/600  ...". */
    public String summary() {
        StringBuilder b = new StringBuilder();
        for (Table t : Table.values()) {
            if (b.length() > 0) b.append("  ");
            b.append(line(t));
        }
        return b.toString();
    }

    /** Counts the document's tables now (builds the level as it will be saved: not every frame). */
    public static Budget of(StageDoc doc) {
        if (doc == null) return NONE;
        int level = JavaStages.levelOf(doc);
        if (level < 0) return NONE;
        try {
            unleashed.advance.stage.LevelData d = JavaStages.level(doc, null);
            unleashed.stages.pack.Stage st = unleashed.stages.pack.StageCodec.fromPayloads(unleashed.stages.pack.StageOverride.formatOf(level),
                    LevelEntries.of(d));
            int[] n = st.tableCounts();
            int[] used = new int[Table.values().length];
            System.arraycopy(n, 0, used, 0, Math.min(n.length, used.length));
            return new Budget(used, true, !JavaStages.isMobile(level));
        } catch (RuntimeException | java.io.IOException e) {
            return NONE; // a stage the game can't make a level of: CHECK says why
        }
    }

    /** The last meter per editor: {document, history version, meter}. */
    private static final java.util.Map<Editor, Object[]> CACHE = new java.util.WeakHashMap<Editor, Object[]>();

    /**
     * The editor's document's meter, counted again only when the document changed (its history's
     * version) and no step is open (not in the middle of a brush stroke): cheap to call every frame.
     */
    public static Budget of(Editor ed) {
        if (ed == null) return NONE;
        Object[] c;
        synchronized (CACHE) {
            c = CACHE.get(ed);
        }
        StageDoc doc = ed.doc();
        int v = ed.history.version();
        if (c != null && (c[0] == doc && ((Integer) c[1]).intValue() == v || ed.history.inStep() && c[0] == doc)) return (Budget) c[2];
        Budget b = of(doc);
        synchronized (CACHE) {
            CACHE.put(ed, new Object[] {doc, Integer.valueOf(v), b});
        }
        return b;
    }
}
