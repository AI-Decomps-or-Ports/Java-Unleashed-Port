package unleashed.launcher;

import static org.junit.Assert.*;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class LastCrashTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void onlyAppFramesAndExceptionClass() {
        Throwable t = new IllegalStateException("secret /data/game.jar");
        t.setStackTrace(new StackTraceElement[] {
                new StackTraceElement("unleashed.android.GameActivity", "startGame", "/private/game.jar", 144),
                new StackTraceElement("Game", "update", "private.java", 10),
                new StackTraceElement("com.external.Thing", "doWork", "secret", 12),
                new StackTraceElement("unleashed.android./private/file", "leak", "hint", 1),
                new StackTraceElement("unleashed.android.GameActivity", "file/path", "hint", 2)
        });
        t.addSuppressed(new RuntimeException("sensitive path"));
        String report = LastCrash.format(t);
        assertEquals("Exception: java.lang.IllegalStateException\nat unleashed.android.GameActivity#startGame:144\nat Game#update:10\n", report);
        assertTrue(LastCrash.validate(report));
        assertFalse(report.contains("secret"));
        assertFalse(report.contains("private"));
    }

    @Test public void crashIsBoundedAndReplacesPreviousFile() throws Exception {
        Throwable t = new RuntimeException();
        StackTraceElement[] frames = new StackTraceElement[300];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = new StackTraceElement("unleashed.android.GameActivity", "frame" + i, "hide", i + 1);
        }
        t.setStackTrace(frames);
        File dir = folder.getRoot();
        LastCrash.record(dir, t);
        String first = LastCrash.read(dir);
        assertTrue(first.startsWith("Exception: java.lang.RuntimeException"));
        assertTrue(first.length() <= LastCrash.MAX_BYTES);
        assertEquals(13, first.split("\n").length);
        Throwable second = new AssertionError("never include this");
        second.setStackTrace(new StackTraceElement[0]);
        LastCrash.record(dir, second);
        assertEquals("Exception: java.lang.AssertionError\n", LastCrash.read(dir));
        assertEquals(1, dir.listFiles().length);
    }

    @Test public void malformedOrOversizedDataIsNeverReturned() throws Exception {
        File dir = folder.getRoot();
        File file = new File(dir, "last-crash.txt");
        Files.write(file.toPath(), "Exception: java.lang.RuntimeException\nat /private/game.jar\n".getBytes(StandardCharsets.US_ASCII));
        assertEquals("", LastCrash.read(dir));
        Files.write(file.toPath(), new byte[LastCrash.MAX_BYTES + 1]);
        assertEquals("", LastCrash.read(dir));
        assertEquals("", LastCrash.read(folder.newFolder()));
    }
}
