package unleashed.android.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import unleashed.android.BuildConfig;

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
        String text = all(Credits.rows(false));
        assertTrue(text.contains("SAT-R/sa2"));
        assertTrue(text.contains("Sonic Physics Guide"));
    }

    @Test
    public void spritePackLineOnlyWhenOneIsLoaded() {
        assertFalse("no pack loader yet", Credits.spritePackLoaded);
        assertFalse(all(Credits.rows(false)).contains("SPRITE PACK"));
        String with = all(Credits.rows(true));
        assertTrue(with.contains("SPRITE PACK"));
        assertTrue(with.contains("MC SONIC"));
        assertTrue(with.contains("Ichika Modding"));
        assertTrue(with.contains("SuperPuckMan64"));
        assertEquals(Credits.rows(false).length + 1, Credits.rows(true).length);
    }

    @Test
    public void versionLineNamesFlavorVersionAndCommit() {
        assertEquals("UNLEASHED ADVANCE 0.1 - ADVANCE BUILD - COMMIT 1EDA588",
                Credits.versionLine("Unleashed Advance", "0.1", "advance", "1eda588"));
        assertEquals("SONIC UNLEASHED 0.1 - CLASSIC BUILD - COMMIT UNKNOWN",
                Credits.versionLine("Sonic Unleashed", "0.1", "classic", ""));
        assertEquals("SONIC UNLEASHED 0.1 - CLASSIC BUILD - COMMIT UNKNOWN",
                Credits.versionLine("Sonic Unleashed", "0.1", "classic", null));
        assertEquals("SONIC UNLEASHED 0.1 - COMMIT 1EDA588",
                Credits.versionLine("Sonic Unleashed", "0.1", null, "1eda588"));
    }

    @Test
    public void buildConfigCarriesTheCommit() {
        assertTrue(BuildConfig.GIT_COMMIT, BuildConfig.GIT_COMMIT.equals("unknown")
                || BuildConfig.GIT_COMMIT.matches("[0-9a-f]{4,40}"));
    }
}
