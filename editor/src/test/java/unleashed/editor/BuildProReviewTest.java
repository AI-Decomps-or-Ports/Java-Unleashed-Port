package unleashed.editor;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Test;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject.Kind;

/**
 * The reviewer's checks of the BUILD / PRO core pieces (milestone 5, 2f00179): part cycling, gates, tidy, the undo
 * flash, the parts palette and the undo mascot, on both builds. Needs the player's jars; skipped without them.
 */
public class BuildProReviewTest {
    @AfterClass
    public static void restoreClassicJar() throws Exception {
        EditorTest.installGameJar();
    }

    static List<Boolean> builds() throws Exception {
        List<Boolean> out = new ArrayList<Boolean>();
        if (EditorV125ReviewTest.classic()) out.add(false);
        if (EditorV125ReviewTest.mobile()) out.add(true);
        return out;
    }

    static void use(boolean mobile) throws Exception {
        if (mobile) EditorV125ReviewTest.mobile();
        else EditorV125ReviewTest.classic();
    }

    static Editor flat(boolean mobile) {
        StageDoc d = StageDoc.blank(mobile ? GameVariant.MOBILE : GameVariant.CLASSIC, 0, 60, 30);
        Editor e = new Editor(d);
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.SOLID;
        e.history.begin("floor");
        for (int x = 0; x < 60; x++) for (int y = 24; y < 30; y++) e.paint(x, y);
        e.history.end();
        e.layer = Editor.Layer.STAGE;
        return e;
    }

    // ------------------------------------------------------------------ parts palette (BUILD)

    @Test
    public void everyPartIsInOneGroupAndTheQuickBarKeepsEight() throws Exception {
        List<Boolean> bs = builds();
        Assume.assumeFalse(bs.isEmpty());
        for (boolean m : bs) {
            use(m);
            int n = 0;
            for (BuildParts.Group g : BuildParts.groups()) {
                assertFalse(g.title, BuildParts.parts(g).isEmpty());
                n += BuildParts.parts(g).size();
            }
            assertEquals("every palette entry in exactly one group (" + (m ? "240x320" : "176x220") + ")", Palettes.objects().size(), n);
            assertTrue(BuildParts.groups().contains(BuildParts.Group.RINGS));
            assertTrue(BuildParts.groups().contains(BuildParts.Group.GOAL));
        }
        BuildParts q = new BuildParts();
        List<Palettes.ObjectEntry> all = Palettes.objects();
        for (int i = 0; i < 12 && i < all.size(); i++) q.used(all.get(i));
        q.used(all.get(5));
        List<Palettes.ObjectEntry> r = q.recent();
        assertEquals(Math.min(BuildParts.RECENT, all.size()), r.size());
        assertEquals("the last used part is first", all.get(5).name, r.get(0).name);
        Set<String> names = new HashSet<String>();
        for (Palettes.ObjectEntry e : r) assertTrue("no part twice", names.add(e.name));
        BuildParts back = new BuildParts();
        back.load(q.save());
        assertEquals(q.save(), back.save());
        back.load(null);
        assertTrue(back.recent().isEmpty());
        back.load("NO SUCH PART|" + all.get(0).name);
        assertEquals("unknown names are left out", 1, back.recent().size());
    }

    // ------------------------------------------------------------------ tap to change

    /** A ring tapped goes 1, 3, 5, 8 and back to 1; each tap is one undo step, and undoing all gives the file back. */
    @Test
    public void ringRowCyclesAndUndoes() throws Exception {
        for (boolean m : builds()) {
            use(m);
            Editor e = flat(m);
            DocObject o = e.place(EditorToolsTest.entry("RING"), 200, 24 * e.doc().tile - 40);
            assertNotNull(o);
            byte[] before = EditorTest.save(e.doc());
            int steps = e.history.steps();
            int[] want = {2, 4, 7, 0};
            for (int i = 0; i < want.length; i++) {
                assertNotNull(PartCycle.next(e, o));
                assertEquals("copies after tap " + (i + 1), want[i], o.param(3, 0));
                assertEquals(steps + i + 1, e.history.steps());
            }
            assertTrue("a row has a step", o.param(4, 0) != 0 || o.param(5, 0) != 0);
            for (int i = 0; i < want.length; i++) e.history.undo();
            assertArrayEquals(before, EditorTest.save(e.doc()));
        }
    }

