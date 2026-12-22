package unleashed.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import unleashed.hdart.HdArt;
import unleashed.hdart.HdPacks;

/**
 * The VERSION setting (OPTIONS; called ART before 0.3.0, the prefs keep that name): CLASSIC (the
 * 176x220 v1.2.9 art, default) or MOBILE (the art of the player's own 240x320 jar, v1.2.5). Only
 * drawing changes; levels, physics and hitboxes stay v1.2.9's. The 240x320 jar is picked like the
 * main game file and kept, unchanged, in the app's private files (files/hdart/game_240x320.jar).
 * Without it MOBILE can't be chosen. Prefs file "art", written with commit() because the game screen
 * runs in its own process.
 *
 * <p>The HUD setting (OPTIONS, VERSION column): CLASSIC (the v1.2.9 bars) or MOBILE (the 240x320 jar's
 * own HUD, unleashed.hdart.MobileHud). It also needs the jar. Until the player picks one it follows
 * the version: MOBILE with MOBILE, CLASSIC with CLASSIC; after that either HUD goes with either
 * version. Key "hud" in the same prefs file (absent = follow the version).
 */
public final class ArtSettings {
    private static final String TAG = "ArtSettings";
    public static final String FILE = "art";
    public static final String KEY_ART = "art";
    public static final String KEY_HUD = "hud";
    /** BACKGROUND SCROLL (launcher VERSION tab): int 1 = PARALLAX (unleashed.port.GameOptions.backgroundParallax). */
    public static final String KEY_BG_SCROLL = "bg_scroll";
    public static final String CLASSIC = "classic";
    public static final String MOBILE = "mobile";
    static final int MAX_BYTES = 8 * 1024 * 1024;

    public final boolean mobile;
    /** HUD = MOBILE (only true when the jar is installed). */
    public final boolean mobileHud;
    /** BACKGROUND SCROLL: PARALLAX (the 240x320 art's backgrounds move up and down too). */
    public final boolean backgroundParallax;

    private ArtSettings(boolean mobile, boolean mobileHud, boolean backgroundParallax) {
        this.mobile = mobile;
        this.mobileHud = mobileHud;
        this.backgroundParallax = backgroundParallax;
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static File jar(Context c) {
        return new File(new File(c.getFilesDir(), "hdart"), "game_240x320.jar");
    }

    /** True if the player's 240x320 jar is installed. */
    public static boolean hasJar(Context c) {
        return jar(c).isFile();
    }

    public static ArtSettings load(Context c) {
        SharedPreferences p = prefs(c);
        boolean jar = hasJar(c);
        boolean art = MOBILE.equals(p.getString(KEY_ART, CLASSIC)) && jar;
        String hud = p.getString(KEY_HUD, null);
        boolean parallax;
        try {
            parallax = p.getInt(KEY_BG_SCROLL, 0) != 0;
        } catch (ClassCastException e) {
            parallax = false;
        }
        return new ArtSettings(art, jar && (hud == null ? art : MOBILE.equals(hud)), parallax);
    }

    /** Flips the HUD (only to MOBILE when the jar is there) and keeps the choice. Returns true for MOBILE. */
    public static boolean toggleHud(Context c) {
        boolean mobile = !load(c).mobileHud && hasJar(c);
        prefs(c).edit().putString(KEY_HUD, mobile ? MOBILE : CLASSIC).commit();
        return mobile;
    }

    /** Flips the art (only to MOBILE JAVA when the jar is there). Returns true for MOBILE JAVA. */
    public static boolean toggle(Context c) {
        boolean mobile = !load(c).mobile && hasJar(c);
        prefs(c).edit().putString(KEY_ART, mobile ? MOBILE : CLASSIC).commit();
        return mobile;
    }

    /** "CLASSIC" / "MOBILE" for the VERSION row. */
    public static String label(Context c) {
        return load(c).mobile ? "MOBILE" : "CLASSIC";
    }

    /** Hands the setting and the jar to the game (game screen, before drawing). */
    public void apply(Context c) {
        File j = jar(c);
        try {
            HdArt.install(j.isFile() ? new HdPacks(HdPacks.fileSource(j)) : null);
        } catch (IOException | RuntimeException e) {
            Log.w(TAG, "240x320 jar unreadable, using the Classic art", e);
            HdArt.install(null);
        }
        HdArt.setMobile(mobile);
        unleashed.hdart.MobileHud.setMobile(mobileHud);
        unleashed.port.GameOptions.backgroundParallax = backgroundParallax; // BACKGROUND SCROLL (game and editor)
        // MOBILE JAVA art or HUD: the screen is drawn at 5/4, so the 240x320 art keeps its own pixels (no blur)
        boolean hires = HdArt.hiresScreen();
        javax.microedition.lcdui.DisplayAccess.setRenderScale(hires ? 5 : 1, hires ? 4 : 1);
    }

    /**
     * Checks that {@code in} is a Sonic Unleashed 240x320 jar whose art can be read (its sprite packs
     * unpack and decode), and installs it. Returns null on success, or what is wrong. Never throws.
     */
    public static String install(Context c, InputStream in) {
        byte[] data;
        try {
            data = readAll(in);
        } catch (IOException e) {
            return "Couldn't read the file: " + e.getMessage();
        }
        if (data == null) return "That file is too big to be the game.";
        String why = check(data);
        if (why != null) return why;
        File j = jar(c);
        File tmp = new File(j.getParentFile(), j.getName() + ".new");
        if (!j.getParentFile().isDirectory() && !j.getParentFile().mkdirs()) return "Couldn't create " + j.getParentFile();
        try (OutputStream o = new FileOutputStream(tmp)) {
            o.write(data);
        } catch (IOException e) {
            tmp.delete();
            return "Couldn't save it: " + e.getMessage();
        }
        if (j.exists() && !j.delete()) return "Couldn't replace the old copy.";
        if (!tmp.renameTo(j)) return "Couldn't move it into place.";
        return null;
    }

    /** Removes the 240x320 jar (the art goes back to JAVA CLASSIC, the HUD back to following it). */
    public static void forget(Context c) {
        jar(c).delete();
        prefs(c).edit().putString(KEY_ART, CLASSIC).remove(KEY_HUD).commit();
    }

    /** Null if {@code data} is a 240x320 Sonic Unleashed jar with readable art, else the reason. */
    static String check(byte[] data) {
        if (data.length < 4 || data[0] != 'P' || data[1] != 'K') return "That isn't a Java game (.jar) file.";
        String manifest = null;
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                if ("META-INF/MANIFEST.MF".equals(e.getName())) {
                    manifest = new String(HdPacks.readAll(z), "UTF-8");
                }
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
            // the 240x320 build: Sonic with its 173 animations, a 240 px wide title, 11 level packs
            unleashed.hdart.SpriteView s = unleashed.hdart.HdArt.decode(sonic);
            unleashed.hdart.SpriteView title = unleashed.hdart.HdArt.decode(p.entry(HdPacks.UI, 1));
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

    static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        for (int n; (n = in.read(buf)) > 0; ) {
            out.write(buf, 0, n);
            if (out.size() > MAX_BYTES) return null;
        }
        return out.toByteArray();
    }
}
