package unleashed.port;

/**
 * The port's own sound effects (docs/EXTRAS.md), synthesized at run time: short chip-style blips,
 * sweeps and noise bursts made from square, triangle and noise oscillators, as 16-bit mono PCM.
 * Nothing here comes from any game's audio. One effect per {@link Extras} SFX_ value.
 *
 * <p>Each effect is a list of segments played one after another: a waveform, a start and end
 * frequency (swept exponentially), a length, a start and end volume, and an optional vibrato.
 * Every segment gets a 2 ms fade in and out so nothing clicks.
 */
public final class ChipSfx {
    private ChipSfx() {
    }

    /** Sample rate of the PCM (Hz). */
    public static final int SAMPLE_RATE = 22050;

    static final int SQUARE50 = 0, SQUARE25 = 1, SQUARE12 = 2, TRIANGLE = 3, NOISE = 4;

    /**
     * Segments: {waveform, start Hz, end Hz, ms, start volume %, end volume %, vibrato Hz,
     * vibrato depth % of the frequency}. Several segments with the same start time can be layered
     * by giving a negative length to all but the last (they then share its time).
     */
    private static final int[][][] EFFECTS = {
        // SFX_JUMP: a quick rising square sweep
        {{SQUARE25, 260, 820, 110, 70, 20, 0, 0}},
        // SFX_RING: two bright notes, the second ringing out
        {{SQUARE25, 1568, 1568, 45, 55, 50, 0, 0}, {SQUARE25, 2093, 2093, 190, 55, 0, 0, 0}},
        // SFX_RING_LOSS: falling, warbling blips
        {{SQUARE12, 2400, 700, 420, 60, 0, 28, 18}},
        // SFX_BOOST: a noise whoosh layered with a rising square
        {{NOISE, 900, 4200, -260, 55, 0, 0, 0}, {SQUARE50, 180, 980, 260, 35, 0, 0, 0}},
        // SFX_SPRING: a springy triangle sweep with vibrato
        {{TRIANGLE, 330, 1250, 240, 80, 10, 22, 12}},
        // SFX_HOMING_HIT: a low thump with a click
        {{NOISE, 3000, 600, -70, 70, 0, 0, 0}, {SQUARE50, 220, 70, 90, 70, 0, 0, 0}},
        // SFX_ENEMY: a pop and a crumble
        {{SQUARE50, 900, 240, 70, 60, 30, 0, 0}, {NOISE, 2600, 300, 190, 60, 0, 0, 0}},
        // SFX_ITEM: an arpeggio up (C6 E6 G6 C7)
        {{SQUARE25, 1047, 1047, 50, 50, 50, 0, 0}, {SQUARE25, 1319, 1319, 50, 50, 50, 0, 0},
            {SQUARE25, 1568, 1568, 50, 50, 50, 0, 0}, {SQUARE25, 2093, 2093, 150, 50, 0, 0, 0}},
        // SFX_HURT: a falling buzz
        {{SQUARE12, 700, 160, 260, 75, 0, 0, 0}},
        // SFX_SPIN_DASH: a revving rise
        {{SQUARE50, 160, 1100, 170, 45, 25, 40, 6}, {NOISE, 1500, 5000, 90, 40, 0, 0, 0}},
        // SFX_HOMING: a short dive
        {{SQUARE25, 1400, 520, 90, 55, 10, 0, 0}},
        // SFX_DEATH: a long fall with vibrato
        {{SQUARE50, 900, 70, 650, 70, 0, 9, 10}},
    };

    /**
     * The launcher's own menu sounds (unleashed.launcher.Ui SND_MOVE, SND_CHANGE, SND_OK, SND_BACK, SND_PLAY), in the
     * same form: short and quiet, as they play often.
     */
    private static final int[][][] MENU = {
        // move: a tick
        {{TRIANGLE, 1180, 1180, 26, 45, 10, 0, 0}},
        // change a setting: a small step up
        {{SQUARE25, 784, 784, 34, 30, 26, 0, 0}, {SQUARE25, 1047, 1047, 60, 30, 0, 0, 0}},
        // OK: two bright notes
        {{SQUARE25, 988, 988, 42, 34, 30, 0, 0}, {SQUARE25, 1319, 1319, 100, 34, 0, 0, 0}},
        // back: two notes down
        {{SQUARE25, 880, 880, 42, 32, 28, 0, 0}, {SQUARE25, 587, 587, 95, 32, 0, 0, 0}},
        // PLAY: a run up that ends in a long note
        {{SQUARE25, 784, 784, 52, 36, 32, 0, 0}, {SQUARE25, 988, 988, 52, 36, 32, 0, 0},
            {SQUARE25, 1175, 1175, 52, 36, 32, 0, 0}, {SQUARE25, 1568, 1568, 230, 38, 0, 0, 0}},
    };

    /** How many menu sounds there are ({@link #renderMenu}). */
    public static final int MENU_COUNT = MENU.length;

    /** Synthesizes menu sound {@code sound} as mono 16-bit PCM at {@link #SAMPLE_RATE}. */
    public static short[] renderMenu(int sound) {
        return render(MENU[sound], 100 + sound);
    }

