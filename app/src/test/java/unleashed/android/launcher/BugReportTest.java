package unleashed.android.launcher;

import static org.junit.Assert.*;

import android.content.Context;
import android.net.Uri;
import java.io.File;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import unleashed.android.BuildConfig;
import unleashed.launcher.BugReport;
import unleashed.launcher.LastCrash;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class BugReportTest {
    @Test public void defaultsAndExplicitTypedAllowlist() {
        Context c = RuntimeEnvironment.getApplication();
        String defaults = AndroidBugReport.settings(c);
        assertTrue(defaults.contains("Width: 176"));
        assertTrue(defaults.contains("Frame rate: 60"));
        assertTrue(defaults.contains("Gameplay: " + (BuildConfig.DEFAULT_ADVANCE ? "advance" : "classic")));
        c.getSharedPreferences("display", 0).edit()
                .putInt("width", 10000).putInt("fps", 120).putString("scaling", "private/game.jar")
                .putString("integer_scale", "secret").commit();
        c.getSharedPreferences("input", 0).edit()
                .putString("touch", "on").putString("keymap", "private-keymap")
                .putInt("touch_opacity", -10).commit();
        c.getSharedPreferences("extras", 0).edit()
                .putBoolean("aura", true).putInt("launcher_track", 10000).commit();
        c.getSharedPreferences("editor", 0).edit().putString("last", "private-stage").commit();

        String report = AndroidBugReport.settings(c);
        assertTrue(report.contains("Width: 528"));
        assertTrue(report.contains("Frame rate: 120"));
        assertTrue(report.contains("Scaling: sharp"));
        assertTrue(report.contains("Integer scale: false"));
        assertTrue(report.contains("Touch: on"));
        assertTrue(report.contains("Touch opacity: 0"));
        assertTrue(report.contains("Boost aura: true"));
        assertTrue(report.contains("Launcher track: 0"));
        assertFalse(report.contains("private"));
        assertFalse(report.contains("secret"));
    }

    @Test public void artAndHudAreReportedWithoutTheJarsPath() throws Exception {
        Context c = RuntimeEnvironment.getApplication();
        assertTrue(AndroidBugReport.settings(c).contains("Version: classic (240x320 file: no)\nHUD: classic"));
        File jar = unleashed.android.ArtSettings.jar(c);
        jar.getParentFile().mkdirs();
        new java.io.FileOutputStream(jar).close();
        c.getSharedPreferences("art", 0).edit().putString("art", "mobile").commit();
        String report = AndroidBugReport.settings(c);
        assertTrue(report, report.contains("Version: mobile (240x320 file: yes)\nHUD: mobile"));
        assertFalse(report.contains(jar.getParent()));
        jar.delete();
    }

    @Test public void reportUrlRoundTripsExactPreviewAndNoPrivateMessages() {
        Context c = RuntimeEnvironment.getApplication();
        Throwable t = new IllegalStateException("/secret/game.jar");
        t.setStackTrace(new StackTraceElement[] {
                new StackTraceElement("unleashed.android.GameActivity", "startGame", "/secret/path", 133)});
        LastCrash.record(c.getNoBackupFilesDir(), t);
        try {
            BugReport r = AndroidBugReport.collect(c);
            assertTrue(r.body.contains("Version: " + BuildConfig.VERSION_NAME));
            assertTrue(r.body.contains("Commit: " + BuildConfig.GIT_COMMIT));
            assertTrue(r.body.contains("Device model: "));
            assertTrue(r.body.contains("Android: "));
            assertTrue(r.body.contains("at unleashed.android.GameActivity#startGame:133"));
            assertFalse(r.body.contains("secret"));
            assertNotNull(r.url);
            assertTrue(r.url.length() <= BugReport.MAX_URL);
            Uri u = Uri.parse(r.url);
            assertEquals("https", u.getScheme());
            assertEquals("github.com", u.getHost());
            assertEquals("/AI-Decomps-or-Ports/Java-Unleashed-Port/issues/new", u.getPath());
            assertEquals(BugReport.TITLE, u.getQueryParameter("title"));
            assertEquals(r.body, u.getQueryParameter("body"));
        } finally {
            new File(c.getNoBackupFilesDir(), "last-crash.txt").delete();
        }
    }

    @Test public void platformMetadataAndQueryEncodingAreBounded() {
        assertEquals("Pixel 8", BugReport.safeLabel("Pixel 8"));
        assertEquals("unknown", BugReport.safeLabel("/user/private"));
        assertEquals("unknown", BugReport.safeLabel("Fake\nmodel"));
        assertEquals("unknown", BugReport.safeLabel("a".repeat(65)));
        String value = "a & b # plus + ?";
        assertEquals(value, Uri.parse(BugReport.issueUrl(value)).getQueryParameter("body"));
    }
}
