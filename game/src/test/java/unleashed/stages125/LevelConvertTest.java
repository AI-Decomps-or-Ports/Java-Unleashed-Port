package unleashed.stages125;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** The 240x320 -> 176x220 level conversion on invented data (docs/STAGES125.md). */
public class LevelConvertTest {

    @Test
    public void positionsScaleByFourFifthsRoundedToNearest() {
        assertEquals(16, LevelConvert.pos(20));
        assertEquals(1296, LevelConvert.pos(1620)); // a tile boundary stays a tile boundary
        assertEquals(9600, LevelConvert.pos(12000));
        assertEquals(1, LevelConvert.pos(1)); // 0.8
        assertEquals(2, LevelConvert.pos(2)); // 1.6
        assertEquals(2, LevelConvert.pos(3)); // 2.4
        assertEquals(-96, LevelConvert.pos(-120));
        assertEquals(-1, LevelConvert.pos(-1)); // -0.8
        assertEquals(-2, LevelConvert.pos(-3)); // -2.4
        for (int v = -2000; v <= 2000; v++) {
            assertEquals("pos(" + v + ")", Math.round(v * 0.8), LevelConvert.pos(v));
        }
    }

    @Test
    public void launchSpeedsKeepTheArcAtFourFifths() {
        // same gravity in both builds: the speed scales by sqrt(4/5) so heights and ranges scale by 4/5
        assertEquals(-24, LevelConvert.launchSpeed(-27));
        assertEquals(-22, LevelConvert.launchSpeed(-25));
        assertEquals(32, LevelConvert.launchSpeed(36));
        assertEquals(0, LevelConvert.launchSpeed(0));
        int v = -40;
        double h125 = v * v, hGame = Math.pow(LevelConvert.launchSpeed(v), 2);
        assertEquals(0.8, hGame / h125, 0.03);
    }

    @Test
    public void collisionBytesBecomeTwoBitCodes() {
        LevelConvert.Report r = new LevelConvert.Report();
        // 255 nothing, 0 solid, 1 deadly, 2 -> code 3, then nothing; 7 is no code
        byte[] packed = LevelConvert.packCollision(new byte[] {(byte) 255, 0, 1, 2, (byte) 255, 7}, 6, r);
        assertArrayEquals(new byte[] {(byte) 0xE4, 0}, packed);
        assertEquals(1, r.badCollision);
        assertEquals(3, LevelConvert.packCollision(new byte[9], 9, null).length);
    }

    private static short[] rec(int... w) {
        short[] r = new short[w.length];
        for (int i = 0; i < w.length; i++) {
            r[i] = (short) w[i];
        }
        return r;
    }

    private static short[] conv(int... w) {
        return LevelConvert.convertRecord(rec(w), new LevelConvert.Report());
    }

