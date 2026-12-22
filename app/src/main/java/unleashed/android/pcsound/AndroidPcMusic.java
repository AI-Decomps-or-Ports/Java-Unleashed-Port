package unleashed.android.pcsound;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Process;
import android.util.Log;
import java.io.File;

/**
 * Plays {@link PcMusicSynth} (MUSIC SOUND: PC) with an AudioTrack on its own thread. The first time it
 * makes Gervill's soundbank (a few seconds; kept in the cache), so the music starts a moment late that
 * once. {@link #suspend} stops the audio, and with it the music's clock, so the sounds pause where
 * they are; {@link #resume} goes on.
 */
public final class AndroidPcMusic implements Runnable {
    private static final String TAG = "UnleashedPcMusic";

    public final PcMusicSynth synth = new PcMusicSynth();
    private final File cacheDir;
    private final Thread thread;
    private volatile boolean running = true;
    private boolean suspended; // guarded by this

    public AndroidPcMusic(File cacheDir) {
        this.cacheDir = cacheDir;
        thread = new Thread(this, "pc-music");
        thread.setDaemon(true);
        thread.start();
    }

    public synchronized void suspend() {
        suspended = true;
    }

    public synchronized void resume() {
        suspended = false;
        notifyAll();
    }

    /** Stops the thread and frees the synthesizer (the screen is closing). */
    public void shutdown() {
        running = false;
        resume();
        thread.interrupt();
    }

    @Override
    public void run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        AudioTrack track = null;
        try {
            synth.open(PcMusicSynth.pcSoundbank(cacheDir));
            int min = AudioTrack.getMinBufferSize(PcMusicSynth.RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            int size = Math.max(min, PcMusicSynth.BLOCK_BYTES * 16); // about 90 ms
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(PcMusicSynth.RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(size)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            track.play();
            byte[] buf = new byte[PcMusicSynth.BLOCK_BYTES];
            while (running) {
                synchronized (this) {
                    if (suspended) {
                        track.pause();
                        while (suspended && running) wait();
                        if (!running) break;
                        track.play();
                    }
                }
                if (!synth.render(buf)) break;
                track.write(buf, 0, buf.length);
            }
        } catch (InterruptedException e) {
            // closing
        } catch (Exception | LinkageError e) {
            Log.w(TAG, "PC music sound stopped", e);
        } finally {
            if (track != null) {
                try {
                    track.stop();
                } catch (IllegalStateException ignored) {
                    // not playing
                }
                track.release();
            }
            synth.close();
        }
    }
}
