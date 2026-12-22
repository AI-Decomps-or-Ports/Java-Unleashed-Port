package unleashed.android;

import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Runs every MediaPlayer of the game on one background thread, so the game thread never waits for
 * a sound to load, and keeps the sounds' data as files in the cache folder (one file per distinct
 * sound, written once). Also pauses all sounds while the app is in the background.
 */
final class AudioEngine {
    private static final String TAG = "UnleashedAudio";

    private final File cacheDir;
    private final HandlerThread thread;
    private final Handler handler;
    private final Set<MidiSoundPlayer> players = new LinkedHashSet<>();
    private volatile boolean suspended;
    private boolean shutDown;

    AudioEngine(File cacheDir) {
        this.cacheDir = new File(cacheDir, "sounds");
        thread = new HandlerThread("game-audio");
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    /** Runs {@code r} on the audio thread (dropped after {@link #shutdown}). */
    void post(Runnable r) {
        synchronized (this) {
            if (shutDown) {
                return;
            }
        }
        handler.post(() -> {
            try {
                r.run();
            } catch (RuntimeException e) {
                Log.w(TAG, "sound operation failed", e);
            }
        });
    }

    boolean isSuspended() {
        return suspended;
    }

    synchronized void register(MidiSoundPlayer p) {
        players.add(p);
    }

    synchronized void unregister(MidiSoundPlayer p) {
        players.remove(p);
    }

    private synchronized List<MidiSoundPlayer> snapshot() {
        return new ArrayList<>(players);
    }

    /** The music volume setting changed (SETTINGS IN GAME): every sound takes it now. */
    void volumeChanged() {
        for (MidiSoundPlayer p : snapshot()) {
            post(p::apply);
        }
    }

    /** The app went to the background: pause every sound (the game's own state is unchanged). */
    void suspend() {
        suspended = true;
        for (MidiSoundPlayer p : snapshot()) {
            post(p::apply);
        }
    }

    /** The app came back: sounds the game still wants playing go on. */
    void resume() {
        suspended = false;
        for (MidiSoundPlayer p : snapshot()) {
            post(p::apply);
        }
    }

    /** Frees every player and stops the thread (the game screen is closing). */
    void shutdown() {
        List<MidiSoundPlayer> all = snapshot();
        for (MidiSoundPlayer p : all) {
            p.close();
        }
        synchronized (this) {
            shutDown = true;
        }
        thread.quitSafely();
    }

    /** The cache file holding {@code data}; written on first use. Audio thread. */
    File fileFor(byte[] data, String extension) throws IOException {
        File f = new File(cacheDir, "s" + sha1(data) + extension);
        if (f.isFile() && f.length() == data.length) {
            return f;
        }
        if (!cacheDir.isDirectory() && !cacheDir.mkdirs()) {
            throw new IOException("cannot create " + cacheDir);
        }
        File tmp = new File(cacheDir, f.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
        }
        if (!tmp.renameTo(f)) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw new IOException("cannot write " + f);
        }
        return f;
    }

    private static String sha1(byte[] data) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(data);
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) {
                sb.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(java.util.Arrays.hashCode(data)) + "_" + data.length;
        }
    }
}
