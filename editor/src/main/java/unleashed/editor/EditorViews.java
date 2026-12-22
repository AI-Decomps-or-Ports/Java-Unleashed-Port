package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.physics.Player;
import unleashed.advance.physics.Tuning;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.Stage;

/**
 * The editor's two views (docs/EDITOR-V125-PLAN.md, 4 and 4b), shared by the PC and phone editors:
 * <ul>
 * <li><b>BUILD</b> (Mario Maker's side): big part icons by group with the recent parts, tiles, the eraser,
 * tap a placed part to change it ({@link PartCycle}), TIDY ({@link Tidy}), undo with a flash and the
 * mascot ({@link UndoFlash}, {@link Mascot}), PLAY. Only the simple tools.</li>
 * <li><b>PRO</b> (the Sonic editors' side: SonLVL, RetroED, SRB2's tools): every tool, and its modes:
 * LAYERS / CHUNK, COLLISION A / B with the ground angles, PROPERTIES, LOOPS &amp; SWITCHES (gates),
 * RINGS, CAMERA &amp; SIZE, MARKERS, TEST FROM HERE WITH SPEED.</li>
 * </ul>
 * Both views edit the same stage; switching never changes data.
 */
public final class EditorViews {
    private EditorViews() {}

    public enum View { BUILD, PRO }

    /** The PRO view's modes (one tool button each, with its own options strip). */
    public enum ProMode {
        LAYERS("LAYERS / CHUNKS"), COLLISION_A("COLLISION A"), COLLISION_B("COLLISION B"), PROPERTIES("PROPERTIES"),
        GATES("LOOPS & SWITCHES"), RINGS("RINGS"), CAMERA("CAMERA & SIZE"), MARKERS("MARKERS");

        public final String title;

        ProMode(String title) {
            this.title = title;
        }
    }

    /** The editors' tools by name (the PC's EditorCanvas.Tool, the phone's tool list use the same names). */
    public static final String[] BUILD_TOOLS = {"BRUSH", "ERASE", "FILL", "SELECT", "OBJECT", "RINGS", "STAMP"};
    public static final String[] PRO_ONLY_TOOLS = {"LINE", "CURVE", "LOOP", "POINTS"};

    /** Whether a tool is offered in a view (PRO: all of them). */
    public static boolean offers(View v, String tool) {
        if (v == View.PRO) return true;
        for (String t : PRO_ONLY_TOOLS) if (t.equals(tool)) return false;
        return true;
    }

    // ------------------------------------------------------------------ test from here with speed

    /** TEST FROM HERE WITH SPEED: standing, running, at full boost. */
    public enum Speed {
        STAND("STANDING"), RUN("RUNNING"), BOOST("FULL BOOST");

        public final String title;

        Speed(String title) {
            this.title = title;
        }
    }

    /**
     * A test-play run from (x, y) already moving: {@code left} picks the way. RUNNING starts at the top
     * running speed, FULL BOOST at the boost speed with a full gauge (so a loop or a jump can be tried
     * without a run-up). The real runner and physics, as {@link TestPlay.Run}.
     */
    public static TestPlay.Run runWithSpeed(StageDoc doc, int x, int y, Speed speed, boolean left, boolean sound) throws java.io.IOException {
        TestPlay.Run run = new TestPlay.Run(doc, x, y, sound);
        if (speed != Speed.STAND) {
            Tuning t = Tuning.unleashed();
            Player p = run.session.stage().player();
            int v = speed == Speed.BOOST ? t.boostSpeed : t.topSpeed;
            if (speed == Speed.BOOST) p.setBoostEnergy(t.boostEnergyMax);
            p.launch(left ? -v : v, 0);
        }
        return run;
    }

    // ------------------------------------------------------------------ COLLISION A / B: ground angles

    /**
     * The ground angle of each tile cell of the built stage's collision layer (0 or 1), as SonLVL / RetroED
     * show them: for each cell with a top surface, {cell x, cell y, angle in degrees (0 flat, + rising to
     * the right)}, from the surface heights at the cell's two edges. Cells inside the box {l, t, r, b}
     * (stage px) only.
     */
    public static List<int[]> angles(Stage built, int layer, int tile, int[] box) {
        List<int[]> out = new ArrayList<int[]>();
        CollisionMap m = built.collision();
        int c0 = Math.max(0, box[0] / tile), c1 = Math.min(m.width() / tile - 1, box[2] / tile);
        int r0 = Math.max(0, box[1] / tile), r1 = Math.min(m.height() / tile - 1, box[3] / tile);
        for (int cy = r0; cy <= r1; cy++) {
            for (int cx = c0; cx <= c1; cx++) {
                // one pixel in from each edge: a ground line's end pixel may be left open by the loader
                int a = top(m, cx * tile + 1, cy * tile, tile, layer), b = top(m, cx * tile + tile - 2, cy * tile, tile, layer);
                if (a < 0 || b < 0) continue;
                if (a == 0 && b == 0 && cy > 0 && top(m, cx * tile + tile / 2, (cy - 1) * tile, tile, layer) >= 0) continue; // under ground
                double deg = Math.toDegrees(Math.atan2(a - b, tile - 3));
                out.add(new int[] {cx, cy, (int) Math.round(deg)});
            }
        }
        return out;
    }

