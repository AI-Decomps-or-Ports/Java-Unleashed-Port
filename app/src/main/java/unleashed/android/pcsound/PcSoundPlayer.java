package unleashed.android.pcsound;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntSupplier;
import unleashed.gervill.StandardMidiFileReader;
import unleashed.gervill.midi.MetaMessage;
import unleashed.gervill.midi.MidiEvent;
import unleashed.gervill.midi.MidiMessage;
import unleashed.gervill.midi.Receiver;
import unleashed.gervill.midi.Sequence;
import unleashed.gervill.midi.ShortMessage;
import unleashed.gervill.midi.Track;
import unleashed.port.SoundPlayer;

/**
 * One of the game's MIDI sounds through {@link PcMusicSynth} (MUSIC SOUND: PC), with the PC version's
 * rules (its {@code MidiPlayer}): {@link #isPlaying} is true from {@link #start} until the sound ends
 * or is stopped; start after stop goes on where it stopped, start after the end plays it again; the
 * volume (the game's volume times the MUSIC VOLUME extra) scales the file's channel volumes, and a
 * stop silences the synthesizer's notes. The events are timed from the file's tempo map; the
 * synthesizer's render thread sends them ({@link #dispatch}).
 */
public final class PcSoundPlayer implements SoundPlayer {
    private final PcMusicSynth synth;
    private final IntSupplier extraVolume;
    private final long[] timeUs;
    private final MidiMessage[] message;
    private final long lengthUs;

    // guarded by this
    private boolean playing, closed, ended = true;
    private int loops = 1, passesLeft;
    private int next;
    /** The synthesizer time of this pass's start (while playing), and where a stop left it. */
    private long originUs, positionUs;
    private volatile int volume = 100;

    /** {@code data}: a MIDI file; {@code extraVolume}: 0..100 on top of the game's volume (MUSIC VOLUME). */
    public PcSoundPlayer(PcMusicSynth synth, byte[] data, IntSupplier extraVolume) {
        this.synth = synth;
        this.extraVolume = extraVolume;
        List<long[]> times = new ArrayList<>();
        List<MidiMessage> msgs = new ArrayList<>();
        long length = 0;
        try {
            Sequence s = new StandardMidiFileReader().getSequence(new ByteArrayInputStream(data == null ? new byte[0] : data));
            length = timeline(s, times, msgs);
        } catch (Exception e) {
            // unreadable: plays nothing, for no time
        }
        timeUs = new long[times.size()];
        message = new MidiMessage[msgs.size()];
        for (int i = 0; i < timeUs.length; i++) {
            timeUs[i] = times.get(i)[0];
            message[i] = msgs.get(i);
        }
        lengthUs = length;
    }

    /**
     * Every track's events in time order (ties keep the file's track order), timed in microseconds with
     * the tempo changes (any track's, as Java's sequencer does); returns the length: the end of the
     * last track. Meta events (tempo, end of track) aren't sent.
     */
    static long timeline(Sequence s, List<long[]> times, List<MidiMessage> msgs) {
        List<MidiEvent> all = new ArrayList<>();
        long lastTick = 0;
        for (Track t : s.getTracks()) {
            for (int i = 0; i < t.size(); i++) all.add(t.get(i));
            lastTick = Math.max(lastTick, t.ticks());
        }
        Collections.sort(all, (a, b) -> Long.compare(a.getTick(), b.getTick())); // stable
        double res = s.getResolution();
        boolean ppq = s.getDivisionType() == Sequence.PPQ;
        double fps = s.getDivisionType();
        long tempo = 500000, tick = 0;
        double us = 0;
        for (MidiEvent e : all) {
            us += ppq ? (e.getTick() - tick) * tempo / res : (e.getTick() - tick) * 1e6 / (fps * res);
            tick = e.getTick();
            MidiMessage m = e.getMessage();
            if (m instanceof MetaMessage) {
                MetaMessage mm = (MetaMessage) m;
                byte[] d = mm.getData();
                if (mm.getType() == 0x51 && d.length >= 3) tempo = (d[0] & 0xff) << 16 | (d[1] & 0xff) << 8 | (d[2] & 0xff);
                continue;
            }
            times.add(new long[] {Math.round(us)});
            msgs.add(m);
        }
        us += ppq ? (lastTick - tick) * tempo / res : (lastTick - tick) * 1e6 / (fps * res);
        return Math.round(us);
    }

