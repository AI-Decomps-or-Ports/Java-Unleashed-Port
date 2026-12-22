package unleashed.stages.pack;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Reads and writes stages in the game's own byte format (docs/STAGE-FORMAT.md). Three levels:
 * <ul>
 * <li>entry payloads (what GameLib.readPackEntry hands the game): {@link #fromPayloads} /
 * {@link #toPayloads};</li>
 * <li>the jar's pack files ("12", "14" + "14.1"): {@link #read} / {@link #toJarFiles}, byte for byte
 * the jar's for an unchanged stage, compression included;</li>
 * <li>a player's stage file ({@link #toStageFile} / {@link #fromStageFile}): the level pack in one
 * file, entries uncompressed, plus one last entry naming the game level it is for
 * ({@link #META_MAGIC}); the build is told by the entry count (10: 176x220, 9: 240x320).</li>
 * </ul>
 */
public final class StageCodec {
    private StageCodec() {}

    /**
     * First bytes of the stage file's extra last entry: "USTG", then u8 version (1) and s16 game level
     * (StageCatalog numbering; -1 unknown). The game never reads past a level pack's own entries.
     */
    public static final byte[] META_MAGIC = {'U', 'S', 'T', 'G'};
    static final int META_VERSION = 1;

    /** A player's stage file, read: its build, game level (-1 unknown) and entry payloads. */
    public static final class StageFile {
        public final StageFormat format;
        public final int level;
        public final byte[][] entries;

        StageFile(StageFormat format, int level, byte[][] entries) {
            this.format = format;
            this.level = level;
            this.entries = entries;
        }
    }

    // ---------------------------------------------------------------- reading

    /** Reads level pack {@code pack} ("12", no slash) of a jar in {@code format}. */
    public static Stage read(StageFormat format, String pack, PackFile.Source jar) throws IOException {
        PackFile file = PackFile.read(pack, jar);
        Stage s = fromPayloads(format, file.payloads());
        s.source = file;
        return s;
    }

    /** Reads a player's stage file (or any one-file level pack of either build) into a stage. */
    public static Stage fromStageFile(byte[] file) throws IOException {
        StageFile f = parseStageFile(file);
        Stage s = fromPayloads(f.format, f.entries);
        s.level = f.level;
        return s;
    }

    /** Reads a player's stage file (or any one-file level pack of either build) as entries. */
    public static StageFile parseStageFile(byte[] file) throws IOException {
        PackFile p = PackFile.parse(file);
        byte[][] e = p.payloads();
        int level = -1;
        if (e.length > 0 && isMeta(e[e.length - 1])) {
            byte[] m = e[e.length - 1];
            if (m.length >= 7) {
                level = (short) ((m[5] & 0xFF) | (m[6] & 0xFF) << 8);
            }
            e = Arrays.copyOf(e, e.length - 1);
        }
        StageFormat f = StageFormat.forEntryCount(e.length);
        if (f == null) {
            throw new IOException("a level pack has 10 (176x220) or 9 (240x320) entries, this one " + e.length);
        }
        return new StageFile(f, level, e);
    }

    static boolean isMeta(byte[] payload) {
        if (payload.length < META_MAGIC.length) {
            return false;
        }
        for (int i = 0; i < META_MAGIC.length; i++) {
            if (payload[i] != META_MAGIC[i]) {
                return false;
            }
        }
        return true;
    }

    /** A stage from its entry payloads (as GameLib.readPackEntry gives them, without level fixes). */
    public static Stage fromPayloads(StageFormat format, byte[][] e) throws IOException {
        if (e.length != format.entryCount) {
            throw new IOException("a " + format.label + " level pack has " + format.entryCount + " entries, not " + e.length);
        }
        Stage s = new Stage(format);
        try {
            s.background = layer(e[0], e[1], e[2], "background");
            s.ground = layer(e[3], e[4], e[5], "ground");
            int cols = s.ground.cols(), rows = s.ground.rows();
            if (format == StageFormat.CLASSIC_176) {
                s.unusedEntry6 = Arrays.equals(e[6], s.ground.headerBytes()) ? null : e[6].clone();
                s.collision = CollisionGrid.unpack2Bit(e[7], cols, rows);
            } else {
                s.collision = CollisionGrid.fromBytes(e[6], cols, rows);
            }
        } catch (IllegalArgumentException x) {
            throw new IOException(x.getMessage(), x);
        }
        byte[] rec = e[format.recordsEntry()];
        int pos = 0;
        for (short[] w : parseRecords(rec)) {
            s.records.add(StageRecord.fromWords(w));
            pos += 1 + 2 * w.length;
        }
        s.recordsTrailing = Arrays.copyOfRange(rec, pos, rec.length);
        s.tasks = LevelTasks.parse(e[format.tasksEntry()]);
        return s;
    }

    /**
     * The records of a records entry, as the game reads them (Game.parseLevelActorData): u8 word
     * count, that many s16 words; stops at a record cut off by the entry's end.
     */
    public static List<short[]> parseRecords(byte[] rec) {
        List<short[]> out = new java.util.ArrayList<short[]>();
        int pos = 0;
        while (pos < rec.length) {
            int n = rec[pos] & 0xFF;
            if (pos + 1 + 2 * n > rec.length) {
                break;
            }
            pos++;
            short[] w = new short[n];
            for (int j = 0; j < n; j++) {
                w[j] = (short) ((rec[pos] & 0xFF) | (rec[pos + 1] & 0xFF) << 8);
                pos += 2;
            }
            out.add(w);
        }
        return out;
    }

    private static TileLayer layer(byte[] header, byte[] tiles, byte[] flags, String what) {
        if (header.length < 4) {
            throw new IllegalArgumentException(what + " layer header has " + header.length + " bytes");
        }
        int cols = PackFile.u16(header, 0), rows = PackFile.u16(header, 2);
        if (tiles.length != cols * rows || flags.length != cols * rows) {
            throw new IllegalArgumentException(what + " layer " + cols + " x " + rows + " has " + tiles.length + " tiles and " + flags.length + " flags");
        }
        TileLayer l = new TileLayer(cols, rows, tiles, flags);
        l.headerExtra = Arrays.copyOfRange(header, 4, header.length);
        return l;
    }

    // ---------------------------------------------------------------- writing

    /**
     * The stage's entry payloads in its format (10 or 9). Throws IllegalStateException for a stage
     * that cannot be written (the "error:" lines of {@link Stage#check}).
     */
    public static byte[][] toPayloads(Stage s) {
        for (String problem : s.check()) {
            if (problem.startsWith("error:")) {
                throw new IllegalStateException(problem.substring(7));
            }
        }
        StageFormat f = s.format;
        byte[][] e = new byte[f.entryCount][];
        e[0] = s.background.headerBytes();
        e[1] = s.background.rawTiles().clone();
        e[2] = s.background.rawFlags().clone();
        e[3] = s.ground.headerBytes();
        e[4] = s.ground.rawTiles().clone();
        e[5] = s.ground.rawFlags().clone();
        if (f == StageFormat.CLASSIC_176) {
            e[6] = s.unusedEntry6 != null ? s.unusedEntry6.clone() : s.ground.headerBytes();
            e[7] = s.collision.pack2Bit();
        } else {
            e[6] = s.collision.toBytes();
        }
        e[f.recordsEntry()] = records(s.records, s.recordsTrailing);
        e[f.tasksEntry()] = s.tasks.toBytes();
        return e;
    }

    /** The records entry: per record a word count and its s16 words. */
    static byte[] records(List<StageRecord> records, byte[] trailing) {
        int size = trailing.length;
        for (StageRecord r : records) {
            size += 1 + 2 * r.wordCount();
        }
        byte[] out = new byte[size];
        int pos = 0;
        for (StageRecord r : records) {
            short[] w = r.words();
            out[pos++] = (byte) w.length;
            for (short v : w) {
                out[pos++] = (byte) v;
                out[pos++] = (byte) (v >> 8);
            }
        }
        System.arraycopy(trailing, 0, out, pos, trailing.length);
        return out;
    }

    /**
     * The jar's files for this stage, named {@code pack}, {@code pack.1}, ...: for a stage read from
     * a jar, its segments, flags and (for unchanged entries) stored bytes, so an unchanged stage gives
     * the jar's files byte for byte; a changed entry is stored uncompressed.
     */
    public static Map<String, byte[]> toJarFiles(Stage s, String pack) {
        byte[][] e = toPayloads(s);
        PackFile p = s.source != null ? s.source.withPayloads(e) : PackFile.of(e, s.format.defaultEntryFlag);
        return p.write(pack);
    }

    /**
     * A player's stage file: the level pack in one file, every entry uncompressed with its build's
     * flag, then the entry naming {@link Stage#level}. What {@link #fromStageFile} and the override
     * hook ({@link StageOverride}) read.
     */
    public static byte[] toStageFile(Stage s) {
        return stageFile(toPayloads(s), s.format, s.level);
    }

    /** A player's stage file from entry payloads ({@code format}'s count) and the game level (-1: unknown). */
    public static byte[] stageFile(byte[][] payloads, StageFormat format, int level) {
        if (payloads.length != format.entryCount) {
            throw new IllegalArgumentException("a " + format.label + " level pack has " + format.entryCount + " entries, not " + payloads.length);
        }
        byte[][] e = Arrays.copyOf(payloads, payloads.length + 1);
        e[payloads.length] = new byte[] {META_MAGIC[0], META_MAGIC[1], META_MAGIC[2], META_MAGIC[3], META_VERSION, (byte) level, (byte) (level >> 8)};
        return PackFile.of(e, format.defaultEntryFlag).writeOneFile();
    }
}
