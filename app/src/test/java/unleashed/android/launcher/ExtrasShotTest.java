package unleashed.android.launcher;

import unleashed.launcher.Launcher;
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

/** Renders the EXTRAS screens (docs/EXTRAS.md) into build/launcher-shots. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class ExtrasShotTest {
    int playing = -1;

    LauncherView.Actions actions = new LauncherView.Actions() {
        public void chooseGameFile() {}
        public void musicChanged() {}
        public void editTouchLayout() {}
        public void play() {}
        public void quit() {}
        public int playingTrack() { return playing; }
    };

    void shot(LauncherView v, String name, int w, int h) throws Exception {
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        String dir = System.getProperty("shots.dir", "build/launcher-shots");
        new File(dir).mkdirs();
        try (FileOutputStream o = new FileOutputStream(dir + "/" + name + ".png")) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    @Test
    public void screens() throws Exception {
        Context ctx = RuntimeEnvironment.getApplication();
        LauncherView v = new LauncherView(ctx, actions, new File(ctx.getFilesDir(), "game"), "0.1.0");
        int w = 2400, h = 1080;
        v.launcher.screen = Launcher.S_HOME;
        shot(v, "extras-1-home", w, h);
        // every category, off and on, at 20:9, 16:9 and 800x480
        v.launcher.screen = Launcher.S_EXTRAS;
        String[] names = {"stages", "play"};
        for (int t = 0; t < 2; t++) {
            v.launcher.extrasTab = t;
            shot(v, "extras-2-" + names[t] + "-off", w, h);
        }
        ctx.getSharedPreferences("extras", Context.MODE_PRIVATE).edit()
                .putBoolean("skip_night", true).putBoolean("sfx", true).putBoolean("aura", true)
                .putBoolean("ghost", true).putBoolean("stages125", true).putInt("sfx_volume", 50).putInt("launcher_track", 7).commit();
        for (int t = 0; t < 2; t++) {
            v.launcher.extrasTab = t;
            shot(v, "extras-3-" + names[t] + "-on", w, h);
            shot(v, "extras-4-" + names[t] + "-16x9", 1920, 1080);
            shot(v, "extras-4-" + names[t] + "-800x480", 800, 480);
        }
        v.launcher.screen = Launcher.S_SOUND_TEST;
        playing = 6;
        shot(v, "extras-5-sound-test", w, h);
        shot(v, "extras-6-sound-test-16x9", 1920, 1080);
        shot(v, "extras-6-sound-test-800x480", 800, 480);
        // EXTRAS > STAGES with the stage editor (docs/EDITOR.md): it shows once a game file is installed
        // (stand-in empty files here); EDITOR off, then on with STAGE EDITOR in the middle of the bottom bar
        File game = new File(ctx.getFilesDir(), "game");
        for (String r : unleashed.launcher.GameFile.REQUIRED) {
            File f = new File(game, r);
            f.getParentFile().mkdirs();
            f.createNewFile();
        }
        v.launcher.screen = Launcher.S_EXTRAS;
        v.launcher.extrasTab = Launcher.ET_STAGES;
        shot(v, "extras-8-stages-editor-off", w, h);
        shot(v, "extras-8-stages-editor-off-800x480", 800, 480);
        ctx.getSharedPreferences("extras", Context.MODE_PRIVATE).edit().putBoolean("stageEditor", true).commit();
        shot(v, "extras-9-stages-editor-on", w, h);
        shot(v, "extras-9-stages-editor-on-800x480", 800, 480);
        // OPTIONS > SOUND with the extras' sound settings on (sound effects, 50%, MENU MUSIC: CHUN-NAN)
        v.launcher.screen = Launcher.S_OPTIONS;
        v.launcher.optionsTab = Launcher.OT_SOUND;
        shot(v, "extras-7-options-sound-on", w, h);
        shot(v, "extras-7-options-sound-on-800x480", 800, 480);
    }
}