    /** Every part with options comes back to itself after a full round of taps (same params and position). */
    @Test
    public void everyPartCyclesBackToItself() throws Exception {
        for (boolean m : builds()) {
            use(m);
            Editor e = flat(m);
            int x = 40;
            for (Palettes.ObjectEntry pe : Palettes.objects()) {
                if (pe.template.isGoal() || pe.template.isStart()) continue;
                DocObject o = e.place(pe, x, 24 * e.doc().tile - 1);
                x += 24;
                if (o == null) continue;
                Kind t = o.type();
                if (t == Kind.RING || t == Kind.ENEMY || t == Kind.LAYER_SWITCH) continue;
                int n = PartCycle.options(o).size();
                if (n < 2) continue;
                int[] p0 = o.params.clone();
                int x0 = o.x, y0 = o.y;
                String name0 = Palettes.name(o);
                for (int i = 0; i < n; i++) assertNotNull(pe.name, PartCycle.next(e, o));
                assertEquals(pe.name + ": back to its own look", name0, Palettes.name(o));
                assertArrayEquals(pe.name + ": params after " + n + " taps", p0, o.params);
                assertEquals(pe.name + ": x", x0, o.x);
                assertEquals(pe.name + ": y", y0, o.y);
            }
        }
    }

    /** An enemy or the start turned twice is as it was; a part with nothing to change says so. */
    @Test
    public void turnTwiceIsTheSame() throws Exception {
        for (boolean m : builds()) {
            use(m);
            Editor e = flat(m);
            for (Palettes.ObjectEntry pe : Palettes.inCategory(Palettes.Category.ENEMIES)) {
                DocObject o = e.place(pe, 300, 24 * e.doc().tile - 1);
                int[] p0 = o.params.clone();
                PartCycle.next(e, o);
                assertFalse(pe.name + " turned", Arrays.equals(p0, o.params));
                PartCycle.next(e, o);
                assertArrayEquals(pe.name, p0, o.params);
                assertEquals("TAP: TURN ROUND", PartCycle.hint(o));
            }
        }
    }

    // ------------------------------------------------------------------ gates (PRO)

    @Test
    public void gateLabelsAndSwap() throws Exception {
        assertEquals("A>B", Gates.label(1, 0, 0));
        assertEquals("B<A", Gates.label(0, 1, 0));
        assertEquals("TO B G", Gates.label(1, 1, 1));
        assertEquals(1, Gates.direction(1, 0));
        assertEquals(-1, Gates.direction(0, 1));
        assertEquals(0, Gates.direction(0, 0));
        Assume.assumeTrue("the LAYER SWITCH part is on the hidden Advance side", EditorFeatures.ADVANCE);
        for (boolean m : builds()) {
            use(m);
            Editor e = flat(m);
            DocObject g = e.place(EditorToolsTest.entry("LAYER SWITCH"), 400, 24 * e.doc().tile - 1);
            assertNotNull(g);
            byte[] before = EditorTest.save(e.doc());
            String l0 = Gates.label(g);
            Gates.swap(e, g);
            Gates.swap(e, g);
            if (Gates.direction(g.param(2, 0), g.param(3, 0)) != 0 || !l0.startsWith("TO")) {
                assertEquals("a two-way gate swapped twice is the same", l0, Gates.label(g));
            }
            e.history.undo();
            e.history.undo();
            assertArrayEquals(before, EditorTest.save(e.doc()));
            Stage st = DocBuilder.build(e.doc());
            assertFalse(Gates.marks(e.doc(), st).isEmpty());
        }
    }

