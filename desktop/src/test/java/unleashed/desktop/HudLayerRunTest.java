package unleashed.desktop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * VERSION CLASSIC + HUD MOBILE keeps every Classic pixel whole (docs/ART.md "HUD layer"). In 0.3.0 the
 * whole game was drawn at 5/4 for the MOBILE HUD, so the Classic art (the menus' text too) came out
 * nearest-neighbour x1.25, with a doubled pixel column and row every four ("smeared"). Now:
 * <ul>
 *   <li>the main menu is the plain screen, pixel for pixel the one with HUD CLASSIC (176 and 391 wide);</li>
 *   <li>in a stage (Spagonia act 1) the shot (the screen 5x with the HUD layer 4x over it) has every Classic
 *       pixel as a whole 5x5 block between the HUD's top and bottom parts, and the HUD is over it.</li>
 * </ul>
 * Needs both of the player's jars (as MobileHudFloorRunTest); skipped without them. No frame is kept.
 */
public class HudLayerRunTest {
    @BeforeClass
    public static void setUp() {
        MobileHudFloorRunTest.setUp();
    }

    private static final String MENU = "13 key Down\n14 key q\n18 key Return\n21 shot menu\n";
    private static final String STAGE = "13 key Down\n14 key q\n18 key Return\n28 key Return\n32 key Return\n38 key Return\n42 shot stage\n";

    private static boolean same(BufferedImage a, BufferedImage b) {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return false;
        for (int y = 0; y < a.getHeight(); y++) {
            for (int x = 0; x < a.getWidth(); x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) return false;
            }
        }
        return true;
    }

    /** Share of the k x k blocks (from the top-left) of rows y0..y1 that are one colour. */
    private static double wholeBlocks(BufferedImage img, int k, int y0, int y1) {
        int whole = 0, all = 0;
        for (int by = y0 / k * k; by + k <= y1; by += k) {
            for (int bx = 0; bx + k <= img.getWidth(); bx += k) {
                all++;
                int c = img.getRGB(bx, by);
                boolean one = true;
                for (int y = by; y < by + k && one; y++) {
                    for (int x = bx; x < bx + k; x++) {
                        if (img.getRGB(x, y) != c) {
                            one = false;
                            break;
                        }
                    }
                }
                if (one) whole++;
            }
        }
        return (double) whole / all;
    }

    @Test
    public void theMenusArePixelForPixelTheClassicOnes() throws Exception {
        Assume.assumeTrue("game jars not available", MobileHudFloorRunTest.jar.isFile() && MobileHudFloorRunTest.hdJar.isFile());
        for (String size : new String[] {"176x220", "391x220"}) {
            BufferedImage layered = MobileHudFloorRunTest.shot("classic", "mobile", size, MENU, "menu", -1);
            assertEquals(size + ": the plain screen", size, layered.getWidth() + "x" + layered.getHeight());
            BufferedImage classic = MobileHudFloorRunTest.shot("classic", "classic", size, MENU, "menu", -1);
            assertTrue(size + ": the main menu as with HUD CLASSIC", same(layered, classic));
        }
    }

    @Test
    public void aStageKeepsEveryClassicPixelWholeUnderTheMobileHud() throws Exception {
        Assume.assumeTrue("game jars not available", MobileHudFloorRunTest.jar.isFile() && MobileHudFloorRunTest.hdJar.isFile());
        for (String size : new String[] {"176x220", "391x220"}) {
            BufferedImage s = MobileHudFloorRunTest.shot("classic", "mobile", size, STAGE, "stage", 5);
            int w = Integer.parseInt(size.substring(0, 3));
            assertEquals(size + ": the screen 5x", w * 5 + "x1100", s.getWidth() + "x" + s.getHeight());
            // game rows 60-180: no HUD there (its top part ends above, its bottom part starts below)
            double classic = wholeBlocks(s, 5, 300, 900);
            assertEquals(size + ": every Classic pixel a whole 5x5 block (" + classic + ")", 1.0, classic, 0.0);
            // and the HUD is there: the top-left corner (the lives icon's panel) isn't the stage's 5x5 pixels
            assertTrue(size + ": the MOBILE HUD over the stage", wholeBlocks(s.getSubimage(0, 0, 400, 200), 5, 0, 200) < 0.9);
        }
    }
}
