package unleashed.advance.stage;

import static org.junit.Assert.assertTrue;

import java.io.File;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import org.junit.Assume;
import org.junit.Test;

/** The cached tile chunks draw the same picture as drawing tile by tile (skipped without the game jar). */
public class ChunkCacheTest {
    @Test
    public void chunksDrawTheSamePicture() throws Exception {
        String path = System.getProperty("unleashed.gameJar");
        if (path == null || path.isEmpty()) path = System.getenv("UNLEASHED_GAME_JAR");
        if (path == null || path.isEmpty()) path = "/home/claude/gamefiles/game.jar";
        Assume.assumeTrue(new File(path).exists());
        GameData.installPath(new File(path));
        int w = 528, h = 188;
        for (int level : StageLoader.DAY_STAGES) {
            Stage s = StageLoader.load(level);
            int[][] cams = {{0, 0}, {37, 91}, {s.width() - w, s.height() - h}, {s.width() / 2 + 5, s.height() / 3 + 7}};
            for (int[] c : cams) {
                int[] a = pixels(s, c[0], c[1], w, h, false), b = pixels(s, c[0], c[1], w, h, true);
                int diff = 0;
                for (int i = 0; i < a.length; i++) {
                    int d = Math.max(Math.abs(((a[i] >> 16) & 255) - ((b[i] >> 16) & 255)),
                            Math.max(Math.abs(((a[i] >> 8) & 255) - ((b[i] >> 8) & 255)), Math.abs((a[i] & 255) - (b[i] & 255))));
                    if (d > 2) diff++;
                }
                assertTrue("level " + level + " camera " + c[0] + "," + c[1] + ": " + diff + " pixels differ", diff == 0);
            }
        }
        LoadedStage.chunkCache = true;
    }

    private static int[] pixels(Stage s, int x, int y, int w, int h, boolean cache) {
        LoadedStage.chunkCache = cache;
        Image img = Image.createImage(w, h);
        Graphics g = img.getGraphics();
        g.setColor(0);
        g.fillRect(0, 0, w, h);
        s.drawLayer(g, 0, x, y, w, h);
        s.drawLayer(g, 1, x, y, w, h);
        int[] px = new int[w * h];
        img.getRGB(px, 0, w, 0, 0, w, h);
        return px;
    }
}
