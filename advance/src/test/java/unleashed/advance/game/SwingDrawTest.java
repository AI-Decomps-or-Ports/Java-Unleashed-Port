package unleashed.advance.game;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import javax.microedition.lcdui.Image;
import org.junit.Assume;
import org.junit.Test;
import unleashed.advance.physics.Tuning;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * The flower swings (record kind 10, the original's actor type 42) are drawn as the original and
 * the 240x320 build draw them (Actor.drawChain): the flower head and the bead chain, nothing at the
 * end. The swing sprite's animation 2 is another object (the blue hoop of Spagonia's night stage);
 * drawn at the end of every swing, it looked like an enemy hanging from each one (0.3.0 test build,
 * Apotos, Advance gameplay; there since 0.2.4).
 */
public class SwingDrawTest {
    private static final class Call {
        final int anim, frame, x, y;

        Call(int anim, int frame, int x, int y) {
            this.anim = anim;
            this.frame = frame;
            this.x = x;
            this.y = y;
        }
    }

    private static List<Call> draw(int x, int y, double angle, int links) {
        List<Call> calls = new ArrayList<Call>();
        AdvanceStage.drawSwing(x, y, angle, links, (anim, frame, px, py) -> calls.add(new Call(anim, frame, px, py)));
        return calls;
    }

    @Test
    public void aSwingIsItsHeadAndOneBeadALinkAndNothingElse() {
        for (int links = 2; links <= 10; links++) {
            for (int deg = -75; deg <= 75; deg += 5) {
                List<Call> calls = draw(500, 100, Math.toRadians(deg), links);
                assertEquals(links + 1, calls.size());
                assertEquals("the head first (the beads over it, as the original)", AdvanceStage.SWING_HEAD_ANIM, calls.get(0).anim);
                assertEquals(500, calls.get(0).x);
                assertEquals(100, calls.get(0).y);
                for (int i = 1; i < calls.size(); i++) {
                    assertEquals("only beads after the head (no handle: animation 2 is the hoop object)", AdvanceStage.SWING_LINK_ANIM, calls.get(i).anim);
                    assertEquals(0, calls.get(i).frame);
                }
            }
        }
    }

    @Test
    public void beadsHangFromTheHeadAndEndAtTheHand() {
        for (int links = 5; links <= 10; links++) { // the stages' swings: 5 (Spagonia), 6 (Apotos), 10 (Mazuri, Chun-Nan 3)
            for (int deg = -75; deg <= 75; deg += 5) {
                double a = Math.toRadians(deg);
                List<Call> calls = draw(500, 100, a, links);
                Call first = calls.get(1), last = calls.get(calls.size() - 1);
                // the original's first bead: 9 px straight below the head, whatever the angle
                assertEquals(500, first.x);
                assertEquals(109, first.y);
                // the chain goes the hand's way (AdvanceStage.swingEnd: 9 px a link along the angle) and
                // about as far; the original's bend lets it droop below the straight line (as in Classic)
                double reach = Math.hypot(last.x - 500, last.y - 100), dir = Math.atan2(last.x - 500, last.y - 100);
                String at = links + " links at " + deg + " deg: ";
                assertTrue(at + "reach " + reach, reach >= 0.75 * 9 * links && reach <= 1.2 * 9 * links);
                assertTrue(at + "direction " + Math.toDegrees(dir), Math.abs(dir - a) <= Math.toRadians(20));
                if (deg == 0) assertEquals(at, 500, last.x);
                // each bead about a link (9 px) from the one before, and none goes back up
                for (int i = 2; i < calls.size(); i++) {
                    Call p = calls.get(i - 1), c = calls.get(i);
                    double step = Math.hypot(c.x - p.x, c.y - p.y);
                    assertTrue("step " + step, step >= 5 && step <= 13); // 9 px, bent by up to a quarter, whole pixels
                    assertTrue(c.y >= p.y);
                }
            }
        }
    }

    @Test
    public void theBendIsTheOriginals() {
        // Actor.drawChain at swing angle 0 (straight down): link k (1..n) at y + 9 + sum of the steps
        // 9 * (1 + sin(((j - 1) << 7) / n) / 4) on its 256-unit circle, j = 1..k-1
        int links = 6;
        List<Call> calls = draw(0, 0, 0, links);
        double y = 9;
        for (int k = 1; k <= links; k++) {
            assertEquals(0, calls.get(k).x);
            assertEquals("bead " + k, (int) Math.floor(y), calls.get(k).y);
            y += 9 * (1 + Math.sin(((k - 1) * 128 / links) * Math.PI / 128) / 4);
        }
    }

