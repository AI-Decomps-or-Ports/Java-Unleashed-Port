package unleashed.stages.pack;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import org.junit.After;
import org.junit.Test;

/** The level pack reader / writer and the override hook on invented bytes only (the jars: StageJarRoundTripTest). */
public class StagePackTest {
    @After
    public void tearDown() {
        StageOverride.clear();
        while (StageOverride.takeStartRequest() >= 0) {
            // drop a start a test left
        }
    }

    /** A small 176x220 stage's 10 entries: 3 x 2 layers, a few records and one task. */
    static byte[][] classicEntries() {
        byte[][] e = new byte[10][];
        e[0] = new byte[] {2, 0, 1, 0};
        e[1] = new byte[] {5, (byte) 255};
        e[2] = new byte[] {1, 0};
        e[3] = new byte[] {3, 0, 2, 0};
        e[4] = new byte[] {0, 1, 2, 3, 4, (byte) 255};
        e[5] = new byte[] {0, 1, 2, 3, 0, 0};
        e[6] = e[3].clone();
        // 6 tiles: codes 1 0 2 1 | 0 3, last byte's high 4 bits (padding) 0101
        e[7] = new byte[] {(byte) (1 | 0 << 2 | 2 << 4 | 1 << 6), (byte) (0 | 3 << 2 | 0x5 << 4)};
        e[8] = LevelTasksTestBytes.records(new short[][] {
            {0, 1, 40, 30, 0, 1},                 // player start
            {100, 2, 0, 0, (short) 0x8000, 3},    // path start -> 3
            {101, 3, 10, 20, 7, 4},               // point -> 4
            {101, 4, 30, 20, 0, -1},              // last point
            {6, 5, 50, 20, 0, 0, 0, 1, 2, 16, 0}, // ring row: 2 copies 16 px apart
            {7, 6},                                // a short record (2 words)
        }, new byte[] {9}); // and a trailing byte
        e[9] = new byte[] {1, 4, 0, 42, 5, 99, 11}; // 1 task: wait 5, op 99 (unknown), op 11 cut short (no operands)
        return e;
    }

    @Test
    public void classicPayloadsComeBackByteForByte() throws IOException {
        byte[][] e = classicEntries();
        Stage s = StageCodec.fromPayloads(StageFormat.CLASSIC_176, e);
        assertEquals(3, s.ground.cols());
        assertEquals(2, s.ground.rows());
        assertEquals(4, s.ground.tile(1, 1));
        assertEquals(TileLayer.EMPTY, s.background.tile(1, 0));
        assertEquals(CollisionGrid.DEADLY, s.collision.code(2, 0));
        assertEquals(CollisionGrid.CODE_3, s.collision.code(2, 1));
        assertEquals(6, s.records.size());
        assertEquals(2, s.records.get(5).wordCount());
        assertEquals(1, s.tasks.tasks.size());
        List<LevelTasks.Op> ops = s.tasks.tasks.get(0).ops;
        assertEquals(3, ops.size());
        assertEquals(LevelTasks.OP_WAIT, ops.get(0).opcode);
        assertEquals(99, ops.get(1).opcode);
        assertFalse(ops.get(2).complete());
        byte[][] back = StageCodec.toPayloads(s);
        for (int i = 0; i < e.length; i++) {
            assertArrayEquals("entry " + i, e[i], back[i]);
        }
    }

    @Test
    public void mobileCollisionIsOneBytePerTile() throws IOException {
        byte[][] c = classicEntries();
        byte[][] e = new byte[9][];
        System.arraycopy(c, 0, e, 0, 6);
        e[6] = new byte[] {(byte) 255, 0, 1, 2, 7, (byte) 255}; // 7: no code the game knows, kept
        e[7] = c[8];
        e[8] = c[9];
        Stage s = StageCodec.fromPayloads(StageFormat.MOBILE_240, e);
        assertEquals(CollisionGrid.NONE, s.collision.code(0, 0));
        assertEquals(CollisionGrid.SOLID, s.collision.code(1, 0));
        assertEquals(CollisionGrid.DEADLY, s.collision.code(2, 0));
        assertEquals(8, s.collision.code(1, 1));
        byte[][] back = StageCodec.toPayloads(s);
        for (int i = 0; i < e.length; i++) {
            assertArrayEquals("entry " + i, e[i], back[i]);
        }
        assertEquals(20, s.format.tileSize);
        assertEquals(60, s.widthPx());
    }