    /** The first solid row of a column inside the cell (0 .. tile - 1), or -1. */
    private static int top(CollisionMap m, int x, int y0, int tile, int layer) {
        for (int y = 0; y < tile; y++) if (m.solid(x, y0 + y, layer) != CollisionMap.EMPTY) return y;
        return -1;
    }

    // ------------------------------------------------------------------ CAMERA & SIZE, MARKERS

    /** The camera regions (kind 106) with their boxes in stage px {l, t, r, b} and section: for drawing and dragging. */
    public static List<Object[]> cameraBoxes(StageDoc doc) {
        List<Object[]> out = new ArrayList<Object[]>();
        for (Section s : doc.sections) {
            for (DocObject o : s.objects) {
                if (o.kind != 106) continue;
                int[] r = o.region();
                if (r == null) continue;
                out.add(new Object[] {s, o, new int[] {s.px() + r[0], s.py() + r[1], s.px() + r[2], s.py() + r[3]}});
            }
        }
        return out;
    }

    /** Sets a camera region's size (one undo step): its width and height params. */
    public static void resizeCamera(Editor ed, DocObject o, int w, int h) {
        ed.setParam(o, 0, Math.max(ed.doc().tile, w));
        ed.setParam(o, 1, Math.max(ed.doc().tile, h));
    }

    /** MARKERS: the start (with the way it faces), the checkpoints numbered left to right, the goal. */
    public static List<String[]> markers(StageDoc doc) {
        List<String[]> out = new ArrayList<String[]>();
        for (Object[] so : doc.starts()) {
            Section s = (Section) so[0];
            DocObject o = (DocObject) so[1];
            out.add(new String[] {"START " + (o.flipped() ? "<" : ">"), String.valueOf(s.px() + o.x), String.valueOf(s.py() + o.y)});
        }
        List<int[]> cps = new ArrayList<int[]>();
        for (Object[] so : doc.all(o -> o.kind == 26)) {
            Section s = (Section) so[0];
            DocObject o = (DocObject) so[1];
            cps.add(new int[] {s.px() + o.x, s.py() + o.y});
        }
        java.util.Collections.sort(cps, (a, b) -> Integer.compare(a[0], b[0]));
        for (int i = 0; i < cps.size(); i++) out.add(new String[] {"CHECKPOINT " + (i + 1), String.valueOf(cps.get(i)[0]), String.valueOf(cps.get(i)[1])});
        for (Object[] so : doc.goals()) {
            Section s = (Section) so[0];
            DocObject o = (DocObject) so[1];
            out.add(new String[] {"GOAL", String.valueOf(s.px() + o.x), String.valueOf(s.py() + o.y)});
        }
        return out;
    }

    // ------------------------------------------------------------------ LAYERS / CHUNKS

    /** The stage in chunks of about 128 px (whole tiles): {chunk col, chunk row, distinct tile ids} per chunk with tiles. */
    public static List<int[]> chunks(StageDoc doc) {
        int n = Math.max(1, Math.round(128f / doc.tile));
        List<int[]> out = new ArrayList<int[]>();
        int cols = (doc.widthTiles() + n - 1) / n, rows = (doc.heightTiles() + n - 1) / n;
        for (int cy = 0; cy < rows; cy++) {
            for (int cx = 0; cx < cols; cx++) {
                java.util.Set<Integer> ids = new java.util.HashSet<Integer>();
                for (int ty = cy * n; ty < cy * n + n; ty++) {
                    for (int tx = cx * n; tx < cx * n + n; tx++) {
                        Section s = doc.sectionAt(tx, ty);
                        if (s == null) continue;
                        int t = s.tile(tx - s.ox, ty - s.oy);
                        if (t >= 0) ids.add(t | s.flip(tx - s.ox, ty - s.oy) << 8);
                    }
                }
                if (!ids.isEmpty()) out.add(new int[] {cx, cy, ids.size()});
            }
        }
        return out;
    }

    /** The chunk under stage pixel (x, y) as a tile rectangle {col0, row0, col1, row1}, for selecting it (then STAMP or copy). */
    public static int[] chunkAt(StageDoc doc, int x, int y) {
        int n = chunkTiles(doc), t = doc.tile;
        int cx = Math.floorDiv(Math.floorDiv(x, t), n), cy = Math.floorDiv(Math.floorDiv(y, t), n);
        int c0 = cx * n, r0 = cy * n;
        return new int[] {c0, r0, Math.min(doc.widthTiles() - 1, c0 + n - 1), Math.min(doc.heightTiles() - 1, r0 + n - 1)};
    }

    /** Tiles per chunk side (8 at 16 px, 6 at 20 px). */
    public static int chunkTiles(StageDoc doc) {
        return Math.max(1, Math.round(128f / doc.tile));
    }
}
