package unleashed.editor;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Test;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.Json;
import unleashed.advance.stage.PhysicsRunCheck;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject;

/**
 * The reviewer's checks of the 20 px work (editor-v125): old 16 px files unchanged, the build switch and its caches,
 * malformed and mismatched files, stage edges, undo / redo, sections, stamps and loops on the 20 px grid.
 *
 * <p>Needs the player's jars (skipped without them). The 16 px golden corpus (files saved by the editor before the 20 px
 * work: game data, never in git) is read from -Dunleashed.reviewCorpus or /tmp/rv-corpus/v129; its checks are skipped
 * without it.
 */
public class EditorV125ReviewTest {
    static File corpus() {
        String p = System.getProperty("unleashed.reviewCorpus");
        return new File(p == null || p.isEmpty() ? "/tmp/rv-corpus/v129" : p);
    }

    static boolean classic() throws Exception {
        return EditorTest.installGameJar() && GameVariant.current() == GameVariant.CLASSIC;
    }

    static boolean mobile() throws Exception {
        return EditorV125Test.installMobileJar();
    }

    /** Leaves the 176x220 jar installed for the test classes that run after this one (one JVM). */
    @AfterClass
    public static void restoreClassicJar() throws Exception {
        EditorTest.installGameJar();
    }

    /** UaStageFile.SPRITE_KINDS when the golden corpus was made (852414f). */
    static final int[] CORPUS_SPRITE_KINDS = {1, 4, 6, 7, 10, 12, 13, 26, 27, 37, 38, 39};

    static byte[] read(File f) throws Exception {
        return Files.readAllBytes(f.toPath());
    }

    /** Redux slot of a corpus file (by its level). */
    static int slotOf(String name) {
        if (name.startsWith("L0_")) return 0;
        if (name.startsWith("L2_")) return 1;
        if (name.startsWith("L3_")) return 4;
        if (name.startsWith("L5_")) return 5;
        return -1;
    }

    static List<File> corpusFiles(String suffix) {
        File[] fs = corpus().listFiles();
        List<File> out = new ArrayList<File>();
        if (fs == null) return out;
        Arrays.sort(fs);
        for (File f : fs) if (f.getName().endsWith(suffix)) out.add(f);
        return out;
    }

    static String firstDifference(Map<String, byte[]> a, Map<String, byte[]> b) {
        List<String> diff = new ArrayList<String>();
        for (String k : a.keySet()) if (!b.containsKey(k) || !Arrays.equals(a.get(k), b.get(k))) diff.add(k + " (" + a.get(k).length + " -> " + (b.containsKey(k) ? b.get(k).length : -1) + ")");
        for (String k : b.keySet()) if (!a.containsKey(k)) diff.add("new " + k);
        return diff.toString();
    }

    // ------------------------------------------------------------------ old 16 px files

    /** Every description the editor saved before the 20 px work opens and saves again byte for byte. */
    @Test
    public void classicDescriptionsResaveByteForByte() throws Exception {
        Assume.assumeTrue("176x220 jar", classic());
        List<File> fs = corpusFiles(".stage.json");
        Assume.assumeFalse("no golden corpus in " + corpus(), fs.isEmpty());
        for (File f : fs) {
            byte[] old = read(f);
            StageDoc d = EditorTest.load(old);
            assertEquals(f.getName(), GameVariant.CLASSIC, d.variant);
            assertEquals(f.getName(), 16, d.tile);
            byte[] now = EditorTest.save(d);
            if (!Arrays.equals(old, now)) fail(f.getName() + " saved differently:\n" + new String(now, StandardCharsets.UTF_8));
            assertFalse(f.getName() + ": no \"game\" in a 16 px file", new String(now, StandardCharsets.UTF_8).contains("\"game\""));
        }
    }