    @Test
    public void recordsConvertPerKind() {
        // launcher: position; the launch speed stays the 240x320 one (the player's movement is scaled)
        assertArrayEquals(rec(1, 5, 800, 400, 1, 0, 19, -20, -30, 10, 10, 0), conv(1, 5, 1000, 500, 1, 0, 19, -20, -30, 10, 10, 0));
        // robot (variant 13): kept; its box scaled
        assertArrayEquals(rec(4, 7, 1600, 800, 1, 1, 13, -80, -32, 160, 32, 10, -1, 1, 1),
                conv(4, 7, 2000, 1000, 1, 1, 13, -100, -40, 200, 40, 10, -1, 1, 1));
        // kind 4 variant 0 is the leaping enemy: 176x220 kind 38
        assertEquals(38, conv(4, 1, 100, 100, 1, 0, 0, -20, -20, 40, 40, 10, -1, 1, 1)[0]);
        // collectible: padded with the copy fields the 176x220 loader reads
        assertArrayEquals(rec(6, 5, 80, 160, 1, 0, 8, 10, 0, 0, 0), conv(6, 5, 100, 200, 1, 0, 8, 10));
        // ring row: steps scaled
        assertArrayEquals(rec(6, 5, 80, 160, 1, 0, 8, 10, 3, 16, -16), conv(6, 5, 100, 200, 1, 0, 8, 10, 3, 20, -20));
        // moving platform: speed and travel; chain-bridge piece -> plain platform
        assertArrayEquals(rec(12, 9, 4000, 560, 10, 6, 0, 0, 1, 20, 16, -120), conv(12, 9, 5000, 700, 10, 6, 0, 0, 1, 25, 16, -150));
        assertEquals(15, conv(12, 3, 1000, 1500, 1, 15, 0, 0, 0, 0, 16, 0)[5]); // chain-bridge piece kept
        // scenery: position only
        assertArrayEquals(rec(23, 1, 80, 80, 1, 0, 7, 10), conv(23, 1, 100, 100, 1, 0, 7, 10));
        assertArrayEquals(rec(18, 1, 80, 80, 1, 0, 6, 10), conv(18, 1, 100, 100, 1, 0, 6, 10));
        // the jet pillar launcher (variant 54): kept
        assertArrayEquals(rec(1, 2, 80, 80, 1, 0, 54, 0, -48, 30, 10, 0), conv(1, 2, 100, 100, 1, 0, 54, 0, -48, 30, 10, 0));
        // camera region: extent and trigger box
        assertArrayEquals(rec(106, 4, 2400, 800, 11, 400, 240, 2, 0, 0, 400, 240), conv(106, 4, 3000, 1000, 11, 500, 300, 2, 0, 0, 500, 300));
        // region trigger: size only (ids untouched)
        assertArrayEquals(rec(102, 8, 480, 560, 1, 40, 80, 1, 6, -1, -1, 4, -1, -1), conv(102, 8, 600, 700, 1, 50, 100, 1, 6, -1, -1, 4, -1, -1));
        // path vertex: position only (p0 = next id)
        assertArrayEquals(rec(101, 7, 1200, 960, 0x2000, 8), conv(101, 7, 1500, 1200, 0x2000, 8));
        // crusher: rectangle and speed
        assertArrayEquals(rec(27, 2, 4000, 320, 1, 0, -32, -160, 64, 160, 0, 0, 4, 10), conv(27, 2, 5000, 400, 1, 0, -40, -200, 80, 200, 0, 0, 5, 10));
    }

    @Test
    public void unknownKindsAreLeftOutAndListed() {
        LevelConvert.Report r = new LevelConvert.Report();
        assertNull(LevelConvert.convertRecord(rec(108, 1, 100, 100, 1, 40, 160, 0, 0, 1, 10, 1), r));
        assertNull(LevelConvert.convertRecord(rec(1, 1, 100, 100, 1, 0, 74, -23, -27, 30, 10, 0), r));
        assertNull(LevelConvert.convertRecord(rec(4, 1, 100, 100, 1, 0, 116, 0, 0, 0, 0, 10, -1, 1, 1), r));
        assertNull(LevelConvert.convertRecord(rec(12, 1, 100, 100, 1, 27, 0, 0, 0, 0, 16, 0), r));
        assertNull(LevelConvert.convertRecord(rec(99, 1, 100, 100, 1), r));
        assertEquals(5, r.skipped.size());
        assertTrue(r.skipped.get(0), r.skipped.get(0).startsWith("kind 108 p1 160 at 100,100"));
    }

    @Test
    public void recordsRoundTripAndGetChipsSprite() {
        List<short[]> in = Arrays.asList(rec(99, 1, 0, 0, 1, 0, 7, 10), rec(0, 6, 50, 1000, 0, 0), rec(6, 9, 100, 1000, 1, 0, 8, 10));
        LevelConvert.Report r = new LevelConvert.Report();
        List<short[]> out = LevelConvert.parseRecords(LevelConvert.convertRecords(LevelConvert.writeRecords(in), r));
        assertEquals(3, out.size());
        assertArrayEquals(rec(0, 6, 40, 800, 0, 0), out.get(0));
        assertEquals(11, out.get(1).length);
        // Chip's sprite record next to the start, with a new id
        assertArrayEquals(rec(41, 10, 40, 800, 0, 0, 0, 10), out.get(2));
        assertEquals(2, r.kept);
        assertEquals(1, r.skipped.size());
        // a level that has one gets no second
        List<short[]> withChip = Arrays.asList(rec(0, 6, 50, 1000, 0, 0), rec(41, 3, 60, 1000, 0, 0, 0, 10));
        assertEquals(2, LevelConvert.parseRecords(LevelConvert.convertRecords(LevelConvert.writeRecords(withChip), null)).size());
    }

