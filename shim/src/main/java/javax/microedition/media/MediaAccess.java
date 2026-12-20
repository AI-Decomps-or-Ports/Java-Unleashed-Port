package javax.microedition.media;

/** Not MIDP: lets {@code unleashed.port.Shim} pause and resume all sounds with the application. */
public final class MediaAccess {
    private MediaAccess() {
    }

    public static void suspendAll() {
        ShimPlayer.suspendAll();
    }

    public static void resumeAll() {
        ShimPlayer.resumeAll();
    }
}
