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
        boolean pc = host == Host.PC;
        List<Card> out = new ArrayList<Card>();
        out.add(new Card("paint", "1 / 5  PAINT GROUND", Target.PAINT,
                pc ? "PICK A TILE IN THE PALETTE," : "PICK A TILE IN THE TRAY,",
                pc ? "THEN DRAG ON THE STAGE (B)." : "THEN DRAG ONE FINGER.",
                "A TILE BRINGS ITS OWN GROUND:",
                "THE CORNER MARK SAYS WHICH."));
        out.add(new Card("part", "2 / 5  PLACE A PART", Target.PARTS,
                pc ? "CHOOSE A PART, THEN CLICK" : "CHOOSE A PART, THEN TAP",
                "WHERE IT GOES. SPRINGS, RINGS,",
                "ENEMIES: ALL FROM YOUR GAME.",
                pc ? "RIGHT-CLICK A PART TO PIN IT." : "HOLD A PART TO PIN IT."));
        out.add(new Card("line", "3 / 5  SLOPES AND LOOPS", Target.LINE,
                "THE LINE TOOLS DRAW GROUND",
                "SONIC RUNS ON: A SLOPE, A",
                "CURVE OR A WHOLE LOOP.",
                "GIVE A LOOP A FLAT RUN-UP."));
        out.add(new Card("play", "4 / 5  PLAY IT", Target.PLAY,
                pc ? "PLAY (P) RUNS YOUR STAGE IN" : "PLAY RUNS YOUR STAGE IN",
                "THE GAME. NOTHING IS SAVED",
                "THERE. COME BACK AND YOU ARE",
                "WHERE YOU LEFT OFF."));
        out.add(new Card("save", "5 / 5  SAVE", Target.SAVE,
                pc ? "SAVE (CTRL+S) KEEPS YOUR STAGE" : "SAVE KEEPS YOUR STAGE",
                pc ? "IN THE STAGES FOLDER." : "IN THE APP'S STAGES FOLDER.",
                "THE .LEVEL HOLDS YOUR GAME'S",
                "ART: KEEP IT, DON'T SHARE IT."));
        return out;
    }

    /** The line under every card. */
    public static String footer(Host host) {
        return host == Host.PC ? "ENTER NEXT   ESC SKIP   HELP > TOUR AGAIN" : "TAP: NEXT   SKIP   ? TOUR AGAIN";
    }

    /** True if the tour was seen or skipped (in the editor's folder {@code editorDir}). */
    public static boolean seen(File editorDir) {
        return editorDir == null || new File(editorDir, SEEN_FILE).isFile();
    }

    /** Remembers that the tour was seen or skipped. */
    public static void markSeen(File editorDir) {
        if (editorDir == null) return;
        try {
            if (!editorDir.isDirectory() && !editorDir.mkdirs()) return;
            java.io.OutputStream out = new java.io.FileOutputStream(new File(editorDir, SEEN_FILE));
            try {
                out.write("seen\n".getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (java.io.IOException e) {
            // not remembered: the tour shows again next time
        }
    }

    /** Forgets it (the tour shows again on the next start). */
    public static void reset(File editorDir) {
        if (editorDir != null) new File(editorDir, SEEN_FILE).delete();
    }
}
