package unleashed.editor;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.LevelData;

/**
 * A level's pack entries, laid out as the game reads them (Game.loadLevelStep; for the 240x320 stages
 * Stages125.convertLevel's input): the 176x220 build's 10 (layer 0 header / tiles / flips, layer 1 the
 * same, 6 unused, 7 collision 2 bits a tile, 8 records, 9 level tasks) or the 240x320 build's 9
 * (collision one byte a tile in 6, records 7, tasks 8). What {@link LevelData} doesn't hold comes from
 * its {@link LevelData#rawEntries}. Records the Java game has no kind for (the editor's layer
 * switches, kind -2) are left out.
 */
public final class LevelEntries {
    private LevelEntries() {}

    public static byte[][] of(LevelData d) {
        boolean mobile = d.variant == GameVariant.MOBILE;
        int count = mobile ? 9 : 10, collE = mobile ? 6 : 7, recE = mobile ? 7 : 8;
        byte[][] raw = d.rawEntries;
        byte[][] e = new byte[count][];
        for (int i = 0; i < count; i++) e[i] = raw != null && i < raw.length && raw[i] != null ? raw[i].clone() : new byte[0];
        for (int l = 0; l < 2; l++) {
            byte[] h = e[l * 3].length >= 4 ? e[l * 3] : new byte[4];
            h[0] = (byte) d.cols[l];
            h[1] = (byte) (d.cols[l] >> 8);
            h[2] = (byte) d.rows[l];
            h[3] = (byte) (d.rows[l] >> 8);
            e[l * 3] = h;
            e[l * 3 + 1] = d.tiles[l].clone();
            e[l * 3 + 2] = d.tileFlags[l].clone();
            // flag bytes on empty cells (some originals have them; nothing draws them, and the description
            // can't hold them): kept from the original where the cell is still empty, so an unchanged stage
            // saves byte for byte
            byte[] rt = raw != null && l * 3 + 2 < raw.length ? raw[l * 3 + 1] : null, rf = raw != null && l * 3 + 2 < raw.length ? raw[l * 3 + 2] : null;
            byte[] t = e[l * 3 + 1], f = e[l * 3 + 2];
            if (rt != null && rf != null && rt.length == t.length && rf.length == f.length) {
                for (int i = 0; i < t.length; i++) if ((t[i] & 0xFF) == 255 && (rt[i] & 0xFF) == 255) f[i] = rf[i];
            }
        }
        int n = d.cols[1] * d.rows[1];
        if (mobile) {
            byte[] c = new byte[n];
            for (int i = 0; i < n; i++) {
                int code = (d.collisionPacked[i / 4] >> ((i % 4) * 2)) & 3;
                c[i] = (byte) (code - 1); // 255 nothing, 0 solid, 1 deadly, 2
            }
            e[collE] = c;
        } else {
            byte[] c = new byte[(n + 3) / 4];
            System.arraycopy(d.collisionPacked, 0, c, 0, Math.min(c.length, d.collisionPacked.length));
            e[collE] = c;
        }
        e[recE] = records(d.records);
        return e;
    }

    /** Actor records in the level format: u8 word count, then the words (16 bit, low byte first). */
    public static byte[] records(List<short[]> records) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (short[] r : javaRecords(records)) {
            if (r.length > 255) throw new IllegalArgumentException("record of kind " + r[0] + " has " + r.length + " words");
            out.write(r.length);
            for (short w : r) {
                out.write(w & 0xFF);
                out.write((w >> 8) & 0xFF);
            }
        }
        return out.toByteArray();
    }

    /** The records the Java game reads: all but the editor's own pseudo kinds (layer switches). */
    public static List<short[]> javaRecords(List<short[]> records) {
        List<short[]> out = new ArrayList<short[]>();
        for (short[] r : records) if (r.length > 0 && r[0] != LevelData.KIND_LAYER_SWITCH) out.add(r);
        return out;
    }
}
