package unleashed.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.List;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.game.AdvanceSession;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageLoader;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * The editor core on the original stages (needs the player's game jar: -Dunleashed.gameJar,
 * UNLEASHED_GAME_JAR or /home/claude/gamefiles/game.jar; skipped without it).
 */
public class EditorTest {
    static boolean haveJar;

    @BeforeClass
    public static void installJar() throws Exception {
        haveJar = installGameJar();
    }

    static boolean installGameJar() throws Exception {
        String path = System.getProperty("unleashed.gameJar");
        if (path == null || path.isEmpty()) path = System.getenv("UNLEASHED_GAME_JAR");
        if (path == null || path.isEmpty()) path = "/home/claude/gamefiles/game.jar";
        File jar = new File(path);
        boolean have = jar.isFile() || jar.isDirectory();
        if (have) GameData.installPath(jar);
        return have;
    }

    static byte[] save(StageDoc d) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        DocFormat.write(d, o);
        return o.toByteArray();
    }

    static StageDoc load(byte[] b) throws Exception {
        return DocFormat.read(new ByteArrayInputStream(b));
    }

    static void assertSameStage(Stage want, Stage got) {
        assertEquals(want.width(), got.width());
        assertEquals(want.height(), got.height());
        CollisionMap a = want.collision(), b = got.collision();
        for (int layer = 0; layer < 2; layer++) {
            for (int y = 0; y < want.height(); y++) {
                for (int x = 0; x < want.width(); x++) {
                    if (a.solid(x, y, layer) != b.solid(x, y, layer)) {
                        throw new AssertionError("collision differs at " + x + "," + y + " layer " + layer);
                    }
                }
            }
        }
        List<StageObject> wo = want.objects(), go = got.objects();
        assertEquals("objects", wo.size(), go.size());
        for (int i = 0; i < wo.size(); i++) {
            StageObject p = wo.get(i), q = go.get(i);
            String what = "object " + i + " " + p;
            assertEquals(what, p.kind, q.kind);
            assertEquals(what, p.x, q.x);
            assertEquals(what, p.y, q.y);
            assertEquals(what, java.util.Arrays.toString(p.params), java.util.Arrays.toString(q.params));
            assertEquals(what, p.originalKind, q.originalKind);
            assertEquals(what, p.originalType, q.originalType);
            assertEquals(what, p.originalAnim, q.originalAnim);
            assertEquals(what, p.originalFlip, q.originalFlip);
            assertEquals(what, p.boxX + "," + p.boxY + "," + p.boxW + "," + p.boxH, q.boxX + "," + q.boxY + "," + q.boxW + "," + q.boxH);
        }
        assertEquals(want.scriptedPaths().size(), got.scriptedPaths().size());
        assertEquals(want.groundPaths().size(), got.groundPaths().size());
    }

    /** An original stage opened as a document and built back is the same stage the loader makes. */
    @Test
    public void originalStagesRoundTrip() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        for (int level : StageLoader.DAY_STAGES) {
            StageDoc d = StageDoc.fromOriginal(level);
            assertEquals(1, d.sections.size());
            Stage want = StageLoader.load(level);
            assertSameStage(want, DocBuilder.build(d));
            // and through a file
            byte[] f = save(d);
            StageDoc back = load(f);
            assertSameStage(want, DocBuilder.build(back));
            assertTrue("saving again gives the same file", java.util.Arrays.equals(f, save(back)));
            String text = new String(f, "UTF-8");
            assertFalse("an unchanged original is saved as its import only", text.contains("\"tiles\"") || text.contains("\"objects\"") || text.contains("\"paths\""));
            assertTrue(text.contains("\"import\""));
        }
    }

    @Test
    public void palettes() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        for (int ts = 0; ts < 3; ts++) {
            List<Palettes.TileEntry> tiles = Palettes.tiles(ts, 1);
            assertTrue(tiles.size() > 50);
            int ground = 0;
            for (Palettes.TileEntry e : tiles) if (e.shape != Shapes.EMPTY) ground++;
            assertTrue("tileset " + ts + " has ground tiles", ground > 10);
            assertFalse(Palettes.tiles(ts, 0).isEmpty());
        }
        List<Palettes.ObjectEntry> objs = Palettes.objects();
        java.util.Set<Kind> kinds = java.util.EnumSet.noneOf(Kind.class);
        for (Palettes.ObjectEntry e : objs) kinds.add(e.template.type());
        for (Kind k : new Kind[] {Kind.PLAYER_START, Kind.RING, Kind.SPRING, Kind.DASH_PANEL, Kind.BOOST_RING, Kind.ITEM_BOX,
                Kind.ENEMY, Kind.CHECKPOINT, Kind.GOAL, Kind.LAYER_SWITCH, Kind.HAZARD, Kind.PLATFORM, Kind.DECORATION, Kind.OTHER}) {
            // the LAYER SWITCH part is the Advance side's (the Java game has no such record): offered only with it
            if (k == Kind.LAYER_SWITCH) assertEquals("palette has " + k, EditorFeatures.ADVANCE, kinds.contains(k));
            else assertTrue("palette has " + k, kinds.contains(k));
        }
        int drawn = 0;
        for (Palettes.ObjectEntry e : objs) if (Art.look(e.template) != null) drawn++;
        assertTrue("most objects have their original sprite (" + drawn + " of " + objs.size() + ")", drawn > objs.size() / 2);
    }

    /** Painting a tile brings its ground: a learned slope tile becomes ground in the built stage. */
    @Test
    public void paintingBringsGround() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        StageDoc d = StageDoc.blank(5, 20, 12);
        Editor e = new Editor(d);
        TileShapes shapes = TileShapes.of(d.tileset);
        int slope = -1, solid = -1;
        for (Palettes.TileEntry t : Palettes.tiles(d.tileset, 1)) {
            if (slope < 0 && t.shape == Shapes.TILE && t.uses > 4) slope = t.tile;
            if (solid < 0 && t.shape == Shapes.SOLID && t.uses > 4) solid = t.tile;
        }
        assertTrue(slope >= 0 && solid >= 0);
        e.brushTile = solid;
        for (int x = 0; x < 20; x++) e.paint(x, 10);
        e.brushTile = slope;
        e.paint(5, 9);
        Stage s = DocBuilder.build(d);
        assertEquals(CollisionMap.SOLID, s.collision().solid(3 * 16 + 8, 10 * 16 + 8, 0));
        int got = 0;
        for (int py = 0; py < 16; py++) {
            for (int px = 0; px < 16; px++) {
                if (s.collision().solid(5 * 16 + px, 9 * 16 + py, 0) != CollisionMap.EMPTY) got++;
            }
        }
        assertTrue("the slope tile brought its ground (" + shapes.pieces(slope, 0).length + " pieces)", got > 20);
        // a drawn slope shape on the collision layer
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.SLOPE_UP;
        e.paint(8, 9);
        s = DocBuilder.build(d);
        assertEquals(CollisionMap.EMPTY, s.collision().solid(8 * 16 + 1, 9 * 16 + 2, 0));
        assertTrue(s.collision().solid(8 * 16 + 14, 9 * 16 + 2, 0) != CollisionMap.EMPTY);
        // saved as code 0 plus a ground path, and painted again when read back
        String text = new String(save(d), "UTF-8");
        assertTrue(text.contains("editorShapes"));
        assertTrue(text.contains("" + DocPath.GENERATED_ID));
        StageDoc back = load(save(d));
        assertEquals(Shapes.SLOPE_UP, back.sections.get(0).coll(8, 9));
        assertEquals(Shapes.TILE, back.sections.get(0).coll(5, 9));
        assertTrue("generated paths are not kept as the section's own", back.sections.get(0).paths.isEmpty());
        assertSameStage(s, DocBuilder.build(back));
    }

    @Test
    public void undoRedoEverything() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        StageDoc d = StageDoc.fromOriginal(0);
        Editor e = new Editor(d);
        byte[] start = save(d);
        e.brushTile = 3;
        e.history.begin("stroke");
        for (int x = 10; x < 20; x++) e.paint(x, 20);
        e.history.end();
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.PLATFORM;
        e.fill(40, 3);
        e.layer = Editor.Layer.BACKGROUND;
        e.brushTile = 2;
        e.paint(3, 3);
        e.layer = Editor.Layer.STAGE;
        Palettes.ObjectEntry ring = null;
        for (Palettes.ObjectEntry o : Palettes.objects()) if (o.template.type() == Kind.RING) ring = o;
        DocObject r = e.place(ring, 300, 400);
        assertNotNull(r);
        e.move(r, 40, -16);
        e.setParam(r, 0, 5);
        e.select(100, 10, 130, 30);
        e.copy();
        e.paste(150, 5);
        e.moveSelection(2, 1);
        e.select(60, 0, 80, 34);
        e.deleteSelection();
        Section added = e.addSection(0, true, Sections.Mode.RUNWAY, 40);
        e.addSection(0, false, Sections.Mode.COPY, 0);
        e.nudgeSection(added, 2);
        byte[] end = save(d);
        assertFalse(java.util.Arrays.equals(start, end));
        int steps = e.history.steps();
        for (int i = 0; i < steps; i++) assertTrue(e.history.undo());
        assertFalse(e.history.canUndo());
        assertTrue("undo all gives the original back", java.util.Arrays.equals(start, save(d)));
        while (e.history.redo()) { /* all */ }
        assertTrue("redo all gives the edits back", java.util.Arrays.equals(end, save(d)));
    }

    /** A runway section after Spagonia 1 (it runs right): its floor meets the stage's floor, and the stage still plays. */
    @Test
    public void joinSections() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        StageDoc d = StageDoc.fromOriginal(5);
        Editor e = new Editor(d);
        Section first = d.sections.get(0);
        int seamFloor = Sections.floorY(d, first, true);
        assertTrue(seamFloor > 0);
        Section run = e.addSection(0, true, Sections.Mode.RUNWAY, 30);
        assertEquals(2, d.sections.size());
        assertEquals(first.ox + first.cols, run.ox);
        int newFloor = Sections.floorY(d, run, false);
        assertEquals("floors meet at the seam", first.py() + seamFloor, run.py() + newFloor);
        Section copy = e.addSection(1, true, Sections.Mode.COPY, 0);
        assertEquals(3, d.sections.size());
        assertEquals(run.ox + run.cols, copy.ox);
        int sg = 0;
        for (DocObject o : copy.objects) if (o.isStart() || o.isGoal()) sg++;
        assertEquals("the copy has no start or goal", 0, sg);
        Validator.Report q = Validator.quick(d);
        assertTrue(q.issues.toString(), q.ok());
        Stage s = DocBuilder.build(d);
        assertEquals((first.cols + run.cols + copy.cols) * 16, s.width());
        // the runway is ground the walker can stand on
        assertEquals(CollisionMap.EMPTY, s.collision().solid(run.px() + 40, run.py() + newFloor - 1, 0));
        assertTrue(s.collision().solid(run.px() + 40, run.py() + newFloor, 0) != CollisionMap.EMPTY);
        // a copy of the imported original is the same import again (the file stays free of the level's data)
        Section again = e.addSection(0, false, Sections.Mode.COPY, 0);
        assertTrue(again.imported != null);
        String text = new String(save(d), "UTF-8");
        assertFalse(text.contains("\"objects\": [\n        {\"kind\": 6"));
        assertEquals(4, d.sections.size());
    }


    @Test
    public void validation() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        StageDoc d = StageDoc.fromOriginal(0);
        Validator.Report r = Validator.deep(d);
        assertTrue(r.issues.toString(), r.ok());
        assertTrue("walker reaches the goal of the original", r.goalReached);
        assertTrue(r.sectionReached[0]);
        assertTrue("tiles " + r.tiles8, r.tiles8 > 100 && r.tiles8 <= Validator.MAX_TILES);
        assertTrue("shapes " + r.shapes8, r.shapes8 > 50);
        StageDoc blank = StageDoc.blank(0, 10, 10);
        Validator.Report b = Validator.quick(blank);
        assertEquals(2, b.errors()); // no start, no goal
    }

    /** Test-play runs the real Advance runner on the document from a chosen point. */
    @Test
    public void testPlayFromAPoint() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        StageDoc d = StageDoc.fromOriginal(5);
        AdvanceSession s = TestPlay.start(d, 600, 300, false);
        int x0 = s.stage().player().x();
        assertTrue(Math.abs(x0 - 600) <= 2);
        s.keyEvent(54, true); // 6: run right
        for (int i = 0; i < 120; i++) s.tick();
        assertTrue("moved right", s.stage().player().x() > x0 + 20);
        javax.microedition.lcdui.Image img = javax.microedition.lcdui.Image.createImage(352, 220);
        s.draw(img.getGraphics(), 352, 220, 256);
    }
}
