package unleashed.editor;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.Json;
import unleashed.advance.stage.StageDescription;

/**
 * The {@code .uastage} file (one stage for Unleashed Advance 2 Redux to load at run time, its
 * docs/UNLEASHED-RUNTIME.md): the container, the chunks the game reads, the description kept as
 * text for the in-game edit mode, and painted ground chained into the paths the game's edit mode
 * makes too (its regenPaths is a port of {@link Ground#paths}; Redux's tools/unleashed/edittests.py
 * checks the game against the same expectations).
 */
public class UaStageFileTest {
    static boolean haveJar;

    @BeforeClass
    public static void installJar() throws Exception {
        haveJar = EditorTest.installGameJar();
    }

    static final List<String> ORDER = Arrays.asList("INFO", "DPAL", "SIDX", "BIDX", "COLL", "SPRA", "OBJS", "PATH", "TRIG", "TUBE", "EDSC", "ESEC", "ERID",
            "EGRD", "ETIL", "EOBJ");

    /** The chunks of a file, in file order (also checks the header and the 4-byte padding). */
    static Map<String, byte[]> chunks(byte[] f) {
        assertEquals("UASTAGE1", new String(f, 0, 8, StandardCharsets.US_ASCII));
        ByteBuffer b = ByteBuffer.wrap(f).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(UaStageFile.VERSION, b.getInt(8));
        int n = b.getInt(12), p = 16;
        Map<String, byte[]> out = new LinkedHashMap<String, byte[]>();
        for (int i = 0; i < n; i++) {
            String id = new String(f, p, 4, StandardCharsets.US_ASCII);
            int size = b.getInt(p + 4);
            out.put(id, Arrays.copyOfRange(f, p + 8, p + 8 + size));
            p += 8 + size + ((4 - size % 4) % 4);
        }
        assertEquals("nothing after the last chunk", f.length, p);
        return out;
    }

    /** The GBA BIOS run-length format (header 0x30, 24-bit size; or the long form 0x31, 0, 0, 0, u32 size). */
    static byte[] rlDecompress(byte[] c) {
        int size, p;
        if ((c[0] & 0xFF) == 0x31) {
            size = (c[4] & 0xFF) | (c[5] & 0xFF) << 8 | (c[6] & 0xFF) << 16 | (c[7] & 0xFF) << 24;
            p = 8;
        } else {
            assertEquals(0x30, c[0] & 0xFF);
            size = (c[1] & 0xFF) | (c[2] & 0xFF) << 8 | (c[3] & 0xFF) << 16;
            p = 4;
        }
        byte[] out = new byte[size];
        int o = 0;
        while (o < size) {
            int h = c[p++] & 0xFF;
            if ((h & 0x80) != 0) {
                int n = (h & 0x7F) + 3;
                byte v = c[p++];
                for (int k = 0; k < n; k++) out[o++] = v;
            } else {
                int n = h + 1;
                System.arraycopy(c, p, out, o, n);
                p += n;
                o += n;
            }
        }
        return out;
    }

    static int[] info(byte[] c) {
        ByteBuffer b = ByteBuffer.wrap(c).order(ByteOrder.LITTLE_ENDIAN);
        int[] v = new int[8];
        for (int i = 0; i < 8; i++) v[i] = b.getInt(i * 4);
        return v; // level, w, h, bgw, music, slot, groundFill, tileset
    }

