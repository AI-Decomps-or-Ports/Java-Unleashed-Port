package unleashed.pc;

import javax.sound.midi.MidiSystem;
import javax.sound.midi.Synthesizer;

/**
 * The one software synthesizer (Java's built-in Gervill) the game's MIDI music plays through, opened
 * when first needed. On a computer without a sound device it can't open: then every sound is silent
 * but still lasts as long as it would (the game waits for some to end), see {@link MidiPlayer}.
 */
final class PcAudio {
    private static Synthesizer synth;
    private static boolean failed;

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
    }
}
