package unleashed.editor;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/** The editor's reader of the game's test-play trail (TestPlayTrailFile). */
public class TestPlayTrailFileTest {
    private static final String SAMPLE = "# unleashed test-play trail 1\nL 8 20\nP 100 200\nP 104 200\nD 110 260\nB\nP 50 190\nP 5x 1\nG\nP 60";

    @Test
    public void readsEveryLine() {
        TestPlayTrailFile.Trail t = TestPlayTrailFile.parse(SAMPLE);
        assertEquals(8, t.level);
        assertEquals(20, t.tile);
        assertEquals(4, t.points.size()); // three points and one break; the broken lines are skipped
        assertArrayEquals(new int[] {100, 200}, t.points.get(0));
        assertArrayEquals(new int[] {104, 200}, t.points.get(1));
        assertNull(t.points.get(2));
        assertArrayEquals(new int[] {50, 190}, t.points.get(3));
        assertEquals(1, t.deaths.size());
        assertArrayEquals(new int[] {110, 260}, t.deaths.get(0));
        assertTrue(t.goal);
        assertEquals(3, t.pointsOnly().size());
        assertEquals("REACHED THE GOAL, DIED ONCE", t.summary());
        assertFalse(t.isEmpty());
    }

    @Test
    public void emptyAndLeadingBreaks() {
        TestPlayTrailFile.Trail t = TestPlayTrailFile.parse("B\nB\n");
        assertTrue(t.points.isEmpty());
        assertTrue(t.isEmpty());
        assertEquals(-1, t.level);
        assertEquals("DIDN'T REACH THE GOAL", t.summary());
        assertEquals("DIED 2 TIMES", TestPlayTrailFile.parse("D 1 1\nD 2 2").summary());
    }

    @Test
    public void readsTheFileOfItsLevelOnly() throws Exception {
        File dir = Files.createTempDirectory("trail-read").toFile();
        try {
            assertNull("no file, no trail", TestPlayTrailFile.read(dir));
            Files.write(TestPlayTrailFile.file(dir).toPath(), SAMPLE.getBytes(StandardCharsets.UTF_8));
            assertNotNull(TestPlayTrailFile.read(dir));
            assertNotNull(TestPlayTrailFile.read(dir, 8, 0));
            assertNull("another level's trail", TestPlayTrailFile.read(dir, 0, 0));
            assertNull("an older run's trail", TestPlayTrailFile.read(dir, 8, System.currentTimeMillis() + 60_000));
            assertTrue(TestPlayTrailFile.clear(dir));
            assertFalse(TestPlayTrailFile.file(dir).exists());
            assertTrue("nothing to clear", TestPlayTrailFile.clear(dir));
        } finally {
            TestPlayTrailFile.file(dir).delete();
            dir.delete();
        }
    }
}
