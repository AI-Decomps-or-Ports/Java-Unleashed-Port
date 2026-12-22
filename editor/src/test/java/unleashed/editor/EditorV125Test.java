package unleashed.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.List;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageLoader;

/**
 * The editor core on the 240x320 build's stages (v1.2.5, 20 px tiles). Needs the player's 240x320
 * jar: -Dunleashed.mobileJar, UNLEASHED_MOBILE_JAR or /home/claude/gamefiles/game_240x320_v125.jar;
 * skipped without it.
 */
public class EditorV125Test {
    static boolean haveJar;

    @BeforeClass
    public static void installJar() throws Exception {
        haveJar = installMobileJar();
    }

    /** The other test classes run in the same JVM: put the 176x220 jar back. */
    @AfterClass
    public static void restoreClassicJar() throws Exception {
        EditorTest.installGameJar();
    }

    static boolean installMobileJar() throws Exception {
        String path = System.getProperty("unleashed.mobileJar");
        if (path == null || path.isEmpty()) path = System.getenv("UNLEASHED_MOBILE_JAR");
        if (path == null || path.isEmpty()) path = "/home/claude/gamefiles/game_240x320_v125.jar";
        File jar = new File(path);
        if (!jar.isFile()) return false;
        GameData.installPath(jar);
        return GameVariant.current() == GameVariant.MOBILE;
    }

    @Test
    public void originalStagesRoundTrip() throws Exception {
        Assume.assumeTrue("240x320 jar not available", haveJar);
        for (int level : GameVariant.MOBILE.dayStages()) {
            StageDoc d = StageDoc.fromOriginal(level);
            assertEquals(GameVariant.MOBILE, d.variant);
            assertEquals(20, d.tile);
            assertEquals(20, d.sections.get(0).tile);
            Stage want = StageLoader.load(level);
            assertEquals("level " + level + " width", want.width(), d.widthTiles() * 20);
            EditorTest.assertSameStage(want, DocBuilder.build(d));
            byte[] f = EditorTest.save(d);
            String text = new String(f, "UTF-8");
            assertTrue(text.contains("\"game\": \"240x320\"") || text.contains("\"game\":\"240x320\""));
            StageDoc back = EditorTest.load(f);
            assertEquals(20, back.tile);
            EditorTest.assertSameStage(want, DocBuilder.build(back));
            assertTrue("saving again gives the same file", java.util.Arrays.equals(f, EditorTest.save(back)));
            assertFalse("an unchanged original is saved as its import only", text.contains("\"tiles\"") || text.contains("\"objects\""));
        }
    }

    @Test
    public void palettesOfEveryZone() throws Exception {
        Assume.assumeTrue("240x320 jar not available", haveJar);
        for (int ts = 0; ts < 4; ts++) {
            List<Palettes.TileEntry> tiles = Palettes.tiles(ts, 1);
            assertTrue("tileset " + ts + ": " + tiles.size() + " tiles", tiles.size() > 50);
            int ground = 0;
            for (Palettes.TileEntry e : tiles) if (e.shape != Shapes.EMPTY) ground++;
            assertTrue("tileset " + ts + " has ground tiles (" + ground + ")", ground > 10);
            assertFalse(Palettes.tiles(ts, 0).isEmpty());
        }
        int drawn = 0;
        List<Palettes.ObjectEntry> objs = Palettes.objects();
        for (Palettes.ObjectEntry e : objs) if (Art.look(e.template) != null) drawn++;
        assertTrue("most objects have a 240x320 sprite (" + drawn + " of " + objs.size() + ")", drawn > objs.size() / 2);
    }

