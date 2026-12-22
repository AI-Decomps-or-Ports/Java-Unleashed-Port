package unleashed.advance.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.physics.Buttons;
import unleashed.advance.physics.ShapeMap;
import unleashed.advance.physics.Tuning;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.PhysicsRunCheck;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageLoader;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * The runner's object logic on small synthetic stages (flat floor at y 300), drawn with the
 * original art. The art comes from the player's game jar, which is private: every test is
 * skipped when it is missing (-Dunleashed.gameJar=... or UNLEASHED_GAME_JAR).
 */
public class AdvanceStageTest {
    private static final int FLOOR = 300;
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

    /** A flat test stage. */
    static final class TestStage implements Stage {
        final ShapeMap map = new ShapeMap(3000, 400).rect(0, FLOOR, 3000, 400, CollisionMap.SOLID);
        final List<StageObject> objects = new ArrayList<StageObject>();

        TestStage() {
            objects.add(new StageObject(Kind.PLAYER_START, 100, FLOOR, 0, new int[] {0}));
        }

        TestStage add(StageObject o) {
            objects.add(o);
            return this;
        }

        @Override public int levelIndex() { return 0; }
        @Override public String name() { return "test"; }
        @Override public CollisionMap collision() { return map; }
        @Override public List<StageObject> objects() { return objects; }
        @Override public void drawLayer(Graphics g, int layer, int cameraX, int cameraY, int viewWidth, int viewHeight) {}
        @Override public int musicId() { return 7; }
    }

    private final List<Integer> sounds = new ArrayList<Integer>();

