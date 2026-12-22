package unleashed.pc;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import unleashed.launcher.Gfx;
import unleashed.launcher.Launcher;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Ui;

/**
 * SCALING on the PC (as Android's): SHARP PIXELS by default, SMOOTH (pixel-art upscaler, then bilinear)
 * and SOFT (bilinear) as stored in the shared settings, the MOBILE art and HUD always sharp, PIXELS
 * only for a sharp picture, and SETTINGS > DISPLAY's rows. No game files.
 */
public class PcScalingTest {
    private static final int BLACK = 0xFF000000;

    private static PcPrefs prefs(File dir) {
        return new PcPrefs(new File(dir, "settings"));
    }

    private static File tempDir() throws Exception {
        return Files.createTempDirectory("pcscaling").toFile();
    }

    @Test
    public void sharpByDefaultAndEachChoiceAsStored() throws Exception {
        PcPrefs p = prefs(tempDir());
        assertEquals("nobody chose: sharp, as before", PrefKeys.SCALING_SHARP, PrefKeys.pictureScaling(p, false));
        assertTrue(PrefKeys.sharpPicture(p, false));
        for (String v : new String[] {PrefKeys.SCALING_UPSCALE, PrefKeys.SCALING_SOFT, PrefKeys.SCALING_SHARP}) {
            p.putString(PrefKeys.DISPLAY, PrefKeys.SCALING, v);
            assertEquals(v, PrefKeys.pictureScaling(p, false));
            assertEquals(v, v.equals(PrefKeys.SCALING_SHARP), PrefKeys.sharpPicture(p, false));
        }
        p.putString(PrefKeys.DISPLAY, PrefKeys.SCALING, "bogus");
        assertEquals("an unknown value is sharp", PrefKeys.SCALING_SHARP, PrefKeys.pictureScaling(p, false));
        // the MOBILE art or HUD is never blurred (with the jar); without the jar they are CLASSIC
        p.putString(PrefKeys.DISPLAY, PrefKeys.SCALING, PrefKeys.SCALING_SOFT);
        p.putString(PrefKeys.ART, PrefKeys.KEY_ART, PrefKeys.MOBILE);
        assertEquals(PrefKeys.SCALING_SHARP, PrefKeys.pictureScaling(p, true));
        assertEquals(PrefKeys.SCALING_SOFT, PrefKeys.pictureScaling(p, false));
        p.putString(PrefKeys.ART, PrefKeys.KEY_ART, PrefKeys.CLASSIC);
        p.putString(PrefKeys.ART, PrefKeys.KEY_HUD, PrefKeys.MOBILE);
        assertEquals("HUD MOBILE alone keeps it sharp too", PrefKeys.SCALING_SHARP, PrefKeys.pictureScaling(p, true));
    }

    @Test
    public void theBugReportSaysTheScalingAsDrawn() throws Exception {
        PcPrefs p = prefs(tempDir());
        assertTrue(PcBugReport.settings(p, false).contains("\nScaling: sharp\n"));
        p.putString(PrefKeys.DISPLAY, PrefKeys.SCALING, PrefKeys.SCALING_UPSCALE);
        assertTrue(PcBugReport.settings(p, false).contains("\nScaling: upscale\n"));
    }

    /** A 20x15 frame: a staircase (white on navy), so the upscaler has corners to round. */
    private static BufferedImage frame() {
        BufferedImage f = new BufferedImage(20, 15, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 15; y++) {
            for (int x = 0; x < 20; x++) f.setRGB(x, y, x <= y + 2 ? 0xFFFFFF : 0x101060);
        }
        return f;
    }

