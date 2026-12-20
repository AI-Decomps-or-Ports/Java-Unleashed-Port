package unleashed.android;

import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.util.Log;

import java.io.File;

import unleashed.port.SoundPlayer;

/**
 * One of the game's sounds (MIDI) played with android.media.MediaPlayer.
 *
 * <p>The game's calls (from its own thread, in any order: start after close, stop before start,
 * ...) only record what the game wants and post {@link #apply} to the {@link AudioEngine}'s thread,
 * which owns the MediaPlayer and makes it match. {@link #isPlaying} answers at once from that state
 * and turns false when a sound ends by itself, as the game polls it (Player.getState).
 */
final class MidiSoundPlayer implements SoundPlayer, MediaPlayer.OnCompletionListener, MediaPlayer.OnErrorListener {
    private static final String TAG = "UnleashedAudio";

    private final AudioEngine engine;
    private final byte[] data;
    private final String extension;

    // What the game wants (guarded by this).
    private boolean wantPlaying;
    private int loopCount = 1;
    private int volume = 100;
    private boolean closed;
    /** Bumped by every start/stop, so a sound's end doesn't undo a start that came after it. */
    private int commandSeq;
    /** True from start() until stop(), close() or the sound's natural end. */
    private volatile boolean playing;

    // Audio thread only.
    private MediaPlayer mp;
    private boolean failed;
    private boolean released;
    private int playSeq = -1;
    /** Plays still to go for a loop count above 1 (MediaPlayer only loops forever or not at all). */
    private int remainingPlays;

    MidiSoundPlayer(AudioEngine engine, byte[] data, String mimeType) {
        this.engine = engine;
        this.data = data == null ? new byte[0] : data.clone();
        this.extension = mimeType != null && mimeType.contains("wav") ? ".wav"
                : mimeType != null && (mimeType.contains("mpeg") || mimeType.contains("mp3")) ? ".mp3"
                : mimeType != null && mimeType.contains("amr") ? ".amr" : ".mid";
        engine.register(this);
    }

    @Override
    public void prefetch() {
        engine.post(this::ensurePrepared);
    }

    @Override
    public void start() {
        synchronized (this) {
            if (closed) {
                return;
            }
            wantPlaying = true;
            playing = true;
            commandSeq++;
        }
        engine.post(this::apply);
    }

    @Override
    public void stop() {
        synchronized (this) {
            if (closed) {
                return;
            }
            wantPlaying = false;
            playing = false;
            commandSeq++;
        }
        engine.post(this::apply);
    }

    @Override
    public void close() {
        synchronized (this) {
            if (closed) {
                return;
            }
            closed = true;
            wantPlaying = false;
            playing = false;
        }
        engine.unregister(this);
        engine.post(this::apply);
    }

    @Override
    public void setLoopCount(int count) {
        synchronized (this) {
            loopCount = count == 0 ? 1 : count;
        }
        engine.post(this::apply);
    }

    @Override
    public void setVolume(int level) {
        synchronized (this) {
            volume = Math.max(0, Math.min(100, level));
        }
        engine.post(this::apply);
    }

    @Override
    public boolean isPlaying() {
        return playing;
    }

    // ---- Audio thread ----

    /** Makes the MediaPlayer match what the game wants. Audio thread. */
    void apply() {
        boolean want;
        int loops;
        int vol;
        boolean isClosed;
        int seq;
        synchronized (this) {
            want = wantPlaying;
            loops = loopCount;
            vol = volume;
            isClosed = closed;
            seq = commandSeq;
        }
        if (isClosed) {
            release();
            return;
        }
        if (!ensurePrepared()) {
            synchronized (this) {
                playing = false;
            }
            return;
        }
        try {
            mp.setLooping(loops < 0);
            // extras: the music volume setting scales the game's own volume
            float v = vol / 100f * Math.max(0, Math.min(100, unleashed.port.Extras.musicVolume)) / 100f;
            mp.setVolume(v, v);
            boolean shouldPlay = want && !engine.isSuspended();
            if (shouldPlay) {
                if (!mp.isPlaying()) {
                    if (playSeq != seq) {
                        remainingPlays = loops > 1 ? loops - 1 : 0; // a new start() from the game
                    }
                    mp.start(); // resumes, or restarts after the end
                }
                playSeq = seq; // this play answers the game's latest start()
            } else if (mp.isPlaying()) {
                mp.pause();
            }
        } catch (IllegalStateException e) {
            Log.w(TAG, "sound in a bad state", e);
            fail();
        }
    }

    /** Creates and prepares the MediaPlayer once. Audio thread. */
    private boolean ensurePrepared() {
        if (mp != null) {
            return true;
        }
        if (failed || released) {
            return false;
        }
        synchronized (this) {
            if (closed) {
                return false;
            }
        }
        MediaPlayer p = new MediaPlayer();
        try {
            File f = engine.fileFor(data, extension);
            p.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            p.setDataSource(f.getAbsolutePath());
            p.setOnCompletionListener(this);
            p.setOnErrorListener(this);
            p.prepare();
            mp = p;
            return true;
        } catch (Exception e) {
            Log.w(TAG, "cannot load a sound", e);
            p.release();
            fail();
            return false;
        }
    }

    @Override
    public void onCompletion(MediaPlayer p) {
        if (p != mp) {
            return;
        }
        if (remainingPlays > 0) {
            remainingPlays--;
            try {
                p.seekTo(0);
                p.start();
                return;
            } catch (IllegalStateException e) {
                fail();
                return;
            }
        }
        synchronized (this) {
            if (commandSeq == playSeq) {
                wantPlaying = false;
                playing = false;
            }
        }
    }

    @Override
    public boolean onError(MediaPlayer p, int what, int extra) {
        Log.w(TAG, "sound error " + what + "/" + extra);
        if (p == mp) {
            release();
            fail();
        }
        return true;
    }

    private void fail() {
        failed = true;
        synchronized (this) {
            wantPlaying = false;
            playing = false;
        }
    }

    private void release() {
        released = true;
        if (mp != null) {
            try {
                mp.release();
            } catch (RuntimeException ignored) {
                // already gone
            }
            mp = null;
        }
    }
}
