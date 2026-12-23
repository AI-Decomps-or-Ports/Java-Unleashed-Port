package unleashed.android.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import unleashed.launcher.Launcher;
import unleashed.launcher.PrefKeys;

/** The main menu's panel and CONTROLS on every screen shape (stills in build/launcher-shots, polish-*). */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w914dp-h411dp-land-420dpi")
public class LauncherPolishShotTest {
    static final int[][] SIZES = {{2400, 1080}, {1920, 1080}, {800, 480}, {1440, 1080}};

    private static Bitmap draw(LauncherView v, int w, int h) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        return b;
    }

    private static void shots(LauncherView v, String name) throws Exception {
        File dir = new File(System.getProperty("shots.dir", "build/launcher-shots"));
        dir.mkdirs();
        for (int[] s : SIZES) {
            draw(v, s[0], s[1]);
            try (FileOutputStream o = new FileOutputStream(new File(dir, name + "-" + s[0] + "x" + s[1] + ".png"))) {
                draw(v, s[0], s[1]).compress(Bitmap.CompressFormat.PNG, 100, o);
            }
        }
    }

    private static LauncherView view() {
        Context ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean(PrefKeys.AI_ACKNOWLEDGED, true).commit();
        LauncherView v = new LauncherView(ctx, new LauncherView.Actions() {
            @Override public void chooseGameFile() {}
            @Override public void musicChanged() {}
            @Override public void editTouchLayout() {}
            @Override public void play() {}
            @Override public void quit() {}
        }, new File(ctx.getFilesDir(), "game"), "0.3.5");
        v.launcher.screen = Launcher.S_HOME;
        return v;
    }

    @Test
    public void homeAndControls() throws Exception {
        LauncherView v = view();
        String[] times = {"day", "sunset", "night"};
        java.lang.reflect.Field pic = Launcher.class.getDeclaredField("homePicture");
        pic.setAccessible(true);
        java.lang.reflect.Field fixed = pic.getType().getDeclaredField("fixed");
        fixed.setAccessible(true);
        for (int t = 0; t < 3; t++) {
            fixed.setInt(pic.get(v.launcher), t);
            shots(v, "polish-home-" + times[t]);
        }
        v.launcher.screen = Launcher.S_CONTROLS;
        shots(v, "polish-controls");
        v.launcher.screen = Launcher.S_OPTIONS;
        v.launcher.optionsTab = Launcher.OT_SOUND;
        shots(v, "polish-sound");
        v.launcher.optionsTab = Launcher.OT_VERSION;
        v.toast(PrefKeys.BG_PARALLAX_TOAST);
        shots(v, "polish-notice");
    }
}
