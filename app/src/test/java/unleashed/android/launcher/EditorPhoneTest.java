package unleashed.android.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.WindowManager;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.StageObject;
import unleashed.editor.Backdrop;
import unleashed.editor.ChunkRenderer;
import unleashed.editor.DocObject;
import unleashed.editor.EditorFeatures;
import unleashed.editor.JavaStages;
import unleashed.editor.Palettes;
import unleashed.editor.Section;
import unleashed.editor.StageDoc;
import unleashed.stages.pack.StageOverride;

import static org.robolectric.Shadows.shadowOf;

/**
 * The phone stage editor on the Java port's side, drawn by the real EditorView with Robolectric's
 * native graphics: every stage the editor opens, the fixes (F-ED5 backdrop, F-ED8 drag-then-tap, F-ED9
 * TOCK's caption), the Advance side hidden, the player's own stage file going into the game's test-play
 * hook, and the Duo's bottom screen. Needs the player's jars (-Dunleashed.gameJar / UNLEASHED_GAME_JAR,
 * UNLEASHED_MOBILE_JAR); skipped without them. The pictures are game art: written only where
 * EDITOR_PHONE_SHOTS points (never into the repository), else not at all.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class EditorPhoneTest {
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
        String dir = System.getenv("EDITOR_PHONE_SHOTS");
        if (dir != null && !dir.isEmpty()) {
            shots = new File(dir);
            shots.mkdirs();
        }
    }

    @AfterClass
    public static void done() {
        GameData.installAlternate(null);
        StageOverride.clear();
    }

    /** Records what the editor asks of its host. */
    static final class Host implements EditorView.Host {
        final List<String> saved = new ArrayList<>();
        StageDoc played;
        int[] playedFrom;
        @Override public void close() {}
        @Override public String save(StageDoc doc, String name) { String n = name != null ? name : "t" + saved.size() + ".stage.json"; saved.add(n); return n; }
        @Override public List<String> files() { return new ArrayList<>(saved); }
        @Override public StageDoc open(String name) { return null; }
        @Override public String testPlay(StageDoc doc, int[] start) { played = doc; playedFrom = start; return null; }
        @Override public void vibrate() {}
        @Override public void askText(String title, String value, java.util.function.Consumer<String> done) { done.accept(null); }
        @Override public File editorDir() { File d = new File(System.getProperty("java.io.tmpdir"), "editor-phone-test"); d.mkdirs(); return d; }
        @Override public boolean firstRun() { return false; }
    }

    static void layout(android.view.View v, int w, int h) {
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
    }

    static Bitmap frame(android.view.View v) {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        // an editor on a screen draws its stage over a few frames (EditorView.PIECE_BUDGET_MS): the whole picture
        for (int i = 0; i < 400 && v instanceof EditorView && ((EditorView) v).piecesPending; i++) v.draw(new Canvas(b));
        return b;
    }

    static void shot(android.view.View v, String name) throws Exception {
        Bitmap b = frame(v);
        if (shots == null) return;
        File f = new File(shots, name + ".png");
        try (FileOutputStream o = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    static EditorView view(StageDoc doc, int w, int h, Host host) {
        EditorView v = new EditorView(RuntimeEnvironment.getApplication(), host, doc);
        layout(v, w, h);
        frame(v); // one frame: the chrome knows its scale and widgets
        v.fit();
        return v;
    }

    static void touch(EditorView v, int action, float x, float y) {
        long t = android.os.SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(t, t, action, x, y, 0);
        v.onTouchEvent(e);
        e.recycle();
    }

    static int[] startOf(StageDoc d) {
        for (Object[] so : d.starts()) {
            Section s = (Section) so[0];
            DocObject o = (DocObject) so[1];
            return new int[] {s.px() + o.x, s.py() + o.y};
        }
        return new int[] {200, 200};
    }

    static String slug(int level) {
        return EditorView.javaStageName(level).toLowerCase(java.util.Locale.ROOT).replace(' ', '-');
    }

    @Test
    public void theAdvanceSideIsOff() {
        assertFalse("the Advance 2 side is hidden in every build", EditorFeatures.ADVANCE);
        Assume.assumeTrue("game jar", classic);
        for (Palettes.ObjectEntry e : Palettes.objects()) assertTrue("no LAYER SWITCH part: " + e.name, e.template.kind != DocObject.SWITCH);
    }

    /** Every stage the editor opens, BUILD at the phone sizes, PRO at 16:9; the Java PLAY / FILE / NEW dialogs. */
    @Test
    public void everyJavaStage() throws Exception {
        Assume.assumeTrue("game jar", classic);
        for (int level : JavaStages.LEVELS) {
            if (!JavaStages.available(level)) continue;
            StageDoc d = JavaStages.open(level);
            assertEquals(level, JavaStages.levelOf(d));
            Host host = new Host();
            // as it opens (fit: the start in view, the stage's left end at the left)
            EditorView v = view(d, 2400, 1080, host);
            shot(v, slug(level) + "-2400x1080-build");
            EditorView p = view(d, 1920, 1080, host);
            p.view = unleashed.editor.EditorViews.View.PRO;
            shot(p, slug(level) + "-1920x1080-pro");
            EditorView s = view(d, 800, 480, host);
            shot(s, slug(level) + "-800x480-build");
        }
        StageDoc d = JavaStages.open(0);
        EditorView v = view(d, 2400, 1080, new Host());
        v.modal = EditorView.M_NEW;
        shot(v, "dialog-new-from-the-game");
        v.modal = EditorView.M_FILE;
        shot(v, "dialog-file");
        v.modal = EditorView.M_PLAY;
        shot(v, "dialog-play-in-the-game");
        v.modal = EditorView.M_VIEW;
        v.view = unleashed.editor.EditorViews.View.PRO;
        shot(v, "dialog-view-pro-no-gates");
        v.modal = EditorView.M_NONE;
        v.check();
        shot(v, "dialog-check");
        for (unleashed.editor.Validator.Issue is : v.lastReport.issues) {
            assertFalse("no Redux / SA2 words: " + is.text, is.text.contains("Redux") || is.text.contains("SA2") || is.text.contains("converter"));
        }
    }

    /** F-ED5: the background is one backdrop behind the view; the pieces leave their sky see-through. */
    @Test
    public void backdropNotRepeatedPerPiece() throws Exception {
        Assume.assumeTrue("game jar", classic);
        for (int level : JavaStages.LEVELS) {
            if (!JavaStages.available(level)) continue;
            StageDoc d = JavaStages.open(level);
            EditorView v = view(d, 2400, 1080, new Host());
            assertTrue(v.renderer.backdrop);
            Backdrop b = Backdrop.of(d);
            assertNotNull("a backdrop for " + slug(level), b);
            // the game's rules: the 176x220 layer 1:1 and repeated; the 240x320 layer at its rate from that
            // build's camera, repeating on across a picture wider than its screen (the game's widescreen)
            assertEquals(JavaStages.isMobile(level) ? Backdrop.MOBILE : Backdrop.TILED, b.rule == Backdrop.PAINTED ? Backdrop.TILED : b.rule);
            assertTrue("repeated across as the game's widescreen repeats it", b.wrapX);
            // a piece in the open sky: clear where no tile is
            int[] px = v.renderer.piece(d, ChunkRenderer.PICTURE, 0, 0, null);
            int clear = 0;
            for (int c : px) if ((c >>> 24) == 0) clear++;
            assertTrue("sky see-through in " + slug(level) + "'s top-left piece", clear > 0);
            v.fitAll();
            shot(v, slug(level) + "-2400x1080-whole-stage-backdrop");
            v.zoom = 0.5f;
            v.centreOn(d.widthTiles() * d.tile / 2f, d.heightTiles() * d.tile / 2f);
            shot(v, slug(level) + "-2400x1080-low-zoom-backdrop");
        }
    }

    /** F-ED8: a part moved by a long press, then tapped, opens; no tile is painted over it. */
    @Test
    public void dragThenTapNeverPaints() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        EditorView v = view(d, 2400, 1080, new Host());
        Section sec = d.sections.get(0);
        DocObject spring = null;
        for (DocObject o : sec.objects) if (o.type() == StageObject.Kind.SPRING) { spring = o; break; }
        assertNotNull("Chun-Nan 1 has springs", spring);
        v.zoom = 4;
        v.centreOn(sec.px() + spring.x, sec.py() + spring.y);
        // the part in the stage's upper half (a long press opens the inspector over the lower half)
        v.viewY = sec.py() + spring.y - 150 * v.unit() / v.zoom;
        frame(v);
        v.tool = EditorView.T_PAINT;
        v.editor.brushTile = 1;
        int[] bd = unleashed.editor.Art.bounds(spring);
        float x = v.screenX(sec.px() + spring.x + (bd[0] + bd[2]) / 2f), y = v.screenY(sec.py() + spring.y + (bd[1] + bd[3]) / 2f);
        // hold on the spring, drag it right by 3 tiles
        touch(v, MotionEvent.ACTION_DOWN, x, y);
        ShadowLooper.idleMainLooper(EditorView.LONG_PRESS_MS + 50, java.util.concurrent.TimeUnit.MILLISECONDS);
        int ox = spring.x;
        for (int i = 1; i <= 6; i++) touch(v, MotionEvent.ACTION_MOVE, x + 48 * v.zoom * i / 6, y);
        touch(v, MotionEvent.ACTION_UP, x + 48 * v.zoom, y);
        assertTrue("the spring moved", spring.x > ox);
        assertEquals("a moved part takes the OBJECT tool", EditorView.T_OBJECT, v.tool);
        assertTrue("the long press opened its inspector", v.inspectorOpen);
        v.back(); // closes the inspector, the part stays picked
        // then a tap on it: it opens, nothing is painted
        int version = v.editor.version();
        float x2 = v.screenX(sec.px() + spring.x + (bd[0] + bd[2]) / 2f);
        int tx = Math.floorDiv(sec.px() + spring.x + (bd[0] + bd[2]) / 2, d.tile), ty = Math.floorDiv(sec.py() + spring.y + (bd[1] + bd[3]) / 2, d.tile);
        int tileBefore = sec.tile(tx - sec.ox, ty - sec.oy);
        touch(v, MotionEvent.ACTION_DOWN, x2, y);
        touch(v, MotionEvent.ACTION_UP, x2, y);
        assertEquals("no tile painted over the part", tileBefore, sec.tile(tx - sec.ox, ty - sec.oy));
        shot(v, "fed8-drag-then-tap");
        // the PAINT tool on the part just picked: opens it rather than painting
        v.inspectorOpen = false;
        v.tool = EditorView.T_PAINT;
        v.editor.selectedObject = spring;
        bd = unleashed.editor.Art.bounds(spring); // tapping it in BUILD may have changed its look
        x2 = v.screenX(sec.px() + spring.x + (bd[0] + bd[2]) / 2f);
        y = v.screenY(sec.py() + spring.y + (bd[1] + bd[3]) / 2f);
        frame(v);
        version = v.editor.version();
        touch(v, MotionEvent.ACTION_DOWN, x2, y);
        touch(v, MotionEvent.ACTION_UP, x2, y);
        assertEquals("nothing changed", version, v.editor.version());
        assertEquals(EditorView.T_OBJECT, v.tool);
        assertTrue("its inspector is open", v.inspectorOpen);
        shot(v, "fed8-paint-tool-tap-opens-the-part");
    }

    /** F-ED8: a part dragged up out of the tray onto the stage is picked and takes the OBJECT tool. */
    @Test
    public void trayDropTakesTheObjectTool() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        EditorView v = view(d, 2400, 1080, new Host());
        v.tab = EditorView.TAB_OBJECTS;
        frame(v);
        v.tool = EditorView.T_PAINT;
        int before = 0;
        for (Section s : d.sections) before += s.objects.size();
        float u = v.unit();
        float tx = (8 + v.cellW() / 2) * u, ty = (v.itemsTop() + 30) * u;
        touch(v, MotionEvent.ACTION_DOWN, tx, ty);
        touch(v, MotionEvent.ACTION_MOVE, tx, ty - 120 * u);
        touch(v, MotionEvent.ACTION_MOVE, tx + 600, 300 * u);
        touch(v, MotionEvent.ACTION_UP, tx + 600, 300 * u);
        int after = 0;
        for (Section s : d.sections) after += s.objects.size();
        assertEquals("one part placed", before + 1, after);
        assertEquals(EditorView.T_OBJECT, v.tool);
        assertNotNull("the dropped part is picked", v.editor.selectedObject);
    }

    /** F-ED9: TOCK's caption is drawn whole on the narrowest screen. */
    @Test
    public void mascotCaptionStaysOnScreen() throws Exception {
        Assume.assumeTrue("game jar", classic);
        StageDoc d = JavaStages.open(0);
        for (int[] size : new int[][] {{800, 480}, {2400, 1080}}) {
            EditorView v = view(d, size[0], size[1], new Host());
            int[] st = startOf(d);
            v.editor.place(Palettes.objects().get(1), st[0] + 64, st[1] - 40);
            v.flash.undo(v.editor, System.currentTimeMillis());
            frame(v);
            String cap = v.flash.caption(v.editor);
            assertTrue(cap, cap.startsWith("UNDO"));
            shot(v, "fed9-tock-caption-" + size[0] + "x" + size[1]);
        }
    }

    /** SAVE and PLAY: the player's own stage file reads back and goes into the game's test-play hook, the start where asked. */
    @Test
    public void stageFileGoesIntoTheGame() throws Exception {
        Assume.assumeTrue("game jar", classic);
        for (int level : JavaStages.LEVELS) {
            if (!JavaStages.available(level)) continue;
            StageDoc d = JavaStages.open(level);
            Section s = d.sections.get(0);
            int[] st = startOf(d);
            int cx = Math.floorDiv(st[0] - s.px(), d.tile) + 3, cy = Math.floorDiv(st[1] - s.py(), d.tile) - 4;
            unleashed.editor.Editor ed = new unleashed.editor.Editor(d);
            ed.brushTile = unleashed.editor.Palettes.tiles(d.tileset, 1).get(0).tile;
            assertTrue(ed.paint(s.ox + cx, s.oy + cy));
            byte[] file = JavaStages.save(d);
            StageDoc back = JavaStages.read(file);
            assertEquals(level, JavaStages.levelOf(back));
            assertEquals("the painted tile is in the file", s.tile(cx, cy), back.sections.get(0).tile(cx, cy));
            StageOverride.set(level, file);
            assertTrue(StageOverride.active(level));
            byte[] from = TestPlayFile.of(d, new int[] {st[0] + 200, st[1] - 60});
            StageOverride.set(level, from);
            StageDoc moved = JavaStages.read(from);
            int[] ms = startOf(moved);
            assertEquals("Sonic starts where asked", st[0] + 200, ms[0]);
            StageOverride.clear();
        }
        // the editor's PLAY asks the host, from the start or from a point
        StageDoc d = JavaStages.open(0);
        Host host = new Host();
        EditorView v = view(d, 2400, 1080, host);
        v.startPlay(-2, -2);
        assertTrue(host.played == d && host.playedFrom == null);
        v.startPlay(500, 300);
        assertEquals(500, host.playedFrom[0]);
        assertTrue("no Advance runner session", v.session == null);
    }

    /** The test-play's saves folder is a throwaway one, emptied first. */
    @Test
    public void testPlaySavesAreThrowaway() throws Exception {
        Activity a = Robolectric.buildActivity(Activity.class).get();
        File d = unleashed.android.AndroidHost.testSaves(a);
        new FileOutputStream(new File(d, "rms0")).close();
        d = unleashed.android.AndroidHost.testSaves(a);
        String[] left = d.list();
        assertEquals(0, left == null ? 0 : left.length);
        assertFalse("not the player's saves folder", d.getAbsolutePath().endsWith("/files/saves"));
        assertFalse(unleashed.android.AndroidHost.editorTest(a));
    }

    /** Stands for the editor's activity: records the keys it is given. */
    public static class RecordingActivity extends Activity {
        final List<KeyEvent> keys = new ArrayList<>();

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            keys.add(event);
            return true;
        }
    }

    /** The Duo's bottom screen: never takes the keys, never closes on Back, hands keys to the editor; the map drawn. */
    @Test
    public void duoBottomScreen() throws Exception {
        Assume.assumeTrue("game jar", classic);
        RecordingActivity act = Robolectric.buildActivity(RecordingActivity.class).setup().get();
        StageDoc doc = JavaStages.open(mobile ? JavaStages.MAZURI_1 : 0);
        EditorView ed = new EditorView(act, new Host(), doc);
        layout(ed, 1920, 1080);
        frame(ed);
        ed.fit();
        Display display = ((DisplayManager) act.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY);
        EditorDuoScreen.Screen screen = new EditorDuoScreen.Screen(act, display, ed);
        screen.show();
        KeyEvent[] events = {
            new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK, 0),
            new KeyEvent(0, 0, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK, 0),
            new KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A, 0),
            new KeyEvent(0, 0, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_A, 0),
        };
        for (KeyEvent e : events) assertTrue(screen.dispatchKeyEvent(e));
        assertEquals("every key reached the editor", events.length, act.keys.size());
        screen.onBackPressed();
        assertTrue("Back does not close the map", screen.isShowing());
        ShadowDialog shadow = shadowOf(screen);
        assertFalse("not cancelable", shadow.isCancelable());
        int flags = screen.getWindow().getAttributes().flags;
        assertTrue((flags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0);
        assertTrue((flags & WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL) != 0);
        screen.dismiss();
        // the two screens: the editor on top, the map panel below (the Duo's 1920x1080 and 1080x1240)
        ed.mapElsewhere = true;
        shot(ed, "duo-top-1920x1080");
        EditorDuoScreen.MapView map = new EditorDuoScreen.MapView(act, ed);
        layout(map, 1080, 1240);
        shot(map, "duo-bottom-1080x1240-map-tiles");
        // a tap on the third tile of the parts panel takes it
        int want = Palettes.tiles(doc.tileset, 1).get(2).tile;
        float[] at = map.cellCentre(2); // the panel's cells as drawn (EditorDuoScreen.MapView)
        float tx = at[0], ty = at[1];
        long t = android.os.SystemClock.uptimeMillis();
        MotionEvent dn = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, tx, ty, 0), up = MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, tx, ty, 0);
        map.onTouchEvent(dn);
        map.onTouchEvent(up);
        frame(map);
        assertEquals("the bottom screen's part became the brush", want, ed.editor.brushTile);
        ed.chooseTab(EditorView.TAB_OBJECTS);
        shot(map, "duo-bottom-1080x1240-parts-objects");
        shot(ed, "duo-top-1920x1080-objects");
    }
}
