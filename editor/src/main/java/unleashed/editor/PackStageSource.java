package unleashed.editor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.LevelData;

/**
 * The built-in stand-in {@link JavaStageSource} (until the level-pack reader / writer is installed with
 * {@link JavaStages#install}): a stage file is the level's entries ({@link LevelEntries}) in the game's
 * own pack layout (u16 entry count, u16 segment count 1, u16 first entry 0, s32 offsets, each entry a
 * flag byte 0 then its payload), plus one last entry saying what it is: "UJSTAGE1", the build (0 176x220,
 * 1 240x320), that build's level number, and the stage's name (UTF-8).
 */
public final class PackStageSource implements JavaStageSource {
    static final byte[] MAGIC = "UJSTAGE1".getBytes(StandardCharsets.US_ASCII);

    @Override
    public LevelData load(int level) throws IOException {
        GameVariant v = JavaStages.variant(level);
        if (!GameData.available(v)) throw new IOException(StageDoc.missing(v));
        StageDoc.use(v);
        return LevelData.load(JavaStages.buildLevel(level));
    }

    @Override
    public byte[] save(LevelData stage) throws IOException {
        byte[][] e = LevelEntries.of(stage);
        byte[] name = (stage.name == null ? "" : stage.name).getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream info = new ByteArrayOutputStream();
        info.write(MAGIC, 0, MAGIC.length);
        info.write(stage.variant == GameVariant.MOBILE ? 1 : 0);
        info.write(stage.levelIndex);
        info.write(name, 0, name.length);
        byte[][] all = new byte[e.length + 1][];
        System.arraycopy(e, 0, all, 0, e.length);
        all[e.length] = info.toByteArray();
        return pack(all);
    }

    @Override
    public LevelData read(byte[] file) throws IOException {
        byte[][] all = unpack(file);
        byte[] info = all.length > 0 ? all[all.length - 1] : null;
        if (info == null || info.length < MAGIC.length + 2 || !startsWith(info, MAGIC)) throw new IOException("not a stage file");
        GameVariant v = info[MAGIC.length] == 1 ? GameVariant.MOBILE : GameVariant.CLASSIC;
        int level = info[MAGIC.length + 1] & 0xFF;
        byte[][] e = new byte[all.length - 1][];
        System.arraycopy(all, 0, e, 0, e.length);
        LevelData d = LevelData.fromEntries(v, level, e);
        String name = new String(info, MAGIC.length + 2, info.length - MAGIC.length - 2, StandardCharsets.UTF_8);
        d.name = name.isEmpty() ? null : name;
        return d;
    }

    /** Entries in the game's pack layout (one segment). */
    static byte[] pack(byte[][] entries) {
        int n = entries.length, at = 6 + 4 * (n + 1);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        u16(out, n);
        u16(out, 1);
        u16(out, 0);
        for (int i = 0; i <= n; i++) {
            s32(out, at);
            if (i < n) at += entries[i].length == 0 ? 0 : entries[i].length + 1;
        }
        for (byte[] p : entries) {
            if (p.length == 0) continue;
            out.write(0);
            out.write(p, 0, p.length);
        }
        return out.toByteArray();
    }

    static byte[][] unpack(byte[] f) throws IOException {
        if (f == null || f.length < 6 || u16(f, 2) != 1 || u16(f, 4) != 0) throw new IOException("not a stage file");
        int n = u16(f, 0);
        if (f.length < 6 + 4 * (n + 1)) throw new IOException("stage file cut short");
        byte[][] e = new byte[n][];
        for (int i = 0; i < n; i++) {
            int from = s32(f, 6 + 4 * i), to = s32(f, 6 + 4 * (i + 1));
            if (from < 0 || to > f.length || to < from) throw new IOException("stage file damaged at entry " + i);
            e[i] = to - from <= 1 ? new byte[0] : java.util.Arrays.copyOfRange(f, from + 1, to);
        }
        return e;
    }

    private static boolean startsWith(byte[] b, byte[] p) {
        for (int i = 0; i < p.length; i++) if (b[i] != p[i]) return false;
        return true;
    }

    private static void u16(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write((v >> 8) & 0xFF);
    }

    private static void s32(ByteArrayOutputStream o, int v) {
        for (int i = 0; i < 4; i++) o.write((v >> (8 * i)) & 0xFF);
    }

    private static int u16(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8;
    }

    private static int s32(byte[] b, int at) {
        return (b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8 | (b[at + 2] & 0xFF) << 16 | (b[at + 3] & 0xFF) << 24;
    }
}
