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
