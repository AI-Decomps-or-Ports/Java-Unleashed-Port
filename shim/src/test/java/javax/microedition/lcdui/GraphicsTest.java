package javax.microedition.lcdui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

/** The drawing primitives, against the MIDP 2.0 specification. */
public class GraphicsTest {
    private static final int W = 0xFFFFFFFF;
    private static final int R = 0xFFFF0000;
    private static final int G = 0xFF00FF00;
    private static final int B = 0xFF0000FF;

    /** A mutable w x h image (white) and its Graphics. */
    private static Image canvas(int w, int h) {
        return Image.createImage(w, h);
    }

    private static int[] pixels(Image img) {
        int[] out = new int[img.getWidth() * img.getHeight()];
        img.getRGB(out, 0, img.getWidth(), 0, 0, img.getWidth(), img.getHeight());
        return out;
    }

    private static int px(Image img, int x, int y) {
        int[] one = new int[1];
        img.getRGB(one, 0, 1, x, y, 1, 1);
        return one[0];
    }

    private static int count(Image img, int color) {
        int n = 0;
        for (int p : pixels(img)) {
            if (p == color) {
                n++;
            }
        }
        return n;
    }

    /** "#" = color, "." = white; one string per row. */
    private static void assertPicture(Image img, int color, String... rows) {
        StringBuilder want = new StringBuilder();
        StringBuilder got = new StringBuilder();
        for (int y = 0; y < rows.length; y++) {
            want.append(rows[y]).append('\n');
            for (int x = 0; x < img.getWidth(); x++) {
                int p = px(img, x, y);
                got.append(p == color ? '#' : p == W ? '.' : '?');
            }
            got.append('\n');
        }
        assertEquals(want.toString(), got.toString());
    }

    // ---------------------------------------------------------------- basics

    @Test
    public void newMutableImageIsWhiteAndOpaque() {
        Image img = canvas(3, 2);
        assertTrue(img.isMutable());
        assertEquals(6, count(img, W));
    }

    @Test
    public void newGraphicsState() {
        Graphics g = canvas(10, 8).getGraphics();
        assertEquals(0, g.getColor());
        assertEquals(0, g.getClipX());
        assertEquals(0, g.getClipY());
        assertEquals(10, g.getClipWidth());
        assertEquals(8, g.getClipHeight());
        assertEquals(0, g.getTranslateX());
        assertEquals(Graphics.SOLID, g.getStrokeStyle());
        assertTrue(g.getFont() == Font.getDefaultFont());
    }