    /** The .uastage of an old description, and of an original level, is the same file as before the 20 px work. */
    @Test
    @SuppressWarnings("unchecked")
    public void classicUaStageFilesUnchanged() throws Exception {
        Assume.assumeTrue("176x220 jar", classic());
        // .uastage is the hidden Advance side; its golden files also predate main's level fixes (unleashed.levelfix:
        // Chun-Nan 1's incline path), which the 176x220 levels now carry
        Assume.assumeTrue(".uastage is on the hidden Advance side", EditorFeatures.ADVANCE);
        List<File> fs = corpusFiles(".uastage");
        Assume.assumeFalse("no golden corpus in " + corpus(), fs.isEmpty());
        for (File f : fs) {
            String n = f.getName();
            byte[] old = read(f), now;
            if (n.endsWith("_level.uastage")) {
                now = UaStageFile.ofLevel(Integer.parseInt(n.substring(1, n.indexOf('_'))), slotOf(n));
            } else {
                File desc = new File(f.getParentFile(), n.replace(".uastage", ".stage.json"));
                String text = new String(read(desc), StandardCharsets.UTF_8);
                now = UaStageFile.write((Map<String, Object>) Json.parse(text), text, slotOf(n));
            }
            if (Arrays.equals(old, now)) continue;
            Map<String, byte[]> a = UaStageFileTest.chunks(old), b = UaStageFileTest.chunks(now);
            // the sprite kinds the SA2 build may draw (UaStageFile.SPRITE_KINDS, the stages lead's list) grew on purpose
            // (11 and 28, objects batch 1): then only the sprite animations and the colour table may differ
            boolean kindsGrew = !Arrays.equals(CORPUS_SPRITE_KINDS, UaStageFile.SPRITE_KINDS);
            for (String k : a.keySet()) {
                if (kindsGrew && (k.equals("SPRA") || k.equals("DPAL"))) continue;
                if (!b.containsKey(k) || !Arrays.equals(a.get(k), b.get(k))) fail(n + " differs: chunks " + firstDifference(a, b));
            }
            assertEquals(n + ": the same chunks", new ArrayList<String>(a.keySet()), new ArrayList<String>(b.keySet()));
        }
    }

    /** Old stamp files (no "tile") are 16 px stamps and save again byte for byte. */
    @Test
    public void classicStampsResaveByteForByte() throws Exception {
        Assume.assumeTrue("176x220 jar", classic());
        List<File> fs = corpusFiles(".stamp.json");
        Assume.assumeFalse("no golden corpus in " + corpus(), fs.isEmpty());
        for (File f : fs) {
            byte[] old = read(f);
            Stamp st = Stamps.read(new ByteArrayInputStream(old));
            assertEquals(f.getName(), 16, st.tile());
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            Stamps.write(st, o);
            assertArrayEquals(f.getName(), old, o.toByteArray());
        }
    }

    // ------------------------------------------------------------------ the build switch

    /** Switching the installed jar back and forth: each build gets its own tiles, ground, stamps and objects (no stale cache). */
    @Test
    public void cachesFollowTheInstalledBuild() throws Exception {
        Assume.assumeTrue("240x320 jar", mobile());
        TileShapes m0 = TileShapes.of(0);
        assertEquals(20, m0.tile);
        for (Stamp s : Stamps.builtIns(0)) assertEquals(s.name, 20, s.tile());
        int mobileTiles = Palettes.tiles(0, 1).size();
        int mobileObjects = Palettes.objects().size();
        Assume.assumeTrue("176x220 jar", classic());
        assertEquals(16, TileShapes.of(0).tile);
        for (Stamp s : Stamps.builtIns(0)) assertEquals(s.name, 16, s.tile());
        StageDoc c = StageDoc.fromOriginal(0);
        assertEquals(16, c.tile);
        EditorTest.assertSameStage(unleashed.advance.stage.StageLoader.load(0), DocBuilder.build(c));
        int classicTiles = Palettes.tiles(0, 1).size();
        assertTrue("176x220 Chun-Nan palette (" + classicTiles + ") is not the 240x320 one (" + mobileTiles + ")",
                classicTiles != mobileTiles || Palettes.objects().size() != mobileObjects);
        Assume.assumeTrue(mobile());
        assertEquals(20, TileShapes.of(0).tile);
        assertEquals(mobileTiles, Palettes.tiles(0, 1).size());
        assertEquals(20, StageDoc.fromOriginal(0).tile);
    }

    static final String MOBILE_IMPORT = "{\"format\": \"unleashed-stage\", \"version\": 3, \"game\": \"240x320\", \"name\": \"X\", \"tileset\": 0,"
            + " \"sections\": [{\"id\": \"original\", \"at\": [0, 0], \"import\": {\"level\": 0}}]}";
    static final String CLASSIC_IMPORT = "{\"format\": \"unleashed-stage\", \"version\": 1, \"name\": \"X\", \"tileset\": 0,"
            + " \"sections\": [{\"id\": \"original\", \"at\": [0, 0], \"import\": {\"level\": 0}}]}";

