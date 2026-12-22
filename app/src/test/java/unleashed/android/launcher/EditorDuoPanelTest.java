package unleashed.android.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.view.MotionEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import unleashed.advance.stage.GameData;
import unleashed.editor.JavaStages;
import unleashed.editor.Palettes;
import unleashed.editor.StageDoc;
import unleashed.editor.TestPlayTrailFile;
import unleashed.stages.pack.StageOverride;

/**
 * The Duo's bottom-screen panel (EditorDuoScreen.MapView): whole-pixel frame, part groups and FIND, a tap
 * takes a part, a hold pins it, the tile groups, and the map with a test-play trail. Needs the player's
 * jars (as EditorPhoneTest); skipped without them. Pictures (game art) only where EDITOR_DUO_SHOTS points,
 * with the trails in EDITOR_DUO_TRAILS (trail-level-N.txt from TestPlayTrailRunTest's UNLEASHED_TRAIL_OUT), never into the repository.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class EditorDuoPanelTest {
    static boolean classic, mobile;
    static File shots;

    @BeforeClass
    public static void jars() throws Exception {
        EditorPhoneTest.jars();
        classic = EditorPhoneTest.classic;
        mobile = EditorPhoneTest.mobile;
        String dir = System.getenv("EDITOR_DUO_SHOTS");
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

    static final class Host implements EditorView.Host {
        final File dir;

        Host(File dir) {
            this.dir = dir;
        }

        @Override public void close() {}
        @Override public String save(StageDoc doc, String name) { return name; }
        @Override public List<String> files() { return new ArrayList<>(); }
        @Override public StageDoc open(String name) { return null; }
        @Override public String testPlay(StageDoc doc, int[] start) { return null; }
        @Override public void vibrate() {}
        @Override public void askText(String title, String value, java.util.function.Consumer<String> done) { done.accept("spring"); }
        @Override public File editorDir() { return dir; }
        @Override public boolean firstRun() { return false; }
    }

    private static void shot(android.view.View v, String name) throws Exception {
        Bitmap b = EditorPhoneTest.frame(v);
        if (shots == null) return;
        File f = new File(shots, name + ".png");
        try (FileOutputStream o = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
        f.setReadable(false, false);
        f.setWritable(false, false);
        f.setReadable(true, true);
        f.setWritable(true, true);
    }

    private static void tap(EditorDuoScreen.MapView map, float[] at) {
        long t = android.os.SystemClock.uptimeMillis();
        map.onTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, at[0], at[1], 0));
        map.onTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, at[0], at[1], 0));
        EditorPhoneTest.frame(map);
    }

    @Test
    public void panel() throws Exception {
        Assume.assumeTrue("game jar", classic);
        File dir = Files.createTempDirectory("editor-duo").toFile();
        try {
            run(dir, 0);
            if (mobile) run(dir, JavaStages.MAZURI_1);
        } finally {
            File[] fs = dir.listFiles();
            if (fs != null) for (File f : fs) f.delete();
            dir.delete();
        }
    }

    private void run(File dir, int level) throws Exception {
        EditorPhoneTest.RecordingActivity act = Robolectric.buildActivity(EditorPhoneTest.RecordingActivity.class).setup().get();
        StageDoc doc = JavaStages.open(level);
        EditorView ed = new EditorView(act, new Host(dir), doc);
        EditorPhoneTest.layout(ed, 1920, 1080);
        EditorPhoneTest.frame(ed);
        ed.fit();
        ed.mapElsewhere = true;
        String trails = System.getenv("EDITOR_DUO_TRAILS");
        File trail = trails == null ? null : new File(trails, "trail-level-" + level + ".txt");
        if (trail != null && trail.isFile()) {
            TestPlayTrailFile.Trail t = TestPlayTrailFile.parse(new String(Files.readAllBytes(trail.toPath()), StandardCharsets.UTF_8));
            assertEquals(level, t.level);
            ed.trail = new ArrayList<>(t.points);
            ed.deaths = new ArrayList<>(t.deaths);
        }
        EditorDuoScreen.MapView map = new EditorDuoScreen.MapView(act, ed);
        EditorPhoneTest.layout(map, 1080, 1240);
        String slug = level == 0 ? "chun-nan-1" : "mazuri-1";

        // whole pixels: every 4 x 4 block of the 1080 x 1240 picture is one colour
        Bitmap b = EditorPhoneTest.frame(map);
        int mixed = 0;
        for (int y = 0; y + 4 <= b.getHeight(); y += 4) {
            for (int x = 0; x + 4 <= b.getWidth(); x += 4) {
                int c = b.getPixel(x, y);
                if (b.getPixel(x + 3, y) != c || b.getPixel(x, y + 3) != c || b.getPixel(x + 3, y + 3) != c) mixed++;
            }
        }
        assertEquals("the bottom panel is drawn at 4 x 4 screen px a pixel", 0, mixed);
        // the limits meter: a bar per table for a 176x220 stage; a 240x320 stage (Budget.hard false): counts only
        unleashed.editor.Budget budget = unleashed.editor.Budget.of(ed.editor);
        assertTrue("the meter knows the counts", budget.known);
        assertEquals("meter bars (" + slug + ")", budget.hard ? unleashed.editor.Budget.Table.values().length : 0, map.meterBars());
        shot(map, "duo-bottom-1080x1240-" + slug + "-tiles");
        shot(ed, "duo-top-1920x1080-" + slug);

        // parts: FIRST lists the pinned, then the recent ones; a tap takes one, a hold pins it
        ed.chooseTab(EditorView.TAB_OBJECTS);
        List<Palettes.ObjectEntry> all = Palettes.filter("");
        ed.recentParts.used(all.get(3));
        ed.recentParts.used(all.get(1));
        EditorPhoneTest.frame(map);
        Object first = map.cellItem(0);
        assertNotNull("the parts are listed", first);
        Object picked = map.cellItem(2);
        tap(map, map.cellCentre(2));
        assertSame("a tap takes the part", picked, ed.objectBrush);
        assertEquals(EditorView.T_OBJECT, ed.tool);
        Palettes.ObjectEntry held = (Palettes.ObjectEntry) map.cellItem(4);
        float[] at = map.cellCentre(4);
        long t = android.os.SystemClock.uptimeMillis();
        map.onTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, at[0], at[1], 0));
        ShadowLooper.idleMainLooper(EditorDuoScreen.MapView.LONG_MS + 100, java.util.concurrent.TimeUnit.MILLISECONDS);
        map.onTouchEvent(MotionEvent.obtain(t, t + 700, MotionEvent.ACTION_UP, at[0], at[1], 0));
        EditorPhoneTest.frame(map);
        assertTrue("the hold pinned " + held.name, ed.pins.pinned(held));
        assertTrue("the footer says so: " + map.footerHint(), map.footerHint().startsWith("PINNED "));
        assertSame("a hold takes the part too (as the top tray's)", held, ed.objectBrush);
        shot(map, "duo-bottom-1080x1240-" + slug + "-parts-first");
        shot(ed, "duo-top-1920x1080-" + slug + "-objects");

        // a group, and FIND (the host's text box answers "spring")
        ed.buildGroup = unleashed.editor.BuildParts.groups().get(1).ordinal();
        EditorPhoneTest.frame(map);
        shot(map, "duo-bottom-1080x1240-" + slug + "-parts-group");
        ed.objectQuery = "spring";
        EditorPhoneTest.frame(map);
        Object hit = map.cellItem(0);
        assertTrue("FIND lists what matches", hit instanceof Palettes.ObjectEntry && ((Palettes.ObjectEntry) hit).matches("spring"));
        shot(map, "duo-bottom-1080x1240-" + slug + "-find");

        // tiles by what their ground does; the OBJECTS page's pin message doesn't follow to the TILES page
        ed.objectQuery = "";
        ed.chooseTab(EditorView.TAB_OBJECTS);
        EditorPhoneTest.frame(map);
        float[] at0 = map.cellCentre(0);
        long t0 = android.os.SystemClock.uptimeMillis();
        map.onTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, at0[0], at0[1], 0));
        ShadowLooper.idleMainLooper(EditorDuoScreen.MapView.LONG_MS + 100, java.util.concurrent.TimeUnit.MILLISECONDS);
        map.onTouchEvent(MotionEvent.obtain(t0, t0 + 700, MotionEvent.ACTION_UP, at0[0], at0[1], 0));
        EditorPhoneTest.frame(map);
        assertTrue("a hold on the OBJECTS page says so: " + map.footerHint(), map.footerHint().contains("PINNED"));
        ed.chooseTab(EditorView.TAB_TILES);
        EditorPhoneTest.frame(map);
        assertTrue("a tab change clears the pin message: " + map.footerHint(), !map.footerHint().contains("PINNED"));
        ed.tileGroup = Palettes.TileGroup.SLOPES;
        EditorPhoneTest.frame(map);
        Object tile = map.cellItem(0);
        if (tile != null) {
            assertEquals(Palettes.TileGroup.SLOPES, Palettes.group(doc.tileset, (Palettes.TileEntry) tile));
            tap(map, map.cellCentre(0));
            assertEquals(((Palettes.TileEntry) tile).tile, ed.editor.brushTile);
        }
        shot(map, "duo-bottom-1080x1240-" + slug + "-tiles-slopes");
        ed.chooseTab(EditorView.TAB_STAMPS);
        shot(map, "duo-bottom-1080x1240-" + slug + "-stamps");
    }
}
