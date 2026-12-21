package javax.microedition.media;

/** MIDP 2.0 media: a media operation failed. */
public class MediaException extends Exception {
    public MediaException() {
    }

    public MediaException(String reason) {
        super(reason);
    }
}
