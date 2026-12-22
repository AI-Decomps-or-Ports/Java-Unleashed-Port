package unleashed.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.GameData;

/** The polish round's core (WP-A): limits meter, tips, history list, pins, tour, icons, tile groups, starters, flow. */
public class PolishCoreTest {
    static boolean haveJar, haveBoth;

    @BeforeClass
    public static void install() throws Exception {
        haveJar = EditorTest.installGameJar();
        File mobile = new File(System.getProperty("unleashed.mobileJar", "/home/claude/gamefiles/game_240x320_v125.jar"));
        haveBoth = haveJar && mobile.isFile();
        if (haveBoth) GameData.installAlternatePath(mobile);
    }

    @AfterClass
    public static void uninstall() {
        GameData.installAlternate(null);
        GameData.select(null);
    }

    static File tempDir() throws Exception {
        File d = File.createTempFile("polish", "");
        assertTrue(d.delete());
        assertTrue(d.mkdirs());
        d.deleteOnExit();
        return d;
    }

    static int[] levels() {
        List<Integer> out = new ArrayList<Integer>();
        for (int l : JavaStages.LEVELS) if (!JavaStages.isMobile(l) || haveBoth) out.add(l);
        int[] a = new int[out.size()];
        for (int i = 0; i < a.length; i++) a[i] = out.get(i);
        return a;
    }

    // ------------------------------------------------------------------ limits meter

    @Test
    public void budgetOfTheOriginalsMatchesTheLevelCheck() {
        Assume.assumeTrue(haveJar);
        for (int level : levels()) {
            StageDoc doc = JavaStages.open(level);
            long t0 = System.nanoTime();
            Budget b = Budget.of(doc);
            long ms = (System.nanoTime() - t0) / 1000000;
            System.out.println("budget level " + level + " (" + ms + " ms): " + b.summary() + " worst " + b.worst());
            assertTrue(b.known);
            assertEquals(!JavaStages.isMobile(level), b.hard);
            if (!b.hard) assertEquals(Budget.Level.OK, b.worst());
            assertTrue(b.used(Budget.Table.PARTS) > 50);
            assertTrue(b.used(Budget.Table.PATHS) > 0);
            if (!JavaStages.isMobile(level)) assertTrue("an original loads: " + b.summary(), b.worst() != Budget.Level.OVER);
        }
    }

    @Test
    public void budgetLevelsAndTheCache() {
        Assume.assumeTrue(haveJar);
        StageDoc.use(unleashed.advance.stage.GameVariant.CLASSIC);
        int[] u = new int[Budget.Table.values().length];
        u[0] = 324; // 90% of 360
        u[1] = 601;
        Budget b = new Budget(u, true, true);
        assertEquals(Budget.Level.NEAR, b.level(Budget.Table.PARTS));
        assertEquals(Budget.Level.OVER, b.level(Budget.Table.PATH_POINTS));
        assertEquals(Budget.Level.OK, b.level(Budget.Table.PATHS));
        assertEquals(Budget.Level.OVER, b.worst());
        assertEquals("PARTS 324/360", b.line(Budget.Table.PARTS));
        assertEquals(Budget.OVER_COLOUR, b.colour(Budget.Table.PATH_POINTS));
        Editor ed = new Editor(JavaStages.open(0));
        Budget a = Budget.of(ed);
        assertSame("same version: no recount", a, Budget.of(ed));
        Palettes.ObjectEntry ring = BuildParts.entry("RING");
        ed.history.begin("stroke");
        ed.place(ring, 200, 200);
        assertSame("mid-stroke: the last count", a, Budget.of(ed));
        ed.history.end();
        Budget c = Budget.of(ed);
        assertEquals(a.used(Budget.Table.PARTS) + 1, c.used(Budget.Table.PARTS));
    }

    // ------------------------------------------------------------------ history list

    @Test
    public void historyListAndJumps() {
        Assume.assumeTrue(haveJar);
        StageDoc.use(unleashed.advance.stage.GameVariant.CLASSIC);
        Editor ed = EditorToolsTest.flat(40);
        ed.history.clear();
        ed.brushTile = 3;
        ed.history.begin("paint");
        for (int x = 0; x < 12; x++) ed.paint(x, 5);
        ed.history.end();
        Palettes.ObjectEntry ring = BuildParts.entry("RING");
        ed.place(ring, 100, 200);
        ed.place(ring, 140, 200);
        List<String> l = ed.history.labels();
        assertEquals(3, l.size());
        assertEquals("PAINT 12 TILES", l.get(0));
        assertTrue(l.get(1), l.get(1).startsWith("PLACE RING"));
        assertEquals(2, ed.history.current());
        UndoFlash f = new UndoFlash();
        assertTrue(f.jumpTo(ed, 0, 1000));
        assertEquals(2, f.count);
        assertEquals(-1, f.direction);
        assertEquals(0, ed.history.current());
        assertEquals(3, ed.history.labels().size());
        assertTrue(f.caption(ed), f.caption(ed).startsWith("UNDO 2 STEPS"));
        assertTrue(f.undo(ed, 2000));
        assertEquals("UNDO PAINT 12 TILES  (LAST ONE)", f.caption(ed));
        assertEquals(3, ed.history.undoTo(2));
        assertEquals(2, ed.history.current());
        assertFalse(f.jumpTo(ed, 2, 3000));
    }