    /** The sound's length in microseconds (one pass). */
    public long lengthUs() {
        return lengthUs;
    }

    @Override
    public void prefetch() {
        // parsed when made
    }

    @Override
    public synchronized void start() {
        if (closed || playing) return;
        if (ended) {
            positionUs = 0;
            next = 0;
            passesLeft = loops;
            ended = false;
        }
        originUs = synth.nowUs() - positionUs;
        playing = true;
        sendVolume();
        synth.add(this);
    }

    @Override
    public void stop() {
        synchronized (this) {
            if (!playing) return;
            playing = false;
            positionUs = Math.max(0, synth.nowUs() - originUs);
            synth.remove(this);
        }
        notesOff();
    }

    @Override
    public void close() {
        stop();
        synchronized (this) {
            closed = true;
        }
    }

    @Override
    public synchronized void setLoopCount(int count) {
        loops = count == 0 ? 1 : count;
        if (!playing) passesLeft = loops;
    }

    @Override
    public void setVolume(int level) {
        volume = Math.max(0, Math.min(100, level));
        synchronized (this) {
            if (playing) sendVolume();
        }
    }

    @Override
    public synchronized boolean isPlaying() {
        if (playing && synth.closed()) playing = false; // the synthesizer stopped (closing, or failed)
        return playing;
    }

    /** 0..1: the game's volume times the music volume setting. */
    private float gain() {
        return volume / 100f * Math.max(0, Math.min(100, extraVolume.getAsInt())) / 100f;
    }

    /** Every channel's volume to this sound's gain (the PC's MidiPlayer does the same). */
    void sendVolume() {
        Receiver r = synth.receiver();
        if (r == null) return;
        int v = Math.round(100 * gain());
        try {
            for (int ch = 0; ch < 16; ch++) r.send(new ShortMessage(ShortMessage.CONTROL_CHANGE, ch, 7, v), -1);
        } catch (Exception ignored) {
            // a valid message
        }
    }

    private void notesOff() {
        Receiver r = synth.receiver();
        if (r == null) return;
        try {
            for (int ch = 0; ch < 16; ch++) r.send(new ShortMessage(ShortMessage.CONTROL_CHANGE, ch, 123, 0), -1);
        } catch (Exception ignored) {
            // a valid message
        }
    }

    /** Render thread: sends the events before {@code endUs} (synthesizer time); handles loops and the end. */
    synchronized void dispatch(long endUs, Receiver r) {
        while (playing) {
            if (next < timeUs.length && originUs + timeUs[next] < endUs) {
                send(r, message[next++]);
            } else if (next >= timeUs.length && originUs + lengthUs <= endUs) {
                if (loops < 0 || --passesLeft > 0) {
                    originUs += Math.max(1, lengthUs);
                    next = 0;
                } else {
                    playing = false;
                    ended = true;
                    synth.remove(this);
                }
            } else {
                return;
            }
        }
    }

    private void send(Receiver r, MidiMessage m) {
        if (m instanceof ShortMessage) {
            ShortMessage s = (ShortMessage) m;
            if (s.getCommand() == ShortMessage.CONTROL_CHANGE && s.getData1() == 7) {
                try {
                    r.send(new ShortMessage(ShortMessage.CONTROL_CHANGE, s.getChannel(), 7, Math.round(s.getData2() * gain())), -1);
                    return;
                } catch (Exception ignored) {
                    // send it as it is
                }
            }
        }
        r.send(m, -1);
    }
}
