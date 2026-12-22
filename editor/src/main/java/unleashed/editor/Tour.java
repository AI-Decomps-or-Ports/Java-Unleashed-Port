package unleashed.editor;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The short first-run tour with TOCK: five cards (paint ground, place a part, draw a slope / loop
 * line, PLAY, SAVE). Each card names the real button it points at ({@link Target}); the hosts draw
 * the card and highlight that button. Shown once (a small file in the editor's folder remembers it),
 * skippable, and again from HELP / "?".
 */
public final class Tour {
    private Tour() {}

    /** Which editor it is for (the words for mouse or touch). */
    public enum Host { PC, PHONE }

    /** The button a card points at. */
    public enum Target { PAINT, PARTS, LINE, PLAY, SAVE }

    /** One card. */
    public static final class Card {
        /** Stable id ("paint", "part", "line", "play", "save"). */
        public final String id;
        public final String title;
        /** The card's text, in lines that fit a narrow card. */
        public final String[] lines;
        public final Target target;

        Card(String id, String title, Target target, String... lines) {
            this.id = id;
            this.title = title;
            this.target = target;
            this.lines = lines;
        }
    }

    /** The file in the editor's folder that says the tour was seen. */
    public static final String SEEN_FILE = "tour-seen.txt";

    /** The cards, in order. */
    public static List<Card> cards(Host host) {
        return new ArrayList<Card>();
    }

    /** True if the tour was seen or skipped (in the editor's folder {@code editorDir}). */
    public static boolean seen(File editorDir) {
        return true;
    }

    /** Remembers that the tour was seen or skipped. */
    public static void markSeen(File editorDir) {
    }

    /** Forgets it (the tour shows again on the next start). */
    public static void reset(File editorDir) {
    }
}
