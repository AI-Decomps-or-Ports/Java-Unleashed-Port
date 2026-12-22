package unleashed.editor;

/**
 * The undo mascot: an original, abstract little shape of our own ("TOCK": a rounded block with a
 * dial for a face and two stubby feet). It is not a character from any game and looks like none:
 * no animal, no face apart from the dial, nothing taken from Nintendo's or SEGA's characters. It
 * hops in when you undo or redo, its dial hand winds back (undo) or forward (redo), and it shakes
 * when there is nothing to undo. Drawn from plain pixels at {@link #SIZE} px; hosts scale it by a
 * whole number with nearest-neighbour only (no smoothing).
 */
public final class Mascot {
    private Mascot() {}

    /** The picture's size in pixels (square). */
    public static final int SIZE = 24;
    /** How long it stays after an undo or redo. */
    public static final long SHOW_MS = 1400;

    static final int OUTLINE = 0xFF101828, BODY = 0xFF2EC4B6, BODY_LIGHT = 0xFF7FE8DC, BODY_DARK = 0xFF1B8A80, DIAL = 0xFFF4F1E8,
            HAND = 0xFFE4572E, PIN = 0xFF101828, FOOT = 0xFF1B8A80;

    /** The pose for an undo (-1), a redo (+1) or nothing to do (0), {@code t} ms after it. */
    public static int[] frame(int direction, long t) {
        int[] px = new int[SIZE * SIZE];
        // hop in: up 3 px and back over the first 240 ms; shake: +-1 px for "nothing"
        int hop = t < 240 ? (int) Math.round(Math.sin(Math.PI * t / 240.0) * 3) : 0;
        int shake = direction == 0 && t < 480 ? ((t / 60) % 2 == 0 ? -1 : 1) : 0;
        int ox = shake, oy = -hop;
        // body: a rounded block 18 x 16 at (3, 3)
        int bx = 3 + ox, by = 3 + oy, bw = 18, bh = 16;
        for (int y = 0; y < bh; y++) {
            for (int x = 0; x < bw; x++) {
                boolean xEnd = x == 0 || x == bw - 1, yEnd = y == 0 || y == bh - 1;
                if (xEnd && yEnd) continue; // rounded corners
                boolean innerCorner = (x == 1 || x == bw - 2) && (y == 1 || y == bh - 2);
                boolean edge = xEnd || yEnd || innerCorner;
                int c = edge ? OUTLINE : y < 3 ? BODY_LIGHT : y >= bh - 3 ? BODY_DARK : BODY;
                set(px, bx + x, by + y, c);
            }
        }
        // two stubby feet
        for (int fx : new int[] {6, 14}) {
            for (int y = 0; y < 3; y++) {
                for (int x = 0; x < 4; x++) set(px, fx + x + ox, by + bh + y - (direction != 0 && hop > 1 && y == 2 ? 1 : 0), y == 2 || x == 0 || x == 3 ? OUTLINE : FOOT);
            }
        }
        // the dial: a circle of radius 5 in the block's middle
        int cx = bx + 9, cy = by + 8;
        for (int y = -6; y <= 6; y++) {
            for (int x = -6; x <= 6; x++) {
                int d = x * x + y * y;
                if (d <= 25) set(px, cx + x, cy + y, DIAL);
                else if (d <= 36) set(px, cx + x, cy + y, OUTLINE);
            }
        }
        // the hand: winds back (undo) or forward (redo) one full turn in 600 ms, then rests at 12
        double turn = t < 600 ? t / 600.0 : 0;
        double a = -Math.PI / 2 + (direction < 0 ? -1 : 1) * turn * 2 * Math.PI;
        for (int r = 0; r <= 4; r++) set(px, cx + (int) Math.round(Math.cos(a) * r), cy + (int) Math.round(Math.sin(a) * r), HAND);
        set(px, cx, cy, PIN);
        // a small arrow over its head the way it went (none for "nothing")
        if (direction != 0 && t < 900) {
            int ay = 1 + oy, ax = direction < 0 ? 5 + ox : 18 + ox, dir = direction < 0 ? -1 : 1;
            for (int i = 0; i < 6; i++) set(px, ax - dir * i, ay + 1, HAND);
            set(px, ax - dir, ay, HAND);
            set(px, ax - dir, ay + 2, HAND);
        }
        return px;
    }

    private static void set(int[] px, int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < SIZE && y < SIZE) px[x + y * SIZE] = c;
    }

    /** The largest whole-number scale at which the mascot fits {@code box} screen px (at least 1). */
    public static int scaleFor(int box) {
        return Math.max(1, box / SIZE);
    }
}
