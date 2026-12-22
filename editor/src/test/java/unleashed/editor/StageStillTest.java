package unleashed.editor;

import static org.junit.Assert.*;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashSet;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.Assume;
import org.junit.Test;

/**
 * The stage stills behind OPTIONS > TOUCH's preview: drawn from the game files (skipped without them;
 * see EditorTest). The pictures go to build/stage-stills for a look; they are never committed.
 */
public class StageStillTest {
    @Test
    public void theDayAndWerehogStagesStartsAreDrawnFromTheGameFiles() throws Exception {
        Assume.assumeTrue("needs the game files", EditorTest.installGameJar());
        for (int level : new int[] {StageStill.DAY_LEVEL, StageStill.WEREHOG_LEVEL}) {
            for (int w : new int[] {176, 390}) {
                int[] px = StageStill.render(level, w, 220);
                assertNotNull("level " + level, px);
                assertEquals(w * 220, px.length);
                Set<Integer> colours = new HashSet<Integer>();
                for (int c : px) {
                    assertEquals("opaque", 0xFF, c >>> 24);
                    colours.add(c);
                }
                assertTrue("a picture, not a plain fill: " + colours.size(), colours.size() > 16);
                File dir = new File("build/stage-stills");
                dir.mkdirs();
                BufferedImage img = new BufferedImage(w, 220, BufferedImage.TYPE_INT_RGB);
                img.setRGB(0, 0, w, 220, px, 0, w);
                ImageIO.write(img, "png", new File(dir, "level" + level + "-" + w + ".png"));
            }
        }
    }

    @Test
    public void noSizeNoStill() {
        assertNull(StageStill.render(StageStill.DAY_LEVEL, 0, 220));
    }
}
