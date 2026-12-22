package unleashed.port;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

/** RING LOSS and DROWN WARNING: off by default; the warning's number for each air level. */
public class GameOptionsTest {
    @Test
    public void bothAreOffByDefault() {
        // nothing set them in this JVM (the build runs tests without -Dunleashed.options)
        assertFalse(GameOptions.ringScatter);
        assertFalse(GameOptions.drownWarning);
    }

    @Test
    public void theCountdownShowsInTheLast12SecondsOfThe30() {
        int full = 20000; // the original's meter: 30 s
        assertEquals(-1, GameOptions.drownDigit(full, full)); // out of the water
        assertEquals(-1, GameOptions.drownDigit(19000, full));
        assertEquals(-1, GameOptions.drownDigit(8000, full)); // 12 s left: not yet
        assertEquals(5, GameOptions.drownDigit(7999, full));
        assertEquals(5, GameOptions.drownDigit(6667, full)); // 10.0005 s
        assertEquals(4, GameOptions.drownDigit(6666, full)); // 9.999 s
        assertEquals(3, GameOptions.drownDigit(4000, full)); // 6 s
        assertEquals(2, GameOptions.drownDigit(3999, full));
        assertEquals(1, GameOptions.drownDigit(1334, full)); // 2.001 s
        assertEquals(0, GameOptions.drownDigit(1333, full));
        assertEquals(0, GameOptions.drownDigit(0, full)); // 0 is not yet fatal in the original
        assertEquals(-1, GameOptions.drownDigit(-1, full));
    }

    @Test
    public void configureTakesTheNames() {
        try {
            GameOptions.configure("drownWarning, nonsense");
            assertEquals(true, GameOptions.drownWarning);
            assertFalse(GameOptions.ringScatter);
            GameOptions.configure("ringScatter");
            assertEquals(true, GameOptions.ringScatter);
        } finally {
            GameOptions.ringScatter = false;
            GameOptions.drownWarning = false;
        }
    }
}
