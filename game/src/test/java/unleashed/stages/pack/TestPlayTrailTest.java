package unleashed.stages.pack;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import org.junit.Test;

/** The test-play trail writer outside a test-play: it writes nothing, and clears an old trail when pointed at one. */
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
}