    static String errorOf(String text) {
        try {
            EditorTest.load(text.getBytes(StandardCharsets.UTF_8));
            return null;
        } catch (java.io.IOException | IllegalArgumentException | IllegalStateException e) {
            return String.valueOf(e.getMessage());
        } catch (Throwable t) {
            throw new AssertionError("not a clear error for " + text + ": " + t, t);
        }
    }

    /** A file of the other build is refused with a message naming both builds (never read as the wrong tile size). */
    @Test
    public void otherBuildsFileIsAClearError() throws Exception {
        Assume.assumeTrue("176x220 jar", classic());
        String e = errorOf(MOBILE_IMPORT);
        assertNotNull("a 240x320 file with the 176x220 jar installed must be refused", e);
        assertTrue(e, e.contains("240x320") && e.contains("176x220"));
        Assume.assumeTrue("240x320 jar", mobile());
        e = errorOf(CLASSIC_IMPORT);
        assertNotNull("a 176x220 file with the 240x320 jar installed must be refused", e);
        assertTrue(e, e.contains("240x320") && e.contains("176x220"));
        e = errorOf(MOBILE_IMPORT.replace("240x320", "999x999"));
        assertNotNull("unknown build", e);
        assertTrue(e, e.contains("999x999"));
    }

    /** Broken files give an IOException / IllegalArgumentException with a message, never an NPE, cast or index error. */
    @Test
    public void malformedDescriptionsAreClearErrors() throws Exception {
        Assume.assumeTrue("240x320 jar", mobile());
        String head = "{\"format\": \"unleashed-stage\", \"version\": 3, \"game\": \"240x320\", \"name\": \"X\", \"tileset\": 0, ";
        String bg = "\"background\": {\"cols\": 2, \"rows\": 1, \"tiles\": [[-1, -1]]}, ";
        String[] bad = {
            "",
            "{",
            "[]",
            "{\"format\": \"something-else\", \"version\": 1}",
            head + "\"sections\": []}",
            head + "\"sections\": [{\"id\": \"a\", \"at\": [0, 0], \"import\": {\"level\": 1}}]}", // a Werehog act
            head + "\"sections\": [{\"id\": \"a\", \"at\": [0, 0], \"import\": {\"level\": 99}}]}",
            head + bg + "\"sections\": [{\"id\": \"a\", \"at\": [0, 0], \"cols\": 2, \"rows\": 1, \"tiles\": [[-1]], \"collision\": [[0, 0]]}]}",
            head + bg + "\"sections\": [{\"id\": \"a\", \"at\": [0, 0], \"cols\": 2, \"rows\": 1, \"tiles\": [[-1, -1]], \"collision\": [[0, 9]]}]}",
            head + bg + "\"sections\": [{\"id\": \"a\", \"at\": \"here\", \"cols\": 2, \"rows\": 1, \"tiles\": [[-1, -1]], \"collision\": [[0, 0]]}]}",
            head + bg + "\"sections\": [{\"id\": \"a\", \"at\": [0, 0], \"cols\": -2, \"rows\": 1}]}",
            head + bg + "\"sections\": [{\"id\": \"a\", \"at\": [0, 0], \"cols\": 2, \"rows\": 1, \"tiles\": [[-1, -1]], \"collision\": [[0, 0]]},"
                    + " {\"id\": \"b\", \"at\": [1, 0], \"cols\": 2, \"rows\": 1, \"tiles\": [[-1, -1]], \"collision\": [[0, 0]]}]}", // overlap
        };
        List<String> wrong = new ArrayList<String>();
        for (String t : bad) {
            try {
                if (errorOf(t) == null) wrong.add("ACCEPTED " + t);
            } catch (AssertionError a) {
                wrong.add(a.getMessage());
            }
        }
        assertTrue("must be refused with a clear error:\n" + String.join("\n", wrong), wrong.isEmpty());
    }

    // ------------------------------------------------------------------ 20 px stage edges

