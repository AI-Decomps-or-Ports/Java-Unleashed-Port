package javax.microedition.lcdui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import unleashed.port.HudLayerFit;

/**
 * The HUD layer (HUD = MOBILE with the CLASSIC art): the screen stays 1/1, the HUD goes on a 5/4 layer,
 * and what the screen draws after the HUD covers it there (and only there), as when it was on the screen.
 */
public class HudLayerTest {
    private static final int RED = 0xFFFF0000;

    @Before
    public void setUp() {
        DisplayAccess.setRenderScale(1, 1);
        DisplayAccess.init(176, 220);
        DisplayAccess.setHudLayerSupported(true);
    }

    @After
    public void tearDown() {
        DisplayAccess.setHudLayerSupported(false);
        HudLayer.clear();
    }

    private static Graphics screen() {
        return new Graphics(Display.framebuffer, 176, 220, null, 1, 1);
    }

    /** A HUD: one opaque 240x320 pixel at layer (x, y) and one at the bottom row. */
    private static void hud(int x, int y) {
        Graphics l = DisplayAccess.beginHudLayer(screen());
        assertNotNull("the 1/1 screen puts the HUD on its layer", l);
        l.setColor(RED);
        // the layer's Graphics is 5/4: a native 1x1 image at the device pixel
        Image dot = Image.createRGBImage(new int[] {RED}, 1, 1, true);
        l.drawNative(dot, 0, 0, x, y, 0);
        l.drawNative(dot, 0, 0, 10, 274, 0);
        DisplayAccess.endHudLayer();
    }

    private static int shown(int x, int y) {
        int[] v = HudLayer.visible();
        return v == null ? 0 : v[y * HudLayer.lw + x];
    }

    @Test
    public void theLayerIsFiveQuartersAndShowsTheHud() {
        hud(100, 20);
        assertEquals(220, HudLayer.lw);
        assertEquals(275, HudLayer.lh);
        assertEquals(RED, shown(100, 20));
        assertEquals(0, shown(101, 20));
        assertEquals(489, DisplayAccess.hudLayerSize(391)); // widescreen: rounded up
    }

    @Test
    public void whatTheScreenDrawsAfterTheHudCoversItThereOnly() {
        hud(100, 20); // screen pixel (80, 16)
        Graphics g = screen();
        g.setColor(0x123456);
        g.fillRect(0, 0, 50, 50); // not under the HUD pixel
        assertEquals(RED, shown(100, 20));
        g.fillRect(80, 16, 1, 1); // under it
        assertEquals(0, shown(100, 20));
        assertEquals("the other HUD pixel still shows", RED, shown(10, 274));
        // drawing the HUD again shows it again
        hud(100, 20);
        assertEquals(RED, shown(100, 20));
    }

    @Test
    public void onlyTheDrawnPixelsOfAnImageCoverTheHud() {
        hud(100, 20);
        // an image with a see-through pixel over (80, 16) and an opaque one over (81, 16)
        Image img = Image.createRGBImage(new int[] {0, 0xFF00FF00}, 2, 1, true);
        screen().drawImage(img, 80, 16, Graphics.TOP | Graphics.LEFT);
        assertEquals("see-through: the HUD still shows", RED, shown(100, 20));
        Image solid = Image.createRGBImage(new int[] {0xFF00FF00}, 1, 1, false);
        screen().drawImage(solid, 80, 16, Graphics.TOP | Graphics.LEFT);
        assertEquals(0, shown(100, 20));
    }

    @Test
    public void onceNothingShowsTheLayerIsOff() {
        hud(100, 20);
        Graphics g = screen();
        g.setColor(0);
        g.fillRect(0, 0, 176, 220); // a menu, a loading screen: the whole screen drawn
        assertNull(HudLayer.visible());
        assertNull("stays off", HudLayer.visible());
    }

    @Test
    public void thePauseMenusKeptPictureKeepsItsHud() {
        hud(100, 20);
        int[] stage = DisplayAccess.copyScreen(null);
        int[] layer = DisplayAccess.copyHudLayer();
        assertEquals(RED, layer[20 * 220 + 100]);
        DisplayAccess.restoreScreen(stage); // the whole screen drawn: the old HUD is covered
        assertNull(HudLayer.visible());
        DisplayAccess.restoreHudLayer(layer);
        assertEquals(RED, shown(100, 20));
    }

    @Test
    public void aScaledScreenDrawsTheHudOnItselfAsBefore() {
        Graphics hires = new Graphics(new int[220 * 275], 220, 275, null, 5, 4);
        assertNull(DisplayAccess.beginHudLayer(hires));
        DisplayAccess.setHudLayerSupported(false);
        assertNull("a platform without the layer: on the screen", DisplayAccess.beginHudLayer(screen()));
    }

    @Test
    public void theLayerIsPlacedAtWholePixelsFromTheFramesTopAndBottom() {
        // 1920x1080 FILL: the frame 864x1080 (4.9x), the HUD 4x (1080 / 275 = 3.93)
        assertEquals(4, HudLayerFit.scale(1080, 275));
        assertArrayEquals(new int[] {0, 137, 528, 0, 880, 548, 137, 275, 528, 1080 - 552, 880, 552},
                HudLayerFit.parts(528, 0, 864, 1080, 220, 275));
        // the desktop runner's 5x shots: the HUD exactly 4x
        assertEquals(4, HudLayerFit.scale(1100, 275));
        assertEquals(1, HudLayerFit.scale(100, 275));
        int[] frame = new int[2 * 2];
        int[] layer = new int[3 * 3];
        layer[0] = RED;
        int[] c = HudLayerFit.compose(frame, 2, 2, layer, 3, 3, 3);
        assertEquals(36, c.length);
        assertEquals(RED, c[0]);
        assertEquals(0xFF000000, c[6 * 2 + 2]); // the frame, 3x
    }
}
