package unleashed.advance.stage;

import java.io.IOException;

/**
 * Reads one of the game's resource packs ("/12", with optional "/12.1", "/12.2" segments), the
 * same layout GameLib.openPack / readPackEntry read: u16 entry count, u16 segment count, u16 first
 * entry per segment, then per segment an s32 offset table (absolute in that file). Each non-empty
 * entry starts with one flag byte, which {@link #entry} drops like readPackEntry does.
 */
public final class Pack {
    private final byte[][] payloads;

    private Pack(byte[][] payloads) {
        this.payloads = payloads;
    }

    public static Pack open(String name) throws IOException {
        byte[] base = GameData.read(name);
        if (base == null) {
            throw new IOException("missing game file " + name);
        }
        int entryCount = u16(base, 0);
        int segments = u16(base, 2);
        int[] first = new int[segments];
        for (int i = 0; i < segments; i++) {
            first[i] = u16(base, 4 + 2 * i);
        }
        byte[][] payloads = new byte[entryCount][];
        for (int seg = 0; seg < segments; seg++) {
            byte[] file;
            int tableAt;
            if (seg == 0) {
                file = base;
                tableAt = 4 + 2 * segments;
            } else {
                file = GameData.read(name + "." + seg);
                if (file == null) {
                    throw new IOException("missing game file " + name + "." + seg);
                }
                tableAt = 0;
            }
            int end = seg == segments - 1 ? entryCount : first[seg + 1];
            int local = end - first[seg];
            for (int k = 0; k < local; k++) {
                int from = s32(file, tableAt + 4 * k);
                int to = s32(file, tableAt + 4 * (k + 1));
                int size = to - from;
                byte[] p;
                if (size <= 1) {
                    p = new byte[0];
                } else {
                    p = new byte[size - 1];
                    System.arraycopy(file, from + 1, p, 0, size - 1);
                }
                // PORT (level fixes): the same additions the Classic game reads (unleashed.levelfix)
                payloads[first[seg] + k] = unleashed.levelfix.LevelPatches.apply(name, first[seg] + k, p);
            }
        }
        return new Pack(payloads);
    }

    public int size() {
        return payloads.length;
    }

    /** Entry {@code i}'s payload (without its flag byte); empty for an empty entry. */
    public byte[] entry(int i) {
        return payloads[i];
    }

    static int u16(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8;
    }

    static int s16(byte[] b, int at) {
        return (short) u16(b, at);
    }

    static int s32(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8 | (b[at + 2] & 0xFF) << 16 | (b[at + 3] & 0xFF) << 24;
    }
}
