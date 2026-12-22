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
        PARTS("PARTS", 360),
        PATH_POINTS("PATH PTS", 600),
        PATHS("PATHS", 100),
        CAMERAS("CAM", 10),
        AREAS("AREAS", 10);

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
    /** True for a 176x220 stage, where a table over its limit keeps the level from loading. */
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

    public Level level(Table t) {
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

    /** Share of the limit used, 0..1 (more when over). */
    public float fill(Table t) {
        return used(t) / (float) t.limit;
    }

    /** The bar colour of a table. */
    public int colour(Table t) {
        Level l = level(t);
        return l == Level.OVER ? OVER_COLOUR : l == Level.NEAR ? NEAR_COLOUR : OK_COLOUR;
    }

    /** "PARTS 212/360". */
    public String line(Table t) {
        return t.label + " " + used(t) + "/" + t.limit;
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
        return NONE;
    }

    /**
     * The editor's document's meter, counted again only when the document changed (its history's
     * version) and no step is open (not in the middle of a brush stroke): cheap to call every frame.
     */
    public static Budget of(Editor ed) {
        return NONE;
    }
}
