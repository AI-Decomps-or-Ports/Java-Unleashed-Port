package unleashed.hdart;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import org.junit.After;
import org.junit.Test;

/**
 * Review tests for the ART switch (reviewer of the MAIN-PORT ART team), on invented data only:
 * no blur in Resample, Classic untouched without a jar, unmapped parts fall back to Classic, and a
 * broken 240x320 jar fails with an IOException (never a crash, never a null entry).
 */
public class HdArtReviewTest {
    @After
    public void reset() {
        HdArt.setMobile(false);
        HdArt.install(null);
        HdArt.setFactory(null);
        HdArt.setDrawMode(HdArt.HIRES);
    }

    // ---------------------------------------------------------------- no blur

    @Test
    public void resampleOnlyEverCopiesSourcePixels() {
        Random r = new Random(7);
        int[][] ratios = {{4, 5}, {5, 4}, {11, 15}, {15, 11}, {1, 1}, {3, 5}, {5, 3}};
        for (int[] q : ratios) {
            for (int t = 0; t < 20; t++) {
                int w = 1 + r.nextInt(40), h = 1 + r.nextInt(40);
                int[] src = new int[w * h];
                Set<Integer> colours = new HashSet<Integer>();
                for (int i = 0; i < src.length; i++) {
                    src[i] = r.nextInt(4) == 0 ? 0 : 0xFF000000 | r.nextInt(0x1000000);
                    colours.add(src[i]);
                }
                Resample.Out o = Resample.scale(src, w, h, r.nextInt(41) - 20, r.nextInt(41) - 20, q[0], q[1]);
                for (int p : o.argb) {
                    assertTrue(q[0] + "/" + q[1] + ": " + Integer.toHexString(p) + " is a new colour (smoothing)",
                            p == 0 || colours.contains(p));
                }
            }
        }
    }

    @Test
    public void resampleSizeFollowsTheRatio() {
        int[] src = new int[240 * 30];
        Arrays.fill(src, 0xFF102030);
        Resample.Out o = Resample.scale(src, 240, 30, 0, 0, 11, 15);
        assertEquals(176, o.w);
        assertEquals(22, o.h);
        o = Resample.scale(src, 240, 30, 0, 0, 1, 1);
        assertEquals(240, o.w);
        assertArrayEquals(src, o.argb);
    }

    // ---------------------------------------------------------------- Classic untouched

    @Test
    public void withoutAJarNothingIsBoundOrActive() {
        HdArt.install(null);
        HdArt.setMobile(true);
        assertFalse(HdArt.active());
        assertNull(HdArt.bindClassic(new byte[] {(byte) 0xDF, 5, 0, 0, 0, 0, 0, 0}));
        Image screen = Image.createImage(20, 20);
        assertFalse(HdArt.boostAura(screen.getGraphics(), 4, 0, 10, 10, 0));
    }

    @Test
    public void jarInstalledButClassicChosenIsInactive() {
        HdArt.install(new HdPacks(name -> null));
        HdArt.setMobile(false);
        assertFalse(HdArt.active());
        Image screen = Image.createImage(20, 20);
        assertFalse(HdArt.boostAura(screen.getGraphics(), 4, 0, 10, 10, 0));
    }

    @Test
    public void plainScreenScaleIsTheBindingScale() {
        Image screen = Image.createImage(20, 20);
        int[] e = HdArt.effectiveScale(screen.getGraphics(), 4, 5);
        assertEquals(4, e[0]);
        assertEquals(5, e[1]);
        assertEquals(0, e[2]);
    }

    // ---------------------------------------------------------------- fallback to Classic

    /** A fake decoded sprite: anims[a] = frames of its animation frames; frames >= drawn draw nothing. */
    static final class FakeView implements SpriteView {
        final int[][] anims;
        final int frames, drawn;
        final int colour;

        FakeView(int frames, int drawn, int colour, int[]... anims) {
            this.anims = anims;
            this.frames = frames;
            this.drawn = drawn;
            this.colour = colour;
        }

