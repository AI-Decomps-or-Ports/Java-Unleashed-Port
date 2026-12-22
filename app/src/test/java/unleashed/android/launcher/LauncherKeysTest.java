package unleashed.android.launcher;

import static org.junit.Assert.assertEquals;

import android.view.KeyEvent;
import org.junit.Test;
import unleashed.launcher.Ui;

/** A controller's shoulder buttons switch OPTIONS' and EXTRAS' tabs. */
public class LauncherKeysTest {
    @Test
    public void shoulderButtonsAndPageKeysSwitchTabs() {
        assertEquals(Ui.NAV_PREV_TAB, LauncherView.navKey(KeyEvent.KEYCODE_BUTTON_L1));
        assertEquals(Ui.NAV_NEXT_TAB, LauncherView.navKey(KeyEvent.KEYCODE_BUTTON_R1));
        assertEquals(Ui.NAV_PREV_TAB, LauncherView.navKey(KeyEvent.KEYCODE_PAGE_UP));
        assertEquals(Ui.NAV_NEXT_TAB, LauncherView.navKey(KeyEvent.KEYCODE_PAGE_DOWN));
        assertEquals(Ui.NAV_BACK, LauncherView.navKey(KeyEvent.KEYCODE_BUTTON_B));
    }
}
