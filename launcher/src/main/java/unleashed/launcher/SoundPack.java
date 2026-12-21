package unleashed.launcher;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * Reads one sound from the game's unpacked sound pack (file "3" and its parts "3.1", ...), for the
 * launcher's music and sound test. The bytes come from the player's own game file; nothing from
 * the game is in the app. (The same format as the Android launcher's LauncherMusic reads.)
 */
public final class SoundPack {
    /** The game's sound pack and the title music's entry in it. */
    public static final String PACK = "3";
    public static final int TITLE_MUSIC = 0;

    private SoundPack() {}

    /** Entry {@code entry} of pack {@code pack} in {@code gameDir} (a MIDI file), or null. */
    public static byte[] entry(File gameDir, String pack, int entry) throws IOException {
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
        RandomAccessFile r = new RandomAccessFile(f, "r");
        try {
            byte[] b = new byte[(int) r.length()];
            r.readFully(b);
            return b;
        } finally {
            r.close();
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
