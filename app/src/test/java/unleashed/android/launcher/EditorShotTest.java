package unleashed.android.launcher;

import static org.junit.Assert.assertEquals;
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
 * go to /tmp/editor (or -Deditor.shots).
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
    }

    static File dir() {
        File d = new File(System.getProperty("editor.shots", "/tmp/editor"));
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
        EditorView v = new EditorView(RuntimeEnvironment.getApplication(), new FakeHost(), doc);
        layout(v, W, H);
        // one frame so the Ui knows its scale and widgets
        v.draw(new Canvas(Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)));
        v.fit();
        return v;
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
