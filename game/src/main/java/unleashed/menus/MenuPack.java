package unleashed.menus;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * PORT (MENU BACKGROUND: STAGE): reads entries of one of the game's resource packs ("/8", with its
 * optional "/8.1" ... segments) from the player's own game file, through the platform as the game
 * reads them (unleashed.port.Host.openResource), without touching the game's own open pack
 * (GameLib keeps one pack open while it loads; the menus must not disturb it). The same layout as
 * GameLib.openPack / readPackEntry: u16 entry count, u16 segment count, u16 first entry of each
 * segment, then per segment a table of s32 offsets (absolute in that file); each entry's first
 * byte is a flag, dropped here as readPackEntry drops it. Nothing is kept or written anywhere.
 */
public final class MenuPack {
    private final byte[][] entries;

    private MenuPack(byte[][] entries) {
        this.entries = entries;
    }

    /** Pack {@code name} ("/8"), or null when the game file has no such pack or it can't be read. */
    public static MenuPack open(String name) {
        try {
            byte[] base = read(name);
            if (base == null || base.length < 4) {
                return null;
            }
            int count = u16(base, 0), segments = u16(base, 2);
            if (segments <= 0) {
                return null;
            }
            int[] first = new int[segments];
            for (int i = 0; i < segments; i++) {
                first[i] = u16(base, 4 + 2 * i);
            }
            byte[][] out = new byte[count][];
            for (int seg = 0; seg < segments; seg++) {
                byte[] file = seg == 0 ? base : read(name + "." + seg);
                if (file == null) {
                    return null;
                }
                int table = seg == 0 ? 4 + 2 * segments : 0;
                int end = seg == segments - 1 ? count : first[seg + 1];
                for (int k = 0; k < end - first[seg]; k++) {
                    int from = s32(file, table + 4 * k), to = s32(file, table + 4 * (k + 1));
                    byte[] p = new byte[Math.max(0, to - from - 1)];
                    if (p.length > 0) {
                        System.arraycopy(file, from + 1, p, 0, p.length);
                    }
                    out[first[seg] + k] = p;
                }
            }
            return new MenuPack(out);
        } catch (RuntimeException e) {
            return null;
        } catch (IOException e) {
            return null;
        }
    }

    public int size() {
        return entries.length;
    }

    /** Entry {@code i} without its flag byte (empty for an empty entry), or null when there is none. */
    public byte[] entry(int i) {
        return i >= 0 && i < entries.length ? entries[i] : null;
    }

    private static byte[] read(String name) throws IOException {
        InputStream in = unleashed.port.Port.host().openResource(name);
        if (in == null) {
            return null;
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0;) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    static int u16(byte[] b, int at) {
        return b[at] & 0xFF | (b[at + 1] & 0xFF) << 8;
    }

    static int s32(byte[] b, int at) {
        return b[at] & 0xFF | (b[at + 1] & 0xFF) << 8 | (b[at + 2] & 0xFF) << 16 | (b[at + 3] & 0xFF) << 24;
    }
}