    @Test
    public void aClassicStageHoldsOnlyFourCodes() throws IOException {
        Stage s = StageCodec.fromPayloads(StageFormat.CLASSIC_176, classicEntries());
        s.collision.setCode(0, 0, 4);
        assertTrue(s.check().get(0).startsWith("error:"));
        try {
            StageCodec.toPayloads(s);
            fail("written");
        } catch (IllegalStateException expected) {
        }
    }

    @Test
    public void pathsFollowTheirLinks() throws IOException {
        Stage s = StageCodec.fromPayloads(StageFormat.CLASSIC_176, classicEntries());
        List<StagePath> paths = s.paths();
        assertEquals(1, paths.size());
        StagePath p = paths.get(0);
        assertEquals(2, p.points.size());
        assertEquals(1, p.segments());
        assertFalse(p.broken);
        assertEquals(0x8000, p.flags());
        p.points.get(1).x = 33; // a view: the record changes
        assertEquals(33, s.byId(4).x);

        StagePath added = s.addPath(0, new int[] {0, 16, 32}, new int[] {64, 60, 56}, new int[] {1, 2});
        assertEquals(3, added.points.size());
        assertEquals(StagePath.FLAG_SEGMENT_FLAGS, added.flags());
        assertEquals(2, s.paths().size());
        assertEquals(2, added.points.get(1).activation);
        assertEquals(-1, added.points.get(2).param(0));

        s.byId(3).params[0] = 77; // a link to no record
        assertTrue(s.paths().get(0).broken);
        boolean warned = false;
        for (String line : s.check()) {
            warned |= line.startsWith("warning:") && line.contains("77");
        }
        assertTrue(warned);
        s.removePath(s.paths().get(1));
        assertEquals(1, s.paths().size());
    }

    @Test
    public void triggersAndCameraRegionsAreViews() throws IOException {
        Stage s = StageCodec.fromPayloads(StageFormat.CLASSIC_176, classicEntries());
        s.add(new StageRecord(RecordKinds.CAMERA_REGION, 50, 0, 0, 0, 320, 200, RecordKinds.CAMERA_LEFT | RecordKinds.CAMERA_RIGHT, 0, 0, 16, 16));
        s.add(new StageRecord(RecordKinds.REGION_TASK_TRIGGER, 51, 0, 0, 0, 16, 16, 0, 1, -1, -1, 0, -1, -1));
        assertEquals(1, s.cameraRegions().size());
        assertEquals(1, s.triggers().size());
        assertEquals(3, s.objects().size()); // the player, the ring row, the short kind-7 record
        assertArrayEquals(new int[] {1}, RecordKinds.linkedIds(s.triggers().get(0)));
        assertEquals("camera region", RecordKinds.name(106));
        assertEquals("limits", RecordKinds.of(106).param(2));
        assertEquals("p12", RecordKinds.of(106).param(12));
    }

    @Test
    public void recordsAreSixteenBitWords() {
        StageRecord r = new StageRecord(6, 1, 2, 3, 0, 40000);
        assertNull(r.problem());
        assertEquals((short) 40000, r.words()[5]);
        r.x = 70000;
        assertNotNull(r.problem());
        StageRecord shortOne = StageRecord.fromWords(new short[] {7, 6});
        assertEquals(2, shortOne.words().length);
        shortOne.setParam(3, 9);
        assertEquals(4, shortOne.params.length);
        assertEquals(9, shortOne.words().length); // a whole record once it is given parameters
    }

    @Test
    public void packFilesKeepTheirSegmentsAndStoredBytes() throws IOException {
        byte[][] e = classicEntries();
        PackFile one = PackFile.of(e, 2);
        // the same entries split as the jar's pack 14 is: entries 0-7 in "14", 8-9 in "14.1"
        Map<String, byte[]> files = new java.util.HashMap<String, byte[]>(one.write("x"));
        PackFile p = PackFile.read("x", PackFile.mapSource(files));
        assertEquals(10, p.size());
        assertEquals(2, p.entry(0).flag);
        Map<String, byte[]> again = p.write("x");
        assertArrayEquals(files.get("x"), again.get("x"));
        byte[] single = p.writeOneFile();
        PackFile parsed = PackFile.parse(single);
        for (int i = 0; i < e.length; i++) {
            assertArrayEquals(e[i], parsed.payload(i));
        }

        // a two-segment pack, made by hand
        byte[] seg0 = segment(true, 10, new int[] {0, 8}, e, 0, 8);
        byte[] seg1 = segment(false, 10, null, e, 8, 10);
        Map<String, byte[]> split = new java.util.HashMap<String, byte[]>();
        split.put("14", seg0);
        split.put("14.1", seg1);
        PackFile two = PackFile.read("14", PackFile.mapSource(split));
        assertArrayEquals(new int[] {0, 8}, two.segmentFirst());
        Map<String, byte[]> out = two.write("14");
        assertArrayEquals(seg0, out.get("14"));
        assertArrayEquals(seg1, out.get("14.1"));
        // a changed entry: the others keep their bytes, the segments stay
        byte[][] changed = two.payloads();
        changed[9] = new byte[] {0};
        PackFile c = two.withPayloads(changed);
        assertSame(two.entry(3), c.entry(3));
        assertArrayEquals(new byte[] {0}, c.payload(9));
        assertEquals(2, c.entry(9).flag);
        assertArrayEquals(seg0, c.write("14").get("14"));
    }

