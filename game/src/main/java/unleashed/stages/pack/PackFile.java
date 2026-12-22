package unleashed.stages.pack;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * One resource pack of either build, as stored in its jar (docs/STAGE-FORMAT.md, "The pack"): the
 * same container GameLib.openPack / readPackEntry read. A pack is one file ({@code "12"}) or several
 * ({@code "14"}, {@code "14.1"}, ...: "segments"); the first file starts with
 * <pre>
 * u16 entry count, u16 segment count, u16 first entry of each segment,
 * </pre>
 * then every file has an s32 offset table (one more offset than its entries, absolute in that file)
 * followed by the entries back to back. A non-empty entry is one flag byte and its payload; in the
 * 240x320 jar the flag has bit 0x80 set and the payload is an LZMA-alone stream.
 *
 * <p>Reading keeps each entry's stored bytes, so {@link #write} gives the jar's files back byte for
 * byte; an entry whose payload is replaced ({@link #withPayloads}) is stored uncompressed (both
 * builds' readers in this port take that: GameLib for the game, unleashed.hdart.HdPacks for the
 * 240x320 data).
 */
public final class PackFile {
    /** Where pack files come from: a jar, a folder of its files, or memory. */
    public interface Source {
        /** The bytes of file {@code name} ("12", "14.1"), or null when there is none. */
        byte[] read(String name) throws IOException;
    }

    /** One entry: its flag byte, payload (unpacked) and the bytes it had in the file, if read from one. */
    public static final class Entry {
        /** The flag byte as stored (with 0x80 when compressed), or -1 for an empty entry. */
        public final int flag;
        /** The payload the game reads (after the flag byte; unpacked). Never null. */
        final byte[] payload;
        /** The entry's bytes in its file (flag included), or null for an entry made here. */
        final byte[] stored;

        Entry(int flag, byte[] payload, byte[] stored) {
            this.flag = flag;
            this.payload = payload;
            this.stored = stored;
        }

        /** A copy of the payload. */
        public byte[] payload() {
            return payload.clone();
        }

        /** True if the payload is LZMA-compressed in the file. */
        public boolean compressed() {
            return flag >= 0 && (flag & 0x80) != 0 && stored != null;
        }

        /** The flag without the compression bit (-1 for an empty entry). */
        public int baseFlag() {
            return flag < 0 ? -1 : flag & 0x7F;
        }

        byte[] bytes() {
            if (stored != null) {
                return stored;
            }
            if (flag < 0) {
                return new byte[0];
            }
            byte[] b = new byte[payload.length + 1];
            b[0] = (byte) flag;
            System.arraycopy(payload, 0, b, 1, payload.length);
            return b;
        }
    }

    private final int[] segmentFirst;
    private final List<Entry> entries;

    private PackFile(int[] segmentFirst, List<Entry> entries) {
        this.segmentFirst = segmentFirst;
        this.entries = Collections.unmodifiableList(entries);
    }

    /** Number of entries. */
    public int size() {
        return entries.size();
    }

    /** Entry {@code i}. */
    public Entry entry(int i) {
        return entries.get(i);
    }

    /** The payload of entry {@code i} (a copy). */
    public byte[] payload(int i) {
        return entries.get(i).payload.clone();
    }

    /** Every payload (copies), in entry order. */
    public byte[][] payloads() {
        byte[][] out = new byte[entries.size()][];
        for (int i = 0; i < out.length; i++) {
            out[i] = entries.get(i).payload.clone();
        }
        return out;
    }

    /** First entry of each segment (file): {0} for a one-file pack. */
    public int[] segmentFirst() {
        return segmentFirst.clone();
    }

    // ---------------------------------------------------------------- reading

    /** Reads pack {@code name} ("12", no slash) and its segment files from {@code source}. */
    public static PackFile read(String name, Source source) throws IOException {
        byte[] base = source.read(name);
        if (base == null) {
            throw new IOException("no file " + name);
        }
        if (base.length < 4) {
            throw new IOException("file " + name + " is not a pack");
        }
        int entryCount = u16(base, 0);
        int segments = u16(base, 2);
        if (segments < 1 || base.length < 4 + 2 * segments) {
            throw new IOException("file " + name + " is not a pack");
        }
        int[] first = new int[segments];
        for (int s = 0; s < segments; s++) {
            first[s] = u16(base, 4 + 2 * s);
            if ((s == 0 && first[s] != 0) || (s > 0 && first[s] < first[s - 1]) || first[s] > entryCount) {
                throw new IOException("pack " + name + " has a bad segment table");
            }
        }
        List<Entry> entries = new ArrayList<Entry>(entryCount);
        for (int s = 0; s < segments; s++) {
            String fileName = s == 0 ? name : name + "." + s;
            byte[] file = s == 0 ? base : source.read(fileName);
            if (file == null) {
                throw new IOException("no file " + fileName);
            }
            int table = s == 0 ? 4 + 2 * segments : 0;
            int end = s == segments - 1 ? entryCount : first[s + 1];
            int count = end - first[s];
            if ((long) table + 4L * (count + 1) > file.length) {
                throw new IOException("pack " + fileName + ": offset table cut off");
            }
            int expect = table + 4 * (count + 1);
            for (int k = 0; k < count; k++) {
                int from = s32(file, table + 4 * k);
                int to = s32(file, table + 4 * (k + 1));
                if (from != expect || to < from || to > file.length) {
                    throw new IOException("pack " + fileName + " entry " + (first[s] + k) + ": not stored back to back");
                }
                expect = to;
                entries.add(decode(Arrays.copyOfRange(file, from, to), fileName, first[s] + k));
            }
            if (expect != file.length) {
                throw new IOException("pack " + fileName + ": " + (file.length - expect) + " bytes after the last entry");
            }
        }
        return new PackFile(first, entries);
    }

    /** Parses a pack held in one file (a player's own stage file). */
    public static PackFile parse(final byte[] file) throws IOException {
        if (file == null || file.length < 6 || u16(file, 2) != 1) {
            throw new IOException("not a one-file pack");
        }
        return read("pack", new Source() {
            @Override
            public byte[] read(String name) {
                return "pack".equals(name) ? file : null;
            }
        });
    }

    private static Entry decode(byte[] stored, String file, int index) throws IOException {
        if (stored.length == 0) {
            return new Entry(-1, new byte[0], stored);
        }
        int flag = stored[0] & 0xFF;
        if ((flag & 0x80) != 0 && unleashed.hdart.Lzma.looksLikeLzma(stored, 1)) {
            byte[] packed = Arrays.copyOfRange(stored, 1, stored.length);
            try {
                return new Entry(flag, unleashed.hdart.Lzma.decode(packed, 0), stored);
            } catch (IOException e) {
                throw new IOException("pack " + file + " entry " + index + ": " + e.getMessage(), e);
            }
        }
        return new Entry(flag, Arrays.copyOfRange(stored, 1, stored.length), stored);
    }

    // ---------------------------------------------------------------- making and writing

    /**
     * A pack of {@code payloads}, one file, every entry stored uncompressed with flag {@code flag}
     * (an empty payload still gets its flag byte, as the jars' level packs do).
     */
    public static PackFile of(byte[][] payloads, int flag) {
        List<Entry> list = new ArrayList<Entry>();
        for (byte[] p : payloads) {
            list.add(new Entry(flag & 0x7F, p.clone(), null));
        }
        return new PackFile(new int[] {0}, list);
    }

    /**
     * This pack with entry {@code i} holding {@code payloads[i]}: an entry whose payload is the same
     * keeps its stored bytes (and so its compression), a changed one is stored uncompressed with its
     * flag less the compression bit. The segments stay as they are when the entry count does.
     */
    public PackFile withPayloads(byte[][] payloads) {
        List<Entry> list = new ArrayList<Entry>();
        for (int i = 0; i < payloads.length; i++) {
            Entry old = i < entries.size() ? entries.get(i) : null;
            if (old != null && Arrays.equals(old.payload, payloads[i])) {
                list.add(old);
            } else {
                int flag = old != null && old.flag >= 0 ? old.flag & 0x7F : defaultFlag();
                list.add(new Entry(flag, payloads[i].clone(), null));
            }
        }
        return new PackFile(payloads.length == entries.size() ? segmentFirst : new int[] {0}, list);
    }

    private int defaultFlag() {
        for (Entry e : entries) {
            if (e.flag >= 0) {
                return e.flag & 0x7F;
            }
        }
        return 0;
    }

    /** This pack in one file and every entry uncompressed (what GameLib and HdPacks read alike). */
    public PackFile flattened() {
        List<Entry> list = new ArrayList<Entry>();
        for (Entry e : entries) {
            list.add(e.stored != null && !e.compressed() ? e : new Entry(e.flag < 0 ? -1 : e.flag & 0x7F, e.payload, null));
        }
        return new PackFile(new int[] {0}, list);
    }

    /** The pack's files, named {@code name}, {@code name.1}, ...: the jar's own bytes for a pack read and not changed. */
    public Map<String, byte[]> write(String name) {
        Map<String, byte[]> out = new LinkedHashMap<String, byte[]>();
        int segments = segmentFirst.length;
        for (int s = 0; s < segments; s++) {
            int from = segmentFirst[s];
            int to = s == segments - 1 ? entries.size() : segmentFirst[s + 1];
            ByteArrayOutputStream file = new ByteArrayOutputStream();
            int table;
            if (s == 0) {
                put16(file, entries.size());
                put16(file, segments);
                for (int f : segmentFirst) {
                    put16(file, f);
                }
                table = 4 + 2 * segments;
            } else {
                table = 0;
            }
            int at = table + 4 * (to - from + 1);
            List<byte[]> bodies = new ArrayList<byte[]>();
            put32(file, at);
            for (int i = from; i < to; i++) {
                byte[] b = entries.get(i).bytes();
                bodies.add(b);
                at += b.length;
                put32(file, at);
            }
            for (byte[] b : bodies) {
                file.write(b, 0, b.length);
            }
            out.put(s == 0 ? name : name + "." + s, file.toByteArray());
        }
        return out;
    }

    /** The pack as one file ({@link #flattened} first if it has several segments). */
    public byte[] writeOneFile() {
        PackFile p = segmentFirst.length == 1 ? this : flattened();
        return p.write("pack").get("pack");
    }

    // ---------------------------------------------------------------- sources

    /** A source over a jar or a folder of a jar's unpacked files. */
    public static Source fileSource(final File path) throws IOException {
        if (path.isDirectory()) {
            return new Source() {
                @Override
                public byte[] read(String name) throws IOException {
                    File f = new File(path, name);
                    return f.isFile() ? readFile(f) : null;
                }
            };
        }
        if (!path.isFile()) {
            throw new IOException("no file " + path);
        }
        return new Source() {
            @Override
            public synchronized byte[] read(String name) throws IOException {
                ZipFile zip = new ZipFile(path);
                try {
                    ZipEntry e = zip.getEntry(name);
                    if (e == null || e.isDirectory()) {
                        return null;
                    }
                    return readAll(zip.getInputStream(e));
                } finally {
                    zip.close();
                }
            }
        };
    }

    /** The bytes of a file (no java.nio.file: the Android app runs this from API 24). */
    public static byte[] readFile(File f) throws IOException {
        return readAll(new java.io.FileInputStream(f));
    }

    /** Reads and closes {@code in}. */
    static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    /** A source over files in memory (name -> bytes). */
    public static Source mapSource(final Map<String, byte[]> files) {
        return new Source() {
            @Override
            public byte[] read(String name) {
                return files.get(name);
            }
        };
    }

    // ---------------------------------------------------------------- little-endian helpers

    static int u16(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8;
    }

    static int s32(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8 | (b[at + 2] & 0xFF) << 16 | (b[at + 3] & 0xFF) << 24;
    }

    private static void put16(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >> 8) & 0xFF);
    }

    private static void put32(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >> 8) & 0xFF);
        out.write((v >> 16) & 0xFF);
        out.write((v >> 24) & 0xFF);
    }
}
