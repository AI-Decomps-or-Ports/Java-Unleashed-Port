package unleashed.pc;

import static org.junit.Assume.assumeTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.Test;
import unleashed.launcher.Launcher;

/**
 * For looking at: SETTINGS > CONTROLS with BUTTON PROMPTS and BUTTON STYLE, drawn offscreen at 1280x720 and
 * 1920x1080. Runs only with PC_PROMPT_SHOTS_DIR set (the folder the pictures go to).
 */
public class PcPromptShotTest {
    @Test
    public void controlsTab() throws Exception {
        String out = System.getenv("PC_PROMPT_SHOTS_DIR");
        assumeTrue("PC_PROMPT_SHOTS_DIR not set", out != null);
        File home = Files.createTempDirectory("pcshot").toFile();
        Map<String, String> env = new HashMap<>();
        env.put("UNLEASHED_PC_HOME", home.getPath());
        PcPaths paths = PcPaths.of(env, "Linux", home.getPath());
        Constructor<PcLauncher> c = PcLauncher.class.getDeclaredConstructor(PcPaths.class);
        c.setAccessible(true);
        PcLauncher p = c.newInstance(paths);
        Launcher l = (Launcher) field(p, "launcher");
        PcScreens s = (PcScreens) field(p, "screens");
        l.screen = Launcher.S_OPTIONS;
        s.tab = PcScreens.TAB_CONTROLS;
        new File(out).mkdirs();
        for (int[] size : new int[][] {{1280, 720}, {1920, 1080}}) {
            p.setSize(size[0], size[1]);
            BufferedImage img = new BufferedImage(size[0], size[1], BufferedImage.TYPE_INT_RGB);
            for (int i = 0; i < 3; i++) { // a few frames: the launcher settles its animations
                Graphics2D g = img.createGraphics();
                p.paint(g);
                g.dispose();
            }
            ImageIO.write(img, "png", new File(out, "pc-settings-controls-" + size[0] + "x" + size[1] + ".png"));
        }
    }

    private static Object field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }
}
