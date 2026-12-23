package unleashed.launcher;

import static org.junit.Assert.*;

import org.junit.Test;

/** The main menu's picture: the time of day it shows, and that it stays in its box on whole launcher pixels. */
public class HomePictureTest {
    @Test
    public void followsTheClock() {
        assertEquals(HomePicture.DAY, HomePicture.timeOf(12));
        assertEquals(HomePicture.SUNSET, HomePicture.timeOf(18));
        assertEquals(HomePicture.SUNSET, HomePicture.timeOf(6));
        assertEquals(HomePicture.NIGHT, HomePicture.timeOf(23));
        assertEquals(HomePicture.NIGHT, HomePicture.timeOf(0));
    }

    @Test
    public void staysInItsBoxAtEveryWidthAndMoment() {
        LauncherTest.FakePlatform p = new LauncherTest.FakePlatform();
        Launcher l = new Launcher(p, new MemPrefs());
        for (final int w : new int[] {290, 372, 428, 488}) {
            for (int t = 0; t < 3; t++) {
                for (long now : new long[] {0, 1234, 98765, 3600000L}) {
                    p.now = now;
                    final int[] rects = {0};
                    l.ui.begin(new FakeGfx() {
                        @Override public void fillRect(float x, float y, float rw, float rh, int argb) {
                            rects[0]++;
                            assertTrue("in the box", x >= 40 && y >= 60 && x + rw <= 40 + w && y + rh <= 60 + 154);
                            assertTrue("whole launcher pixels", x % 2 == 0 && y % 2 == 0 && rw % 2 == 0 && rh % 2 == 0 && rw > 0 && rh > 0);
                        }
                    }, 960, 1);
                    l.homePicture.fixed = t;
                    l.homePicture.draw(40, 60, w, 154);
                    assertTrue("something drawn, and not too much for a phone: " + rects[0], rects[0] > 200 && rects[0] < 2500);
                }
            }
        }
    }
}
