package unleashed.android.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.MotionEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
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
import unleashed.advance.stage.StageObject.Kind;
import unleashed.editor.DocObject;
import unleashed.editor.Palettes;
import unleashed.editor.Section;
import unleashed.editor.Sections;
import unleashed.editor.StageDoc;

/**
 * The phone stage editor's screens and touch handling, rendered with Robolectric's native
 * graphics. Needs the player's game jar for the tiles and sprites (-Dunleashed.gameJar,
 * UNLEASHED_GAME_JAR or /home/claude/gamefiles/game.jar); skipped without it. Pictures (game art)
 * go to /tmp/editor2 (or -Deditor.shots).
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class EditorShotTest {
    static boolean haveJar;
    static final int W = 2400, H = 1080;

    @BeforeClass
    public static void jar() throws Exception {
        String path = System.getProperty("unleashed.gameJar");
        if (path == null || path.isEmpty()) path = System.getenv("UNLEASHED_GAME_JAR");
        if (path == null || path.isEmpty()) path = "/home/claude/gamefiles/game.jar";
        File jar = new File(path);
        haveJar = jar.isFile();
        if (haveJar) GameData.installPath(jar);
    }

    static final class FakeHost implements EditorView.Host {
        final List<String> saved = new ArrayList<>();
        boolean closed;
        @Override public void close() { closed = true; }
        @Override public String save(StageDoc doc, String name) { String n = name != null ? name : "test-" + saved.size() + ".stage.json"; saved.add(n); return n; }
        @Override public List<String> files() { return new ArrayList<>(saved); }
        @Override public StageDoc open(String name) { return null; }
        @Override public void share(String name) {}
        @Override public void importFile() {}
        @Override public void vibrate() {}
        String answer;
        @Override public void askText(String title, String value, java.util.function.Consumer<String> done) { done.accept(answer); }
        @Override public File editorDir() { File d = new File(System.getProperty("java.io.tmpdir"), "editor-shot-home"); d.mkdirs(); return d; }
        boolean first;
        @Override public boolean firstRun() { return first; }
    }

    static File dir() {
        File d = new File(System.getProperty("editor.shots", "/tmp/editor2"));
        d.mkdirs();
        return d;
    }

    static void layout(android.view.View v, int w, int h) {
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
    }

    static void shot(android.view.View v, String name) throws Exception {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        try (FileOutputStream o = new FileOutputStream(new File(dir(), name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    EditorView view(StageDoc doc) {
        return view(doc, W, H, new FakeHost());
    }

    EditorView view(StageDoc doc, int w, int h, FakeHost host) {
        EditorView v = new EditorView(RuntimeEnvironment.getApplication(), host, doc);
        layout(v, w, h);
        // one frame so the Ui knows its scale and widgets
        v.draw(new Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)));
        v.fit();
        return v;
    }

    static void key(EditorView v, int code) {
        v.onKeyDown(code, new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, code));
        v.onKeyUp(code, new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, code));
    }

    static Palettes.ObjectEntry entry(String name) {
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.name.equals(name)) return e;
        throw new AssertionError(name);
    }

    /** Every new screen at the S24 FE's shape (2340 x 1080) and the Retroid's (1920 x 1080). */
    @Test
    public void polishScreens() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        for (int[] size : new int[][] {{2340, 1080}, {1920, 1080}}) {
            String tag = size[0] + "x" + size[1];
            FakeHost host = new FakeHost();
            host.first = true;
            EditorView v = view(StageDoc.fromOriginal(0), size[0], size[1], host);
            assertEquals("first run: the help", EditorView.M_HELP, v.modal);
            shot(v, "phone-" + tag + "-01-first-run-help");
            v.back();
            assertEquals(EditorView.M_NONE, v.modal);
            // enemies in the tray, what they do on the stage
            v.tab = EditorView.TAB_OBJECTS;
            v.setTool(EditorView.T_OBJECT);
            v.objectGroup = Palettes.Category.ENEMIES.ordinal();
            assertEquals(5, v.shownObjects().size());
            for (Section s : v.editor.doc().sections) for (DocObject o : s.objects) if (o.type() == Kind.ENEMY && v.editor.selectedObject == null) {
                v.editor.selectedObject = o;
                v.zoom = 4;
                v.centreOn(s.px() + o.x, s.py() + o.y - 20);
            }
            v.objectBrush = v.shownObjects().get(0);
            shot(v, "phone-" + tag + "-02-enemies");
            v.editor.selectedObject = null;
            // spring arcs and a search
            v.objectGroup = -1;
            v.objectQuery = "spring";
            assertTrue(v.shownObjects().size() >= 8);
            for (Section s : v.editor.doc().sections) for (DocObject o : s.objects) if (o.type() == Kind.SPRING && o.param(1, 0) == 18) {
                v.zoom = 3;
                v.centreOn(s.px() + o.x, s.py() + o.y - 100);
            }
            shot(v, "phone-" + tag + "-03-spring-arcs-find");
            v.objectQuery = "";
            // a runway; rings drawn with a drag (an arc)
            Section run = v.editor.addSection(0, true, Sections.Mode.RUNWAY, 80);
            int floor = Sections.floorY(v.editor.doc(), run, false);
            v.zoom = 3;
            v.centreOn(run.px() + 200, run.py() + floor - 60);
            v.setTool(EditorView.T_RINGS);
            v.ringShape = unleashed.editor.RingTool.Shape.ARC;
            float[] a = at(v, run.px() + 80, run.py() + floor - 24), b = at(v, run.px() + 320, run.py() + floor - 24);
            touch(v, MotionEvent.ACTION_DOWN, a[0], a[1]);
            for (int i = 1; i <= 6; i++) touch(v, MotionEvent.ACTION_MOVE, a[0] + (b[0] - a[0]) * i / 6, a[1]);
            shot(v, "phone-" + tag + "-04-ring-arc-drag");
            touch(v, MotionEvent.ACTION_UP, b[0], b[1]);
            int rings = 0;
            for (DocObject o : run.objects) if (o.kind == 6) rings++;
            assertTrue("rings placed: " + rings, rings >= 8);
            // a slope line, then its points
            v.setTool(EditorView.T_LINE);
            float[] c = at(v, run.px() + 400, run.py() + floor - 1), d = at(v, run.px() + 560, run.py() + floor - 64);
            touch(v, MotionEvent.ACTION_DOWN, c[0], c[1]);
            for (int i = 1; i <= 6; i++) touch(v, MotionEvent.ACTION_MOVE, c[0] + (d[0] - c[0]) * i / 6, c[1] + (d[1] - c[1]) * i / 6);
            touch(v, MotionEvent.ACTION_UP, d[0], d[1]);
            assertEquals(1, run.paths.size());
            v.setTool(EditorView.T_POINTS);
            v.pickedVertex = v.editor.pathAt(run.px() + run.paths.get(0).xs[1], run.py() + run.paths.get(0).ys[1], 2);
            v.centreOn(run.px() + 480, run.py() + floor - 40);
            shot(v, "phone-" + tag + "-05-line-points");
            // stamps
            v.tab = EditorView.TAB_STAMPS;
            v.setTool(EditorView.T_STAMP);
            v.stampBrush = v.stamps.get(0);
            float[] e = at(v, run.px() + 900, run.py() + floor);
            touch(v, MotionEvent.ACTION_DOWN, e[0], e[1]);
            touch(v, MotionEvent.ACTION_UP, e[0], e[1]);
            v.editor.clearSelection();
            v.zoom = 2;
            v.centreOn(run.px() + 900, run.py() + floor - 80);
            shot(v, "phone-" + tag + "-06-stamps");
            // several objects picked: the bar lines them up
            v.setTool(EditorView.T_SELECT);
            for (DocObject o : run.objects) if (o.kind == 6 && v.editor.picked.size() < 4) v.editor.picked.add(o);
            v.zoom = 3;
            v.centreOn(run.px() + 200, run.py() + floor - 60);
            shot(v, "phone-" + tag + "-07-many-objects");
            v.editor.picked.clear();
            // the dialogs
            v.modal = EditorView.M_VIEW;
            shot(v, "phone-" + tag + "-08-view");
            v.targets = unleashed.editor.Navigator.targets(v.editor.doc(), null);
            v.modal = EditorView.M_GO;
            shot(v, "phone-" + tag + "-09-go-to");
            v.modal = EditorView.M_NONE;
            v.check();
            assertEquals(EditorView.M_CHECK, v.modal);
            shot(v, "phone-" + tag + "-10-check-problems");
            v.modal = EditorView.M_PLAY;
            shot(v, "phone-" + tag + "-11-play-from");
            v.modal = EditorView.M_NONE;
            // test-play with the numbers; restart; the trail after
            v.startPlay(run.px() + 24, run.py() + floor - 30);
            v.router.press(1, 54);
            v.stepPlay(120);
            shot(v, "phone-" + tag + "-12-test-play-numbers");
            v.router.release(1);
            v.restartPlay();
            v.stepPlay(5);
            assertEquals(run.px() + 24, v.session.stage().player().x(), 24);
            v.router.press(1, 54);
            v.stepPlay(100);
            v.back();
            assertNull(v.session);
            assertTrue("trail kept", v.trail.size() > 50);
            v.zoom = 2;
            v.centreOn(run.px() + 200, run.py() + floor - 40);
            shot(v, "phone-" + tag + "-13-trail");
            // the controller cursor
            v.setTool(EditorView.T_PAINT);
            v.editor.brushTile = unleashed.editor.Palettes.tiles(v.editor.doc().tileset, 1).get(4).tile;
            key(v, android.view.KeyEvent.KEYCODE_DPAD_RIGHT);
            assertTrue(v.cursorOn);
            key(v, android.view.KeyEvent.KEYCODE_DPAD_RIGHT);
            key(v, android.view.KeyEvent.KEYCODE_BUTTON_A);
            int cx = Math.floorDiv(v.cursorX, 16), cy = Math.floorDiv(v.cursorY, 16);
            Section under = v.editor.doc().sectionAt(cx, cy);
            assertEquals(v.editor.brushTile, under.tile(cx - under.ox, cy - under.oy));
            key(v, android.view.KeyEvent.KEYCODE_BUTTON_R1);
            assertEquals(EditorView.T_ERASE, v.tool);
            shot(v, "phone-" + tag + "-14-controller-cursor");
            // leaving with unsaved changes asks
            v.back();
            v.back();
            assertEquals(EditorView.M_UNSAVED, v.modal);
            shot(v, "phone-" + tag + "-15-unsaved");
            v.modal = EditorView.M_NONE;
            v.keepVersion();
            v.versionList = v.versions().list(v.editor.doc().name);
            assertFalse(v.versionList.isEmpty());
            v.modal = EditorView.M_VERSIONS;
            shot(v, "phone-" + tag + "-16-versions");
            v.modal = EditorView.M_NONE;
            // the Duo's second screen: the map
            EditorDuoScreen.MapView map = new EditorDuoScreen.MapView(RuntimeEnvironment.getApplication(), v);
            layout(map, 1240, 1080);
            shot(map, "phone-" + tag + "-17-duo-map");
        }
    }

    static void touch(EditorView v, int action, float x, float y) {
        long t = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(t, t, action, x, y, 0);
        v.onTouchEvent(e);
        e.recycle();
    }

    /** Screen x, y of stage pixel (x, y). */
    static float[] at(EditorView v, float x, float y) {
        return new float[] {v.screenX(x), v.screenY(y)};
    }

    @Test
    public void screens() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        // the launcher's main menu with the new entry
        LauncherView home = new LauncherView(RuntimeEnvironment.getApplication(), new LauncherView.Actions() {
            public void chooseGameFile() {}
            public void musicChanged() {}
            public void editTouchLayout() {}
            public void play() {}
            public void quit() {}
        }, new File(RuntimeEnvironment.getApplication().getFilesDir(), "game"), "0.1");
        home.screen = LauncherView.S_HOME;
        layout(home, W, H);
        shot(home, "phone-0-main-menu");

        EditorView v = view(StageDoc.fromOriginal(0));
        shot(v, "phone-1-tiles");

        v.tab = EditorView.TAB_OBJECTS;
        v.tool = EditorView.T_OBJECT;
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.name.startsWith("SPRING")) { v.objectBrush = e; break; }
        shot(v, "phone-2-objects");

        // the inspector on a spring
        for (Section s : v.editor.doc().sections) for (DocObject o : s.objects) if (o.type() == Kind.SPRING && v.editor.selectedObject == null) {
            v.selectObject(o);
            v.zoom = 4;
            v.centreOn(s.px() + o.x, s.py() + o.y - 60);
        }
        shot(v, "phone-3-inspector");
        v.back();
        assertNull(v.editor.selectedObject);

        v.tab = EditorView.TAB_SHAPES;
        v.showCollision = true;
        v.zoom = 3;
        v.fit();
        shot(v, "phone-4-shapes-collision");
        v.showCollision = false;

        // sections: a runway after the stage
        v.tab = EditorView.TAB_SECTIONS;
        Section run = v.editor.addSection(0, true, Sections.Mode.RUNWAY, 40);
        v.sectionIndex = 1;
        v.zoom = 2;
        v.centreOn(run.px(), run.py() + run.heightPx() / 2f);
        shot(v, "phone-5-sections");

        // a selection with its action bar
        v.tab = EditorView.TAB_TILES;
        v.editor.select(run.ox - 6, run.oy + 20, run.ox + 6, run.oy + 30);
        shot(v, "phone-6-selection");
        v.editor.clearSelection();

        v.modal = EditorView.M_FILE;
        shot(v, "phone-7-file");
        v.modal = EditorView.M_NONE;

        // test-play from the runway, running right
        int floor = Sections.floorY(v.editor.doc(), run, false);
        v.startPlay(run.px() + 24, run.py() + floor - 30);
        assertNotNull(v.session);
        v.router.press(1, 54);
        v.stepPlay(80);
        shot(v, "phone-8-test-play");
        int x = v.session.stage().player().x();
        assertTrue("ran right in test-play: " + x, x > run.px() + 60);
        v.back();
        assertNull(v.session);
    }

    @Test
    public void touchEditing() throws Exception {
        Assume.assumeTrue("game jar not available", haveJar);
        EditorView v = view(StageDoc.blank(5, 40, 20));
        v.zoom = 4;
        v.centreOn(160, 160);
        // tap paints the brush
        v.editor.brushTile = Palettes.tiles(v.editor.doc().tileset, 1).get(3).tile;
        v.tool = EditorView.T_PAINT;
        float[] p = at(v, 10 * 16 + 8, 10 * 16 + 8);
        touch(v, MotionEvent.ACTION_DOWN, p[0], p[1]);
        touch(v, MotionEvent.ACTION_UP, p[0], p[1]);
        Section s = v.editor.doc().sections.get(0);
        assertEquals(v.editor.brushTile, s.tile(10, 10));
        // a drag paints a line of cells (one undo step)
        int before = v.editor.history.steps();
        float[] a = at(v, 4 * 16 + 8, 14 * 16 + 8), b = at(v, 12 * 16 + 8, 14 * 16 + 8);
        touch(v, MotionEvent.ACTION_DOWN, a[0], a[1]);
        for (int i = 1; i <= 8; i++) touch(v, MotionEvent.ACTION_MOVE, a[0] + (b[0] - a[0]) * i / 8, a[1]);
        touch(v, MotionEvent.ACTION_UP, b[0], b[1]);
        for (int x = 4; x <= 12; x++) assertEquals("cell " + x, v.editor.brushTile, s.tile(x, 14));
        assertEquals(before + 1, v.editor.history.steps());
        // place an object with the object tool, then long-press it to open the inspector
        v.tool = EditorView.T_OBJECT;
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.template.type() == Kind.RING) v.objectBrush = e;
        float[] r = at(v, 200, 120);
        touch(v, MotionEvent.ACTION_DOWN, r[0], r[1]);
        touch(v, MotionEvent.ACTION_UP, r[0], r[1]);
        assertEquals(1, s.objects.size());
        v.selectObject(null);
        v.tool = EditorView.T_PAINT;
        float[] q = at(v, 200, 114);
        touch(v, MotionEvent.ACTION_DOWN, q[0], q[1]);
        ShadowLooper.idleMainLooper(EditorView.LONG_PRESS_MS + 50, java.util.concurrent.TimeUnit.MILLISECONDS);
        touch(v, MotionEvent.ACTION_UP, q[0], q[1]);
        assertNotNull("long press selects the ring", v.editor.selectedObject);
        assertTrue(v.inspectorOpen);
        // undo takes the ring away again
        v.back();
        v.editor.history.undo();
        assertEquals(0, s.objects.size());
    }
}
