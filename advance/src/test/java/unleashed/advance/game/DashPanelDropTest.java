package unleashed.advance.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.physics.Tuning;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.StageLoader;

/**
 * Floor dash panels touched in the air put the player on the ground they stand on, as the original's
 * (Actor.updatePlayerLauncher, variants 40 / 44: Player.dropUntilGroundContact). Apotos act 1's goal:
 * with no button pressed, the last spring (#54) sends Sonic up past dash panel #86 from below; the
 * original drops him onto the grind rail the panel stands on and runs him along it to the goal. Before
 * the fix the panel launched him at his own height, under the rail, into the leftward boost rings and
 * back onto the spring, round and round for ever (the owner's 0.3.0 video; 0.2.5 did the same).
 * Skipped without the game jar.
 */
public class DashPanelDropTest {
    private static boolean haveJar;

    @BeforeClass
    public static void installJar() throws Exception {
        String path = System.getProperty("unleashed.gameJar");
        if (path == null || path.isEmpty()) path = System.getenv("UNLEASHED_GAME_JAR");
        if (path == null || path.isEmpty()) path = "../game-files/game.jar";
        File jar = new File(path);
        haveJar = jar.isFile() || jar.isDirectory();
        if (haveJar) GameData.installPath(jar);
    }

    @Test
    public void apotos1LastSpringReachesTheGoalWithNoButtons() throws Exception {
        Assume.assumeTrue("game jar missing", haveJar);
        AdvanceStage s = new AdvanceStage(StageLoader.load(2), Tuning.unleashed(), 3, null);
        s.eventLog = new ArrayList<>();
        s.teleport(2414, 262); // on the spring by the tall wall, under the goal ledge
        int springs = 0;
        for (int f = 0; f < 600 && s.status() == AdvanceStage.RUNNING; f++) {
            s.step(0);
            assertTrue("no death (update " + f + ")", !s.player().isDead());
        }
        for (String e : s.eventLog) if (e.contains("SPRING #54")) springs++;
        assertEquals("cleared with no buttons (ended at " + s.player().x() + "," + s.player().y() + "; log " + s.eventLog + ")",
                AdvanceStage.CLEARED, s.status());
        assertEquals("the spring fires once, not round and round", 1, springs);
        boolean dropped = false, rail = false;
        for (String e : s.eventLog) {
            if (e.contains("dash panel #") && e.contains("onto the ground")) dropped = true;
            if (dropped && e.contains("ride 1 path")) rail = true;
        }
        assertTrue("dash panel #86 puts Sonic on the rail: " + s.eventLog, dropped && rail);
    }

    @Test
    public void apotos1FromTheLeftwardBoostRingsToo() throws Exception {
        // the way the owner's run came in: thrown left through the boost rings onto the spring
        Assume.assumeTrue("game jar missing", haveJar);
        AdvanceStage s = new AdvanceStage(StageLoader.load(2), Tuning.unleashed(), 3, null);
        s.teleport(2723, 262);
        for (int f = 0; f < 900 && s.status() == AdvanceStage.RUNNING; f++) s.step(0);
        assertEquals("cleared (ended at " + s.player().x() + "," + s.player().y() + ")", AdvanceStage.CLEARED, s.status());
    }
}
