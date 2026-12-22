package unleashed.editor;

import unleashed.advance.stage.GameVariant;

/**
 * The style change's sweep (Mario Maker's game-style change): when STYLE switches between CLASSIC and
 * MOBILE the stage doesn't change at once; for {@link #SWEEP_MS} a front runs across the visible view tile
 * column by tile column, the new style on its left, the old one on its right, with a bright edge and a few
 * sparkles on it and a short chime of our own. Only the picture waits: the style itself is set at
 * {@link #begin} (so editing goes on in the new style), and any input ({@link #finish}) ends the sweep at once.
 *
 * <p>The hosts keep the old picture (the stage drawn in the old style, before the switch) and draw it over the
 * part of the view the front hasn't reached. So it never stutters, the new style's pictures are made first
 * (the sweep is {@link #preparing()} until the host calls {@link #ready}); until then the old picture shows.
 * A switch during a sweep drops it and starts a new one from where the style then is.
 *
 * <p>The edge and the sparkles are our own plain pixel shapes in the launcher's colours, drawn at a whole-number
 * scale (nearest only, no fading); the front moves in whole tiles. Nothing here is game art or game sound.
 */
public final class StyleSweep {
    /** How long the front takes across the view. */
    public static final long SWEEP_MS = 520;

    private static final int IDLE = 0, PREPARING = 1, SWEEPING = 2;
    private int phase = IDLE;
    private long start;
    private int serial;
    private GameVariant from, to;

    /**
     * Switches the style to {@code to} ({@link StyleSwitch#setStyle}'s value: null = the stage's own art) at once,
     * and starts a sweep that waits for {@link #ready}. A sweep under way is dropped first (its style was set
     * already), so a second switch goes straight from there to its own target. Returns the sweep's number,
     * for {@link #ready}. The host keeps the old picture before calling this.
     */
    public int begin(GameVariant to) {
        from = StyleSwitch.style();
        this.to = to;
        StyleSwitch.setStyle(to);
        phase = PREPARING;
        return ++serial;
    }

    /**
     * The new style's pictures are made: sweep {@code n} starts now. False if that sweep isn't waiting any
     * more (input ended it, or another switch replaced it): nothing starts then.
     */
    public boolean ready(int n, long nowMs) {
        if (phase != PREPARING || n != serial) return false;
        phase = SWEEPING;
        start = nowMs;
        return true;
    }

    /** Any input (a tap, a key, a button): the sweep ends at once, the new style shown. True if one was on. */
    public boolean finish() {
        boolean was = phase != IDLE;
        phase = IDLE;
        return was;
    }

    /** True while the host must draw the sweep (preparing or under way); ends by itself after {@link #SWEEP_MS}. */
    public boolean active(long nowMs) {
        if (phase == SWEEPING && nowMs - start >= SWEEP_MS) phase = IDLE;
        return phase != IDLE;
    }

    /** True while the new style's pictures are being made (the old picture shows everywhere). */
    public boolean preparing() {
        return phase == PREPARING;
    }

    /** The current sweep's number (as {@link #begin} returned it). */
    public int serial() {
        return serial;
    }

    /** The style before the last switch and the style it switched to ({@link StyleSwitch#style()} values). */
    public GameVariant from() {
        return from;
    }

    public GameVariant to() {
        return to;
    }

    /** How far the sweep is: 0 while preparing, 0..1 under way, 1 once over. */
    public float progress(long nowMs) {
        if (!active(nowMs)) return 1;
        if (phase == PREPARING) return 0;
        return Math.max(0, Math.min(1, (nowMs - start) / (float) SWEEP_MS));
    }

    /**
     * Whole columns of {@code columns} the front has passed: 0 while preparing, all once over. Each column gets an
     * equal share of the time and the last one shows for a share before the sweep ends.
     */
    public int swept(long nowMs, int columns) {
        if (columns <= 0 || !active(nowMs)) return Math.max(0, columns);
        if (phase == PREPARING) return 0;
        long t = Math.max(0, nowMs - start);
        return (int) Math.min(columns, t * (columns + 1) / SWEEP_MS);
    }

    /**
     * The front in stage px for a view showing stage px [{@code left}, {@code right}) with tiles of {@code tile} px:
     * always on a tile's edge. Left of it the new style shows, from it on the old one. Before the sweep starts it
     * is at or left of {@code left}; once over at or right of {@code right}.
     */
    public int front(long nowMs, int left, int right, int tile) {
        int t = Math.max(1, tile);
        int c0 = Math.floorDiv(left, t), c1 = -Math.floorDiv(-right, t);
        return (c0 + swept(nowMs, Math.max(0, c1 - c0))) * t;
    }

    /** The column the front is at (for the sparkles' pattern, which changes each step). */
    public static int column(int frontPx, int tile) {
        return Math.floorDiv(frontPx, Math.max(1, tile));
    }

    // ------------------------------------------------------------------ our own pixel shapes

    /** The launcher's colours (unleashed.launcher.Ui): navy, yellow, light yellow, pale blue, and white. */
    static final int NAVY = 0xFF020662, YELLOW = 0xFFF8EA04, TEXT_Y = 0xFFFDF24C, PALE = 0xFFB4EDFF, WHITE = 0xFFFFFFFF;

