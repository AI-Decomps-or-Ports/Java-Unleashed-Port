package javax.microedition.media;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * MIDP 2.0 media Manager. {@link #createPlayer(InputStream, String)} reads the whole stream and
 * hands the bytes to the platform ({@code Host.createSoundPlayer}); the returned Player follows
 * MIDP's state machine and passes start / stop / loop count / volume to the platform's sound.
 */
public final class Manager {
    public static final String TONE_DEVICE_LOCATOR = "device://tone";

    private Manager() {
    }

    public static String[] getSupportedContentTypes(String protocol) {
        return new String[] {"audio/midi", "audio/x-wav", "audio/mpeg", "audio/amr"};
    }

    public static String[] getSupportedProtocols(String contentType) {
        return new String[0];
    }

    public static Player createPlayer(String locator) throws IOException, MediaException {
        if (locator == null) {
            throw new IllegalArgumentException("locator");
        }
        throw new MediaException("locators are not supported: " + locator);
    }

    public static Player createPlayer(InputStream stream, String type) throws IOException, MediaException {
        if (stream == null) {
            throw new IllegalArgumentException("stream");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = stream.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return new ShimPlayer(out.toByteArray(), type);
    }

    /** Plays a tone: the shim has no tone generator, so this does nothing (after checking arguments). */
    public static void playTone(int note, int duration, int volume) throws MediaException {
        if (note < 0 || note > 127 || duration <= 0) {
            throw new IllegalArgumentException();
        }
    }
}
