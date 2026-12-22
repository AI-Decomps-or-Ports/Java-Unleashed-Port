package unleashed.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CreditsTest {
    private static String all(String[][] rows) {
        StringBuilder sb = new StringBuilder();
        for (String[] r : rows) {
            sb.append(r[0]).append(": ").append(r[1]).append('\n');
        }
        return sb.toString();
    }

    @Test
    public void creditsTheBehaviourReferences() {
        String text = all(Texts.credits("phone", false));
        assertTrue(text.contains("SAT-R/sa2"));
        assertTrue(text.contains("Sonic Physics Guide"));
    }

    @Test
    public void musicSoundCreditsTheOtherSynthesizerAndItsLicence() {
        assertTrue(all(Texts.credits("phone", false)).contains("Gervill"));
        assertTrue(all(Texts.credits("phone", false)).contains("Classpath Exception"));
        assertTrue(all(Texts.credits("computer", false)).contains("Sonivox EAS"));
        assertTrue(all(Texts.credits("computer", false)).contains("Apache License 2.0"));
    }

    @Test
    public void spritePackLineOnlyWhenOneIsLoaded() {
        assertFalse("no pack loader yet", Texts.spritePackLoaded);
        assertFalse(all(Texts.credits("phone", false)).contains("SPRITE PACK"));
        String with = all(Texts.credits("phone", true));
        assertTrue(with.contains("SPRITE PACK"));
        assertTrue(with.contains("MC SONIC"));
        assertTrue(with.contains("Ichika Modding"));
        assertTrue(with.contains("SuperPuckMan64"));
        assertEquals(Texts.credits("phone", false).length + 1, Texts.credits("phone", true).length);
    }

    @Test
    public void versionLineNamesFlavorVersionAndCommit() {
        assertEquals("UNLEASHED ADVANCE 0.1 - ADVANCE BUILD - COMMIT 1EDA588",
                Texts.versionLine("Unleashed Advance", "0.1", "advance", "1eda588"));
        assertEquals("SONIC UNLEASHED 0.1 - CLASSIC BUILD - COMMIT UNKNOWN",
                Texts.versionLine("Sonic Unleashed", "0.1", "classic", ""));
        assertEquals("SONIC UNLEASHED 0.1 - CLASSIC BUILD - COMMIT UNKNOWN",
                Texts.versionLine("Sonic Unleashed", "0.1", "classic", null));
        assertEquals("SONIC UNLEASHED 0.1 - COMMIT 1EDA588",
                Texts.versionLine("Sonic Unleashed", "0.1", null, "1eda588"));
    }
}
