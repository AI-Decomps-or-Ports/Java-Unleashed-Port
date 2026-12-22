package unleashed.stages125;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import org.junit.Test;

/**
 * The dragon pillars' helpers (docs/STAGES125.md, "The dragon pillars"): the M3G reader's matrices and
 * its refusal of anything that isn't an M3G file, and the PNG decoder for the pillar's texture. Only
 * invented data: no model or texture of any jar.
 */
public class M3gTest {
    @Test
    public void matricesTransformAsColumnVectors() {
        float[] p = {1, 0, 0, 1};
        assertPoint(new float[] {1, 0, 0}, M3g.identity(), p);
        assertPoint(new float[] {4, 2, 3}, M3g.translation(3, 2, 3), p);
        assertPoint(new float[] {2.5f, 0, 0}, M3g.scaling(2.5f, 2.5f, 2.5f), p);
        // 90 degrees about (0, -1, 0), the pillars' axis: x goes to +z
        assertPoint(new float[] {0, 0, 1}, M3g.rotation(90, 0, -1, 0), p);
        // translation after scaling
        assertPoint(new float[] {5, 2, 3}, M3g.mul(M3g.translation(3, 2, 3), M3g.scaling(2, 2, 2)), p);
    }

    private static void assertPoint(float[] expected, float[] m, float[] p) {
        for (int r = 0; r < 3; r++) {
            float v = 0;
            for (int k = 0; k < 4; k++) {
                v += m[r * 4 + k] * p[k];
            }
            assertEquals("row " + r, expected[r], v, 1e-4f);
        }
    }

    @Test
    public void anythingButAnM3gFileIsRefused() {
        for (byte[] b : new byte[][] {new byte[0], "not a model".getBytes(), new byte[64]}) {
            try {
                M3g.parse(b);
                fail("parsed " + b.length + " bytes");
            } catch (IOException expected) {
                // refused
            }
        }
    }

    @Test
    public void pngsDecodeToArgb() throws Exception {
        for (int type : new int[] {BufferedImage.TYPE_INT_RGB, BufferedImage.TYPE_INT_ARGB}) {
            BufferedImage img = new BufferedImage(5, 3, type);
            int[] argb = new int[15];
            for (int i = 0; i < argb.length; i++) {
                argb[i] = 0xFF000000 | i * 0x110B07;
            }
            img.setRGB(0, 0, 5, 3, argb, 0, 5);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(img, "png", out);
            int[] size = new int[2];
            int[] decoded = Pillar3D.decodePng(out.toByteArray(), size);
            assertArrayEquals(new int[] {5, 3}, size);
            assertArrayEquals(argb, decoded);
        }
    }
}
