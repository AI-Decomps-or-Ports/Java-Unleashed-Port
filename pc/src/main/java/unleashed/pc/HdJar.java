package unleashed.pc;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import unleashed.hdart.HdArt;
import unleashed.hdart.HdPacks;
import unleashed.hdart.MobileHud;
import unleashed.hdart.SpriteView;

/**
 * ART: MOBILE JAVA on a PC: the player's own 240x320 jar (v1.2.5), checked like the Android app
 * checks it (unleashed.android.ArtSettings) and kept unchanged in the data folder. Only the drawing
 * changes; the game stays 1.2.9.
 */
final class HdJar {
    static final int MAX_BYTES = 8 * 1024 * 1024;

    private HdJar() {}

    /** Checks and installs the jar at {@code target}. Null on success, else the reason. Never throws. */
    static String install(InputStream in, File target) {
        byte[] data;
        try {
            data = readAll(in);
        } catch (IOException e) {
            return "Couldn't read the file: " + e.getMessage();
        }
        if (data == null) return "That file is too big to be the game.";
        String why = check(data);
        if (why != null) return why;
        File dir = target.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) return "Couldn't create " + dir;
        File tmp = new File(dir, target.getName() + ".new");
        try (OutputStream o = new FileOutputStream(tmp)) {
            o.write(data);
        } catch (IOException e) {
            tmp.delete();
            return "Couldn't save it: " + e.getMessage();
        }
        if (target.exists() && !target.delete()) return "Couldn't replace the old copy.";
        if (!tmp.renameTo(target)) return "Couldn't move it into place.";
        return null;
    }

    /** Null if {@code data} is a 240x320 Sonic Unleashed jar with readable art, else the reason. */
    static String check(byte[] data) {
        if (data.length < 4 || data[0] != 'P' || data[1] != 'K') return "That isn't a Java game (.jar) file.";
        String manifest = null;
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                if ("META-INF/MANIFEST.MF".equals(e.getName())) manifest = new String(HdPacks.readAll(z), StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            return "That jar can't be opened: " + e.getMessage();
        }
        if (manifest == null || !manifest.contains("SonicUnleashed")) return "That isn't Sonic Unleashed.";
        if (manifest.contains("MIDlet-Version: 1.2.9")) return "That's the main game file (1.2.9). Choose the 240x320 version here.";
        try {
            final byte[] all = data;
            HdPacks p = new HdPacks(name -> {
                try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(all))) {
                    for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                        if (name.equals(e.getName())) return HdPacks.readAll(z);
                    }
                }
                return null;
            });
            byte[] sonic = p.entry(HdPacks.SPRITES, 0);
            byte[] hud = p.entry(HdPacks.UI, 2);
            if (sonic.length < 8 || (sonic[0] & 0xFF) != 0xDF || hud.length < 8 || (hud[0] & 0xFF) != 0xDF) {
                return "This version's art isn't in the expected format.";
            }
            SpriteView s = HdArt.decode(sonic);
            SpriteView title = HdArt.decode(p.entry(HdPacks.UI, 1));
            boolean wide = false;
            for (int f = 0; title != null && f < title.frameCount(); f++) {
                int[] b = title.frameBounds(f, 0, 0, 0);
                wide |= b != null && b[2] - b[0] == 240;
            }
            if (s == null || s.animCount() < 170 || !wide || !p.has(String.valueOf(HdPacks.LEVEL_LAST))) {
                return "That's not the 240x320 version of the game.";
            }
        } catch (IOException | RuntimeException e) {
            return "This version's art can't be read: " + e.getMessage();
        }
        return null;
    }

    /** Hands the art setting and the jar to the game (game process, before it starts). */
    static void apply(File jar, boolean mobileArt, boolean mobileHud) {
        try {
            HdArt.install(jar.isFile() ? new HdPacks(HdPacks.fileSource(jar)) : null);
        } catch (IOException | RuntimeException e) {
            System.err.println("240x320 jar unreadable, using the Classic art: " + e);
            HdArt.install(null);
        }
        HdArt.setMobile(mobileArt);
        MobileHud.setMobile(mobileHud);
        // the game window draws the MOBILE HUD as its own layer (HUD layer, docs/ART.md), so the CLASSIC art
        // keeps the plain screen; MOBILE JAVA art: the screen is drawn at 5/4, so the 240x320 art keeps its own pixels (no blur)
        javax.microedition.lcdui.DisplayAccess.setHudLayerSupported(true);
        boolean hires = HdArt.hiresScreen();
        javax.microedition.lcdui.DisplayAccess.setRenderScale(hires ? 5 : 1, hires ? 4 : 1);
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        for (int n; (n = in.read(buf)) > 0; ) {
            out.write(buf, 0, n);
            if (out.size() > MAX_BYTES) return null;
        }
        return out.toByteArray();
    }
}
