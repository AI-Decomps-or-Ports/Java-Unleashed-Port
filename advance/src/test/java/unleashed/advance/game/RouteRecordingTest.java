package unleashed.advance.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.InputStream;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.physics.Tuning;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.StageLoader;

/**
 * Route proofs: for each Advance day stage, a recorded button stream (frame numbers and button
 * bits only, made with {@code desktop route-search}, docs/ADVANCE.md "Route proofs") played from
 * the start on the real runner reaches the goal through every checkpoint, without losing a life.
 * A change to the physics, the stage conversion or the runner that breaks a route shows up here;
 * re-record with the tool when a change is meant to alter the route. Skipped without the game jar.
 */
public class RouteRecordingTest {
    private static boolean haveJar;

    @BeforeClass
    public static void installJar() throws Exception {
        String path = System.getProperty("unleashed.gameJar");
        if (path == null || path.isEmpty()) path = System.getenv("UNLEASHED_GAME_JAR");
        if (path == null || path.isEmpty()) path = "/home/claude/gamefiles/game.jar";
        File jar = new File(path);
        haveJar = jar.isFile() || jar.isDirectory();
        if (haveJar) GameData.installPath(jar);
    }

    static InputRecording recording(int level) throws Exception {
        InputStream in = RouteRecordingTest.class.getResourceAsStream("/unleashed/advance/routes/level" + level + ".rec");
        Assume.assumeTrue("no recording for level " + level + " yet", in != null);
        try {
            InputRecording r = InputRecording.read(in);
            assertEquals(level, r.level);
            return r;
        } finally {
            in.close();
        }
    }

    private void check(int level) throws Exception {
        Assume.assumeTrue("game jar missing", haveJar);
        InputRecording rec = recording(level);
        AdvanceStage s = new AdvanceStage(StageLoader.load(level), Tuning.unleashed(), 3, null);
        int[] b = rec.perFrame();
        for (int f = 0; f < b.length + AdvanceStage.GOAL_FRAMES + 10 && s.status() == AdvanceStage.RUNNING; f++) {
            s.step(f < b.length ? b[f] : 0);
            assertTrue("level " + level + ": no death (update " + f + " at " + s.player().x() + "," + s.player().y() + ")", !s.player().isDead());
        }
        int status = s.status();
        assertEquals("level " + level + " ends cleared (frames " + s.frames() + ", at " + s.player().x() + "," + s.player().y() + ")",
                AdvanceStage.CLEARED, status);
        assertTrue("no life lost", s.lives() >= 3);
        assertEquals("every checkpoint", s.checkpointCount(), s.checkpointsReached());
        assertTrue(s.frames() <= rec.end + AdvanceStage.GOAL_FRAMES + 10);
    }

    @Test public void chunNan1() throws Exception { check(0); }
    @Test public void apotos1() throws Exception { check(2); }
    @Test public void apotos2() throws Exception { check(3); }
    @Test public void spagonia1() throws Exception { check(5); }
}
