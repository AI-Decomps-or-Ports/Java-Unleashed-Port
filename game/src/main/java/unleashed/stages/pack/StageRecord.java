package unleashed.stages.pack;

import java.util.Arrays;

/**
 * One record of a stage's record list (docs/STAGE-FORMAT.md, "Records"): every object, enemy,
 * ring, player start, path point, trigger and camera region is one. In the file it is a word count
 * (u8) and that many little-endian s16 words:
 * <pre>
 * kind, id, x, y, activation, p0, p1, ...
 * </pre>
 * {@code x} and {@code y} are in the stage's build's pixels ({@link StageFormat#tileSize}). {@code id}
 * is what other records name it by (path links, trigger targets); ids need not be in order or
 * dense. {@code activation} is the record's activation word (for path records: the path or
 * segment flags). What the parameters mean depends on the kind ({@link RecordKinds}).
 *
 * <p>Words are 16 bits: values are kept as Java ints in -32768..32767 (an "unsigned" word such as
 * 0xFFFF reads as -1) and checked when the stage is saved.
 */
public final class StageRecord {
    /** Words before the parameters. */
    public static final int HEAD_WORDS = 5;

    public int kind, id, x, y, activation;
    /** The kind's parameters (p0, p1, ...); never null. */
    public int[] params;
    /**
     * Words this record had when it was shorter than {@link #HEAD_WORDS} (no stage of either jar has
     * one; kept so such a file saves back the same), otherwise -1.
     */
    int shortLength = -1;

    public StageRecord(int kind, int id, int x, int y, int activation, int... params) {
        this.kind = kind;
        this.id = id;
        this.x = x;
        this.y = y;
        this.activation = activation;
        this.params = params == null ? new int[0] : params.clone();
    }

    /** Parameter {@code i}, or 0 when the record has fewer. */
    public int param(int i) {
        return i >= 0 && i < params.length ? params[i] : 0;
    }

    /** Sets parameter {@code i}, growing the record with zeros when it has fewer. */
    public void setParam(int i, int value) {
        if (i >= params.length) {
            params = Arrays.copyOf(params, i + 1);
        }
        params[i] = value;
        shortLength = -1;
    }

    /** Word count in the file. */
    public int wordCount() {
        return shortLength >= 0 ? shortLength : HEAD_WORDS + params.length;
    }

    /** The record's words, as in the file. */
    public short[] words() {
        int n = wordCount();
        short[] w = new short[n];
        int[] all = new int[HEAD_WORDS + params.length];
        all[0] = kind;
        all[1] = id;
        all[2] = x;
        all[3] = y;
        all[4] = activation;
        System.arraycopy(params, 0, all, HEAD_WORDS, params.length);
        for (int i = 0; i < n; i++) {
            w[i] = (short) all[i];
        }
        return w;
    }

    /** A record from its words (as in the file). */
    public static StageRecord fromWords(short[] w) {
        int[] head = new int[HEAD_WORDS];
        for (int i = 0; i < Math.min(HEAD_WORDS, w.length); i++) {
            head[i] = w[i];
        }
        int[] params = new int[Math.max(0, w.length - HEAD_WORDS)];
        for (int i = 0; i < params.length; i++) {
            params[i] = w[HEAD_WORDS + i];
        }
        StageRecord r = new StageRecord(head[0], head[1], head[2], head[3], head[4], params);
        if (w.length < HEAD_WORDS) {
            r.shortLength = w.length;
        }
        return r;
    }

    /** A deep copy. */
    public StageRecord copy() {
        StageRecord r = new StageRecord(kind, id, x, y, activation, params);
        r.shortLength = shortLength;
        return r;
    }

    /** Problems that keep this record from being saved (values out of 16 bits, too many words), or null. */
    String problem() {
        // -32768..65535: a word written from 40000 reads back as -25536 (the same bits)
        int[] head = {kind, id, x, y, activation};
        for (int v : head) {
            if (v < Short.MIN_VALUE || v > 0xFFFF) {
                return "a value (" + v + ") does not fit a 16-bit word";
            }
        }
        for (int v : params) {
            if (v < Short.MIN_VALUE || v > 0xFFFF) {
                return "a parameter (" + v + ") does not fit a 16-bit word";
            }
        }
        if (wordCount() > 255) {
            return wordCount() + " words (at most 255)";
        }
        return null;
    }

    @Override
    public String toString() {
        return RecordKinds.name(kind) + " #" + id + " at " + x + "," + y + " act " + activation + " p" + Arrays.toString(params);
    }
}
