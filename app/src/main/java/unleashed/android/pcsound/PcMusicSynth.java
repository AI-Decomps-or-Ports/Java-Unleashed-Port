package unleashed.android.pcsound;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import unleashed.gervill.EmergencySoundbank;
import unleashed.gervill.SF2Soundbank;
import unleashed.gervill.SoftSynthesizer;
import unleashed.gervill.midi.Receiver;
import unleashed.gervill.midi.Soundbank;
import unleashed.gervill.sampled.AudioFormat;

/**
 * MUSIC SOUND: PC on Android: the game's MIDI music through Gervill (the {@code :gervill} module, Java's
 * own software synthesizer, GPL-2.0 with the Classpath exception), with the instruments the PC version
 * plays: Gervill's generated "emergency" soundbank, what Java uses without a soundbank file.
 *
 * <p>One synthesizer that every sound plays through (as on the PC: one Gervill, a sequencer per sound),
 * rendered block by block: before each block the playing sounds send the MIDI events that fall in it
 * ({@link PcSoundPlayer#dispatch}), so the music's clock is the audio itself (it stops while the
 * output does). No Android classes here: {@link AndroidPcMusic} plays the blocks with AudioTrack.
 */
public final class PcMusicSynth {
    /** 44100 Hz, 16-bit stereo: Gervill's default format, as on the PC. */
    public static final int RATE = 44100, BLOCK_FRAMES = 256, BLOCK_BYTES = BLOCK_FRAMES * 4;
    /** The generated soundbank in the app's cache (made once; about 1.8 MB). */
    static final String CACHE_NAME = "gervill-emergency-soundbank.sf2";

    private final List<PcSoundPlayer> playing = new CopyOnWriteArrayList<>();
    private volatile long frames;
    private SoftSynthesizer synth;
    private InputStream stream;
    private volatile Receiver receiver;
    private volatile boolean closed;

    /** Opens the synthesizer with {@code bank} (from {@link #pcSoundbank}). Call once, on the audio thread. */
    public synchronized void open(Soundbank bank) throws Exception {
        if (synth != null) return;
        SoftSynthesizer.setDefaultSoundbank(bank);
        SoftSynthesizer s = new SoftSynthesizer();
        stream = s.openStream(new AudioFormat(RATE, 16, 2, true, false), null);
        receiver = s.getReceiver();
        synth = s;
    }

    public synchronized void close() {
        closed = true;
        playing.clear();
        receiver = null;
        if (synth != null) synth.close();
        synth = null;
    }

    /**
     * Gervill's generated soundbank, kept in {@code cacheDir} after the first time (generating it takes
     * a few seconds on a phone). A damaged copy is made again.
     */
    public static Soundbank pcSoundbank(File cacheDir) throws Exception {
        File f = new File(cacheDir, CACHE_NAME);
        if (f.isFile()) {
            try {
                return new SF2Soundbank(f);
            } catch (IOException | RuntimeException e) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
        SF2Soundbank bank = EmergencySoundbank.createSoundbank();
        try {
            if (cacheDir.isDirectory() || cacheDir.mkdirs()) {
                File tmp = new File(cacheDir, CACHE_NAME + ".tmp");
                bank.save(tmp);
                if (!tmp.renameTo(f)) {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // played from memory this time
        }
        return bank;
    }

    /** True once closed (or failed): its sounds have ended. */
    boolean closed() {
        return closed;
    }

    /** The music's clock: microseconds of audio rendered so far. */
    public long nowUs() {
        return frames * 1_000_000L / RATE;
    }

    void add(PcSoundPlayer p) {
        if (!playing.contains(p)) playing.add(p);
    }

    void remove(PcSoundPlayer p) {
        playing.remove(p);
    }

    /** The synthesizer's MIDI input, or null before {@link #open}. */
    Receiver receiver() {
        return receiver;
    }

    /**
     * Renders the next block (BLOCK_BYTES of 16-bit stereo) into {@code buf}: first the events of the
     * playing sounds that fall in it, then the audio. Returns false if the synthesizer isn't open.
     */
    public boolean render(byte[] buf) throws IOException {
        Receiver r = receiver;
        InputStream in = stream;
        if (r == null || in == null) return false;
        long end = (frames + BLOCK_FRAMES) * 1_000_000L / RATE;
        for (PcSoundPlayer p : playing) p.dispatch(end, r);
        int off = 0;
        while (off < BLOCK_BYTES) {
            int n = in.read(buf, off, BLOCK_BYTES - off);
            if (n < 0) return false;
            off += n;
        }
        frames += BLOCK_FRAMES;
        return true;
    }

    /** The music volume changed: every playing sound takes it. */
    public void volumeChanged() {
        for (PcSoundPlayer p : playing) p.sendVolume();
    }
}
