package unleashed.android.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class InputRouterTest {
    private final List<String> sent = new ArrayList<>();
    private final InputRouter router = new InputRouter((code, down) -> sent.add((down ? "+" : "-") + code));

    @Test
    public void pressAndRelease() {
        long a = InputRouter.keySource(1, 96);
        router.press(a, 53);
        assertTrue(router.isDown(53));
        router.release(a);
        assertFalse(router.isDown(53));
        assertEquals(Arrays.asList("+53", "-53"), sent);
    }

    @Test
    public void repeatsAndStrayReleasesAreIgnored() {
        long a = InputRouter.keySource(1, 96);
        router.press(a, 53);
        router.press(a, 53);
        router.release(a);
        router.release(a);
        router.release(InputRouter.keySource(2, 96));
        assertEquals(Arrays.asList("+53", "-53"), sent);
    }

    @Test
    public void twoSourcesOnOneKeyReleaseOnlyWhenBothAreUp() {
        long dpad = InputRouter.keySource(3, 22);
        long stick = InputRouter.axisSource(3, 22);
        long touch = InputRouter.touchSource(54);
        router.press(dpad, 54);
        router.press(stick, 54);
        router.press(touch, 54);
        router.release(dpad);
        router.release(touch);
        assertEquals(Arrays.asList("+54"), sent);
        router.release(stick);
        assertEquals(Arrays.asList("+54", "-54"), sent);
    }

    @Test
    public void sourceKindsDoNotCollide() {
        assertFalse(InputRouter.keySource(0, 22) == InputRouter.axisSource(0, 22));
        assertFalse(InputRouter.keySource(1, 22) == InputRouter.keySource(2, 22));
        assertFalse(InputRouter.touchSource(-7) == InputRouter.touchSource(53));
        assertFalse(InputRouter.keySource(-1, 22) == InputRouter.keySource(0, 22));
    }

    @Test
    public void releaseAllLetsGoOfEverything() {
        router.press(InputRouter.keySource(1, 1), 50);
        router.press(InputRouter.keySource(1, 2), 53);
        router.press(InputRouter.touchSource(53), 53);
        router.releaseAll();
        assertFalse(router.isDown(50));
        assertFalse(router.isDown(53));
        assertEquals(4, sent.size());
        assertTrue(sent.contains("-50"));
        assertTrue(sent.contains("-53"));
        // A key held across releaseAll can be pressed again.
        router.press(InputRouter.keySource(1, 1), 50);
        assertEquals("+50", sent.get(4));
    }

    @Test
    public void zeroCodeIsIgnored() {
        router.press(InputRouter.keySource(1, 1), 0);
        assertTrue(sent.isEmpty());
    }
}
