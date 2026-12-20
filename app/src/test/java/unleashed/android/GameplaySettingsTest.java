package unleashed.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import unleashed.port.Gameplay;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class GameplaySettingsTest {
    private Context c() {
        return RuntimeEnvironment.getApplication();
    }

    @After
    public void reset() {
        GameplaySettings.prefs(c()).edit().clear().commit();
        Gameplay.advance = true;
    }

    @Test
    public void advanceByDefault() {
        GameplaySettings s = GameplaySettings.load(c());
        assertTrue(s.advance);
        Gameplay.advance = false;
        s.apply();
        assertTrue(Gameplay.advance);
        assertEquals("GAMEPLAY: ADVANCE", GameplaySettings.label(c()));
    }

    @Test
    public void toggleSwitchesAndApplies() {
        assertFalse(GameplaySettings.toggle(c()));
        assertEquals(GameplaySettings.CLASSIC, GameplaySettings.prefs(c()).getString(GameplaySettings.KEY_MODE, null));
        GameplaySettings.load(c()).apply();
        assertFalse(Gameplay.advance);
        assertEquals("GAMEPLAY: CLASSIC", GameplaySettings.label(c()));
        assertTrue(GameplaySettings.toggle(c()));
        GameplaySettings.load(c()).apply();
        assertTrue(Gameplay.advance);
    }
}
