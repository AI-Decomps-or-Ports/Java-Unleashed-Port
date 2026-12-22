package unleashed.pc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import org.junit.Test;
import unleashed.launcher.PrefKeys;
import unleashed.menus.OptionsPage;
import unleashed.menus.PortSettings;
import unleashed.port.InGameSettings;

/** SETTINGS IN GAME: the game's pages and the launcher read and write the same settings. */
public class InGameSettingsSharedTest {
    @Test
    public void theGameUsesTheLaunchersFilesKeysAndDefaults() {
        assertEquals(PrefKeys.ENHANCE, InGameSettings.FILE_ENHANCE);
        assertEquals(PrefKeys.SETTINGS_IN_GAME, InGameSettings.KEY_ENABLED);
        assertEquals(PrefKeys.EXTRAS, InGameSettings.FILE_EXTRAS);
        assertEquals(PrefKeys.MUSIC_VOLUME, InGameSettings.KEY_MUSIC_VOLUME);
        assertEquals(PrefKeys.SFX_VOLUME, InGameSettings.KEY_SFX_VOLUME);
        assertEquals(PrefKeys.DEFAULT_MUSIC_VOLUME, InGameSettings.DEFAULT_MUSIC_VOLUME);
        assertEquals(PrefKeys.DEFAULT_SFX_VOLUME, InGameSettings.DEFAULT_SFX_VOLUME);
        assertEquals(PrefKeys.ART, InGameSettings.FILE_ART);
        assertEquals(PrefKeys.KEY_ART, InGameSettings.KEY_ART);
        assertEquals(PrefKeys.KEY_HUD, InGameSettings.KEY_HUD);
        assertEquals(PrefKeys.CLASSIC, InGameSettings.CLASSIC);
        assertEquals(PrefKeys.MOBILE, InGameSettings.MOBILE);
        assertEquals(PrefKeys.DISPLAY, InGameSettings.FILE_DISPLAY);
        assertEquals(PrefKeys.WIDTH, InGameSettings.KEY_WIDTH);
        assertEquals(PrefKeys.INTEGER_SCALE, InGameSettings.KEY_INTEGER_SCALE);
        assertEquals(PrefKeys.SCALING, InGameSettings.KEY_SCALING);
        assertEquals(PrefKeys.SCALING_UPSCALE, InGameSettings.SCALING_UPSCALE);
        assertEquals(PrefKeys.SCALING_SOFT, InGameSettings.SCALING_SOFT);
        assertEquals(PrefKeys.DEFAULT_WIDTH, InGameSettings.ORIGINAL_WIDTH);
        assertEquals(PrefKeys.GAMEPLAY, InGameSettings.FILE_GAMEPLAY);
        assertEquals(PrefKeys.MODE, InGameSettings.KEY_MODE);
        assertEquals(PrefKeys.ADVANCE, InGameSettings.ADVANCE);
        assertEquals(PrefKeys.RING_SCATTER, InGameSettings.KEY_RING_SCATTER);
        assertEquals(PrefKeys.DROWN_WARNING, InGameSettings.KEY_DROWN_WARNING);
    }

