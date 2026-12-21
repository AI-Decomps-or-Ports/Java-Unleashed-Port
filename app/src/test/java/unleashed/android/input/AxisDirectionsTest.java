package unleashed.android.input;

import static org.junit.Assert.assertEquals;

import android.view.KeyEvent;

import org.junit.Test;

public class AxisDirectionsTest {
    private static final float DZ = AxisDirections.STICK_DEAD_ZONE;

    @Test
    public void centreAndDeadZoneAreNothing() {
        assertEquals(0, AxisDirections.fromAxes(0f, 0f, DZ));
        assertEquals(0, AxisDirections.fromAxes(0.3f, -0.3f, DZ));
    }

    @Test
    public void directionsAndDiagonals() {
        assertEquals(AxisDirections.RIGHT, AxisDirections.fromAxes(1f, 0.1f, DZ));
        assertEquals(AxisDirections.LEFT, AxisDirections.fromAxes(-0.9f, 0f, DZ));
        assertEquals(AxisDirections.UP, AxisDirections.fromAxes(0f, -1f, DZ));
        assertEquals(AxisDirections.DOWN, AxisDirections.fromAxes(0f, 0.6f, DZ));
        assertEquals(AxisDirections.UP | AxisDirections.RIGHT, AxisDirections.fromAxes(0.7f, -0.7f, DZ));
        assertEquals(AxisDirections.DOWN | AxisDirections.LEFT,
                AxisDirections.fromAxes(-1f, 1f, AxisDirections.HAT_DEAD_ZONE));
    }

    @Test
    public void keyCodes() {
        assertEquals(KeyEvent.KEYCODE_DPAD_UP, AxisDirections.keyCode(AxisDirections.UP));
        assertEquals(KeyEvent.KEYCODE_DPAD_RIGHT, AxisDirections.keyCode(AxisDirections.RIGHT));
    }
}
