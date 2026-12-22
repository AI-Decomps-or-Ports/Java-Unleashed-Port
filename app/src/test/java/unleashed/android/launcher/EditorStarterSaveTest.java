package unleashed.android.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.MotionEvent;
import android.view.ViewGroup;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;
import unleashed.advance.stage.GameData;
import unleashed.editor.JavaStages;
import unleashed.editor.StageDoc;
import unleashed.launcher.GameFile;
import unleashed.stages.pack.StageOverride;

/**
 * The phone editor end to end in the real EditorActivity (its own files, its own host): FILE > NEW FROM
 * ORIGINAL > SHORT COURSE > CHUN-NAN ACT 1, made off the UI thread, then SAVE writes the document and the
 * stage the game plays into the app's own stages folder, and the saved stage opens again. Every step is a
 * tap on the screen. Needs the player's game file (skipped without it); the game's data is unpacked into
 * Robolectric's throwaway files folder, never into the repository. A picture of each step only where
 * EDITOR_SAVE_SHOTS points.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class EditorStarterSaveTest {
    @AfterClass
    public static void done() {
        GameData.installAlternate(null);
        StageOverride.clear();
    }

    private static void tap(EditorView v, float vx, float vy) {
        float x = vx * v.ui.scale, y = vy * v.ui.scale;
        EditorPhoneTest.touch(v, MotionEvent.ACTION_DOWN, x, y);
        EditorPhoneTest.touch(v, MotionEvent.ACTION_UP, x, y);
        EditorPhoneTest.frame(v);
    }

    private static void shot(EditorView v, String name) throws Exception {
        Bitmap b = EditorPhoneTest.frame(v);
        String dir = System.getenv("EDITOR_SAVE_SHOTS");
        if (dir == null || dir.isEmpty()) return;
        File d = new File(dir);
        d.mkdirs();
        File f = new File(d, name + ".png");
        try (FileOutputStream o = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
        f.setReadable(false, false);
        f.setWritable(false, false);
        f.setReadable(true, true);
        f.setWritable(true, true);
    }

    @Test
    public void newShortCourseThenSave() throws Exception {
        String c = System.getProperty("unleashed.gameJar");
        if (c == null || c.isEmpty()) c = System.getenv("UNLEASHED_GAME_JAR");
        if (c == null || c.isEmpty()) c = "/home/claude/gamefiles/game.jar";
        File jar = new File(c);
        Assume.assumeTrue("game jar", jar.isFile());

        // the launcher's own install of the game file, into the app's (throwaway) files folder
        Application app = RuntimeEnvironment.getApplication();
        File gameDir = new File(app.getFilesDir(), unleashed.android.AndroidHost.GAME_DIR);
        GameFile.Check ck;
        try (InputStream in = new FileInputStream(jar)) {
            ck = GameFile.check(in);
        }
        assertTrue(ck.message, ck.ok);
        assertNull(GameFile.install(ck, gameDir, new GameFile.Progress() {
            @Override public void update(int step, double frac, String status) {}
            @Override public boolean cancelled() { return false; }
        }));
        // the tour was offered before (its cards have their own test): straight to the editor
        app.getSharedPreferences("editor", Context.MODE_PRIVATE).edit().putBoolean("tourOffered", true).commit();

        EditorActivity act = Robolectric.buildActivity(EditorActivity.class).setup().get();
        EditorView v = (EditorView) ((ViewGroup) act.findViewById(android.R.id.content)).getChildAt(0);
        assertNotNull("the editor opened", v);
        EditorPhoneTest.layout(v, 2400, 1080);
        EditorPhoneTest.frame(v);
        assertEquals(EditorView.M_NONE, v.modal);
        StageDoc before = v.editor.doc();

        // FILE > NEW FROM ORIGINAL
        tap(v, 78 + 32, 6 + 17);
        assertEquals("FILE", EditorView.M_FILE, v.modal);
        float w = Math.min(820, v.ui.vw - 60), x = (v.ui.vw - w) / 2, y = 40;
        float bx = x + 30, by = y + 66, bw = (w - 80) / 2;
        tap(v, bx + bw + 20 + bw / 2, by + 56 + 22);
        assertEquals("NEW", EditorView.M_NEW, v.modal);
        // SHORT COURSE, then the zone: CHUN-NAN ACT 1
        float kw = (w - 60 - 20) / 3;
        tap(v, x + 30 + 2 * (kw + 10) + kw / 2, y + 60 + 20);
        assertEquals("SHORT COURSE chosen", unleashed.editor.Starters.Kind.SHORT_COURSE.ordinal(), v.newKind);
        shot(v, "phone-new-short-course");
        float colW = (w - 90) / 2f;
        tap(v, x + 30 + colW / 2, y + 114 + 22);
        for (int k = 0; k < 600 && v.makingStarter; k++) {
            Thread.sleep(50);
            ShadowLooper.idleMainLooper();
        }
        EditorPhoneTest.frame(v);
        assertTrue("the starter was made", !v.makingStarter && v.editor.doc() != before);
        assertEquals("in Chun-Nan act 1's tiles", 0, JavaStages.levelOf(v.editor.doc()));
        assertTrue("it opens unsaved", v.editor.version() != v.savedVersion);
        assertNull("not a file yet", v.fileName);
        v.fitAll();
        shot(v, "phone-short-course-unsaved");

        // SAVE: the document and the stage the game plays, side by side in the app's stages folder
        float[] save = v.anchors.get(unleashed.editor.Tour.Target.SAVE);
        assertNotNull("SAVE is on the top bar", save);
        tap(v, save[0] + save[2] / 2, save[1] + save[3] / 2);
        assertNotNull("SAVE named the file", v.fileName);
        assertEquals("saved: no star", v.editor.version(), v.savedVersion);
        File stages = EditorActivity.stagesDir(act);
        File doc = new File(stages, v.fileName), level = new File(stages, EditorActivity.base(v.fileName) + EditorActivity.STAGE_EXT);
        assertTrue("the document " + doc, doc.isFile() && doc.length() > 0);
        assertTrue("the stage for the game " + level, level.isFile() && level.length() > 0);
        shot(v, "phone-short-course-saved");

        // both open again: the document, and the stage file alone as the game reads it
        StageDoc again = act.open(doc.getName());
        assertNotNull("the document opens again", again);
        assertEquals(0, JavaStages.levelOf(again));
        StageDoc asGame = act.open(level.getName());
        assertNotNull("the .level opens as the game reads it", asGame);
        assertTrue("its start and goal are there", !asGame.starts().isEmpty());
    }
}
