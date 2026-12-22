package unleashed.pc;

import java.util.ArrayList;
import java.util.List;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import unleashed.port.ChipSfx;
import unleashed.port.Extras;

/**
 * The port's own sound effects (EXTRAS, docs/EXTRAS.md) on a PC: {@link ChipSfx} synthesizes them
 * once, and a small mixer thread plays them over the music through one audio line. {@link #play}
 * only queues (the game calls it on its own thread). Without a sound device it is not started.
 */
final class PcSfx implements Extras.Sounds, Runnable {
    private static final int RATE = ChipSfx.SAMPLE_RATE, CHUNK = 512;

    private final short[][] samples = new short[Extras.SFX_COUNT][];
    private final long[] lastPlayed = new long[Extras.SFX_COUNT];
    private volatile float volume;
    private final SourceDataLine line;
    /** Playing effects: {effect, position}. */
    private final List<int[]> voices = new ArrayList<>();

    private PcSfx(SourceDataLine line, int volumePercent) {
        this.line = line;
        this.volume = Math.max(0f, Math.min(1f, volumePercent / 100f)) * 0.8f;
        for (int i = 0; i < samples.length; i++) samples[i] = ChipSfx.render(i);
    }

    /** The effects volume changed (SETTINGS IN GAME): what plays next takes it. */
    void setVolume(int volumePercent) {
        volume = Math.max(0f, Math.min(1f, volumePercent / 100f)) * 0.8f;
    }

    /** Starts the effects (when the extra is on) and hands them to the game; null without sound. */
    static PcSfx startIfWanted(boolean on, int volumePercent) {
        if (!on) return null;
        try {
            AudioFormat f = new AudioFormat(RATE, 16, 1, true, false);
            SourceDataLine line = AudioSystem.getSourceDataLine(f);
            line.open(f, CHUNK * 2 * 4);
            line.start();
            PcSfx s = new PcSfx(line, volumePercent);
            Thread t = new Thread(s, "sfx");
            t.setDaemon(true);
            t.start();
            Extras.sounds = s;
            return s;
        } catch (Exception | LinkageError e) {
            System.err.println("sound effects: no audio line (" + e + ")");
            return null;
        }
    }

    @Override
    public void play(int effect) {
        long now = System.nanoTime();
        synchronized (voices) {
            if (now - lastPlayed[effect] < 40_000_000L) return; // the same effect at most every 40 ms
            lastPlayed[effect] = now;
            voices.add(new int[] {effect, 0});
        }
    }

    @Override
    public void run() {
        byte[] out = new byte[CHUNK * 2];
        float[] mix = new float[CHUNK];
        while (true) {
            java.util.Arrays.fill(mix, 0);
            synchronized (voices) {
                for (int v = voices.size() - 1; v >= 0; v--) {
                    int[] voice = voices.get(v);
                    short[] s = samples[voice[0]];
                    int n = Math.min(CHUNK, s.length - voice[1]);
                    for (int i = 0; i < n; i++) mix[i] += s[voice[1] + i];
                    voice[1] += n;
                    if (voice[1] >= s.length) voices.remove(v);
                }
            }
            for (int i = 0; i < CHUNK; i++) {
                int x = PcAudio.muted() ? 0 : Math.max(-32768, Math.min(32767, Math.round(mix[i] * volume)));
                out[2 * i] = (byte) x;
                out[2 * i + 1] = (byte) (x >> 8);
            }
            line.write(out, 0, out.length); // blocks while the line is full: paces the loop
        }
    }
}