    /** Length of effect {@code effect} in milliseconds. */
    public static int durationMs(int effect) {
        int ms = 0;
        for (int[] seg : EFFECTS[effect]) {
            if (seg[3] > 0) {
                ms += seg[3];
            }
        }
        return ms;
    }

    /** Length of effect {@code effect} in samples. */
    public static int lengthSamples(int effect) {
        return lengthSamples(EFFECTS[effect]);
    }

    private static int lengthSamples(int[][] segs) {
        int samples = 0;
        for (int[] seg : segs) {
            if (seg[3] > 0) {
                samples += seg[3] * SAMPLE_RATE / 1000;
            }
        }
        return samples;
    }

    /** Synthesizes effect {@code effect} (an Extras SFX_ value) as mono 16-bit PCM at {@link #SAMPLE_RATE}. */
    public static short[] render(int effect) {
        return render(EFFECTS[effect], effect);
    }

    private static short[] render(int[][] segs, int effect) {
        float[] mix = new float[lengthSamples(segs)];
        int pos = 0;
        long seed = 0x9E3779B97F4A7C15L ^ effect;
        int layerStart = -1;
        for (int[] seg : segs) {
            int ms = Math.abs(seg[3]);
            int n = ms * SAMPLE_RATE / 1000;
            int start = layerStart >= 0 ? layerStart : pos;
            seed = renderSegment(mix, start, n, seg, seed);
            if (seg[3] < 0) {
                layerStart = start; // the next segment shares this start
            } else {
                layerStart = -1;
                pos = start + n;
            }
        }
        short[] out = new short[mix.length];
        for (int i = 0; i < mix.length; i++) {
            float v = Math.max(-1f, Math.min(1f, mix[i]));
            out[i] = (short) Math.round(v * 32000f);
        }
        return out;
    }

    private static long renderSegment(float[] mix, int start, int n, int[] seg, long seed) {
        int wave = seg[0];
        double f0 = seg[1], f1 = seg[2];
        float v0 = seg[4] / 100f, v1 = seg[5] / 100f;
        double vibHz = seg[6], vibDepth = seg[7] / 100.0;
        int fade = Math.min(n / 2, SAMPLE_RATE * 2 / 1000);
        double phase = 0;
        float noise = 0, held = 0;
        double noiseAcc = 0;
        for (int i = 0; i < n && start + i < mix.length; i++) {
            double t = n <= 1 ? 0 : i / (double) (n - 1);
            double f = f0 * Math.pow(f1 / f0, t);
            if (vibHz > 0) {
                f *= 1 + vibDepth * Math.sin(2 * Math.PI * vibHz * i / SAMPLE_RATE);
            }
            phase += f / SAMPLE_RATE;
            phase -= Math.floor(phase);
            float s;
            switch (wave) {
                case SQUARE25: s = phase < 0.25 ? 1 : -1; break;
                case SQUARE12: s = phase < 0.125 ? 1 : -1; break;
                case TRIANGLE: s = (float) (phase < 0.5 ? 4 * phase - 1 : 3 - 4 * phase); break;
                case NOISE: {
                    // sample-and-hold noise at the segment's frequency, softened a little
                    noiseAcc += f / SAMPLE_RATE;
                    if (noiseAcc >= 1) {
                        noiseAcc -= Math.floor(noiseAcc);
                        seed = seed * 6364136223846793005L + 1442695040888963407L;
                        held = ((seed >>> 40) & 0xFFFF) / 32768f - 1f;
                    }
                    noise += (held - noise) * 0.5f;
                    s = noise;
                    break;
                }
                default: s = phase < 0.5 ? 1 : -1; break;
            }
            float vol = (float) (v0 + (v1 - v0) * t);
            if (i < fade) {
                vol *= i / (float) fade;
            } else if (i >= n - fade) {
                vol *= (n - 1 - i) / (float) fade;
            }
            mix[start + i] += s * vol * 0.5f;
        }
        return seed;
    }

    /** A WAV file (RIFF, PCM 16-bit mono) holding {@code pcm}. */
    public static byte[] toWav(short[] pcm) {
        int dataBytes = pcm.length * 2;
        byte[] b = new byte[44 + dataBytes];
        putAscii(b, 0, "RIFF");
        putInt(b, 4, 36 + dataBytes);
        putAscii(b, 8, "WAVE");
        putAscii(b, 12, "fmt ");
        putInt(b, 16, 16);
        putShort(b, 20, 1); // PCM
        putShort(b, 22, 1); // mono
        putInt(b, 24, SAMPLE_RATE);
        putInt(b, 28, SAMPLE_RATE * 2);
        putShort(b, 32, 2);
        putShort(b, 34, 16);
        putAscii(b, 36, "data");
        putInt(b, 40, dataBytes);
        for (int i = 0; i < pcm.length; i++) {
            putShort(b, 44 + i * 2, pcm[i]);
        }
        return b;
    }

    private static void putAscii(byte[] b, int at, String s) {
        for (int i = 0; i < s.length(); i++) {
            b[at + i] = (byte) s.charAt(i);
        }
    }

    private static void putInt(byte[] b, int at, int v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
        b[at + 2] = (byte) (v >> 16);
        b[at + 3] = (byte) (v >> 24);
    }

    private static void putShort(byte[] b, int at, int v) {
        b[at] = (byte) v;
        b[at + 1] = (byte) (v >> 8);
    }
}
