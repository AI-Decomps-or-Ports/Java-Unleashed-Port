package unleashed.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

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

/**
 * The style switch draws every part whole: a part drawn with the other build's sprite (the 240x320
 * Sonic is taller than the 176x220 one, and some looks carry an offset) is in every 128 px piece its
 * picture reaches, not only in the pieces its own build's sprite would reach (the owner's report: "Sonic's
 * head gets cut off" in MOBILE style, at a piece's top edge). Skipped without both jars.
 */
public class StyleSwitchDrawingTest {
    private static boolean haveBoth;
    private static final int SKY = 0xFF0E1A40;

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
    }

    /** A stage with all its parts taken away (the ground stays), and a place in it well inside a section. */
    private static StageDoc emptied(GameVariant v, int level) {
        StageDoc d = StageDoc.fromOriginal(v, level);
        for (Section s : d.sections) s.objects.clear();
        return d;
    }

    /** The stage's pixels [x0, x0 + w) x [y0, y0 + h) as the editor's pieces show them. */
    private static int[] stitched(ChunkRenderer r, StageDoc d, int x0, int y0, int w, int h) {
        int[] out = new int[w * h];
        int S = ChunkRenderer.SIZE;
        for (int cy = Math.floorDiv(y0, S); cy <= Math.floorDiv(y0 + h - 1, S); cy++) {
            for (int cx = Math.floorDiv(x0, S); cx <= Math.floorDiv(x0 + w - 1, S); cx++) {
                int[] p = r.piece(d, ChunkRenderer.PICTURE, cx, cy, null);
                for (int y = Math.max(y0, cy * S); y < Math.min(y0 + h, cy * S + S); y++) {
                    for (int x = Math.max(x0, cx * S); x < Math.min(x0 + w, cx * S + S); x++) {
                        out[(x - x0) + (y - y0) * w] = p[(x - cx * S) + (y - cy * S) * S];
                    }
                }
            }
        }
        return out;
    }

    /** The part alone, drawn in the editor's style on the sky colour into a big picture (nothing can clip it). */
    private static int[] alone(DocObject o, int baseX, int baseY, int w, int h) {
        Image img = Image.createImage(w, h);
        Graphics g = img.getGraphics();
        g.setColor(SKY & 0xFFFFFF);
        g.fillRect(0, 0, w, h);
        Art.paintObjectStyled(g, o, baseX, baseY);
        int[] px = new int[w * h];
        img.getRGB(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < px.length; i++) px[i] |= 0xFF000000;
        return px;
    }

    /**
     * Each part of the palette placed just under a piece's top edge and just right of its left edge (and
     * elsewhere in the piece): every pixel of its picture, drawn alone, is in the pieces. Returns how many
     * parts were checked.
     */
    private static int checkWhole(GameVariant stage, int level, GameVariant style, String only) {
        StageDoc.use(stage);
        StyleSwitch.setStyle(style);
        StageDoc d = emptied(stage, level);
        Section s = d.sections.get(0);
        int S = ChunkRenderer.SIZE, R = 160;
        // a piece corner well inside the section
        int bx = s.px() + Math.max(2 * S, (s.widthPx() / 2) / S * S), by = s.py() + Math.max(2 * S, (s.heightPx() / 2) / S * S);
        assertTrue("the section is big enough", bx + 2 * S < s.px() + s.widthPx() && by + 2 * S < s.py() + s.heightPx());
        int checked = 0;
        for (Palettes.ObjectEntry e : Palettes.objects()) {
            if (only != null && !e.name.equals(only)) continue;
            if (Art.look(e.template) == null || e.template.region() != null) continue;
            for (int[] at : new int[][] {{6, 6}, {S / 2, 4}, {S / 2, 30}, {S - 6, S / 2}, {6, S / 2}, {S / 2, S - 2}}) {
                ChunkRenderer r = new ChunkRenderer(64);
                r.showBackground = false;
                r.showStage = false;
                s.objects.clear();
                DocObject o = e.at(bx + at[0] - s.px(), by + at[1] - s.py());
                s.objects.add(o);
                int x0 = bx + at[0] - R, y0 = by + at[1] - R, w = 2 * R, h = 2 * R;
                int[] want = alone(o, R, R, w, h);
                int[] got = stitched(r, d, x0, y0, w, h);
                int missing = 0, first = -1;
                for (int i = 0; i < want.length; i++) {
                    if (want[i] == SKY) continue;
                    if (got[i] != want[i]) {
                        missing++;
                        if (first < 0) first = i;
                    }
                }
                assertEquals(stage + " stage in " + style + " style: " + e.name + " at piece offset (" + at[0] + ", " + at[1] + ") lost pixels"
                        + (first < 0 ? "" : ", first at (" + (first % w - R) + ", " + (first / w - R) + ") from its base"), 0, missing);
            }
            checked++;
        }
        return checked;
    }

    /** The owner's report: the player start (Sonic) in MOBILE style on a 176x220 stage is whole. */
    @Test
    public void sonicIsWholeInMobileStyle() {
        Assume.assumeTrue("both jars needed", haveBoth);
        assertEquals(1, checkWhole(GameVariant.CLASSIC, 0, GameVariant.MOBILE, "PLAYER START"));
    }

    /** Every part with a picture, both ways (176x220 stage in MOBILE, 240x320 stage in CLASSIC), and in its own style. */
    @Test
    public void everyPartIsWholeInEitherStyle() {
        Assume.assumeTrue("both jars needed", haveBoth);
        assertTrue(checkWhole(GameVariant.CLASSIC, 0, GameVariant.MOBILE, null) > 20);
        assertTrue(checkWhole(GameVariant.MOBILE, 0, GameVariant.CLASSIC, null) > 20);
        assertTrue(checkWhole(GameVariant.CLASSIC, 0, null, null) > 20);
        assertTrue(checkWhole(GameVariant.MOBILE, 0, null, null) > 20);
    }

    /** The drawn box (thumbnails, ghosts, the selection box) holds the whole picture in the style shown. */
    @Test
    public void drawnBoundsHoldThePicture() {
        Assume.assumeTrue("both jars needed", haveBoth);
        for (GameVariant[] p : new GameVariant[][] {{GameVariant.CLASSIC, GameVariant.MOBILE}, {GameVariant.MOBILE, GameVariant.CLASSIC},
                {GameVariant.CLASSIC, null}, {GameVariant.MOBILE, null}}) {
            StageDoc.use(p[0]);
            StyleSwitch.setStyle(p[1]);
            int R = 200;
            for (Palettes.ObjectEntry e : Palettes.objects()) {
                DocObject o = e.template;
                if (Art.look(o) == null || o.region() != null) continue;
                int[] b = Art.drawnBounds(o);
                int[] px = alone(o, R, R, 2 * R, 2 * R);
                for (int i = 0; i < px.length; i++) {
                    if (px[i] == SKY) continue;
                    int x = i % (2 * R) - R, y = i / (2 * R) - R;
                    assertTrue(p[0] + " stage, style " + p[1] + ": " + e.name + " pixel (" + x + ", " + y + ") outside its drawn box "
                            + java.util.Arrays.toString(b), x >= b[0] && x <= b[2] && y >= b[1] && y <= b[3]);
                }
            }
        }
    }
}
