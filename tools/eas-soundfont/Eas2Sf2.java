import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns Sonivox EAS's built-in wavetable (AOSP platform/external/sonivox, arm-wt-22k/lib_src/wt_22khz.c,
 * Apache-2.0: the instruments Android's own MIDI synthesizer plays) into a SoundFont 2 file for Java's
 * Gervill synthesizer: the PC version's MUSIC SOUND: PHONE (docs/PC.md, "Music sound").
 *
 * <p>Usage: {@code java tools/eas-soundfont/Eas2Sf2.java <sonivox>/arm-wt-22k/lib_src <out.sf2>}: reads
 * wt_22khz.c and, for the filter's coefficient tables, eas_wtsynth.c (nothing of either is copied into
 * this tool; the output carries Sonivox's Apache-2.0 licence). Reads the 8-bit sample
 * set (the 16-bit one Android builds with is the same samples shifted up 8 bits), the regions, the
 * articulations, the melodic bank and the drum program, and writes one SF2 instrument per program.
 *
 * <p>EAS's synthesizer (eas_wtsynth.c) runs its envelopes, LFO and filter once per 128 output samples at
 * 22050 Hz; the conversion turns its per-update rates into the times Gervill's SoundFont player uses:
 * <ul>
 * <li>EG1 (volume): attack linear (32767 / attackTime updates); decay and release multiply the level by
 *     rate/32768 every update, a straight line in dB, which is Gervill's envelope shape. Gervill's decay
 *     time is the time to reach the sustain level, its release time the time for the whole 96 dB.</li>
 * <li>EG2 (pitch and filter): linear steps of rate/32767 per update.</li>
 * <li>LFO: a triangle, phase 0..32767 advancing lfoFreq per update; to pitch (cents) and to gain (dB).</li>
 * <li>Pitch: EAS plays a region at 2^((100 * key + tuning) / 1200) of the sample rate (22050 Hz, as
 *     the output), so tuning becomes a root key plus coarse and fine tuning.</li>
 * <li>Gain: the region's linear gain (32767 = 0 dB), plus {@link #LEVEL_DB}, becomes initialAttenuation
 *     in Gervill's units (it applies 0.376287 cB per unit; negative values make it louder). Velocity and channel volume curves are both squared in EAS and
 *     in Gervill's defaults (40 log10), so they are left alone.</li>
 * <li>Filter: EAS's 2-pole filter (WT_SetFilterCoeffs, WT_VoiceFilter) is evaluated from its own
 *     coefficient tables: the cutoff becomes the frequency where EAS's response is 3 dB down, its
 *     resonance the response's peak over DC; the EG2 sweep is mapped the same way to its top, where
 *     EAS clamps the cutoff. Filtered voices get {@link #FILTERED_DB} more level (measured).</li>
 * <li>EAS has no velocity-to-filter and plays dry (reverb bypassed, chorus off): each zone has
 *     modulators that replace Gervill's velocity-to-cutoff and CC91/CC93 sends with nothing.</li>
 * <li>Regions flagged as the noise generator get a noise sample made with EAS's own generator
 *     (x = 5x + 1, x >> 18, -12 dB).</li>
 * </ul>
 */
public final class Eas2Sf2 {
    static final double RATE = 22050, UPDATE = 128 / RATE; // seconds per EAS synth update
    static final int FLAG_LOOPED = 0x01, FLAG_NOISE = 0x02, FLAG_LAST = 0x8000;
    static final int NOISE_LEN = 65536, PAD = 46;

    public static void main(String[] a) throws IOException {
        String c = new String(Files.readAllBytes(Paths.get(a[0], "wt_22khz.c")), StandardCharsets.ISO_8859_1);
        String synth = new String(Files.readAllBytes(Paths.get(a[0], "eas_wtsynth.c")), StandardCharsets.ISO_8859_1);
        synth = synth.replaceAll("(?s)/\\*.*?\\*/", "");
        filter = new EasFilter(numbers(block(synth, "k2g1[]")), numbers(block(synth, "k2g2[]")),
                numbers(block(synth, "n1g2[]")), numbers(block(synth, "n1g3[]")));
        c = c.replaceAll("(?s)/\\*.*?\\*/", "");
        int[] art = numbers(block(c, "eas_articulations[]"));
        int[] reg = numbers(block(c, "eas_regions[]"));
        int[] prog = numbers(block(c, "eas_programs[]"));
        int[] bank = numbers(block(c, "eas_banks[]"));
        String eight = c.substring(c.indexOf("#ifdef _8_BIT_SAMPLES"), c.indexOf("#else //_16_BIT_SAMPLES"));
        int[] samples = numbers(block(eight, "eas_samples["));
        int[] lens = numbers(block(eight, "eas_sampleLengths[]"));
        int[] offs = numbers(block(eight, "eas_sampleOffsets[]"));
        if (art.length % 17 != 0 || reg.length % 9 != 0 || bank.length != 129 || lens.length != offs.length)
            throw new IllegalStateException("unexpected table sizes");
        new Eas2Sf2(art, reg, prog, bank, samples, lens, offs).write(a[1]);
    }

    static String block(String text, String name) {
        int i = text.indexOf(name);
        if (i < 0) throw new IllegalStateException("no " + name);
        i = text.indexOf('{', i);
        int depth = 0;
        for (int j = i; j < text.length(); j++) {
            char ch = text.charAt(j);
            if (ch == '{') depth++;
            else if (ch == '}' && --depth == 0) return text.substring(i, j + 1);
        }
        throw new IllegalStateException("unclosed " + name);
    }

    static int[] numbers(String b) {
        Matcher m = Pattern.compile("-?0x[0-9a-fA-F]+|-?\\d+").matcher(b);
        List<Integer> out = new ArrayList<>();
        while (m.find()) {
            String s = m.group();
            boolean neg = s.startsWith("-");
            if (neg) s = s.substring(1);
            long v = s.startsWith("0x") ? Long.parseLong(s.substring(2), 16) : Long.parseLong(s);
            out.add((int) (neg ? -v : v));
        }
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) r[i] = out.get(i);
        return r;
    }

    final int[] art, reg, prog, bank, samples, lens, offs;
    static EasFilter filter;
    /**
     * Level matching, measured against Sonivox itself (the AOSP synthesizer built for 22050 Hz, as Android
     * builds it) note by note: the whole bank this much louder in Gervill, and voices through EAS's filter
     * this much more (its fixed-point filter passes more than the 2-pole response suggests).
     */
    static final double LEVEL_DB = 2.3, FILTERED_DB = 3.7;

    /**
     * EAS's voice filter at 22050 Hz (eas_wtsynth.c, eas_wtengine.c), in the same fixed-point steps:
     * cutoff (cents relative to its A5 and sample-rate offsets, clamped to -4467..1919) and resonance
     * index give b1, b2, k; y = (-b1 y1 - (b2 / 2) y2 + (k / 2) x) / 16384.
     */
    static final class EasFilter {
        final int[] k2g1, k2g2, n1g2, n1g3;

        EasFilter(int[] k2g1, int[] k2g2, int[] n1g2, int[] n1g3) {
            this.k2g1 = k2g1;
            this.k2g2 = k2g2;
            this.n1g2 = n1g2;
            this.n1g3 = n1g3;
        }

        static int mul(int a, int c) {
            return (int) (((long) a * c) >> 15);
        }

        /** |H| in dB at {@code hz}. */
        double gainDb(int rel, int res, double hz) {
            rel = clamp(rel, -4467, 1919);
            res = clamp(res, 0, k2g1.length - 1);
            int c = (int) Math.round(32768 * Math.pow(2, rel / 1200.0));
            int b2 = 32767 + mul(c, k2g1[res] + mul(c, k2g2[res]));
            int t = -32768 + mul(c, mul(c, 1580));
            t += mul(t, b2);
            int b1 = t >> 1;
            int k = mul(c, mul(c, n1g2[res] + mul(c, n1g3[res])));
            double a1 = -(-b1) / 16384.0, a2 = -((-b2) >> 1) / 16384.0, g = (k >> 1) / 16384.0;
            double w = 2 * Math.PI * hz / RATE;
            double re = 1 + a1 * Math.cos(w) + a2 * Math.cos(2 * w), im = -(a1 * Math.sin(w) + a2 * Math.sin(2 * w));
            return 20 * Math.log10(g / Math.hypot(re, im));
        }

        /** {dc dB, the -3 dB frequency (Hz), the peak over DC (dB)}. */
        double[] measure(int rel, int res) {
            double dc = gainDb(rel, res, 1), peak = dc, f3 = RATE / 2;
            boolean found = false;
            for (double hz = 5; hz < RATE / 2; hz *= 1.005) {
                double gdb = gainDb(rel, res, hz);
                peak = Math.max(peak, gdb);
                if (!found && gdb < dc - 3) {
                    f3 = hz;
                    found = true;
                }
            }
            return new double[] {dc, f3, peak - dc};
        }
    }

    static int absCents(double hz) {
        return (int) Math.round(1200 * Math.log(hz / 8.176) / Math.log(2));
    }

    Eas2Sf2(int[] art, int[] reg, int[] prog, int[] bank, int[] samples, int[] lens, int[] offs) {
        this.art = art;
        this.reg = reg;
        this.prog = prog;
        this.bank = bank;
        this.samples = samples;
        this.lens = lens;
        this.offs = offs;
    }

    // ---- units ----

    static int timecents(double seconds) {
        if (seconds <= 0.001) return -12000;
        return clamp((int) Math.round(1200 * Math.log(seconds) / Math.log(2)), -12000, 8000);
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    /** dB fallen per update for a multiply-by-rate/32768 step (0: never falls). */
    static double dbPerUpdate(int rate) {
        if (rate <= 0) return 1e9;
        if (rate >= 32768) return 0;
        return -20 * Math.log10(rate / 32768.0);
    }

    /** Gervill's initialAttenuation units for a loss of {@code db}. */
    static int attenuation(double db) {
        return clamp((int) Math.round(db / 0.0376287), 0, 1440);
    }

    // ---- the zones ----

    static final class Gen {
        final List<int[]> list = new ArrayList<>();

        void add(int op, int amount) {
            list.add(new int[] {op, amount & 0xFFFF});
        }
    }

    /** The generators of EAS region {@code r} (its sample last, as SF2 wants). */
    Gen zone(int r, int sampleId) {
        int flags = reg[r * 9], lo = reg[r * 9 + 1], hi = reg[r * 9 + 2], tuning = reg[r * 9 + 3], gain = reg[r * 9 + 4];
        int loopStart = reg[r * 9 + 5], loopEnd = reg[r * 9 + 6], wave = reg[r * 9 + 7], ai = reg[r * 9 + 8] * 17;
        int eg1A = art[ai], eg1D = art[ai + 1], eg1S = art[ai + 2], eg1R = art[ai + 3];
        int eg2A = art[ai + 4], eg2D = art[ai + 5], eg2S = art[ai + 6], eg2R = art[ai + 7];
        int lfoToPitch = art[ai + 8], lfoDelay = art[ai + 9], lfoFreq = art[ai + 10], eg2ToPitch = art[ai + 11];
        int eg2ToFc = art[ai + 12], cutoff = art[ai + 13], lfoToGain = art[ai + 14], q = art[ai + 15], pan = art[ai + 16];
        Gen g = new Gen();
        g.add(43, lo | hi << 8); // keyRange
        // pitch: 100 * key + tuning = 100 * (key - root) + 100 * coarse + fine
        int root = clamp((int) Math.round(-tuning / 100.0), 0, 127);
        int rest = tuning + 100 * root, coarse = (int) Math.round(rest / 100.0), fine = rest - 100 * coarse;
        g.add(58, root); // overridingRootKey
        if (coarse != 0) g.add(51, coarse);
        if (fine != 0) g.add(52, fine);
        double gainDb = (gain <= 0 ? 96 : -20 * Math.log10(gain / 32767.0)) - LEVEL_DB;
        double[] fm = null;
        int baseRel = cutoff - 1756 - 6900; // FILTER_CUTOFF_FREQ_ADJUST at 22050 Hz, A5_PITCH_OFFSET_IN_CENTS
        if (cutoff != 0) {
            fm = filter.measure(baseRel, q);
            gainDb -= FILTERED_DB;
        }
        int att = (int) Math.round(gainDb / 0.0376287);
        if (att != 0) g.add(48, clamp(att, -1440, 1440)); // initialAttenuation (Gervill: 0.376287 cB a unit)
        if (pan != 0) g.add(17, clamp((int) Math.round(pan * 500.0 / 63), -500, 500));
        int keyGroup = flags >> 8 & 15;
        if (keyGroup != 0) g.add(57, keyGroup); // exclusiveClass
        // volume envelope (EG1)
        int attackUpdates = eg1A >= 32767 ? 1 : (int) Math.ceil(32767.0 / Math.max(1, eg1A));
        g.add(34, timecents(attackUpdates * UPDATE));
        double susDb = eg1S <= 0 ? 96 : Math.min(96, -20 * Math.log10(eg1S / 32767.0));
        if (susDb > 0) {
            double perUpdate = dbPerUpdate(eg1D);
            g.add(36, perUpdate <= 0 ? 8000 : timecents(susDb / perUpdate * UPDATE)); // decay: to the sustain level
        }
        g.add(37, clamp((int) Math.round(susDb * 1000 / 96), 0, 1000)); // sustain, Gervill: permille of 96 dB
        double relPerUpdate = dbPerUpdate(eg1R);
        g.add(38, relPerUpdate <= 0 ? 8000 : timecents(96 / relPerUpdate * UPDATE)); // release: the whole 96 dB
        // modulation envelope (EG2): linear steps; only where it does something
        if (eg2ToPitch != 0 || eg2ToFc != 0) {
            int a2 = eg2A >= 32767 ? 1 : (int) Math.ceil(32767.0 / Math.max(1, eg2A));
            g.add(26, timecents(a2 * UPDATE));
            if (eg2S < 32767) g.add(28, eg2D <= 0 ? 8000 : timecents((32767.0 - eg2S) / eg2D * UPDATE));
            g.add(29, clamp((int) Math.round(1000 * (1 - eg2S / 32767.0)), 0, 1000));
            g.add(30, eg2R <= 0 ? 8000 : timecents(32767.0 / eg2R * UPDATE));
            if (eg2ToPitch != 0) g.add(7, eg2ToPitch);
            if (eg2ToFc != 0 && fm != null) {
                // EAS clamps base + EG2 at its top cutoff: the sweep's top, as Gervill cents
                int top = absCents(filter.measure(baseRel + eg2ToFc, q)[1]) - absCents(fm[1]);
                if (top != 0) g.add(11, top);
            }
        }
        // the LFO: a triangle of lfoFreq/32768 cycles per update, after lfoDelay updates
        {
            double hz = lfoFreq / 32768.0 / UPDATE;
            int freq = clamp((int) Math.round(1200 * Math.log(hz / 8.176) / Math.log(2)), -16000, 4500);
            int delay = timecents(lfoDelay * UPDATE);
            // vibrato LFO: also the one the mod wheel (CC1) uses in Gervill, as EAS's LFO is for its CC1
            g.add(24, freq);
            g.add(23, delay);
            if (lfoToPitch != 0) g.add(6, lfoToPitch);
            if (lfoToGain != 0) {
                g.add(22, freq);
                g.add(21, delay);
                g.add(13, (int) Math.round(lfoToGain * 10 / 0.376287)); // dB at full swing, Gervill's gain units
            }
        }
        // filter (cutoff 0: none): where EAS's response is 3 dB down, its bump over DC as resonance
        if (fm != null) {
            int fc = absCents(fm[1]);
            g.add(8, clamp(fc, 1500, 13499));
            int qcb = (int) Math.round(fm[2] * 10);
            if (qcb > 0) g.add(9, clamp(qcb, 0, 960));
        }
        if ((flags & FLAG_LOOPED) != 0 && (flags & FLAG_NOISE) == 0) {
            g.add(54, 1); // loop continuously
            g.add(2, loopStart); // the sample header's loop is the whole wave
            g.add(3, loopEnd - lens[wave]);
        } else if ((flags & FLAG_NOISE) != 0) {
            g.add(54, 1);
        }
        g.add(53, sampleId);
        return g;
    }

    // ---- writing ----

    void write(String out) throws IOException {
        // samples: the waves, then the noise generator's
        ByteArrayOutputStream smpl = new ByteArrayOutputStream();
        int n = lens.length;
        int[] start = new int[n + 1], end = new int[n + 1];
        int pos = 0;
        for (int w = 0; w <= n; w++) {
            start[w] = pos;
            int len = w < n ? lens[w] : NOISE_LEN;
            long x = 4574295L; // the noise generator's seed (WT_StartVoice)
            for (int i = 0; i < len; i++) {
                int v;
                if (w < n) {
                    int k = offs[w] + i; // C zero-fills the array past its last initializer
                    v = (k < samples.length ? samples[k] : 0) << 8;
                } else {
                    x = (5 * x + 1) & 0xFFFFFFFFL;
                    v = ((int) x) >> 18;
                }
                smpl.write(v & 0xFF);
                smpl.write(v >> 8 & 0xFF);
            }
            pos += len;
            end[w] = pos;
            for (int i = 0; i < PAD; i++) {
                smpl.write(0);
                smpl.write(0);
            }
            pos += PAD;
        }
        // instruments: the 128 melodic programs, then the drum kit
        List<String> instNames = new ArrayList<>();
        List<List<Gen>> instZones = new ArrayList<>();
        for (int p = 0; p < 128; p++) {
            instNames.add("eas" + p);
            instZones.add(regions(bank[1 + p], n));
        }
        instNames.add("eas drums");
        instZones.add(regions(prog[1], n));

        ByteArrayOutputStream inst = new ByteArrayOutputStream(), ibag = new ByteArrayOutputStream(),
                imod = new ByteArrayOutputStream(), igen = new ByteArrayOutputStream();
        int genIx = 0, modIx = 0, bagIx = 0;
        for (int i = 0; i < instNames.size(); i++) {
            name(inst, instNames.get(i));
            u16(inst, bagIx);
            for (Gen z : instZones.get(i)) {
                u16(ibag, genIx);
                u16(ibag, modIx);
                bagIx++;
                // EAS has no velocity-to-cutoff and no reverb or chorus: replace Gervill's defaults with 0.
                // Gervill (SF2Soundbank, "imod") gives modulator i to the zone that owns generator i, so
                // every zone has as many modulator records as generators (its own index range in both
                // lists, which the bag points to as well), the three real ones first, then empty ones
                // (no source, no destination), which do nothing in any SoundFont player.
                mod(imod, 0x0002, 8, 0, 0, 0); // note-on velocity -> initialFilterFc
                mod(imod, 0x00DB, 16, 0, 0, 0); // CC91 -> reverbEffectsSend
                mod(imod, 0x00DD, 15, 0, 0, 0); // CC93 -> chorusEffectsSend
                for (int k = 3; k < z.list.size(); k++) mod(imod, 0, 0, 0, 0, 0);
                modIx += z.list.size();
                for (int[] gen : z.list) {
                    u16(igen, gen[0]);
                    u16(igen, gen[1]);
                    genIx++;
                }
            }
        }
        name(inst, "EOI");
        u16(inst, bagIx);
        u16(ibag, genIx);
        u16(ibag, modIx);
        mod(imod, 0, 0, 0, 0, 0);
        u16(igen, 0);
        u16(igen, 0);

        // presets: bank 0 programs 0..127; bank 128 (drums): every program plays the one kit
        ByteArrayOutputStream phdr = new ByteArrayOutputStream(), pbag = new ByteArrayOutputStream(),
                pmod = new ByteArrayOutputStream(), pgen = new ByteArrayOutputStream();
        int pb = 0, pg = 0;
        for (int b = 0; b < 2; b++) {
            for (int p = 0; p < 128; p++) {
                name(phdr, b == 0 ? "EAS " + p : "EAS drums " + p);
                u16(phdr, p);
                u16(phdr, b == 0 ? 0 : 128);
                u16(phdr, pb);
                u32(phdr, 0);
                u32(phdr, 0);
                u32(phdr, 0);
                u16(pbag, pg);
                u16(pbag, 0);
                pb++;
                u16(pgen, 41); // instrument
                u16(pgen, b == 0 ? p : 128);
                pg++;
            }
        }
        name(phdr, "EOP");
        u16(phdr, 0);
        u16(phdr, 0);
        u16(phdr, pb);
        u32(phdr, 0);
        u32(phdr, 0);
        u32(phdr, 0);
        u16(pbag, pg);
        u16(pbag, 0);
        mod(pmod, 0, 0, 0, 0, 0);
        u16(pgen, 0);
        u16(pgen, 0);

        ByteArrayOutputStream shdr = new ByteArrayOutputStream();
        for (int w = 0; w <= n; w++) {
            name(shdr, w < n ? "eas wave " + w : "eas noise");
            u32(shdr, start[w]);
            u32(shdr, end[w]);
            u32(shdr, start[w]); // loop: the whole wave; each zone moves it (startloop / endloop offsets)
            u32(shdr, end[w]);
            u32(shdr, (int) RATE);
            shdr.write(60);
            shdr.write(0);
            u16(shdr, 0);
            u16(shdr, 1); // mono
        }
        name(shdr, "EOS");
        for (int i = 0; i < 26; i++) shdr.write(0);

        ByteArrayOutputStream info = new ByteArrayOutputStream();
        chunk(info, "ifil", new byte[] {2, 0, 1, 0});
        chunk(info, "isng", zstr("EMU8000"));
        chunk(info, "INAM", zstr("Sonivox EAS wavetable (wt_22khz) for Gervill"));
        chunk(info, "ICOP", zstr("Copyright (c) 2004-2009 Sonic Network Inc. Apache License 2.0"));
        chunk(info, "ICMT", zstr("Made from AOSP platform/external/sonivox arm-wt-22k/lib_src/wt_22khz.c by tools/eas-soundfont/Eas2Sf2.java"));
        chunk(info, "ISFT", zstr("Eas2Sf2"));
        ByteArrayOutputStream sdta = new ByteArrayOutputStream();
        chunk(sdta, "smpl", smpl.toByteArray());
        ByteArrayOutputStream pdta = new ByteArrayOutputStream();
        chunk(pdta, "phdr", phdr.toByteArray());
        chunk(pdta, "pbag", pbag.toByteArray());
        chunk(pdta, "pmod", pmod.toByteArray());
        chunk(pdta, "pgen", pgen.toByteArray());
        chunk(pdta, "inst", inst.toByteArray());
        chunk(pdta, "ibag", ibag.toByteArray());
        chunk(pdta, "imod", imod.toByteArray());
        chunk(pdta, "igen", igen.toByteArray());
        chunk(pdta, "shdr", shdr.toByteArray());
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write("sfbk".getBytes(StandardCharsets.US_ASCII));
        list(body, "INFO", info.toByteArray());
        list(body, "sdta", sdta.toByteArray());
        list(body, "pdta", pdta.toByteArray());
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        chunk(file, "RIFF", body.toByteArray());
        try (FileOutputStream o = new FileOutputStream(out)) {
            file.writeTo(o);
        }
        System.out.println(out + ": " + file.size() + " bytes, " + n + " waves + noise, " + reg.length / 9 + " regions");
    }

    /** The zones of the program whose first region is {@code first} (up to the region flagged last). */
    List<Gen> regions(int first, int waves) {
        List<Gen> z = new ArrayList<>();
        for (int r = first; ; r++) {
            int flags = reg[r * 9];
            z.add(zone(r, (flags & FLAG_NOISE) != 0 ? waves : reg[r * 9 + 7]));
            if ((flags & FLAG_LAST) != 0) return z;
        }
    }

    static void mod(ByteArrayOutputStream o, int src, int dest, int amount, int amtSrc, int trans) {
        u16(o, src);
        u16(o, dest);
        u16(o, amount);
        u16(o, amtSrc);
        u16(o, trans);
    }

    static void name(ByteArrayOutputStream o, String s) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        for (int i = 0; i < 20; i++) o.write(i < b.length && i < 19 ? b[i] : 0);
    }

    static byte[] zstr(String s) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        byte[] r = new byte[(b.length + 2) & ~1]; // zero-terminated, even length
        System.arraycopy(b, 0, r, 0, b.length);
        return r;
    }

    static void chunk(ByteArrayOutputStream o, String id, byte[] data) {
        o.write(id.getBytes(StandardCharsets.US_ASCII), 0, 4);
        u32(o, data.length);
        o.write(data, 0, data.length);
        if ((data.length & 1) != 0) o.write(0);
    }

    static void list(ByteArrayOutputStream o, String type, byte[] data) {
        byte[] t = type.getBytes(StandardCharsets.US_ASCII);
        byte[] all = new byte[4 + data.length];
        System.arraycopy(t, 0, all, 0, 4);
        System.arraycopy(data, 0, all, 4, data.length);
        chunk(o, "LIST", all);
    }

    static void u16(ByteArrayOutputStream o, int v) {
        o.write(v & 0xFF);
        o.write(v >> 8 & 0xFF);
    }

    static void u32(ByteArrayOutputStream o, int v) {
        u16(o, v & 0xFFFF);
        u16(o, v >>> 16);
    }
}