    /** The size of the longest 240x320 stages (13600 x 1800 px): the far corner paints, builds and saves; outside is a no-op. */
    @Test
    public void hugeStageCorners() throws Exception {
        Assume.assumeTrue("240x320 jar", mobile());
        StageDoc d = StageDoc.blank(GameVariant.MOBILE, 0, 680, 90);
        Editor e = new Editor(d);
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.SOLID;
        assertTrue(e.paint(0, 0));
        assertTrue(e.paint(679, 89));
        assertFalse("outside on the right", e.paint(680, 89));
        assertFalse("outside below", e.paint(679, 90));
        assertFalse("outside on the left", e.paint(-1, 0));
        assertFalse("outside above", e.paint(0, -1));
        Stage st = DocBuilder.build(d);
        assertEquals(13600, st.width());
        assertEquals(1800, st.height());
        assertTrue(st.collision().solid(13599, 1799, 0) != unleashed.advance.stage.CollisionMap.EMPTY);
        assertTrue(st.collision().solid(13580, 1780, 0) != unleashed.advance.stage.CollisionMap.EMPTY);
        assertEquals(unleashed.advance.stage.CollisionMap.EMPTY, st.collision().solid(13579, 1779, 0));
        byte[] f = EditorTest.save(d);
        assertArrayEquals(f, EditorTest.save(EditorTest.load(f)));
    }

    /** Every shape on the 20 px grid, painted and undone step by step, gives back the same files; redo gives the painted one. */
    @Test
    public void undoRedoOnTheTwentyPixelGrid() throws Exception {
        Assume.assumeTrue("240x320 jar", mobile());
        StageDoc d = StageDoc.fromOriginal(GameVariant.MOBILE, 0);
        Editor e = new Editor(d);
        int[] at = UaStageFileTest.emptySpot(d.sections.get(0), 12);
        assertNotNull(at);
        byte[] before = EditorTest.save(d);
        e.layer = Editor.Layer.COLLISION;
        int k = 0;
        for (int sh : Shapes.LIST) {
            if (sh == Shapes.EMPTY) continue;
            e.collisionShape = sh;
            e.history.begin("shape " + sh);
            e.paint(at[0] + k++, at[1]);
            e.history.end();
        }
        e.layer = Editor.Layer.STAGE;
        e.history.begin("ring");
        e.place(EditorToolsTest.entry("RING"), (at[0] + 1) * 20, (at[1] - 1) * 20);
        e.history.end();
        byte[] after = EditorTest.save(d);
        assertFalse(Arrays.equals(before, after));
        while (e.history.canUndo()) e.history.undo();
        assertArrayEquals("all undone: the file of the unchanged stage", before, EditorTest.save(d));
        while (e.history.canRedo()) e.history.redo();
        assertArrayEquals("all redone", after, EditorTest.save(d));
        // the painted ground lines are on the 20 px cells: a solid painted cell and a 45 degree slope's ends
        String text = new String(after, StandardCharsets.UTF_8);
        assertTrue(text.contains("\"editorShapes\""));
        StageDoc back = EditorTest.load(after);
        assertArrayEquals(after, EditorTest.save(back));
    }

    /** Pieces of a 20 px cell: each painted shape's ground line stays inside its cell and the slopes meet their neighbours. */
    @Test
    public void shapeLinesFitTheTwentyPixelCell() {
        for (int sh : Shapes.LIST) {
            int[] l = Shapes.line(sh, 20);
            if (l == null) continue;
            for (int i = 0; i < 4; i += 2) {
                assertTrue("shape " + sh + " x " + l[i], l[i] >= 0 && l[i] <= 20);
                assertTrue("shape " + sh + " y " + l[i + 1], l[i + 1] >= -1 && l[i + 1] <= 19);
            }
        }
        // a 22.5 degree slope made of the low and high halves is one straight line over two cells
        int[] lo = Shapes.line(Shapes.SLOPE_UP_LOW, 20), hi = Shapes.line(Shapes.SLOPE_UP_HIGH, 20);
        assertEquals("the low half ends where the high half starts (one cell on)", lo[3], hi[1]);
        assertEquals("low half's start is the cell's bottom", 19, lo[1]);
        assertEquals("high half's end is the cell's top", -1, hi[3]);
    }

