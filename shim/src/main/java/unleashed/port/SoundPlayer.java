package unleashed.port;

/** One loaded sound, as the platform plays it. Backs javax.microedition.media.Player. */
public interface SoundPlayer {
    /** Load it so {@link #start} is quick. */
    void prefetch();

    /** Start or resume playing. */
    void start();

    /** Pause; {@link #start} continues from here. */
    void stop();

    /** Free it; it isn't used again. */
    void close();

    /** How many times to play: 1 = once, -1 = loop forever (MIDP's meaning). */
    void setLoopCount(int count);

    /** Volume 0..100. */
    void setVolume(int level);

    /** True while it is playing. */
    boolean isPlaying();
}