    private static BufferedImage draw(BufferedImage frame, long serial, int cw, int ch, String scaling, boolean whole,
            GameWindow.Upscaler up) {
        BufferedImage out = new BufferedImage(cw, ch, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        GameWindow.drawFrame(g, frame, null, serial, cw, ch, scaling, whole, up);
        g.dispose();
        return out;
    }

    private static Set<Integer> colours(BufferedImage img) {
        Set<Integer> s = new HashSet<>();
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) s.add(img.getRGB(x, y));
        }
        return s;
    }

    /** {left, top, right, bottom} (exclusive) of the pixels that aren't black. */
    private static int[] box(BufferedImage img) {
        int l = img.getWidth(), t = img.getHeight(), r = 0, b = 0;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                if (img.getRGB(x, y) != BLACK) {
                    l = Math.min(l, x);
                    t = Math.min(t, y);
                    r = Math.max(r, x + 1);
                    b = Math.max(b, y + 1);
                }
            }
        }
        return new int[] {l, t, r, b};
    }

    @Test
    public void sharpPixelsAreUnchangedNearestOnlyAndKeepPixels() {
        BufferedImage f = frame();
        Set<Integer> own = colours(f);
        own.add(BLACK);
        GameWindow.Upscaler up = new GameWindow.Upscaler();
        BufferedImage fill = draw(f, 1, 50, 40, PrefKeys.SCALING_SHARP, false, up);
        assertTrue("no new colours", own.containsAll(colours(fill)));
        assertArrayEquals("FILL: as big as fits", new int[] {0, 1, 50, 39}, box(fill));
        BufferedImage whole = draw(f, 1, 50, 40, PrefKeys.SCALING_SHARP, true, up);
        assertTrue(own.containsAll(colours(whole)));
        assertArrayEquals("WHOLE: 2x, centred", new int[] {5, 5, 45, 35}, box(whole));
    }

    @Test
    public void softAndSmoothBlendAndFillTheWindowWhateverPixelsSays() {
        BufferedImage f = frame();
        Set<Integer> own = colours(f);
        own.add(BLACK);
        for (String s : new String[] {PrefKeys.SCALING_SOFT, PrefKeys.SCALING_UPSCALE}) {
            for (boolean whole : new boolean[] {false, true}) {
                BufferedImage out = draw(f, 1, 200, 150, s, whole, new GameWindow.Upscaler());
                assertFalse(s + ": blended colours", own.containsAll(colours(out)));
                assertArrayEquals(s + " fills (PIXELS is for sharp pixels only)", new int[] {0, 0, 200, 150}, box(out));
            }
        }
        // SMOOTH is not SOFT: the upscaler rounds the staircase first
        BufferedImage soft = draw(f, 1, 200, 150, PrefKeys.SCALING_SOFT, false, new GameWindow.Upscaler());
        BufferedImage smooth = draw(f, 1, 200, 150, PrefKeys.SCALING_UPSCALE, false, new GameWindow.Upscaler());
        int diff = 0;
        for (int y = 0; y < 150; y++) {
            for (int x = 0; x < 200; x++) if (soft.getRGB(x, y) != smooth.getRGB(x, y)) diff++;
        }
        assertTrue("SMOOTH differs from SOFT (" + diff + " pixels)", diff > 500);
    }

    @Test
    public void theMobileHudLayerIsDrawnAtWholePixelsFromTheFramesTopAndBottom() {
        // VERSION CLASSIC + HUD MOBILE (docs/ART.md "HUD layer"): a 176x220 frame, its 220x275 HUD layer
        BufferedImage frame = new BufferedImage(176, 220, BufferedImage.TYPE_INT_RGB);
        BufferedImage hud = new BufferedImage(220, 275, BufferedImage.TYPE_INT_ARGB);
        hud.setRGB(0, 0, 0xFFFF0000);
        hud.setRGB(5, 274, 0xFF00FF00);
        BufferedImage out = new BufferedImage(1920, 1080, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        GameWindow.drawFrame(g, frame, hud, 1, 1920, 1080, PrefKeys.SCALING_SHARP, false, new GameWindow.Upscaler());
        g.dispose();
        // the frame 864x1080 at x 528 (4.9x); the HUD 4x: its top-left pixel a 4x4 block at the frame's corner
        for (int y = 0; y < 5; y++) {
            for (int x = 528; x < 533; x++) {
                assertEquals(x + "," + y, x < 532 && y < 4 ? 0xFFFF0000 : 0xFF000000, out.getRGB(x, y));
            }
        }
        // its bottom row 4 screen pixels high on the frame's bottom edge
        for (int y = 1074; y < 1080; y++) {
            for (int x = 528 + 18; x < 528 + 26; x++) {
                boolean in = y >= 1076 && x >= 528 + 20 && x < 528 + 24;
                assertEquals(x + "," + y, in ? 0xFF00FF00 : 0xFF000000, out.getRGB(x, y));
            }
        }
        // the HUD's whole scale is the nearest to the frame's 4/5: WHOLE at 1080 (the frame 4x, 880 high) 3x
        assertEquals(3, unleashed.port.HudLayerFit.scale(880, 275));
        assertEquals(4, unleashed.port.HudLayerFit.scale(1080, 275));
        assertEquals(5, unleashed.port.HudLayerFit.scale(1440, 275));
    }

    @Test
    public void smoothUpscalesEachFrameOnceAt2xOr3xAsAndroid() {
        BufferedImage f = frame();
        GameWindow.Upscaler up = new GameWindow.Upscaler();
        BufferedImage a = up.of(f, 7, 2);
        assertEquals(40, a.getWidth());
        assertEquals(30, a.getHeight());
        assertSame("the same frame drawn again: not upscaled again", a, up.of(f, 7, 2));
        int before = a.getRGB(0, 0);
        f.setRGB(0, 0, 0x123456);
        BufferedImage b = up.of(f, 8, 2);
        assertNotEquals("a new frame is upscaled", before, b.getRGB(0, 0));
        assertEquals(0xFF123456, b.getRGB(0, 0));
        BufferedImage c = up.of(f, 8, 3);
        assertEquals(60, c.getWidth());
        // the factor is Android's: 3x when the picture is shown 4x or more (220 lines at 1080: 4.9x)
        assertEquals(3, unleashed.launcher.PixelScaler.factorFor(1080 / 220f));
        assertEquals(2, unleashed.launcher.PixelScaler.factorFor(720 / 220f));
    }

    // ---- SETTINGS > DISPLAY ----

    /** The launcher's text, where it was drawn (virtual units), drawn into a real picture too. */
    private static final class Shown {
        final List<String> texts = new ArrayList<>();
        final List<float[]> at = new ArrayList<>();

        String after(String label) {
            int i = texts.indexOf(label);
            return i < 0 || i + 1 >= texts.size() ? null : texts.get(i + 1);
        }
    }

    private static Gfx recording(Java2dGfx real, Shown shown) {
        return (Gfx) Proxy.newProxyInstance(Gfx.class.getClassLoader(), new Class<?>[] {Gfx.class}, (o, m, args) -> {
            if (m.getName().equals("text")) {
                String s = (String) args[5];
                if (shown.texts.isEmpty() || !shown.texts.get(shown.texts.size() - 1).equals(s)) { // outlines draw it again
                    shown.texts.add(s);
                    shown.at.add(new float[] {(Float) args[2], (Float) args[3]});
                }
            }
            return m.invoke(real, args);
        });
    }

    /** The PC launcher (no window) on SETTINGS, DISPLAY tab. */
    private static Object[] settings(File dir) throws Exception {
        PcPaths paths = new PcPaths(new File(dir, "settings"), new File(dir, "saves"), dir, new File(dir, "logs"));
        Constructor<PcLauncher> c = PcLauncher.class.getDeclaredConstructor(PcPaths.class);
        c.setAccessible(true);
        PcLauncher pc = c.newInstance(paths);
        Field lf = PcLauncher.class.getDeclaredField("launcher");
        lf.setAccessible(true);
        Launcher l = (Launcher) lf.get(pc);
        l.prefs.putBoolean(PrefKeys.LAUNCHER, PrefKeys.AI_ACKNOWLEDGED, true);
        l.screen = Launcher.S_OPTIONS;
        return new Object[] {pc, l, paths};
    }

    /** One launcher frame at 960x540 virtual units (1:1), into {@code img} if not null. */
    static Shown frame(Launcher l, BufferedImage img) {
        BufferedImage pic = img != null ? img : new BufferedImage(960, 540, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = pic.createGraphics();
        g.scale(pic.getWidth() / 960f, pic.getHeight() / 540f);
        Java2dGfx real = new Java2dGfx();
        real.begin(g);
        Shown shown = new Shown();
        l.frame(recording(real, shown), 960, 540, 1);
        g.dispose();
        return shown;
    }

    /** Presses the row whose label is {@code label} (a tap in the middle of its widget). */
    private static void press(Launcher l, String label) {
        Shown s = frame(l, null);
        float[] at = s.at.get(s.texts.indexOf(label));
        for (int i = 0; i < l.ui.widgetCount(); i++) {
            float[] r = l.ui.widgetRect(i);
            if (at[0] >= r[0] && at[0] <= r[2] && at[1] >= r[1] && at[1] <= r[3]) {
                float cx = (r[0] + r[2]) / 2, cy = (r[1] + r[3]) / 2;
                l.ui.pointer(Ui.P_DOWN, cx, cy, false);
                l.ui.pointer(Ui.P_UP, cx, cy, false);
                frame(l, null);
                frame(l, null);
                return;
            }
        }
        throw new AssertionError("no row " + label);
    }

    @Test
    public void displayHasScalingRightAbovePixelsSharpByDefault() throws Exception {
        Object[] o = settings(tempDir());
        Launcher l = (Launcher) o[1];
        frame(l, null);
        Shown s = frame(l, null);
        int scaling = s.texts.indexOf("SCALING"), pixels = s.texts.indexOf("PIXELS"), wide = s.texts.indexOf("WIDESCREEN");
        assertTrue(s.texts.toString(), s.texts.indexOf("V-SYNC (GAME)") < scaling && scaling < pixels && pixels < wide);
        assertEquals("SHARP PIXELS", s.after("SCALING"));
        assertEquals("FILL", s.after("PIXELS"));
        // every row still inside the panel (80 + 408)
        float[] last = s.at.get(s.texts.indexOf("FRAME RATE"));
        assertTrue("FRAME RATE at " + last[1], last[1] < 80 + 408 - 20);
        assertNull("nothing stored by looking", l.prefs.getString(PrefKeys.DISPLAY, PrefKeys.SCALING, null));
    }

    @Test
    public void scalingCyclesAsAndroidAndPixelsIsSharpOnly() throws Exception {
        Object[] o = settings(tempDir());
        Launcher l = (Launcher) o[1];
        frame(l, null);
        String[][] steps = {
            {PrefKeys.SCALING_UPSCALE, "SMOOTH"}, {PrefKeys.SCALING_SOFT, "SOFT"}, {PrefKeys.SCALING_SHARP, "SHARP PIXELS"},
        };
        for (String[] step : steps) {
            press(l, "SCALING");
            assertEquals(step[0], l.prefs.getString(PrefKeys.DISPLAY, PrefKeys.SCALING, null));
            Shown s = frame(l, null);
            assertEquals(step[1], s.after("SCALING"));
            boolean sharp = step[0].equals(PrefKeys.SCALING_SHARP);
            assertEquals(sharp ? "FILL" : "SHARP ONLY", s.after("PIXELS"));
            press(l, "PIXELS");
            assertEquals(step[1] + ": PIXELS " + (sharp ? "changes" : "stays"), sharp,
                    l.prefs.getBoolean(PrefKeys.DISPLAY, PrefKeys.INTEGER_SCALE, false));
            l.prefs.putBoolean(PrefKeys.DISPLAY, PrefKeys.INTEGER_SCALE, false);
        }
    }

    @Test
    public void withTheMobileArtPixelsStaysAvailableWhateverScalingSays() throws Exception {
        File dir = tempDir();
        Object[] o = settings(dir);
        Launcher l = (Launcher) o[1];
        PcPaths paths = (PcPaths) o[2];
        paths.hdJar.getParentFile().mkdirs();
        assertTrue(paths.hdJar.createNewFile()); // an empty stand-in: only "is there a jar" is asked
        l.prefs.putString(PrefKeys.ART, PrefKeys.KEY_ART, PrefKeys.MOBILE);
        l.prefs.putString(PrefKeys.DISPLAY, PrefKeys.SCALING, PrefKeys.SCALING_SOFT);
        frame(l, null);
        Shown s = frame(l, null);
        assertEquals("SOFT", s.after("SCALING"));
        assertEquals("FILL", s.after("PIXELS"));
        press(l, "PIXELS");
        assertTrue(l.prefs.getBoolean(PrefKeys.DISPLAY, PrefKeys.INTEGER_SCALE, false));
        assertNotNull(paths.hdJar);
    }
}
