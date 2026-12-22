package unleashed.editor;

import java.io.IOException;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.LevelData;

/**
 * The Java port's stages in the editor: which levels can be opened, how the port's level numbers map
 * onto each build's own, and the {@link JavaStageSource} in use (the level-pack reader and writer;
 * until another is installed, {@link JarStageSource}).
 */
public final class JavaStages {
    private JavaStages() {}

    /** The 240x320 stages the port plays (unleashed.stages125.Stages125.MAZURI_1, CHUNNAN_3). */
    public static final int MAZURI_1 = 8, CHUNNAN_3 = 9;
    /** The day stages the editor opens, in the stage selection's order. */
    public static final int[] LEVELS = {0, 2, 9, 3, 5, 8};
    /** The 240x320 build's own level number of each port level 8, 9. */
    private static final int[] MOBILE_LEVEL = {8, 2};

    private static JavaStageSource source;

    /** The source in use. */
    public static synchronized JavaStageSource source() {
        if (source == null) source = new JarStageSource(); // the level-pack reader / writer (docs/STAGE-FORMAT.md)
        return source;
    }

    /** Installs a level-pack reader / writer (null: back to {@link JarStageSource}). */
    public static synchronized void install(JavaStageSource s) {
        source = s;
    }

    /** True for a 240x320 stage (8, 9). */
    public static boolean isMobile(int javaLevel) {
        return javaLevel == MAZURI_1 || javaLevel == CHUNNAN_3;
    }

    /** The build of port level {@code javaLevel}. */
    public static GameVariant variant(int javaLevel) {
        return isMobile(javaLevel) ? GameVariant.MOBILE : GameVariant.CLASSIC;
    }

    /** That build's own level number of port level {@code javaLevel}. */
    public static int buildLevel(int javaLevel) {
        if (isMobile(javaLevel)) return MOBILE_LEVEL[javaLevel - MAZURI_1];
        if (javaLevel < 0 || javaLevel >= GameVariant.CLASSIC.levelCount) throw new IllegalArgumentException("no Java port level " + javaLevel);
        return javaLevel;
    }

    /** The port level of a build's level, or -1 if the port doesn't play it. */
    public static int javaLevel(GameVariant v, int buildLevel) {
        if (v == GameVariant.CLASSIC) return buildLevel >= 0 && buildLevel < v.levelCount ? buildLevel : -1;
        for (int i = 0; i < MOBILE_LEVEL.length; i++) if (MOBILE_LEVEL[i] == buildLevel) return MAZURI_1 + i;
        return -1;
    }

    /** True if the build's files for port level {@code javaLevel} are here (the 240x320 jar for 8 and 9). */
    public static boolean available(int javaLevel) {
        return unleashed.advance.stage.GameData.available(variant(javaLevel));
    }

    /** The port level a document plays as: its own, its first import's, or its tileset's first day stage. */
    public static int levelOf(StageDoc doc) {
        if (doc.javaLevel >= 0) return doc.javaLevel;
        for (Section s : doc.sections) {
            if (s.imported != null) {
                int l = javaLevel(doc.variant, s.imported.level);
                if (l >= 0) return l;
            }
        }
        for (int l : LEVELS) {
            if (variant(l) == doc.variant && doc.variant.tileset(buildLevel(l)) == doc.tileset) return l;
        }
        return -1;
    }

    /** The original of port level {@code javaLevel} as a document (an import of it). */
    public static StageDoc open(int javaLevel) {
        StageDoc doc = StageDoc.fromOriginal(variant(javaLevel), buildLevel(javaLevel));
        doc.javaLevel = javaLevel;
        return doc;
    }

    /** A player's stage file as a document. */
    public static StageDoc read(byte[] file) throws IOException {
        LevelData d = source().read(file);
        return StageDoc.fromLevel(d, javaLevel(d.variant, d.levelIndex));
    }

    /** The document's stage as the player's own file. */
    public static byte[] save(StageDoc doc) throws IOException {
        LevelData d = DocBuilder.level(doc, null);
        if (doc.name != null) d.name = doc.name;
        return source().save(d);
    }
}
