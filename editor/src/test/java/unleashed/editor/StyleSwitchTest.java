package unleashed.editor;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.HashSet;
import java.util.Set;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;

/**
 * The CLASSIC / MOBILE style switch with both games' files loaded (the 176x220 jar installed, the
 * 240x320 one beside it, as on the phone). Skipped without both jars.
 */
public class StyleSwitchTest {
    static boolean haveBoth;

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
    }

    @Test
    public void zones() {
        assertEquals(0, StyleSwitch.zoneTileset(GameVariant.CLASSIC, 0, GameVariant.MOBILE));
        assertEquals(1, StyleSwitch.zoneTileset(GameVariant.CLASSIC, 1, GameVariant.MOBILE));
        assertEquals(3, StyleSwitch.zoneTileset(GameVariant.CLASSIC, 2, GameVariant.MOBILE));
        assertEquals(2, StyleSwitch.zoneTileset(GameVariant.MOBILE, 3, GameVariant.CLASSIC));
        assertEquals("Mazuri has no 176x220 tileset", -1, StyleSwitch.zoneTileset(GameVariant.MOBILE, 2, GameVariant.CLASSIC));
    }

    /** Most stage tiles of the three shared zones find a counterpart both ways; Mazuri finds none. */
    @Test
    public void counterparts() {
        Assume.assumeTrue("both jars needed", haveBoth);
        int[][] zones = {{0, 0}, {1, 1}, {2, 3}};
        for (int[] z : zones) {
            int found = 0, all = 0;
            StyleSwitch.Table t = StyleSwitch.table(GameVariant.CLASSIC, z[0], 1, GameVariant.MOBILE);
            StyleSwitch.TileArt a = StyleSwitch.art(GameVariant.CLASSIC, z[0], 1);
            for (int i = 0; i < 255; i++) {
                if (a.px[i] == null) continue;
                all++;
                if (t.to[i] >= 0) found++;
            }
            assertTrue("classic tileset " + z[0] + ": " + found + " of " + all, found * 2 > all);
            StyleSwitch.Table back = StyleSwitch.table(GameVariant.MOBILE, z[1], 1, GameVariant.CLASSIC);
            int f2 = 0;
            for (int v : back.to) if (v >= 0) f2++;
            assertTrue("mobile tileset " + z[1] + " back: " + f2, f2 > 20);
        }
        StyleSwitch.Table mz = StyleSwitch.table(GameVariant.MOBILE, 2, 1, GameVariant.CLASSIC);
        for (int v : mz.to) assertEquals(-1, v);
    }

    /** Nearest-neighbour only: every pixel of a scaled counterpart is a pixel of the source picture (no new colours). */
    @Test
    public void nearestOnly() {
        Assume.assumeTrue("both jars needed", haveBoth);
        StyleSwitch.TileArt m = StyleSwitch.art(GameVariant.MOBILE, 0, 1);
        for (int t = 0; t < 255; t++) {
            if (m.px[t] == null) continue;
            Set<Integer> colours = new HashSet<Integer>();
            for (int v : m.px[t]) colours.add(v);
            for (int flip = 0; flip < 4; flip++) {
                for (int v : StyleSwitch.nearest(m.px[t], m.size, 16, flip)) assertTrue("tile " + t + " has a new colour", colours.contains(v));
            }
        }
    }

    /** The style changes the picture only: the saved file, the built stage and undo are the same in either style. */
    @Test
    public void styleChangesNothingButThePicture() throws Exception {
        Assume.assumeTrue("both jars needed", haveBoth);
        StageDoc d = StageDoc.fromOriginal(GameVariant.CLASSIC, 0);
        Editor e = new Editor(d);
        e.collisionShape = Shapes.SOLID;
        e.layer = Editor.Layer.COLLISION;
        e.paint(10, 5);
        byte[] own = EditorTest.save(d);
        ChunkRenderer r = new ChunkRenderer(64);
        int[] a = r.piece(d, ChunkRenderer.PICTURE, 2, 1, null).clone();
        StyleSwitch.setStyle(GameVariant.MOBILE);
        int[] b = r.piece(d, ChunkRenderer.PICTURE, 2, 1, null).clone();
        assertFalse("the picture changes with the style", java.util.Arrays.equals(a, b));
        assertArrayEquals("the file doesn't", own, EditorTest.save(d));
        e.paint(11, 5);
        e.history.undo();
        assertArrayEquals(own, EditorTest.save(d));
        EditorTest.assertSameStage(DocBuilder.build(d), DocBuilder.build(EditorTest.load(own)));
        StyleSwitch.setStyle(null);
        assertArrayEquals("back to its own style: the same picture", a, r.piece(d, ChunkRenderer.PICTURE, 2, 1, null));
    }

    /** A 240x320 stage in CLASSIC, Mazuri too (no counterpart zone: greyed, its own background): draws, builds and saves. */
    @Test
    public void mobileStagesInClassic() throws Exception {
        Assume.assumeTrue("both jars needed", haveBoth);
        StyleSwitch.setStyle(GameVariant.CLASSIC);
        for (int level : new int[] {0, 8}) {
            StageDoc d = StageDoc.fromOriginal(GameVariant.MOBILE, level);
            ChunkRenderer r = new ChunkRenderer(64);
            for (int cx = 0; cx < 6; cx++) assertNotNull(r.piece(d, ChunkRenderer.PICTURE, cx, 3, null));
            assertNotNull(DocBuilder.build(d));
            assertTrue(new String(EditorTest.save(d), "UTF-8").contains("240x320"));
        }
        // a classic stage right after: its own build is used again
        assertNotNull(DocBuilder.build(StageDoc.fromOriginal(GameVariant.CLASSIC, 5)));
    }

    /** Objects in the other style use the ART toggle's own mapping (unleashed.hdart bindings), both ways. */
    @Test
    public void objectsFollowTheArtBindings() {
        Assume.assumeTrue("both jars needed", haveBoth);
        GameData.select(null);
        int mapped = 0, none = 0;
        for (Palettes.ObjectEntry e : Palettes.objects()) {
            DocObject o = e.template;
            if (o.sprite() < 0) continue;
            int[] l = StyleSwitch.counterpartLook(o, GameVariant.CLASSIC, GameVariant.MOBILE);
            unleashed.hdart.Binding b = unleashed.hdart.HdArt.binding("7", o.sprite());
            int want = b == null || !"7".equals(b.hdPack()) ? unleashed.hdart.Binding.CLASSIC : b.hdAnim(o.anim());
            if (want == unleashed.hdart.Binding.CLASSIC) {
                assertTrue(e.name + ": the ART toggle keeps it Classic, so no counterpart", l == null);
                none++;
                continue;
            }
            if (want == unleashed.hdart.Binding.AUTO) want = o.anim();
            if (l == null) { none++; continue; } // bound to an animation the 240x320 sprite doesn't have
            assertEquals(e.name + " sprite", b.hdEntry(), l[0]);
            assertEquals(e.name + " look", want, l[1]);
            mapped++;
        }
        assertTrue("most Classic parts have a 240x320 picture: " + mapped + " mapped, " + none + " none", mapped > none);
        // and back: a 240x320 part's Classic look maps forward to the same 240x320 look again
        StageDoc.use(GameVariant.MOBILE);
        try {
            int back = 0;
            for (Palettes.ObjectEntry e : Palettes.objects()) {
                DocObject o = e.template;
                int[] l = StyleSwitch.counterpartLook(o, GameVariant.MOBILE, GameVariant.CLASSIC);
                if (l == null || l[0] < 0) continue;
                unleashed.hdart.Binding b = unleashed.hdart.HdArt.binding("7", l[0]);
                int a = b.hdAnim(l[1]);
                assertEquals(e.name + " round trip", o.anim(), a == unleashed.hdart.Binding.AUTO ? l[1] : a);
                assertEquals(e.name + " round trip sprite", o.sprite(), b.hdEntry());
                back++;
            }
            assertTrue("some 240x320 parts have a Classic picture: " + back, back > 10);
        } finally {
            GameData.select(null);
        }
    }
}
