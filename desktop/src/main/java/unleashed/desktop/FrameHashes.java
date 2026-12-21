package unleashed.desktop;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * {@code --hashes file}: one line per presented frame, "index seconds sha1", where the SHA-1 is of the
 * frame's size (two big-endian ints) and its pixels as RGB bytes, row by row. Only hashes: nothing
 * of the picture can be got back from them, so they may be kept in the repository (frames may not).
 * With {@code --fixed-clock} the file is the same, byte for byte, every run of the same script.
 */
final class FrameHashes {
    private final File file;
    private final StringBuilder lines = new StringBuilder();
    private final MessageDigest sha1;
    private byte[] buf = new byte[0];

    FrameHashes(File file) {
        this.file = file;
        try {
            sha1 = MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        lines.append("# frame seconds sha1(width, height, RGB pixels)\n");
    }

    /** Called from present (holding the host's frame lock). */
    void add(long index, double seconds, int[] argb, int w, int h) {
        lines.append(index).append(' ').append(String.format(Locale.ROOT, "%.3f", seconds)).append(' ')
                .append(hash(sha1, buf = ensure(buf, w * h * 3 + 8), argb, w, h)).append('\n');
    }

    private static byte[] ensure(byte[] b, int n) {
        return b.length >= n ? b : new byte[n];
    }

    /** The SHA-1 of a frame as lower-case hex (also used by the regression test). */
    static String hash(MessageDigest md, byte[] scratch, int[] argb, int w, int h) {
        int n = w * h;
        int o = 0;
        for (int v : new int[] {w, h}) {
            scratch[o++] = (byte) (v >>> 24);
            scratch[o++] = (byte) (v >>> 16);
            scratch[o++] = (byte) (v >>> 8);
            scratch[o++] = (byte) v;
        }
        for (int i = 0; i < n; i++) {
            int p = argb[i];
            scratch[o++] = (byte) (p >>> 16);
            scratch[o++] = (byte) (p >>> 8);
            scratch[o++] = (byte) p;
        }
        md.reset();
        md.update(scratch, 0, o);
        byte[] d = md.digest();
        StringBuilder sb = new StringBuilder(40);
        for (byte b : d) {
            sb.append(Character.forDigit((b >>> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        }
        return sb.toString();
    }

    void write() throws IOException {
        File parent = file.getAbsoluteFile().getParentFile();
        if (parent != null) {
            parent.mkdirs();
        }
        Files.write(file.toPath(), lines.toString().getBytes(StandardCharsets.UTF_8));
    }
}
