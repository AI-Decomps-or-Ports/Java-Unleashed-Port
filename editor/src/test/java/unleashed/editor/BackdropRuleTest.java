package unleashed.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;

/**
 * The editor's background is placed by the game's own rules (the Java port, which test-play runs): the
 * 240x320 layer from that build's camera centred on the picture, at its rate, repeating on past its end
 * in a picture wider than that build's screen (the fix-bg change, Entity.drawHdLayer), never one 240 x 320
 * screen at a time (the duplicated background of the owner's report, in the MOBILE style and the 240x320
 * stages). The rule test needs no game files; the stage tests are skipped without both jars.
 */
public class BackdropRuleTest {
    private static boolean haveBoth;

    @BeforeClass
    public static void install() throws Exception {
        boolean classic = EditorTest.installGameJar();
        File mobile = new File(System.getProperty("unleashed.mobileJar", "/home/claude/gamefiles/game_240x320_v125.jar"));
        haveBoth = classic && mobile.isFile() && GameVariant.current() == GameVariant.CLASSIC;
        if (haveBoth) GameData.installAlternatePath(mobile);
        StyleSwitch.clear();
    }

    @AfterClass
    public static void uninstall() throws Exception {
        StyleSwitch.setStyle(null);
        GameData.installAlternate(null);
        GameData.select(null);
    }

    @After
    public void ownStyle() {
        StyleSwitch.setStyle(null);
        GameData.select(null);
        unleashed.port.GameOptions.backgroundParallax = false;
    }

    /**
     * The game's placement (Entity.drawHdLayer, in that build's pixels): the layer pixel shown at the left of a
     * picture {@code viewWidth} game pixels wide whose left is at {@code left}: in widescreen from the
     * picture's own camera, not clamped at the end; at the original size (176) from that build's camera (the
     * picture is the middle of its 240 px screen), clamped to the layer less its screen.
     */
    private static int gameLayerXAtLeft(int left, int viewWidth, int cols0, int cols1) {
        if (viewWidth > 176) {
            int half = viewWidth * 5 / 8 - 120;
            return Math.max(0, Math.floorDiv((left + half) * cols0, cols1)) - half;
        }
        int camJX = left - (240 - viewWidth * 5 / 4) / 2;
        int sx = Math.max(0, Math.min(camJX * cols0 / cols1, cols0 * 20 - 240));
        return sx + left - camJX;
    }

    /** The editor's rule gives the game's layer pixel at every left edge and width the game draws (176 to 528 game px). */
    @Test
    public void mobileRuleIsTheGames() {
        int[][] stages = {{44, 600}, {48, 680}, {12, 400}, {30, 30}};
        for (int[] st : stages) {
            int cols0 = st[0], cols1 = st[1], lw = cols0 * 20, W = cols1 * 20;
            for (int viewWidth : new int[] {176, 292, 390, 488, 528}) {
                int w = viewWidth * 5 / 4;
                for (int cam = 0; cam + w <= W; cam += 37) {
                    int origin = Backdrop.mobileOriginX(cam, w, lw, W);
                    assertEquals("layer " + cols0 + " of " + cols1 + " cols, " + viewWidth + " wide, left " + cam,
                            gameLayerXAtLeft(cam, viewWidth, cols0, cols1), cam - origin);
                }
            }
        }
    }

    /** Every 240x320 day stage (Mazuri and Chun-Nan 3 too) and the MOBILE style on every 176x220 stage: the 240x320 rule. */
    @Test
    public void mobileStagesAndTheMobileStyleUseTheRule() throws Exception {
        Assume.assumeTrue("both jars needed", haveBoth);
        for (int level : GameVariant.MOBILE.dayStages()) {
            StageDoc d = StageDoc.fromOriginal(GameVariant.MOBILE, level);
            Backdrop b = Backdrop.of(d);
            assertNotNull("240x320 stage " + level, b);
            assertEquals(Backdrop.MOBILE, b.rule);
            assertTrue("repeats across (widescreen), not down", b.wrapX && !b.wrapY);
            checkPlacement(d, b);
        }
        StyleSwitch.setStyle(GameVariant.MOBILE);
        for (int level : GameVariant.CLASSIC.dayStages()) {
            StageDoc d = StageDoc.fromOriginal(GameVariant.CLASSIC, level);
            Backdrop b = Backdrop.of(d);
            assertNotNull("176x220 stage " + level + " in MOBILE", b);
            assertEquals(Backdrop.MOBILE, b.rule);
            int[][] pic = StyleSwitch.backgroundPicture(GameVariant.CLASSIC, d.tileset, GameVariant.MOBILE);
            assertEquals("the 240x320 zone's layer at its own size", pic[0][0], b.width);
            checkPlacement(d, b);
        }
        // CLASSIC style on a 240x320 stage: the 176x220 rule (1:1, repeated); Mazuri has none there: its own
        StyleSwitch.setStyle(GameVariant.CLASSIC);
        for (int level : GameVariant.MOBILE.dayStages()) {
            StageDoc d = StageDoc.fromOriginal(GameVariant.MOBILE, level);
            Backdrop b = Backdrop.of(d);
            assertNotNull(b);
            boolean mazuri = StyleSwitch.zoneTileset(GameVariant.MOBILE, d.tileset, GameVariant.CLASSIC) < 0;
            assertEquals("stage " + level, mazuri ? Backdrop.MOBILE : Backdrop.TILED, b.rule);
        }
    }

