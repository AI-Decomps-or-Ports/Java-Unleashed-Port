package unleashed.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import unleashed.hdart.HdArt;

/**
 * Review tests (MAIN-PORT ART team): the 240x320 jar picker refuses a wrong, missing or corrupt jar
 * with a message and never crashes; without the jar the art stays JAVA CLASSIC on a 1/1 screen.
 * Invented jars only (no game data).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ArtSettingsTest {
    private static Context ctx() {
        return RuntimeEnvironment.getApplication();
    }

    @After
    public void reset() {
        ArtSettings.forget(ctx());
        HdArt.install(null);
        HdArt.setMobile(false);
        unleashed.hdart.MobileHud.setMobile(false);
        javax.microedition.lcdui.DisplayAccess.setRenderScale(1, 1);
    }

    /** Stands in for an installed 240x320 jar (load() only looks for the file). */
    private static void fakeJar() throws IOException {
        java.io.File j = ArtSettings.jar(ctx());
        j.getParentFile().mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(j)) {
            o.write("stand-in".getBytes());
        }
    }

    @Test
    public void hudFollowsTheArtUntilChosen() throws IOException {
        fakeJar();
        ArtSettings.prefs(ctx()).edit().putString(ArtSettings.KEY_ART, ArtSettings.MOBILE).commit();
        assertTrue("MOBILE JAVA: MOBILE HUD by default", ArtSettings.load(ctx()).mobileHud);
        ArtSettings.prefs(ctx()).edit().putString(ArtSettings.KEY_ART, ArtSettings.CLASSIC).commit();
        assertFalse("JAVA CLASSIC: CLASSIC HUD by default", ArtSettings.load(ctx()).mobileHud);
        // chosen: MOBILE HUD with the Classic art, kept when the art changes
        assertTrue(ArtSettings.toggleHud(ctx()));
        ArtSettings s = ArtSettings.load(ctx());
        assertFalse(s.mobile);
        assertTrue(s.mobileHud);
        ArtSettings.toggle(ctx());
        assertTrue(ArtSettings.load(ctx()).mobile);
        assertTrue(ArtSettings.load(ctx()).mobileHud);
        // and CLASSIC HUD with the MOBILE JAVA art
        assertFalse(ArtSettings.toggleHud(ctx()));
        s = ArtSettings.load(ctx());
        assertTrue(s.mobile);
        assertFalse(s.mobileHud);
    }

    @Test
    public void hudChoiceIsSaved() throws IOException {
        fakeJar();
        ArtSettings.toggleHud(ctx());
        assertEquals(ArtSettings.MOBILE, ArtSettings.prefs(ctx()).getString(ArtSettings.KEY_HUD, null));
        assertTrue(ArtSettings.load(ctx()).mobileHud);
        ArtSettings.toggleHud(ctx());
        assertEquals(ArtSettings.CLASSIC, ArtSettings.prefs(ctx()).getString(ArtSettings.KEY_HUD, null));
        assertFalse(ArtSettings.load(ctx()).mobileHud);
    }

    @Test
    public void withoutAJarTheHudStaysClassic() {
        ArtSettings.forget(ctx());
        ArtSettings.prefs(ctx()).edit().putString(ArtSettings.KEY_HUD, ArtSettings.MOBILE).commit();
        assertFalse(ArtSettings.load(ctx()).mobileHud);
        assertFalse("can't switch to the MOBILE HUD without the jar", ArtSettings.toggleHud(ctx()));
        ArtSettings.load(ctx()).apply(ctx());
        assertFalse(unleashed.hdart.MobileHud.active());
        assertEquals(1, javax.microedition.lcdui.DisplayAccess.renderScaleNum());
    }

    @Test
    public void forgettingTheJarResetsTheHud() throws IOException {
        fakeJar();
        ArtSettings.toggleHud(ctx());
        ArtSettings.forget(ctx());
        assertEquals(null, ArtSettings.prefs(ctx()).getString(ArtSettings.KEY_HUD, null));
        fakeJar();
        ArtSettings.prefs(ctx()).edit().putString(ArtSettings.KEY_ART, ArtSettings.MOBILE).commit();
        assertTrue("follows the art again", ArtSettings.load(ctx()).mobileHud);
    }

    private static byte[] jar(String manifest, String[] names, byte[]... files) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(b)) {
            if (manifest != null) {
                z.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
                z.write(manifest.getBytes("UTF-8"));
                z.closeEntry();
            }
            for (int i = 0; i < names.length; i++) {
                z.putNextEntry(new ZipEntry(names[i]));
                z.write(files[i]);
                z.closeEntry();
            }
        }
        return b.toByteArray();
    }

    private static final String M125 = "Manifest-Version: 1.0\nMIDlet-1: SonicUnleashed, /icon.png, SonicUnleashed\nMIDlet-Version: 1.2.5\n";
    private static final String M129 = "Manifest-Version: 1.0\nMIDlet-1: SonicUnleashed, /icon.png, SonicUnleashed\nMIDlet-Version: 1.2.9\n";

    @Test
    public void notAJarIsRefused() {
        assertNotNull(ArtSettings.check(new byte[] {1, 2, 3, 4, 5}));
        assertNotNull(ArtSettings.check(new byte[0]));
        assertNotNull(ArtSettings.check("PK but not a zip at all".getBytes()));
    }

    @Test
    public void anotherGameIsRefused() throws IOException {
        assertNotNull(ArtSettings.check(jar("Manifest-Version: 1.0\nMIDlet-1: Tetris, /t.png, Tetris\n", new String[0])));
        assertNotNull(ArtSettings.check(jar(null, new String[] {"7"}, new byte[] {0, 0})));
    }

    @Test
    public void theMainGameFileIsRefused() throws IOException {
        String why = ArtSettings.check(jar(M129, new String[0]));
        assertNotNull(why);
        assertTrue(why, why.contains("1.2.9"));
    }

    @Test
    public void missingOrCorruptPacksAreRefused() throws IOException {
        assertNotNull("no packs", ArtSettings.check(jar(M125, new String[0])));
        assertNotNull("garbage packs", ArtSettings.check(jar(M125, new String[] {"7", "5"},
                new byte[] {9, 9, 9}, new byte[] {1, 0, 1, 0, 0, 0, 99, 0, 0, 0})));
        // pack 7 entry 0 is an LZMA stream that claims 200 MB and is cut off
        byte[] lz = new byte[1 + 13 + 5];
        lz[0] = (byte) 0x81;
        lz[1] = 0x5D;
        lz[4] = (byte) 0x80;
        long size = 200L << 20;
        for (int i = 0; i < 8; i++) {
            lz[6 + i] = (byte) (size >>> (8 * i));
        }
        byte[] pack = new byte[6 + 8 + lz.length];
        pack[0] = 1;
        pack[2] = 1;
        pack[6] = 14;
        int end = 14 + lz.length;
        pack[10] = (byte) end;
        System.arraycopy(lz, 0, pack, 14, lz.length);
        assertNotNull("corrupt LZMA", ArtSettings.check(jar(M125, new String[] {"7", "5"}, pack, pack)));
    }

    @Test
    public void aRefusedJarIsNotInstalled() throws IOException {
        InputStream in = new ByteArrayInputStream(jar(M129, new String[0]));
        assertNotNull(ArtSettings.install(ctx(), in));
        assertFalse(ArtSettings.hasJar(ctx()));
    }

    @Test
    public void unreadableStreamIsAMessage() {
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("card removed");
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                throw new IOException("card removed");
            }
        };
        assertNotNull(ArtSettings.install(ctx(), broken));
    }

    @Test
    public void withoutAJarTheArtStaysClassicOnAPlainScreen() {
        ArtSettings.forget(ctx());
        ArtSettings.prefs(ctx()).edit().putString(ArtSettings.KEY_ART, ArtSettings.MOBILE).commit();
        ArtSettings s = ArtSettings.load(ctx());
        assertFalse(s.mobile);
        assertFalse("can't switch to MOBILE JAVA without the jar", ArtSettings.toggle(ctx()));
        assertEquals("JAVA CLASSIC", ArtSettings.label(ctx()));
        s.apply(ctx());
        assertFalse(HdArt.active());
        assertEquals(1, javax.microedition.lcdui.DisplayAccess.renderScaleNum());
        assertEquals(1, javax.microedition.lcdui.DisplayAccess.renderScaleDen());
    }

    @Test
    public void aCorruptInstalledJarFallsBackToClassic() throws IOException {
        // a jar copied in earlier and damaged since: apply must not crash and must leave Classic on 1/1
        java.io.File j = ArtSettings.jar(ctx());
        j.getParentFile().mkdirs();
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(j)) {
            o.write("not a zip any more".getBytes());
        }
        ArtSettings.prefs(ctx()).edit().putString(ArtSettings.KEY_ART, ArtSettings.MOBILE).commit();
        ArtSettings.load(ctx()).apply(ctx());
        assertFalse(HdArt.active());
        assertEquals(1, javax.microedition.lcdui.DisplayAccess.renderScaleNum());
    }
}
