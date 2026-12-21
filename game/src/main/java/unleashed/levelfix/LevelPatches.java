package unleashed.levelfix;

import java.util.zip.CRC32;

/**
 * PORT (level fixes, docs/GAME-CHANGES.md): small additions to the original levels, applied when a
 * level's data is read (the Classic game through GameLib.readPackEntry, the Advance engine
 * through unleashed.advance.stage.Pack). Each fix is our own data (a few path points),
 * applied only to the exact original entry it was made for (checked by CRC32 and size), so other
 * data (another version, an edited stage) is never changed.
 *
 * <p><b>F-ART8, Chun-Nan act 1 (level pack 12, actor entry 8):</b> under the vine that leads down to
 * the bridge and the ramp up to the dragon loop, the level has an undrawn collision floor (tile row 17,
 * y 272, x 2548-3104). A player who comes off the vine lands on it 13 px under the vine, runs under
 * the bridge and the ramp, and is stuck in the pocket under the ramp (x 3013, a wall at x 3024), in the
 * original's own code too. The fix adds one ground path: an incline from inside that floor up to the
 * start of the bridge, (2812, 272) - (2840, 258) - (2856, 256), its last few pixels flat on the bridge. Running right on the hidden floor, the player
 * meets it (Classic: the move crosses the segment at y 271; Advance: a one-way slope band) and is
 * carried up onto the bridge, then up the ramp to the loop. Nothing is drawn for it; the normal route
 * (riding the vine onto the bridge) doesn't touch it.
 */
public final class LevelPatches {
    private LevelPatches() {}

    /** One fix: pack, entry, the original payload's size and CRC32, and the records appended. */
    private static final class Fix {
        final String pack;
        final int entry, size, crc;
        final short[][] records;

        Fix(String pack, int entry, int size, int crc, short[][] records) {
            this.pack = pack;
            this.entry = entry;
            this.size = size;
            this.crc = crc;
            this.records = records;
        }
    }

    /** Path header (kind 100): id, x, y, path flags, first vertex id. Vertex (101): id, x, y, segment flags, next id. */
    static final short KIND_PATH_HEADER = 100, KIND_PATH_POINT = 101;
    /** Path flags: segment flags present (0x8000), path kind 0. */
    static final short PATH_FLAGS = (short) 0x8000;

    private static final Fix[] FIXES = {
        new Fix("12", 8, 5191, 0x8ad9ecdb, new short[][] {
            {KIND_PATH_HEADER, 900, 2812, 272, PATH_FLAGS, 901},
            {KIND_PATH_POINT, 901, 2812, 272, 0, 902},
            {KIND_PATH_POINT, 902, 2840, 258, 0, 903},
            {KIND_PATH_POINT, 903, 2856, 256, 0, -1},
        }),
    };

    /** Switch for tests and comparisons (on by default). */
    public static volatile boolean enabled = !"off".equals(System.getProperty("unleashed.levelfix"));

    /**
     * Returns the payload of entry {@code entry} of pack {@code pack} ("12" or "/12") with its fixes
     * applied, or {@code payload} itself when there are none.
     */
    public static byte[] apply(String pack, int entry, byte[] payload) {
        if (!enabled || payload == null || pack == null) {
            return payload;
        }
        String name = pack.startsWith("/") ? pack.substring(1) : pack;
        for (Fix f : FIXES) {
            if (f.entry == entry && f.pack.equals(name) && payload.length == f.size && crc(payload) == f.crc) {
                return append(payload, f.records);
            }
        }
        return payload;
    }

    /** True if entry {@code entry} of pack {@code pack} has a fix (whatever its payload). */
    public static boolean hasFix(String pack, int entry) {
        String name = pack.startsWith("/") ? pack.substring(1) : pack;
        for (Fix f : FIXES) {
            if (f.entry == entry && f.pack.equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** Appends actor records in the level format: u8 word count, then s16le words. */
    static byte[] append(byte[] payload, short[][] records) {
        int extra = 0;
        for (short[] r : records) {
            extra += 1 + 2 * r.length;
        }
        byte[] out = new byte[payload.length + extra];
        System.arraycopy(payload, 0, out, 0, payload.length);
        int pos = payload.length;
        for (short[] r : records) {
            out[pos++] = (byte) r.length;
            for (short w : r) {
                out[pos++] = (byte) w;
                out[pos++] = (byte) (w >> 8);
            }
        }
        return out;
    }

    static int crc(byte[] b) {
        CRC32 c = new CRC32();
        c.update(b, 0, b.length);
        return (int) c.getValue();
    }
}