    // ------------------------------------------------------------------ pins, tour, icons

    @Test
    public void pinsAreSharedThroughTheirFile() throws Exception {
        Assume.assumeTrue(haveJar);
        StageDoc.use(unleashed.advance.stage.GameVariant.CLASSIC);
        File dir = tempDir();
        Pins a = new Pins(dir), b = new Pins(dir);
        Palettes.ObjectEntry ring = BuildParts.entry("RING"), goal = BuildParts.entry("GOAL");
        assertTrue(a.toggle(ring));
        assertTrue("the other screen sees it", b.pinned(ring));
        assertTrue(b.toggle(goal));
        assertEquals(2, a.list().size());
        List<Palettes.ObjectEntry> recent = new ArrayList<Palettes.ObjectEntry>();
        recent.add(goal);
        recent.add(BuildParts.entry("CHECKPOINT"));
        List<Palettes.ObjectEntry> row = a.withRecent(recent);
        assertEquals(3, row.size());
        assertSame(ring, row.get(0));
        assertFalse(a.toggle(ring));
        assertFalse(b.pinned(ring));
        assertEquals(1, new Pins(dir).list().size());
        Pins mem = new Pins(null);
        int n = 0;
        for (Palettes.ObjectEntry e : Palettes.objects()) if (n++ < Pins.MAX + 2) mem.toggle(e);
        assertEquals(Pins.MAX, mem.list().size());
        assertTrue(mem.full());
    }

    @Test
    public void tourCardsAndSeen() throws Exception {
        for (Tour.Host h : Tour.Host.values()) {
            List<Tour.Card> cards = Tour.cards(h);
            assertEquals(5, cards.size());
            Set<Tour.Target> targets = new HashSet<Tour.Target>();
            for (Tour.Card c : cards) {
                targets.add(c.target);
                for (String line : c.lines) assertTrue(h + " " + line, line.length() <= 30);
            }
            assertEquals(5, targets.size());
        }
        File dir = tempDir();
        assertFalse(Tour.seen(dir));
        Tour.markSeen(dir);
        assertTrue(Tour.seen(dir));
        Tour.reset(dir);
        assertFalse(Tour.seen(dir));
    }

    @Test
    public void iconsAreWholeAndDifferent() {
        Set<String> seen = new HashSet<String>();
        for (Icons.Icon i : Icons.Icon.values()) {
            int[] px = Icons.pixels(i);
            assertEquals(Icons.SIZE * Icons.SIZE, px.length);
            int on = 0;
            for (int p : px) {
                if (p != 0) on++;
                assertTrue("opaque or clear", p == 0 || (p >>> 24) == 0xFF);
            }
            assertTrue(i + " has a picture", on > 10);
            assertTrue(i + " differs", seen.add(java.util.Arrays.toString(px)));
            int[] m = Icons.mono(i, 0xFFFFFFFF);
            for (int p : m) assertTrue(p == 0 || p == 0xFFFFFFFF);
        }
        assertEquals(3, Icons.scaleFor(40));
    }

    // ------------------------------------------------------------------ tile groups

    @Test
    public void tileGroupsSplitThePalette() {
        Assume.assumeTrue(haveJar);
        for (int ts = 0; ts < 3; ts++) {
            List<Palettes.TileEntry> all = Palettes.tiles(ts, 1);
            int sum = 0;
            StringBuilder b = new StringBuilder();
            for (Palettes.TileGroup g : Palettes.TileGroup.values()) {
                if (g == Palettes.TileGroup.ALL) continue;
                int n = Palettes.tiles(ts, 1, g).size();
                b.append(g).append(' ').append(n).append("  ");
                sum += n;
            }
            System.out.println("tileset " + ts + ": " + all.size() + " tiles: " + b);
            assertEquals(all.size(), sum);
            assertTrue(Palettes.tiles(ts, 1, Palettes.TileGroup.SOLID).size() > 0);
            assertTrue(Palettes.tiles(ts, 1, Palettes.TileGroup.DECOR).size() > 0);
            assertTrue(Palettes.groundLine(ts, all.get(0)).startsWith("TILE " + all.get(0).tile + ": "));
        }
        assertEquals(0, Palettes.markColour(Shapes.EMPTY));
    }

