package unleashed.menus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import unleashed.hdart.HdArt;
import unleashed.hdart.MobileHud;
import unleashed.port.Extras;
import unleashed.port.GameOptions;
import unleashed.port.Gameplay;
import unleashed.port.InGameSettings;

public class PortSettingsTest {
    /** The launcher's settings as a map "file/key" -> value, with the platform's calls counted. */
    static final class Store implements InGameSettings.Platform {
        final Map<String, Object> v = new HashMap<>();
        boolean jar;
        int wide = 391, musicChanges, effectsPercent = -1;

        @Override public String getString(String f, String k, String d) { Object o = v.get(f + "/" + k); return o == null ? d : (String) o; }
        @Override public int getInt(String f, String k, int d) { Object o = v.get(f + "/" + k); return o == null ? d : (Integer) o; }
        @Override public void putString(String f, String k, String value) { v.put(f + "/" + k, value); }
        @Override public void putInt(String f, String k, int value) { v.put(f + "/" + k, value); }
        @Override public boolean getBoolean(String f, String k, boolean d) { Object o = v.get(f + "/" + k); return o == null ? d : (Boolean) o; }
        @Override public void putBoolean(String f, String k, boolean value) { v.put(f + "/" + k, value); }
        boolean pixelsLive;
        int pixelsChanges;
        @Override public boolean pixelsChanged() { pixelsChanges++; return pixelsLive; }
        @Override public boolean hasHdJar() { return jar; }
        @Override public int wideWidth() { return wide; }
        @Override public void musicVolumeChanged() { musicChanges++; }
        @Override public void effectsVolumeChanged(int percent) { effectsPercent = percent; }
    }

    private Store store;

    @Before
    public void setUp() {
        store = new Store();
        Extras.musicVolume = 100;
        HdArt.setMobile(false);
        MobileHud.setMobile(false);
        HdArt.setDrawMode(HdArt.HIRES);
    }

    @After
    public void tearDown() {
        Extras.musicVolume = 100;
        HdArt.setMobile(false);
        MobileHud.setMobile(false);
        HdArt.setDrawMode(HdArt.HIRES);
        Gameplay.advance = true;
        GameOptions.ringScatter = false;
        GameOptions.drownWarning = false;
        GameOptions.backgroundParallax = false;
        unleashed.port.MenuLook.reset();
    }

