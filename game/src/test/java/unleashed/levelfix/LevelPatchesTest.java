package unleashed.levelfix;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The level fixes' encoding and guard, on invented bytes only (the real level is tested in :advance). */
public class LevelPatchesTest {
    @Test
    public void appendsRecordsInTheLevelFormat() {
        byte[] base = {1, 2, 3};
        byte[] out = LevelPatches.append(base, new short[][] {{100, 900, -1}, {7}});
        assertArrayEquals(new byte[] {1, 2, 3, 3, 100, 0, (byte) 0x84, 3, (byte) 0xFF, (byte) 0xFF, 1, 7, 0}, out);
    }

    @Test
    public void otherDataIsNeverChanged() {
        byte[] other = new byte[5191]; // right size, wrong bytes
        assertSame(other, LevelPatches.apply("/12", 8, other));
        byte[] small = {1, 2};
        assertSame(small, LevelPatches.apply("12", 8, small));
        assertSame(small, LevelPatches.apply("13", 8, small));
        assertSame(null, LevelPatches.apply("12", 8, null));
    }

    @Test
    public void chunNanOneHasTheRampFix() {
        assertTrue(LevelPatches.hasFix("/12", 8));
        assertTrue(LevelPatches.hasFix("12", 8));
        assertEquals(false, LevelPatches.hasFix("12", 7));
    }
}