    /** One pack file: (header) offset table, then flag 2 + payload per entry. */
    private static byte[] segment(boolean first, int total, int[] segFirst, byte[][] e, int from, int to) {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int table = 0;
        if (first) {
            le(out, total, 2);
            le(out, segFirst.length, 2);
            for (int f : segFirst) {
                le(out, f, 2);
            }
            table = 4 + 2 * segFirst.length;
        }
        int at = table + 4 * (to - from + 1);
        le(out, at, 4);
        for (int i = from; i < to; i++) {
            at += 1 + e[i].length;
            le(out, at, 4);
        }
        for (int i = from; i < to; i++) {
            out.write(2);
            out.write(e[i], 0, e[i].length);
        }
        return out.toByteArray();
    }

    private static void le(java.io.ByteArrayOutputStream out, int v, int n) {
        for (int i = 0; i < n; i++) {
            out.write((v >> (8 * i)) & 0xFF);
        }
    }

    @Test
    public void badPacksAreRefused() {
        try {
            PackFile.parse(new byte[] {1, 0, 1, 0, 0, 0, 10, 0, 0, 0, 99, 0, 0, 0});
            fail("offsets past the end");
        } catch (IOException expected) {
        }
        try {
            StageCodec.fromPayloads(StageFormat.CLASSIC_176, new byte[9][]);
            fail("9 entries for a 176x220 stage");
        } catch (IOException expected) {
        }
        byte[][] e = classicEntries();
        e[4] = new byte[5];
        try {
            StageCodec.fromPayloads(StageFormat.CLASSIC_176, e);
            fail("5 tiles for a 3 x 2 layer");
        } catch (IOException expected) {
        }
    }

    @Test
    public void stageFilesSayWhatTheyAre() throws IOException {
        Stage s = StageCodec.fromPayloads(StageFormat.CLASSIC_176, classicEntries());
        s.level = 3;
        byte[] file = StageCodec.toStageFile(s);
        StageCodec.StageFile f = StageCodec.parseStageFile(file);
        assertEquals(StageFormat.CLASSIC_176, f.format);
        assertEquals(3, f.level);
        assertEquals(-1, f.buildLevel);
        assertNull(f.name);
        Stage back = StageCodec.fromStageFile(file);
        assertEquals(3, back.level);
        assertArrayEquals(file, StageCodec.toStageFile(back));

        byte[] named = StageCodec.stageFile(StageCodec.toPayloads(s), StageFormat.CLASSIC_176, 9, 2, "Mein Stück");
        StageCodec.StageFile g = StageCodec.parseStageFile(named);
        assertEquals(9, g.level);
        assertEquals(2, g.buildLevel);
        assertEquals("Mein Stück", g.name);

        // a bare one-file level pack (no USTG entry) is a stage file of unknown level
        StageCodec.StageFile bare = StageCodec.parseStageFile(PackFile.of(classicEntries(), 2).writeOneFile());
        assertEquals(-1, bare.level);
        assertEquals(StageFormat.CLASSIC_176, bare.format);
    }

    @Test
    public void copiesAreDeep() throws IOException {
        Stage s = StageCodec.fromPayloads(StageFormat.CLASSIC_176, classicEntries());
        Stage c = s.copy();
        c.records.get(0).x = 99;
        c.ground.setTile(0, 0, 9);
        c.tasks.tasks.get(0).ops.get(0).setU8(0, 1);
        assertEquals(40, s.records.get(0).x);
        assertEquals(0, s.ground.tile(0, 0));
        assertEquals(5, s.tasks.tasks.get(0).ops.get(0).u8(0));
        byte[][] a = StageCodec.toPayloads(s), b = StageCodec.toPayloads(s.copy());
        for (int i = 0; i < a.length; i++) {
            assertArrayEquals(a[i], b[i]);
        }
    }

