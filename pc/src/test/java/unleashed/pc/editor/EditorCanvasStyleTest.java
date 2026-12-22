package unleashed.pc.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;
import unleashed.editor.Art;
import unleashed.editor.Backdrop;
import unleashed.editor.DocObject;
import unleashed.editor.Editor;
import unleashed.editor.Palettes;
import unleashed.editor.Section;
import unleashed.editor.StageDoc;
import unleashed.editor.StyleSwitch;

/**
 * The PC editor's view in the other style, painted headless at zoom 1: Sonic (the player start) is drawn
 * whole in MOBILE style wherever he stands against the 128 px pieces (the owner's report: his head was cut
 * off), and the background is the one backdrop placed by the game's rule (it was drawn one 240 x 320 screen
 * at a time, repeating the picture). Needs the player's jars (-Dunleashed.gameJar, -Dunleashed.mobileJar);
 * skipped without them.
 */
public class EditorCanvasStyleTest {
    private static boolean haveBoth;
    private static final int SKY = 0xFF0E1A40;

    @BeforeClass
    public static void install() throws Exception {
        System.setProperty("java.awt.headless", "true");
        File classic = new File(System.getProperty("unleashed.gameJar", "/home/claude/gamefiles/game.jar"));
        File mobile = new File(System.getProperty("unleashed.mobileJar", "/home/claude/gamefiles/game_240x320_v125.jar"));
        haveBoth = classic.isFile() && mobile.isFile();
        if (haveBoth) {
            GameData.installPath(classic);
            GameData.installAlternatePath(mobile);
        }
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
    }

    private static Palettes.ObjectEntry entry(String name) {
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.name.equals(name)) return e;
        throw new AssertionError(name);
    }

    /** The canvas at zoom 1 with its view's top-left at stage (vx, vy), without the overlays. */
    private static BufferedImage paint(Editor ed, int vx, int vy, int w, int h) {
        EditorCanvas c = new EditorCanvas(ed);
        c.setSize(w, h);
        c.zoomIndex = 3;
        assertEquals(1.0, c.zoom(), 0);
        c.viewX = vx;
        c.viewY = vy;
        c.showGrid = c.showRegions = c.showBehaviour = c.showRuler = c.showTrail = false;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        c.paint(g);
        g.dispose();
        return img;
    }

    @Test
    public void sonicIsWholeInMobileStyle() {
        Assume.assumeTrue("both jars needed", haveBoth);
        StageDoc d = StageDoc.fromOriginal(GameVariant.CLASSIC, 0);
        for (Section s : d.sections) s.objects.clear();
        Editor ed = new Editor(d);
        StyleSwitch.setStyle(GameVariant.MOBILE);
        Section s = d.sections.get(0);
        int bx = s.px() + 4 * 128, by = s.py() + 3 * 128;
        for (int dy = 1; dy < 64; dy += 3) { // feet dy px under a piece's top (the cut showed at 30-39)
            s.objects.clear();
            DocObject o = entry("PLAYER START").at(bx + 40 - s.px(), by + dy - s.py());
            s.objects.add(o);
            int R = 120;
            BufferedImage img = paint(ed, bx + 40 - R, by + dy - R, 2 * R, 2 * R);
            Image alone = Image.createImage(2 * R, 2 * R);
            Graphics g = alone.getGraphics();
            g.setColor(SKY & 0xFFFFFF);
            g.fillRect(0, 0, 2 * R, 2 * R);
            assertTrue(Art.paintObjectStyled(g, o, R, R));
            int[] want = new int[4 * R * R];
            alone.getRGB(want, 0, 2 * R, 0, 0, 2 * R, 2 * R);
            int sonic = 0, lost = 0;
            for (int i = 0; i < want.length; i++) {
                int v = want[i] | 0xFF000000;
                if (v == SKY) continue;
                sonic++;
                if ((img.getRGB(i % (2 * R), i / (2 * R)) | 0xFF000000) != v) lost++;
            }
            assertTrue("Sonic drawn", sonic > 100);
            assertEquals("Sonic's pixels lost with his base " + dy + " px under a piece's top", 0, lost);
        }
    }

    @Test
    public void mobileStyleBackgroundIsOnePlacedPicture() {
        Assume.assumeTrue("both jars needed", haveBoth);
        StageDoc d = StageDoc.fromOriginal(GameVariant.CLASSIC, 0);
        Editor ed = new Editor(d);
        StyleSwitch.setStyle(GameVariant.MOBILE);
        Backdrop b = Backdrop.of(d);
        assertEquals(Backdrop.MOBILE, b.rule);
        Section s = d.sections.get(0);
        int vx = s.px() + 600, vy = s.py(), w = 960, h = 160;
        BufferedImage img = paint(ed, vx, vy, w, h);
        int[] at = b.place(vx, vy, w, h);
        // where the pieces leave their sky see-through, the canvas shows the backdrop placed by the game's rule
        unleashed.editor.ChunkRenderer r = new unleashed.editor.ChunkRenderer(64);
        r.backdrop = true;
        int same = 0, all = 0;
        for (int y = 7; y < h - 4; y += 7) { // off the section's outline at the stage's top
            for (int x = 0; x < w; x++) {
                int sx = vx + x, sy = vy + y, S = unleashed.editor.ChunkRenderer.SIZE;
                int[] p = r.piece(d, unleashed.editor.ChunkRenderer.PICTURE, Math.floorDiv(sx, S), Math.floorDiv(sy, S), null);
                if ((p[Math.floorMod(sx, S) + Math.floorMod(sy, S) * S] >>> 24) != 0) continue; // a tile or a part there
                all++;
                if ((img.getRGB(x, y) | 0xFF000000) == b.colourAt(at, sx, sy)) same++;
            }
        }
        assertTrue("sky in the view: " + all, all > 1000);
        assertEquals("the see-through sky shows the backdrop placed by the game's rule", all, same);
    }
}
