package unleashed.android;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ViewportTest {
    @Test
    public void fillsTheHeightAndCentres() {
        // 1920x1080 phone, 176x220 game: scale 1080/220 = 4.909
        Viewport v = Viewport.fit(1920, 1080, 176, 220, false);
        assertEquals(1080, v.height);
        assertEquals(864, v.width);
        assertEquals((1920 - 864) / 2, v.left);
        assertEquals(0, v.top);
    }

    @Test
    public void integerScale() {
        Viewport v = Viewport.fit(1920, 1080, 176, 220, true);
        assertEquals(new Viewport((1920 - 704) / 2, (1080 - 880) / 2, 704, 880), v);
    }

    @Test
    public void wholeOnA20By9PhoneWithWidescreenOffAndOn() {
        // 2400x1080: FILL is 4.909x (uneven pixels); WHOLE is 4x, centred, black around it
        assertEquals(new Viewport((2400 - 704) / 2, 100, 704, 880), Viewport.fit(2400, 1080, 176, 220, true));
        int wide = unleashed.launcher.PrefKeys.widescreenWidth(2400, 1080); // 488
        assertEquals(new Viewport((2400 - wide * 4) / 2, 100, wide * 4, 880), Viewport.fit(2400, 1080, wide, 220, true));
        // the Retroid Pocket Duo's 1920x1080 with widescreen on
        int duo = unleashed.launcher.PrefKeys.widescreenWidth(1920, 1080); // 390
        assertEquals(new Viewport((1920 - duo * 4) / 2, 100, duo * 4, 880), Viewport.fit(1920, 1080, duo, 220, true));
    }

    @Test
    public void wholeIsTheLargestWholeScaleThatFitsBothWays() {
        int[][] screens = {{2400, 1080}, {1920, 1080}, {800, 480}, {1280, 720}, {2560, 1600}, {1080, 1240}, {3200, 1440}};
        int[][] frames = {{176, 220}, {390, 220}, {488, 220}, {528, 220}, {220, 275}};
        for (int[] sc : screens) {
            for (int[] f : frames) {
                Viewport v = Viewport.fit(sc[0], sc[1], f[0], f[1], true);
                String at = sc[0] + "x" + sc[1] + " " + f[0] + "x" + f[1];
                int k = Math.min(sc[0] / f[0], sc[1] / f[1]);
                if (k < 1) {
                    continue; // smaller than the frame: the plain fit
                }
                assertEquals(at, f[0] * k, v.width);
                assertEquals(at, f[1] * k, v.height);
                assertEquals(at + ": centred", (sc[0] - v.width) / 2, v.left);
                assertEquals(at + ": centred", (sc[1] - v.height) / 2, v.top);
            }
        }
    }

    @Test
    public void wideFrameFitsTheWidth() {
        Viewport v = Viewport.fit(800, 480, 480, 220, false);
        assertEquals(800, v.width);
        assertEquals(367, v.height);
        assertEquals(0, v.left);
        assertEquals((480 - 367) / 2, v.top);
    }

    @Test
    public void integerScaleFallsBackWhenTooSmall() {
        Viewport v = Viewport.fit(150, 200, 176, 220, true);
        assertEquals(150, v.width);
    }

    @Test
    public void nothingToShow() {
        assertEquals(new Viewport(0, 0, 0, 0), Viewport.fit(0, 0, 176, 220, false));
        assertEquals(new Viewport(0, 0, 0, 0), Viewport.fit(100, 100, 0, 0, false));
    }
}
