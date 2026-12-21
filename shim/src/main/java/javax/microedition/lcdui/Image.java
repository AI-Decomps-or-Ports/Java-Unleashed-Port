package javax.microedition.lcdui;

import java.io.IOException;
import java.io.InputStream;

/**
 * MIDP 2.0 Image: ARGB pixels in an int array. Mutable images (from {@link #createImage(int, int)})
 * are opaque and start white; immutable ones may have alpha (from {@link #createRGBImage} with
 * processAlpha).
 *
 * <p>Not supported: decoding PNG files ({@code createImage(String)}, {@code createImage(byte[], ...)},
 * {@code createImage(InputStream)}); this game never uses them. They throw IOException.
 */
public class Image {
    final int width;
    final int height;
    /** width * height pixels, row by row, 0xAARRGGBB. */
    final int[] pixels;
    final boolean mutable;
    /** True if some pixel may be not fully opaque (only possible for immutable images). */
    final boolean alpha;
    /**
     * Port speed-up for drawing: for an immutable image whose pixels are all either fully
     * transparent or fully opaque, the opaque runs of each row (rowStart[y] .. rowStart[y + 1] in
     * {@code runs}, pairs of start and length), so they can be copied whole. Made on first use;
     * {@link #NO_RUNS} when some pixel is partly transparent. Drawing gives the same pixels.
     */
    int[] runs, rowStart;
    /** PORT (ART: MOBILE JAVA): a stand-in screen drawn at renderNum/renderDen (tools only). */
    int renderNum = 1, renderDen = 1;
    static final int[] NO_RUNS = new int[0];

    /** The opaque runs (see {@link #runs}), or NO_RUNS. Immutable images only. */
    final int[] runs() {
        if (runs != null) return runs;
        int n = 0;
        for (int i = 0; i < pixels.length; i++) {
            int a = pixels[i] >>> 24;
            if (a != 0 && a != 0xFF) {
                runs = NO_RUNS;
                return runs;
            }
        }
        int[] starts = new int[height + 1];
        int[] tmp = new int[16];
        for (int y = 0; y < height; y++) {
            starts[y] = n;
            int row = y * width;
            int x = 0;
            while (x < width) {
                while (x < width && (pixels[row + x] >>> 24) == 0) x++;
                if (x >= width) break;
                int x0 = x;
                while (x < width && (pixels[row + x] >>> 24) != 0) x++;
                if (n + 2 > tmp.length) tmp = java.util.Arrays.copyOf(tmp, tmp.length * 2);
                tmp[n++] = x0;
                tmp[n++] = x - x0;
            }
        }
        starts[height] = n;
        rowStart = starts;
        runs = java.util.Arrays.copyOf(tmp, n);
        return runs;
    }

    Image(int width, int height, boolean mutable, boolean alpha) {
        this.width = width;
        this.height = height;
        this.pixels = new int[width * height];
        this.mutable = mutable;
        this.alpha = alpha;
    }

