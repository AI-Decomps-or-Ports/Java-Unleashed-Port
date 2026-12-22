package unleashed.port;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ChipSfxTest {
    @Test
    public void everyEffectIsAudibleAndAsLongAsDeclared() {
        for (int e = 0; e < Extras.SFX_COUNT; e++) {
            short[] pcm = ChipSfx.render(e);
            String name = Extras.SFX_NAMES[e];
            assertEquals(name + " length", ChipSfx.lengthSamples(e), pcm.length);
            int ms = ChipSfx.durationMs(e);
            assertTrue(name + " is short (" + ms + " ms)", ms >= 60 && ms <= 800);
            assertTrue(name + " length matches its time", Math.abs(pcm.length - ms * ChipSfx.SAMPLE_RATE / 1000) <= 4);
            int peak = 0;
            long energy = 0;
            for (short s : pcm) {
                peak = Math.max(peak, Math.abs(s));
                energy += (long) s * s;
            }
            assertTrue(name + " is not silent (peak " + peak + ")", peak > 4000);
            double rms = Math.sqrt(energy / (double) pcm.length);
            assertTrue(name + " has body (rms " + rms + ")", rms > 1000);
            // fades in and out: no click at either end
            assertTrue(name + " starts quietly", Math.abs(pcm[0]) < 200);
            assertTrue(name + " ends quietly", Math.abs(pcm[pcm.length - 1]) < 2000);
        }
    }

    @Test
    public void renderingIsRepeatable() {
        for (int e = 0; e < Extras.SFX_COUNT; e++) {
            short[] a = ChipSfx.render(e), b = ChipSfx.render(e);
            assertTrue(java.util.Arrays.equals(a, b));
        }
    }

    @Test
    public void wavHeaderDescribesThePcm() {
        short[] pcm = ChipSfx.render(Extras.SFX_RING);
        byte[] wav = ChipSfx.toWav(pcm);
        assertEquals(44 + pcm.length * 2, wav.length);
        assertEquals("RIFF", new String(wav, 0, 4, java.nio.charset.StandardCharsets.US_ASCII));
        assertEquals("WAVE", new String(wav, 8, 4, java.nio.charset.StandardCharsets.US_ASCII));
        int rate = (wav[24] & 255) | (wav[25] & 255) << 8 | (wav[26] & 255) << 16 | (wav[27] & 255) << 24;
        assertEquals(ChipSfx.SAMPLE_RATE, rate);
        int first = (short) ((wav[44] & 255) | wav[45] << 8);
        assertEquals(pcm[0], first);
    }

    @Test
    public void extrasConfigureParsesNames() {
        boolean[] before = {Extras.skipNightStages, Extras.unlockAllStages, Extras.boostAura};
        try {
            Extras.skipNightStages = false;
            Extras.unlockAllStages = false;
            Extras.boostAura = false;
            Extras.configure(" skipNight , aura,unknown");
            assertTrue(Extras.skipNightStages);
            assertTrue(Extras.boostAura);
            assertTrue(!Extras.unlockAllStages);
        } finally {
            Extras.skipNightStages = before[0];
            Extras.unlockAllStages = before[1];
            Extras.boostAura = before[2];
        }
    }

    @Test
    public void sfxIsSilentWhenSwitchedOff() {
        final int[] played = {0};
        Extras.Sounds old = Extras.sounds;
        boolean was = Extras.soundEffects;
        try {
            Extras.sounds = effect -> played[0]++;
            Extras.soundEffects = false;
            Extras.sfx(Extras.SFX_JUMP);
            assertEquals(0, played[0]);
            Extras.soundEffects = true;
            Extras.sfx(Extras.SFX_JUMP);
            Extras.sfx(-1);
            Extras.sfx(Extras.SFX_COUNT);
            assertEquals(1, played[0]);
        } finally {
            Extras.sounds = old;
            Extras.soundEffects = was;
        }
    }

    /** The launcher's menu sounds: there, short (they play often), and starting and ending in silence. */
    @Test
    public void menuSoundsAreShortAndClean() {
        assertEquals(5, ChipSfx.MENU_COUNT);
        for (int i = 0; i < ChipSfx.MENU_COUNT; i++) {
            short[] pcm = ChipSfx.renderMenu(i);
            assertTrue("sound " + i, pcm.length > 200 && pcm.length <= ChipSfx.SAMPLE_RATE * 45 / 100);
            int peak = 0;
            for (short v : pcm) peak = Math.max(peak, Math.abs(v));
            assertTrue("sound " + i + " peak " + peak, peak > 1500 && peak < 20000);
            assertTrue("no click at the start or the end", Math.abs(pcm[0]) < 400 && Math.abs(pcm[pcm.length - 1]) < 400);
        }
    }
}
