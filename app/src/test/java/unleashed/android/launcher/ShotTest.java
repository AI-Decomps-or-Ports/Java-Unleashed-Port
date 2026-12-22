package unleashed.android.launcher;

import unleashed.launcher.Texts;
import unleashed.launcher.Launcher;
import unleashed.launcher.GameFile;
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

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w800dp-h360dp-land")
public class ShotTest {
    LauncherView.Actions none = new LauncherView.Actions() {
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
        new File(System.getProperty("shots.dir", "build/launcher-shots")).mkdirs();
        try (FileOutputStream o = new FileOutputStream(System.getProperty("shots.dir", "build/launcher-shots") + "/" + name + ".png")) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    @Test
    public void screens() throws Exception {
        android.content.Context ctx = RuntimeEnvironment.getApplication();
        File gd = new File(ctx.getFilesDir(), "game");
        LauncherView v = new LauncherView(ctx, none, gd, "0.1.0");
        int w = 2400, h = 1080;
        v.launcher.screen = Launcher.S_DISCLOSURE;
        shot(v, "0-ai-disclosure", w, h);
        shot(v, "0b-ai-disclosure-16x9", 1920, 1080);
        v.launcher.screen = Launcher.S_SETUP;
        shot(v, "1-setup", w, h);
        // a passed check, without needing the game file
        v.fileChosen("SonicUnleashed_176x220.jar", new GameFile.Check(true, "Sonic Unleashed 1.2.9 (English, 176x220). Good to go!", null));
        shot(v, "2-setup-ok", w, h);
        v.fileChosen("other.jar", GameFile.check(new java.io.ByteArrayInputStream("PK\3\4nope".getBytes())));
        shot(v, "3-setup-bad", w, h);
        v.launcher.screen = Launcher.S_WORK; v.launcher.jobStep = 2; v.launcher.jobFrac = 0.6; v.launcher.jobStatus = "7.2"; v.launcher.jobDone = 0;
        shot(v, "4-work", w, h);
        v.launcher.screen = Launcher.S_HOME; shot(v, "5-home", w, h);
        // OPTIONS: every category, at 20:9, 16:9, 800x480 and 4:3
        v.launcher.screen = Launcher.S_OPTIONS;
        for (int t = 0; t < Launcher.OPTIONS_TABS.length; t++) {
            v.launcher.optionsTab = t;
            String n = "6-options-" + (t + 1) + "-" + Launcher.OPTIONS_TABS[t].toLowerCase(java.util.Locale.ROOT);
            shot(v, n, w, h);
            shot(v, n + "-16x9", 1920, 1080);
            shot(v, n + "-800x480", 800, 480);
            shot(v, n + "-4x3", 1440, 1080);
        }
        // DISPLAY: PIXELS: WHOLE (SHARPEST), and greyed out (SHARP ONLY) with SCALING: SOFT
        v.launcher.optionsTab = Launcher.OT_DISPLAY;
        android.content.SharedPreferences display = ctx.getSharedPreferences("display", android.content.Context.MODE_PRIVATE);
        display.edit().putBoolean("integer_scale", true).commit();
        shot(v, "6b-options-display-pixels-whole", w, h);
        shot(v, "6b-options-display-pixels-whole-16x9", 1920, 1080);
        display.edit().putString("scaling", "smooth").commit();
        shot(v, "6b-options-display-pixels-soft-greyed", w, h);
        shot(v, "6b-options-display-pixels-soft-greyed-800x480", 800, 480);
        display.edit().clear().commit();
        // GAMEPLAY: ADVANCE on GAME
        v.launcher.optionsTab = Launcher.OT_GAME;
        ctx.getSharedPreferences("gameplay", android.content.Context.MODE_PRIVATE).edit().putString("mode", "advance").commit();
        shot(v, "6c-options-game-advance-800x480", 800, 480);
        ctx.getSharedPreferences("gameplay", android.content.Context.MODE_PRIVATE).edit().clear().commit();
        // MENUS: NEW, MENU BACKGROUND STAGE (MENU STAGE, STYLE SPLIT, SPLIT LINE), then ORIGINAL with widescreen (MENU EFFECTS)
        v.launcher.optionsTab = Launcher.OT_MENUS;
        android.content.SharedPreferences.Editor disp = ctx.getSharedPreferences("display", android.content.Context.MODE_PRIVATE).edit();
        ctx.getSharedPreferences("enhance", android.content.Context.MODE_PRIVATE).edit().putBoolean("settings_in_game", true).commit();
        disp.putString("menu_background", "stage").putString("menu_stage", "apotos").putString("menu_stage_style", "split").commit();
        shot(v, "6m-options-menus-stage-split", w, h);
        shot(v, "6m-options-menus-stage-split-800x480", 800, 480);
        shot(v, "6m-options-menus-stage-split-4x3", 1024, 768);
        disp.putString("menu_background", "original").putString("menu_effects", "mosaic").putInt("width", 391).commit();
        shot(v, "6n-options-menus-effects-wide", w, h);
        disp.clear().commit();
        ctx.getSharedPreferences("enhance", android.content.Context.MODE_PRIVATE).edit().remove("settings_in_game").commit();
        // VERSION with a 240x320 file (an empty stand-in: only its presence is read here): CLASSIC, then MOBILE
        v.launcher.optionsTab = Launcher.OT_VERSION;
        File hd = unleashed.android.ArtSettings.jar(ctx);
        hd.getParentFile().mkdirs();
        new FileOutputStream(hd).close();
        shot(v, "6d-options-version-classic", w, h);
        // CLASSIC with a stage ON: both stage rows greyed NEEDS MOBILE; pressing MAZURI asks, YES switches
        ctx.getSharedPreferences("extras", android.content.Context.MODE_PRIVATE).edit().putBoolean("chunnan3", true).commit();
        shot(v, "6d1-options-version-classic-needs-mobile-16x9", 1920, 1080);
        shot(v, "6d1-options-version-classic-needs-mobile-800x480", 800, 480);
        shot(v, "6d1-options-version-classic-needs-mobile-4x3", 1440, 1080);
        shot(v, "6d1-options-version-classic-needs-mobile", w, h);
        v.ui.focus = Launcher.OT_VERSION; // as when OPTIONS opens with a controller: on the open tab
        v.ui.nav(unleashed.launcher.Ui.NAV_DOWN); // a controller: the selection shows
        shot(v, "6d-tmp", w, h);
        v.ui.focus = Launcher.OPTIONS_TABS.length + 2; // VERSION, HUD, then MAZURI
        shot(v, "6d-tmp", w, h);
        v.ui.nav(unleashed.launcher.Ui.NAV_OK);
        shot(v, "6d-tmp", w, h);
        shot(v, "6d2-options-version-switch-to-mobile", w, h);
        shot(v, "6d2-options-version-switch-to-mobile-16x9", 1920, 1080);
        v.ui.nav(unleashed.launcher.Ui.NAV_RIGHT);
        shot(v, "6d-tmp", w, h);
        v.ui.nav(unleashed.launcher.Ui.NAV_OK);
        shot(v, "6d-tmp", w, h);
        shot(v, "6d3-options-version-after-yes", w, h);
        new File(System.getProperty("shots.dir", "build/launcher-shots") + "/6d-tmp.png").delete();
        v.ui.pointer(unleashed.launcher.Ui.P_MOVE, -100, -100, false); // back to touch
        ctx.getSharedPreferences("art", android.content.Context.MODE_PRIVATE).edit().clear().commit();
        ctx.getSharedPreferences("extras", android.content.Context.MODE_PRIVATE).edit().clear().commit();
        ctx.getSharedPreferences("art", android.content.Context.MODE_PRIVATE).edit().putString("art", "mobile").commit();
        ctx.getSharedPreferences("extras", android.content.Context.MODE_PRIVATE).edit().putBoolean("stages125", true).commit();
        shot(v, "6e-options-version-mobile", w, h);
        shot(v, "6f-options-version-mobile-800x480", 800, 480);
        ctx.getSharedPreferences("art", android.content.Context.MODE_PRIVATE).edit().clear().commit();
        ctx.getSharedPreferences("extras", android.content.Context.MODE_PRIVATE).edit().clear().commit();
        hd.delete();
        // a controller's selection on the open tab, and on a row of the page
        v.launcher.optionsTab = Launcher.OT_SOUND;
        v.launcher.screen = Launcher.S_HOME; shot(v, "6g-pad-tmp", 800, 480);
        v.launcher.screen = Launcher.S_OPTIONS; shot(v, "6g-pad-tmp", 800, 480);
        v.ui.nav(unleashed.launcher.Ui.NAV_DOWN);
        shot(v, "6g-options-sound-pad-on-tab", w, h);
        v.ui.nav(unleashed.launcher.Ui.NAV_DOWN);
        shot(v, "6g-pad-tmp", w, h);
        v.ui.nav(unleashed.launcher.Ui.NAV_DOWN);
        shot(v, "6h-options-sound-pad-on-row", w, h);
        new File(System.getProperty("shots.dir", "build/launcher-shots") + "/6g-pad-tmp.png").delete();
        v.ui.pointer(unleashed.launcher.Ui.P_MOVE, -100, -100, false); // back to touch: no frame
        v.launcher.screen = Launcher.S_CONTROLS; shot(v, "7-controls", w, h);
        v.launcher.screen = Launcher.S_CREDITS; shot(v, "8-credits", w, h);
        Texts.spritePackLoaded = true; // the row a loaded sprite pack adds (no pack loader yet)
        shot(v, "8b-credits-sprite-pack", w, h);
        shot(v, "8c-credits-sprite-pack-16x9", 1920, 1080);
        Texts.spritePackLoaded = false;
        v.launcher.screen = Launcher.S_HOME; v.launcher.modal = Launcher.M_FORGET; shot(v, "9-forget", w, h);
        v.launcher.modal = 0; v.launcher.screen = Launcher.S_HOME; shot(v, "10-home-16x9", 1920, 1080);
        shot(v, "10b-home-800x480", 800, 480); // the 240x320 jar link must not touch the text above it
        v.launcher.bugReport.enter(Launcher.S_HOME);
        shot(v, "11-bug-report", w, h);
        shot(v, "11b-bug-report-16x9", 1920, 1080);
        v.launcher.screen = Launcher.S_UPDATES; shot(v, "12-updates", w, h);
    }
}