    /** A runway on the right and a blank section on the left of a 20 px stage: widths and the moved start in 20 px steps. */
    @Test
    public void sectionsOnTheTwentyPixelGrid() throws Exception {
        Assume.assumeTrue("240x320 jar", mobile());
        StageDoc d = StageDoc.fromOriginal(GameVariant.MOBILE, 2);
        Stage st0 = DocBuilder.build(d);
        int w0 = st0.width();
        StageObject start0 = null;
        for (StageObject o : st0.objects()) if (o.kind == StageObject.Kind.PLAYER_START) start0 = o;
        Editor e = new Editor(d);
        e.addSection(0, true, Sections.Mode.RUNWAY, 20);
        assertEquals(w0 + 400, DocBuilder.build(d).width());
        e.addSection(0, false, Sections.Mode.BLANK, 10);
        Stage st = DocBuilder.build(d);
        assertEquals(w0 + 600, st.width());
        for (Section s : d.sections) assertEquals(20, s.tile);
        if (start0 != null) {
            StageObject start = null;
            for (StageObject o : st.objects()) if (o.kind == StageObject.Kind.PLAYER_START) start = o;
            assertNotNull(start);
            assertEquals("the start moved right by the 10 new columns", start0.x + 200, start.x);
            assertEquals(start0.y, start.y);
        }
        byte[] f = EditorTest.save(d);
        assertArrayEquals(f, EditorTest.save(EditorTest.load(f)));
        while (e.history.canUndo()) e.history.undo();
        assertEquals(w0, DocBuilder.build(d).width());
    }

    /** A 16 px stamp or clip never goes into a 20 px stage (and the stage and its undo stay as they were). */
    @Test
    public void stampOfTheOtherTileSizeIsRefused() throws Exception {
        Assume.assumeTrue("240x320 jar", mobile());
        Editor.Clip c = new Editor.Clip(2, 2);
        c.tile = 16;
        Stamp sixteen = new Stamp("OLD", c, false);
        StageDoc d = StageDoc.blank(GameVariant.MOBILE, 0, 40, 20);
        Editor e = new Editor(d);
        assertFalse(e.fits(sixteen));
        byte[] before = EditorTest.save(d);
        int steps = e.history.steps();
        try {
            e.pasteStamp(sixteen, 2, 2);
            fail("a 16 px stamp went into a 20 px stage");
        } catch (IllegalArgumentException expected) {
            // refused
        }
        assertEquals("no undo step left behind", steps, e.history.steps());
        assertArrayEquals(before, EditorTest.save(d));
        // and a 20 px stamp saved and read back keeps its tile size
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        Stamp twenty = Stamps.builtIns(GameVariant.MOBILE, 0).get(0);
        Stamps.write(twenty, o);
        assertTrue(new String(o.toByteArray(), StandardCharsets.UTF_8).contains("\"tile\": 20"));
        assertEquals(20, Stamps.read(new ByteArrayInputStream(o.toByteArray())).tile());
        assertTrue(e.fits(twenty));
    }

    /** The loop tool on a flat 20 px stage: a loop with its three layer switches that Sonic runs. */
    @Test
    public void loopOnTheTwentyPixelGrid() throws Exception {
        Assume.assumeTrue("240x320 jar", mobile());
        StageDoc d = StageDoc.blank(GameVariant.MOBILE, 0, 60, 30);
        Editor e = new Editor(d);
        e.layer = Editor.Layer.COLLISION;
        e.collisionShape = Shapes.SOLID;
        e.history.begin("floor");
        for (int x = 0; x < 60; x++) for (int y = 24; y < 30; y++) e.paint(x, y);
        e.history.end();
        int floor = 24 * 20 - 1;
        assertNotNull(e.addPath(PathTools.loop(600, floor, 60, 160)));
        Stage st = DocBuilder.build(d);
        assertEquals("three layer switches", 3, EditorToolsTest.switchesIn(st, 300, 900));
        List<PhysicsRunCheck.LoopResult> runs = PhysicsRunCheck.runLoops(st);
        assertEquals(1, runs.size());
        assertTrue("Sonic runs the loop: " + runs.get(0), runs.get(0).passed);
    }

    /** Painted collision codes in the file stay 0 / 1 / 2 on the 240x320 build (the jar's 255 / 0 / 1 are converted on load). */
    @Test
    @SuppressWarnings("unchecked")
    public void collisionCodesOfTheTwentyPixelStages() throws Exception {
        Assume.assumeTrue("240x320 jar", mobile());
        for (int level : GameVariant.MOBILE.dayStages()) {
            Map<String, Object> root = unleashed.advance.stage.StageDescription.describe(level, true);
            Map<String, Object> sec = (Map<String, Object>) ((List<Object>) root.get("sections")).get(0);
            int[] count = new int[4];
            for (Object row : (List<Object>) sec.get("collision")) for (Object v : (List<Object>) row) count[((Number) v).intValue()]++;
            assertTrue("level " + level + " has solid tiles", count[1] > 0);
            assertEquals("level " + level + ": no unused code 3", 0, count[3]);
        }
    }
}
