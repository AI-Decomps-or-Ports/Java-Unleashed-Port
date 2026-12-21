package unleashed.desktop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import org.junit.Assume;
import org.junit.Test;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.Pack;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject;

/**
 * The SA2 exporter bakes static original sprites into the stage art ({@link Sa2Export#drawStatics}).
 * It must not draw records the original creates nothing for: their sprite never shows in the game
 * (record kind 41 put a stray pink figure into Chun-Nan 1 and Spagonia 1). Which kinds create
 * nothing is read from the game's own level loader, {@code Game.instantiateLevelActor}.
 */
public class Sa2ExportStaticsTest {

    /** Record kinds 0..127 that {@code Game.instantiateLevelActor} creates no actor for. */
    static TreeSet<Integer> kindsTheGameCreatesNothingFor() throws Exception {
        File src = new File("../game/src/main/java/Game.java");
        assertTrue("game source not found: " + src.getAbsolutePath(), src.isFile());
        String code = new String(Files.readAllBytes(src.toPath()), StandardCharsets.UTF_8);
        Map<String, Integer> constants = new HashMap<>();
        Matcher c = Pattern.compile("static final int (RECORD_KIND_\\w+) = (\\d+);").matcher(code);
        while (c.find()) constants.put(c.group(1), Integer.parseInt(c.group(2)));

        int start = code.indexOf("private static Actor instantiateLevelActor(");
        assertTrue("instantiateLevelActor not found", start >= 0);
        int sw = code.indexOf("switch (kind) {", start);
        int def = code.indexOf("default:", sw);
        assertTrue("the loader's switch not found", sw > 0 && def > sw);
        String body = code.substring(sw, def);

        // every case label of the switch, and the empty group that falls through to default
        TreeSet<Integer> labelled = new TreeSet<>();
        List<Integer> group = new ArrayList<>();
        Matcher m = Pattern.compile("case (\\w+):|[;{}]").matcher(body);
        while (m.find()) {
            if (m.group(1) == null) {
                group.clear(); // a statement ends the case group
                continue;
            }
            String label = m.group(1);
            Integer k = constants.containsKey(label) ? constants.get(label) : Integer.valueOf(label);
            labelled.add(k);
            group.add(k);
        }
        TreeSet<Integer> nothing = new TreeSet<>(group);
        for (int k = 0; k < 128; k++) {
            if (!labelled.contains(k)) nothing.add(k);
        }
        // the path / region cases (100, 101, 105) also return null, but they are handled there: not "nothing"
        return nothing;
    }

    @Test
    public void theLoaderParseFindsTheEmptyKinds() throws Exception {
        TreeSet<Integer> nothing = kindsTheGameCreatesNothingFor();
        for (int k : new int[] {2, 3, 21, 29, 35, 41, 42, 65, 99, 107}) {
            assertTrue("kind " + k + " should create nothing, parsed " + nothing, nothing.contains(k));
        }
        for (int k : new int[] {1, 4, 5, 6, 7, 26, 36, 37, 40, 103}) {
            assertFalse("kind " + k + " creates an actor, parsed " + nothing, nothing.contains(k));
        }
    }

    @Test
    public void exporterBakesNoKindTheGameCreatesNothingFor() throws Exception {
        TreeSet<Integer> wrong = new TreeSet<>();
        for (int k : kindsTheGameCreatesNothingFor()) {
            if (Sa2Export.bakesOriginalKind(k)) wrong.add(k);
        }
        assertEquals("kinds the exporter would bake although the game creates nothing for them",
                new TreeSet<Integer>(), wrong);
        // the shared rule (also used by the port's Advance runner) agrees with the loader on 0..127
        TreeSet<Integer> nothing = kindsTheGameCreatesNothingFor();
        for (int k = 0; k < 128; k++) {
            assertEquals("StageObject.originalCreatesActor(" + k + ")", !nothing.contains(k), StageObject.originalCreatesActor(k));
        }
        // the static decorations and checkpoints it is there for are still baked
        for (int k : new int[] {5, 7, 8, 15, 16, 18, 22, 23, 24, 26, 32, 33, 36}) {
            assertTrue("kind " + k + " is no longer baked", Sa2Export.bakesOriginalKind(k));
        }
    }

    /** With the player's jar: drawStatics paints nothing for those kinds, and still paints a decoration. */
    @Test
    public void drawStaticsPaintsNothingForKindsTheGameCreatesNothingFor() throws Exception {
        String path = System.getProperty("unleashed.gameJar");
        if (path == null || path.isEmpty()) path = System.getenv("UNLEASHED_GAME_JAR");
        if (path == null || path.isEmpty()) path = "../game-files/game.jar";
        File jar = new File(path);
        Assume.assumeTrue("game jar not available (" + jar + ")", jar.isFile());
        GameData.installPath(jar);
        Pack objects = Pack.open("/7");

        List<Integer> tried = new ArrayList<>();
        for (int k : kindsTheGameCreatesNothingFor()) {
            if (k <= 0 || k >= objects.size() || !hasSprite(objects, k)) continue;
            tried.add(k);
            for (StageObject.Kind kind : new StageObject.Kind[] {StageObject.Kind.DECORATION, StageObject.Kind.CHECKPOINT}) {
                assertEquals("kind " + k + " as " + kind + " was drawn", 0, paintedPixels(kind, k));
            }
        }
        assertTrue("no sprite to try (kind 41 has one in the jar): " + tried, tried.contains(41));
        assertTrue("a kind 5 decoration should still be drawn", paintedPixels(StageObject.Kind.DECORATION, 5) > 0);
    }

    private static boolean hasSprite(Pack objects, int k) {
        try {
            byte[] data = objects.entry(k);
            if (data.length == 0) return false;
            OriginalSprite s = OriginalSprite.load(data, 1);
            return s.animCount() > 0 && s.aframeCount(0) > 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static int paintedPixels(StageObject.Kind kind, int originalKind) {
        StageObject o = new StageObject(kind, 64, 64, originalKind, null);
        o.originalKind = originalKind;
        o.originalAnim = 0;
        final List<StageObject> objs = Arrays.asList(o);
        Stage stage = new Stage() {
            public int levelIndex() { return 0; }
            public String name() { return "test"; }
            public CollisionMap collision() { return null; }
            public List<StageObject> objects() { return objs; }
            public void drawLayer(Graphics g, int layer, int cameraX, int cameraY, int viewWidth, int viewHeight) { }
            public int musicId() { return 0; }
        };
        int w = 128, h = 128;
        Image img = Image.createImage(w, h);
        Graphics g = img.getGraphics();
        g.setColor(0xFFFFFF);
        g.fillRect(0, 0, w, h);
        Sa2Export.drawStatics(g, stage);
        int[] px = new int[w * h];
        img.getRGB(px, 0, w, 0, 0, w, h);
        int n = 0;
        for (int p : px) if ((p & 0xFFFFFF) != 0xFFFFFF) n++;
        return n;
    }
}