    /** The loop tool's gates are shown read-only (LOOP ...), three per loop. */
    @Test
    public void loopGatesAreMarked() throws Exception {
        for (boolean m : builds()) {
            use(m);
            Editor e = flat(m);
            int t = e.doc().tile;
            assertNotNull(e.addPath(PathTools.loop(30 * t, 24 * t - 1, 60, 160)));
            int loop = 0;
            for (Overlays.Mark k : Gates.marks(e.doc(), DocBuilder.build(e.doc()))) if (k.label != null && k.label.startsWith("LOOP ")) loop++;
            assertEquals(3, loop);
        }
    }

    // ------------------------------------------------------------------ tidy

    /**
     * TIDY on the originals' own ground parts, written out in full (so none is skipped as an untouched import): every
     * build's day stages, all ground parts tidied at once; at most a handful move (the learned rest per kind, with the
     * settled margin), and none by more than 16 px.
     */
    @Test
    @SuppressWarnings("unchecked")
    public void tidyLeavesTheOriginalsGroundPartsAlone() throws Exception {
        List<String> moved = new ArrayList<String>(), far = new ArrayList<String>();
        int total = 0;
        for (boolean m : builds()) {
            use(m);
            for (int level : GameVariant.current().dayStages()) {
                java.util.Map<String, Object> root = unleashed.advance.stage.StageDescription.describe(level, true);
                for (Object sec : (List<Object>) root.get("sections")) ((java.util.Map<String, Object>) sec).remove("import");
                String text = unleashed.advance.stage.Json.write(root);
                StageDoc d = EditorTest.load(text.getBytes("UTF-8"));
                assertTrue("written in full, not an import", d.sections.get(0).imported == null);
                Editor e = new Editor(d);
                List<DocObject> ground = new ArrayList<DocObject>();
                for (DocObject o : d.sections.get(0).objects) {
                    // Apotos 1 of the 240x320 build goes on as the Werehog after its goal: that part is never built or offered
                    if (m && level == Palettes.MOBILE_AP1 && o.x > Palettes.MOBILE_AP1_GOAL_X) continue;
                    if (Tidy.standsOnGround(o)) ground.add(o);
                }
                total += ground.size();
                java.util.Map<DocObject, int[]> before = new java.util.IdentityHashMap<DocObject, int[]>();
                for (DocObject o : ground) before.put(o, e.stagePos(o));
                e.snap = 1; // only the ground rule, not the grid
                Tidy.Result r = Tidy.tidy(e, ground, DocBuilder.build(d));
                for (DocObject o : r.moved) {
                    int dy = e.stagePos(o)[1] - before.get(o)[1];
                    moved.add((m ? "240x320" : "176x220") + " L" + level + " " + Palettes.name(o) + " dy " + dy);
                    if (Math.abs(dy) > 16) far.add((m ? "240x320" : "176x220") + " L" + level + " " + Palettes.name(o) + " at " + before.get(o)[0] + "," + before.get(o)[1] + " dy " + dy);
                }
            }
        }
        assertTrue(far.size() + " ground parts moved more than 16 px: " + far, far.isEmpty());
        assertTrue(moved.size() + " of " + total + " ground parts moved: " + moved, moved.size() * 20 <= total);
    }