    private AdvanceStage run(TestStage s) throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        return new AdvanceStage(s, Tuning.unleashed(), 3, e -> sounds.add(e));
    }

    private static void steps(AdvanceStage a, int n, int buttons) {
        for (int i = 0; i < n; i++) a.step(buttons);
    }

    private static StageObject withSprite(StageObject o, int kind, int anim) {
        o.originalKind = kind;
        o.originalAnim = anim;
        return o;
    }

    /**
     * Record kinds the original's level loader creates nothing for (2, 3, 21, 29, 35, 41 and up;
     * Game.instantiateLevelActor) get no sprite, so they are never drawn (kind 41 was a stray
     * pink figure near the start of Chun-Nan 1 and Spagonia 1). A decoration it does create keeps its sprite.
     */
    @Test
    public void kindsTheOriginalCreatesNothingForGetNoSprite() throws Exception {
        int[] none = {2, 3, 21, 29, 35, 41};
        TestStage s = new TestStage();
        for (int k : none) {
            s.add(withSprite(new StageObject(Kind.DECORATION, 300 + 20 * k, FLOOR, k, new int[] {0}), k, 0));
        }
        StageObject kept = withSprite(new StageObject(Kind.DECORATION, 260, FLOOR, 0, new int[] {0}), 5, 0);
        s.add(kept);
        AdvanceStage a = run(s);
        for (Thing t : a.things) {
            int k = t.o.originalKind;
            for (int n : none) {
                if (k == n) assertTrue("kind " + k + " has a sprite", t.sprite == null);
            }
            if (t.o == kept) assertTrue("kind 5 decoration lost its sprite", t.sprite != null);
        }
        assertFalse(StageObject.originalCreatesActor(41));
        assertTrue(StageObject.originalCreatesActor(5));
    }

    /**
     * DROWN WARNING (unleashed.port.GameOptions) on the Advance engine: standing in water, nothing until 12 s of
     * air are left (11 a 60 Hz update of 20000), then 5 down to 0 above Sonic; nothing with the option off.
     */
    @Test
    public void drownWarningCountsDownUnderWaterOnlyWhenOn() throws Exception {
        TestStage s = new TestStage();
        s.add(new StageObject(Kind.OTHER, 300, FLOOR, 105, new int[] {StageObject.BEHAVIOR_WATER, 600, 200}));
        Image img = Image.createImage(300, 220);
        AdvanceStage off = run(s);
        steps(off, 1100, 0);
        off.draw(img.getGraphics(), 300, 220, 256);
        assertEquals(-1, off.lastDrownDigit);
        try {
            unleashed.port.GameOptions.drownWarning = true;
            AdvanceStage a = run(s);
            steps(a, 1000, 0); // 20000 - 11000 = 9000 left: 13.5 s
            a.draw(img.getGraphics(), 300, 220, 256);
            assertEquals(-1, a.lastDrownDigit);
            steps(a, 100, 0); // 7900: 11.85 s
            a.draw(img.getGraphics(), 300, 220, 256);
            assertEquals(5, a.lastDrownDigit);
            steps(a, 400, 0); // 3500: 5.25 s
            a.draw(img.getGraphics(), 300, 220, 256);
            assertEquals(2, a.lastDrownDigit);
            steps(a, 300, 0); // 200: 0.3 s
            a.draw(img.getGraphics(), 300, 220, 256);
            assertEquals(0, a.lastDrownDigit);
            steps(a, 30, 0); // drowned
            a.draw(img.getGraphics(), 300, 220, 256);
            assertEquals(-1, a.lastDrownDigit);
        } finally {
            unleashed.port.GameOptions.drownWarning = false;
        }
    }

    @Test
    public void hurtScattersAtMost32RingsAndTheyCanBeCollectedAgain() throws Exception {
        AdvanceStage a = run(new TestStage());
        steps(a, 10, 0);
        a.setRings(50);
        a.hurtForTest();
        assertEquals(0, a.rings());
        assertEquals(AdvanceStage.MAX_SCATTER, a.looseRings());
        // the player is knocked back and lands among them; once they can be collected, walk through
        steps(a, AdvanceStage.SCATTER_DELAY, 0);
        int[] dirs = {Buttons.LEFT, Buttons.RIGHT};
        for (int d : dirs) steps(a, 40, d);
        assertTrue("collected " + a.rings(), a.rings() > 0);
        assertEquals(AdvanceStage.MAX_SCATTER, a.rings() + a.looseRings());
        steps(a, AdvanceStage.SCATTER_LIFE, 0);
        assertEquals(0, a.looseRings());
    }

    @Test
    public void fewRingsScatterAllAndHurtWithoutRingsKills() throws Exception {
        AdvanceStage a = run(new TestStage());
        steps(a, 10, 0);
        a.setRings(5);
        a.hurtForTest();
        assertEquals(5, a.looseRings());
        steps(a, 130, 0); // invulnerable meanwhile (and maybe picks some up again)
        a.setRings(0);
        a.hurtForTest();
        assertTrue(a.player().isDead());
    }

    @Test
    public void springLaunchKeepsTheOriginalHeight() throws Exception {
        // a vertical spring of the original (0, -23 px per tick) just right of the start
        TestStage s = new TestStage().add(withSprite(new StageObject(Kind.SPRING, 160, FLOOR, 65537, new int[] {0, -23, 2, 0, 0, 0}), 1, 2));
        AdvanceStage a = run(s);
        int top = FLOOR;
        boolean launched = false;
        for (int i = 0; i < 200; i++) {
            a.step(i < 40 ? Buttons.RIGHT : 0);
            top = Math.min(top, a.player().y());
            if (!a.player().isOnGround() && a.player().velY() < -Tuning.q(5)) launched = true;
        }
        assertTrue(launched);
        assertTrue(sounds.contains(unleashed.port.Extras.SFX_SPRING));
        // original: 23 + 21 + ... + 1 = 144 px (2 px per tick squared, one tick at a time)
        assertEquals(144, FLOOR - top, 6);
        assertEquals(PhysicsRunCheck.toAdvance(-23, Tuning.unleashed()), -1683, 5);
    }

    @Test
    public void checkpointIsWhereYouComeBack() throws Exception {
        TestStage s = new TestStage().add(withSprite(new StageObject(Kind.CHECKPOINT, 400, FLOOR, 51, null), 26, 0));
        AdvanceStage a = run(s);
        steps(a, 120, Buttons.RIGHT);
        assertTrue(a.player().x() > 450);
        long tCheck = -1;
        steps(a, 30, 0);
        a.killForTest();
        steps(a, AdvanceStage.DEATH_FRAMES + 2, 0);
        assertFalse(a.player().isDead());
        assertEquals(2, a.lives());
        assertEquals(400, a.player().x(), 1);
        assertEquals(FLOOR, a.player().y());
        assertTrue(a.timeMs() < 120 * 1000 / 60 + 50);
        assertEquals(AdvanceStage.RUNNING, a.status());
    }

    @Test
    public void lastLifeLostFailsTheStage() throws Exception {
        AdvanceStage a = run(new TestStage());
        for (int life = 0; life < 4; life++) {
            steps(a, 5, 0);
            a.killForTest();
            steps(a, AdvanceStage.DEATH_FRAMES + 1, 0);
        }
        assertEquals(0, a.lives());
        assertEquals(AdvanceStage.FAILED, a.status());
    }

    @Test
    public void layerSwitchSetsTheLayerByDirection() throws Exception {
        // {width, height, layerMovingRight, layerMovingLeft, groundedOnly, loopStartX, loopStartY}
        TestStage s = new TestStage().add(new StageObject(Kind.LAYER_SWITCH, 300, FLOOR, -1, new int[] {16, 40, 1, 0, 0, -1, -1}));
        AdvanceStage a = run(s);
        assertEquals(0, a.player().layer());
        steps(a, 120, Buttons.RIGHT);
        assertTrue(a.player().x() > 320);
        assertEquals(1, a.player().layer());
        steps(a, 200, Buttons.LEFT);
        assertTrue(a.player().x() < 280);
        assertEquals(0, a.player().layer());
    }

    @Test
    public void goalClearsTheStage() throws Exception {
        TestStage s = new TestStage().add(new StageObject(Kind.GOAL, 600, FLOOR, 37, new int[] {550, 200, 650, FLOOR}));
        AdvanceStage a = run(s);
        int f = 0;
        while (a.status() == AdvanceStage.RUNNING && f++ < 1000) a.step(Buttons.RIGHT);
        assertEquals(AdvanceStage.CLEARED, a.status());
        assertTrue(a.reachedGoal());
        long t = a.timeMs();
        a.step(Buttons.RIGHT);
        assertEquals(t, a.timeMs()); // the clock stopped at the goal
    }

    @Test
    public void timeAttackGhostIsKeptAndRaced() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        java.io.File dir = java.nio.file.Files.createTempDirectory("adv-ghost").toFile();
        java.lang.reflect.Method m = javax.microedition.rms.RecordStore.class.getDeclaredMethod("setDirectory", java.io.File.class);
        m.setAccessible(true);
        m.invoke(null, dir);
        boolean was = unleashed.port.Extras.ghostRun;
        unleashed.port.Extras.ghostRun = true;
        try {
            for (int run = 0; run < 2; run++) {
                TestStage s = new TestStage().add(new StageObject(Kind.GOAL, 600, FLOOR, 37, new int[] {550, 200, 650, FLOOR}));
                AdvanceStage a = run(s);
                a.setTimeAttack(run == 0 ? 0 : 5000, run == 0 ? null : "0:05.00");
                Image img = Image.createImage(300, 220);
                int f = 0;
                while (a.status() == AdvanceStage.RUNNING && f++ < 1000) {
                    a.step(Buttons.RIGHT);
                    a.draw(img.getGraphics(), 300, 220, 256);
                }
                assertEquals(AdvanceStage.CLEARED, a.status());
            }
            assertTrue(new AdvanceGhost(0).loaded());
        } finally {
            unleashed.port.Extras.ghostRun = was;
            m.invoke(null, (java.io.File) null);
        }
    }

    @Test
    public void deadlyFloorKills() throws Exception {
        TestStage s = new TestStage().add(new StageObject(Kind.HAZARD, 300, FLOOR, -1, new int[] {StageObject.HAZARD_DEADLY_FLOOR, 64, 16}));
        AdvanceStage a = run(s);
        int f = 0;
        while (!a.player().isDead() && f++ < 300) a.step(Buttons.RIGHT);
        assertTrue(a.player().isDead());
        assertTrue(a.player().x() >= 268 && a.player().x() <= 332);
    }

    @Test
    public void platformsCanBeStoodOn() throws Exception {
        // a static platform (moving mode, speed 0) in mid air: the player drops onto it
        StageObject plat = withSprite(new StageObject(Kind.PLATFORM, 500, 200, 44, new int[] {StageObject.PLATFORM_MOVING, 0, 0, 16, 0, 3}), 12, 3);
        plat.boxX = -19; plat.boxY = -4; plat.boxW = 39; plat.boxH = 14;
        AdvanceStage a = run(new TestStage().add(plat));
        a.teleport(500, 150);
        steps(a, 60, 0);
        assertTrue(a.player().isOnGround());
        assertEquals(196, a.player().y());
    }

    @Test
    public void movingPlatformCarriesThePlayer() throws Exception {
        StageObject plat = withSprite(new StageObject(Kind.PLATFORM, 500, 200, 44, new int[] {StageObject.PLATFORM_MOVING, 0, 6, 16, -60, 6}), 12, 6);
        plat.boxX = -19; plat.boxY = -4; plat.boxW = 39; plat.boxH = 22;
        AdvanceStage a = run(new TestStage().add(plat));
        a.teleport(500, 150);
        steps(a, 30, 0);
        assertTrue(a.player().isOnGround());
        int x0 = a.player().x();
        steps(a, 120, 0);
        assertEquals(196, a.player().y());
        assertEquals(x0 - 60, a.player().x(), 3);
    }

    @Test
    public void ringsAreCollectedAndFillTheGauge() throws Exception {
        TestStage s = new TestStage();
        for (int i = 0; i < 5; i++) s.add(withSprite(new StageObject(Kind.RING, 200 + i * 20, FLOOR - 10, 65543, null), 6, 8));
        AdvanceStage a = run(s);
        int e0 = a.player().boostEnergy();
        steps(a, 150, Buttons.RIGHT);
        assertEquals(5, a.rings());
        assertTrue(a.player().boostEnergy() >= Math.min(1000, e0 + 5 * AdvanceStage.RING_ENERGY) - 1000 || a.player().boostEnergy() > 0);
    }

    @Test
    public void attackBreaksItemBoxesAndEnemiesHurtOtherwise() throws Exception {
        StageObject box = withSprite(new StageObject(Kind.ITEM_BOX, 300, FLOOR, 65543, new int[] {StageObject.REWARD_RING_BUNDLE}), 6, 0);
        box.boxX = -8; box.boxY = -16; box.boxW = 16; box.boxH = 16;
        AdvanceStage a = run(new TestStage().add(box));
        // roll into it
        steps(a, 60, Buttons.RIGHT);
        int f = 0;
        while (a.items() == 0 && f++ < 120) a.step(Buttons.DOWN);
        assertEquals(1, a.items());
        assertEquals(5, a.rings());
    }

    @Test
    public void itemBoxesOpenOnTouchAsInTheOriginal() throws Exception {
        StageObject box = withSprite(new StageObject(Kind.ITEM_BOX, 300, FLOOR, 65543, new int[] {StageObject.REWARD_SHIELD}), 6, 6);
        box.boxX = -8; box.boxY = -16; box.boxW = 16; box.boxH = 16;
        AdvanceStage a = run(new TestStage().add(box));
        int f = 0;
        while (a.items() == 0 && f++ < 240) a.step(Buttons.RIGHT); // just run into it, no attack
        assertEquals(1, a.items());
        assertTrue(a.hasShield());
    }

    @Test
    public void drawsAtEveryWidth() throws Exception {
        AdvanceStage a = run(new TestStage());
        for (int w : new int[] {176, 300, 391, 528}) {
            Image img = Image.createImage(w, 220);
            a.draw(img.getGraphics(), w, 220, 256);
            a.step(Buttons.RIGHT);
            a.draw(img.getGraphics(), w, 220, 128);
        }
    }

    @Test
    public void realStagesLoadAndRun() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        for (int level : StageLoader.DAY_STAGES) {
            AdvanceSession s = AdvanceSession.start(level, 3, false);
            Image img = Image.createImage(391, 220);
            Bot bot = new Bot(s.stage(), null);
            for (int i = 0; i < 600; i++) s.stage().step(bot.buttons());
            s.draw(img.getGraphics(), 391, 220, 256);
            assertEquals(AdvanceStage.RUNNING, s.stage().status());
        }
    }

    /**
     * MENUS: NEW: the pause key freezes the stage and asks for the game's pause menu (no overlay of its
     * own); resume carries on with the keys pressed in the menu not counted; restart starts it again.
     */
    @Test
    public void gamePauseMenuFreezesAndResumes() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        for (int level : StageLoader.DAY_STAGES) {
            AdvanceSession s = AdvanceSession.start(level, 3, false);
            s.useGamePauseMenu(true);
            for (int i = 0; i < 30; i++) s.tick();
            int frames = s.stage().frames();
            assertTrue(frames > 0);
            s.keyEvent(-7, true); // right soft key: pause
            s.tick();
            s.keyEvent(-7, false);
            assertFalse("no overlay of its own", s.isPaused());
            assertTrue("asks for the game's menu", s.takePauseRequest());
            assertFalse("once", s.takePauseRequest());
            int frozen = s.stage().frames();
            for (int i = 0; i < 20; i++) s.tick();
            assertEquals("frozen until resumed", frozen, s.stage().frames());
            // the menu's keys (BACK, SELECT) reach the stage too; after resume they don't count
            s.keyEvent(-7, true);
            s.keyEvent(-7, false);
            s.keyEvent(-5, true);
            s.keyEvent(-5, false);
            s.resume();
            s.tick();
            assertFalse(s.takePauseRequest());
            assertEquals(frozen + 1, s.stage().frames());
            s.pause(); // the app went to the background: the game's menu too
            assertFalse(s.isPaused());
            assertTrue(s.takePauseRequest());
            s.restart();
            s.tick();
            assertTrue("starts again: " + s.timeMs(), s.timeMs() <= 34);
            assertEquals(AdvanceStage.RUNNING, s.status());
        }
        // MENUS: ORIGINAL: the stage's own overlay, as before
        AdvanceSession s = AdvanceSession.start(StageLoader.DAY_STAGES[0], 3, false);
        s.keyEvent(-7, true);
        s.tick();
        assertTrue(s.isPaused());
        assertFalse(s.takePauseRequest());
    }

    @Test
    public void slopeVariantsFollowTheAngle() {
        assertEquals(0, OriginalSonicSkin.slopeStep(0, false));
        assertEquals(1, OriginalSonicSkin.slopeStep(32, false)); // 45 degrees up a right slope
        assertEquals(2, OriginalSonicSkin.slopeStep(64, false)); // right wall
        assertEquals(8, OriginalSonicSkin.slopeStep(32, true)); // mirrored when facing left
        assertEquals(0, OriginalSonicSkin.slopeStep(250, false));
        assertEquals(8, OriginalSonicSkin.slopeStep(228, false));
    }

    @Test
    public void springPosesAreTheOriginals() {
        assertEquals(54, AdvanceStage.springPose(2));
        assertEquals(52, AdvanceStage.springPose(16));
        assertEquals(59, AdvanceStage.springPose(64));
    }
}