    @Test
    public void setColorIgnoresAlpha() {
        Graphics g = canvas(1, 1).getGraphics();
        g.setColor(0x12345678);
        assertEquals(0x345678, g.getColor());
        g.setColor(1, 2, 3);
        assertEquals(0x010203, g.getColor());
        assertEquals(1, g.getRedComponent());
        try {
            g.setColor(256, 0, 0);
            fail();
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void fillRectCoversExactlyWidthByHeight() {
        Image img = canvas(6, 5);
        Graphics g = img.getGraphics();
        g.setColor(0xFF0000);
        g.fillRect(1, 1, 3, 2);
        assertPicture(img, R,
                "......",
                ".###..",
                ".###..",
                "......",
                "......");
        g.fillRect(0, 0, 0, 5); // zero width: nothing
        g.fillRect(0, 0, 5, -1);
        assertEquals(6, count(img, R));
    }

    @Test
    public void drawRectCoversWidthPlusOne() {
        Image img = canvas(6, 5);
        Graphics g = img.getGraphics();
        g.setColor(0xFF0000);
        g.drawRect(1, 1, 3, 2);
        assertPicture(img, R,
                "......",
                ".####.",
                ".#..#.",
                ".####.",
                "......");
    }

    @Test
    public void drawLineIncludesBothEnds() {
        Image img = canvas(5, 5);
        Graphics g = img.getGraphics();
        g.setColor(0xFF0000);
        g.drawLine(0, 0, 4, 4);
        g.drawLine(4, 0, 4, 0); // a single point
        assertPicture(img, R,
                "#...#",
                ".#...",
                "..#..",
                "...#.",
                "....#");
        img = canvas(5, 3);
        g = img.getGraphics();
        g.setColor(0xFF0000);
        g.drawLine(4, 1, 0, 1);
        assertPicture(img, R, ".....", "#####", ".....");
        // Slanted: Java2D's Bresenham takes the minor step at the half-way tie.
        img = canvas(5, 3);
        g = img.getGraphics();
        g.setColor(0xFF0000);
        g.drawLine(0, 0, 4, 2);
        assertPicture(img, R, "#....", ".##..", "...##");
    }

    // ---------------------------------------------------------------- clip and translate

    @Test
    public void clipLimitsDrawing() {
        Image img = canvas(6, 4);
        Graphics g = img.getGraphics();
        g.setClip(2, 1, 2, 2);
        g.setColor(0xFF0000);
        g.fillRect(0, 0, 6, 4);
        assertPicture(img, R,
                "......",
                "..##..",
                "..##..",
                "......");
    }

    @Test
    public void clipRectIntersects() {
        Graphics g = canvas(10, 10).getGraphics();
        g.setClip(2, 2, 6, 6);
        g.clipRect(4, 0, 10, 5);
        assertEquals(4, g.getClipX());
        assertEquals(2, g.getClipY());
        assertEquals(4, g.getClipWidth());
        assertEquals(3, g.getClipHeight());
        g.clipRect(100, 100, 1, 1);
        assertEquals(0, g.getClipWidth());
        assertEquals(0, g.getClipHeight());
    }

    @Test
    public void clipIsRelativeToTheTranslatedOrigin() {
        Image img = canvas(6, 4);
        Graphics g = img.getGraphics();
        g.translate(2, 1);
        assertEquals(-2, g.getClipX());
        assertEquals(-1, g.getClipY());
        g.setClip(0, 0, 1, 1); // the clip moves with the origin: pixel (2, 1)
        assertEquals(0, g.getClipX());
        g.translate(-2, -1);
        assertEquals(2, g.getClipX());
        assertEquals(1, g.getClipY());
        g.setColor(0xFF0000);
        g.fillRect(0, 0, 6, 4);
        assertPicture(img, R, "......", "..#...", "......", "......");
    }

    @Test
    public void clipOutsideTheImageIsKeptAsSetButDrawsNothingOutside() {
        Image img = canvas(4, 4);
        Graphics g = img.getGraphics();
        g.setClip(-10, -10, 100, 100);
        assertEquals(-10, g.getClipX());
        assertEquals(100, g.getClipWidth());
        g.setColor(0xFF0000);
        g.fillRect(-5, -5, 50, 50);
        assertEquals(16, count(img, R));
    }

    @Test
    public void emptyClipDrawsNothing() {
        Image img = canvas(4, 4);
        Graphics g = img.getGraphics();
        g.setClip(1, 1, 0, 3);
        g.setColor(0xFF0000);
        g.fillRect(0, 0, 4, 4);
        g.drawLine(0, 0, 3, 3);
        g.drawString("A", 0, 0, 0);
        assertEquals(16, count(img, W));
    }

    // ---------------------------------------------------------------- images and anchors

    /** 3 x 2 opaque image: R G B / G B R (asymmetric under every transform). */
    private static Image source() {
        return Image.createRGBImage(new int[] {R, G, B, G, B, R}, 3, 2, false);
    }

    private static int[] region(Image img, int x, int y, int w, int h) {
        int[] out = new int[w * h];
        img.getRGB(out, 0, w, x, y, w, h);
        return out;
    }

    @Test
    public void drawImageAnchors() {
        int[][] cases = {
            // anchor, x, y, expected top-left
            {0, 4, 4, 4, 4},
            {Graphics.TOP | Graphics.LEFT, 4, 4, 4, 4},
            {Graphics.TOP | Graphics.HCENTER, 4, 4, 3, 4},
            {Graphics.TOP | Graphics.RIGHT, 4, 4, 1, 4},
            {Graphics.VCENTER | Graphics.LEFT, 4, 4, 4, 3},
            {Graphics.BOTTOM | Graphics.LEFT, 4, 4, 4, 2},
            {Graphics.BOTTOM | Graphics.RIGHT, 4, 4, 1, 2},
            {Graphics.VCENTER | Graphics.HCENTER, 4, 4, 3, 3},
        };
        for (int[] c : cases) {
            Image img = canvas(10, 10);
            img.getGraphics().drawImage(source(), c[1], c[2], c[0]);
            assertArrayEquals("anchor " + c[0], pixels(source()), region(img, c[3], c[4], 3, 2));
            assertEquals("anchor " + c[0], 100 - 6, count(img, W));
        }
    }

    @Test
    public void invalidImageAnchorsThrow() {
        Graphics g = canvas(4, 4).getGraphics();
        int[] bad = {Graphics.BASELINE | Graphics.LEFT, Graphics.TOP, Graphics.LEFT,
            Graphics.TOP | Graphics.BOTTOM | Graphics.LEFT, Graphics.LEFT | Graphics.RIGHT | Graphics.TOP, 128 | Graphics.TOP | Graphics.LEFT};
        for (int a : bad) {
            try {
                g.drawImage(source(), 0, 0, a);
                fail("anchor " + a);
            } catch (IllegalArgumentException expected) {
            }
        }
    }

    /**
     * Expected result of each transform, built from MIDP's definitions: MIRROR reflects about the
     * vertical center line, ROTn rotates clockwise, MIRROR_ROTn mirrors first, then rotates.
     */
    private static int[][] transformed(int[][] img, int transform) {
        boolean mirror;
        int quarterTurns;
        switch (transform) {
            case 0: mirror = false; quarterTurns = 0; break;     // TRANS_NONE
            case 5: mirror = false; quarterTurns = 1; break;     // TRANS_ROT90
            case 3: mirror = false; quarterTurns = 2; break;     // TRANS_ROT180
            case 6: mirror = false; quarterTurns = 3; break;     // TRANS_ROT270
            case 2: mirror = true; quarterTurns = 0; break;      // TRANS_MIRROR
            case 7: mirror = true; quarterTurns = 1; break;      // TRANS_MIRROR_ROT90
            case 1: mirror = true; quarterTurns = 2; break;      // TRANS_MIRROR_ROT180
            case 4: mirror = true; quarterTurns = 3; break;      // TRANS_MIRROR_ROT270
            default: throw new IllegalArgumentException();
        }
        int[][] out = img;
        if (mirror) {
            int h = out.length;
            int w = out[0].length;
            int[][] m = new int[h][w];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    m[y][w - 1 - x] = out[y][x];
                }
            }
            out = m;
        }
        for (int t = 0; t < quarterTurns; t++) {
            int h = out.length;
            int w = out[0].length;
            int[][] r = new int[w][h]; // clockwise: (x, y) -> (h - 1 - y, x)
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    r[x][h - 1 - y] = out[y][x];
                }
            }
            out = r;
        }
        return out;
    }

    @Test
    public void drawRegionAllEightTransforms() {
        int[][] src = {{R, G, B}, {G, B, R}};
        String[] names = {"NONE", "MIRROR_ROT180", "MIRROR", "ROT180", "MIRROR_ROT270", "ROT90", "ROT270", "MIRROR_ROT90"};
        for (int t = 0; t < 8; t++) {
            int[][] want = transformed(src, t);
            int h = want.length;
            int w = want[0].length;
            Image img = canvas(8, 8);
            img.getGraphics().drawRegion(source(), 0, 0, 3, 2, t, 2, 3, Graphics.TOP | Graphics.LEFT);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    assertEquals(names[t] + " at " + x + "," + y, want[y][x], px(img, 2 + x, 3 + y));
                }
            }
            assertEquals(names[t], 64 - 6, count(img, W));
        }
    }

    @Test
    public void drawRegionTransformsMatchSpecExamples() {
        // MIDP's own descriptions: ROT90 turns the top-left corner to the top-right; MIRROR_ROT270
        // is the transpose; MIRROR_ROT180 is a vertical flip.
        Image img = canvas(2, 3);
        img.getGraphics().drawRegion(source(), 0, 0, 3, 2, 5, 0, 0, 0);
        assertEquals(R, px(img, 1, 0));
        img = canvas(2, 3);
        img.getGraphics().drawRegion(source(), 0, 0, 3, 2, 4, 0, 0, 0);
        assertArrayEquals(new int[] {R, G, G, B, B, R}, pixels(img));
        img = canvas(3, 2);
        img.getGraphics().drawRegion(source(), 0, 0, 3, 2, 1, 0, 0, 0);
        assertArrayEquals(new int[] {G, B, R, R, G, B}, pixels(img));
    }

    @Test
    public void drawRegionAnchorAppliesToTheTransformedSize() {
        // ROT90 turns the 3 x 2 region into 2 x 3; BOTTOM|RIGHT at (6, 6) puts it at (4, 3).
        Image img = canvas(8, 8);
        img.getGraphics().drawRegion(source(), 0, 0, 3, 2, 5, 6, 6, Graphics.BOTTOM | Graphics.RIGHT);
        int[][] want = transformed(new int[][] {{R, G, B}, {G, B, R}}, 5);
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 2; x++) {
                assertEquals(want[y][x], px(img, 4 + x, 3 + y));
            }
        }
        // HCENTER|VCENTER: 2 x 3 centered on (4, 4) starts at (3, 3).
        img = canvas(8, 8);
        img.getGraphics().drawRegion(source(), 0, 0, 3, 2, 5, 4, 4, Graphics.VCENTER | Graphics.HCENTER);
        assertEquals(want[0][0], px(img, 3, 3));
        assertEquals(want[2][1], px(img, 4, 5));
    }

    @Test
    public void drawRegionOfAPartOfTheImage() {
        Image img = canvas(4, 4);
        img.getGraphics().drawRegion(source(), 1, 0, 2, 2, 0, 1, 1, 0); // G B / B R
        assertArrayEquals(new int[] {G, B, B, R}, region(img, 1, 1, 2, 2));
        assertEquals(12, count(img, W));
    }

    @Test
    public void drawRegionChecksItsArguments() {
        Image dst = canvas(4, 4);
        Graphics g = dst.getGraphics();
        int[][] bad = {{-1, 0, 3, 2}, {0, 0, 4, 2}, {1, 1, 3, 2}, {0, 0, -1, 2}};
        for (int[] b : bad) {
            try {
                g.drawRegion(source(), b[0], b[1], b[2], b[3], 0, 0, 0, 0);
                fail("region " + b[0] + "," + b[1] + "," + b[2] + "," + b[3]);
            } catch (IllegalArgumentException expected) {
            }
        }
        try {
            g.drawRegion(source(), 0, 0, 3, 2, 8, 0, 0, 0);
            fail("transform 8");
        } catch (IllegalArgumentException expected) {
        }
        try {
            g.drawRegion(dst, 0, 0, 1, 1, 0, 2, 2, 0);
            fail("source is the destination");
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void drawRegionIsClipped() {
        Image img = canvas(4, 2);
        Graphics g = img.getGraphics();
        g.setClip(1, 0, 1, 4);
        g.drawRegion(source(), 0, 0, 3, 2, 3, 0, 0, 0); // ROT180: R B G / B G R
        assertArrayEquals(new int[] {W, B, W, W, W, G, W, W}, pixels(img));
    }

    // ---------------------------------------------------------------- alpha

    @Test
    public void createRGBImageWithoutAlphaIsOpaque() {
        Image src = Image.createRGBImage(new int[] {0x00FF0000, 0x7F00FF00}, 2, 1, false);
        assertFalse(src.isMutable());
        Image img = canvas(2, 1);
        img.getGraphics().drawImage(src, 0, 0, 0);
        assertArrayEquals(new int[] {R, G}, pixels(img));
        int[] out = new int[2];
        src.getRGB(out, 0, 2, 0, 0, 2, 1);
        assertArrayEquals(new int[] {R, G}, out);
    }

    @Test
    public void createRGBImageWithAlphaBlends() {
        Image src = Image.createRGBImage(new int[] {0x00FF0000, 0xFF00FF00, 0x800000FF, 0x40000000}, 4, 1, true);
        Image img = canvas(4, 1);
        img.getGraphics().drawImage(src, 0, 0, 0);
        int[] p = pixels(img);
        assertEquals("alpha 0 leaves the destination", W, p[0]);
        assertEquals("alpha 255 replaces it", G, p[1]);
        // 0x80 blue over white: each channel = a * src + (1 - a) * dst, rounded, a = 128 / 255.
        assertEquals(0xFF7F7FFF, p[2]);
        // 0x40 black over white: 255 * (1 - 64 / 255) = 191.
        assertEquals(0xFFBFBFBF, p[3]);
        // The image keeps its alpha.
        int[] out = new int[4];
        src.getRGB(out, 0, 4, 0, 0, 4, 1);
        assertEquals(0x800000FF, out[2]);
    }

    @Test
    public void drawingOnAMutableImageKeepsItOpaque() {
        Image layer = canvas(2, 1);
        Graphics lg = layer.getGraphics();
        lg.drawImage(Image.createRGBImage(new int[] {0x00000000, 0x80000000}, 2, 1, true), 0, 0, 0);
        int[] p = pixels(layer);
        assertEquals(0xFF, p[0] >>> 24);
        assertEquals(0xFF, p[1] >>> 24);
        // ...and drawing it elsewhere copies it as opaque.
        Image dst = Image.createImage(2, 1);
        Graphics dg = dst.getGraphics();
        dg.setColor(0xFF0000);
        dg.fillRect(0, 0, 2, 1);
        dg.drawImage(layer, 0, 0, 0);
        assertArrayEquals(p, pixels(dst));
    }

    @Test
    public void drawRGBWithAndWithoutAlpha() {
        Image img = canvas(2, 2);
        Graphics g = img.getGraphics();
        int[] data = {0x00FF0000, 0xFF00FF00, 0x00000000, 0x000000FF};
        g.drawRGB(data, 0, 2, 0, 0, 2, 1, true);
        g.drawRGB(data, 2, 2, 0, 1, 2, 1, false);
        assertArrayEquals(new int[] {W, G, 0xFF000000, B}, pixels(img));
    }

    @Test
    public void immutableImagesHaveNoGraphics() {
        try {
            source().getGraphics();
            fail();
        } catch (IllegalStateException expected) {
        }
    }

    @Test
    public void createImageFromRegionWithTransform() {
        Image t = Image.createImage(source(), 0, 0, 3, 2, 5);
        assertEquals(2, t.getWidth());
        assertEquals(3, t.getHeight());
        int[][] want = transformed(new int[][] {{R, G, B}, {G, B, R}}, 5);
        int[] got = pixels(t);
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 2; x++) {
                assertEquals(want[y][x], got[y * 2 + x]);
            }
        }
    }

    @Test
    public void copyAreaMovesPixels() {
        Image img = canvas(4, 1);
        Graphics g = img.getGraphics();
        g.setColor(0xFF0000);
        g.fillRect(0, 0, 1, 1);
        g.copyArea(0, 0, 2, 1, 2, 0, 0);
        assertArrayEquals(new int[] {R, W, R, W}, pixels(img));
    }

    // ---------------------------------------------------------------- triangles and arcs

    @Test
    public void fillTriangleCoversWhatJava2DCovers() {
        Image img = canvas(5, 5);
        Graphics g = img.getGraphics();
        g.setColor(0xFF0000);
        g.fillTriangle(0, 0, 4, 0, 0, 4);
        // Java2D (FreeJ2ME) samples a quarter pixel up-left of the centers, so the slanted edge
        // takes the pixels it passes through the middle of: 4 + 3 + 2 + 1.
        assertPicture(img, R,
                "####.",
                "###..",
                "##...",
                "#....",
                ".....");
    }

    @Test
    public void trianglesSharingAnEdgeNeitherOverlapNorLeaveGaps() {
        Image a = canvas(6, 6);
        Graphics ga = a.getGraphics();
        ga.setColor(0xFF0000);
        ga.fillTriangle(1, 1, 5, 1, 1, 5);
        Image b = canvas(6, 6);
        Graphics gb = b.getGraphics();
        gb.setColor(0xFF0000);
        gb.fillTriangle(5, 1, 5, 5, 1, 5);
        int both = 0;
        int either = 0;
        for (int y = 0; y < 6; y++) {
            for (int x = 0; x < 6; x++) {
                boolean ia = px(a, x, y) == R;
                boolean ib = px(b, x, y) == R;
                if (ia && ib) {
                    both++;
                }
                if (ia || ib) {
                    either++;
                    assertTrue(x >= 1 && x < 5 && y >= 1 && y < 5);
                }
            }
        }
        assertEquals(0, both);
        assertEquals(16, either);
    }

    @Test
    public void fillTriangleIsClippedAndOrderIndependent() {
        Image a = canvas(8, 8);
        Graphics ga = a.getGraphics();
        ga.setColor(0xFF0000);
        ga.fillTriangle(0, 7, 7, 7, 3, 0);
        Image b = canvas(8, 8);
        Graphics gb = b.getGraphics();
        gb.setColor(0xFF0000);
        gb.fillTriangle(3, 0, 0, 7, 7, 7);
        assertArrayEquals(pixels(a), pixels(b));
        Image c = canvas(8, 8);
        Graphics gc = c.getGraphics();
        gc.setColor(0xFF0000);
        gc.setClip(0, 4, 8, 4);
        gc.fillTriangle(0, 7, 7, 7, 3, 0);
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int want = y >= 4 ? px(a, x, y) : W;
                assertEquals(want, px(c, x, y));
            }
        }
    }

    @Test
    public void fillArcFullCircleIsSymmetricAndInsideItsBox() {
        Image img = canvas(12, 12);
        Graphics g = img.getGraphics();
        g.setColor(0xFF0000);
        g.fillArc(1, 1, 10, 10, 0, 360);
        for (int y = 0; y < 12; y++) {
            for (int x = 0; x < 12; x++) {
                boolean in = px(img, x, y) == R;
                if (x < 1 || x > 10 || y < 1 || y > 10) {
                    assertFalse(in);
                }
                assertEquals(in, px(img, 11 - x, y) == R);
                assertEquals(in, px(img, x, 11 - y) == R);
                assertEquals(in, px(img, y, x) == R);
            }
        }
        assertTrue(px(img, 6, 6) == R);
        assertTrue(px(img, 1, 1) != R);
    }

    @Test
    public void fillArcQuarterIsTheTopRight() {
        Image img = canvas(10, 10);
        Graphics g = img.getGraphics();
        g.setColor(0xFF0000);
        g.fillArc(0, 0, 10, 10, 0, 90); // counterclockwise from 3 o'clock to 12 o'clock
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 10; x++) {
                if (px(img, x, y) == R) {
                    assertTrue(x >= 5 && y < 5);
                }
            }
        }
        assertTrue(count(img, R) > 10);
        // A negative arc angle goes clockwise: 0 to -90 is the bottom right.
        img = canvas(10, 10);
        g = img.getGraphics();
        g.setColor(0xFF0000);
        g.fillArc(0, 0, 10, 10, 0, -90);
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 10; x++) {
                if (px(img, x, y) == R) {
                    assertTrue(x >= 5 && y >= 5);
                }
            }
        }
    }

    @Test
    public void drawArcCoversWidthPlusOne() {
        Image img = canvas(12, 12);
        Graphics g = img.getGraphics();
        g.setColor(0xFF0000);
        g.drawArc(1, 1, 10, 10, 0, 360);
        // The four extreme points of the outline.
        assertEquals(R, px(img, 11, 6));
        assertEquals(R, px(img, 1, 6));
        assertEquals(R, px(img, 6, 1));
        assertEquals(R, px(img, 6, 11));
        assertEquals(W, px(img, 6, 6));
        assertEquals(W, px(img, 0, 0));
    }

    // ---------------------------------------------------------------- text

    @Test
    public void drawStringDefaultFontAnchors() {
        Font f = Font.getDefaultFont();
        int w = f.stringWidth("AB");
        assertEquals(2 * f.charWidth('A'), w);
        // TOP|LEFT (also anchor 0): every pixel inside [x, x + w) x [y, y + height).
        for (int anchor : new int[] {0, Graphics.TOP | Graphics.LEFT}) {
            Image img = canvas(40, 30);
            Graphics g = img.getGraphics();
            g.drawString("AB", 5, 7, anchor);
            assertInside(img, 5, 7, w, f.getHeight());
        }
        Image img = canvas(40, 30);
        img.getGraphics().drawString("AB", 30, 7, Graphics.TOP | Graphics.RIGHT);
        assertInside(img, 30 - w, 7, w, f.getHeight());
        img = canvas(40, 30);
        img.getGraphics().drawString("AB", 20, 7, Graphics.TOP | Graphics.HCENTER);
        assertInside(img, 20 - w / 2, 7, w, f.getHeight());
        img = canvas(40, 30);
        img.getGraphics().drawString("AB", 5, 20, Graphics.BASELINE | Graphics.LEFT);
        assertInside(img, 5, 20 - f.getBaselinePosition(), w, f.getBaselinePosition());
        img = canvas(40, 30);
        img.getGraphics().drawString("gy", 5, 25, Graphics.BOTTOM | Graphics.LEFT);
        assertInside(img, 5, 25 - f.getHeight(), w, f.getHeight());
    }

    private static void assertInside(Image img, int x0, int y0, int w, int h) {
        int black = 0xFF000000;
        int n = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if (px(img, x, y) == black) {
                    n++;
                    assertTrue("pixel " + x + "," + y + " outside " + x0 + "," + y0 + " " + w + "x" + h,
                            x >= x0 && x < x0 + w && y >= y0 && y < y0 + h);
                }
            }
        }
        assertTrue("text drew nothing", n > 0);
    }

    @Test
    public void textAnchorsVcenterIsInvalid() {
        Graphics g = canvas(4, 4).getGraphics();
        try {
            g.drawString("A", 0, 0, Graphics.VCENTER | Graphics.LEFT);
            fail();
        } catch (IllegalArgumentException expected) {
        }
    }

    @Test
    public void everyPrintableCharacterHasAGlyph() {
        Font f = Font.getDefaultFont();
        for (char c = 33; c < 127; c++) {
            Image img = canvas(10, 12);
            img.getGraphics().drawChar(c, 0, 0, 0);
            assertTrue("glyph for " + c, count(img, 0xFF000000) > 0);
            assertTrue(f.charWidth(c) > 0);
        }
    }
}
