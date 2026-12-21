package javax.microedition.lcdui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.Test;

/**
 * PORT (ART: MOBILE JAVA) review tests: the render scale. 1/1 must be the plain MIDP screen
 * (JAVA CLASSIC unchanged); 5/4 must never smooth (owner rule: no blur): every device pixel is a
 * pixel of the image drawn, and drawNative puts art in at its own pixel size.
 */
public class RenderScaleTest {
    private static final Random RND = new Random(1234);

    private static Image randomImage(int w, int h, boolean alpha) {
        int[] px = new int[w * h];
        for (int i = 0; i < px.length; i++) {
            int a = alpha ? (RND.nextInt(3) == 0 ? 0 : 0xFF) : 0xFF;
            px[i] = a << 24 | RND.nextInt(0x1000000);
        }
        return Image.createRGBImage(px, w, h, alpha);
    }

    private static int[] pixels(Image img) {
        int[] out = new int[img.width * img.height];
        img.getRGB(out, 0, img.width, 0, 0, img.width, img.height);
        return out;
    }

    private static Set<Integer> colours(Image img) {
        Set<Integer> s = new HashSet<Integer>();
        for (int p : pixels(img)) {
            s.add(p | 0xFF000000);
        }
        return s;
    }

    /** The same drawing calls on a Graphics. */
    private static void scene(Graphics g, Image a, Image b) {
        g.setColor(0x336699);
        g.fillRect(3, 4, 50, 20);
        g.setColor(0xFF0000);
        g.drawLine(0, 0, 60, 37);
        g.drawLine(5, 30, 5, 50);
        g.drawRect(10, 10, 20, 7);
        g.fillTriangle(40, 40, 70, 45, 50, 70);
        g.fillArc(60, 5, 20, 14, 0, 270);
        g.setClip(2, 2, 70, 60);
        g.translate(-3, 5);
        g.drawImage(a, 12, 9, Graphics.TOP | Graphics.LEFT);
        g.drawRegion(b, 1, 2, 9, 7, Sprite_TRANS_MIRROR_ROT90, 30, 20, Graphics.TOP | Graphics.LEFT);
        g.drawRegion(b, 0, 0, 10, 10, 2, 55, 25, Graphics.HCENTER | Graphics.VCENTER);
        g.drawRGB(pixels(a), 0, a.width, 20, 40, a.width, a.height, true);
    }

    private static final int Sprite_TRANS_MIRROR_ROT90 = 7;

    @Test
    public void oneToOneIsThePlainScreen() {
        Image a = randomImage(13, 11, true);
        Image b = randomImage(12, 12, false);
        int[] plain = new int[88 * 77];
        int[] scaled = new int[88 * 77];
        java.util.Arrays.fill(plain, 0xFFFFFFFF);
        java.util.Arrays.fill(scaled, 0xFFFFFFFF);
        scene(new Graphics(plain, 88, 77, null), a, b);
        scene(new Graphics(scaled, 88, 77, null, 1, 1), a, b);
        assertArrayEquals(plain, scaled);
    }

    @Test
    public void imagesAreNeverSmoothedAtFiveQuarters() {
        for (int t = 0; t < 8; t++) {
            Image src = randomImage(17, 13, t % 2 == 0);
            Image screen = Image.createImage(110, 100); // device pixels of an 88x80 game screen at 5/4
            Graphics g = new Graphics(screen.pixels, 110, 100, screen, 5, 4);
            g.setColor(0x000000);
            g.fillRect(0, 0, 88, 80);
            g.drawRegion(src, 0, 0, 17, 13, t, 7 + t, 9, Graphics.TOP | Graphics.LEFT);
            Set<Integer> allowed = colours(src);
            allowed.add(0xFF000000);
            for (int p : pixels(screen)) {
                assertTrue("transform " + t + ": colour " + Integer.toHexString(p) + " is not a source pixel",
                        allowed.contains(p));
            }
        }
    }

    @Test
    public void fiveQuartersBlitCoversTheGameRectangle() {
        // a 4x4 game-pixel image at game (4, 4) covers device pixels 5..9 on both axes (5x5)
        int[] px = new int[16];
        java.util.Arrays.fill(px, 0xFFFF0000);
        Image src = Image.createRGBImage(px, 4, 4, false);
        Image screen = Image.createImage(20, 20);
        Graphics g = new Graphics(screen.pixels, 20, 20, screen, 5, 4);
        g.drawImage(src, 4, 4, Graphics.TOP | Graphics.LEFT);
        int[] out = pixels(screen);
        for (int y = 0; y < 20; y++) {
            for (int x = 0; x < 20; x++) {
                boolean in = x >= 5 && x < 10 && y >= 5 && y < 10;
                assertEquals("device pixel " + x + "," + y, in ? 0xFFFF0000 : 0xFFFFFFFF, out[y * 20 + x]);
            }
        }
    }

    @Test
    public void drawNativeKeepsThePixelsOneToOne() {
        Image src = randomImage(9, 7, false);
        Image screen = Image.createImage(50, 50);
        Graphics g = new Graphics(screen.pixels, 50, 50, screen, 5, 4);
        g.translate(4, 0);
        g.drawNative(src, 8, 8, -2, 3, 0); // game (12, 8) -> device (15, 10), plus (-2, 3)
        int[] s = pixels(src);
        int[] out = pixels(screen);
        for (int y = 0; y < 7; y++) {
            for (int x = 0; x < 9; x++) {
                assertEquals("pixel " + x + "," + y, s[y * 9 + x], out[(13 + y) * 50 + 13 + x]);
            }
        }
        // nothing else touched
        int changed = 0;
        for (int p : out) {
            if (p != 0xFFFFFFFF) {
                changed++;
            }
        }
        assertEquals(63, changed);
    }

    @Test
    public void drawNativeOnAPlainScreenIsDrawRegion() {
        Image src = randomImage(9, 7, true);
        Image a = Image.createImage(40, 40);
        Image b = Image.createImage(40, 40);
        a.getGraphics().drawNative(src, 10, 11, -3, 2, 2);
        b.getGraphics().drawRegion(src, 0, 0, 9, 7, 2, 7, 13, Graphics.TOP | Graphics.LEFT);
        assertArrayEquals(pixels(b), pixels(a));
    }

    @Test
    public void clipIsKeptInGamePixels() {
        Image screen = Image.createImage(110, 100);
        Graphics g = new Graphics(screen.pixels, 110, 100, screen, 5, 4);
        assertEquals(88, g.getClipWidth());
        assertEquals(80, g.getClipHeight());
        g.setClip(8, 8, 8, 8); // device 10..19
        g.setColor(0x00FF00);
        g.fillRect(0, 0, 88, 80);
        int[] out = pixels(screen);
        for (int y = 0; y < 100; y++) {
            for (int x = 0; x < 110; x++) {
                boolean in = x >= 10 && x < 20 && y >= 10 && y < 20;
                assertEquals("device pixel " + x + "," + y, in ? 0xFF00FF00 : 0xFFFFFFFF, out[y * 110 + x]);
            }
        }
    }
}
