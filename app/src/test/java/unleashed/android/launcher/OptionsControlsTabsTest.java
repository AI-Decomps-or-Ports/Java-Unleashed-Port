package unleashed.android.launcher;

import static org.junit.Assert.*;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.KeyEvent;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import unleashed.android.ArtSettings;
import unleashed.android.Settings;
import unleashed.android.input.KeyMap;
import unleashed.android.input.MidpKeys;
import unleashed.android.touch.TouchLayouts;
import unleashed.launcher.Launcher;
import unleashed.launcher.Ui;

/**
 * OPTIONS' CONTROLLER and TOUCH tabs on Android: the tab row fits every screen shape in the real font,
 * a controller button is bound from the page and saved in the game's key map, TOUCH's buttons open the
 * editor for the chosen layout and reset it. Stills go to build/launcher-shots (bind-tabs-*).
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w914dp-h411dp-land-420dpi") // a phone's density: touch buttons at their real size
public class OptionsControlsTabsTest {
    final List<String> calls = new ArrayList<>();
    LauncherView.Actions actions = new LauncherView.Actions() {
        public void chooseGameFile() {}
        public void musicChanged() {}
        public void editTouchLayout() { calls.add("edit"); }
        public void editTouchLayout(boolean werehog) { calls.add("edit " + (werehog ? "werehog" : "day")); }
        public void play() {}
        public void quit() {}
    };
    Context ctx;
    LauncherView v;
    SharedPreferences in;

    @Before
    public void setUp() {
        ctx = RuntimeEnvironment.getApplication();
        ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putBoolean(unleashed.launcher.PrefKeys.AI_ACKNOWLEDGED, true).commit();
        in = ctx.getSharedPreferences(Settings.INPUT, Context.MODE_PRIVATE);
        in.edit().clear().commit();
        v = new LauncherView(ctx, actions, new File(ctx.getFilesDir(), "game"), "0.1.0");
        v.launcher.screen = Launcher.S_OPTIONS;
    }

    @org.junit.After
    public void tearDown() throws Exception {
        setStillsNow(false);
    }

    Bitmap draw(int w, int h) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        return b;
    }

    void shot(String name, int w, int h) throws Exception {
        Bitmap b = draw(w, h);
        String dir = System.getProperty("shots.dir", "build/launcher-shots");
        new File(dir).mkdirs();
        try (FileOutputStream o = new FileOutputStream(dir + "/" + name + ".png")) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        }
    }

    void tap(int widget, int w, int h) {
        float[] r = v.ui.widgetRect(widget);
        float k = h / 540f;
        v.ui.pointer(Ui.P_DOWN, (r[0] + r[2]) / 2 * k, (r[1] + r[3]) / 2 * k, false);
        v.ui.pointer(Ui.P_UP, (r[0] + r[2]) / 2 * k, (r[1] + r[3]) / 2 * k, false);
        draw(w, h);
    }

    /** 20:9, 16:9 (the Retroid Pocket Duo's top screen), 800x480, 4:3. */
    static final int[][] SIZES = {{2400, 1080}, {1920, 1080}, {800, 480}, {1024, 768}};

    @Test
    public void theTabRowFitsEveryScreenShape() {
        AndroidGfx g = new AndroidGfx(ctx.getAssets());
        g.begin(new Canvas(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)), 1);
        for (int[] s : SIZES) {
            draw(s[0], s[1]);
            float vw = 540f * s[0] / s[1], right = -1, rowY = v.ui.widgetRect(0)[1];
            // eight tabs (the merged OPTIONS): one row, or two rows on the 4:3 screen, each left to right
            boolean twoRows = false;
            for (int i = 0; i < Launcher.OPTIONS_TABS.length; i++) {
                float[] r = v.ui.widgetRect(i);
                String m = s[0] + "x" + s[1] + " " + Launcher.OPTIONS_TABS[i];
                if (r[1] != rowY) {
                    assertTrue(m + " starts the second row below the first", r[1] > rowY && !twoRows);
                    twoRows = true;
                    rowY = r[1];
                    right = -1;
                }
                assertTrue(m + " after the one before", r[0] > right);
                assertTrue(m + " on the screen", r[0] >= 0 && r[2] <= vw);
                assertTrue(m + "'s name fits", g.textWidth(Ui.F_REG, 16, Launcher.OPTIONS_TABS[i], 0) + 8 <= r[2] - r[0]);
                right = r[2];
            }
            assertEquals(s[0] + "x" + s[1] + ": two rows only on 4:3", s[0] * 3 == s[1] * 4, twoRows);
        }
        g.end();
    }

    /** Every tab's text ends above the panel's foot: the foot looks the same as on GAME, whose page is short. */
    @Test
    public void everyTabsTextEndsAboveThePanelsFoot() throws Exception {
        for (boolean jar : new boolean[] {false, true}) {
            if (jar) {
                File f = ArtSettings.jar(ctx);
                f.getParentFile().mkdirs();
                f.createNewFile();
                assertTrue(ArtSettings.hasJar(ctx));
            }
            for (int[] s : SIZES) {
                Bitmap game = tabAt(Launcher.OT_GAME, s);
                for (int t = 0; t < Launcher.OPTIONS_TABS.length; t++) {
                    Bitmap b = tabAt(t, s);
                    float k = s[1] / 540f;
                    // the foot bar's height, inside the panel (its right end holds the corner)
                    for (int y = (int) (471 * k); y < (int) (480 * k); y++) {
                        for (int x = s[0] * 30 / 100; x < s[0] * 55 / 100; x++) {
                            assertEquals(Launcher.OPTIONS_TABS[t] + " " + s[0] + "x" + s[1] + (jar ? " with" : " without")
                                    + " the 240x320 file, at " + x + "," + y, game.getPixel(x, y), b.getPixel(x, y));
                        }
                    }
                }
            }
        }
    }

    private Bitmap tabAt(int tab, int[] s) {
        v.launcher.optionsTab = tab;
        v.ui.focus = tab;
        return draw(s[0], s[1]);
    }

    @Test
    public void aControllerButtonIsBoundAndSaved() throws Exception {
        v.launcher.optionsTab = Launcher.OT_CONTROLLER;
        draw(1920, 1080);
        shot("bind-tabs-android-controller-1920x1080", 1920, 1080);
        shot("bind-tabs-android-controller-2400x1080", 2400, 1080);
        shot("bind-tabs-android-controller-800x480", 800, 480);
        shot("bind-tabs-android-controller-1024x768", 1024, 768);
        v.launcher.binds.startCapture(5, false); // JUMP UP-LEFT
        shot("bind-tabs-android-controller-press-a-button", 1920, 1080);
        v.onKeyDown(KeyEvent.KEYCODE_BUTTON_L1, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_L1));
        assertFalse(v.launcher.binds.capturing());
        assertEquals("L1 is LB, now JUMP UP-LEFT", MidpKeys.KEY_NUM1,
                KeyMap.parse(in.getString(KeyMap.PREF_KEY, null)).get(KeyEvent.KEYCODE_BUTTON_L1));
        assertEquals(MidpKeys.KEY_NUM1, v.padBinds.get("LB"));
        // Back cancels a wait; B is bound while waiting, not taken as BACK
        v.launcher.binds.startCapture(0, false);
        v.onKeyDown(KeyEvent.KEYCODE_BUTTON_B, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_B));
        assertEquals(Launcher.S_OPTIONS, v.launcher.screen());
        assertEquals(MidpKeys.KEY_NUM2, v.padBinds.get("B"));
        v.launcher.binds.startCapture(0, false);
        v.onKeyDown(KeyEvent.KEYCODE_BACK, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK));
        assertFalse(v.launcher.binds.capturing());
        // RESET puts back the controller's buttons only
        v.padBinds.put("A", 0);
        v.padBinds.reset();
        assertEquals(KeyMap.defaults().get(KeyEvent.KEYCODE_BUTTON_A), v.padBinds.get("A"));
        assertEquals(KeyMap.defaults().get(KeyEvent.KEYCODE_BUTTON_L1), v.padBinds.get("LB"));
    }

    @Test
    public void controllerGlyphsFollowButtonStyle() throws Exception {
        v.launcher.optionsTab = Launcher.OT_CONTROLLER;
        draw(2400, 1080);
        assertEquals("AUTO without a PlayStation controller: XBOX", unleashed.launcher.BindTabs.STYLE_XBOX, v.launcher.binds.style());
        in.edit().putString(Settings.KEY_BUTTON_STYLE, "playstation").commit();
        shot("merge-android-controller-playstation-2400x1080", 2400, 1080);
        assertEquals(unleashed.launcher.BindTabs.STYLE_PLAYSTATION, v.launcher.binds.style());
        shot("merge-android-controller-playstation-1440x1080", 1440, 1080);
        in.edit().putString(Settings.KEY_BUTTON_STYLE, "xbox").commit();
        draw(2400, 1080);
        assertEquals(unleashed.launcher.BindTabs.STYLE_XBOX, v.launcher.binds.style());
    }

    @Test
    public void touchPreviewShowsTheFacesWithYourControls() throws Exception {
        gameFiles();
        setStillsNow(true);
        v.launcher.optionsTab = Launcher.OT_TOUCH;
        v.launcher.touchWerehog = false;
        shot("merge-android-touch-day-faces-2400x1080", 2400, 1080); // BUTTON PROMPTS: YOUR CONTROLS (the default)
        v.launcher.touchWerehog = true;
        shot("merge-android-touch-werehog-faces-2400x1080", 2400, 1080);
        in.edit().putString(Settings.KEY_TOUCH_STYLE, "round").commit();
        shot("merge-android-touch-werehog-faces-round-2400x1080", 2400, 1080);
        in.edit().remove(Settings.KEY_TOUCH_STYLE).putBoolean(Settings.KEY_PROMPTS, false).commit();
        v.launcher.touchWerehog = false;
        shot("merge-android-touch-day-original-2400x1080", 2400, 1080);
    }

    /** The game files for the preview's stage stills, where this computer has them (never committed). */
    static void gameFiles() throws Exception {
        File jar = new File(System.getProperty("unleashed.gameJar", "/home/claude/gamefiles/game.jar"));
        if (!jar.isFile()) jar = new File("../game-files/game.jar");
        if (jar.isFile()) unleashed.advance.stage.GameData.installPath(jar);
    }

    @Test
    public void touchShowsThePreviewAndItsButtonsEditAndReset() throws Exception {
        gameFiles();
        setStillsNow(true);
        v.launcher.optionsTab = Launcher.OT_TOUCH;
        int w = 2400, h = 1080, n = Launcher.OPTIONS_TABS.length;
        draw(w, h);
        // DAY, WEREHOG, SHOW, STYLE, OPACITY, VIBRATE, LAYOUT EDIT, LAYOUT RESET
        assertTrue(v.ui.widgetCount() >= n + 8);
        for (String style : new String[] {"classic", "round"}) {
            in.edit().putString(Settings.KEY_TOUCH_STYLE, style).commit();
            v.launcher.touchWerehog = false;
            shot("bind-tabs-android-touch-day-" + style, w, h);
            v.launcher.touchWerehog = true;
            shot("bind-tabs-android-touch-werehog-" + style, w, h);
        }
        in.edit().remove(Settings.KEY_TOUCH_STYLE).commit();
        v.launcher.touchWerehog = false;
        shot("bind-tabs-android-touch-day-classic-1920x1080", 1920, 1080);
        shot("bind-tabs-android-touch-day-classic-800x480", 800, 480);
        shot("bind-tabs-android-touch-day-classic-1024x768", 1024, 768);
        v.launcher.touchWerehog = true;
        shot("bind-tabs-android-touch-werehog-classic-1920x1080", 1920, 1080);
        v.launcher.touchWerehog = false;
        draw(w, h);
        tap(n + 1, w, h); // WEREHOG
        assertTrue(v.launcher.touchWerehog);
        tap(n + 6, w, h); // LAYOUT: EDIT
        assertEquals("edit werehog", calls.get(calls.size() - 1));
        tap(n, w, h); // DAY
        tap(n + 6, w, h);
        assertEquals("edit day", calls.get(calls.size() - 1));
        // STYLE changes the setting the preview reads
        tap(n + 3, w, h);
        assertEquals("round", in.getString(Settings.KEY_TOUCH_STYLE, null));
        // RESET asks, then resets the chosen layout
        TouchLayouts.store(in, false, "2;jump:R0.3000:B0.3000:0.2000");
        tap(n + 7, w, h);
        assertEquals(Launcher.M_CONFIRM, v.launcher.modal);
        draw(w, h); // the dialog's buttons
        tap(v.ui.widgetCount() - 1, w, h); // the dialog's RESET
        assertNull(in.getString(TouchLayouts.DAY_KEY, null));
    }

    static void setStillsNow(boolean on) throws Exception {
        java.lang.reflect.Field f = unleashed.android.touch.TouchPreview.class.getDeclaredField("drawStillsNow");
        f.setAccessible(true);
        f.setBoolean(null, on);
    }
}
