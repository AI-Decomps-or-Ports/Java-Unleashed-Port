package unleashed.desktop;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * HUD = MOBILE draws the stage in the bands above and below the level view (docs/ART.md, "Bands"). At the
 * bottom of a stage the original's map ends where its bottom HUD bar starts; the ground's last row then
 * carries on down into the bottom band, so the floor reaches the screen's edge (it used to stop 16 game
 * rows short, showing the background: Spagonia act 1's start). Checked with VERSION CLASSIC and MOBILE,
 * widescreen off and on: in the bottom band, away from the HUD, every pixel repeats the one a tile (16
 * game rows, 20 screen rows at 5/4) above it. Needs both of the player's jars (game-files/ or
 * -Dunleashed.gameJar / -Dunleashed.hdJar); skipped without them. No frame is kept.
 */
public class MobileHudFloorRunTest {
    private static File jar;
    private static File hdJar;

    @BeforeClass
    public static void setUp() {
        String path = System.getProperty("unleashed.gameJar");
        jar = new File(path != null && !path.isEmpty() ? path : "../game-files/game.jar");
        String hd = System.getProperty("unleashed.hdJar");
        hdJar = new File(hd != null && !hd.isEmpty() ? hd : "../game-files/game_240x320_v125.jar");
    }

    /** Spagonia act 1 (--start-level 5): sound prompt, then the intro, the controls and the loading, then still at the start. */
    private static final String SCRIPT = "13 key Down\n14 key q\n18 key Return\n28 key Return\n32 key Return\n38 key Return\n42 shot floor\n";

    private static BufferedImage shot(String art, String size) throws Exception {
        File dir = Files.createTempDirectory("hudfloor").toFile();
        File s = new File(dir, "script.txt");
        Files.write(s.toPath(), SCRIPT.getBytes(StandardCharsets.UTF_8));
        List<String> cmd = new ArrayList<>(Arrays.asList(
                new File(System.getProperty("java.home"), "bin/java").getPath(),
                "-Djava.awt.headless=true",
                "-cp", System.getProperty("java.class.path"),
                DesktopMain.class.getName(),
                "--jar", jar.getPath(),
                "--hd-jar", hdJar.getPath(), "--art", art, "--hud", "mobile",
                "--gameplay", "classic", "--start-level", "5", "--size", size,
                "--fixed-clock", "--script", s.getPath(),
                "--out", new File(dir, "shots").getPath(),
                "--storage", new File(dir, "rms").getPath()));
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(new File(dir, "log.txt")).start();
        if (!p.waitFor(5, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            fail(art + " " + size + ": the runner did not finish in 5 minutes");
        }
        File png = new File(dir, "shots/floor.png");
        if (p.exitValue() != 0 || !png.isFile()) {
            fail(art + " " + size + ": the runner failed:\n" + new String(Files.readAllBytes(new File(dir, "log.txt").toPath()), StandardCharsets.UTF_8));
        }
        BufferedImage img = ImageIO.read(png);
        png.delete(); // game-derived: not kept
        return img;
    }

    /** Share of the bottom band's pixels (screen rows 256-274, columns {@code x0}..{@code x1}) equal to the pixel 20 rows up. */
    private static double repeats(BufferedImage img, int x0, int x1) {
        int same = 0, all = 0;
        for (int y = img.getHeight() - 19; y < img.getHeight(); y++) {
            for (int x = x0; x < Math.min(x1, img.getWidth()); x++) {
                all++;
                if (img.getRGB(x, y) == img.getRGB(x, y - 20)) same++;
            }
        }
        return (double) same / all;
    }

    @Test
    public void theFloorReachesTheBottomEdgeWithTheMobileHud() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        for (String art : new String[] {"classic", "mobile"}) {
            // widescreen: right of the HUD's bottom bars; 176 wide: the strip right of them
            BufferedImage wide = shot(art, "391x220");
            assertTrue(art + " wide: " + wide.getWidth() + "x" + wide.getHeight(), wide.getHeight() == 275);
            double w = repeats(wide, 330, 470);
            assertTrue("VERSION " + art + ", widescreen: the bottom band is the floor (" + w + ")", w > 0.9);
            BufferedImage narrow = shot(art, "176x220");
            double n = repeats(narrow, 206, 214);
            assertTrue("VERSION " + art + ", 176 wide: the bottom band is the floor (" + n + ")", n > 0.9);
        }
    }
}
