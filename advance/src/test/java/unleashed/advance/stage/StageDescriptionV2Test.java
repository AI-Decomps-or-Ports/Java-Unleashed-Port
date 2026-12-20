package unleashed.advance.stage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.List;
import java.util.Map;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/** Format version 2 (docs/STAGE-FORMAT.md): addObjects / addPaths, unknown fields, paths joined at seams. */
public class StageDescriptionV2Test {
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

    @SuppressWarnings("unchecked")
    private static Map<String, Object> json(String s) {
        return (Map<String, Object>) Json.parse(s);
    }

    private static int count(LevelData d, int kind) {
        int n = 0;
        for (short[] r : d.records) if (r[0] == kind) n++;
        return n;
    }

    @Test
    public void addObjectsAndPathsAfterAnImport() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        LevelData plain = StageDescription.toLevel(json("{\"format\":\"unleashed-stage\",\"version\":1,\"sections\":[{\"id\":\"o\",\"import\":{\"level\":0}}]}"));
        LevelData more = StageDescription.toLevel(json("{\"format\":\"unleashed-stage\",\"version\":2,\"editorShapes\":[1,2],"
                + "\"sections\":[{\"id\":\"o\",\"name\":\"start\",\"import\":{\"level\":0},\"someFutureField\":{\"a\":1},"
                + "\"addObjects\":[{\"kind\":6,\"id\":9000,\"x\":100,\"y\":100,\"activation\":0,\"params\":[0,8,0,0,0]}],"
                + "\"addPaths\":[{\"id\":28672,\"flags\":32768,\"points\":[[10,300,0],[90,300,0]],\"note\":\"painted ground (editor)\"}]}]}"));
        assertEquals(count(plain, 6) + 1, count(more, 6));
        assertEquals(plain.paths.size() + 1, more.paths.size());
    }

    @Test
    public void groundPathsMeetingAtASeamAreJoined() throws Exception {
        String sec = "{\"id\":\"%s\",\"at\":[%d,0],\"cols\":10,\"rows\":10,\"paths\":[{\"id\":1,\"flags\":32768,\"points\":%s}]}";
        String a = String.format(sec, "a", 0, "[[0,100,0],[80,100,0],[160,100,0]]");
        String b = String.format(sec, "b", 10, "[[0,100,0],[60,80,0],[150,80,0]]"); // starts at stage x 160
        String c = String.format(sec, "c", 20, "[[0,40,0],[50,40,0]]");              // does not meet b's end (stage 310,80)
        LevelData d = StageDescription.toLevel(json("{\"format\":\"unleashed-stage\",\"version\":2,\"tileset\":0,"
                + "\"background\":{\"cols\":1,\"rows\":1,\"tiles\":[[-1]]},\"sections\":[" + a + "," + b + "," + c + "]}"));
        assertEquals(2, d.paths.size());
        LevelData.Path p = d.paths.get(0).xs.length > d.paths.get(1).xs.length ? d.paths.get(0) : d.paths.get(1);
        assertEquals(5, p.xs.length);
        assertEquals(310, p.xs[4]);
        assertTrue(p.ys[3] == 80);
    }
}
