package unleashed.android.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import unleashed.launcher.Launcher;
import unleashed.launcher.Ui;

/**
 * Renders the main menu's STAGE EDITOR drawer (docs/EDITOR.md) closed, sliding and open, and the
 * DISCORD button with its question (docs/EXTRAS.md), at 20:9, 16:9 (the Retroid's screen) and 800x480,
 * into build/launcher-shots (or -Dshots.dir).
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class DrawerShotTest {
    LauncherView.Actions actions = new LauncherView.Actions() {
        public void chooseGameFile() {}
        public void musicChanged() {}
        public void editTouchLayout() {}
        public void play() {}
        public void quit() {}
    };

    void shot(LauncherView v, String name, int w, int h) throws Exception {
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        v.draw(new Canvas(b)); // a second frame: what the first one's input changed
        String dir = System.getProperty("shots.dir", "build/launcher-shots");
        new File(dir).mkdirs();
        try (FileOutputStream o = new FileOutputStream(dir + "/" + name + ".png")) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    @Test
    public void drawer() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        File game = new File(ctx.getFilesDir(), "game");
        // the editor shows once a game file is installed (stand-in empty files here)
        for (String r : unleashed.launcher.GameFile.REQUIRED) {
            File f = new File(game, r);
            f.getParentFile().mkdirs();
            f.createNewFile();
        }
        LauncherView v = new LauncherView(ctx, actions, game, "0.1.0");
        v.launcher.screen = Launcher.S_HOME;
        int[][] sizes = {{2400, 1080}, {1920, 1080}, {800, 480}};
        String[] names = {"2400x1080", "1920x1080", "800x480"};
        for (int i = 0; i < sizes.length; i++) {
            int w = sizes[i][0], h = sizes[i][1];
            v.launcher.editorDrawer.showAt(0);
            shot(v, "drawer-" + names[i] + "-1-closed", w, h);
            v.launcher.editorDrawer.showAt(0.5f);
            shot(v, "drawer-" + names[i] + "-2-opening", w, h);
            v.launcher.editorDrawer.showAt(1);
            shot(v, "drawer-" + names[i] + "-3-open", w, h);
        }
        // with a controller: the tab shows Y and the footer A: OPEN EDITOR
        v.launcher.ui.nav(Ui.NAV_DOWN);
        v.launcher.editorDrawer.showAt(1);
        shot(v, "drawer-1920x1080-4-open-controller", 1920, 1080);
        v.launcher.editorDrawer.showAt(0);
        v.launcher.ui.focus = 0;
        shot(v, "drawer-1920x1080-5-closed-controller", 1920, 1080);
        // DISCORD: its question, and REPORT BUG's line
        v.launcher.askDiscord();
        shot(v, "discord-2400x1080-1-ask", 2400, 1080);
        shot(v, "discord-800x480-1-ask", 800, 480);
        v.launcher.modal = Launcher.M_NONE;
        v.launcher.bugReport.enter(Launcher.S_HOME);
        shot(v, "discord-2400x1080-2-report-bug", 2400, 1080);
        shot(v, "discord-800x480-2-report-bug", 800, 480);
    }
}
