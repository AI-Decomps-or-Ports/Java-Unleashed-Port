package unleashed.launcher;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PixelScalerTest {
    private static final int K = 0xFF000000, W = 0xFFFFFFFF;

    @Test
    public void flatPicturesStayFlat() {
        int[] src = new int[5 * 4];
        java.util.Arrays.fill(src, 0xFF123456);
        for (int f = 2; f <= 3; f++) {
            int[] dst = new int[5 * f * 4 * f];
            PixelScaler.scale(src, 5, 4, dst, f);
            for (int p : dst) assertEquals(0xFF123456, p);
        }
    }

    @Test
    public void straightEdgesStayStraight() {
        // Left half black, right half white: nothing to round off.
        int w = 4, h = 3;
        int[] src = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) src[y * w + x] = x < 2 ? K : W;
        int[] dst = new int[w * 3 * h * 3];
        PixelScaler.scale3x(src, w, h, dst);
        for (int y = 0; y < h * 3; y++) for (int x = 0; x < w * 3; x++) assertEquals(x < 6 ? K : W, dst[y * w * 3 + x]);
    }

    @Test
    public void scale2xRoundsAStaircase() {
        // A diagonal step: the black pixel at the corner of the step gets its outer corner cut.
        int[] src = {
            W, W, W,
            W, K, K,
            W, K, K,
        };
        int[] dst = new int[36];
        PixelScaler.scale2x(src, 3, 3, dst);
        // Centre pixel (1,1) is K with B (above) = W, D (left) = W, F = K, H = K: B==D, so its
        // top-left becomes W; the other three stay K.
        assertEquals(W, dst[2 * 6 + 2]);
        assertEquals(K, dst[2 * 6 + 3]);
        assertEquals(K, dst[3 * 6 + 2]);
        assertEquals(K, dst[3 * 6 + 3]);
    }

    @Test
    public void scale3xMatchesTheRulesOnOnePixel() {
        // E = K, B = W above, D = W left, F = K, H = K, A = W, C = W, G = W, I = K.
        int[] src = {
            W, W, W,
            W, K, K,
            W, K, K,
        };
        int[] dst = new int[81];
        PixelScaler.scale3x(src, 3, 3, dst);
        int o = 3 * 9 + 3;
        int[] block = new int[9];
        for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) block[y * 3 + x] = dst[o + y * 9 + x];
        // E0 = D (W); E1 = B since D==B and E!=C; E3 = D since D==B and E!=G; the rest E.
        assertArrayEquals(new int[] {W, W, K, W, K, K, K, K, K}, block);
    }

    @Test
    public void factorFollowsTheScreenScale() {
        assertEquals(2, PixelScaler.factorFor(2.5f));
        assertEquals(3, PixelScaler.factorFor(4.9f));
    }
}
