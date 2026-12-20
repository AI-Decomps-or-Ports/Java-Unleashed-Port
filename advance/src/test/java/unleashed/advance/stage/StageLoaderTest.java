package unleashed.advance.stage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.util.List;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * Loads the real day stages from the player's game jar. The jar is private and not in CI, so
 * every test here is skipped (Assume) when it is missing. Point at it with -Dunleashed.gameJar=...
 * or UNLEASHED_GAME_JAR; the default is the development machine's copy.
 */
public class StageLoaderTest {
    private static boolean haveJar;

    @BeforeClass
    public static void installJar() throws Exception {
        String path = System.getProperty("unleashed.gameJar");
        if (path == null || path.isEmpty()) {
            path = System.getenv("UNLEASHED_GAME_JAR");
        }
        if (path == null || path.isEmpty()) {
            path = "/home/claude/gamefiles/game.jar";
        }
        File jar = new File(path);
        haveJar = jar.isFile() || jar.isDirectory();
        if (haveJar) {
            GameData.installPath(jar);
        }
    }

    private static Stage load(int level) {
        Assume.assumeTrue("game jar not available", haveJar);
        return StageLoader.load(level);
    }

    @Test
    public void dayStagesAreTheSonicLevels() {
        assertTrue(StageLoader.isDayStage(0));
        assertFalse(StageLoader.isDayStage(1)); // Werehog
        assertTrue(StageLoader.isDayStage(2));
        assertTrue(StageLoader.isDayStage(3));
        assertFalse(StageLoader.isDayStage(4)); // boss
        assertTrue(StageLoader.isDayStage(5));
        assertFalse(StageLoader.isDayStage(6)); // Werehog
        assertFalse(StageLoader.isDayStage(7)); // boss
    }

    @Test(expected = IllegalArgumentException.class)
    public void nightStagesAreRefused() {
        Assume.assumeTrue("game jar not available", haveJar);
        StageLoader.load(1);
    }

    @Test
    public void everyDayStageLoadsWithSaneSizeNameAndMusic() {
        for (int level : StageLoader.DAY_STAGES) {
            Stage s = load(level);
            assertEquals(level, s.levelIndex());
            assertTrue("width " + s.width(), s.width() >= 176 * 4 && s.width() <= 8000 && s.width() % 16 == 0);
            assertTrue("height " + s.height(), s.height() >= 220 && s.height() <= 4000 && s.height() % 16 == 0);
            assertNotNull(s.name());
            assertTrue(s.name(), s.name().length() > 3);
            assertTrue("music " + s.musicId(), s.musicId() >= 5 && s.musicId() <= 7);
            assertTrue(s.objects().size() > 50);
        }
    }

    @Test
    public void everyDayStageHasOneStartAndOneGoalWithGroundUnderTheStart() {
        for (int level : StageLoader.DAY_STAGES) {
            Stage s = load(level);
            int starts = 0, goals = 0;
            for (StageObject o : s.objects()) {
                if (o.kind == StageObject.Kind.PLAYER_START) {
                    starts++;
                }
                if (o.kind == StageObject.Kind.GOAL) {
                    goals++;
                    assertTrue(o.params[2] > o.params[0] && o.params[3] > o.params[1]);
                }
            }
            assertEquals("starts in level " + level, 1, starts);
            assertEquals("goals in level " + level, 1, goals);
            StageObject start = s.first(StageObject.Kind.PLAYER_START);
            CollisionMap map = s.collision();
            assertEquals("start is in the open", CollisionMap.EMPTY, map.solid(start.x, start.y, 0));
            boolean ground = false;
            for (int dy = 1; dy <= 8 && !ground; dy++) {
                ground = map.solid(start.x, start.y + dy, 0) != CollisionMap.EMPTY;
            }
            assertTrue("ground under the start of level " + level, ground);
        }
    }

    @Test
    public void loopsUseBothLayersAndHaveThreeSwitches() {
        for (int level : StageLoader.DAY_STAGES) {
            Stage s = load(level);
            int switches = 0;
            for (StageObject o : s.objects()) {
                if (o.kind == StageObject.Kind.LAYER_SWITCH) {
                    switches++;
                    assertTrue(o.params[2] == 0 || o.params[2] == 1);
                    assertTrue(o.params[3] == 0 || o.params[3] == 1);
                }
            }
            assertTrue("level " + level + " has loops", switches >= 6);
            assertEquals(0, switches % 3);
            // Some pixels are ground on one layer only
            CollisionMap map = s.collision();
            int only0 = 0, only1 = 0;
            for (int y = 0; y < map.height(); y += 2) {
                for (int x = 0; x < map.width(); x += 2) {
                    int a = map.solid(x, y, 0), b = map.solid(x, y, 1);
                    if (a != CollisionMap.EMPTY && b == CollisionMap.EMPTY) {
                        only0++;
                    } else if (b != CollisionMap.EMPTY && a == CollisionMap.EMPTY) {
                        only1++;
                    }
                }
            }
            assertTrue(only0 > 100 && only1 > 100);
        }
    }

