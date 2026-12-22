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

    /** From a physics run over the document's stage (builds it: not every frame). */
    public static Flow of(StageDoc doc) {
        int w = Math.max(0, doc.widthTiles() * doc.tile);
        Pace[] b = new Pace[(w + BIN_PX - 1) / BIN_PX];
        java.util.Arrays.fill(b, Pace.NONE);
        return new Flow(b, w, false);
    }

    /**
     * From a test-play trail: {@code points} are {x, y} stage px taken every {@code frameStep} frames,
     * in order (a death or a restart may jump; such jumps are not counted as speed).
     */
    public static Flow fromTrail(List<int[]> points, int frameStep, int widthPx) {
        Pace[] b = new Pace[(Math.max(0, widthPx) + BIN_PX - 1) / BIN_PX];
        java.util.Arrays.fill(b, Pace.NONE);
        return new Flow(b, widthPx, true);
    }
}
