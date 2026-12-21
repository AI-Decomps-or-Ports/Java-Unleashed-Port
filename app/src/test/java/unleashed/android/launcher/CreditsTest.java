package unleashed.android.launcher;

import static org.junit.Assert.assertTrue;

import org.junit.Test;
import unleashed.android.BuildConfig;

/** The commit the CREDITS line shows (the credits themselves: unleashed.launcher.CreditsTest). */
public class CreditsTest {
    @Test
    public void buildConfigCarriesTheCommit() {
        assertTrue(BuildConfig.GIT_COMMIT, BuildConfig.GIT_COMMIT.equals("unknown")
                || BuildConfig.GIT_COMMIT.matches("[0-9a-f]{4,40}"));
    }
}
