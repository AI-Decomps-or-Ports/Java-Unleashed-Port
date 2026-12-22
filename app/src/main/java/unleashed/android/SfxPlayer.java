package unleashed.android;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

import unleashed.port.ChipSfx;
import unleashed.port.Extras;

/**
 * Plays the port's own sound effects (docs/EXTRAS.md): {@link ChipSfx} synthesizes them when the
 * game screen opens, they are written as small WAV files to the cache and loaded into a
 * {@link SoundPool}, which mixes them with low latency over the game's music. The game reports
 * events through {@link Extras#sfx}, on its own thread; {@link #play} only starts a stream.
 */
final class SfxPlayer implements Extras.Sounds {
    private static final String TAG = "UnleashedSfx";

    private final SoundPool pool;
    private final int[] ids = new int[Extras.SFX_COUNT];
    private final boolean[] loaded = new boolean[Extras.SFX_COUNT];
    private final long[] lastPlayed = new long[Extras.SFX_COUNT];
    private volatile float volume;

    private SfxPlayer(Context c, int volumePercent) {
        // a little under full scale, so the effects sit under the music
        volume = Math.max(0f, Math.min(1f, volumePercent / 100f)) * 0.8f;
        pool = new SoundPool.Builder()
                .setMaxStreams(6)
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build())
                .build();
        pool.setOnLoadCompleteListener((p, sampleId, status) -> {
            for (int i = 0; i < ids.length; i++) {
                if (ids[i] == sampleId && status == 0) {
                    synchronized (loaded) {
                        loaded[i] = true;
                    }
                }
            }
        });
        File dir = new File(c.getCacheDir(), "sfx");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            Log.w(TAG, "cannot create " + dir);
        }
        for (int e = 0; e < Extras.SFX_COUNT; e++) {
            try {
                File f = new File(dir, "sfx" + e + ".wav");
                try (FileOutputStream o = new FileOutputStream(f)) {
                    o.write(ChipSfx.toWav(ChipSfx.render(e)));
                }
                ids[e] = pool.load(f.getPath(), 1);
            } catch (IOException | RuntimeException ex) {
                Log.w(TAG, "sound effect " + e + " not loaded", ex);
            }
        }
    }

    /** The effects volume changed (SETTINGS IN GAME): what plays next takes it. */
    void setVolume(int volumePercent) {
        volume = Math.max(0f, Math.min(1f, volumePercent / 100f)) * 0.8f;
    }

    /**
     * The player for the game screen if sound effects are switched on (and set as
     * {@link Extras#sounds}); null otherwise.
     */
    static SfxPlayer startIfWanted(Context c, ExtrasSettings s) {
        if (!s.sfx || s.sfxVolume <= 0) {
            Extras.sounds = null;
            return null;
        }
        return start(c, s.sfxVolume);
    }

    /** A player at {@code volumePercent}, set as {@link Extras#sounds}; null if none can be made. */
    static SfxPlayer start(Context c, int volumePercent) {
        try {
            SfxPlayer p = new SfxPlayer(c, volumePercent);
            Extras.sounds = p;
            return p;
        } catch (RuntimeException e) {
            Log.w(TAG, "no sound effects", e);
            return null;
        }
    }

    @Override
    public void play(int effect) {
        synchronized (loaded) {
            if (!loaded[effect]) {
                return;
            }
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastPlayed[effect] < 40) {
            return; // the same effect twice in a row (several rings at once): once is enough
        }
        lastPlayed[effect] = now;
        pool.play(ids[effect], volume, volume, effect == Extras.SFX_RING ? 1 : 2, 0, 1f);
    }

    void pause() {
        pool.autoPause();
    }

    void resume() {
        pool.autoResume();
    }

    void release() {
        if (Extras.sounds == this) {
            Extras.sounds = null;
        }
        pool.release();
    }
}
