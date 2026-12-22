package unleashed.android.launcher;

import android.media.MediaPlayer;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import unleashed.android.pcsound.AndroidPcMusic;
import unleashed.android.pcsound.PcSoundPlayer;

/**
 * Plays the game's own title music in the launcher, read from the player's unpacked game data (the
 * sound pack "3", entry 0: the game's SOUND_TITLE_MUSIC). Nothing from the game is in the app.
 * MUSIC SOUND: PHONE plays it with MediaPlayer (Android's own MIDI synthesizer), PC with Gervill
 * ({@link AndroidPcMusic}), as the game does.
 */
final class LauncherMusic {
    /** The game's sound pack and the title music's entry in it. */
    static final String SOUND_PACK = "3";
    static final int TITLE_MUSIC = 0;

    private MediaPlayer player;
    /** The track the player holds (-1: none). */
    private int playerTrack = -1;
    private boolean playerLoops;
    // MUSIC SOUND: PC
    private AndroidPcMusic pc;
    private PcSoundPlayer pcPlayer;
    private int pcTrack = -1;
    private boolean pcLoops;

    /** Starts (or resumes) the title music if the game data is there; quietly does nothing otherwise. */
    void start(File gameDir, File cacheDir) {
        start(gameDir, cacheDir, TITLE_MUSIC, true, 0.6f, false);
    }

    /**
     * Starts (or resumes) entry {@code track} of the sound pack (extras: the launcher music choice
     * and the sound test), looping or once, at {@code volume} (0..1). Another track replaces the
     * one playing. Quietly does nothing without the game data.
     */
    void start(File gameDir, File cacheDir, int track, boolean loop, float volume, boolean pcSound) {
        if (pcSound) {
            releaseMediaPlayer();
            startPc(gameDir, cacheDir, track, loop, volume);
            return;
        }
        releasePc();
        try {
            if (player != null && (playerTrack != track || playerLoops != loop)) {
                release();
            }
            if (player == null) {
                File mid = new File(cacheDir, track == TITLE_MUSIC ? "launcher-title.mid" : "launcher-track" + track + ".mid");
                if (!mid.isFile()) {
                    byte[] data = packEntry(gameDir, SOUND_PACK, track);
                    if (data == null) return;
                    try (FileOutputStream o = new FileOutputStream(mid)) {
                        o.write(data);
                    }
                }
                MediaPlayer p = new MediaPlayer();
                p.setDataSource(mid.getPath());
                p.setLooping(loop);
                p.prepare();
                player = p;
                playerTrack = track;
                playerLoops = loop;
            }
            player.setVolume(volume, volume);
            if (!player.isPlaying()) {
                if (!loop) player.seekTo(0);
                player.start();
            }
        } catch (IOException | RuntimeException e) {
            release();
        }
    }

    /** MUSIC SOUND: PC: the track through Gervill (as the PC version's launcher: volume as channel volume). */
    private void startPc(File gameDir, File cacheDir, int track, boolean loop, float volume) {
        try {
            if (pcPlayer != null && (pcTrack != track || pcLoops != loop)) {
                pcPlayer.close();
                pcPlayer = null;
            }
            if (pc == null) pc = new AndroidPcMusic(cacheDir);
            pc.resume();
            if (pcPlayer == null) {
                byte[] data = packEntry(gameDir, SOUND_PACK, track);
                if (data == null) return;
                pcPlayer = new PcSoundPlayer(pc.synth, data, () -> 100);
                pcPlayer.setLoopCount(loop ? -1 : 1);
                pcTrack = track;
                pcLoops = loop;
            }
            pcPlayer.setVolume(Math.round(volume * 100));
            if (!pcPlayer.isPlaying()) pcPlayer.start();
        } catch (IOException | RuntimeException e) {
            releasePc();
        }
    }

    private void releasePc() {
        if (pcPlayer != null) pcPlayer.close();
        pcPlayer = null;
        pcTrack = -1;
        if (pc != null) pc.shutdown();
        pc = null;
    }

    /** The track loaded in the player, or -1. */
    int track() {
        if (pcPlayer != null) return pcTrack;
        return player == null ? -1 : playerTrack;
    }

    /** True while a sound plays. */
    boolean isPlaying() {
        if (pcPlayer != null) return pcPlayer.isPlaying();
        try {
            return player != null && player.isPlaying();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Pauses (when the launcher goes to the background or the game starts). */
    void pause() {
        if (pc != null) pc.suspend();
        try {
            if (player != null && player.isPlaying()) player.pause();
        } catch (RuntimeException ignored) {
            // a broken player is released on the next start
        }
    }

    void release() {
        releasePc();
        releaseMediaPlayer();
    }

    private void releaseMediaPlayer() {
        if (player != null) {
            try {
                player.release();
            } catch (RuntimeException ignored) {
                // nothing else to do
            }
            player = null;
            playerTrack = -1;
        }
    }

    /** Forget the cached copy (the game data was removed or replaced). */
    static void forget(File cacheDir) {
        //noinspection ResultOfMethodCallIgnored
        new File(cacheDir, "launcher-title.mid").delete();
        for (int t = 0; t < 10; t++) {
            //noinspection ResultOfMethodCallIgnored
            new File(cacheDir, "launcher-track" + t + ".mid").delete();
        }
    }

    /**
     * One entry of one of the game's packs, without its format byte, or null. A pack starts with a
     * u16 entry count and a u16 part count, then the first entry id of each part (u16); each part
     * ("3", "3.1", ...) then has a table of u32 offsets (count + 1), all little-endian. Each entry's
     * first byte is its format.
     */
    static byte[] packEntry(File gameDir, String pack, int entry) throws IOException {
        byte[] base = read(new File(gameDir, pack));
        if (base == null || base.length < 6) return null;
        int count = u16(base, 0), parts = u16(base, 2);
        if (entry < 0 || entry >= count || parts <= 0 || 4 + parts * 2 > base.length) return null;
        int[] first = new int[parts + 1];
        for (int i = 0; i < parts; i++) first[i] = u16(base, 4 + i * 2);
        first[parts] = count;
        for (int part = 0; part < parts; part++) {
            if (entry < first[part] || entry >= first[part + 1]) continue;
            byte[] bytes = part == 0 ? base : read(new File(gameDir, pack + "." + part));
            if (bytes == null) return null;
            int table = part == 0 ? 4 + parts * 2 : 0;
            int local = entry - first[part];
            int start = i32(bytes, table + local * 4), end = i32(bytes, table + local * 4 + 4);
            if (start < 0 || end > bytes.length || end - start < 2) return null;
            byte[] out = new byte[end - start - 1];
            System.arraycopy(bytes, start + 1, out, 0, out.length);
            return out;
        }
        return null;
    }

    private static byte[] read(File f) throws IOException {
        if (!f.isFile() || f.length() > 4 * 1024 * 1024) return null;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] b = new byte[(int) r.length()];
            r.readFully(b);
            return b;
        }
    }

    private static int u16(byte[] b, int i) {
        return (b[i] & 0xff) | (b[i + 1] & 0xff) << 8;
    }

    private static int i32(byte[] b, int i) {
        if (i < 0 || i + 4 > b.length) return -1;
        return (b[i] & 0xff) | (b[i + 1] & 0xff) << 8 | (b[i + 2] & 0xff) << 16 | (b[i + 3] & 0xff) << 24;
    }
}
