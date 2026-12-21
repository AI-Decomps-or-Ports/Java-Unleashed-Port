package unleashed.hdart;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads the resource packs of the player's own 240x320 jar (Sonic Unleashed v1.2.5, "Mobile Java").
 * Same pack container as v1.2.9 (u16 entry count, u16 segment count, u16 first entry per segment,
 * s32 offset tables, one flag byte per non-empty entry), but every entry is LZMA-compressed: the flag
 * has bit 0x80 set and the payload is an LZMA-alone stream. {@link #entry} returns the unpacked
 * payload, so it is byte-for-byte the layout the game's own readers (Sprite.load, ...) expect.
 *
 * <p>Only images are used from this build (the port's game logic, levels and sounds stay v1.2.9's).
 * Nothing read here may be committed or shipped: it is the player's own data.
 */
public final class HdPacks {
    /** Pack names of this build: fonts, splash/title/HUD/menus, gameplay sprites, tilesets, levels. */
    public static final String FONTS = "2", UI = "5", SPRITES = "7";
    public static final int TILESET_FIRST = 8, TILESET_LAST = 11, LEVEL_FIRST = 12, LEVEL_LAST = 22;

    /** Where the jar's files come from (a jar on disk, or the app's private copy). */
    public interface Source {
        /** The raw bytes of jar file {@code name} ("7", "7.1", "zhonglou.png"), or null. */
        byte[] read(String name) throws IOException;
    }

    private final Source source;
    private final Map<String, byte[][]> packs = new HashMap<String, byte[][]>();
    private final Map<String, int[]> flags = new HashMap<String, int[]>();

    public HdPacks(Source source) {
        this.source = source;
    }

    /** A source over a jar (or a folder of its unpacked files). */
    public static Source fileSource(final File path) throws IOException {
        if (path.isDirectory()) {
            return new Source() {
                @Override
                public byte[] read(String name) throws IOException {
                    File f = new File(path, name);
                    if (!f.isFile()) {
                        return null;
                    }
                    InputStream in = new java.io.FileInputStream(f);
                    try {
                        return readAll(in);
                    } finally {
                        in.close();
                    }
                }
            };
        }
        final ZipFile zip = new ZipFile(path);
        return new Source() {
            @Override
            public synchronized byte[] read(String name) throws IOException {
                ZipEntry e = zip.getEntry(name);
                if (e == null || e.isDirectory()) {
                    return null;
                }
                InputStream in = zip.getInputStream(e);
                try {
                    return readAll(in);
                } finally {
                    in.close();
                }
            }
        };
    }

    public static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** A raw jar file (for the loose PNGs), or null. */
    public byte[] file(String name) throws IOException {
        return source.read(name);
    }

    /** True if the source has pack {@code name}. */
    public boolean has(String name) {
        try {
            return source.read(name) != null;
        } catch (IOException e) {
            return false;
        }
    }

    /** Number of entries of pack {@code name}. */
    public synchronized int size(String name) throws IOException {
        return load(name).length;
    }

    /** The unpacked payload of entry {@code i} of pack {@code name} (empty for an empty entry). */
    public synchronized byte[] entry(String name, int i) throws IOException {
        byte[][] p = load(name);
        if (i < 0 || i >= p.length) {
            throw new IOException("pack " + name + " has no entry " + i);
        }
        return p[i];
    }

    /** The entry's flag byte with the compression bit removed (-1 for an empty entry). */
    public synchronized int flag(String name, int i) throws IOException {
        load(name);
        return flags.get(name)[i];
    }

    /** Drops the unpacked entries (they are kept after the first read). */
    public synchronized void clear() {
        packs.clear();
        flags.clear();
    }

    private byte[][] load(String name) throws IOException {
        byte[][] done = packs.get(name);
        if (done != null) {
            return done;
        }
        byte[] base = source.read(name);
        if (base == null) {
            throw new IOException("the 240x320 jar has no file " + name);
        }
        if (base.length < 4) {
            throw new IOException("file " + name + " is not a pack");
        }
        int entryCount = u16(base, 0);
        int segments = u16(base, 2);
        if (segments < 1 || segments > 16 || base.length < 4 + 2 * segments) {
            throw new IOException("file " + name + " is not a pack");
        }
        int[] first = new int[segments];
        for (int s = 0; s < segments; s++) {
            first[s] = u16(base, 4 + 2 * s);
            // segments must start at 0 and go up, within the entry count (no entry left unread)
            if ((s == 0 && first[s] != 0) || (s > 0 && first[s] < first[s - 1]) || first[s] > entryCount) {
                throw new IOException("pack " + name + " has a bad segment table");
            }
        }
        byte[][] out = new byte[entryCount][];
        int[] fl = new int[entryCount];
        for (int s = 0; s < segments; s++) {
            byte[] file = s == 0 ? base : source.read(name + "." + s);
            if (file == null) {
                throw new IOException("the 240x320 jar has no file " + name + "." + s);
            }
            int table = s == 0 ? 4 + 2 * segments : 0;
            int end = s == segments - 1 ? entryCount : first[s + 1];
            if ((long) table + 4L * (end - first[s] + 1) > file.length) {
                throw new IOException("pack " + name + "." + s + ": offset table cut off");
            }
            for (int k = 0; k < end - first[s]; k++) {
                int from = s32(file, table + 4 * k);
                int to = s32(file, table + 4 * (k + 1));
                if (from < 0 || to < from || to > file.length) {
                    throw new IOException("pack " + name + " entry " + (first[s] + k) + " out of range");
                }
                int g = first[s] + k;
                if (to - from <= 1) {
                    out[g] = new byte[0];
                    fl[g] = -1;
                    continue;
                }
                int flag = file[from] & 0xFF;
                if ((flag & 0x80) != 0 && Lzma.looksLikeLzma(file, from + 1)) {
                    byte[] packed = new byte[to - from - 1];
                    System.arraycopy(file, from + 1, packed, 0, packed.length);
                    out[g] = Lzma.decode(packed, 0);
                    fl[g] = flag & 0x7F;
                } else {
                    out[g] = new byte[to - from - 1];
                    System.arraycopy(file, from + 1, out[g], 0, out[g].length);
                    fl[g] = flag;
                }
            }
        }
        packs.put(name, out);
        flags.put(name, fl);
        return out;
    }

    static int u16(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8;
    }

    static int s32(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8 | (b[at + 2] & 0xFF) << 16 | (b[at + 3] & 0xFF) << 24;
    }
}
