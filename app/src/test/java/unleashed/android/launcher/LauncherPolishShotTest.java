package unleashed.android.launcher;

import static org.junit.Assert.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import unleashed.android.ArtSettings;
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
        shots(v, "polish-home");
        v.launcher.screen = Launcher.S_CONTROLS;
        shots(v, "polish-controls");
        v.launcher.screen = Launcher.S_OPTIONS;
        v.launcher.optionsTab = Launcher.OT_SOUND;
        shots(v, "polish-sound");
        v.launcher.optionsTab = Launcher.OT_VERSION;
        v.toast(PrefKeys.BG_PARALLAX_TOAST);
        shots(v, "polish-notice");
    }

    /** With the player's own 240x320 jar the logo is on the picture (skipped without the file). */
    @Test
    public void homeWithTheLogo() throws Exception {
        String m = System.getProperty("unleashed.mobileJar");
        File jar = new File(m == null || m.isEmpty() ? "/home/claude/gamefiles/game_240x320_v125.jar" : m);
        org.junit.Assume.assumeTrue(jar.isFile());
        LauncherView v = view();
        Bitmap before = draw(v, 1920, 1080);
        File to = ArtSettings.jar(RuntimeEnvironment.getApplication());
        to.getParentFile().mkdirs();
        Files.copy(jar.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        draw(v, 1920, 1080);
        for (int i = 0; i < 100; i++) {
            Thread.sleep(50);
            if (v.drawTitle(null, 0, 0, 400, 200) || i > 40) break;
        }
        shots(v, "polish-home-logo");
        assertFalse(before.sameAs(draw(v, 1920, 1080)));
    }
}