    /** The front's edge, left to right, one colour a column of art pixels: centred on the front (2 left, 3 right). */
    public static final int[] EDGE = {NAVY, YELLOW, TEXT_Y, YELLOW, NAVY};
    /** Art pixels of {@link #EDGE} left of the front. */
    public static final int EDGE_LEFT = 2;

    /** The sparkles' size in art pixels (square). */
    public static final int SPARK = 7;

    private static int[] shape(String... rows) {
        int[] px = new int[SPARK * SPARK];
        for (int y = 0; y < SPARK; y++) {
            for (int x = 0; x < SPARK; x++) {
                char c = rows[y].charAt(x);
                px[x + y * SPARK] = c == 'W' ? WHITE : c == 'Y' ? YELLOW : c == 'P' ? PALE : c == 'N' ? NAVY : 0;
            }
        }
        return px;
    }

    /** The sparkles: a four-point star, a small one and a plus (0 = see-through); ARGB, {@link #SPARK} square. */
    static final int[][] SPARKS = {
        shape("...P...",
              "...Y...",
              "..YWY..",
              "PYWWWYP",
              "..YWY..",
              "...Y...",
              "...P..."),
        shape(".......",
              "...P...",
              "..PYP..",
              ".PYWYP.",
              "..PYP..",
              "...P...",
              "......."),
        shape(".......",
              ".......",
              "...Y...",
              "..YWY..",
              "...Y...",
              ".......",
              "......."),
    };

    /** Sparkle {@code kind}'s pixels (ARGB, 0 see-through), {@link #SPARK} x {@link #SPARK}. A copy. */
    public static int[] spark(int kind) {
        return SPARKS[Math.floorMod(kind, SPARKS.length)].clone();
    }

    /** Art pixels between two sparkles' slots along the edge. */
    public static final int SPARK_STEP = 22;

    /**
     * The sparkles along the front at column {@code column} on an edge {@code height} art pixels tall: {x, y, kind},
     * x and y the sparkle's top-left in art pixels from (front, top). One slot every {@link #SPARK_STEP} with a
     * little jitter, some slots empty; each sits just beside the edge (left or right of it, never on it, so it
     * shows over the stage), mostly the big star. The same column always gives the same sparkles, and the pattern
     * changes from one column to the next, so they twinkle as the front moves.
     */
    public static int[][] sparkles(int column, int height) {
        int slots = Math.max(0, height / SPARK_STEP + 1);
        int[][] out = new int[slots][];
        int n = 0;
        for (int i = 0; i < slots; i++) {
            int h = hash(column * 131 + i * 7919);
            if ((h & 3) == 0) continue; // a quarter of the slots: none
            int y = i * SPARK_STEP + (h >>> 4) % (SPARK_STEP - SPARK) - SPARK / 2;
            if (y < -SPARK / 2 || y > height - SPARK / 2 - 1) continue;
            int gap = (h >>> 13) % 3;
            int x = ((h >>> 12) & 1) == 0 ? -EDGE_LEFT - SPARK - gap : EDGE.length - EDGE_LEFT + gap;
            int k = (h >>> 20) % 10;
            out[n++] = new int[] {x, y, k < 5 ? 0 : k < 8 ? 1 : 2};
        }
        int[][] r = new int[n][];
        System.arraycopy(out, 0, r, 0, n);
        return r;
    }

    private static int hash(int v) {
        int h = v * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA77;
        h ^= h >>> 13;
        return h & 0x7FFFFFFF;
    }

    // ------------------------------------------------------------------ the chime

    /** The chime's sample rate (as {@link PlaceFeel#RATE}). */
    public static final int RATE = PlaceFeel.RATE;

    /**
     * The chime, our own: three quick rising square-wave notes (G5, C6, G6; 150 ms in all, the last one fading),
     * 16-bit signed mono PCM at {@link #RATE}, at {@code volume} percent of full (the launcher's effects volume).
     * Null at 0 %: nothing to play.
     */
    public static short[] chime(int volume) {
        int v = Math.max(0, Math.min(100, volume));
        if (v == 0) return null;
        double[] f = {784, 1046.5, 1568};
        int[] ms = {40, 40, 70};
        int total = 0;
        for (int m : ms) total += RATE * m / 1000;
        short[] out = new short[total];
        int at = 0;
        double phase = 0, amp = 4800 * v / 100.0;
        for (int k = 0; k < f.length; k++) {
            int n = RATE * ms[k] / 1000;
            for (int i = 0; i < n; i++) {
                phase += f[k] / RATE;
                double s = (phase % 1.0) < 0.5 ? 1 : -1;
                double env = k < f.length - 1 ? 1 : 1 - i / (double) n;
                // no click: the first 2 ms ramp in (the last note fades out)
                int edge = RATE * 2 / 1000;
                if (at + i < edge) env *= (at + i) / (double) edge;
                out[at + i] = (short) Math.round(s * amp * env);
            }
            at += n;
        }
        return out;
    }

    /** The chime as little-endian bytes (for Java Sound on the PC), or null at 0 %. */
    public static byte[] chimeBytes(int volume) {
        short[] s = chime(volume);
        if (s == null) return null;
        byte[] b = new byte[s.length * 2];
        for (int i = 0; i < s.length; i++) {
            b[2 * i] = (byte) s[i];
            b[2 * i + 1] = (byte) (s[i] >> 8);
        }
        return b;
    }
}
