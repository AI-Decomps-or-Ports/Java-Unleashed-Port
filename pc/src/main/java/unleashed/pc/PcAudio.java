package unleashed.pc;

import java.util.ArrayList;
import java.util.List;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Synthesizer;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Line;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;

/**
 * The one software synthesizer (Java's built-in Gervill) the game's MIDI music plays through, opened
 * when first needed, the sound output it plays on, and a mute switch (the window is in the background).
 * On a computer without a sound device it can't open: then every sound is silent but still lasts as
 * long as it would (the game waits for some to end), see {@link MidiPlayer}.
 *
 * <p>Output device: Java Sound takes the default line from the system property
 * {@code javax.sound.sampled.SourceDataLine} ("#mixer name"), which both the synthesizer and the sound
 * effects use when they open; so a device is chosen before the sound starts (the game process sets it
 * at start; the launcher reopens its music).
 */
final class PcAudio {
    static final String OUTPUT_PROPERTY = "javax.sound.sampled.SourceDataLine";

    private static Synthesizer synth;
    private static boolean failed;
    private static volatile boolean muted;

    private PcAudio() {}

    /** The open synthesizer, or null when there is no sound. */
    static synchronized Synthesizer synth() {
        if (synth == null && !failed) {
            try {
                Synthesizer s = MidiSystem.getSynthesizer();
                s.open();
                synth = s;
            } catch (Exception | LinkageError e) {
                failed = true;
                System.err.println("sound: no MIDI synthesizer (" + e + "); playing silently");
            }
        }
        return synth;
    }

    static synchronized void close() {
        if (synth != null) {
            synth.close();
            synth = null;
        }
        failed = false;
    }

    static boolean muted() {
        return muted;
    }

    /** Silences (or brings back) all music and effects; the players keep running. */
    static void setMuted(boolean on) {
        muted = on;
        MidiPlayer.volumeChanged();
    }

    /** The outputs Java Sound offers for playing sound (mixer names), the system's default first excluded. */
    static List<String> outputs() {
        List<String> r = new ArrayList<>();
        try {
            Line.Info line = new Line.Info(SourceDataLine.class);
            for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
                if (AudioSystem.getMixer(mi).isLineSupported(line) && !r.contains(mi.getName())) r.add(mi.getName());
            }
        } catch (RuntimeException | LinkageError e) {
            // no sound system: only the default
        }
        return r;
    }

    /** Plays on {@code name} from the next time sound opens (null or empty: the system's default). */
    static void useOutput(String name) {
        if (name == null || name.isEmpty()) System.clearProperty(OUTPUT_PROPERTY);
        else System.setProperty(OUTPUT_PROPERTY, "#" + name);
    }
}