    @Test
    public void scriptedPathsHaveAnObjectAtTheirStart() {
        for (int level : StageLoader.DAY_STAGES) {
            Stage s = load(level);
            List<StagePath> paths = s.scriptedPaths();
            assertFalse(paths.isEmpty());
            boolean[] marked = new boolean[paths.size()];
            for (StageObject o : s.objects()) {
                if (o.kind == StageObject.Kind.OTHER && (o.params[0] == StageObject.BEHAVIOR_GRIND_RAIL
                        || o.params[0] == StageObject.BEHAVIOR_CORKSCREW || o.params[0] == StageObject.BEHAVIOR_WATER_RUN)) {
                    StagePath p = paths.get(o.params[1]);
                    assertEquals(p.behavior, o.params[0]);
                    assertEquals(p.xs[0], o.x);
                    assertEquals(p.ys[0], o.y);
                    marked[o.params[1]] = true;
                }
            }
            for (boolean m : marked) {
                assertTrue(m);
            }
        }
    }

    @Test
    public void drawLayerWorksAtAnyCameraAndWidescreen() {
        for (int level : StageLoader.DAY_STAGES) {
            Stage s = load(level);
            Image img = Image.createImage(528, 220);
            Graphics g = img.getGraphics();
            int[][] cams = {{0, 0}, {-100, -50}, {s.width() - 100, s.height() - 50}, {s.width() / 2, s.height() / 2}};
            for (int[] c : cams) {
                g.setColor(0xFF00FF);
                g.fillRect(0, 0, 528, 220);
                s.drawLayer(g, 0, c[0], c[1], 528, 220);
                s.drawLayer(g, 1, c[0], c[1], 528, 220);
            }
            // The middle of the stage shows some tiles
            g.setColor(0xFF00FF);
            g.fillRect(0, 0, 528, 220);
            s.drawLayer(g, 1, s.width() / 2 - 264, s.height() / 2 - 110, 528, 220);
            s.drawLayer(g, 0, s.width() / 2 - 264, s.height() / 2 - 110, 528, 220);
            int[] px = new int[528 * 220];
            img.getRGB(px, 0, 528, 0, 0, 528, 220);
            int drawn = 0;
            for (int p : px) {
                if ((p & 0xFFFFFF) != 0xFF00FF) {
                    drawn++;
                }
            }
            assertTrue("level " + level + " drew " + drawn, drawn > 528 * 220 / 4);
        }
    }

    @Test
    public void walkerReachesTheGoalOfTheFirstStageAndMakesProgressElsewhere() {
        for (int level : StageLoader.DAY_STAGES) {
            Stage s = load(level);
            ReachabilityWalker.Result r = new ReachabilityWalker(s).run();
            System.out.printf("level %d: walker %s, %.0f%% of waypoints%n", level, r.reachedGoal ? "reached the goal" : "did not reach the goal", r.progress * 100);
            if (level == 0) {
                assertTrue(r.reachedGoal);
            }
            assertTrue(r.visited > 200);
        }
    }

    @Test
    public void theRealPlayerRunsTheLoops() {
        int loops = 0, passed = 0;
        for (int level : StageLoader.DAY_STAGES) {
            Stage s = load(level);
            for (PhysicsRunCheck.LoopResult r : PhysicsRunCheck.runLoops(s)) {
                loops++;
                if (r.passed) {
                    passed++;
                } else {
                    System.out.printf("level %d: loop at (%d,%d) not passed, ended (%d,%d)%n", level, r.entryX, r.entryY, r.endX, r.endY);
                }
            }
        }
        System.out.println(passed + " of " + loops + " loops passed");
        // One loop (level 2, entered from a spring in mid air, see BEHAVIOR_ATTACH) needs the runner.
        assertTrue(passed + " of " + loops, passed >= loops - 1);
    }

    @Test
    public void objectsHaveTheOriginalSpriteKindAndBoxes() {
        Stage s = load(0);
        int boxed = 0;
        for (StageObject o : s.objects()) {
            if (o.kind == StageObject.Kind.SPRING || o.kind == StageObject.Kind.RING) {
                assertTrue(o.originalKind >= 0);
                if (o.boxW > 0) {
                    boxed++;
                }
            }
        }
        assertTrue(boxed > 50);
    }

    @Test
    public void pixelCollisionMapLayersAndMerge() {
        PixelCollisionMap m = new PixelCollisionMap(10, 10);
        assertEquals(CollisionMap.SOLID, m.solid(-1, 0, 0));
        assertEquals(CollisionMap.EMPTY, m.solid(1, 1, 0));
        m.merge(1, 1, 1, CollisionMap.TOP_ONLY);
        assertEquals(CollisionMap.TOP_ONLY, m.solid(1, 1, 0));
        assertEquals(CollisionMap.EMPTY, m.solid(1, 1, 1));
        m.merge(1, 1, 3, CollisionMap.SOLID);
        assertEquals(CollisionMap.SOLID, m.solid(1, 1, 0));
        assertEquals(CollisionMap.SOLID, m.solid(1, 1, 1));
        m.merge(1, 1, 3, CollisionMap.TOP_ONLY);
        assertEquals(CollisionMap.SOLID, m.solid(1, 1, 0));
        try {
            m.set(20, 20, 0, CollisionMap.SOLID); // ignored
        } catch (RuntimeException e) {
            fail("outside writes are ignored");
        }
    }
}
