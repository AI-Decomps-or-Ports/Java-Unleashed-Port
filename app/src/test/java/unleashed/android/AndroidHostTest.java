package unleashed.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.File;

public class AndroidHostTest {
    private final File dir = new File("/data/files/game");

    @Test
    public void resolvesJarPaths() {
        assertEquals(new File(dir, "0"), AndroidHost.resolve(dir, "/0"));
        assertEquals(new File(dir, "EN"), AndroidHost.resolve(dir, "EN"));
        assertEquals(new File(dir, "META-INF/MANIFEST.MF"), AndroidHost.resolve(dir, "//META-INF/MANIFEST.MF"));
    }

    @Test
    public void refusesToLeaveTheFolder() {
        assertNull(AndroidHost.resolve(dir, "/../saves/x"));
        assertNull(AndroidHost.resolve(dir, "a/./b"));
        assertNull(AndroidHost.resolve(dir, "/"));
        assertNull(AndroidHost.resolve(dir, null));
    }

    @Test
    public void widthSetting() {
        assertEquals(176, Settings.clampWidth(176));
        assertEquals(176, Settings.clampWidth(0));
        assertEquals(390, Settings.clampWidth(390));
        assertEquals(Settings.MAX_WIDTH, Settings.clampWidth(4000));
    }
}
