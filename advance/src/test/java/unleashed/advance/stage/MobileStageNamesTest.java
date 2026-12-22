package unleashed.advance.stage;

import static org.junit.Assert.assertEquals;

import java.io.File;
import java.util.Map;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * The 240x320 build's (v1.2.5) stage names come from its own text ids (LoadedStage.name(): zones 168-171,
 * acts 164-166), not the 176x220 build's. Needs the owner's 240x320 jar (system property
 * unleashed.gameJar240, env UNLEASHED_GAME_JAR_240, or the usual path); skipped without it. The names are
 * the stage select's, as the stage descriptions in Unleashed Advance 2 (stages/*.json) carry them.
 */
public class MobileStageNamesTest {
    private static boolean haveJar;

    @BeforeClass
    public static void installJar() throws Exception {
        String path = System.getProperty("unleashed.gameJar240");
        if (path == null || path.isEmpty()) path = System.getenv("UNLEASHED_GAME_JAR_240");
        if (path == null || path.isEmpty()) path = "/home/claude/gamefiles/game_240x320_v125.jar";
        File jar = new File(path);
        haveJar = jar.isFile();
        if (haveJar) GameData.installPath(jar);
    }

    @AfterClass
    public static void restoreJar() throws Exception {
        // the other jar-backed tests expect the 176x220 build (they install it in their own @BeforeClass too)
        String path = System.getProperty("unleashed.gameJar");
        if (path == null || path.isEmpty()) path = System.getenv("UNLEASHED_GAME_JAR");
        if (path == null || path.isEmpty()) path = "/home/claude/gamefiles/game.jar";
        File jar = new File(path);
        if (jar.isFile() || jar.isDirectory()) GameData.installPath(jar);
    }

    @SuppressWarnings("unchecked")
    private static String name(int level) throws Exception {
        // no "name" field: the name comes from the jar's text, as for a fresh import
        LevelData d = StageDescription.toLevel((Map<String, Object>) Json.parse(
                "{\"format\":\"unleashed-stage\",\"version\":3,\"game\":\"240x320\",\"sections\":[{\"id\":\"o\",\"import\":{\"level\":"
                        + level + "}}]}"));
        return StageLoader.load(d).name();
    }

    @Test
    public void theSixDayStagesNamedByTheMobileTextIds() throws Exception {
        Assume.assumeTrue("240x320 jar not available", haveJar);
        assertEquals(GameVariant.MOBILE, GameVariant.current());
        // the 240x320 tilesets: 0 Chun-Nan, 1 Apotos, 2 Mazuri, 3 Spagonia; acts count the zone's earlier levels
        // (Werehog acts included: Chun-Nan's level 2 is its ACT 3)
        assertEquals("Chun-Nan ACT 1", name(0));
        assertEquals("Chun-Nan ACT 3", name(2));
        assertEquals("Apotos ACT 1", name(3));
        assertEquals("Apotos ACT 2", name(4));
        assertEquals("Spagonia ACT 1", name(6));
        assertEquals("Mazuri ACT 1", name(8));
    }
}
