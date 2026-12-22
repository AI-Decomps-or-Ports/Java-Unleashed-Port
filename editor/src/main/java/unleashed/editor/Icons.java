package unleashed.editor;

/**
 * Our own 12 x 12 pixel tool icons (drawn here as text, like {@link Mascot}'s plain pixels; not taken
 * from any editor or game, and no character in them). ARGB pixels, 0 = clear; hosts scale them by a
 * whole number with nearest-neighbour only.
 */
public final class Icons {
    private Icons() {}

    /** The picture's size in pixels (square). */
    public static final int SIZE = 12;

    public enum Icon {
        BRUSH, ERASER, BUCKET, BOX, PART, RING, LINE, CURVE, LOOP, POINTS, STAMP, PLAY, CHECK,
        UNDO, REDO, SAVE, OPEN, PIN, HISTORY, HELP, TRAIL, FIND
    }

    /** Colours by letter: TOCK's palette (Mascot) plus yellow and grey. */
    static int colour(char c) {
        switch (c) {
            case 'k': return Mascot.OUTLINE;
            case 't': return Mascot.BODY;
            case 'l': return Mascot.BODY_LIGHT;
            case 'd': return Mascot.BODY_DARK;
            case 'w': return Mascot.DIAL;
            case 'r': return Mascot.HAND;
            case 'y': return 0xFFF2C14E;
            case 'g': return 0xFF8A94A6;
            default: return 0;
        }
    }

