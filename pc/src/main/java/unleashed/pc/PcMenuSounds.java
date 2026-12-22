package unleashed.pc;

import java.util.concurrent.ArrayBlockingQueue;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import unleashed.port.ChipSfx;

/**
 * The launcher's menu sounds (LAUNCHER SOUND): the port's own chip sounds ({@link ChipSfx#renderMenu}). A thread
 * waits for a sound, plays it on an audio line, and closes the line after a quiet moment, so the launcher holds no
 * sound output while nothing plays (or while the game runs). A newer sound cuts an older one short.
 */
final class PcMenuSounds implements Runnable {
    private static final int CHUNK = 256;
    private static final long IDLE_MS = 3000;

    private final short[][] samples = new short[ChipSfx.MENU_COUNT][];
    private final ArrayBlockingQueue<int[]> next = new ArrayBlockingQueue<>(1);
    private Thread thread;
    private volatile boolean broken;

    /** Plays menu sound {@code sound} (Ui.SND_*) at {@code volumePercent} (EFFECTS VOLUME). Returns at once. */
    synchronized void play(int sound, int volumePercent) {
        if (broken || sound < 0 || sound >= samples.length || volumePercent <= 0) return;
        next.clear();
        next.offer(new int[] {sound, Math.min(100, volumePercent)});
        if (thread == null) {
            thread = new Thread(this, "menu-sounds");
            thread.setDaemon(true);
            thread.start();
        }
    }

    @Override
    public void run() {
        SourceDataLine line = null;
        byte[] out = new byte[CHUNK * 2];
        try {
            while (true) {
                int[] now = next.poll(IDLE_MS, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (now == null) {
                    if (line != null) line.close();
                    line = null;
                    now = next.take();
                }
                if (line == null) {
                    AudioFormat f = new AudioFormat(ChipSfx.SAMPLE_RATE, 16, 1, true, false);
                    line = AudioSystem.getSourceDataLine(f);
                    line.open(f, CHUNK * 2 * 4);
                    line.start();
                }
                if (samples[now[0]] == null) samples[now[0]] = ChipSfx.renderMenu(now[0]);
                short[] s = samples[now[0]];
                float v = now[1] / 100f * 0.7f;
                for (int at = 0; at < s.length && next.isEmpty(); at += CHUNK) {
                    for (int i = 0; i < CHUNK; i++) {
                        int x = at + i < s.length && !PcAudio.muted() ? Math.round(s[at + i] * v) : 0;
                        out[2 * i] = (byte) x;
                        out[2 * i + 1] = (byte) (x >> 8);
                    }
                    line.write(out, 0, out.length);
                }
            }
        } catch (Exception | LinkageError e) {
            broken = true; // no sound output: the launcher stays quiet
            System.err.println("menu sounds: no audio line (" + e + ")");
            if (line != null) line.close();
        }
    }
}
