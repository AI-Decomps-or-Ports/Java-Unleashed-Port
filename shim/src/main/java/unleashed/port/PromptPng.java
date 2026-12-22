package unleashed.port;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * PORT: BUTTON PROMPTS, reads the port's own prompt sheets (PNG, 8-bit RGBA or RGB, not interlaced) into
 * ARGB pixels. The shim has no PNG decoder of its own (the game's pictures are not PNG files), and these
 * sheets are the only PNG files the shim reads.
 */
final class PromptPng {
    private PromptPng() {
    }

    /** The decoded picture: width, height, then width * height ARGB pixels. */
    static final class Picture {
        final int width, height;
        final int[] argb;

        Picture(int width, int height, int[] argb) {
            this.width = width;
            this.height = height;
            this.argb = argb;
        }
    }

    static Picture read(InputStream raw) throws IOException {
        DataInputStream in = new DataInputStream(raw);
        byte[] sig = new byte[8];
        in.readFully(sig);
        if ((sig[0] & 0xFF) != 0x89 || sig[1] != 'P' || sig[2] != 'N' || sig[3] != 'G') throw new IOException("not a PNG");
        int width = 0, height = 0, colorType = -1;
        ByteArrayOutputStream idat = new ByteArrayOutputStream();
        while (true) {
            int len = in.readInt();
            byte[] type = new byte[4];
            in.readFully(type);
            byte[] data = new byte[len];
            in.readFully(data);
            in.readInt(); // CRC
            String t = new String(type, "US-ASCII");
            if (t.equals("IHDR")) {
                width = be(data, 0);
                height = be(data, 4);
                int depth = data[8] & 0xFF;
                colorType = data[9] & 0xFF;
                int interlace = data[12] & 0xFF;
                if (depth != 8 || (colorType != 6 && colorType != 2) || interlace != 0) {
                    throw new IOException("unsupported PNG (depth " + depth + ", colour type " + colorType + ", interlace " + interlace + ")");
                }
            } else if (t.equals("IDAT")) {
                idat.write(data);
            } else if (t.equals("IEND")) {
                break;
            }
        }
        if (width <= 0 || height <= 0) throw new IOException("no PNG header");
        int bpp = colorType == 6 ? 4 : 3, stride = width * bpp;
        byte[] raws = new byte[(stride + 1) * height];
        Inflater inf = new Inflater();
        inf.setInput(idat.toByteArray());
        try {
            int n = 0;
            while (n < raws.length && !inf.finished()) {
                int k = inf.inflate(raws, n, raws.length - n);
                if (k == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                n += k;
            }
            if (n < raws.length) throw new IOException("PNG data too short");
        } catch (DataFormatException e) {
            throw new IOException("bad PNG data", e);
        } finally {
            inf.end();
        }
        byte[] prev = new byte[stride], cur = new byte[stride];
        int[] argb = new int[width * height];
        for (int y = 0; y < height; y++) {
            int filter = raws[y * (stride + 1)] & 0xFF;
            System.arraycopy(raws, y * (stride + 1) + 1, cur, 0, stride);
            for (int i = 0; i < stride; i++) {
                int a = i >= bpp ? cur[i - bpp] & 0xFF : 0, b = prev[i] & 0xFF, c = i >= bpp ? prev[i - bpp] & 0xFF : 0;
                int x = cur[i] & 0xFF;
                switch (filter) {
                    case 0: break;
                    case 1: x += a; break;
                    case 2: x += b; break;
                    case 3: x += (a + b) >> 1; break;
                    case 4: x += paeth(a, b, c); break;
                    default: throw new IOException("bad PNG filter " + filter);
                }
                cur[i] = (byte) x;
            }
            for (int px = 0; px < width; px++) {
                int o = px * bpp;
                int r = cur[o] & 0xFF, g = cur[o + 1] & 0xFF, bl = cur[o + 2] & 0xFF, al = bpp == 4 ? cur[o + 3] & 0xFF : 255;
                argb[y * width + px] = al << 24 | r << 16 | g << 8 | bl;
            }
            byte[] t = prev;
            prev = cur;
            cur = t;
        }
        return new Picture(width, height, argb);
    }

    private static int paeth(int a, int b, int c) {
        int p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
        return pa <= pb && pa <= pc ? a : pb <= pc ? b : c;
    }

    private static int be(byte[] d, int o) {
        return (d[o] & 0xFF) << 24 | (d[o + 1] & 0xFF) << 16 | (d[o + 2] & 0xFF) << 8 | d[o + 3] & 0xFF;
    }
}