    @Test
    public void tasksScaleTheirWorldPositionsOnly() {
        byte[] t = {
            6, // first byte (kept)
            27, 0, // task 0: 27 bytes
            11, 16, 39, 100, 0, 3, // camera move (10000, 100), 3 frames
            21, 0, 0, 7, (byte) 136, 19, (byte) 144, 1, 0, // sprite 7 at (5000, 400)
            31, 0, (byte) 250, (byte) 255, 36, 0, // move (-6, 36)
            43, 31, 29, // event: Chip says 29
            42, (byte) 255, // wait
            99, // not an opcode: skipped as the game does
            0, 0, // task 1: empty
        };
        byte[] out = LevelConvert.convertTasks(t);
        assertEquals(t.length, out.length);
        assertEquals(6, out[0]);
        assertEquals(8000, s16(out, 4));
        assertEquals(80, s16(out, 6));
        assertEquals(3, out[8]);
        assertEquals(7, out[12]);
        assertEquals(4000, s16(out, 13));
        assertEquals(320, s16(out, 15));
        assertEquals(-5, s16(out, 20));
        assertEquals(29, s16(out, 22));
        assertArrayEquals(Arrays.copyOfRange(t, 24, t.length), Arrays.copyOfRange(out, 24, out.length));
    }

    @Test
    public void chunNanActThreeKindsConvert() {
        // the 3D dragon pillar (kind 107 {w, h, -, mirror, layer}): position and box scaled, the rest kept
        short[] pillar = LevelConvert.convertRecord(new short[] {107, 5, 100, 200, 1, 500, 300, 1, 1, 10}, null);
        assertArrayEquals(new short[] {107, 5, 80, 160, 1, 400, 240, 1, 1, 10}, pillar);
        // scenery anims 140-150 make nothing in the 240x320 build
        LevelConvert.Report report = new LevelConvert.Report();
        assertNull(LevelConvert.convertRecord(new short[] {5, 6, 100, 200, 1, 0, 145, 10}, report));
        assertEquals(1, report.skipped.size());
        assertArrayEquals(new short[] {5, 6, 80, 160, 1, 0, 139, 10}, LevelConvert.convertRecord(new short[] {5, 6, 100, 200, 1, 0, 139, 10}, null));
        // water and weeds, lanterns and banners, breakables: only the position changes
        for (short kind : new short[] {8, 9, 11}) {
            assertArrayEquals(new short[] {kind, 7, -4, 4, 1, 0, 3, 10}, LevelConvert.convertRecord(new short[] {kind, 7, -5, 5, 1, 0, 3, 10}, null));
        }
    }

    @Test
    public void taskSpritesAndRecordPositionsAreRead() {
        // one task: op 21 (sprite new: slot 2, -, sprite 20, x, y, layer), then op 42 (wait 5)
        byte[] tasks = {1, 10, 0, 21, 2, 0, 20, 1, 0, 2, 0, 9, 42, 5};
        assertEquals(1L << 20, LevelConvert.taskSpriteMask(tasks));
        assertEquals(0L, LevelConvert.taskSpriteMask(null));
        // record positions in the 240x320 build's pixels, by record id
        byte[] records = LevelConvert.writeRecords(Arrays.asList(new short[] {0, 6, 89, 1379, 0, 0}, new short[] {101, 9, 3259, 988, 8192, -1}));
        java.util.Map<Integer, int[]> at = LevelConvert.recordPositions(records);
        assertArrayEquals(new int[] {89, 1379}, at.get(6));
        assertArrayEquals(new int[] {3259, 988}, at.get(9));
    }

    private static int s16(byte[] b, int at) {
        return (short) ((b[at] & 0xFF) | (b[at + 1] & 0xFF) << 8);
    }
}
