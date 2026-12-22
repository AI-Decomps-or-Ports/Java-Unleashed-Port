package unleashed.editor;

import java.io.IOException;
import unleashed.advance.stage.LevelData;

/**
 * Where the Java port's stages come from and go to: the originals in the player's jar(s), and the
 * player's own stage files. The editor works on {@link LevelData} (one level's raw contents, the way
 * the game reads them); {@link JavaStages#source()} is the source in use.
 *
 * <p>Levels use the Java port's numbers: 0-7 the 176x220 game's levels (its level pack {@code /12+level},
 * 16 px tiles, {@code GameVariant.CLASSIC}); 8 Mazuri 1 and 9 Chun-Nan 3, the 240x320 stages
 * (docs/STAGES125.md), in the 240x320 jar's own layout as Stages125 reads it before converting
 * ({@code GameVariant.MOBILE}, 20 px tiles; its level packs 20 and 14). A stage file never holds
 * anything the player's jar doesn't (ids, positions, params), and nothing is ever written into a jar.
 */
public interface JavaStageSource {
    /** Original level {@code level} (port numbering, above) from the player's jar(s). */
    LevelData load(int level) throws IOException;

    /** The player's own stage file for {@code stage}. */
    byte[] save(LevelData stage) throws IOException;

    /** A stage file written by {@link #save} back as level data. */
    LevelData read(byte[] file) throws IOException;
}