    @Test
    public void originalStageFile() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        byte[] f = UaStageFile.ofLevel(0, 0);
        Map<String, byte[]> c = chunks(f);
        // SPRR (the frames' collision rects) only in a 240x320 stage's file
        List<String> order = new ArrayList<String>(ORDER);
        if (GameVariant.current() == GameVariant.MOBILE) order.add(order.indexOf("SPRA") + 1, "SPRR");
        assertEquals("the chunks the game reads, in this order", order, new ArrayList<String>(c.keySet()));
        int[] in = info(c.get("INFO"));
        int w = in[1], h = in[2], bgw = in[3];
        assertEquals("level", 0, in[0]);
        assertEquals("slot", 0, in[5]);
        assertEquals("ground fill on by default", 1, in[6]);
        assertTrue(w > 1000 && h > 100 && bgw > 0);
        assertEquals("256 GBA colours", 512, c.get("DPAL").length);
        assertEquals(w * h, rlDecompress(c.get("SIDX")).length);
        assertEquals(bgw * h, rlDecompress(c.get("BIDX")).length);
        byte[] coll = rlDecompress(c.get("COLL"));
        assertEquals(2 * w * h, coll.length);
        for (byte v : coll) assertTrue("collision values 0, 1, 2", v >= 0 && v <= 2);
        // the merged grid is the stage's size in tiles
        ByteBuffer g = ByteBuffer.wrap(c.get("EGRD")).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(w, g.getInt(0) * 16);
        assertEquals(8 + g.getInt(0) * g.getInt(4) * 3, c.get("EGRD").length);
        // the description it carries is the import of the original
        @SuppressWarnings("unchecked")
        Map<String, Object> root = (Map<String, Object>) Json.parse(new String(c.get("EDSC"), StandardCharsets.UTF_8));
        assertEquals(StageDescription.FORMAT, root.get("format"));
        // the same input gives the same bytes (the game's "unedited SAVE is byte for byte the file" relies on it)
        assertArrayEquals(f, UaStageFile.ofLevel(0, 0));
        assertEquals("one section", 1, ByteBuffer.wrap(c.get("ESEC")).order(ByteOrder.LITTLE_ENDIAN).getInt(0));
    }

    @Test
    public void descriptionTextKeptAsWritten() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        StageDoc d = StageDoc.fromOriginal(2);
        new Editor(d).addSection(0, true, Sections.Mode.RUNWAY, 20);
        String text = new String(EditorTest.save(d), StandardCharsets.UTF_8) + "\n";
        @SuppressWarnings("unchecked")
        Map<String, Object> root = (Map<String, Object>) Json.parse(text);
        Map<String, byte[]> c = chunks(UaStageFile.write(root, text, 1));
        assertArrayEquals("EDSC is the text itself, not a rewrite", text.getBytes(StandardCharsets.UTF_8), c.get("EDSC"));
        assertEquals(2, ByteBuffer.wrap(c.get("ESEC")).order(ByteOrder.LITTLE_ENDIAN).getInt(0));
        assertEquals("slot", 1, info(c.get("INFO"))[5]);
        assertEquals("320 px wider than the original", info(chunks(UaStageFile.ofLevel(2, 1)).get("INFO"))[1] + 320, info(c.get("INFO"))[1]);
    }

    /** A row of empty cells with empty rows above and below in the first section (stage tile x, y), or null. */
    static int[] emptySpot(Section s, int len) {
        for (int y = 3; y < s.rows - 3; y++) {
            for (int x = 18; x + len < Math.min(s.cols, 80); x++) {
                boolean ok = true;
                for (int yy = y - 3; yy <= y + 3 && ok; yy++) {
                    for (int xx = x - 1; xx <= x + len && ok; xx++) ok = s.tiles[xx + yy * s.cols] < 0 && s.coll[xx + yy * s.cols] == 0;
                }
                if (ok) return new int[] {x + s.ox, y + s.oy};
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    static List<Object> painted(Map<String, Object> sec) {
        List<Object> out = new ArrayList<Object>();
        for (String k : new String[] {"paths", "addPaths"}) {
            Object v = sec.get(k);
            if (v == null) continue;
            for (Object p : (List<Object>) v) if (((Number) ((Map<String, Object>) p).get("id")).intValue() >= DocPath.GENERATED_ID) out.add(p);
        }
        return out;
    }

    @Test
    @SuppressWarnings("unchecked")
    public void paintedGroundChainsIntoOnePath() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        StageDoc d = StageDoc.fromOriginal(0);
        Editor e = new Editor(d);
        int[] at = emptySpot(d.sections.get(0), 5);
        assertNotNull("an empty spot in the air", at);
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.PLATFORM;
        for (int i = 0; i < 5; i++) e.paint(at[0] + i, at[1]);
        String text = new String(EditorTest.save(d), StandardCharsets.UTF_8);
        Map<String, Object> root = (Map<String, Object>) Json.parse(text);
        Map<String, Object> sec = (Map<String, Object>) ((List<Object>) root.get("sections")).get(0);
        List<Object> ps = painted(sec);
        assertEquals("five platform cells are one path", 1, ps.size());
        Map<String, Object> p = (Map<String, Object>) ps.get(0);
        assertEquals(DocPath.GENERATED_ID, ((Number) p.get("id")).intValue());
        assertEquals("painted ground (editor)", p.get("note"));
        List<Object> pts = (List<Object>) p.get("points");
        assertEquals("a straight run is one segment", 2, pts.size());
        Section s = d.sections.get(0);
        int x0 = (at[0] - s.ox) * 16, y0 = (at[1] - s.oy) * 16 - 1;
        assertEquals(Arrays.asList(Long.valueOf(x0), Long.valueOf(y0), 0L), pts.get(0));
        assertEquals(Arrays.asList(Long.valueOf(x0 + 80), Long.valueOf(y0), 0L), pts.get(1));
        assertTrue("an imported section gets them as addPaths", sec.containsKey("addPaths") && sec.containsKey("editorShapes"));
        // the file of it has ground there: a 16 px band under the line on both layers (one-way floor: 2)
        Map<String, byte[]> c = chunks(UaStageFile.write(root, text, 0));
        int w = info(c.get("INFO"))[1], h = info(c.get("INFO"))[2];
        byte[] coll = rlDecompress(c.get("COLL"));
        int px = at[0] * 16 + 40, py = at[1] * 16 + 4;
        assertEquals("one-way floor in the painted row", 2, coll[px + py * w]);
        assertEquals("on layer 1 too", 2, coll[w * h + px + py * w]);
        assertEquals("nothing above it", 0, coll[px + (at[1] * 16 - 8) * w]);
        // erased again: no painted paths, no shapes
        for (int i = 0; i < 5; i++) e.erase(at[0] + i, at[1]);
        sec = (Map<String, Object>) ((List<Object>) ((Map<String, Object>) Json.parse(new String(EditorTest.save(d), StandardCharsets.UTF_8)))
                .get("sections")).get(0);
        assertTrue(painted(sec).isEmpty());
        assertFalse(sec.containsKey("editorShapes"));
    }

    /** Ground.chain: pieces given in any order still chain head first; a closed square is one closed path. */
    @Test
    public void chainOrderAndLoops() {
        List<int[]> segs = new ArrayList<int[]>();
        segs.add(new int[] {16, 0, 32, 0, 0});
        segs.add(new int[] {0, 0, 16, 0, 0});
        segs.add(new int[] {32, 0, 48, 16, 0});
        List<DocPath> one = Ground.chain(segs);
        assertEquals(1, one.size());
        assertArrayEquals(new int[] {0, 32, 48}, one.get(0).xs);
        assertArrayEquals(new int[] {0, 0, 16}, one.get(0).ys);
        List<int[]> square = new ArrayList<int[]>();
        square.add(new int[] {0, 0, 16, 0, 0});
        square.add(new int[] {16, 0, 16, 16, 0});
        square.add(new int[] {16, 16, 0, 16, 0x8000});
        square.add(new int[] {0, 16, 0, 0, 0});
        List<DocPath> loop = Ground.chain(square);
        assertEquals(1, loop.size());
        assertEquals("closed: back to its first point", 5, loop.get(0).xs.length);
        assertEquals(0x8000, loop.get(0).flags);
        assertEquals(DocPath.GENERATED_ID, loop.get(0).id);
    }
}
