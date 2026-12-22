package unleashed.pc;

import java.io.File;
import unleashed.launcher.SoundPack;

/**
 * The launcher's music (the game's title music, or the track chosen in EXTRAS) and the sound test,
 * read from the player's unpacked game data. Quietly does nothing without the data or a sound device.
 */
final class PcMusic {
    private MidiPlayer player;
    private int track = -1;
    private boolean loop;
    private int volume;

    /** Plays entry {@code t} of the sound pack, looping or once, at {@code volume} (0..100). */
    void start(File gameDir, int t, boolean loop, int volume) {
        if (player != null && (track != t || this.loop != loop)) stop();
        this.volume = volume;
        if (player == null) {
            byte[] data;
            try {
                data = SoundPack.entry(gameDir, SoundPack.PACK, t);
            } catch (Exception e) {
                data = null;
            }
            if (data == null) return;
            player = new MidiPlayer(data, () -> 100);
            player.setLoopCount(loop ? -1 : 1);
            track = t;
            this.loop = loop;
        }
        player.setVolume(volume);
        if (!player.isPlaying()) player.start();
    }

    /** The track loaded, or -1. */
    int track() {
        return player == null ? -1 : track;
    }

    boolean isPlaying() {
        return player != null && player.isPlaying();
    }

    void pause() {
        if (player != null) player.stop();
    }

    void stop() {
        if (player != null) {
            player.close();
            player = null;
            track = -1;
        }
    }
}
