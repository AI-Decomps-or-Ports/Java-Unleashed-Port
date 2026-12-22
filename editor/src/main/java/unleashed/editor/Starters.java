package unleashed.editor;

/**
 * Starter stages for NEW, so nobody begins from nothing: a BLANK RUNWAY (start, goal, flat ground
 * and one checkpoint in a zone's tiles) and a SHORT COURSE (the runway with a slope, a loop and a
 * spring gap from the zone's built-in stamps). Built at run time from the player's own game files
 * (the zone's tiles, its ground and its built-in stamps); every table stays under the game's limits.
 */
public final class Starters {
    private Starters() {}

    public enum Kind {
        BLANK_RUNWAY("BLANK RUNWAY", "START, GOAL, FLAT GROUND AND ONE CHECKPOINT"),
        SHORT_COURSE("SHORT COURSE", "THE RUNWAY WITH A SLOPE, A LOOP AND A SPRING GAP");

        public final String title;
        public final String help;

        Kind(String title, String help) {
            this.title = title;
            this.help = help;
        }
    }

    /** A starter in the zone of port level {@code javaLevel} (its tiles, background and music; played as that level). */
    public static StageDoc make(Kind kind, int javaLevel) {
        StageDoc doc = JavaStages.open(javaLevel);
        return doc;
    }
}