    /** The pictures, in {@link Icon} order: 12 rows of 12 letters ('.' clear). */
    private static final String[][] ART = {
        // BRUSH
        {".........kk.", "........kyyk", ".......kyyk.", "......kyyk..", ".....kyyk...", "....kkkk....",
         "...kwwwk....", "..kttttk....", ".ktttdk.....", ".kttdk......", "ktddk.......", "kkkk........"},
        // ERASER
        {"............", ".....kkkkk..", "....krrrrrk.", "...krrrrrrk.", "..kwkrrrrk..", ".kwwwkrrk...",
         "kwwwwwkk....", "kwwwwwk.....", ".kwwwk......", "..kkk.......", "......kkkkk.", "............"},
        // BUCKET
        {"............", ".kkkkkkkk...", ".kwwwwwwk...", ".kggggggk...", ".kggggggk.t.", ".kggggggk.t.",
         "..kggggk.ttt", "..kggggk.ttt", "..kggggk..t.", "..kkkkkk....", "............", "............"},
        // BOX
        {"kkk.kkkk.kkk", "k..........k", "k..........k", "............", "k..........k", "k..........k",
         "k..........k", "k..........k", "............", "k..........k", "k..........k", "kkk.kkkk.kkk"},
        // PART
        {"............", "..kkkkkkkk..", ".kllllllllk.", ".ktttkktttk.", ".ktttkktttk.", ".kkkkkkkkkk.",
         ".kkkkkkkkkk.", ".ktttkktttk.", ".ktttkktttk.", ".kddddddddk.", "..kkkkkkkk..", "............"},
        // RING
        {"............", "....kkkk....", "...kyyyyk...", "..kyykkyyk..", ".kyyk..kyyk.", ".kyk....kyk.",
         ".kyk....kyk.", ".kyyk..kyyk.", "..kyykkyyk..", "...kyyyyk...", "....kkkk....", "............"},
        // LINE
        {"............", "..........kk", ".........kwk", "........tkk.", ".......tt...", "......tt....",
         ".....tt.....", "....tt......", "...tt.......", ".kkt........", ".kwk........", ".kk........."},
        // CURVE
        {"............", ".........kk.", ".........kwk", "........tkk.", ".......tt...", "......t.....",
         ".....t......", "....t.......", "...t........", "..t.........", "kkt.........", "kwk........."},
        // LOOP
        {"............", "....tttt....", "...t....t...", "..t......t..", "..t......t..", "..t......t..",
         "..t......t..", "...t....t...", "....t..t....", "kkttttttttkk", "kwk......kwk", "kk........kk"},
        // POINTS
        {"............", ".........kkk", ".........kwk", ".........kkk", ".....t..t...", "....kkkt....",
         "....kwk.....", "...tkkk.....", "..t.........", "kkk.........", "kwk.........", "kkk........."},
        // STAMP
        {"............", "....kkkk....", "....kddk....", "....kddk....", "....kddk....", "..kkkkkkkk..",
         ".kttttttttk.", ".kddddddddk.", ".kkkkkkkkkk.", "............", ".rrrrrrrrrr.", "............"},
        // PLAY
        {"............", "..kk........", "..ktkk......", "..ktttkk....", "..kttttlkk..", "..ktttttllk.",
         "..ktttttllk.", "..kttttlkk..", "..ktttkk....", "..ktkk......", "..kk........", "............"},
        // CHECK
        {"............", "..........kk", ".........ktk", "........ktk.", ".kk....ktk..", "ktk...ktk...",
         ".ktk.ktk....", "..ktkttk....", "...kttk.....", "....kk......", "............", "............"},
        // UNDO
        {"............", "...k........", "..kt........", ".kttttttk...", "kttttttttk..", ".ktk....ktk.",
         "..kk.....kt.", "..........kt", "..........kt", ".........ktk", ".....kkkkk..", "............"},
        // REDO
        {"............", "........k...", "........tk..", "...ktttttttk", "..ktttttttt.", ".ktk....ktk.",
         ".tk.....kk..", "tk..........", "tk..........", "ktk.........", "..kkkkk.....", "............"},
        // SAVE
        {"............", ".....kk.....", ".....tt.....", ".....tt.....", ".....tt.....", "..kttttttk..",
         "...kttttk...", "....kttk....", ".k...kk...k.", ".k........k.", ".kkkkkkkkkk.", "............"},
        // OPEN
        {"............", ".kkkk.......", ".kyyyk......", ".kyyyykkkkk.", ".kyyyyyyyyk.", ".kkkkkkkkkkk",
         ".kyyyyyyyyyk", ".kyyyyyyyyk.", ".kyyyyyyyyk.", ".kyyyyyyyk..", ".kkkkkkkkk..", "............"},
        // PIN
        {"............", "...kkkkkk...", "...krrrrk...", "....krrk....", "....krrk....", "..kkrrrrkk..",
         ".krrrrrrrrk.", "..kkkkkkkk..", ".....kk.....", ".....gg.....", ".....g......", "............"},
        // HISTORY
        {"............", "....kkkk....", "..kkwwwwkk..", ".kwwwrwwwwk.", ".kwwwrwwwwk.", "kwwwwrwwwwwk",
         "kwwwwkrrrwwk", "kwwwwwwwwwwk", ".kwwwwwwwwk.", ".kwwwwwwwwk.", "..kkwwwwkk..", "....kkkk...."},
        // HELP
        {"............", "...kkkkkk...", "..kttttttk..", "..ktk..ktk..", ".......ktk..", ".....kttk...",
         "....kttk....", "....ktk.....", "....kkk.....", "....ktk.....", "....kkk.....", "............"},
        // TRAIL
        {"............", "............", "..........kk", ".........kwk", ".......t.kk.", ".....t......",
         "....t.......", "............", "..t.........", ".t..........", "kk..........", "kk.........."},
        // FIND
        {"............", "..kkkk......", ".kwwwwk.....", "kwwllwwk....", "kwlwwwwk....", "kwwwwwwk....",
         "kwwwwwwk....", ".kwwwwkk....", "..kkkkktk...", ".......kttk.", "........kttk", ".........kk."},
    };

    /** The icon in its own colours. */
    public static int[] pixels(Icon icon) {
        String[] rows = ART[icon.ordinal()];
        int[] px = new int[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) px[x + y * SIZE] = colour(rows[y].charAt(x));
        }
        return px;
    }

    /** The icon in one colour ({@code argb}) for a plain button: the white fills are left clear (they'd make a blob). */
    public static int[] mono(Icon icon, int argb) {
        String[] rows = ART[icon.ordinal()];
        int[] px = new int[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                char c = rows[y].charAt(x);
                px[x + y * SIZE] = c == '.' || c == 'w' ? 0 : argb;
            }
        }
        return px;
    }

    /** The largest whole-number scale at which an icon fits {@code box} screen px (at least 1). */
    public static int scaleFor(int box) {
        return Math.max(1, box / SIZE);
    }
}
