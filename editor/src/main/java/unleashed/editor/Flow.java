package unleashed.editor;

import java.util.List;

/**
 * The flow strip under the minimap: the stage's width in bins of {@link #BIN_PX} px, each marked by
 * how Sonic moves there: fast, running, slow (platforming), stopped (blocked), or not reached. Made
 * from a run of the game's physics holding right from the start ({@link #of(StageDoc)}), or after a
 * test-play from the trail's speed ({@link #fromTrail}).
 */
public final class Flow {
    public enum Pace { NONE, STOP, SLOW, RUN, FAST }

    /** Width of one bin (stage px). */
    public static final int BIN_PX = 32;
    /** Strip colours (ARGB) of each pace, in {@link Pace} order (NONE is clear). */
    public static final int[] COLOURS = {0, 0xFFE4572E, 0xFFF2C14E, 0xFF2EC4B6, 0xFF7FE8DC};

    /** The pace of each bin, left to right. */
    public final Pace[] bins;
    /** The stage's width (px). */
    public final int widthPx;
    /** True if this came from a test-play trail (else from the physics run). */
    public final boolean fromTrail;

    Flow(Pace[] bins, int widthPx, boolean fromTrail) {
        this.bins = bins;
        this.widthPx = widthPx;
        this.fromTrail = fromTrail;
    }

    /** The pace at stage x. */
    public Pace at(int x) {
        if (bins.length == 0) return Pace.NONE;
        int i = Math.max(0, Math.min(bins.length - 1, x / BIN_PX));
        return bins[i];
    }

    public static int colour(Pace p) {
        return COLOURS[p.ordinal()];
    }

    /** Longest physics run (frames: 2.5 minutes). */
    public static final int RUN_FRAMES = 60 * 150;
    /** Pace thresholds: average px per frame in a bin. */
    static final float FAST = 6f, RUN = 3f, SLOW = 0.75f;
    /** A jump between two trail points longer than this per frame is a respawn, not speed. */
    static final float JUMP = 18f;

    /** From a physics run over the document's stage (builds it and runs it: not every frame, off the UI thread). */
    public static Flow of(StageDoc doc) {
        StageDoc.use(doc.variant);
        unleashed.advance.stage.Stage st = DocBuilder.build(doc);
        int w = st.width();
        if (st.first(unleashed.advance.stage.StageObject.Kind.PLAYER_START) == null) return empty(w, false);
        unleashed.advance.stage.PhysicsRunCheck.Result r = unleashed.advance.stage.PhysicsRunCheck.run(st, RUN_FRAMES, null, false);
        return make(r.trail, 4, w, false);
    }

    /**
     * From a test-play trail: {@code points} are {x, y} stage px taken every {@code frameStep} frames,
     * in order (a death or a restart may jump; such jumps are not counted as speed).
     */
    public static Flow fromTrail(List<int[]> points, int frameStep, int widthPx) {
        return make(points, frameStep, widthPx, true);
    }

    static Flow empty(int widthPx, boolean fromTrail) {
        Pace[] b = new Pace[(Math.max(0, widthPx) + BIN_PX - 1) / BIN_PX];
        java.util.Arrays.fill(b, Pace.NONE);
        return new Flow(b, Math.max(0, widthPx), fromTrail);
    }

    /** Each bin's pace from the average speed of the samples in it (time stuck in a bin pulls it down). */
    static Flow make(List<int[]> points, int frameStep, int widthPx, boolean fromTrail) {
        Flow f = empty(widthPx, fromTrail);
        int n = f.bins.length;
        if (n == 0 || points == null || points.size() < 2) return f;
        int step = Math.max(1, frameStep);
        double[] dist = new double[n];
        int[] samples = new int[n];
        for (int i = 1; i < points.size(); i++) {
            int[] a = points.get(i - 1), b = points.get(i);
            double d = Math.hypot(b[0] - a[0], b[1] - a[1]);
            if (d / step > JUMP) continue; // a respawn or a restart
            // every bin the step crosses (at speed one step can jump over a bin)
            int b0 = Math.max(0, Math.min(n - 1, Math.min(a[0], b[0]) / BIN_PX)), b1 = Math.max(0, Math.min(n - 1, Math.max(a[0], b[0]) / BIN_PX));
            for (int bin = b0; bin <= b1; bin++) {
                dist[bin] += d;
                samples[bin]++;
            }
        }
        for (int i = 0; i < n; i++) {
            if (samples[i] == 0) continue;
            float v = (float) (dist[i] / (samples[i] * (double) step));
            f.bins[i] = v >= FAST ? Pace.FAST : v >= RUN ? Pace.RUN : v >= SLOW ? Pace.SLOW : Pace.STOP;
        }
        return f;
    }

    /** Share of the reached bins at each pace, in {@link Pace} order (NONE: the share not reached), 0..1. */
    public float[] shares() {
        float[] out = new float[Pace.values().length];
        if (bins.length == 0) return out;
        for (Pace p : bins) out[p.ordinal()]++;
        for (int i = 0; i < out.length; i++) out[i] /= bins.length;
        return out;
    }
}
