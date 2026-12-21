package javax.microedition.media.control;

import javax.microedition.media.Control;

/** MIDP 2.0 media: a Player's volume, 0 to 100, and mute. */
public interface VolumeControl extends Control {
    void setMute(boolean mute);

    boolean isMuted();

    /** Sets the level (clamped to 0..100) and returns the level set. */
    int setLevel(int level);

    int getLevel();
}