    /** Painted shapes on the 20 px grid: a solid cell fills its 20 x 20 px, a platform is a one-way floor along the cell's top. */
    @Test
    public void paintingOnTheTwentyPixelGrid() throws Exception {
        Assume.assumeTrue("240x320 jar not available", haveJar);
        StageDoc d = StageDoc.blank(0, 20, 12);
        assertEquals(20, d.tile);
        Editor e = new Editor(d);
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.SOLID;
        assertTrue(e.paint(3, 8));
        e.collisionShape = Shapes.PLATFORM;
        assertTrue(e.paint(10, 6));
        Stage st = DocBuilder.build(d);
        assertEquals(400, st.width());
        CollisionMap m = st.collision();
        assertTrue("solid cell at its 20 px", m.solid(3 * 20 + 1, 8 * 20 + 1, 0) != CollisionMap.EMPTY);
        assertTrue("solid cell to its far corner", m.solid(3 * 20 + 19, 8 * 20 + 19, 0) != CollisionMap.EMPTY);
        assertEquals("nothing in the next cell", CollisionMap.EMPTY, m.solid(4 * 20 + 2, 8 * 20 + 2, 0));
        boolean top = false;
        for (int y = 6 * 20 - 2; y <= 6 * 20 + 2; y++) top |= m.solid(10 * 20 + 10, y, 0) != CollisionMap.EMPTY;
        assertTrue("the platform's floor is at the cell's top", top);
        // saved and read back: the shapes come back, the file is the same
        byte[] f = EditorTest.save(d);
        StageDoc back = EditorTest.load(f);
        assertEquals(Shapes.PLATFORM, back.sections.get(0).coll(10, 6));
        assertTrue(java.util.Arrays.equals(f, EditorTest.save(back)));
    }

    @Test
    public void builtInStampsAreTwentyPixel() throws Exception {
        Assume.assumeTrue("240x320 jar not available", haveJar);
        for (int ts = 0; ts < 4; ts++) {
            List<Stamp> st = Stamps.builtIns(ts);
            for (Stamp s : st) assertEquals(s.name, 20, s.tile());
        }
        StageDoc d = StageDoc.fromOriginal(0);
        assertNotNull(Minimap.of(d));
        assertEquals(d.widthTiles(), Minimap.of(d).width);
    }

    /** The six day stages are named by the 240x320 jar's own texts (zone and act), as its stage select shows them. */
    @Test
    public void stageNamesFromTheJar() throws Exception {
        Assume.assumeTrue("240x320 jar not available", haveJar);
        String[] want = {"CHUN-NAN ACT 1", "CHUN-NAN ACT 3", "APOTOS ACT 1", "APOTOS ACT 2", "SPAGONIA ACT 1", "MAZURI ACT 1"};
        int[] days = GameVariant.MOBILE.dayStages();
        assertEquals(6, days.length);
        for (int i = 0; i < days.length; i++) {
            String got = StageLoader.load(days[i]).name().toUpperCase(java.util.Locale.ROOT);
            assertEquals("level " + days[i], want[i], got);
            assertEquals(want[i], StageDoc.fromOriginal(days[i]).name.toUpperCase(java.util.Locale.ROOT));
        }
    }

    /** A 240x320 stage's background follows the game: clamped to the layer, never repeated. */
    @Test
    public void backgroundIsClampedNotRepeated() throws Exception {
        assertEquals(0, ChunkRenderer.clampedOffset(0, 960, 13600, 240));
        assertEquals(720, ChunkRenderer.clampedOffset(13360, 960, 13600, 240));
        assertEquals(720, ChunkRenderer.clampedOffset(20000, 960, 13600, 240));
        assertEquals(480, ChunkRenderer.clampedOffset(6800, 960, 13600, 240));
        assertEquals(0, ChunkRenderer.clampedOffset(-50, 960, 13600, 240));
        assertEquals("a layer smaller than the view stays at 0", 0, ChunkRenderer.clampedOffset(500, 200, 13600, 240));
    }

    /** Test-play from the editor into every 240x320 day stage: the real runner from the start, Sonic runs right. */
    @Test
    public void testPlayEveryStage() throws Exception {
        Assume.assumeTrue("240x320 jar not available", haveJar);
        testPlayAll(); // the 240x320 jar alone: no HUD sprite, the numbers only
        File classic = new File("/home/claude/gamefiles/game.jar");
        String cp = System.getProperty("unleashed.gameJar");
        if (cp != null && !cp.isEmpty()) classic = new File(cp);
        if (classic.isFile()) {
            GameData.installAlternatePath(classic); // with the 176x220 files too (the phone): their HUD
            try {
                testPlayAll();
            } finally {
                GameData.installAlternate(null);
            }
        }
    }

