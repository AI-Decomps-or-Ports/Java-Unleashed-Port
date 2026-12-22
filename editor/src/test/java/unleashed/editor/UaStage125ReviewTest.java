package unleashed.editor;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Test;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.Json;

/**
 * The reviewer's contract checks of the .uastage file for both tile sizes (docs/UNLEASHED-RUNTIME.md in Redux): INFO's
 * tile field (absent for 16 px, s32 20 after the name for the 240x320 build), ETIL's tile x tile art read to its exact
 * end, EGRD on the stage's grid, and the same bytes for the same input. Needs the player's jars; skipped without them.
 */
public class UaStage125ReviewTest {
    @AfterClass
    public static void restoreClassicJar() throws Exception {
        EditorTest.installGameJar();
    }

    /** INFO: {level, w, h, bgw, music, slot, groundFill, tileset, tile (16 when absent)}; refuses trailing junk. */
    static int[] info(byte[] c) {
        ByteBuffer b = ByteBuffer.wrap(c).order(ByteOrder.LITTLE_ENDIAN);
        int[] v = new int[9];
        for (int i = 0; i < 8; i++) v[i] = b.getInt();
        int len = b.getShort() & 0xFFFF;
        b.position(b.position() + len);
        int rest = b.remaining();
        assertTrue("INFO after the name: nothing, or one s32 (got " + rest + " bytes)", rest == 0 || rest == 4);
        v[8] = rest == 0 ? 16 : b.getInt();
        assertTrue("tile size 16 or 20: " + v[8], v[8] == 16 || v[8] == 20);
        return v;
    }

    /** Reads ETIL to its end with {@code t} x {@code t} art per tile; returns the tile count. */
    static int etil(byte[] c, int t, int tileset) {
        ByteBuffer b = ByteBuffer.wrap(c).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(tileset, b.getInt());
        int n = b.getInt();
        int last = -1;
        for (int i = 0; i < n; i++) {
            int id = b.get() & 0xFF, shape = b.get() & 0xFF;
            assertTrue("tile ids rise, 0-254: " + id, id > last && id <= 254);
            last = id;
            assertTrue("shape " + shape, shape == 0 || shape == 1 || shape == 2 || shape == 16);
            b.getShort(); // uses
            b.position(b.position() + t * t);
            int pieces = b.get() & 0xFF;
            for (int k = 0; k < pieces; k++) {
                int x0 = b.getShort(), y0 = b.getShort(), x1 = b.getShort(), y1 = b.getShort();
                b.getShort();
                for (int x : new int[] {x0, x1}) assertTrue("piece x in the cell: " + x, x >= 0 && x <= t);
                for (int y : new int[] {y0, y1}) assertTrue("piece y in the cell: " + y, y >= -1 && y <= t - 1);
            }
        }
        assertEquals("ETIL read to its exact end", 0, b.remaining());
        return n;
    }

    /** The RL size field must hold the whole picture: a 24-bit size can't describe more than 16 MiB. */
    static void rlSize(byte[] c, long need, String what) {
        assertTrue(what + ": " + need + " bytes don't fit the RL header's 24-bit size", need < (1 << 24) || (c[0] & 0xFF) != 0x30);
        long size = (c[1] & 0xFF) | (c[2] & 0xFF) << 8 | (c[3] & 0xFF) << 16;
        if ((c[0] & 0xFF) == 0x30) assertEquals(what + " RL size", need, size);
    }

    static void check(byte[] f, int tile, int tileset) {
        Map<String, byte[]> c = UaStageFileTest.chunks(f);
        int[] in = info(c.get("INFO"));
        assertEquals("INFO tile", tile, in[8]);
        assertEquals(tileset, in[7]);
        int w = in[1], h = in[2];
        ByteBuffer g = ByteBuffer.wrap(c.get("EGRD")).order(ByteOrder.LITTLE_ENDIAN);
        int gc = g.getInt(0), gr = g.getInt(4);
        assertEquals("EGRD columns x tile = stage width", w, gc * tile);
        assertEquals("EGRD rows x tile = stage height", h, gr * tile);
        assertEquals(8 + gc * gr * 3, c.get("EGRD").length);
        rlSize(c.get("SIDX"), (long) w * h, "SIDX");
        rlSize(c.get("COLL"), 2L * w * h, "COLL");
        byte[] coll = UaStageFileTest.rlDecompress(c.get("COLL"));
        assertEquals(2 * w * h, coll.length);
        assertEquals(w * h, UaStageFileTest.rlDecompress(c.get("SIDX")).length);
        int bgw = in[3];
        assertTrue("background repeat on whole tiles and the 8 px grid: " + bgw, bgw > 0 && bgw % 8 == 0 && bgw % tile == 0);
        assertEquals(bgw * h, UaStageFileTest.rlDecompress(c.get("BIDX")).length);
        assertTrue("some tiles in the palette", etil(c.get("ETIL"), tile, tileset) > 20);
        for (int k = 0; k < c.get("EGRD").length - 8 - gc * gr * 2; k++) {
            int code = c.get("EGRD")[8 + gc * gr * 2 + k] & 0xFF;
            assertTrue("collision code " + code, code <= 3);
        }
    }

    @Test
    public void classicFilesHaveNoTileField() throws Exception {
        Assume.assumeTrue("176x220 jar", EditorV125ReviewTest.classic());
        for (int level : GameVariant.CLASSIC.dayStages()) check(UaStageFile.ofLevel(level, -1), 16, GameVariant.CLASSIC.tileset(level));
    }

    @Test
    @SuppressWarnings("unchecked")
    public void twentyPixelFiles() throws Exception {
        Assume.assumeTrue("240x320 jar", EditorV125ReviewTest.mobile());
        for (int level : GameVariant.MOBILE.dayStages()) {
            byte[] f = UaStageFile.ofLevel(level, -1);
            check(f, 20, GameVariant.MOBILE.tileset(level));
            assertArrayEquals("the same input gives the same bytes (level " + level + ")", f, UaStageFile.ofLevel(level, -1));
        }
        // an edited 20 px description: its text is kept as written, and a second write is the same file
        StageDoc d = StageDoc.fromOriginal(GameVariant.MOBILE, 8);
        Editor e = new Editor(d);
        int[] at = UaStageFileTest.emptySpot(d.sections.get(0), 4);
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.PLATFORM;
        for (int i = 0; i < 4; i++) e.paint(at[0] + i, at[1]);
        e.addSection(0, true, Sections.Mode.RUNWAY, 20);
        String text = new String(EditorTest.save(d), StandardCharsets.UTF_8);
        Map<String, Object> root = (Map<String, Object>) Json.parse(text);
        byte[] f = UaStageFile.write(root, text, -1);
        check(f, 20, 2);
        Map<String, byte[]> c = UaStageFileTest.chunks(f);
        assertArrayEquals(text.getBytes(StandardCharsets.UTF_8), c.get("EDSC"));
        assertArrayEquals(f, UaStageFile.write((Map<String, Object>) Json.parse(text), text, -1));
        // the painted platform is a one-way floor in the 20 px row
        int[] in = info(c.get("INFO"));
        int w = in[1];
        byte[] coll = UaStageFileTest.rlDecompress(c.get("COLL"));
        int px = at[0] * 20 + 40, py = at[1] * 20 + 4;
        assertEquals("one-way floor in the painted 20 px row", 2, coll[px + py * w]);
        assertEquals("nothing above it", 0, coll[px + (at[1] * 20 - 8) * w]);
    }
}
