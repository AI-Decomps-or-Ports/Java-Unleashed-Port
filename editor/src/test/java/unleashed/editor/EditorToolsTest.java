package unleashed.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.PhysicsRunCheck;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/** The building tools: rings, loops, stamps, ground lines, flip, many objects, extend, launch arcs. */
public class EditorToolsTest {
    static boolean haveJar;

    @BeforeClass
    public static void installJar() throws Exception {
        haveJar = EditorTest.installGameJar();
    }

    /** A blank stage 'cols' wide with solid ground from row 24 down. */
    static Editor flat(int cols) {
        Editor e = new Editor(StageDoc.blank(5, cols, 30));
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.SOLID;
        e.history.begin("floor");
        for (int x = 0; x < cols; x++) for (int y = 24; y < 30; y++) e.paint(x, y);
        e.history.end();
        e.layer = Editor.Layer.STAGE;
        return e;
    }

    /** The path row of the flat floor (the last empty row above it). */
    static final int FLOOR = 24 * 16 - 1;

    static Palettes.ObjectEntry entry(String name) {
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.name.equals(name)) return e;
        throw new AssertionError("no palette entry " + name);
    }

    // ------------------------------------------------------------------ palette

    @Test
    public void everyObjectHasANameAndAGroup() {
        Assume.assumeTrue(haveJar);
        for (Palettes.ObjectEntry e : Palettes.objects()) {
            assertNotNull(e.category);
            assertFalse("weak name " + e.name, e.name.startsWith("KIND ") || e.name.startsWith("ENEMY ") || e.name.startsWith("DECOR "));
        }
        assertEquals(5, Palettes.inCategory(Palettes.Category.ENEMIES).size());
        assertTrue(Palettes.filter("egg fighter").size() >= 1);
        assertTrue(Palettes.filter("enemy").size() >= 5);
        boolean springUp = false;
        for (Palettes.ObjectEntry e : Palettes.filter("spring up")) springUp |= e.name.equals("SPRING UP");
        assertTrue(springUp);
        for (Palettes.ObjectEntry e : Palettes.filter("piranha")) assertEquals(Palettes.Category.ENEMIES, e.category);
        assertEquals(Palettes.objects().size(), Palettes.filter("").size());
    }

    // ------------------------------------------------------------------ rings

    @Test
    public void ringLineArcAndCircleSpacing() {
        List<int[]> line = RingTool.line(0, 0, 240, 0, 24);
        assertEquals(11, line.size());
        for (int i = 1; i < line.size(); i++) assertEquals(24, line.get(i)[0] - line.get(i - 1)[0]);
        List<int[]> arc = RingTool.arc(0, 100, 200, 100, -60, 20);
        assertEquals(0, arc.get(0)[0]);
        assertEquals(200, arc.get(arc.size() - 1)[0]);
        int top = Integer.MAX_VALUE;
        for (int[] p : arc) top = Math.min(top, p[1]);
        assertTrue("arc bows up: " + top, top <= 100 - 55 && top >= 100 - 65);
        for (int i = 1; i < arc.size(); i++) {
            double d = Math.hypot(arc.get(i)[0] - arc.get(i - 1)[0], arc.get(i)[1] - arc.get(i - 1)[1]);
            assertTrue("even spacing " + d, d > 15 && d < 26);
        }
        List<int[]> circle = RingTool.circle(100, 100, 48, 24);
        assertEquals(13, circle.size());
        for (int[] p : circle) assertEquals(48, Math.hypot(p[0] - 100, p[1] - 100), 1.0);
    }

    @Test
    public void ringToolPlacesInOneStep() {
        Assume.assumeTrue(haveJar);
        Editor e = flat(40);
        int steps = e.history.steps();
        int n = e.placeAll(entry("RING"), RingTool.line(40, 300, 280, 300, 24));
        assertEquals(11, n);
        assertEquals(11, e.doc().sections.get(0).objects.size());
        assertEquals(steps + 1, e.history.steps());
        e.history.undo();
        assertEquals(0, e.doc().sections.get(0).objects.size());
    }

    // ------------------------------------------------------------------ loops

    static int switchesIn(Stage st, int x0, int x1) {
        int n = 0;
        for (StageObject o : st.objects()) if (o.kind == Kind.LAYER_SWITCH && o.x >= x0 && o.x <= x1) n++;
        return n;
    }

    @Test
    public void loopToolMakesALoopWithItsSwitchesThatSonicRuns() {
        Assume.assumeTrue(haveJar);
        Editor e = flat(60);
        assertNotNull(e.addPath(PathTools.loop(480, FLOOR, 60, 160)));
        Stage st = DocBuilder.build(e.doc());
        assertEquals("three layer switches", 3, switchesIn(st, 250, 720));
        List<PhysicsRunCheck.LoopResult> runs = PhysicsRunCheck.runLoops(st);
        assertEquals(1, runs.size());
        assertTrue("Sonic runs the loop: " + runs.get(0), runs.get(0).passed);
    }

    @Test
    public void builtInStampsAndTheLoopStampsSwitches() {
        Assume.assumeTrue(haveJar);
        for (int ts = 0; ts < 3; ts++) {
            boolean loop = false, spring = false, boost = false, cp = false;
            for (Stamp s : Stamps.builtIns(ts)) {
                loop |= s.name.startsWith("LOOP");
                spring |= s.name.equals("SPRING CHAIN");
                boost |= s.name.equals("BOOST RING RUN");
                cp |= s.name.equals("CHECKPOINT AREA");
            }
            assertTrue("tileset " + ts + " has a loop stamp", loop);
            assertTrue("tileset " + ts + " has a checkpoint stamp", cp);
            assertTrue("tileset " + ts + " has a spring or boost stamp", spring || boost);
        }
        Editor e = flat(60);
        Stamp loop = Stamps.builtIns(e.doc().tileset).get(0);
        assertTrue(loop.hasTiles());
        assertEquals(1, loop.pathCount());
        // dropped so its floor line lies on the flat floor
        DocPath p = loop.paths().get(0);
        int ty = Math.floorDiv(FLOOR - p.ys[0], 16);
        e.pasteStamp(loop, 10, ty);
        Stage st = DocBuilder.build(e.doc());
        assertEquals(3, switchesIn(st, 0, 60 * 16));
    }

    // ------------------------------------------------------------------ stamps

    @Test
    public void stampSaveAndLoad() throws Exception {
        Assume.assumeTrue(haveJar);
        Editor e = flat(40);
        e.brushTile = Palettes.tiles(e.doc().tileset, 1).get(5).tile;
        e.paint(3, 20);
        e.collisionShape = Shapes.SLOPE_UP;
        e.layer = Editor.Layer.COLLISION;
        e.paint(4, 20);
        e.layer = Editor.Layer.STAGE;
        e.place(entry("RING"), 5 * 16, 20 * 16);
        e.addPath(PathTools.slope(48, 200, 112, 168));
        e.select(2, 10, 8, 21);
        Stamp st = e.stampFromSelection("MY BIT");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Stamps.write(st, out);
        String json = new String(out.toByteArray(), "UTF-8");
        assertTrue(json.contains("unleashed-stamp"));
        Stamp back = Stamps.read(new ByteArrayInputStream(out.toByteArray()));
        assertEquals("MY BIT", back.name);
        assertEquals(st.cols(), back.cols());
        assertEquals(st.rows(), back.rows());
        assertEquals(1, back.objectCount());
        assertEquals(1, back.pathCount());
        for (int y = 0; y < st.rows(); y++) {
            for (int x = 0; x < st.cols(); x++) assertEquals(java.util.Arrays.toString(st.cell(x, y)), java.util.Arrays.toString(back.cell(x, y)));
        }
        // dropped somewhere else: the same things there
        e.clearSelection();
        e.pasteStamp(back, 20, 10);
        Section s = e.doc().sections.get(0);
        assertEquals(s.tile(3, 20), s.tile(21, 20));
        assertEquals(Shapes.SLOPE_UP, s.coll(22, 20));
        assertEquals(2, s.objects.size());
        assertEquals(2, s.paths.size());
        java.io.File dir = java.nio.file.Files.createTempDirectory("stamps").toFile();
        Stamps.save(dir, back);
        assertEquals(1, Stamps.load(dir).size());
        assertTrue(Stamps.delete(dir, back));
    }

    // ------------------------------------------------------------------ ground lines

    @Test
    public void vertexEditing() {
        Assume.assumeTrue(haveJar);
        Editor e = flat(40);
        DocPath p = e.addPath(PathTools.slope(32, 300, 160, 300));
        Section s = e.doc().sections.get(0);
        assertEquals(1, s.paths.size());
        Editor.PathHit hit = e.pathAt(96, 302, 6);
        assertNotNull(hit);
        assertEquals(0, hit.segment);
        int v = e.insertVertex(hit.section, hit.path, hit.segment, 96, 260);
        assertEquals(1, v);
        assertEquals(3, p.points());
        assertEquals(260, p.ys[1]);
        assertEquals(2, p.segFlags.length);
        e.moveVertex(s, p, 1, 100, 250);
        assertEquals(100, p.xs[1]);
        Editor.PathHit vh = e.pathAt(101, 251, 6);
        assertEquals(1, vh.vertex);
        e.deleteVertex(s, p, 1);
        assertEquals(2, p.points());
        assertEquals(1, p.segFlags.length);
        e.history.undo();
        assertEquals(3, p.points());
        assertEquals(100, p.xs[1]);
        e.history.undo();
        e.history.undo();
        assertEquals(2, p.points());
        // a drawn line is ground
        Stage st = DocBuilder.build(e.doc());
        assertTrue(st.collision().solid(96, 305, 0) != 0);
        // deleting a point of a two-point line deletes the line
        e.deleteVertex(s, p, 0);
        assertEquals(0, s.paths.size());
        // a curve is a line of short pieces, left to right
        DocPath c = PathTools.curve(200, 300, 40, 300, 40);
        assertTrue(c.points() >= 9);
        assertEquals(40, c.xs[0]);
        int mid = c.ys[c.points() / 2];
        assertTrue("bows up " + mid, mid < 300 - 30);
    }

    // ------------------------------------------------------------------ flip, many objects, extend

    @Test
    public void flipSelectionMirrorsAndTwiceIsTheSame() throws Exception {
        Assume.assumeTrue(haveJar);
        Editor e = flat(40);
        int tile = Palettes.tiles(e.doc().tileset, 1).get(7).tile;
        e.brushTile = tile;
        e.paint(3, 20);
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.SLOPE_UP;
        e.paint(4, 21);
        e.layer = Editor.Layer.STAGE;
        e.place(entry("SPRING UP-RIGHT"), 4 * 16, 22 * 16);
        e.place(entry("EGG FIGHTER"), 6 * 16, 22 * 16);
        e.addPath(PathTools.slope(40, 330, 96, 300));
        String before = new String(EditorTest.save(e.doc()), "UTF-8");
        e.select(2, 18, 9, 23);
        assertTrue(e.flipSelection());
        Section s = e.doc().sections.get(0);
        // columns 2..9 mirror: x -> 11 - x
        assertEquals(tile, s.tile(8, 20));
        assertEquals(1, s.flip(8, 20) & 1);
        assertEquals(Shapes.SLOPE_DOWN, s.coll(7, 21));
        DocObject sp = null, en = null;
        for (DocObject o : s.objects) {
            if (o.kind == 1) sp = o;
            if (o.kind == 4) en = o;
        }
        assertEquals("up-right became up-left", 19, sp.param(1, 0));
        assertTrue(sp.param(2, 0) < 0);
        assertEquals(1, en.param(0, 0));
        assertEquals(2 * 16 + (8 * 16 - 2 * 16), sp.x);
        DocPath p = s.paths.get(0);
        assertTrue("still left to right", p.xs[0] < p.xs[1]);
        e.select(2, 18, 9, 23);
        e.flipSelection();
        assertEquals(before, new String(EditorTest.save(e.doc()), "UTF-8").replace("\"id\":3", "\"id\":3"));
    }

    @Test
    public void alignAndDistribute() {
        Assume.assumeTrue(haveJar);
        Editor e = flat(40);
        e.snap = 1;
        DocObject a = e.place(entry("RING"), 40, 300), b = e.place(entry("RING"), 90, 320), c = e.place(entry("RING"), 200, 280);
        List<DocObject> all = java.util.Arrays.asList(a, b, c);
        e.align(all, Editor.Align.TOP);
        assertEquals(280, e.stagePos(a)[1]);
        assertEquals(280, e.stagePos(b)[1]);
        e.distribute(all, true);
        assertEquals(120, e.stagePos(b)[0]);
        e.history.undo();
        assertEquals(90, e.stagePos(b)[0]);
        e.togglePicked(a);
        e.togglePicked(c);
        assertEquals(2, e.selectedObjects().size());
        e.picked.clear();
        e.select(0, 0, 8, 23);
        assertEquals(2, e.selectedObjects().size());
    }

    @Test
    public void extendSection() {
        Assume.assumeTrue(haveJar);
        Editor e = flat(40);
        Section first = e.doc().sections.get(0);
        e.addSection(0, true, Sections.Mode.BLANK, 20);
        e.snap = 1;
        e.place(entry("RING"), 100, 300);
        String msg = e.extendSection(first, 10, 15);
        assertTrue(msg, msg.contains("65"));
        Section now = e.doc().sections.get(0);
        assertEquals(65, now.cols);
        assertEquals(0, now.ox);
        assertEquals(65, e.doc().sections.get(1).ox);
        assertEquals("the floor moved with it", Shapes.SOLID, now.coll(10, 25));
        assertEquals(Shapes.EMPTY, now.coll(5, 25));
        assertEquals(100 + 160, e.stagePos(now.objects.get(0))[0]);
        e.history.undo();
        assertEquals(40, e.doc().sections.get(0).cols);
        assertEquals(40, e.doc().sections.get(1).ox);
        e.extendSection(e.doc().sections.get(0), 0, -10);
        assertEquals(30, e.doc().sections.get(0).cols);
        assertEquals(30, e.doc().sections.get(1).ox);
        // an imported original grows by a runway and doesn't shrink
        Editor o = new Editor(StageDoc.fromOriginal(0));
        int n = o.doc().sections.size();
        o.extendSection(o.doc().sections.get(0), 0, 20);
        assertEquals(n + 1, o.doc().sections.size());
        assertTrue(o.extendSection(o.doc().sections.get(0), 0, -5).contains("KEEPS ITS SIZE"));
    }

    // ------------------------------------------------------------------ launch arcs

    @Test
    public void springArcs() {
        Assume.assumeTrue(haveJar);
        Editor e = flat(60);
        e.place(entry("SPRING UP"), 200, FLOOR + 1);
        e.place(entry("SPRING RIGHT"), 400, FLOOR + 1);
        Stage st = DocBuilder.build(e.doc());
        List<Trajectory.Flight> fl = Trajectory.all(st);
        assertEquals(2, fl.size());
        for (Trajectory.Flight f : fl) {
            int top = Integer.MAX_VALUE;
            for (int[] p : f.points) top = Math.min(top, p[1]);
            if (f.fromX == 200) {
                assertTrue("goes up a lot: " + top, top < FLOOR - 100);
                assertEquals(Trajectory.End.LANDED, f.end);
                assertEquals(200, f.last()[0], 24);
            } else {
                assertTrue("goes right: " + f.last()[0], f.last()[0] > 450);
            }
        }
        // a side spring near the end sends Sonic out of the stage
        Editor out = flat(30);
        out.place(entry("SPRING RIGHT"), 400, FLOOR + 1);
        boolean outside = false;
        String ends = "";
        for (Trajectory.Flight f : Trajectory.all(DocBuilder.build(out.doc()))) {
            outside |= f.end == Trajectory.End.OUT_OF_STAGE;
            ends += f.end + " at " + java.util.Arrays.toString(f.last()) + " after " + f.points.size() + "; ";
        }
        assertTrue(ends, outside);
        assertFalse(new Overlays().all(e.doc(), st).isEmpty());
    }

    // ------------------------------------------------------------------ checks

    static Validator.Issue find(Validator.Report r, String text) {
        for (Validator.Issue i : r.issues) if (i.text.contains(text)) return i;
        return null;
    }

    /** A flat stage with a pit from column c0 to c1 (inclusive), start and goal. */
    static Editor pit(int cols, int c0, int c1) {
        Editor e = flat(cols);
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.EMPTY;
        e.history.begin("pit");
        for (int x = c0; x <= c1; x++) for (int y = 24; y < 30; y++) e.paint(x, y);
        e.history.end();
        e.layer = Editor.Layer.STAGE;
        e.place(entry("PLAYER START"), 48, FLOOR + 1);
        e.place(entry("GOAL"), cols * 16 - 80, FLOOR + 1);
        return e;
    }

    @Test
    public void problemsHaveAPlaceAndAHint() {
        Assume.assumeTrue(haveJar);
        Editor e = new Editor(StageDoc.blank(5, 40, 20));
        Validator.Report r = Validator.quick(e.doc());
        assertTrue(find(r, "No PLAYER START").hint.length() > 5);
        assertTrue(find(r, "No GOAL").error);
        // the same object twice on one spot, and one outside the stage
        e.place(entry("RING"), 100, 100);
        e.place(entry("RING"), 100, 100);
        DocObject far = e.place(entry("RING"), 600, 100);
        far.x = 2000;
        r = Validator.quick(e.doc());
        Validator.Issue twice = find(r, "same spot");
        assertNotNull(twice);
        assertEquals(100, twice.x, 8);
        Validator.Issue out = find(r, "outside the stage");
        assertNotNull(out);
        assertTrue(out.hasPlace());
    }

    @Test
    public void gapsAndLaunchersOutOfTheStage() {
        Assume.assumeTrue(haveJar);
        // a pit of 4 tiles: jumped
        Validator.Report small = Validator.deep(pit(80, 30, 33).doc());
        assertNull("" + small.issues, find(small, "no jump crosses"));
        // a pit of 50 tiles (800 px): not even a boosted jump
        Editor big = pit(120, 30, 79);
        Validator.Report r = Validator.deep(big.doc());
        Validator.Issue gap = find(r, "no jump crosses");
        assertNotNull("" + r.issues, gap);
        assertEquals(30 * 16, gap.x, 16);
        // with a spring before it, the gap is meant
        big.place(entry("SPRING UP-RIGHT"), 28 * 16, FLOOR + 1);
        Validator.Report helped = Validator.deep(big.doc());
        assertNull(find(helped, "no jump crosses"));
        // a spring that throws Sonic out of the stage's end
        Editor low = flat(40);
        low.place(entry("PLAYER START"), 48, FLOOR + 1);
        low.place(entry("GOAL"), 300, FLOOR + 1);
        low.place(entry("SPRING RIGHT"), 560, FLOOR + 1);
        Validator.Issue sp = find(Validator.deep(low.doc()), "out of the stage");
        assertNotNull(sp);
        assertEquals(560, sp.x, 8);
        // the original stages have none of these
        for (int level : unleashed.advance.stage.StageLoader.DAY_STAGES) {
            Validator.Report o = Validator.deep(StageDoc.fromOriginal(level));
            assertNull("level " + level + " " + o.issues, find(o, "out of the stage"));
            assertNull("level " + level + " " + o.issues, find(o, "no jump crosses"));
        }
    }

    // ------------------------------------------------------------------ safety, navigation, test-play

    @Test
    public void versionsKeepTwentyAndRestore() throws Exception {
        Assume.assumeTrue(haveJar);
        java.io.File dir = java.nio.file.Files.createTempDirectory("versions").toFile();
        Versions v = new Versions(dir);
        Editor e = flat(30);
        for (int i = 0; i < 25; i++) {
            e.doc().name = "STAGE " + i;
            v.save("my-stage.stage.json", e.doc());
        }
        List<Versions.Version> list = v.list("my-stage.stage.json");
        assertEquals(Versions.KEEP, list.size());
        assertEquals("STAGE 24", Versions.restore(list.get(0)).name);
        assertEquals("STAGE 5", Versions.restore(list.get(list.size() - 1)).name);
        StageDoc copy = Versions.duplicate(e.doc());
        assertEquals("STAGE 24 copy", copy.name);
        assertEquals(e.doc().sections.size(), copy.sections.size());
        java.io.File recent = new java.io.File(dir, "recent.txt");
        for (int i = 0; i < 12; i++) Versions.addRecent(recent, "/stages/s" + i + ".stage.json");
        Versions.addRecent(recent, "/stages/s3.stage.json");
        List<String> r = Versions.recent(recent);
        assertEquals(Versions.RECENT, r.size());
        assertEquals("/stages/s3.stage.json", r.get(0));
    }

    @Test
    public void navigatorAndMinimap() {
        Assume.assumeTrue(haveJar);
        StageDoc d = StageDoc.fromOriginal(0);
        List<Navigator.Target> ts = Navigator.targets(d, Validator.quick(d));
        assertNotNull(Navigator.first(ts, Navigator.Kind.START));
        assertNotNull(Navigator.first(ts, Navigator.Kind.GOAL));
        Navigator.Target c1 = Navigator.next(ts, Navigator.Kind.CHECKPOINT, -1);
        Navigator.Target c2 = Navigator.next(ts, Navigator.Kind.CHECKPOINT, c1.x);
        assertTrue(c2.x > c1.x);
        Minimap m = Minimap.of(d);
        assertEquals(d.widthTiles(), m.width);
        int coloured = 0;
        for (int p : m.px) if (p != Minimap.SKY && p != Minimap.OUTSIDE) coloured++;
        assertTrue(coloured > m.px.length / 10);
    }

    @Test
    public void testPlayRunTrailRestartAndRespawn() throws Exception {
        Assume.assumeTrue(haveJar);
        Editor e = pit(80, 50, 79); // a pit to the stage's right end: falling in kills
        TestPlay.Run run = new TestPlay.Run(e.doc(), 100, FLOOR, false);
        run.session.keyEvent(54, true); // hold right
        for (int i = 0; i < 900 && run.deaths == 0; i++) assertTrue(run.tick());
        assertTrue("fell into the pit", run.deaths >= 1);
        assertTrue(run.trail.size() > 50);
        for (int i = 0; i < 400; i++) run.tick();
        assertTrue("came back and goes on", run.session.status() == unleashed.port.Gameplay.RUNNING);
        run.session.keyEvent(54, false);
        run.restart();
        for (int i = 0; i < 10; i++) run.tick();
        assertEquals(100, run.session.stage().player().x(), 24);
        assertEquals(4, run.overlay().length);
        assertTrue(run.overlay()[0].startsWith("SPEED"));
        int[] cp = TestPlay.checkpointFoot(StageDoc.fromOriginal(0), 0);
        assertNotNull(cp);
    }

    @Test
    public void addingToAnOriginalWritesOnlyTheAdditions() throws Exception {
        Assume.assumeTrue(haveJar);
        Editor e = new Editor(StageDoc.fromOriginal(0));
        e.place(entry("RING"), 300, 120);
        e.placeAll(entry("RING"), RingTool.line(400, 100, 500, 100, 24));
        e.addPath(PathTools.slope(600, 100, 700, 60));
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.SLOPE_UP;
        e.paint(10, 3);
        String json = new String(EditorTest.save(e.doc()), "UTF-8");
        assertTrue(json.contains("\"addObjects\""));
        assertTrue(json.contains("\"addPaths\""));
        assertFalse("the original's objects are not written out", json.contains("\"objects\""));
        assertFalse(json.contains("\"paths\""));
        assertTrue(json.replaceAll("\\s", "").contains("\"version\":2"));
        assertTrue("small: " + json.length(), json.length() < 6000);
        StageDoc back = EditorTest.load(json.getBytes("UTF-8"));
        assertEquals(e.doc().sections.get(0).objects.size(), back.sections.get(0).objects.size());
        assertEquals(e.doc().sections.get(0).paths.size(), back.sections.get(0).paths.size());
        EditorTest.assertSameStage(DocBuilder.build(e.doc()), DocBuilder.build(back));
        // an unchanged original stays version 1
        assertTrue(new String(EditorTest.save(StageDoc.fromOriginal(2)), "UTF-8").replaceAll("\\s", "").contains("\"version\":1"));
    }
}
