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
        v.launcher.screen = Launcher.S_EXTRAS;
        shot(v, "extras-2-off", w, h);
        ctx.getSharedPreferences("extras", Context.MODE_PRIVATE).edit()
                .putBoolean("skip_night", true).putBoolean("sfx", true).putBoolean("aura", true)
                .putBoolean("ghost", true).putBoolean("stages125", true).putInt("sfx_volume", 50).putInt("launcher_track", 7).commit();
        shot(v, "extras-3-on", w, h);
        shot(v, "extras-4-16x9", 1920, 1080);
        v.launcher.screen = Launcher.S_SOUND_TEST;
        playing = 6;
        shot(v, "extras-5-sound-test", w, h);
        shot(v, "extras-6-sound-test-16x9", 1920, 1080);
    }
}
