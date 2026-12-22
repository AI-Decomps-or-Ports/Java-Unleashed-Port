package unleashed.pc;

import java.io.ByteArrayInputStream;
import java.util.function.IntSupplier;
import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Receiver;
import javax.sound.midi.Sequence;
import javax.sound.midi.Sequencer;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Synthesizer;
import unleashed.port.SoundPlayer;

/**
 * One of the game's sounds (MIDI) on a PC: its own sequencer, playing through the shared
 * synthesizer ({@link PcAudio}). The volume (the game's VolumeControl times the MUSIC VOLUME extra)
 * scales the files' channel volumes on the way to the synthesizer. MIDP's rules, as the shim needs
 * them: {@link #isPlaying} is true from {@link #start} until the sound ends or is stopped; start
 * after stop goes on where it stopped, start after the end plays it again from the beginning.
 *
 * <p>Without a sound device it plays silently but reports "playing" for as long as the sound lasts.
 */
final class MidiPlayer implements SoundPlayer {
    /** The players that are playing (for a mute or volume change). */
    private static final java.util.Set<MidiPlayer> LIVE = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    private final byte[] data;
    private final IntSupplier extraVolume;
    private Sequence sequence;
    private Sequencer sequencer;
    private boolean triedOpen;
    private boolean closed;
    private int loops = 1;
    private volatile int volume = 100;
    /** True from start() until stop(), close() or the end. */
    private volatile boolean playing;
    // silent playback: when it started and how much was played before
    private long silentStart = -1, silentPlayedUs;

    /** {@code extraVolume}: 0..100 on top of the game's own volume (the MUSIC VOLUME extra). */
    MidiPlayer(byte[] data, IntSupplier extraVolume) {
        this.data = data == null ? new byte[0] : data.clone();
        this.extraVolume = extraVolume;
    }

    private Sequence sequence() {
        if (sequence == null) {
            try {
                sequence = MidiSystem.getSequence(new ByteArrayInputStream(data));
            } catch (Exception e) {
                System.err.println("sound: unreadable MIDI (" + e + ")");
            }
        }
        return sequence;
    }

    private long lengthUs() {
        Sequence s = sequence();
        return s == null ? 0 : s.getMicrosecondLength();
    }

    /** Opens this sound's sequencer on the synthesizer (once); null without sound. */
    private Sequencer sequencer() {
        if (sequencer == null && !triedOpen) {
            triedOpen = true;
            Synthesizer synth = PcAudio.synth();
            Sequence s = sequence();
            if (synth == null || s == null) return null;
            try {
                Sequencer q = MidiSystem.getSequencer(false);
                q.open();
                q.getTransmitter().setReceiver(new VolumeReceiver(synth.getReceiver()));
                q.setSequence(s);
                sequencer = q;
            } catch (Exception e) {
                System.err.println("sound: no sequencer (" + e + "); playing silently");
            }
        }
        return sequencer;
    }

    @Override
    public synchronized void prefetch() {
        if (!closed) sequencer();
    }

    @Override
    public synchronized void start() {
        if (closed) return;
        Sequencer q = sequencer();
        if (q == null) {
            if (silentStart < 0) {
                if (!silentPlaying(System.nanoTime())) silentPlayedUs = 0;
                silentStart = System.nanoTime();
            }
            playing = true;
            return;
        }
        if (!q.isRunning()) {
            if (q.getTickPosition() >= q.getTickLength()) q.setTickPosition(0);
            q.setLoopStartPoint(0);
            q.setLoopEndPoint(-1);
            q.setLoopCount(loops < 0 ? Sequencer.LOOP_CONTINUOUSLY : Math.max(0, loops - 1));
            sendVolume();
            q.start();
        }
        playing = true;
        LIVE.add(this);
    }

    @Override
    public synchronized void stop() {
        playing = false;
        LIVE.remove(this);
        if (sequencer != null) {
            if (sequencer.isRunning()) sequencer.stop();
            notesOff();
        } else if (silentStart >= 0) {
            silentPlayedUs += (System.nanoTime() - silentStart) / 1000;
            silentStart = -1;
        }
    }

    @Override
    public synchronized void close() {
        stop();
        closed = true;
        if (sequencer != null) {
            sequencer.close();
            sequencer = null;
        }
    }

    @Override
    public synchronized void setLoopCount(int count) {
        loops = count;
    }

    @Override
    public void setVolume(int level) {
        volume = Math.max(0, Math.min(100, level));
        synchronized (this) {
            if (sequencer != null && playing) sendVolume();
        }
    }

    @Override
    public synchronized boolean isPlaying() {
        if (!playing) return false;
        if (sequencer != null) {
            if (!sequencer.isRunning()) playing = false; // it ended by itself
            return playing;
        }
        if (silentStart >= 0 && !silentPlaying(System.nanoTime())) playing = false;
        return playing;
    }

    private boolean silentPlaying(long now) {
        if (loops == -1) return true;
        long played = silentPlayedUs + (silentStart >= 0 ? (now - silentStart) / 1000 : 0);
        return played < lengthUs() * Math.max(1, loops);
    }

    /** 0..1: the game's volume times the music volume setting; 0 while muted. */
    private float gain() {
        if (PcAudio.muted()) return 0;
        return volume / 100f * Math.max(0, Math.min(100, extraVolume.getAsInt())) / 100f;
    }

    /** Mute or the music volume changed: the playing sounds take the new volume. */
    static void volumeChanged() {
        for (MidiPlayer p : LIVE) {
            synchronized (p) {
                if (p.sequencer != null && p.playing) p.sendVolume();
            }
        }
    }

    private void sendVolume() {
        Synthesizer s = PcAudio.synth();
        if (s == null) return;
        for (javax.sound.midi.MidiChannel c : s.getChannels()) {
            if (c != null) c.controlChange(7, Math.round(100 * gain()));
        }
    }

    private void notesOff() {
        Synthesizer s = PcAudio.synth();
        if (s == null) return;
        for (javax.sound.midi.MidiChannel c : s.getChannels()) {
            if (c != null) c.allNotesOff();
        }
    }

    /** Scales the files' channel volume (controller 7) by {@link #gain}. */
    private final class VolumeReceiver implements Receiver {
        private final Receiver out;

        VolumeReceiver(Receiver out) {
            this.out = out;
        }

        @Override
        public void send(MidiMessage m, long time) {
            if (m instanceof ShortMessage) {
                ShortMessage s = (ShortMessage) m;
                if (s.getCommand() == ShortMessage.CONTROL_CHANGE && s.getData1() == 7) {
                    try {
                        ShortMessage scaled = new ShortMessage(ShortMessage.CONTROL_CHANGE, s.getChannel(), 7,
                                Math.round(s.getData2() * gain()));
                        out.send(scaled, time);
                        return;
                    } catch (javax.sound.midi.InvalidMidiDataException ignored) {
                        // send it as it is
                    }
                }
            }
            out.send(m, time);
        }

        @Override
        public void close() {
            out.close();
        }
    }
}