    private void testPlayAll() throws Exception {
        for (int level : GameVariant.MOBILE.dayStages()) {
            StageDoc d = StageDoc.fromOriginal(level);
            Object[] st = d.starts().get(0);
            Section sec = (Section) st[0];
            DocObject o = (DocObject) st[1];
            TestPlay.Run run = new TestPlay.Run(d, sec.px() + o.x, sec.py() + o.y, false);
            int x0 = run.session.stage().player().x();
            run.session.keyEvent(54, true); // 6: run right
            for (int i = 0; i < 90; i++) run.tick();
            assertTrue("level " + level + ": Sonic ran right from " + x0, run.session.stage().player().x() > x0 + 20);
            javax.microedition.lcdui.Image img = javax.microedition.lcdui.Image.createImage(352, 220);
            run.session.draw(img.getGraphics(), 352, 220, 256);
        }
    }

    /** Every kind of the six stages (docs/OBJECTS-V125.md) can be placed, by its own name; what makes nothing isn't offered. */
    @Test
    public void everyKindIsPlaceable() throws Exception {
        Assume.assumeTrue("240x320 jar not available", haveJar);
        java.util.Set<Integer> kinds = new java.util.TreeSet<Integer>();
        for (Palettes.ObjectEntry e : Palettes.objects()) {
            kinds.add(e.template.kind);
            assertFalse(e.name, e.name.startsWith("KIND ") || e.name.startsWith("DECOR "));
            assertFalse(e.name, Palettes.makesNothing(GameVariant.MOBILE, 0, e.template));
            assertTrue(e.name, Palettes.paramNames(e.template).length > 0);
        }
        for (int k : new int[] {0, 1, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 15, 16, 18, 22, 23, 26, 27, 28, 31, 32, 33, 36, 37, 102, 105, 106, 107, 108, 109}) {
            assertTrue("kind " + k + " placeable: " + kinds, kinds.contains(k));
        }
        assertFalse("Apotos 1's Werehog-only kinds are not offered", kinds.contains(38) || kinds.contains(39));
        assertTrue(Palettes.filter("umbrella").size() > 0);
        assertTrue(Palettes.filter("breakable").size() > 0);
    }

    /**
     * A .uastage of every 240x320 day stage writes (the level tasks from the build's own entry 8, the tubes and
     * triggers on the 20 px grid), with the 3D objects' pictures: Chun-Nan 3's pillar (kind 107) and Mazuri 1's
     * column (kind 108) in SPRA.
     */
    @Test
    public void uastageOfEveryStage() throws Exception {
        Assume.assumeTrue("240x320 jar not available", haveJar);
        for (int level : GameVariant.MOBILE.dayStages()) {
            byte[] f = UaStageFile.ofLevel(level, -1);
            java.util.Map<String, byte[]> c = UaStageFileTest.chunks(f);
            assertTrue("level " + level + " has its chunks", c.containsKey("INFO") && c.containsKey("SPRA") && c.containsKey("ETIL") && c.containsKey("SPRR"));
            java.util.Set<Integer> kinds = new java.util.HashSet<Integer>();
            java.nio.ByteBuffer b = java.nio.ByteBuffer.wrap(c.get("SPRA")).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            int n = b.getInt();
            for (int i = 0; i < n; i++) {
                kinds.add((int) b.getShort());
                b.getShort();
                int frames = b.getShort() & 0xFFFF;
                for (int k = 0; k < frames; k++) {
                    int w = b.getShort() & 0xFFFF, h = b.getShort() & 0xFFFF;
                    b.position(b.position() + 6 + w * h);
                }
            }
            assertEquals("level " + level + ": SPRA read to its end", c.get("SPRA").length, b.position());
            if (level == 2) assertTrue("Chun-Nan 3 has the 3D pillar's pictures: " + kinds, kinds.contains(107));
            if (level == 8) assertTrue("Mazuri 1 has the column's pictures: " + kinds, kinds.contains(108));
        }
    }
}