    /** The view's backdrop is the game's placement for the part of the view over the stage, as one picture. */
    private static void checkPlacement(StageDoc d, Backdrop b) {
        int W = d.widthTiles() * d.tile, H = d.heightTiles() * d.tile;
        for (int vw : new int[] {200, 660, 1600}) {
            for (int cam = 0; cam + vw <= W; cam += Math.max(1, W / 7)) {
                int[] at = b.place(cam, 0, vw, Math.min(H, 600));
                assertEquals(Backdrop.mobileOriginX(cam, vw, b.width, W), at[0]);
                // one picture: stage pixels next to each other show layer pixels next to each other, across the whole view
                int i0 = b.sourceAt(at, cam, at[1] + 1);
                for (int x = cam + 1; x < cam + vw; x++) {
                    int i = b.sourceAt(at, x, at[1] + 1);
                    assertEquals("stage x " + x + " (view at " + cam + ", " + vw + " wide)", Math.floorMod(i0 % b.width + 1, b.width), i % b.width);
                    i0 = i;
                }
            }
        }
    }

    /**
     * The pieces (no host backdrop) and the hosts' backdrop show the same background in the MOBILE style: the
     * same picture placed for the whole stage, not started again every 240 x 320 screen.
     */
    @Test
    public void piecesShowOnePictureInTheMobileStyle() throws Exception {
        Assume.assumeTrue("both jars needed", haveBoth);
        StyleSwitch.setStyle(GameVariant.MOBILE);
        StageDoc d = StageDoc.fromOriginal(GameVariant.CLASSIC, 0);
        ChunkRenderer r = new ChunkRenderer(64);
        r.showStage = false;
        r.showObjects = false;
        Backdrop b = Backdrop.of(d);
        int W = d.widthTiles() * d.tile, H = d.heightTiles() * d.tile;
        int[] at = b.place(0, 0, W, H);
        Section s = d.sections.get(0);
        int y = s.py() + s.heightPx() / 2, cy = Math.floorDiv(y, ChunkRenderer.SIZE);
        int differ = 0;
        for (int cx = 0; cx < 12; cx++) {
            int[] p = r.piece(d, ChunkRenderer.PICTURE, cx, cy, null);
            for (int x = 0; x < ChunkRenderer.SIZE; x++) {
                int sx = cx * ChunkRenderer.SIZE + x;
                if (d.sectionAt(Math.floorDiv(sx, d.tile), Math.floorDiv(y, d.tile)) == null) continue;
                if (p[x + (y - cy * ChunkRenderer.SIZE) * ChunkRenderer.SIZE] != b.colourAt(at, sx, y)) differ++;
            }
        }
        assertEquals("pixels unlike the one placed picture", 0, differ);
        // and the hosts draw it as a backdrop in the other style too
        r.backdrop = true;
        r.showStage = true;
        assertTrue(r.backdropShown(d));
    }

    /**
     * BACKGROUND SCROLL: PARALLAX (as the game, Entity.stages125BackgroundAt): a 240x320 stage's layer moves down at
     * the rate it moves across, from the jar's place with the camera at the PLAYER START; past the picture its top
     * and bottom rows go on. ORIGINAL (the default) is as before.
     */
    @Test
    public void parallaxFollowsTheOption() throws Exception {
        Assume.assumeTrue("both jars needed", haveBoth);
        for (int level : GameVariant.MOBILE.dayStages()) {
            StageDoc d = StageDoc.fromOriginal(GameVariant.MOBILE, level);
            Backdrop o = Backdrop.of(d);
            long keyOriginal = Backdrop.key(d);
            unleashed.port.GameOptions.backgroundParallax = true;
            Backdrop p = Backdrop.of(d);
            assertTrue("the hosts redraw it", keyOriginal != Backdrop.key(d));
            assertTrue(p.repeatRows);
            assertTrue(!o.repeatRows);
            int W = d.widthTiles() * d.tile, H = d.heightTiles() * d.tile;
            Object[] st = d.starts().get(0);
            int startY = ((Section) st[0]).py() + ((DocObject) st[1]).y;
            int anchor = Math.max(0, Math.min(startY - 160, H - 320));
            int at0 = ChunkRenderer.clampedOffset(anchor, p.height, H, 320);
            for (int cam = 0; cam + 400 <= H; cam += 97) {
                int[] at = p.place(500, cam, 800, 400);
                assertEquals("stage " + level + " camera " + cam, cam - (at0 + (int) Math.floorDiv((long) (cam - anchor) * p.width, W)), at[1]);
                assertEquals("across as ORIGINAL", o.place(500, cam, 800, 400)[0], at[0]);
            }
            // past the picture: its top and bottom rows
            int[] at = p.place(500, 0, 800, 400);
            assertEquals(p.px[(Math.floorMod(510 - at[0], p.width))], p.colourAt(at, 510, at[1] - 50));
            assertEquals(p.px[(Math.floorMod(510 - at[0], p.width)) + (p.height - 1) * p.width], p.colourAt(at, 510, at[1] + p.height + 70));
            unleashed.port.GameOptions.backgroundParallax = false;
        }
    }
}
