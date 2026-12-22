package unleashed.stages.pack;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import org.junit.Test;

/**
 * The test-play trail writer: outside a test-play it writes nothing, and clears an old trail when pointed at
 * one; when the test-play's game ends ({@link TestPlayTrail#end}) everything written so far is in the file.
 */
public class TestPlayTrailTest {
    @Test
    public void writesNothingWithoutATestPlay() throws Exception {
        File dir = Files.createTempDirectory("trail-write").toFile();
        File f = new File(dir, TestPlayTrail.FILE);
        try {
            Files.write(f.toPath(), "P 1 1\n".getBytes("UTF-8"));
            TestPlayTrail.to(f);
            assertFalse("an old trail is deleted when a new run is pointed at it", f.exists());
            // no test-play started (StageOverride.testLevel() is -1): no level matches, nothing is written
            for (int i = 0; i < 40; i++) TestPlayTrail.frame(0, (100 + i) << 8, 200 << 8, false, i == 39);
            assertFalse("nothing written for a level that isn't the test-play's", f.exists());
            TestPlayTrail.to(null);
            TestPlayTrail.frame(0, 0, 0, true, true); // no file: nothing, and no exception
            assertTrue(dir.isDirectory());
        } finally {
            TestPlayTrail.to(null);
            f.delete();
            dir.delete();
        }
    }

    @Test
    public void theEndFlushesEveryLineAndStopsTheTrail() throws Exception {
        File dir = Files.createTempDirectory("trail-end").toFile();
        File f = new File(dir, TestPlayTrail.FILE);
        Field level = StageOverride.class.getDeclaredField("testLevel");
        level.setAccessible(true);
        int was = level.getInt(null);
        try {
            level.setInt(null, 0); // the test-play's level, without the rest of a test-play (saves in memory)
            TestPlayTrail.to(f);
            // fewer points than a flush takes: before the fix these could be lost when the process ended
            for (int i = 0; i < 5 * TestPlayTrail.EVERY; i++) TestPlayTrail.frame(0, (100 + i) << 8, 200 << 8, false, false);
            TestPlayTrail.end();
            List<String> lines = Files.readAllLines(f.toPath(), StandardCharsets.UTF_8);
            assertEquals(TestPlayTrail.HEADER, lines.get(0));
            assertEquals("L 0 16", lines.get(1));
            assertEquals("every point written before the end is in the file", 5, lines.size() - 2);
            long size = f.length();
            TestPlayTrail.frame(0, 400 << 8, 200 << 8, false, true);
            TestPlayTrail.end(); // twice: nothing, no exception
            assertEquals("nothing after the end", size, f.length());
        } finally {
            level.setInt(null, was);
            TestPlayTrail.to(null);
            f.delete();
            dir.delete();
        }
    }
}
