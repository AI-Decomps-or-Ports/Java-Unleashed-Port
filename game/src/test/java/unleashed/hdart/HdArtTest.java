package unleashed.hdart;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.io.ByteArrayOutputStream;
import org.junit.Test;

/** The art switch's pure parts, on invented data only (no game files needed). */
public class HdArtTest {
    private static final String STREAM = "5d00008000ffffffffffffffff00299bc9c6b07a05b3c55deaf47e6b94d3433509d87491ab6ab6fd8dd0452acc5f3b89212d335f9663ad01255f802ee04c5096238996a8b0d5c6eeb6ff14dac17803d7c15ed6a6f1498f91277311080b2b0ba977d0fd808928d901311671969a2e7a009cf2a15f2be0685fe23f6efcc5f6ce79b11da6d72e419d74137ad327fdf811aad859939b5792ecec50f26fa42841b060f8236a13d37ecf6cf7e5d197d68176df0a5fd3f70a1c2db380eab4bdfff2b2fb2cf9d295d53c344d66ee59c714fe9c8053407ac9cb47dd5cf082bd8e036afef9924d0e09cde1dbe11008e5bf4c07cadf8dc7ca067e74e7e8bdbd23deede79cd6f7de6768dc54e2951f38452899b9720a747a5c0b78711faad401484dfffc032400";

    private static byte[] expected() {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int i = 0; i < 20; i++) {
            byte[] b = "Sonic port test: invented bytes. ".getBytes();
            o.write(b, 0, b.length);
        }
        for (int i = 0; i < 256; i++) {
            o.write(i);
        }
        return o.toByteArray();
    }

    private static byte[] hex(String s) {
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) {
            b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        }
        return b;
    }

    @Test
    public void decodesLzmaWithEndMarker() throws Exception {
        assertArrayEquals(expected(), Lzma.decode(hex(STREAM), 0));
    }

    @Test
    public void decodesLzmaWithKnownSize() throws Exception {
        byte[] s = hex(STREAM);
        int n = expected().length;
        for (int i = 0; i < 8; i++) {
            s[5 + i] = (byte) (i < 4 ? n >>> (8 * i) : 0);
        }
        assertArrayEquals(expected(), Lzma.decode(s, 0));
    }

    @Test
    public void packEntriesAreUnpacked() throws Exception {
        final byte[] payload = hex(STREAM);
        // one segment, two entries: an LZMA one (flag 0x81) and a plain one (flag 0x02)
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int header = 4 + 2 + 3 * 4;
        int a = header, b = a + 1 + payload.length, end = b + 3;
        o.write(new byte[] {2, 0, 1, 0, 0, 0});
        for (int v : new int[] {a, b, end}) {
            o.write(v); o.write(v >> 8); o.write(v >> 16); o.write(v >> 24);
        }
        o.write(0x81);
        o.write(payload, 0, payload.length);
        o.write(new byte[] {2, 7, 9});
        final byte[] file = o.toByteArray();
        HdPacks p = new HdPacks(name -> "7".equals(name) ? file : null);
        assertArrayEquals(expected(), p.entry("7", 0));
        assertArrayEquals(new byte[] {7, 9}, p.entry("7", 1));
        assertEquals(1, p.flag("7", 0));
        assertEquals(2, p.flag("7", 1));
    }

    @Test
    public void resampleKeepsSizeAndCrispEdges() {
        // a 10x10 opaque red square at (0,0) scaled by 4/5 becomes 8x8, still opaque red
        int[] src = new int[100];
        java.util.Arrays.fill(src, 0xFFFF0000);
        Resample.Out o = Resample.scale(src, 10, 10, 0, 0, 4, 5);
        assertEquals(8, o.w);
        assertEquals(8, o.h);
        for (int p : o.argb) {
            assertEquals(0xFFFF0000, p);
        }
        // anchors: a square starting at -5 starts at -4
        o = Resample.scale(src, 10, 10, -5, -5, 4, 5);
        assertEquals(-4, o.x);
        assertEquals(-4, o.y);
    }

    @Test
    public void unknownSpritesHaveNoBinding() {
        assertEquals(null, HdArt.classicId(new byte[] {1, 2, 3}));
    }
}
