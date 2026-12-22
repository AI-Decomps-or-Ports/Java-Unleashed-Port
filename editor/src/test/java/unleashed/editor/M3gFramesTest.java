package unleashed.editor;

import static org.junit.Assert.assertEquals;

import java.io.File;
import org.junit.Assume;
import org.junit.Test;
import unleashed.advance.stage.GameData;

/**
 * The 3D objects' pictures for .uastage files match the PC build's (tools/unleashed/m3g.py, m3gframes.py): the size,
 * the model point and the number of drawn pixels of a pillar, a clock tower and the toppling column, from the
 * 240x320 jar (skipped without it).
 */
public class M3gFramesTest {
    private static int[] frame(String model, String tex, int deg, double[] axis, double scale, double[] pre, int[] meta) throws Exception {
        M3gFrames.Model m = M3gFrames.Model.load(GameData.read(model));
        return M3gFrames.frame(m, M3gFrames.texture(GameData.read(tex)), deg, axis, scale, pre, meta);
    }

    private static int drawn(int[] f) {
        int n = 0;
        for (int p : f) if (p != 0) n++;
        return n;
    }

    @Test
    public void picturesAsThePcBuilds() throws Exception {
        File jar = new File(System.getProperty("unleashed.jar240", "/home/claude/gamefiles/game_240x320_v125.jar"));
        Assume.assumeTrue("240x320 jar not available", jar.isFile());
        GameData.installPath(jar);
        int[] meta = new int[9];
        int[] f = frame("/ZhuZi.m3g", "/ZhuZi2.png", 0, new double[] {0, -1, 0}, 2.5, null, meta);
        assertEquals(224, meta[0]);
        assertEquals(943, meta[1]);
        assertEquals(114, meta[2]);
        assertEquals(935, meta[3]);
        assertEquals(171057, drawn(f));
        f = frame("/rome.m3g", "/rome.png", 45, new double[] {0, 0, -1}, 0.6, new double[] {-55, -20}, meta);
        assertEquals(172, meta[0]);
        assertEquals(172, meta[1]);
        assertEquals(75, meta[2]);
        assertEquals(175, meta[3]);
        assertEquals(10101, drawn(f));
        f = frame("/zhonglou.m3g", "/zhonglou.png", 0, new double[] {0, -1, 0}, 3.2, null, meta);
        assertEquals(209, meta[0]);
        assertEquals(657, meta[1]);
        assertEquals(87237, drawn(f));
    }
}
