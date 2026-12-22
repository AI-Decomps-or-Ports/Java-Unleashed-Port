package unleashed.android;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.SharedPreferences;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import unleashed.port.Extras;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ExtrasSettingsTest {
    private SharedPreferences prefs() {
        return RuntimeEnvironment.getApplication().getSharedPreferences(ExtrasSettings.FILE, Context.MODE_PRIVATE);
    }

    @After
    public void reset() {
        new ExtrasSettings(prefs().edit().clear().commit() ? prefs() : prefs()).apply();
        Extras.sounds = null;
    }

    @Test
    public void everythingIsOffByDefault() {
        ExtrasSettings s = ExtrasSettings.load(RuntimeEnvironment.getApplication());
        assertFalse(s.skipNight || s.unlockAll || s.sfx || s.aura || s.quickRestart || s.bestTime || s.ghost || s.stages125);
        assertEquals(70, s.sfxVolume);
        assertEquals(100, s.musicVolume);
        assertEquals(0, s.launcherTrack);
        s.apply();
        assertFalse(Extras.skipNightStages || Extras.unlockAllStages || Extras.soundEffects || Extras.boostAura
                || Extras.quickRestart || Extras.bestTimeBanner || Extras.ghostRun || Extras.stages125);
        assertEquals(100, Extras.musicVolume);
    }

    @Test
    public void applyHandsEverySwitchToTheGame() {
        prefs().edit().putBoolean("skip_night", true).putBoolean("unlock_all", true).putBoolean("sfx", true)
                .putBoolean("aura", true).putBoolean("quick_restart", true).putBoolean("best_time", true)
                .putBoolean("ghost", true).putBoolean("stages125", true).putInt("music_volume", 40).commit();
        ExtrasSettings.load(RuntimeEnvironment.getApplication()).apply();
        assertTrue(Extras.skipNightStages && Extras.unlockAllStages && Extras.soundEffects && Extras.boostAura
                && Extras.quickRestart && Extras.bestTimeBanner && Extras.ghostRun && Extras.stages125);
        assertEquals(40, Extras.musicVolume);
    }

    @Test
    public void chunNanActThreeIsItsOwnSwitchAndOffByDefault() {
        ExtrasSettings s = ExtrasSettings.load(RuntimeEnvironment.getApplication());
        assertFalse(s.chunnan3);
        s.apply();
        assertFalse(Extras.chunnan3);
        prefs().edit().putBoolean("chunnan3", true).commit();
        ExtrasSettings on = ExtrasSettings.load(RuntimeEnvironment.getApplication());
        assertTrue(on.chunnan3);
        assertFalse(on.stages125);
        on.apply();
        assertTrue(Extras.chunnan3);
        assertFalse(Extras.stages125);
    }

    @Test
    public void badValuesAreKeptInRange() {
        prefs().edit().putInt("sfx_volume", 250).putInt("music_volume", -5).putInt("launcher_track", 2).commit();
        ExtrasSettings s = ExtrasSettings.load(RuntimeEnvironment.getApplication());
        assertEquals(100, s.sfxVolume);
        assertEquals(0, s.musicVolume);
        assertEquals("a jingle is no launcher track", 0, s.launcherTrack);
    }

    @Test
    public void stepsAndCycles() {
        assertEquals(10, ExtrasSettings.nextVolume(0));
        assertEquals(80, ExtrasSettings.nextVolume(70));
        assertEquals(80, ExtrasSettings.nextVolume(75));
        assertEquals(0, ExtrasSettings.nextVolume(100));
        int t = 0;
        for (int i = 0; i < ExtrasSettings.LAUNCHER_TRACKS.length; i++) {
            assertTrue(ExtrasSettings.isMusic(t));
            t = ExtrasSettings.nextLauncherTrack(t);
        }
        assertEquals(0, t);
        assertEquals(10, ExtrasSettings.TRACKS.length);
        assertEquals(10, ExtrasSettings.TRACK_INFO.length);
        assertFalse(ExtrasSettings.isMusic(1) || ExtrasSettings.isMusic(2) || ExtrasSettings.isMusic(3));
    }
}
