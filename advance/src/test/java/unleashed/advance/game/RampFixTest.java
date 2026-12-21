package unleashed.advance.game;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.physics.Buttons;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageLoader;
import unleashed.levelfix.LevelPatches;

/**
 * F-ART8 (docs/GAME-CHANGES.md, level fixes): Chun-Nan act 1, the hidden floor under the vine,
 * the bridge and the ramp up to the dragon loop. From that floor the player must go up onto the
 * bridge and the ramp, never into the pocket under the ramp. Needs the player's game jar.
 */
public class RampFixTest {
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

    /** Runs Chun-Nan 1 from (x, y) with {@code buttons} held; returns the positions, one per frame. */
    private static List<int[]> run(boolean fix, int x, int y, int frames, int buttons) throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        boolean old = LevelPatches.enabled;
        LevelPatches.enabled = fix;
        try {
            AdvanceStage a = new AdvanceStage(StageLoader.load(0), unleashed.advance.physics.Tuning.unleashed(), 3, e -> { });
            a.teleport(x, y);
            List<int[]> out = new ArrayList<int[]>();
            for (int f = 0; f < frames; f++) {
                a.step(buttons);
                out.add(new int[] {a.player().x(), a.player().y()});
            }
            return out;
        } finally {
            LevelPatches.enabled = old;
        }
    }

    /** True once the player is on the ramp's upper half or past the loop's foot (x >= 3020, y <= 215). */
    private static boolean wentUp(List<int[]> path) {
        for (int[] p : path) if (p[0] >= 3020 && p[1] <= 215) return true;
        return false;
    }

    private static boolean underTheRamp(List<int[]> path) {
        for (int[] p : path) if (p[0] > 2950 && p[0] < 3030 && p[1] >= 268 && p[1] <= 276) return true;
        return false;
    }

    @Test
    public void withoutTheFixTheFloorLeadsUnderTheRamp() throws Exception {
        List<int[]> p = run(false, 2700, 271, 150, Buttons.RIGHT);
        assertTrue("the original data: stuck under the ramp", underTheRamp(p) && !wentUp(p));
    }

    @Test
    public void runningOnTheHiddenFloorGoesUpTheRamp() throws Exception {
        for (int x : new int[] {2560, 2700, 2790}) {
            List<int[]> p = run(true, x, 271, 200, Buttons.RIGHT);
            assertTrue("from x " + x + ": up the ramp", wentUp(p));
            assertTrue("from x " + x + ": never under it", !underTheRamp(p));
        }
    }

    @Test
    public void boostingOnTheHiddenFloorGoesUpTheRamp() throws Exception {
        List<int[]> p = run(true, 2600, 271, 120, Buttons.RIGHT | Buttons.BOOST);
        assertTrue(wentUp(p) && !underTheRamp(p));
    }

    @Test
    public void theVineRouteIsUnchanged() throws Exception {
        List<int[]> a = run(false, 2540, 78, 160, Buttons.RIGHT);
        List<int[]> b = run(true, 2540, 78, 160, Buttons.RIGHT);
        for (int i = 0; i < a.size(); i++) {
            assertTrue("frame " + i, a.get(i)[0] == b.get(i)[0] && a.get(i)[1] == b.get(i)[1]);
        }
        assertTrue(wentUp(b));
    }

    @Test
    public void jumpingOffTheVineLandsOnTheRamp() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        boolean old = LevelPatches.enabled;
        try {
            LevelPatches.enabled = true;
            AdvanceStage a = new AdvanceStage(StageLoader.load(0), unleashed.advance.physics.Tuning.unleashed(), 3, e -> { });
            a.teleport(2700, 259);
            List<int[]> out = new ArrayList<int[]>();
            for (int f = 0; f < 160; f++) {
                a.step(Buttons.RIGHT | (f >= 2 && f < 6 ? Buttons.JUMP : 0));
                out.add(new int[] {a.player().x(), a.player().y()});
            }
            assertTrue(wentUp(out) && !underTheRamp(out));
        } finally {
            LevelPatches.enabled = old;
        }
    }

    @Test
    public void onlyChunNanOneChanges() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        for (int lv : new int[] {2, 3, 5}) {
            boolean old = LevelPatches.enabled;
            try {
                LevelPatches.enabled = false;
                Stage a = StageLoader.load(lv);
                LevelPatches.enabled = true;
                Stage b = StageLoader.load(lv);
                assertTrue("level " + lv, a.groundPaths().size() == b.groundPaths().size() && a.objects().size() == b.objects().size());
            } finally {
                LevelPatches.enabled = old;
            }
        }
    }
}