    @Test
    public void menuRowsStartAtTheOriginalLookAndChangeItLive() {
        unleashed.port.MenuLook.reset();
        PortSettings s = PortSettings.load(store, 391);
        OptionsPage page = OptionsPage.main(null);
        for (int id : new int[] {OptionsPage.MENU_BG, OptionsPage.MENU_STAGE, OptionsPage.MENU_TIME, OptionsPage.MENU_LINE, OptionsPage.MENU_FX}) {
            assertTrue("on the page: " + id, page.has(id));
        }
        assertEquals("ORIGINAL", s.value(OptionsPage.MENU_BG, true));
        assertEquals("OFF", s.value(OptionsPage.MENU_FX, true));
        assertTrue("effects: widescreen with ORIGINAL", s.available(OptionsPage.MENU_FX));
        assertFalse(s.available(OptionsPage.MENU_STAGE));
        assertFalse(s.available(OptionsPage.MENU_LINE));
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.MENU_FX, 1));
        assertEquals(unleashed.port.MenuLook.DARKENED, unleashed.port.MenuLook.effects);
        assertEquals("darkened", store.v.get("display/menu_effects"));
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.MENU_BG, -1));
        assertEquals("left from ORIGINAL: STAGE", unleashed.port.MenuLook.STAGE, unleashed.port.MenuLook.background);
        assertEquals("stage", store.v.get("display/menu_background"));
        assertTrue(s.available(OptionsPage.MENU_STAGE));
        assertTrue(s.available(OptionsPage.MENU_TIME));
        assertFalse("effects only with ORIGINAL", s.available(OptionsPage.MENU_FX));
        assertEquals(PortSettings.NOTHING, s.change(OptionsPage.MENU_FX, 1));
        assertEquals("DAY", s.value(OptionsPage.MENU_TIME, true));
        s.change(OptionsPage.MENU_TIME, -1);
        assertEquals("SPLIT", s.value(OptionsPage.MENU_TIME, true));
        assertEquals(unleashed.port.MenuLook.SPLIT, unleashed.port.MenuLook.stageStyle);
        assertTrue("SPLIT LINE for a split stage", s.available(OptionsPage.MENU_LINE));
        assertEquals("DIAGONAL", s.value(OptionsPage.MENU_LINE, true));
        s.change(OptionsPage.MENU_LINE, 1);
        assertEquals(unleashed.port.MenuLook.STRAIGHT, unleashed.port.MenuLook.splitLine);
        s.change(OptionsPage.MENU_STAGE, 1);
        s.change(OptionsPage.MENU_STAGE, 1);
        assertEquals("APOTOS", s.value(OptionsPage.MENU_STAGE, true));
        assertEquals(unleashed.port.MenuLook.APOTOS, unleashed.port.MenuLook.stage);
        s.change(OptionsPage.MENU_STAGE, 1);
        s.change(OptionsPage.MENU_STAGE, 1);
        assertEquals("no MAZURI without the 240x320 art", "CYCLE", s.value(OptionsPage.MENU_STAGE, true));
        store.v.put("display/menu_background", "original");
        assertFalse("effects need widescreen", PortSettings.load(store, 176).available(OptionsPage.MENU_FX));
    }

    @Test
    public void defaultsAreTheLaunchers() {
        PortSettings s = PortSettings.load(store, 176);
        assertEquals("10", s.value(OptionsPage.MUSIC, true));
        assertEquals("7", s.value(OptionsPage.EFFECTS, true));
        assertEquals("CLASSIC", s.value(OptionsPage.HUD, true));
        assertEquals("CLASSIC", s.value(OptionsPage.ART, true));
        assertEquals("ORIGINAL", s.value(OptionsPage.SCREEN, true));
        assertEquals("FILL", s.value(OptionsPage.PIXELS, true));
        assertTrue("sharp pixels by default: PIXELS applies", s.available(OptionsPage.PIXELS));
        assertEquals("CLASSIC", s.value(OptionsPage.STYLE, true));
        assertEquals("ONE", s.value(OptionsPage.RINGS, true));
        assertEquals("OFF", s.value(OptionsPage.DROWN, true));
        assertEquals("ON", s.value(OptionsPage.SOUND, true));
        assertEquals("OFF", s.value(OptionsPage.SOUND, false));
        assertFalse(s.available(OptionsPage.HUD));
        assertFalse(s.available(OptionsPage.ART));
        assertFalse(s.available(OptionsPage.TOUCH));
        assertEquals("ORIGINAL", s.value(OptionsPage.BG_SCROLL, true));
        assertFalse("BG SCROLL is about the 240x320 art: it needs the jar", s.available(OptionsPage.BG_SCROLL));
    }

    /** BG SCROLL (BACKGROUND SCROLL, VERSION tab): ORIGINAL / PARALLAX in the launcher's "art" file, at once. */
    @Test
    public void backgroundScrollSwitchesAtOnceInTheLaunchersKey() {
        PortSettings s = PortSettings.load(store, 176);
        assertEquals("no jar: nothing", PortSettings.NOTHING, s.change(OptionsPage.BG_SCROLL, 1));
        assertFalse(GameOptions.backgroundParallax);
        store.jar = true;
        s = PortSettings.load(store, 176);
        assertTrue(s.available(OptionsPage.BG_SCROLL));
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.BG_SCROLL, 1));
        assertEquals(1, store.getInt("art", "bg_scroll", -1));
        assertTrue(GameOptions.backgroundParallax);
        assertEquals("PARALLAX", s.value(OptionsPage.BG_SCROLL, true));
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.BG_SCROLL, -1));
        assertEquals(0, store.getInt("art", "bg_scroll", -1));
        assertFalse(GameOptions.backgroundParallax);
    }

    @Test
    public void pixelsFlipsTheLaunchersWholeNumberScale() {
        PortSettings s = PortSettings.load(store, 176);
        store.pixelsLive = true;
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.PIXELS, 1));
        assertEquals(Boolean.TRUE, store.v.get("display/integer_scale"));
        assertEquals("WHOLE", s.value(OptionsPage.PIXELS, true));
        assertEquals(1, store.pixelsChanges);
        store.pixelsLive = false; // a platform that can't redraw it now
        assertEquals(PortSettings.NEXT_START, s.change(OptionsPage.PIXELS, -1));
        assertEquals(Boolean.FALSE, store.v.get("display/integer_scale"));
        assertEquals("FILL", s.value(OptionsPage.PIXELS, true));
    }

    @Test
    public void pixelsIsGreyedOutForABlurredPicture() {
        for (String filtered : new String[] {"smooth", "upscale"}) {
            store.v.put("display/scaling", filtered);
            PortSettings s = PortSettings.load(store, 176);
            assertFalse(filtered, s.available(OptionsPage.PIXELS));
            assertEquals(PortSettings.NOTHING, s.change(OptionsPage.PIXELS, 1));
            assertEquals(null, store.v.get("display/integer_scale"));
        }
        // the MOBILE art and HUD are never blurred, whatever SCALING says
        store.jar = true;
        store.v.put("art/hud", "mobile");
        assertTrue(PortSettings.load(store, 176).available(OptionsPage.PIXELS));
    }

    @Test
    public void musicVolumeStepsByTenPercentAndPlaysAtOnce() {
        PortSettings s = PortSettings.load(store, 176);
        assertEquals(PortSettings.NOTHING, s.change(OptionsPage.MUSIC, 1)); // already 10
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.MUSIC, -1));
        assertEquals(90, store.getInt("extras", "music_volume", -1));
        assertEquals(90, Extras.musicVolume);
        assertEquals(1, store.musicChanges);
        for (int i = 0; i < 12; i++) {
            s.change(OptionsPage.MUSIC, -1);
        }
        assertEquals(0, store.getInt("extras", "music_volume", -1));
        assertEquals("0", s.value(OptionsPage.MUSIC, true));
    }

    @Test
    public void aVolumeTheLauncherStoredBetweenStepsIsRounded() {
        store.putInt("extras", "sfx_volume", 75);
        PortSettings s = PortSettings.load(store, 176);
        assertEquals("8", s.value(OptionsPage.EFFECTS, true));
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.EFFECTS, 1));
        assertEquals(90, store.getInt("extras", "sfx_volume", -1));
        assertEquals(90, store.effectsPercent);
    }

    @Test
    public void hudFollowsTheArtUntilChosenAsTheLauncherReadsIt() {
        store.jar = true;
        store.putString("art", "art", "mobile");
        PortSettings s = PortSettings.load(store, 176);
        assertEquals("MOBILE", s.value(OptionsPage.HUD, true));
        store.putString("art", "hud", "classic");
        assertEquals("CLASSIC", s.value(OptionsPage.HUD, true));
    }

    @Test
    public void artNeedingTheSharperScreenAppliesAtTheNextStart() {
        store.jar = true;
        PortSettings s = PortSettings.load(store, 176);
        // the test's screen is plain (1/1): MOBILE JAVA in HIRES needs the 5/4 screen
        assertEquals(PortSettings.NEXT_START, s.change(OptionsPage.ART, 1));
        assertEquals("mobile", store.getString("art", "art", null));
        assertFalse(HdArt.mobileChosen());
        assertEquals("MOBILE", s.value(OptionsPage.HUD, true)); // the HUD follows the art until chosen
        // without HIRES the 240x320 art is drawn on the plain screen at once
        HdArt.setDrawMode(HdArt.NEAREST);
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.HUD, 1));
        assertEquals("classic", store.getString("art", "hud", null));
        assertFalse(MobileHud.mobileChosen());
        assertTrue(HdArt.mobileChosen());
    }

    @Test
    public void artAndHudNeedTheJar() {
        PortSettings s = PortSettings.load(store, 176);
        assertEquals(PortSettings.NOTHING, s.change(OptionsPage.ART, 1));
        assertEquals(PortSettings.NOTHING, s.change(OptionsPage.HUD, 1));
        assertTrue(store.v.isEmpty());
    }

    @Test
    public void screenStoresTheLaunchersWidthAndAppliesAtTheNextStart() {
        PortSettings s = PortSettings.load(store, 176);
        assertEquals(PortSettings.NEXT_START, s.change(OptionsPage.SCREEN, 1));
        assertEquals(391, store.getInt("display", "width", -1));
        assertEquals("WIDE", s.value(OptionsPage.SCREEN, true));
        // back to the width the game runs at: nothing to wait for
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.SCREEN, 1));
        assertEquals(176, store.getInt("display", "width", -1));
    }

    @Test
    public void styleSwitchesTheGameplayForTheNextStage() {
        Gameplay.advance = false;
        PortSettings s = PortSettings.load(store, 176);
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.STYLE, -1));
        assertEquals("advance", store.getString("gameplay", "mode", null));
        assertTrue(Gameplay.advance);
        s.change(OptionsPage.STYLE, 1);
        assertEquals("classic", store.getString("gameplay", "mode", null));
        assertFalse(Gameplay.advance);
    }

    @Test
    public void ringsAndDrownSwitchAtOnceInTheLaunchersKeys() {
        PortSettings s = PortSettings.load(store, 176);
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.RINGS, 1));
        assertEquals(1, store.getInt("enhance", "ring_scatter", -1));
        assertTrue(GameOptions.ringScatter);
        assertEquals("SCATTER", s.value(OptionsPage.RINGS, true));
        assertEquals(PortSettings.LIVE, s.change(OptionsPage.DROWN, -1));
        assertEquals(1, store.getInt("enhance", "drown_warning", -1));
        assertTrue(GameOptions.drownWarning);
        assertEquals("WARN", s.value(OptionsPage.DROWN, true));
        s.change(OptionsPage.RINGS, -1);
        s.change(OptionsPage.DROWN, 1);
        assertEquals(0, store.getInt("enhance", "ring_scatter", -1));
        assertEquals(0, store.getInt("enhance", "drown_warning", -1));
        assertFalse(GameOptions.ringScatter);
        assertFalse(GameOptions.drownWarning);
    }

    @Test
    public void rowsWithoutAValueChangeNothing() {
        PortSettings s = PortSettings.load(store, 176);
        for (int id : new int[] {OptionsPage.SOUND, OptionsPage.TOUCH, OptionsPage.RESET, OptionsPage.NONE}) {
            assertEquals(PortSettings.NOTHING, s.change(id, 1));
        }
        assertTrue(store.v.isEmpty());
        assertFalse(PortSettings.hasValue(OptionsPage.TOUCH));
        assertFalse(PortSettings.hasValue(OptionsPage.RESET));
        assertTrue(PortSettings.hasValue(OptionsPage.MUSIC));
    }

    @Test
    public void theSwitchIsOffByDefault() {
        // nothing set it in this JVM (the build runs tests without -Dunleashed.ingame)
        assertFalse(InGameSettings.enabled);
        InGameSettings.configure("on");
        assertTrue(InGameSettings.enabled);
        InGameSettings.configure("nonsense");
        assertTrue(InGameSettings.enabled);
        InGameSettings.configure("off");
        assertFalse(InGameSettings.enabled);
    }
}
