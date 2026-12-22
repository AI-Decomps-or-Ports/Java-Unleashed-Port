package unleashed.pc;

import java.util.ArrayList;
import java.util.List;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Soundbank;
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
 *
 * <p>MUSIC SOUND (docs/PC.md): PHONE (the default) plays Sonivox EAS's instruments, Android's MIDI
 * synthesizer (third_party/sonivox-eas, Apache-2.0, in the jar as {@link #PHONE_BANK}), on a Gervill
 * opened at 22050 Hz like Android's ({@link #openAsPhone}); PC plays Gervill's own instruments at
 * 44100 Hz. A change closes the synthesizer; the next sound opens it the new way.
 */
final class PcAudio {
    static final String OUTPUT_PROPERTY = "javax.sound.sampled.SourceDataLine";

    private static Synthesizer synth;
    private static boolean failed;
    private static volatile boolean muted;

    /** MUSIC SOUND: PHONE's instruments (a SoundFont of Sonivox EAS's wavetable). */
    static final String PHONE_BANK = "/unleashed/pc/sound/sonivox-eas.sf2";
    private static boolean phoneSound = true;
    private static Soundbank phoneBank;
    private static boolean phoneBankFailed;

    private PcAudio() {}

    /** The open synthesizer, or null when there is no sound. */
    static synchronized Synthesizer synth() {
        if (synth == null && !failed) {
            try {
                Synthesizer s = MidiSystem.getSynthesizer();
                Soundbank eas = phoneSound ? phoneBank() : null;
                if (eas != null && openAsPhone(s)) {
                    s.loadAllInstruments(eas);
                } else {
                    s.open();
                    if (eas != null) loadInstruments(s, true);
                }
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

    /** True if the app has PHONE's instruments (then SETTINGS > SOUND shows MUSIC SOUND). */
    static boolean hasPhoneSound() {
        return PcAudio.class.getResource(PHONE_BANK) != null;
    }

    /**
     * MUSIC SOUND: PHONE ({@code true}: Sonivox EAS's instruments) or PC (Gervill's own). Before the
     * synthesizer opens this only takes note; on an open one it swaps the instruments at once.
     */
    static synchronized void usePhoneSound(boolean phone) {
        if (phone == phoneSound) return;
        phoneSound = phone;
        // PHONE runs the synthesizer at 22050 Hz: it opens again (its players make new sequencers)
        if (synth != null) close();
    }

    /** The JVM option that lets PHONE open Gervill at 22050 Hz ({@link #openAsPhone}). */
    static final String SOUND_EXPORTS = "--add-exports=java.desktop/com.sun.media.sound=ALL-UNNAMED";

    /**
     * Opens Gervill as Android's synthesizer runs: 22050 Hz (so nothing above 11 kHz, as on a phone,
     * where higher harmonics fold back below it), linear interpolation (Gervill's default, as EAS), no
     * reverb or chorus (EAS has them off), and without generating Gervill's own instruments. This goes
     * through Gervill's {@code open(SourceDataLine, Map)}, which Java doesn't export: the program's
     * options export it ({@link #SOUND_EXPORTS}); without them, false (then PHONE plays at 44100 Hz).
     */
    private static boolean openAsPhone(Synthesizer s) {
        try {
            java.lang.reflect.Method open = s.getClass().getMethod("open", SourceDataLine.class, java.util.Map.class);
            java.util.Map<String, Object> info = new java.util.HashMap<>();
            info.put("format", new javax.sound.sampled.AudioFormat(22050f, 16, 2, true, false));
            info.put("interpolation", "linear");
            info.put("reverb", false);
            info.put("chorus", false);
            info.put("load default soundbank", false);
            open.invoke(s, null, info);
            return s.isOpen();
        } catch (java.lang.reflect.InvocationTargetException e) {
            Throwable c = e.getCause();
            if (c instanceof RuntimeException) throw (RuntimeException) c;
            throw new IllegalStateException(c);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false; // not exported (or another Java): the usual open
        }
    }

    private static void loadInstruments(Synthesizer s, boolean phone) {
        Soundbank def = s.getDefaultSoundbank();
        Soundbank eas = phone ? phoneBank() : null;
        try {
            if (eas != null) {
                if (def != null) s.unloadAllInstruments(def);
                s.loadAllInstruments(eas);
            } else {
                if (phoneBank != null) s.unloadAllInstruments(phoneBank);
                if (def != null) s.loadAllInstruments(def);
            }
        } catch (RuntimeException e) {
            System.err.println("sound: instruments not changed (" + e + ")");
        }
    }

    /** The PHONE soundbank, read once from the jar; null if it isn't there or can't be read. */
    private static Soundbank phoneBank() {
        if (phoneBank == null && !phoneBankFailed) {
            try (java.io.InputStream in = PcAudio.class.getResourceAsStream(PHONE_BANK)) {
                if (in == null) throw new java.io.FileNotFoundException(PHONE_BANK);
                phoneBank = MidiSystem.getSoundbank(new java.io.BufferedInputStream(in));
            } catch (Exception e) {
                phoneBankFailed = true;
                System.err.println("sound: no PHONE instruments (" + e + "); Gervill's own");
            }
        }
        return phoneBank;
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
