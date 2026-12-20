package unleashed.android.touch;

import static org.junit.Assert.assertEquals;
import static unleashed.android.touch.DpadDirections.DOWN;
import static unleashed.android.touch.DpadDirections.LEFT;
import static unleashed.android.touch.DpadDirections.RIGHT;
import static unleashed.android.touch.DpadDirections.UP;

import org.junit.Test;

import unleashed.android.input.MidpKeys;

public class DpadDirectionsTest {
    private static final float R = 100;

    /** Directions at {@code deg} degrees (0 = right, 90 = up), {@code dist} from the centre. */
    private static int at(double deg, double dist) {
        double a = Math.toRadians(deg);
        return DpadDirections.of((float) (Math.cos(a) * dist), (float) (-Math.sin(a) * dist), R);
    }

    @Test
    public void deadZoneInTheMiddle() {
        assertEquals(0, DpadDirections.of(0, 0, R));
        assertEquals(0, at(0, R * DpadDirections.DEAD_ZONE - 1));
        assertEquals(0, at(135, R * DpadDirections.DEAD_ZONE - 1));
        assertEquals(RIGHT, at(0, R * DpadDirections.DEAD_ZONE + 1));
    }

    @Test
    public void fourStraightDirections() {
        assertEquals(RIGHT, at(0, 60));
        assertEquals(UP, at(90, 60));
        assertEquals(LEFT, at(180, 60));
        assertEquals(DOWN, at(270, 60));
    }

    @Test
    public void diagonalsPressTwoDirections() {
        assertEquals(UP | RIGHT, at(45, 60));
        assertEquals(UP | LEFT, at(135, 60));
        assertEquals(DOWN | LEFT, at(225, 60));
        assertEquals(DOWN | RIGHT, at(315, 60));
    }

    @Test
    public void runningSidewaysToleratesDrift() {
        // A thumb holding right that drifts 25 degrees up or down still only runs.
        assertEquals(RIGHT, at(25, 70));
        assertEquals(RIGHT, at(-25, 70));
        assertEquals(LEFT, at(155, 70));
        // Past the horizontal sector it becomes a diagonal...
        assertEquals(UP | RIGHT, at(35, 70));
        assertEquals(DOWN | LEFT, at(215, 70));
        // ...and near vertical it is straight up / down.
        assertEquals(UP, at(70, 70));
        assertEquals(DOWN, at(250, 70));
        assertEquals(UP, at(110, 70));
    }

    @Test
    public void fingerOutsideThePadStillCounts() {
        assertEquals(RIGHT, at(0, R * 3));
        assertEquals(UP | LEFT, at(135, R * 3));
    }

    @Test
    public void midpCodes() {
        assertEquals(MidpKeys.UP, DpadDirections.midpCode(UP));
        assertEquals(MidpKeys.DOWN, DpadDirections.midpCode(DOWN));
        assertEquals(MidpKeys.LEFT, DpadDirections.midpCode(LEFT));
        assertEquals(MidpKeys.RIGHT, DpadDirections.midpCode(RIGHT));
    }
}
