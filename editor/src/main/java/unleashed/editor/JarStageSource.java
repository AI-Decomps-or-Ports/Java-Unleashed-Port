package unleashed.editor;

import java.io.File;
import java.io.IOException;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.LevelData;
import unleashed.stages.pack.PackFile;
import unleashed.stages.pack.Stage;
import unleashed.stages.pack.StageCodec;
import unleashed.stages.pack.StageFormat;
import unleashed.stages.pack.StageOverride;

/**
 * The Java port's level-pack reader and writer (docs/STAGE-FORMAT.md), the {@link JavaStageSource}
 * in use unless another is installed. It reads the jar's level packs with the game's own pack layout
 * (unleashed.stages.pack.PackFile: segments, flag bytes, the 240x320 build's LZMA entries) and gives
 * their entries as they are in the jar: no level fixes, no conversion. A stage file is the level's
 * entries as a one-file pack in the game's own layout plus one entry saying what it is
 * (StageCodec.stageFile): exactly what the game's test-play hook (StageOverride.testPlay) reads.
 *
 * <p>Load then save then read gives the jar's entries back byte for byte, for every level of both
 * builds (tested in JarStageSourceTest).
 */
public final class JarStageSource implements JavaStageSource {
    private final PackFile.Source classic, mobile;

    /** Reads the builds' files through GameData (the installed game files, and the other build's if added). */
    public JarStageSource() {
        this(gameData(GameVariant.CLASSIC), gameData(GameVariant.MOBILE));
    }

    /** Reads the 176x220 and 240x320 jars (or folders of their files); either may be null. */
    public JarStageSource(File classicJar, File mobileJar) throws IOException {
        this(classicJar != null ? PackFile.fileSource(classicJar) : null, mobileJar != null ? PackFile.fileSource(mobileJar) : null);
    }

    /** Reads the two builds' files from these sources; either may be null. */
    public JarStageSource(PackFile.Source classic, PackFile.Source mobile) {
        this.classic = classic;
        this.mobile = mobile;
    }

    private static PackFile.Source gameData(final GameVariant v) {
        return new PackFile.Source() {
            @Override
            public byte[] read(String name) throws IOException {
                return GameData.read(v, "/" + name);
            }
        };
    }

    /** The build's level pack entries of port level {@code level}, as stored in its jar (unpacked). */
    public byte[][] entries(int level) throws IOException {
        return PackFile.read(StageOverride.jarPack(level), source(level)).payloads();
    }

    /**
     * Port level {@code level} as the byte-exact stage model (unleashed.stages.pack.Stage): saved
     * unchanged with StageCodec.toJarFiles it gives the jar's own files.
     */
    public Stage loadStage(int level) throws IOException {
        Stage s = StageCodec.read(StageOverride.formatOf(level), StageOverride.jarPack(level), source(level));
        s.level = level;
        return s;
    }

    private PackFile.Source source(int level) throws IOException {
        PackFile.Source src = JavaStages.isMobile(level) ? mobile : classic;
        if (src == null) {
            throw new IOException(StageDoc.missing(JavaStages.variant(level)));
        }
        return src;
    }

    @Override
    public LevelData load(int level) throws IOException {
        GameVariant v = JavaStages.variant(level);
        byte[][] e = entries(level);
        StageCodec.fromPayloads(format(v), e); // the layout is checked here, with the reason when it is wrong
        return LevelData.fromEntries(v, JavaStages.buildLevel(level), e);
    }

    @Override
    public byte[] save(LevelData stage) throws IOException {
        StageFormat f = format(stage.variant);
        byte[][] e = LevelEntries.of(stage);
        if (f == StageFormat.CLASSIC_176 && e[6].length == 0) {
            e[6] = e[3].clone(); // entry 6 (unread): the ground's header, as in every stage of the jar
        }
        if (e[f.tasksEntry()].length == 0) {
            e[f.tasksEntry()] = new byte[] {0}; // no level tasks
        }
        StageCodec.fromPayloads(f, e); // a stage the game could not read is not written
        int javaLevel = JavaStages.javaLevel(stage.variant, stage.levelIndex);
        return StageCodec.stageFile(e, f, javaLevel, stage.levelIndex, stage.name);
    }

    @Override
    public LevelData read(byte[] file) throws IOException {
        StageCodec.StageFile f = StageCodec.parseStageFile(file);
        GameVariant v = f.format == StageFormat.MOBILE_240 ? GameVariant.MOBILE : GameVariant.CLASSIC;
        int buildLevel = f.buildLevel >= 0 ? f.buildLevel : f.level >= 0 ? JavaStages.buildLevel(f.level) : -1;
        if (buildLevel < 0 || buildLevel >= v.levelCount) {
            throw new IOException("the stage file does not say which level it is");
        }
        StageCodec.fromPayloads(f.format, f.entries);
        LevelData d = LevelData.fromEntries(v, buildLevel, f.entries);
        d.name = f.name == null || f.name.isEmpty() ? null : f.name;
        return d;
    }

    static StageFormat format(GameVariant v) {
        return v == GameVariant.MOBILE ? StageFormat.MOBILE_240 : StageFormat.CLASSIC_176;
    }
}
