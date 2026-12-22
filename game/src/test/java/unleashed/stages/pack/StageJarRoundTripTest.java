package unleashed.stages.pack;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Assume;
import org.junit.Test;

/**
 * The main proof of the level pack reader / writer (docs/STAGE-FORMAT.md): every level pack of the
 * player's 176x220 jar (packs 12-19) and of the 240x320 jar (packs 12-22: the port's Mazuri act 1 and
 * Chun-Nan act 3, 20 and 14, and the rest) read into the model and written back gives
 * <ul>
 * <li>the same entry payloads, written from the model alone (no stored bytes kept);</li>
 * <li>the jar's own files, byte for byte (segments, flags, the 240x320 build's LZMA streams);</li>
 * <li>through a player's stage file and back, the same payloads again.</li>
 * </ul>
 * Needs the jars: {@code -Dunleashed.gameJar} / {@code ../game-files/game.jar} and
 * {@code -Dunleashed.hdJar} / {@code ../game-files/game_240x320_v125.jar}; each part is skipped
 * without its jar. Nothing from the jars is kept: the summary (sizes and counts) is printed.
 */
public class StageJarRoundTripTest {
    static File classicJar() {
        String p = System.getProperty("unleashed.gameJar");
        return new File(p != null && !p.isEmpty() ? p : "../game-files/game.jar");
    }

    static File mobileJar() {
        String p = System.getProperty("unleashed.hdJar");
        if (p == null || p.isEmpty()) {
            p = System.getProperty("unleashed.mobileJar");
        }
        return new File(p != null && !p.isEmpty() ? p : "../game-files/game_240x320_v125.jar");
    }

    @Test
    public void everyClassicStageRoundTrips() throws IOException {
        File jar = classicJar();
        Assume.assumeTrue("176x220 jar not available (" + jar + ")", jar.isFile());
        List<String> report = new ArrayList<String>();
        for (int pack = 12; pack <= 19; pack++) {
            report.add(roundTrip(StageFormat.CLASSIC_176, PackFile.fileSource(jar), String.valueOf(pack)));
        }
        print("176x220", report);
    }

    @Test
    public void everyMobileStageRoundTrips() throws IOException {
        File jar = mobileJar();
        Assume.assumeTrue("240x320 jar not available (" + jar + ")", jar.isFile());
        List<String> report = new ArrayList<String>();
        for (int pack = 12; pack <= 22; pack++) {
            report.add(roundTrip(StageFormat.MOBILE_240, PackFile.fileSource(jar), String.valueOf(pack)));
        }
        print("240x320", report);
    }

    private static void print(String build, List<String> report) {
        System.out.println("stage round trips, " + build + " jar:");
        for (String line : report) {
            System.out.println("  " + line);
        }
    }

    private static String roundTrip(StageFormat format, PackFile.Source jar, String pack) throws IOException {
        PackFile original = PackFile.read(pack, jar);
        byte[][] payloads = original.payloads();
        Stage s = StageCodec.read(format, pack, jar);

        // 1. payloads from the model alone
        Stage fresh = StageCodec.fromPayloads(format, payloads);
        byte[][] written = StageCodec.toPayloads(fresh);
        assertEquals(pack, payloads.length, written.length);
        for (int i = 0; i < payloads.length; i++) {
            assertArrayEquals(format.label + " pack " + pack + " entry " + i, payloads[i], written[i]);
        }

        // 2. the jar's files, byte for byte
        Map<String, byte[]> files = StageCodec.toJarFiles(s, pack);
        int segments = original.segmentFirst().length;
        assertEquals(pack + ": files", segments, files.size());
        long bytes = 0;
        for (Map.Entry<String, byte[]> f : files.entrySet()) {
            assertArrayEquals(format.label + " file " + f.getKey(), jar.read(f.getKey()), f.getValue());
            bytes += f.getValue().length;
        }

        // 3. a player's stage file and back
        byte[] file = StageCodec.toStageFile(fresh);
        byte[][] back = StageCodec.toPayloads(StageCodec.fromStageFile(file));
        for (int i = 0; i < payloads.length; i++) {
            assertArrayEquals(format.label + " pack " + pack + " entry " + i + " via a stage file", payloads[i], back[i]);
        }

        // 4. a copy saves the same; an edit changes only its own entry
        Stage edited = s.copy();
        edited.records.get(0).x += 1;
        Map<String, byte[]> editedFiles = StageCodec.toJarFiles(edited, pack);
        byte[][] editedPayloads = PackFile.read(pack, PackFile.mapSource(editedFiles)).payloads();
        for (int i = 0; i < payloads.length; i++) {
            if (i == format.recordsEntry()) {
                assertTrue(pack + ": the edit is there", !java.util.Arrays.equals(payloads[i], editedPayloads[i]));
            } else {
                assertArrayEquals(pack + " entry " + i + " after an edit elsewhere", payloads[i], editedPayloads[i]);
            }
        }
        if (format == StageFormat.MOBILE_240) {
            // the port's own 240x320 reader takes the edited pack (its changed entry is stored uncompressed)
            final Map<String, byte[]> ef = editedFiles;
            unleashed.hdart.HdPacks hd = new unleashed.hdart.HdPacks(new unleashed.hdart.HdPacks.Source() {
                @Override
                public byte[] read(String name) {
                    return ef.get(name);
                }
            });
            for (int i = 0; i < payloads.length; i++) {
                assertArrayEquals(pack + " entry " + i + " through HdPacks", editedPayloads[i], hd.entry(pack, i));
            }
        }

        int[] kinds = new int[1];
        Map<Integer, Integer> seen = new HashMap<Integer, Integer>();
        for (StageRecord r : s.records) {
            if (seen.put(Integer.valueOf(r.kind), Integer.valueOf(1)) == null) {
                kinds[0]++;
            }
        }
        return String.format(java.util.Locale.ROOT, "pack %s: %d x %d tiles, background %d x %d, %d records (%d kinds), %d paths, %d camera regions,"
                + " %d triggers, %d tasks, %d file(s), %d bytes: identical", pack, s.ground.cols(), s.ground.rows(), s.background.cols(),
                s.background.rows(), s.records.size(), kinds[0], s.paths().size(), s.cameraRegions().size(), s.triggers().size(),
                s.tasks.tasks.size(), segments, bytes);
    }
}