    /** The stage draws its swings through drawSwing: no other animation of the swing sprite is ever drawn. Needs the game jar. */
    @Test
    public void theStageDrawsNoHoopAtTheEndOfASwing() throws Exception {
        String path = System.getProperty("unleashed.gameJar");
        if (path == null || path.isEmpty()) path = System.getenv("UNLEASHED_GAME_JAR");
        if (path == null || path.isEmpty()) path = "../game-files/game.jar";
        File jar = new File(path);
        Assume.assumeTrue("game jar not available", jar.isFile() || jar.isDirectory());
        GameData.installPath(jar);
        AdvanceStageTest.TestStage s = new AdvanceStageTest.TestStage();
        StageObject swing = new StageObject(Kind.OTHER, 200, 240, 42, new int[] {StageObject.BEHAVIOR_SWING, 6, 0, 1});
        swing.originalKind = 10;
        swing.originalAnim = 0;
        s.add(swing);
        AdvanceStage a = new AdvanceStage(s, Tuning.unleashed(), 3, e -> { });
        Thing t = null;
        for (Thing th : a.things) if (th.o == swing) t = th;
        assertTrue("the swing has its sprite", t != null && t.sprite != null);
        final OriginalSprite real = t.sprite;
        final List<Integer> anims = new ArrayList<Integer>();
        OriginalSprite spy = (OriginalSprite) Proxy.newProxyInstance(OriginalSprite.class.getClassLoader(),
                new Class<?>[] {OriginalSprite.class}, (proxy, m, args) -> {
                    if (m.getName().equals("paintAFrame")) anims.add((Integer) args[1]);
                    return m.invoke(real, args);
                });
        Field f = Thing.class.getDeclaredField("sprite");
        f.setAccessible(true);
        f.set(t, spy);
        Image img = Image.createImage(300, 220);
        for (int i = 0; i < 60; i++) {
            a.step(0);
            anims.clear();
            a.draw(img.getGraphics(), 300, 220, 256);
            assertEquals("head and 6 beads", 7, anims.size());
            assertEquals(Integer.valueOf(AdvanceStage.SWING_HEAD_ANIM), anims.get(0));
            for (int k = 1; k < anims.size(); k++) assertEquals(Integer.valueOf(AdvanceStage.SWING_LINK_ANIM), anims.get(k));
        }
    }

    /**
     * Sonic on a swing is drawn from the chain's end (the swing frames, the original's animation 81,
     * have the hand at their origin), not 30 px lower where his feet are: with nothing at the end of
     * the chain he would hang in the air below it. Needs the game jar.
     */
    @Test
    public void sonicHangsFromTheEndOfTheChain() throws Exception {
        String path = System.getProperty("unleashed.gameJar");
        if (path == null || path.isEmpty()) path = System.getenv("UNLEASHED_GAME_JAR");
        if (path == null || path.isEmpty()) path = "../game-files/game.jar";
        File jar = new File(path);
        Assume.assumeTrue("game jar not available", jar.isFile() || jar.isDirectory());
        GameData.installPath(jar);
        AdvanceStageTest.TestStage s = new AdvanceStageTest.TestStage();
        StageObject swing = new StageObject(Kind.OTHER, 400, 120, 42, new int[] {StageObject.BEHAVIOR_SWING, 6, 0, 0});
        swing.originalKind = 10;
        swing.originalAnim = 0;
        s.add(swing);
        AdvanceStage a = new AdvanceStage(s, Tuning.unleashed(), 3, e -> { });
        Thing t = null;
        for (Thing th : a.things) if (th.o == swing) t = th;
        final int[] head = new int[2];
        final OriginalSprite realSwing = t.sprite;
        Field f = Thing.class.getDeclaredField("sprite");
        f.setAccessible(true);
        f.set(t, Proxy.newProxyInstance(OriginalSprite.class.getClassLoader(), new Class<?>[] {OriginalSprite.class}, (proxy, m, args) -> {
            if (m.getName().equals("paintAFrame") && (Integer) args[1] == AdvanceStage.SWING_HEAD_ANIM) {
                head[0] = (Integer) args[3];
                head[1] = (Integer) args[4];
            }
            return m.invoke(realSwing, args);
        }));
        Field sk = AdvanceStage.class.getDeclaredField("skin");
        sk.setAccessible(true);
        OriginalSonicSkin skin = (OriginalSonicSkin) sk.get(a);
        final OriginalSprite realSonic = skin.sprite();
        final List<int[]> sonic = new ArrayList<int[]>();
        Field ss = OriginalSonicSkin.class.getDeclaredField("sprite");
        ss.setAccessible(true);
        ss.set(skin, Proxy.newProxyInstance(OriginalSprite.class.getClassLoader(), new Class<?>[] {OriginalSprite.class}, (proxy, m, args) -> {
            if (m.getName().equals("paintAFrame")) sonic.add(new int[] {(Integer) args[1], (Integer) args[3], (Integer) args[4]});
            return m.invoke(realSonic, args);
        }));
        Image img = Image.createImage(300, 220);
        boolean rode = false;
        for (int i = 0; i < 200 && !rode; i++) {
            // drop Sonic, still, at the end of the chain until he grabs it
            double ang = AdvanceStage.swingAngle(t);
            a.teleport(400 + (int) Math.round(Math.sin(ang) * 54), 120 + (int) Math.round(Math.cos(ang) * 54) + 20);
            a.step(0);
            rode = a.ride() != 0;
        }
        assertTrue("Sonic grabbed the swing", rode);
        for (int i = 0; i < 40 && a.ride() != 0; i++) {
            a.step(0);
            sonic.clear();
            a.draw(img.getGraphics(), 300, 220, 256);
            double ang = AdvanceStage.swingAngle(t);
            int ex = head[0] + (int) Math.round(Math.sin(ang) * 54), ey = head[1] + (int) Math.round(Math.cos(ang) * 54);
            assertEquals(1, sonic.size());
            assertEquals("swing frames", OriginalSonicSkin.SWING, sonic.get(0)[0]);
            // within one update of the swing (3.3 degrees: the player is placed before the chain turns)
            assertEquals("Sonic's x at the chain's end", ex, sonic.get(0)[1], 4);
            assertEquals("Sonic's y at the chain's end", ey, sonic.get(0)[2], 4);
        }
    }
}
