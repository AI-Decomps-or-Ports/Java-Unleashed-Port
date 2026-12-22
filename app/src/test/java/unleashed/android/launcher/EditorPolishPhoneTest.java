package unleashed.android.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.view.MotionEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import unleashed.advance.stage.GameData;
import unleashed.editor.DocObject;
import unleashed.editor.DocPath;
import unleashed.editor.JavaStages;
import unleashed.editor.Palettes;
import unleashed.editor.Section;
import unleashed.editor.StageDoc;
import unleashed.editor.TestPlayTrailFile;

/**
 * The phone editor's polish round (WP-C): the hint strip that slides away, the map row with the limits
 * meter and the flow strip, the Duo's top tray down to its tabs with whole-word names, the finger taps,
 * holds (history list, play again, pins), the part options, the LINE handles and ROUND, the tile chips,
 * starters, the tour, coming back from a test-play where you were. Needs the player's jars (as
 * EditorPhoneTest); the pictures are game art, written only where POLISH_C_SHOTS points.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class EditorPolishPhoneTest {
    static boolean classic, mobile;
    static File shots;

    @BeforeClass
    public static void jars() throws Exception {
        String c = System.getProperty("unleashed.gameJar");
        if (c == null || c.isEmpty()) c = System.getenv("UNLEASHED_GAME_JAR");
        if (c == null || c.isEmpty()) c = "/home/claude/gamefiles/game.jar";
        String m = System.getenv("UNLEASHED_MOBILE_JAR");
        if (m == null || m.isEmpty()) m = "/home/claude/gamefiles/game_240x320_v125.jar";
        classic = new File(c).isFile();
        mobile = classic && new File(m).isFile();
        if (classic) GameData.installPath(new File(c));
        if (mobile) GameData.installAlternatePath(new File(m));
        JavaStages.install(null);
        String dir = System.getenv("POLISH_C_SHOTS");
        if (dir != null && !dir.isEmpty()) {
            shots = new File(dir);
            shots.mkdirs();
        }
    }

    @AfterClass
    public static void done() {
        GameData.installAlternate(null);
    }

    /** A host with its own editor folder, its settings in memory. */
    static final class Host implements EditorView.Host {
        final java.util.Map<String, String> prefs = new java.util.HashMap<>();
        final File dir;
        boolean first;
        StageDoc played;
        int[] playedFrom;
        int plays, trailsCleared;

        Host(String name) {
            dir = new File(System.getProperty("java.io.tmpdir"), "polish-c-" + name);
            dir.mkdirs();
            for (File f : dir.listFiles()) if (f.isFile()) f.delete();
        }

        @Override public void close() {}
        @Override public String save(StageDoc doc, String name) { return name != null ? name : "t.stage.json"; }
        @Override public List<String> files() { return new ArrayList<>(); }
        @Override public StageDoc open(String name) { return null; }
        @Override public String testPlay(StageDoc doc, int[] start) { played = doc; playedFrom = start; plays++; return null; }
        @Override public void vibrate() {}
        @Override public void askText(String title, String value, java.util.function.Consumer<String> done) { done.accept(null); }
        @Override public File editorDir() { return dir; }
        @Override public boolean firstRun() { return first; }
        @Override public String pref(String key, String otherwise) { return prefs.getOrDefault(key, otherwise); }
        @Override public void setPref(String key, String value) { prefs.put(key, value); }
        @Override public void clearTrail() { trailsCleared++; }
    }

    static void shot(android.view.View v, String name) throws Exception {
        Bitmap b = EditorPhoneTest.frame(v);
        if (shots == null) return;
        File f = new File(shots, name + ".png");
        try (FileOutputStream o = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    static EditorView view(StageDoc doc, int w, int h, Host host) {
        EditorView v = new EditorView(RuntimeEnvironment.getApplication(), host, doc);
        EditorPhoneTest.layout(v, w, h);
        EditorPhoneTest.frame(v);
        v.fit();
        EditorPhoneTest.frame(v);
        return v;
    }

    static void touch(EditorView v, int action, float x, float y) {
        EditorPhoneTest.touch(v, action, x, y);
    }

    /** Fingers at once: {x, y} each (screen px), the action for the last one. */
    static void fingers(EditorView v, int action, long down, float[]... at) {
        int n = at.length;
        MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[n];
        MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[n];
        for (int i = 0; i < n; i++) {
            pp[i] = new MotionEvent.PointerProperties();
            pp[i].id = i;
            pp[i].toolType = MotionEvent.TOOL_TYPE_FINGER;
            pc[i] = new MotionEvent.PointerCoords();
            pc[i].x = at[i][0];
            pc[i].y = at[i][1];
            pc[i].pressure = 1;
            pc[i].size = 1;
        }
        long t = android.os.SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(down, t, action, n, pp, pc, 0, 0, 1, 1, 0, 0, 0, 0);
        v.onTouchEvent(e);
        e.recycle();
    }

    /** The middle of a widget the chrome drew this frame whose box holds virtual point (vx, vy), in screen px. */
    static float[] screen(EditorView v, float vx, float vy) {
        return new float[] {vx * v.ui.scale, vy * v.ui.scale};
    }

    static int count(StageDoc d) {
        int n = 0;
        for (Section s : d.sections) n += s.objects.size();
        return n;
    }

    /** Item 3: the hint strip slides away after a few seconds and never covers the stage while drawing; "?" brings it back. */
    @Test
    public void hintSlidesAway() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        EditorView v = view(d, 2400, 1080, new Host("hint"));
        v.showHint();
        assertEquals(0f, v.hintOffset(), 0);
        shot(v, "hint-shown-2400x1080");
        v.hintAt -= EditorView.HINT_MS + EditorView.HINT_SLIDE_MS + 10;
        assertEquals(1f, v.hintOffset(), 0);
        shot(v, "hint-gone-2400x1080");
        // a touch on the stage sends a shown hint away
        v.showHint();
        float x = (EditorView.TOOLS_W + 300) * v.unit(), y = 250 * v.unit();
        touch(v, MotionEvent.ACTION_DOWN, x, y);
        assertTrue("the hint slides once the stage is touched", v.hintOffset() > 0 || v.hintAt < android.os.SystemClock.uptimeMillis() - EditorView.HINT_MS + 1);
        touch(v, MotionEvent.ACTION_UP, x, y);
        // a new tool shows its hint again
        v.setTool(EditorView.T_ERASE);
        assertEquals(0f, v.hintOffset(), 0);
    }

    /** Items 1, 3, 16: the map row (meter on the right, the map wider than the old stub) at the phone sizes; LIMITS opens. */
    @Test
    public void mapRowAndMeter() throws Exception {
        Assume.assumeTrue("game jar", classic);
        for (int level : JavaStages.LEVELS) {
            if (!JavaStages.available(level)) continue;
            StageDoc d = JavaStages.open(level);
            unleashed.editor.Budget b = unleashed.editor.Budget.of(d);
            for (int[] size : new int[][] {{2400, 1080}, {1920, 1080}, {800, 480}}) {
                EditorView v = view(d, size[0], size[1], new Host("map"));
                v.hintAt -= EditorView.HINT_MS + 1000;
                v.check();
                v.modal = EditorView.M_NONE;
                for (int k = 0; k < 600 && v.flow == null; k++) {
                    Thread.sleep(50);
                    ShadowLooper.idleMainLooper();
                }
                assertNotNull("CHECK makes the flow strip (off the UI thread)", v.flow);
                shot(v, EditorPhoneTest.slug(level) + "-" + size[0] + "x" + size[1] + "-map-row");
            }
            assertTrue("the meter knows " + EditorPhoneTest.slug(level), b.known);
        }
        StageDoc d = JavaStages.open(0);
        EditorView v = view(d, 2400, 1080, new Host("limits"));
        v.modal = EditorView.M_LIMITS;
        shot(v, "dialog-limits");
        v.modal = EditorView.M_NONE;
        v.check();
        shot(v, "dialog-check-with-tips");
    }

    /** Item 3: on a Duo the top screen's tray is only its tabs, and the stage's name and the caption are whole words. */
    @Test
    public void duoTopScreen() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(mobile ? JavaStages.MAZURI_1 : 0);
        EditorView v = view(d, 1920, 1080, new Host("duo"));
        float full = v.stageBottom();
        v.mapElsewhere = true;
        assertTrue(v.trayCollapsed());
        assertTrue("the stage gets the tray's room", v.stageBottom() > full + 60);
        v.fit();
        v.hintAt -= EditorView.HINT_MS + 1000;
        shot(v, "duo-top-1920x1080");
        String name = v.ui.fitWords(EditorUi.F_BOLD, 16, "MAZURI ACT 1", 1, v.ui.textW(EditorUi.F_BOLD, 16, "MAZURI AC", 1));
        assertEquals("whole words only", "MAZURI", name);
        float room = v.ui.textW(EditorUi.F_REG, 16, "PICK AN OBJECT, TAP TH", 0);
        assertEquals("a caption cut short ends at a clause", "PICK AN OBJECT", v.ui.fitPhrase(EditorUi.F_REG, 16, "PICK AN OBJECT, TAP THE STAGE", 0, room));
        String tip = v.ui.fitPhrase(EditorUi.F_BOLD, 16, "TIP: 6 LAUNCHERS IN A ROW FROM 2917,47 CARRY SONIC 624 PX WITH NO INPUT.", 1, 600);
        assertTrue("a label's colon is no break: " + tip, tip.startsWith("TIP: 6 LAUNCHERS"));
        assertEquals("a number's comma is no break", "FROM 2917,47 CARRY",
                v.ui.fitPhrase(EditorUi.F_REG, 16, "FROM 2917,47 CARRY SONIC", 0, v.ui.textW(EditorUi.F_REG, 16, "FROM 2917,47 CARRY SO", 0)));
        v.chooseTab(EditorView.TAB_OBJECTS);
        shot(v, "duo-top-1920x1080-objects");
        v.chooseTab(EditorView.TAB_SECTIONS);
        assertFalse("SECTIONS stays on the top screen", v.trayCollapsed());
        shot(v, "duo-top-1920x1080-sections");
    }

    /** Item 15: a two-finger tap undoes, a three-finger tap redoes; the view stays where it was. */
    @Test
    public void fingerTaps() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        EditorView v = view(d, 2400, 1080, new Host("fingers"));
        int[] st = EditorPhoneTest.startOf(d);
        v.editor.place(Palettes.objects().get(1), st[0] + 64, st[1] - 40);
        int n = count(d);
        float vx = v.viewX, z = v.zoom;
        float x = (EditorView.TOOLS_W + 300) * v.unit(), y = 250 * v.unit();
        long down = android.os.SystemClock.uptimeMillis();
        fingers(v, MotionEvent.ACTION_DOWN, down, new float[] {x, y});
        fingers(v, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), down, new float[] {x, y}, new float[] {x + 200, y});
        fingers(v, MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), down, new float[] {x, y}, new float[] {x + 200, y});
        fingers(v, MotionEvent.ACTION_UP, down, new float[] {x, y});
        assertEquals("two fingers: undo", n - 1, count(d));
        assertEquals(vx, v.viewX, 0.01f);
        assertEquals(z, v.zoom, 0.001f);
        down = android.os.SystemClock.uptimeMillis();
        fingers(v, MotionEvent.ACTION_DOWN, down, new float[] {x, y});
        fingers(v, MotionEvent.ACTION_POINTER_DOWN | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), down, new float[] {x, y}, new float[] {x + 200, y});
        fingers(v, MotionEvent.ACTION_POINTER_DOWN | (2 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), down, new float[] {x, y}, new float[] {x + 200, y}, new float[] {x + 100, y + 150});
        fingers(v, MotionEvent.ACTION_POINTER_UP | (2 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), down, new float[] {x, y}, new float[] {x + 200, y}, new float[] {x + 100, y + 150});
        fingers(v, MotionEvent.ACTION_POINTER_UP | (1 << MotionEvent.ACTION_POINTER_INDEX_SHIFT), down, new float[] {x, y}, new float[] {x + 200, y});
        fingers(v, MotionEvent.ACTION_UP, down, new float[] {x, y});
        assertEquals("three fingers: redo", n, count(d));
    }

    /** Items 5 and 10: holding UNDO opens the steps, a tap on one goes back to it; holding PLAY plays again from the same place. */
    @Test
    public void holdsOnTheTopBar() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        Host host = new Host("holds");
        EditorView v = view(d, 2400, 1080, host);
        int[] st = EditorPhoneTest.startOf(d);
        int n = count(d);
        for (int i = 0; i < 3; i++) v.editor.place(Palettes.objects().get(1), st[0] + 64 + 48 * i, st[1] - 40);
        // UNDO is the first of the bar's right-hand buttons: find it from the frame's widgets
        android.graphics.RectF undo = null, play = null;
        EditorPhoneTest.frame(v);
        for (android.graphics.RectF r : v.ui.focusables) {
            if (r.top < 10 && r.left > v.ui.vw / 3 && (undo == null || r.left < undo.left)) undo = r;
            if (r.top < 10 && (play == null || r.left > play.left)) play = r;
        }
        assertNotNull(undo);
        float ux = undo.centerX() * v.ui.scale, uy = undo.centerY() * v.ui.scale;
        touch(v, MotionEvent.ACTION_DOWN, ux, uy);
        ShadowLooper.idleMainLooper(EditorView.LONG_PRESS_MS + 50, java.util.concurrent.TimeUnit.MILLISECONDS);
        EditorPhoneTest.frame(v);
        touch(v, MotionEvent.ACTION_UP, ux, uy);
        assertEquals("the hold opened the steps", EditorView.M_HISTORY, v.modal);
        assertEquals("and didn't undo as well", n + 3, count(d));
        shot(v, "dialog-history");
        // back to before the three parts: the "AS IT WAS OPENED" entry is the last of the newest-first list
        v.flash.jumpTo(v.editor, -1, System.currentTimeMillis());
        v.modal = EditorView.M_NONE;
        assertEquals(n, count(d));
        // PLAY AGAIN: nothing yet, then the same start as last time
        v.playAgain();
        assertEquals(0, host.plays);
        v.startPlay(500, 300);
        v.playAgain();
        assertEquals(2, host.plays);
        assertEquals(500, host.playedFrom[0]);
        v.startPlay(-2, -2);
        v.playAgain();
        assertNull("again from the stage's own start", host.playedFrom);
        // a slow tap (held, no hold use) on a dialog button still taps
        v.modal = EditorView.M_HELP;
        EditorPhoneTest.frame(v);
        android.graphics.RectF got = null;
        for (android.graphics.RectF r : v.ui.focusables) if (got == null || r.right > got.right || r.right == got.right && r.bottom > got.bottom) got = r;
        float gx = got.centerX() * v.ui.scale, gy = got.centerY() * v.ui.scale;
        touch(v, MotionEvent.ACTION_DOWN, gx, gy);
        ShadowLooper.idleMainLooper(EditorView.LONG_PRESS_MS + 50, java.util.concurrent.TimeUnit.MILLISECONDS);
        EditorPhoneTest.frame(v);
        touch(v, MotionEvent.ACTION_UP, gx, gy);
        EditorPhoneTest.frame(v);
        assertEquals("GOT IT still closes on a slow tap", EditorView.M_NONE, v.modal);
    }

    /** Item 8: holding a part in the tray pins it (it comes first), again unpins it; item 14: the tile chips filter the tray. */
    @Test
    public void pinsAndTileChips() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        EditorView v = view(d, 2400, 1080, new Host("pins"));
        v.chooseTab(EditorView.TAB_OBJECTS);
        v.buildGroup = 2; // a group, not the recent row
        EditorPhoneTest.frame(v);
        Palettes.ObjectEntry third = v.shownObjects().get(2);
        float u = v.unit();
        float tx = (8 + 2 * v.cellW() + v.cellW() / 2) * u, ty = (v.itemsTop() + 30) * u;
        touch(v, MotionEvent.ACTION_DOWN, tx, ty);
        ShadowLooper.idleMainLooper(EditorView.LONG_PRESS_MS + 50, java.util.concurrent.TimeUnit.MILLISECONDS);
        touch(v, MotionEvent.ACTION_UP, tx, ty);
        assertTrue("pinned", v.pins.pinned(third));
        assertTrue("the pin says so", v.toastShowing() && v.toast.startsWith("PINNED "));
        v.buildGroup = -1;
        assertEquals("pinned first", third, v.shownObjects().get(0));
        shot(v, "tray-objects-pinned");
        v.pins.toggle(third);
        assertFalse(v.pins.pinned(third));
        // tiles: SOLID shows only solid tiles; a held tile's ground line in the caption
        v.chooseTab(EditorView.TAB_TILES);
        assertFalse("a tab change clears the OBJECTS tab's pin message", v.toastShowing());
        int all = v.itemCount();
        v.tileGroup = Palettes.TileGroup.SOLID;
        int solid = v.itemCount();
        assertTrue("SOLID is fewer than ALL", solid > 0 && solid < all);
        for (int i = 0; i < solid; i++) assertEquals(Palettes.TileGroup.SOLID, Palettes.group(d.tileset, v.shownTiles(1).get(i)));
        v.trayHoldAt(8 + v.cellW() / 2, v.itemsTop() + 10);
        assertNotNull(v.heldTile);
        assertEquals("the held tile is the brush", v.heldTile.tile, v.editor.brushTile);
        shot(v, "tray-tiles-solid-held");
        v.chooseTab(EditorView.TAB_OBJECTS);
        assertNull("a tab change clears the held tile's ground line", v.heldTile);
        v.chooseTab(EditorView.TAB_TILES);
        v.tileGroup = Palettes.TileGroup.ALL;
        EditorView s = view(d, 800, 480, new Host("pins-small"));
        s.chooseTab(EditorView.TAB_TILES);
        shot(s, "tray-tiles-chips-800x480");
        if (mobile) {
            EditorView m = view(JavaStages.open(JavaStages.MAZURI_1), 2400, 1080, new Host("pins-mobile"));
            m.chooseTab(EditorView.TAB_TILES);
            shot(m, "tray-tiles-chips-mobile-2400x1080");
        }
    }

    /** Item 9: COPY puts the same part beside it, SAME KIND picks every one of its kind. */
    @Test
    public void partOptions() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        EditorView v = view(d, 2400, 1080, new Host("options"));
        DocObject spring = null;
        for (DocObject o : d.sections.get(0).objects) if (o.type() == unleashed.advance.stage.StageObject.Kind.SPRING) { spring = o; break; }
        assertNotNull(spring);
        int n = count(d);
        v.selectObject(spring);
        EditorPhoneTest.frame(v);
        shot(v, "inspector-options-2400x1080");
        EditorView s = view(d, 800, 480, new Host("options-small"));
        s.selectObject(spring);
        shot(s, "inspector-options-800x480");
        v.copyPart(spring);
        assertEquals(n + 1, count(d));
        DocObject c = v.editor.selectedObject;
        assertTrue(c != spring && c.kind == spring.kind && java.util.Arrays.equals(c.params, spring.params));
        v.editor.history.undo();
        assertEquals(n, count(d));
        v.pickSameKind(spring);
        int same = 0;
        for (Section sec : d.sections) for (DocObject o : sec.objects) if (o.kind == spring.kind) same++;
        assertEquals(same, v.editor.picked.size());
        assertEquals(EditorView.T_SELECT, v.tool);
        shot(v, "same-kind-picked");
    }

    /** Item 17: a drawn curve keeps handles; dragging the bow reshapes it in one undo step; ROUND makes a corner a curve. */
    @Test
    public void lineHandlesAndRound() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        EditorView v = view(d, 2400, 1080, new Host("lines"));
        v.view = unleashed.editor.EditorViews.View.PRO;
        v.setTool(EditorView.T_LINE);
        v.lineMode = EditorView.LINE_CURVE;
        int[] st = EditorPhoneTest.startOf(d);
        v.zoom = 3;
        v.centreOn(st[0] + 120, st[1] - 60);
        EditorPhoneTest.frame(v);
        float x0 = v.screenX(st[0] + 40), y0 = v.screenY(st[1] - 40), x1 = v.screenX(st[0] + 200), y1 = v.screenY(st[1] - 40);
        touch(v, MotionEvent.ACTION_DOWN, x0, y0);
        for (int i = 1; i <= 4; i++) touch(v, MotionEvent.ACTION_MOVE, x0 + (x1 - x0) * i / 4, y1);
        touch(v, MotionEvent.ACTION_UP, x1, y1);
        assertNotNull("the curve was drawn", v.lineSection());
        List<int[]> hs = v.lineHandles();
        assertEquals("two ends and the bow", 3, hs.size());
        DocPath before = v.lineMade;
        int steps = v.editor.history.steps();
        int[] bowH = hs.get(2);
        float hx = v.screenX(bowH[1]), hy = v.screenY(bowH[2]);
        touch(v, MotionEvent.ACTION_DOWN, hx, hy);
        assertEquals(3, v.handle);
        for (int i = 1; i <= 4; i++) touch(v, MotionEvent.ACTION_MOVE, hx, hy - 20 * v.zoom * i / 4);
        touch(v, MotionEvent.ACTION_UP, hx, hy - 20 * v.zoom);
        assertTrue("reshaped", v.lineMade != before && v.lineSection() != null);
        assertEquals("one step", steps + 1, v.editor.history.steps());
        shot(v, "line-handles-curve");
        // ROUND on the middle point of a fresh two-segment slope
        Section sec = v.lineSection();
        DocPath p = v.lineMade;
        int mid = p.points() / 2, pts = p.points();
        unleashed.editor.Editor.PathHit h = v.editor.pathAt(sec.px() + p.xs[mid], sec.py() + p.ys[mid], 2);
        assertNotNull(h);
        if (h.vertex > 0 && h.vertex < pts - 1) {
            v.roundCorner(h);
            assertEquals(pts + 5, p.points());
        }
    }

    /** Item 19: the ghost of a part over the stage while it is dragged from the tray (drawn, no error); item 12: the tool icons. */
    @Test
    public void ghostAndIcons() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        EditorView v = view(d, 2400, 1080, new Host("ghost"));
        v.chooseTab(EditorView.TAB_OBJECTS);
        EditorPhoneTest.frame(v);
        float u = v.unit();
        float tx = (8 + v.cellW() / 2) * u, ty = (v.itemsTop() + 30) * u;
        touch(v, MotionEvent.ACTION_DOWN, tx, ty);
        touch(v, MotionEvent.ACTION_MOVE, tx, ty - 120 * u);
        touch(v, MotionEvent.ACTION_MOVE, tx + 700, 280 * u);
        assertTrue(v.partDrag);
        shot(v, "ghost-dragging-a-part");
        touch(v, MotionEvent.ACTION_UP, tx + 700, 280 * u);
        assertFalse(v.partDrag);
        for (unleashed.editor.Icons.Icon ic : unleashed.editor.Icons.Icon.values()) {
            int on = 0;
            for (int px : unleashed.editor.Icons.mono(ic, 0xFFFFFFFF)) if (px != 0) on++;
            assertTrue("icon " + ic + " has pixels", on > 0);
        }
    }

    /** Item 11: NEW offers the starters; a SHORT COURSE opens unsaved. Item 6: the tour's cards with TOCK, then seen. */
    @Test
    public void startersAndTour() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        Host host = new Host("tour");
        host.first = true;
        EditorView v = view(d, 2400, 1080, host);
        assertEquals("the first run shows the tour", EditorView.M_TOUR, v.modal);
        for (int i = 0; i < v.tourCards.size(); i++) {
            v.tourCard = i;
            shot(v, "tour-card-" + (i + 1) + "-" + v.tourCards.get(i).id);
            assertNotNull("card " + v.tourCards.get(i).id + " points at a button on screen", v.anchors.get(v.tourCards.get(i).target));
        }
        EditorView s = view(d, 800, 480, new Host("tour-small"));
        s.startTour();
        s.tourCard = 1;
        shot(s, "tour-card-2-800x480");
        v.endTour();
        assertTrue(unleashed.editor.Tour.seen(host.dir));
        assertEquals(EditorView.M_NONE, v.modal);
        v.modal = EditorView.M_NEW;
        v.newKind = unleashed.editor.Starters.Kind.SHORT_COURSE.ordinal();
        shot(v, "dialog-new-starters");
        v.makeStarter(unleashed.editor.Starters.Kind.SHORT_COURSE, 0);
        for (int k = 0; k < 600 && v.makingStarter; k++) {
            Thread.sleep(50);
            ShadowLooper.idleMainLooper();
        }
        assertFalse("the starter was made off the UI thread", v.makingStarter);
        assertTrue("it opens unsaved", v.editor.version() != v.savedVersion);
        assertTrue(v.editor.doc() != d);
        v.modal = EditorView.M_NONE;
        v.fitAll();
        shot(v, "starter-short-course");
    }

    /** Item 5 and 2: the state a recreated screen gets back, and the trail read after a test-play. */
    @Test
    public void backFromTestPlay() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        Host host = new Host("back");
        EditorView v = view(d, 2400, 1080, host);
        v.zoom = 2.5f;
        v.viewX = 812;
        v.viewY = 40;
        v.setTool(EditorView.T_RINGS);
        DocObject first = d.sections.get(0).objects.get(3);
        v.selectObject(first);
        v.startPlay(400, 300);
        android.os.Bundle b = new android.os.Bundle();
        v.saveState(b);
        EditorView w = view(d, 2400, 1080, host);
        w.restoreState(b);
        assertEquals(2.5f, w.zoom, 0.001f);
        assertEquals(812, w.viewX, 0.01f);
        assertEquals(EditorView.T_RINGS, w.tool);
        assertEquals(first, w.editor.selectedObject);
        assertTrue(w.lastPlaySet);
        assertEquals(400, w.lastPlay[0]);
        // the trail as the game writes it: feet positions, a death, the goal
        int[] st = EditorPhoneTest.startOf(d);
        StringBuilder t = new StringBuilder();
        for (int i = 0; i < 200; i++) t.append("P ").append(st[0] + i * 6).append(' ').append(st[1]).append('\n');
        t.append("D ").append(st[0] + 1200).append(' ').append(st[1]).append('\n');
        File dir = new File(host.dir, "testplay");
        dir.mkdirs();
        TestPlayTrailFile.Trail parsed = TestPlayTrailFile.parse("L " + JavaStages.levelOf(d) + " " + d.tile + "\n" + t);
        w.backFromPlay(parsed);
        assertTrue(w.showTrail);
        assertFalse(parsed.isEmpty());
        assertEquals(parsed.points.size(), w.trail.size());
        assertEquals(1, w.deaths.size());
        assertNotNull(w.flow);
        assertTrue(w.flow.fromTrail);
        w.inspectorOpen = false;
        w.editor.selectedObject = null;
        w.centreOn(st[0] + 600, st[1] - 40);
        shot(w, "back-from-play-trail");
        w.clearTrail();
        assertTrue(w.trail.isEmpty());
        assertEquals(1, host.trailsCleared);
    }
}