    public static Image createImage(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("size");
        }
        Image img = new Image(width, height, true, false);
        java.util.Arrays.fill(img.pixels, 0xFFFFFFFF);
        return img;
    }

    public static Image createImage(Image source) {
        if (source == null) {
            throw new NullPointerException();
        }
        if (!source.mutable) {
            return source;
        }
        Image img = new Image(source.width, source.height, false, false);
        System.arraycopy(source.pixels, 0, img.pixels, 0, img.pixels.length);
        return img;
    }

    /** MIDP 2.0: an immutable image from a transformed region of {@code image}. */
    public static Image createImage(Image image, int x, int y, int width, int height, int transform) {
        if (image == null) {
            throw new NullPointerException();
        }
        if (transform < 0 || transform > 7) {
            throw new IllegalArgumentException("transform");
        }
        if (width <= 0 || height <= 0 || x < 0 || y < 0
                || (long) x + width > image.width || (long) y + height > image.height) {
            throw new IllegalArgumentException("region");
        }
        boolean swap = (transform & 4) != 0;
        int w = swap ? height : width;
        int h = swap ? width : height;
        // Pixels are copied as they are (alpha included); the result is immutable.
        Image out = new Image(w, h, false, image.alpha);
        Image src = image;
        for (int v = 0; v < h; v++) {
            for (int u = 0; u < w; u++) {
                int sx;
                int sy;
                switch (transform) {
                    case 0: sx = u; sy = v; break;
                    case 1: sx = u; sy = height - 1 - v; break;
                    case 2: sx = width - 1 - u; sy = v; break;
                    case 3: sx = width - 1 - u; sy = height - 1 - v; break;
                    case 4: sx = v; sy = u; break;
                    case 5: sx = v; sy = height - 1 - u; break;
                    case 6: sx = width - 1 - v; sy = u; break;
                    default: sx = width - 1 - v; sy = height - 1 - u; break;
                }
                out.pixels[v * w + u] = src.pixels[(y + sy) * src.width + (x + sx)];
            }
        }
        return out;
    }

    public static Image createImage(String name) throws IOException {
        if (name == null) {
            throw new NullPointerException();
        }
        throw new IOException("PNG images are not supported by this shim: " + name);
    }

    public static Image createImage(byte[] imageData, int imageOffset, int imageLength) {
        if (imageData == null) {
            throw new NullPointerException();
        }
        throw new IllegalArgumentException("PNG images are not supported by this shim");
    }

    public static Image createImage(InputStream stream) throws IOException {
        if (stream == null) {
            throw new NullPointerException();
        }
        throw new IOException("PNG images are not supported by this shim");
    }

    /**
     * MIDP 2.0: an immutable image from ARGB pixels. With processAlpha false every pixel is
     * opaque (its alpha byte ignored); with it true, the alpha bytes are kept.
     */
    public static Image createRGBImage(int[] rgb, int width, int height, boolean processAlpha) {
        if (rgb == null) {
            throw new NullPointerException();
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("size");
        }
        if ((long) width * height > rgb.length) {
            throw new ArrayIndexOutOfBoundsException("rgb too short");
        }
        int n = width * height;
        boolean anyAlpha = false;
        if (processAlpha) {
            for (int i = 0; i < n; i++) {
                if ((rgb[i] >>> 24) != 0xFF) {
                    anyAlpha = true;
                    break;
                }
            }
        }
        Image img = new Image(width, height, false, anyAlpha);
        if (processAlpha) {
            System.arraycopy(rgb, 0, img.pixels, 0, n);
        } else {
            for (int i = 0; i < n; i++) {
                img.pixels[i] = rgb[i] | 0xFF000000;
            }
        }
        return img;
    }

    /** A new Graphics that draws into this mutable image. */
    public Graphics getGraphics() {
        if (!mutable) {
            throw new IllegalStateException("immutable image");
        }
        return new Graphics(pixels, width, height, this, renderNum, renderDen);
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public boolean isMutable() {
        return mutable;
    }

    /** MIDP 2.0: copies ARGB pixels out (mutable images give alpha 0xFF everywhere). */
    public void getRGB(int[] rgbData, int offset, int scanlength, int x, int y, int width, int height) {
        if (rgbData == null) {
            throw new NullPointerException();
        }
        if (x < 0 || y < 0 || width < 0 || height < 0
                || (long) x + width > this.width || (long) y + height > this.height) {
            throw new IllegalArgumentException("region");
        }
        if (Math.abs(scanlength) < width) {
            throw new IllegalArgumentException("scanlength");
        }
        if (width == 0 || height == 0) {
            return;
        }
        long first = offset + Math.min(0L, (long) scanlength * (height - 1));
        long last = offset + Math.max(0L, (long) scanlength * (height - 1)) + width - 1;
        if (first < 0 || last >= rgbData.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
        for (int row = 0; row < height; row++) {
            System.arraycopy(pixels, (y + row) * this.width + x, rgbData, offset + row * scanlength, width);
        }
    }
}
