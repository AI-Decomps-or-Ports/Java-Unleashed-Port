package unleashed.android.launcher;

import android.media.MediaPlayer;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * Plays the game's own title music in the launcher, read from the player's unpacked game data (the
 * sound pack "3", entry 0: the game's SOUND_TITLE_MUSIC). Nothing from the game is in the app.
 */
final class LauncherMusic {
    /** The game's sound pack and the title music's entry in it. */
    static final String SOUND_PACK = "3";
    static final int TITLE_MUSIC = 0;

    private MediaPlayer player;

    /** Starts (or resumes) the music if the game data is there; quietly does nothing otherwise. */
    void start(File gameDir, File cacheDir) {
        try {
            if (player == null) {
                File mid = new File(cacheDir, "launcher-title.mid");
                if (!mid.isFile()) {
                    byte[] data = packEntry(gameDir, SOUND_PACK, TITLE_MUSIC);
                    if (data == null) return;
                    try (FileOutputStream o = new FileOutputStream(mid)) {
                        o.write(data);
                    }
                }
                MediaPlayer p = new MediaPlayer();
                p.setDataSource(mid.getPath());
                p.setLooping(true);
                p.setVolume(0.6f, 0.6f);
                p.prepare();
                player = p;
            }
            if (!player.isPlaying()) player.start();
        } catch (IOException | RuntimeException e) {
            release();
        }
    }

    /** Pauses (when the launcher goes to the background or the game starts). */
    void pause() {
        try {
            if (player != null && player.isPlaying()) player.pause();
        } catch (RuntimeException ignored) {
            // a broken player is released on the next start
        }
    }

    void release() {
        if (player != null) {
            try {
                player.release();
            } catch (RuntimeException ignored) {
                // nothing else to do
            }
            player = null;
        }
    }

    /** Forget the cached copy (the game data was removed or replaced). */
    static void forget(File cacheDir) {
        //noinspection ResultOfMethodCallIgnored
        new File(cacheDir, "launcher-title.mid").delete();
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