    // ------------------------------------------------------------------ starters

    @Test
    public void startersArePlayableAndSmall() {
        Assume.assumeTrue(haveJar);
        for (int level : levels()) {
            for (Starters.Kind k : Starters.Kind.values()) {
                long t0 = System.nanoTime();
                StageDoc doc = Starters.make(k, level);
                long ms = (System.nanoTime() - t0) / 1000000;
                assertEquals(level, doc.javaLevel);
                assertEquals(1, doc.starts().size());
                assertEquals(1, doc.goals().size());
                Validator.Report r = Validator.deep(doc);
                Budget b = Budget.of(doc);
                Section s = doc.sections.get(0);
                System.out.println("starter " + k + " level " + level + " (" + ms + " ms): " + s.cols + "x" + s.rows + ", " + s.objects.size() + " parts, "
                        + s.paths.size() + " lines; " + b.summary() + "; goal reached " + r.goalReached + "; issues " + r.issues + "; tips " + r.tips.size());
                for (Validator.Issue i : r.issues) assertFalse(k + " " + level + ": " + i, i.error);
                assertTrue(b.known);
                assertEquals(Budget.Level.OK, b.worst());
                assertTrue(k + " " + level + " walker reaches the goal", r.goalReached);
                Flow f = Flow.of(doc);
                float[] sh = f.shares();
                System.out.println("  flow: none " + sh[0] + " stop " + sh[1] + " slow " + sh[2] + " run " + sh[3] + " fast " + sh[4]);
                assertTrue(sh[0] < 0.5f);
            }
        }
    }

    // ------------------------------------------------------------------ tips and flow

    @Test
    public void tipsOnTheOriginalsAreFewAndNeverErrors() {
        Assume.assumeTrue(haveJar);
        for (int level : levels()) {
            StageDoc doc = JavaStages.open(level);
            List<Validator.Issue> tips = Tips.of(doc);
            System.out.println("tips level " + level + ": " + tips.size());
            for (Validator.Issue i : tips) {
                System.out.println("  " + i.text + "  FIX: " + i.hint);
                assertFalse(i.error);
                assertTrue(i.hasPlace());
                assertFalse(i.hint.isEmpty());
            }
            assertTrue(tips.size() <= 12);
        }
    }

    @Test
    public void tipsFindManyOneUpsAndAnEnemyInTheGround() {
        Assume.assumeTrue(haveJar);
        StageDoc.use(unleashed.advance.stage.GameVariant.CLASSIC);
        Editor ed = EditorToolsTest.flat(60);
        ed.place(BuildParts.entry("PLAYER START"), 40, EditorToolsTest.FLOOR + 1);
        Palettes.ObjectEntry up = BuildParts.entry("ITEM BOX: 1-UP");
        for (int i = 0; i < 3; i++) ed.place(up, 200 + i * 64, EditorToolsTest.FLOOR + 1);
        Palettes.ObjectEntry enemy = null;
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.template.kind == 4 && enemy == null) enemy = e;
        assertNotNull(enemy);
        ed.place(enemy, 600, EditorToolsTest.FLOOR + 1 + 48);
        List<Validator.Issue> tips = Tips.of(ed.doc());
        StringBuilder b = new StringBuilder();
        for (Validator.Issue i : tips) b.append(i.text).append(" | ");
        assertTrue(b.toString(), b.indexOf("1-UP") >= 0);
        assertTrue(b.toString(), b.indexOf("inside solid ground") >= 0);
    }

    @Test
    public void flowFromATrail() {
        List<int[]> pts = new ArrayList<int[]>();
        for (int i = 0; i < 40; i++) pts.add(new int[] {i * 32, 100}); // 8 px a frame at a step of 4
        for (int i = 0; i < 40; i++) pts.add(new int[] {1280, 100}); // stuck
        pts.add(new int[] {0, 100}); // a respawn
        Flow f = Flow.fromTrail(pts, 4, 2000);
        assertTrue(f.fromTrail);
        assertEquals(Flow.Pace.FAST, f.at(300));
        assertEquals(Flow.Pace.NONE, f.at(1900));
        assertEquals(Flow.Pace.STOP, f.at(1280));
        assertEquals(0, Flow.colour(Flow.Pace.NONE));
    }
}
