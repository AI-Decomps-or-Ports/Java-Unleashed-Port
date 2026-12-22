package unleashed.android.touch;

import static org.junit.Assert.*;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import unleashed.android.Settings;
import unleashed.android.Viewport;

/**
 * The two touch layouts (day stages, Werehog stages): saved apart, the old single layout becoming the
 * day one with the Werehog's starting from it, the game switching by what is played, and OPTIONS >
 * TOUCH's preview following the saved places, style and opacity.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w914dp-h411dp-land-420dpi")
public class TouchLayoutsTest {
    private Activity activity;
    private SharedPreferences in;
    private static final int W = 2400, H = 1080;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        in = activity.getSharedPreferences(Settings.INPUT, Context.MODE_PRIVATE);
        in.edit().clear().commit();
    }

    private TouchLayout defaults() {
        return TouchLayout.defaults(W, H, Viewport.fit(W, H, 176, 220, false), 2.625f);
    }

    private String jumpAt(float x) {
        return defaults().moved(TouchControl.JUMP, x, 700, W, H).serialize();
    }

    @Test
    public void theTwoLayoutsAreSavedApart() {
        assertTrue(TouchLayouts.store(in, false, jumpAt(1500)));
        assertTrue(TouchLayouts.store(in, true, jumpAt(1900)));
        assertEquals(jumpAt(1500), TouchLayouts.saved(activity, false));
        assertEquals(jumpAt(1900), TouchLayouts.saved(activity, true));
        // RESET: the day layout back to the defaults; the Werehog's keeps its own
        TouchLayouts.store(in, false, null);
        assertNull(TouchLayouts.saved(activity, false));
        assertEquals(jumpAt(1900), TouchLayouts.saved(activity, true));
        // the Werehog's RESET gives his own defaults, not the day layout's
        TouchLayouts.store(in, false, jumpAt(1500));
        TouchLayouts.store(in, true, null);
        assertEquals(TouchLayouts.DEFAULTS, in.getString(TouchLayouts.WEREHOG_KEY, null));
        assertNull(TouchLayouts.saved(activity, true));
        assertEquals(jumpAt(1500), TouchLayouts.saved(activity, false));
    }

    @Test
    public void anOldSingleLayoutBecomesTheDayOneAndTheWerehogsStartsFromIt() {
        in.edit().putString(TouchLayout.PREF_KEY, jumpAt(1600)).commit(); // as saved before the split
        assertEquals(jumpAt(1600), TouchLayouts.saved(activity, false));
        assertEquals("his layout starts from it", jumpAt(1600), TouchLayouts.saved(activity, true));
        TouchLayout were = TouchLayout.parse(TouchLayouts.saved(activity, true), defaults());
        assertEquals("his 1 and 3 where they were", defaults().get(TouchControl.JUMP_LEFT), were.get(TouchControl.JUMP_LEFT));
        // changing the day layout keeps the Werehog's places as they were
        TouchLayouts.store(in, false, jumpAt(1200));
        assertEquals(jumpAt(1200), TouchLayouts.saved(activity, false));
        assertEquals(jumpAt(1600), TouchLayouts.saved(activity, true));
        // a player who never saved a layout: both are the defaults, and stay apart once one changes
        in.edit().clear().commit();
        assertNull(TouchLayouts.saved(activity, true));
        TouchLayouts.store(in, false, jumpAt(1300));
        assertNull("the Werehog's stays the defaults", TouchLayouts.saved(activity, true));
    }

    @Test
    public void theDayLayoutHasNoWerehogButtons() {
        assertFalse(TouchLayouts.has(TouchControl.JUMP_LEFT, false));
        assertFalse(TouchLayouts.has(TouchControl.JUMP_RIGHT, false));
        for (TouchControl c : TouchControl.values()) assertTrue(TouchLayouts.has(c, true));
        assertTrue(TouchLayouts.has(TouchControl.BOOST, false));
    }

    @Test
    public void theGameSwitchesLayoutByWhatIsPlayed() {
        TouchControlsView v = new TouchControlsView(activity, (code, down) -> { });
        v.setViewport(Viewport.fit(W, H, 176, 220, false));
        v.setSavedLayouts(jumpAt(1500), jumpAt(1900));
        v.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, W, H);
        assertEquals(1500, v.layout().bounds(TouchControl.JUMP, W, H).cx, 1);
        v.setWerehog(true); // unleashed.port.TouchHints.werehogInPlay, read each frame by TouchControls
        assertTrue(v.werehogLayout());
        assertEquals(1900, v.layout().bounds(TouchControl.JUMP, W, H).cx, 1);
        v.setWerehog(false);
        assertEquals(1500, v.layout().bounds(TouchControl.JUMP, W, H).cx, 1);
        // the editor's result for one layout leaves the other alone
        v.setSavedLayout(true, jumpAt(1800));
        assertEquals(1500, v.layout().bounds(TouchControl.JUMP, W, H).cx, 1);
        v.setWerehog(true);
        assertEquals(1800, v.layout().bounds(TouchControl.JUMP, W, H).cx, 1);
    }

    @Test
    public void theEditorEditsTheLayoutItWasOpenedFor() {
        TouchLayoutEditorActivity e = Robolectric.buildActivity(TouchLayoutEditorActivity.class,
                TouchLayoutEditorActivity.intent(activity, true)).setup().get();
        e.save(jumpAt(1700));
        assertEquals(jumpAt(1700), in.getString(TouchLayouts.WEREHOG_KEY, null));
        assertNull(in.getString(TouchLayouts.DAY_KEY, null));
        assertTrue(org.robolectric.Shadows.shadowOf(e).getResultIntent().getBooleanExtra(TouchLayoutEditorActivity.EXTRA_WEREHOG, false));
    }

    @Test
    public void thePreviewShowsTheFacesWithYourControlsAndLeavesTheGamesSwitchesAlone() {
        TouchPreview p = new TouchPreview(activity);
        Bitmap faces = Bitmap.createBitmap(1200, 540, Bitmap.Config.ARGB_8888);
        Bitmap numbers = Bitmap.createBitmap(1200, 540, Bitmap.Config.ARGB_8888);
        unleashed.port.KeyPrompts.enabled = false;
        TouchFaces.werehog = false;
        p.draw(new Canvas(faces), 0, 0, 1200, 540, W, H, true); // BUTTON PROMPTS: YOUR CONTROLS by default
        assertTrue(p.lastFaces);
        assertFalse("the game's switch is put back", unleashed.port.KeyPrompts.enabled);
        assertFalse(TouchFaces.werehog);
        in.edit().putBoolean(Settings.KEY_PROMPTS, false).commit();
        p.draw(new Canvas(numbers), 0, 0, 1200, 540, W, H, true);
        assertFalse(p.lastFaces);
        int differ = 0;
        for (int y = 0; y < 540; y++) {
            for (int x = 0; x < 1200; x++) {
                if (faces.getPixel(x, y) != numbers.getPixel(x, y)) differ++;
            }
        }
        assertTrue("faces in place of the numbers: " + differ + " pixels", differ > 50);
    }

    @Test
    public void thePreviewShowsTheSavedPlacesStyleAndOpacity() {
        TouchPreview p = new TouchPreview(activity);
        Bitmap b = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        TouchLayouts.store(in, false, jumpAt(1500));
        TouchLayouts.store(in, true, jumpAt(1900));
        in.edit().putString(Settings.KEY_TOUCH_STYLE, Settings.TOUCH_STYLE_ROUND).putInt(Settings.KEY_TOUCH_OPACITY, 40).commit();
        p.draw(c, 0, 0, 400, 200, W, H, false);
        assertTrue(p.lastRound);
        assertEquals(Math.round(40 * 2.55f), p.lastAlpha);
        assertEquals("day: D-pad, JUMP, BOOST, PAUSE, OK", 5, p.lastBounds.length);
        float k = jump(p).halfH / defaults().bounds(TouchControl.JUMP, W, H).halfH;
        assertEquals(1500 * k, jump(p).cx, 1.5f);
        p.draw(c, 0, 0, 400, 200, W, H, true);
        assertEquals("the Werehog's: his 1 and 3 too", 7, p.lastBounds.length);
        assertEquals(1900 * k, jump(p).cx, 1.5f);
        in.edit().putString(Settings.KEY_TOUCH_STYLE, Settings.TOUCH_STYLE_CLASSIC).putInt(Settings.KEY_TOUCH_OPACITY, 100).commit();
        TouchLayouts.store(in, true, jumpAt(2000));
        p.draw(c, 0, 0, 400, 200, W, H, true);
        assertFalse("a change shows at once", p.lastRound);
        assertEquals(255, p.lastAlpha);
        assertEquals(2000 * k, jump(p).cx, 1.5f);
    }

    @Test
    public void thePreviewShowsAStillOfThePlayersGameBehindTheButtons() throws Exception {
        java.io.File jar = new java.io.File(System.getProperty("unleashed.gameJar", "/home/claude/gamefiles/game.jar"));
        if (!jar.isFile()) jar = new java.io.File("../game-files/game.jar");
        org.junit.Assume.assumeTrue("needs the game files", jar.isFile());
        unleashed.advance.stage.GameData.installPath(jar);
        TouchPreview.drawStillsNow = true;
        try {
            TouchPreview p = new TouchPreview(activity);
            Bitmap b = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888);
            p.draw(new Canvas(b), 0, 0, 800, 400, W, H, false);
            assertTrue("the day stage's still", p.lastStill);
            p.draw(new Canvas(b), 0, 0, 800, 400, W, H, true);
            assertTrue("the Werehog stage's still", p.lastStill);
        } finally {
            TouchPreview.drawStillsNow = false;
        }
    }

    private static TouchLayout.Bounds jump(TouchPreview p) {
        for (TouchLayout.Bounds b : p.lastBounds) if (b.control == TouchControl.JUMP) return b;
        throw new AssertionError("no JUMP");
    }
}