        public int moduleCount() { return 1; }
        public int frameCount() { return frames; }
        public int animCount() { return anims.length; }
        public int aframeCount(int a) { return anims[a].length; }
        public int aframeTime(int a, int f) { return 1; }
        public int aframeFrame(int a, int f) { return anims[a][f]; }
        public int aframeX(int a, int f) { return 0; }
        public int aframeY(int a, int f) { return 0; }
        public int aframeFlags(int a, int f) { return 0; }
        public int paletteCount() { return 1; }
        public int frameRectCount(int f) { return f < drawn ? 1 : 0; }

        public int[] frameBounds(int f, int dx, int dy, int flip) {
            return f < drawn ? new int[] {dx - 5, dy - 10, dx + 5, dy} : null;
        }

        public int[] renderFrame(int f, int palette, int dx, int dy, int flip, int[] box) {
            int[] px = new int[(box[2] - box[0]) * (box[3] - box[1])];
            Arrays.fill(px, colour);
            return px;
        }
    }

    /** A one-segment pack whose entries are plain (flag 2) payloads. */
    static byte[] pack(byte[]... entries) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int n = entries.length;
        int at = 4 + 2 + 4 * (n + 1);
        o.write(new byte[] {(byte) n, 0, 1, 0, 0, 0});
        int[] offs = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            offs[i] = at;
            if (i < n) {
                at += 1 + entries[i].length;
            }
        }
        for (int v : offs) {
            o.write(v);
            o.write(v >> 8);
            o.write(v >> 16);
            o.write(v >> 24);
        }
        for (byte[] e : entries) {
            o.write(2);
            o.write(e);
        }
        return o.toByteArray();
    }

    private static final byte[] SPRITE_PAYLOAD = {(byte) 0xDF, 0x05, 0, 0, 0, 0, 0, 0};

    private Binding fakeBinding(final FakeView hd) throws IOException {
        final byte[] p7 = pack(SPRITE_PAYLOAD);
        HdArt.install(new HdPacks(name -> "7".equals(name) ? p7 : null));
        HdArt.setFactory(payload -> hd);
        HdArt.setMobile(true);
        return Binding.to("7", 0);
    }

    @Test
    public void unmappedAnimationsFallBackToClassic() throws IOException {
        // v1.2.5: anim 0 draws frame 0, anim 1 has a frame that draws nothing, no anim 2
        FakeView hd = new FakeView(2, 1, 0xFF00FF00, new int[] {0}, new int[] {1});
        FakeView classic = new FakeView(1, 1, 0xFFFF0000, new int[] {0}, new int[] {0}, new int[] {0});
        Binding b = fakeBinding(hd);
        Image screen = Image.createImage(40, 40);
        Graphics g = screen.getGraphics();
        assertTrue("mapped anim is drawn with the 240x320 art", b.paintAFrame(g, classic, 0, 0, 20, 20, 0, 0));
        assertFalse("empty v1.2.5 frame keeps Classic", b.paintAFrame(g, classic, 1, 0, 20, 20, 0, 0));
        assertFalse("anim missing in v1.2.5 keeps Classic", b.paintAFrame(g, classic, 2, 0, 20, 20, 0, 0));
        assertFalse("rotated draws keep Classic", b.paintAFrame(g, classic, 0, 0, 20, 20, 4, 0));
        assertEquals(Binding.CLASSIC, b.mapAnim(classic, 2));
        assertEquals(Binding.CLASSIC, b.anim(0, Binding.CLASSIC).mapAnim(classic, 0));
    }

    @Test
    public void timeMatchedFramesStayInRange() throws IOException {
        int[] seven = {0, 0, 0, 0, 0, 0, 0};
        FakeView hd = new FakeView(1, 1, 0xFF00FF00, seven);
        FakeView classic = new FakeView(1, 1, 0xFFFF0000, new int[] {0, 0, 0});
        Binding b = fakeBinding(hd);
        int last = -1;
        for (int f = 0; f < 3; f++) {
            int m = b.mapAFrame(classic, 0, f, 0);
            assertTrue(m >= 0 && m < 7);
            assertTrue("frames advance in order", m > last);
            last = m;
        }
    }

    @Test
    public void aBrokenSpriteInTheJarFallsBackToClassic() throws IOException {
        final byte[] p7 = pack(SPRITE_PAYLOAD);
        HdArt.install(new HdPacks(name -> "7".equals(name) ? p7 : null));
        HdArt.setFactory(payload -> {
            throw new IllegalStateException("corrupt sprite");
        });
        HdArt.setMobile(true);
        FakeView classic = new FakeView(1, 1, 0xFFFF0000, new int[] {0});
        Image screen = Image.createImage(40, 40);
        assertFalse(Binding.to("7", 0).paintAFrame(screen.getGraphics(), classic, 0, 0, 20, 20, 0, 0));
        assertFalse("missing entry", Binding.to("7", 9).paintAFrame(screen.getGraphics(), classic, 0, 0, 20, 20, 0, 0));
        assertFalse("missing pack", Binding.to("5", 0).paintAFrame(screen.getGraphics(), classic, 0, 0, 20, 20, 0, 0));
    }

    // ---------------------------------------------------------------- broken jars: IOException, never a crash

    @Test
    public void truncatedLzmaIsAnIOException() {
        byte[] s = {0x5D, 0, 0, (byte) 0x80, 0, 100, 0, 0, 0, 0, 0, 0, 0, 0, 1, 2};
        try {
            Lzma.decode(s, 0);
            fail("decoded a truncated stream");
        } catch (IOException expected) {
            // ok
        }
    }

    /**
     * A corrupt header can declare any unpacked size up to 256 MB, and decode allocates it before
     * reading a byte: an OutOfMemoryError on a phone (an Error: ArtSettings.check and apply don't
     * catch it). Real entries are far smaller, so anything over 16 MB must be refused as an IOException.
     */
    @Test
    public void lzmaRefusesHugeDeclaredSizes() {
        long size = 200L << 20;
        byte[] s = new byte[13 + 5];
        s[0] = 0x5D;
        s[3] = (byte) 0x80;
        for (int i = 0; i < 8; i++) {
            s[5 + i] = (byte) (size >>> (8 * i));
        }
        try {
            Lzma.decode(s, 0);
            fail("decoded a 200 MB entry from 5 bytes");
        } catch (IOException e) {
            assertTrue("refused by size, not after allocating it: " + e.getMessage(),
                    e.getMessage().contains("too large"));
        }
    }

    @Test
    public void packOffsetsPastTheEndAreAnIOException() throws IOException {
        final byte[] p = pack(new byte[] {1, 2, 3});
        p[4 + 2 + 4] = (byte) 0xF0; // end offset of entry 0 past the file
        HdPacks packs = new HdPacks(name -> "7".equals(name) ? p : null);
        try {
            packs.entry("7", 0);
            fail("read past the pack");
        } catch (IOException expected) {
            // ok
        }
    }

    @Test
    public void truncatedOffsetTableIsAnIOException() {
        final byte[] p = {5, 0, 1, 0, 0, 0, 20, 0, 0, 0};
        HdPacks packs = new HdPacks(name -> "7".equals(name) ? p : null);
        try {
            packs.entry("7", 0);
            fail("read a pack whose offset table is cut off");
        } catch (IOException expected) {
            // ok
        } catch (RuntimeException e) {
            fail("broken pack must be an IOException, got " + e);
        }
    }

    @Test
    public void entriesAreNeverNull() {
        // two segments whose first-entry numbers go backwards (corrupt): entries must be data or an IOException
        final byte[] base = {3, 0, 2, 0, 0, 0, 1, 0, 12, 0, 0, 0, 13, 0, 0, 0, 2};
        final byte[] seg1 = {8, 0, 0, 0, 10, 0, 0, 0, 2, 7};
        HdPacks packs = new HdPacks(name -> "7".equals(name) ? base : "7.1".equals(name) ? seg1 : null);
        for (int i = 0; i < 3; i++) {
            try {
                assertNotNull("entry " + i, packs.entry("7", i));
            } catch (IOException expected) {
                // ok
            } catch (RuntimeException e) {
                fail("broken pack must be an IOException, got " + e);
            }
        }
    }

    @Test
    public void missingPackIsAnIOException() {
        HdPacks packs = new HdPacks(name -> null);
        try {
            packs.entry("7", 0);
            fail();
        } catch (IOException expected) {
            // ok
        }
    }
}
