package unleashed.stages125;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Assume;
import org.junit.Test;
import unleashed.hdart.HdArt;
import unleashed.hdart.HdPacks;

/**
 * The stages125 hooks change nothing unless the option is on, MOBILE JAVA art is on with a 240x320
 * jar, and a 240x320 stage is being played (docs/STAGES125.md). The last test converts Mazuri act 1
 * from the player's own jar (../game-files/game_240x320_v125.jar or -Dunleashed.hdJar) and is skipped
 * without it; nothing of the jar is kept.
 */
public class Stages125Test {
    @After
    public void reset() {
        Stages125.end(0);
        unleashed.port.Extras.stages125 = false;
        HdArt.setMobile(false);
        HdArt.install(null);
    }

    @Test
    public void hooksPassEverythingThroughWhenNoStageIsPlayed() {
        assertEquals(-1, Stages125.current());
        assertFalse(Stages125.available());
        assertFalse(Stages125.servesPack("/20"));
        assertFalse(Stages125.servesPack("/10"));
        byte[] data = {1, 2, 3};
        assertSame(data, Stages125.replaceEntry("/3", 5, data));
        assertEquals(360, Stages125.recordCapacity(new byte[] {1, 6, 0}, 360));
        assertEquals(7, Stages125.savedLevel(7));
        assertEquals(8, Stages125.savedLevel(8));
        assertFalse(Stages125.playing(8));
        assertEquals(5, Stages125.end(5));
        assertFalse(Stages125.drawGround(null, new byte[1], null, 1, 1, 0, 0, 1, 1, 0, 0, 0));
    }

    @Test
    public void aRequestWithoutTheOptionOrTheJarIsDropped() {
        Stages125.requestStart(8);
        assertEquals(-1, Stages125.takeStartRequest()); // option off
        unleashed.port.Extras.stages125 = true;
        Stages125.requestStart(8);
        assertEquals(-1, Stages125.takeStartRequest()); // no 240x320 jar / MOBILE JAVA art
        assertEquals(-1, Stages125.takeStartRequest()); // and the request is gone
        assertFalse(Stages125.begin(8, 3));
        assertEquals(-1, Stages125.current());
    }

    @Test
    public void theStageTableGetsMazuriOnlyAsACopy() {
        int[] flags = {0, 256, 1, 1, 513, 2, 258, 514};
        int[] ext = Stages125.stageTypeFlags(flags);
        assertEquals(9, ext.length);
        assertEquals(2, ext[8]); // tileset 2 (its packs served from the 240x320 jar), day, no boss
        assertArrayEquals(flags, java.util.Arrays.copyOf(ext, 8));
        assertArrayEquals(new int[] {0, 256, 1, 1, 513, 2, 258, 514}, flags);
        assertSame(ext, Stages125.stageTypeFlags(ext));
        assertTrue(Stages125.isExtraLevel(8));
        assertFalse(Stages125.isExtraLevel(7));
    }

    @Test
    public void textsAreReadFromATextPack() throws Exception {
        // invented pack in GameLib.readTextPack's format: count, end offsets, then the bytes
        byte[] text = "abcde".getBytes("UTF-8");
        byte[] pack = new byte[4 * 4 + text.length];
        int[] ints = {3, 1, 3, 5};
        for (int i = 0; i < ints.length; i++) {
            pack[4 * i] = (byte) ints[i];
        }
        System.arraycopy(text, 0, pack, 16, text.length);
        assertEquals("a", Stages125.text(pack, 0));
        assertEquals("bc", Stages125.text(pack, 1));
        assertEquals("de", Stages125.text(pack, 2));
        assertEquals(null, Stages125.text(pack, 3));
        // without a 240x320 jar the story falls back to the game's own text
        assertEquals("fallback", Stages125.storyText(8, "fallback"));
        assertEquals(149, Stages125.titleTextId(8));
    }

    private static File hdJar() {
        String path = System.getProperty("unleashed.hdJar");
        return new File(path != null && !path.isEmpty() ? path : "../game-files/game_240x320_v125.jar");
    }

    @Test
    public void mazuriActOneConvertsFromThePlayersJar() throws Exception {
        File jar = hdJar();
        Assume.assumeTrue("240x320 jar not available (" + jar + ")", jar.isFile());
        HdPacks hd = new HdPacks(HdPacks.fileSource(jar));
        LevelConvert.Report report = new LevelConvert.Report();
        byte[][] e = Stages125.convertLevel(hd, 20, report);
        assertEquals(10, e.length);
        int cols = (e[3][0] & 0xFF) | (e[3][1] & 0xFF) << 8, rows = (e[3][2] & 0xFF) | (e[3][3] & 0xFF) << 8;
        assertEquals(600, cols);
        assertEquals(90, rows);
        assertEquals(cols * rows, e[4].length);
        assertEquals((cols * rows + 3) / 4, e[7].length);
        assertEquals(0, report.badCollision);
        List<short[]> recs = LevelConvert.parseRecords(e[8]);
        assertEquals(report.kept + 1, recs.size()); // + Chip's sprite record
        Map<Integer, Integer> kinds = new HashMap<Integer, Integer>();
        int players = 0;
        for (short[] r : recs) {
            kinds.merge((int) r[0], 1, Integer::sum);
            players += r[0] == 0 ? 1 : 0;
            if (r[0] != 106) {
                assertTrue("x in the map: " + java.util.Arrays.toString(r), r[2] >= -64 && r[2] <= cols * 16 + 64);
                assertTrue("y in the map: " + java.util.Arrays.toString(r), r[3] >= -64 && r[3] <= rows * 16 + 64);
            }
            if (r[0] == 6) {
                assertTrue(r.length >= 11);
            }
        }
        assertEquals(1, players);
        assertEquals(Integer.valueOf(1), kinds.get(41));
        assertFalse("kind 108 is left out", kinds.containsKey(108));
        assertTrue(kinds.containsKey(23));
        assertTrue(kinds.containsKey(18));
        assertTrue(report.skipped.size() > 0);
        assertNotNull(LevelConvert.convertTasks(hd.entry("20", 8)));
        assertEquals(hd.entry("20", 8).length, e[9].length);
    }
}
