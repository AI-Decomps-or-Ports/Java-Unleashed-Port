package unleashed.android.pcsound;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.gervill.midi.MidiMessage;
import unleashed.gervill.midi.Receiver;
import unleashed.gervill.midi.ShortMessage;

/**
 * MUSIC SOUND: PC on Android (plain JVM: Gervill and the player, no AudioTrack): the MIDP rules the
 * game relies on, the tempo map, loops, the volume, and that Gervill renders sound at all.
 */
public class PcSoundPlayerTest {
    static File cache;
    static PcMusicSynth synth;

    @BeforeClass
    public static void open() throws Exception {
        cache = Files.createTempDirectory("pcsound").toFile();
        synth = new PcMusicSynth();
        synth.open(PcMusicSynth.pcSoundbank(cache));
    }

    @AfterClass
    public static void close() {
        synth.close();
        for (File f : cache.listFiles()) f.delete();
        cache.delete();
    }

    /** A one-track MIDI file: 480 ticks a beat, the tempo, then a note of {@code beats} beats on channel 0. */
    static byte[] midi(int tempoUs, int beats) {
        ByteArrayOutputStream t = new ByteArrayOutputStream();
        t.write(0); t.write(0xFF); t.write(0x51); t.write(3); // tempo
        t.write(tempoUs >> 16); t.write(tempoUs >> 8 & 0xFF); t.write(tempoUs & 0xFF);
        t.write(0); t.write(0xB0); t.write(7); t.write(80); // the file's own channel volume
        t.write(0); t.write(0x90); t.write(60); t.write(100);
        int ticks = 480 * beats; // variable-length delta
        t.write(0x80 | ticks >> 7); t.write(ticks & 0x7F); t.write(0x80); t.write(60); t.write(0);
        t.write(0); t.write(0xFF); t.write(0x2F); t.write(0);
        byte[] track = t.toByteArray();
        ByteArrayOutputStream f = new ByteArrayOutputStream();
        f.writeBytes(new byte[] {'M', 'T', 'h', 'd', 0, 0, 0, 6, 0, 0, 0, 1, 1, (byte) 0xE0});
        f.writeBytes(new byte[] {'M', 'T', 'r', 'k', 0, 0, 0, (byte) track.length});
        f.writeBytes(track);
        return f.toByteArray();
    }

    /** Renders until the synthesizer's clock reaches {@code us}; returns the loudest sample seen. */
    static int renderTo(long us) throws Exception {
        byte[] buf = new byte[PcMusicSynth.BLOCK_BYTES];
        int peak = 0;
        while (synth.nowUs() < us) {
            assertTrue(synth.render(buf));
            for (int i = 0; i < buf.length; i += 2) peak = Math.max(peak, Math.abs((short) (buf[i] & 0xFF | buf[i + 1] << 8)));
        }
        return peak;
    }

    @Test
    public void theTempoMapTimesTheSound() {
        PcSoundPlayer p = new PcSoundPlayer(synth, midi(250_000, 4), () -> 100); // 4 beats at 240 bpm
        assertEquals(1_000_000, p.lengthUs());
    }

    @Test
    public void playsUntilTheEndThenStartPlaysItAgain() throws Exception {
        PcSoundPlayer p = new PcSoundPlayer(synth, midi(250_000, 2), () -> 100); // 0.5 s
        p.setLoopCount(1);
        assertFalse(p.isPlaying());
        long t0 = synth.nowUs();
        p.start();
        assertTrue(p.isPlaying());
        assertTrue("Gervill makes sound", renderTo(t0 + 300_000) > 500);
        assertTrue(p.isPlaying());
        renderTo(t0 + 520_000);
        assertFalse("ended by itself", p.isPlaying());
        p.start();
        assertTrue("start after the end plays it again", p.isPlaying());
        renderTo(synth.nowUs() + 520_000);
        assertFalse(p.isPlaying());
        p.close();
    }

    @Test
    public void stopThenStartGoesOnAndALoopKeepsPlaying() throws Exception {
        PcSoundPlayer p = new PcSoundPlayer(synth, midi(250_000, 2), () -> 100);
        p.setLoopCount(-1);
        p.start();
        renderTo(synth.nowUs() + 300_000);
        p.stop();
        assertFalse(p.isPlaying());
        renderTo(synth.nowUs() + 400_000); // the clock goes on; the sound doesn't
        p.start();
        renderTo(synth.nowUs() + 150_000);
        assertTrue("0.45 s of 0.5 s played", p.isPlaying());
        renderTo(synth.nowUs() + 2_000_000);
        assertTrue("loops forever", p.isPlaying());
        p.close();
        assertFalse(p.isPlaying());
    }

    @Test
    public void theVolumeScalesTheChannelVolume() throws Exception {
        PcSoundPlayer p = new PcSoundPlayer(synth, midi(250_000, 1), () -> 50); // MUSIC VOLUME 50%
        p.setVolume(50);
        final int[] cc7 = {-1, -1};
        Receiver spy = new Receiver() {
            int n;
            @Override public void send(MidiMessage m, long t) {
                ShortMessage s = (ShortMessage) m;
                if (s.getCommand() == ShortMessage.CONTROL_CHANGE && s.getData1() == 7 && s.getChannel() == 0) cc7[n++ % 2] = s.getData2();
            }
            @Override public void close() {}
        };
        p.start();
        p.dispatch(synth.nowUs() + 1000, spy);
        assertEquals("the file's 80 times 0.5 times 0.5", 20, cc7[0]);
        p.close();
    }
}
