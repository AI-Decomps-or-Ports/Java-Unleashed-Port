package unleashed.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** BUTTON PROMPTS (YOUR CONTROLS by default) and BUTTON STYLE (AUTO, XBOX, PLAYSTATION) in CONTROLS. */
public class PromptSettingsTest {
    @Test
    public void yourControlsAndAutoByDefault() {
        MemPrefs p = new MemPrefs();
        assertTrue(PrefKeys.prompts(p));
        assertEquals(PrefKeys.STYLE_AUTO, PrefKeys.buttonStyle(p));
        p.putBoolean(PrefKeys.INPUT, PrefKeys.PROMPTS, false);
        assertFalse(PrefKeys.prompts(p));
        p.putString(PrefKeys.INPUT, PrefKeys.BUTTON_STYLE, "nonsense");
        assertEquals(PrefKeys.STYLE_AUTO, PrefKeys.buttonStyle(p));
    }

    @Test
    public void buttonStyleCycles() {
        assertEquals(PrefKeys.STYLE_XBOX, PrefKeys.nextButtonStyle(PrefKeys.STYLE_AUTO));
        assertEquals(PrefKeys.STYLE_PLAYSTATION, PrefKeys.nextButtonStyle(PrefKeys.STYLE_XBOX));
        assertEquals(PrefKeys.STYLE_AUTO, PrefKeys.nextButtonStyle(PrefKeys.STYLE_PLAYSTATION));
        assertEquals("PLAYSTATION", PrefKeys.buttonStyleLabel(PrefKeys.STYLE_PLAYSTATION));
        assertEquals("AUTO", PrefKeys.buttonStyleLabel(PrefKeys.STYLE_AUTO));
    }
}