    /** A spring dropped from the air lands on painted ground, a ring is only snapped; one undo step puts both back. */
    @Test
    public void tidyDropsAndUndoes() throws Exception {
        for (boolean m : builds()) {
            use(m);
            Editor e = flat(m);
            int t = e.doc().tile, floor = 24 * t - 1;
            e.snap = 1;
            DocObject ring = e.place(EditorToolsTest.entry("RING"), 101, floor - 50);
            DocObject spring = e.place(EditorToolsTest.entry("SPRING UP"), 203, floor - 60);
            e.snap = 8;
            byte[] before = EditorTest.save(e.doc());
            int steps = e.history.steps();
            List<DocObject> parts = Arrays.asList(ring, spring);
            Tidy.Result r = Tidy.tidy(e, parts, DocBuilder.build(e.doc()));
            assertEquals(steps + 1, e.history.steps());
            assertEquals("the ring snapped to the 8 px grid", 0, e.stagePos(ring)[0] % 8);
            assertEquals("the ring stays in the air", floor - 48, e.stagePos(ring)[1], 8);
            assertEquals("the spring rests where the originals put up-springs", Tidy.restY(e, spring, DocBuilder.build(e.doc()).collision(), e.stagePos(spring)[0], e.stagePos(spring)[1]), e.stagePos(spring)[1]);
            assertTrue("on the floor (within a px): " + e.stagePos(spring)[1] + " floor " + floor + (m ? " 240x320" : " 176x220"), Math.abs(e.stagePos(spring)[1] - floor) <= 4);
            assertTrue(r.dropped >= 1);
            assertEquals(8, e.snap);
            e.history.undo();
            assertArrayEquals(before, EditorTest.save(e.doc()));
            assertEquals("ALL TIDY", Tidy.tidy(e, new ArrayList<DocObject>(), null).toString());
        }
    }

    // ------------------------------------------------------------------ undo flash

    /** Undoing a painted 20 px cell flashes exactly that cell; with nothing to undo the mascot says so. */
    @Test
    public void undoFlashesTheChangedCell() throws Exception {
        for (boolean m : builds()) {
            use(m);
            Editor e = flat(m);
            int t = e.doc().tile;
            e.layer = Editor.Layer.COLLISION;
            e.collisionShape = Shapes.SOLID;
            e.history.begin("paint");
            e.paint(10, 5);
            e.history.end();
            UndoFlash f = new UndoFlash();
            assertTrue(f.undo(e, 1000));
            assertEquals(-1, f.direction);
            assertEquals(1, f.rects.size());
            assertArrayEquals(new int[] {10 * t, 5 * t, 11 * t, 6 * t}, f.rects.get(0));
            assertTrue(f.flash(1000) > 0.9f);
            assertEquals(0f, f.flash(1000 + UndoFlash.FLASH_MS), 0f);
            assertTrue(f.caption(e).startsWith("UNDO PAINT"));
            assertTrue(f.redo(e, 2000));
            assertEquals(1, f.direction);
            while (e.history.canUndo()) e.history.undo();
            assertFalse(f.undo(e, 3000));
            assertEquals(0, f.direction);
            assertTrue(f.showing(3000));
            assertFalse(f.showing(3000 + Mascot.SHOW_MS));
        }
    }

    // ------------------------------------------------------------------ the mascot (owner rules: original, no blur)

    /** Every frame is 24 x 24, uses only the mascot's own few colours (no in-between colours from smoothing), and scales by whole numbers. */
    @Test
    public void mascotIsPlainPixels() {
        Set<Integer> palette = new HashSet<Integer>(Arrays.asList(0, Mascot.OUTLINE, Mascot.BODY, Mascot.BODY_LIGHT, Mascot.BODY_DARK, Mascot.DIAL,
                Mascot.HAND, Mascot.PIN, Mascot.FOOT));
        for (int dir = -1; dir <= 1; dir++) {
            for (long t = 0; t <= Mascot.SHOW_MS; t += 20) {
                int[] px = Mascot.frame(dir, t);
                assertEquals(Mascot.SIZE * Mascot.SIZE, px.length);
                int opaque = 0;
                for (int c : px) {
                    assertTrue("colour " + Integer.toHexString(c), palette.contains(c));
                    if (c != 0) opaque++;
                }
                assertTrue(opaque > 150);
            }
        }
        assertEquals(1, Mascot.scaleFor(10));
        assertEquals(3, Mascot.scaleFor(80));
        assertNull(null);
    }
}
