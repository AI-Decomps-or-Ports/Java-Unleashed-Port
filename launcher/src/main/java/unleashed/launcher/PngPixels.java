package unleashed.launcher;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * A small PNG reader for the port's own button-prompt sheets (plain Java, so the shared launcher can
 * read them on the PC and on Android alike): 8-bit RGBA or RGB, not interlaced, every filter. The
 * pixels come out as ARGB, exactly as stored (no colour management, no smoothing).
 */
public final class PngPixels {
    public final int width, height;
    /** ARGB, row by row. */
    public final int[] argb;

    private PngPixels(int width, int height, int[] argb) {
        this.width = width;
        this.height = height;
        this.argb = argb;
    }

    public int at(int x, int y) {
        return argb[y * width + x];
    }

    public static PngPixels read(InputStream raw) throws IOException {
        DataInputStream in = new DataInputStream(raw);
        long sig = in.readLong();
        if (sig != 0x89504E470D0A1A0AL) throw new IOException("not a PNG");
        int w = 0, h = 0, type = -1;
        ByteArrayOutputStream idat = new ByteArrayOutputStream();
        while (true) {
            int len = in.readInt();
            byte[] kind = new byte[4];
            in.readFully(kind);
            byte[] data = new byte[len];
            in.readFully(data);
            in.readInt(); // CRC
            String k = new String(kind, "ISO-8859-1");
            if (k.equals("IHDR")) {
                w = be(data, 0);
                h = be(data, 4);
                int depth = data[8] & 0xFF;
                type = data[9] & 0xFF;
                int interlace = data[12] & 0xFF;
                if (depth != 8 || (type != 6 && type != 2) || interlace != 0) {
                    throw new IOException("only 8-bit RGB / RGBA PNGs without interlacing");
                }
            } else if (k.equals("IDAT")) {
                idat.write(data);
            } else if (k.equals("IEND")) {
                break;
            }
        }
        if (w <= 0 || h <= 0) throw new IOException("no image header");
        int bpp = type == 6 ? 4 : 3, stride = w * bpp;
        byte[] raw2 = inflate(idat.toByteArray(), h * (stride + 1));
        int[] out = new int[w * h];
        byte[] prev = new byte[stride], cur = new byte[stride];
        int p = 0;
        for (int y = 0; y < h; y++) {
            int filter = raw2[p++] & 0xFF;
            System.arraycopy(raw2, p, cur, 0, stride);
            p += stride;
            unfilter(filter, cur, prev, bpp);
            for (int x = 0; x < w; x++) {
                int i = x * bpp;
                int a = bpp == 4 ? cur[i + 3] & 0xFF : 0xFF;
                out[y * w + x] = a << 24 | (cur[i] & 0xFF) << 16 | (cur[i + 1] & 0xFF) << 8 | (cur[i + 2] & 0xFF);
            }
            byte[] t = prev;
            prev = cur;
            cur = t;
        }
        return new PngPixels(w, h, out);
    }

    private static int be(byte[] b, int o) {
        return (b[o] & 0xFF) << 24 | (b[o + 1] & 0xFF) << 16 | (b[o + 2] & 0xFF) << 8 | (b[o + 3] & 0xFF);
    }

    private static byte[] inflate(byte[] z, int size) throws IOException {
        Inflater inf = new Inflater();
        inf.setInput(z);
        byte[] out = new byte[size];
        try {
            int n = 0;
            while (n < size && !inf.finished()) {
                int got = inf.inflate(out, n, size - n);
                if (got == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                n += got;
            }
            if (n < size) throw new IOException("PNG data cut short");
        } catch (DataFormatException e) {
            throw new IOException("bad PNG data", e);
        } finally {
            inf.end();
        }
        return out;
    }

    private static void unfilter(int f, byte[] cur, byte[] prev, int bpp) throws IOException {
        for (int i = 0; i < cur.length; i++) {
            int a = i >= bpp ? cur[i - bpp] & 0xFF : 0, b = prev[i] & 0xFF, c = i >= bpp ? prev[i - bpp] & 0xFF : 0;
            int x = cur[i] & 0xFF;
            switch (f) {
                case 0: break;
                case 1: x += a; break;
                case 2: x += b; break;
                case 3: x += (a + b) >> 1; break;
                case 4: {
                    int pa = Math.abs(b - c), pb = Math.abs(a - c), pc = Math.abs(a + b - 2 * c);
                    x += pa <= pb && pa <= pc ? a : pb <= pc ? b : c;
                    break;
                }
                default: throw new IOException("bad PNG filter " + f);
            }
            cur[i] = (byte) x;
        }
    }
}