    @Test
    public void resizingTheGroundResizesTheCollision() throws IOException {
        Stage s = StageCodec.fromPayloads(StageFormat.CLASSIC_176, classicEntries());
        s.resizeGround(5, 4);
        assertEquals(5, s.collision.cols());
        assertEquals(4, s.collision.rows());
        assertEquals(4, s.ground.tile(1, 1));
        assertEquals(TileLayer.EMPTY, s.ground.tile(4, 3));
        assertEquals(CollisionGrid.DEADLY, s.collision.code(2, 0));
        byte[][] e = StageCodec.toPayloads(s);
        assertArrayEquals(new byte[] {5, 0, 4, 0}, e[3]);
        assertArrayEquals(e[3], e[6]);
        assertEquals(5, e[7].length); // 20 tiles, 4 a byte
    }

    // ---------------------------------------------------------------- the override hook

    @Test
    public void nothingIsServedUntilAStageIsSet() {
        for (int level = 0; level < StageOverride.LEVELS; level++) {
            assertFalse(StageOverride.active(level));
            assertNull(StageOverride.mobileEntries(level));
        }
        for (int pack = 8; pack < 30; pack++) {
            assertFalse(StageOverride.servesPack("/" + pack));
        }
        assertFalse(StageOverride.servesPack(null));
        assertFalse(StageOverride.servesPack("/EN"));
        assertEquals(-1, StageOverride.takeStartRequest());
        assertFalse(StageOverride.testing());
    }

    @Test
    public void aSetLevelIsServedFromItsFile() throws IOException {
        byte[][] e = classicEntries();
        Stage s = StageCodec.fromPayloads(StageFormat.CLASSIC_176, e);
        s.level = 2;
        StageOverride.set(2, StageCodec.toStageFile(s));
        assertTrue(StageOverride.active(2));
        assertTrue(StageOverride.servesPack("/14"));
        assertFalse(StageOverride.servesPack("/12"));
        assertFalse(StageOverride.servesPack("/20"));
        for (int i = 0; i < 10; i++) {
            assertArrayEquals(e[i], StageOverride.packEntry("/14", i));
        }
        assertEquals(0, StageOverride.packEntry("/14", 10).length);
        StageOverride.clear();
        assertFalse(StageOverride.servesPack("/14"));
    }

    @Test
    public void theWrongFileIsRefused() throws IOException {
        Stage s = StageCodec.fromPayloads(StageFormat.CLASSIC_176, classicEntries());
        s.level = 2;
        byte[] file = StageCodec.toStageFile(s);
        try {
            StageOverride.set(3, file);
            fail("a file for level 2 set for level 3");
        } catch (IOException expected) {
        }
        try {
            StageOverride.set(8, file);
            fail("a 176x220 stage for the 240x320 level 8");
        } catch (IOException expected) {
        }
        try {
            StageOverride.set(0, new byte[] {1, 2, 3});
            fail("not a pack");
        } catch (IOException expected) {
        }
        try {
            StageOverride.set(0, new byte[9][]);
            fail("9 entries for level 0");
        } catch (IllegalArgumentException expected) {
        }
        try {
            StageOverride.set(10, classicEntries());
            fail("no level 10");
        } catch (IllegalArgumentException expected) {
        }
        assertFalse(StageOverride.active(0));
        assertFalse(StageOverride.active(3));
    }

    @Test
    public void theExtraLevelsGetRawMobileEntries() {
        byte[][] c = classicEntries();
        byte[][] e = new byte[9][];
        System.arraycopy(c, 0, e, 0, 9);
        StageOverride.set(9, e);
        assertTrue(StageOverride.active(9));
        assertFalse(StageOverride.servesPack("/21")); // through Stages125, not GameLib
        byte[][] got = StageOverride.mobileEntries(9);
        assertEquals(9, got.length);
        got[0][0] = 77; // a copy
        assertEquals(2, StageOverride.mobileEntries(9)[0][0]);
        assertNull(StageOverride.mobileEntries(8));
        assertEquals("20", StageOverride.jarPack(8));
        assertEquals("14", StageOverride.jarPack(9));
        assertEquals("19", StageOverride.jarPack(7));
        assertEquals(2, StageOverride.mobileBuildLevel(9));
    }

    @Test
    public void aStartIsTakenOnce() {
        StageOverride.startWhenReady(4);
        assertEquals(4, StageOverride.takeStartRequest());
        assertEquals(-1, StageOverride.takeStartRequest());
    }

    /** Builders for the invented bytes. */
    static final class LevelTasksTestBytes {
        static byte[] records(short[][] records, byte[] trailing) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            for (short[] r : records) {
                out.write(r.length);
                for (short w : r) {
                    out.write(w & 0xFF);
                    out.write((w >> 8) & 0xFF);
                }
            }
            out.write(trailing, 0, trailing.length);
            return out.toByteArray();
        }
    }
}
