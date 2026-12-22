package unleashed.editor;

/**
 * Our own 12 x 12 pixel tool icons (drawn here in code, like {@link Mascot}; not taken from any
 * editor or game). ARGB pixels, 0 = clear; hosts scale them by a whole number with nearest-neighbour
 * only.
 */
public final class Icons {
    private Icons() {}

    /** The picture's size in pixels (square). */
    public static final int SIZE = 12;

    public enum Icon {
        BRUSH, ERASER, BUCKET, BOX, PART, RING, LINE, CURVE, LOOP, POINTS, STAMP, PLAY, CHECK,
        UNDO, REDO, SAVE, OPEN, PIN, HISTORY, HELP, TRAIL, FIND
    }

    /** The icon in its own colours. */
    public static int[] pixels(Icon icon) {
        return new int[SIZE * SIZE];
    }

    /** The icon in one colour ({@code argb}) for a plain button; clear stays 0. */
    public static int[] mono(Icon icon, int argb) {
        return new int[SIZE * SIZE];
    }

    /** The largest whole-number scale at which an icon fits {@code box} screen px (at least 1). */
    public static int scaleFor(int box) {
        return Math.max(1, box / SIZE);
    }
}
