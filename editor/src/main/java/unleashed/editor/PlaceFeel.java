package unleashed.editor;

/**
 * PLACE FEEL (Mario Maker's side of the BUILD view): a part that is put down pops in with a short squash and
 * a blip. The squash is a few fixed steps of size, drawn with nearest-neighbour only (never smoothed); the
 * blip is our own sound, synthesized here (a short square-wave chirp, no recording), and can be muted.
 */
public final class PlaceFeel {
    private PlaceFeel() {}

    /** How long the pop lasts. */
    public static final long POP_MS = 180;

    /** The blip on (the editors keep the choice in their settings). */
    public static volatile boolean sound = true;

    /**
     * The squash at {@code ms} after the part was put: {width, height} as eighths of its size (8 = its own
     * size), in fixed steps: wide and flat, then tall and thin, then its own size. Null once it's over.
     */
    public static int[] squash(long ms) {
        if (ms < 0 || ms >= POP_MS) return null;
        if (ms < 60) return new int[] {10, 6};
        if (ms < 120) return new int[] {7, 9};
        return new int[] {8, 8};
    }

    /** The pixels of a picture of w x h scaled to the squash (nearest-neighbour: every pixel is a source pixel), anchored at its bottom middle. */
    public static int[] squashed(int[] px, int w, int h, int[] sq, int[] outSize) {
        int nw = Math.max(1, w * sq[0] / 8), nh = Math.max(1, h * sq[1] / 8);
        int[] out = new int[nw * nh];
        for (int y = 0; y < nh; y++) {
            int sy = y * h / nh;
            for (int x = 0; x < nw; x++) out[x + y * nw] = px[(x * w / nw) + sy * w];
        }
        outSize[0] = nw;
        outSize[1] = nh;
        return out;
    }

    /** The blip's sample rate. */
    public static final int RATE = 22050;

    /** The blip: 16-bit signed mono PCM at {@link #RATE}, a 70 ms square-wave chirp from 660 to 1320 Hz, fading out. */
    public static short[] blip() {
        int n = RATE * 70 / 1000;
        short[] out = new short[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n, f = 660 + 660 * t;
            phase += f / RATE;
            double v = (phase % 1.0) < 0.5 ? 1 : -1;
            out[i] = (short) (v * 5000 * (1 - t));
        }
        return out;
    }

    /** The blip as little-endian bytes (for Java Sound on the PC). */
    public static byte[] blipBytes() {
        short[] s = blip();
        byte[] b = new byte[s.length * 2];
        for (int i = 0; i < s.length; i++) {
            b[2 * i] = (byte) s[i];
            b[2 * i + 1] = (byte) (s[i] >> 8);
        }
        return b;
    }
}