    @Test
    public void theMenusLookUsesTheLaunchersKeysAndNames() {
        assertEquals(PrefKeys.DISPLAY, unleashed.port.MenuLook.FILE);
        assertEquals(PrefKeys.MENU_BACKGROUND, unleashed.port.MenuLook.KEY_BACKGROUND);
        assertEquals(PrefKeys.MENU_STAGE, unleashed.port.MenuLook.KEY_STAGE);
        assertEquals(PrefKeys.MENU_STAGE_STYLE, unleashed.port.MenuLook.KEY_STAGE_STYLE);
        assertEquals(PrefKeys.MENU_SPLIT_LINE, unleashed.port.MenuLook.KEY_SPLIT_LINE);
        assertEquals(PrefKeys.MENU_EFFECTS, unleashed.port.MenuLook.KEY_EFFECTS);
        org.junit.Assert.assertArrayEquals(PrefKeys.MENU_BACKGROUND_NAMES, unleashed.port.MenuLook.BACKGROUND_NAMES);
        org.junit.Assert.assertArrayEquals(PrefKeys.MENU_BACKGROUND_LABELS, unleashed.port.MenuLook.BACKGROUND_LABELS);
        org.junit.Assert.assertArrayEquals(PrefKeys.MENU_STAGE_NAMES, unleashed.port.MenuLook.STAGE_NAMES);
        org.junit.Assert.assertArrayEquals(PrefKeys.MENU_STYLE_NAMES, unleashed.port.MenuLook.STYLE_NAMES);
        org.junit.Assert.assertArrayEquals(PrefKeys.MENU_SPLIT_LINE_NAMES, unleashed.port.MenuLook.SPLIT_LINE_NAMES);
        org.junit.Assert.assertArrayEquals(PrefKeys.MENU_EFFECT_NAMES, unleashed.port.MenuLook.EFFECT_NAMES);
        org.junit.Assert.assertArrayEquals(PrefKeys.MENU_EFFECT_LABELS, unleashed.port.MenuLook.EFFECT_LABELS);
        assertEquals(PrefKeys.MS_SPLIT, unleashed.port.MenuLook.SPLIT);
        assertEquals(PrefKeys.MB_STAGE, unleashed.port.MenuLook.STAGE);
        assertEquals(PrefKeys.DEFAULT_SPLIT_LINE, unleashed.port.MenuLook.DIAGONAL);
    }

    @Test
    public void aChangeInTheGameShowsInTheLauncherAndTheOtherWayRound() throws Exception {
        File dir = Files.createTempDirectory("ingame").toFile();
        PcPrefs launcher = new PcPrefs(dir);
        assertFalse("off by default", PrefKeys.settingsInGame(launcher));
        launcher.putBoolean(PrefKeys.ENHANCE, PrefKeys.SETTINGS_IN_GAME, true);
        launcher.putInt(PrefKeys.EXTRAS, PrefKeys.MUSIC_VOLUME, 50);
        launcher.putString(PrefKeys.GAMEPLAY, PrefKeys.MODE, PrefKeys.ADVANCE);

        // the game process: its own PcPrefs over the same folder (PcGame)
        PcPrefs game = new PcPrefs(dir);
        PcInGameSettings.apply(game, false, null);
        try {
            assertTrue(InGameSettings.enabled);
            PortSettings s = PortSettings.load(InGameSettings.platform, 176);
            assertEquals("5", s.value(OptionsPage.MUSIC, true));
            assertEquals("ADVANCE", s.value(OptionsPage.STYLE, true));
            assertEquals("FILL by default", "FILL", s.value(OptionsPage.PIXELS, true));
            assertTrue("the PC's picture is always sharp", s.available(OptionsPage.PIXELS));
            s.change(OptionsPage.MUSIC, 1);
            s.change(OptionsPage.STYLE, 1);
            s.change(OptionsPage.SCREEN, 1);
            s.change(OptionsPage.RINGS, 1);
            s.change(OptionsPage.DROWN, 1);
            assertEquals("no game window here: the next start", PortSettings.NEXT_START, s.change(OptionsPage.PIXELS, 1));

            launcher.reload(); // what the launcher does when the game ends
            assertEquals(60, launcher.getInt(PrefKeys.EXTRAS, PrefKeys.MUSIC_VOLUME, -1));
            assertFalse(PrefKeys.advance(launcher));
            assertTrue(launcher.getInt(PrefKeys.DISPLAY, PrefKeys.WIDTH, 0) > PrefKeys.DEFAULT_WIDTH);
            assertTrue(PrefKeys.ringScatter(launcher));
            assertTrue(PrefKeys.drownWarning(launcher));
            assertTrue("PIXELS: WHOLE, as SETTINGS > DISPLAY shows it", GameWindow.wholePixels(launcher));
        } finally {
            InGameSettings.enabled = false;
            InGameSettings.platform = null;
            unleashed.port.Extras.musicVolume = 100;
            unleashed.port.Gameplay.advance = true;
            unleashed.port.GameOptions.ringScatter = false;
            unleashed.port.GameOptions.drownWarning = false;
        }
    }
}
