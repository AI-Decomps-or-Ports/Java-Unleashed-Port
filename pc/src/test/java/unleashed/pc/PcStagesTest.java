package unleashed.pc;

import static org.junit.Assert.*;

import java.io.File;
import java.nio.file.Files;
import org.junit.After;
import org.junit.Assume;
import org.junit.Test;
import unleashed.hdart.HdArt;
import unleashed.hdart.MobileHud;
import unleashed.launcher.PrefKeys;
import unleashed.port.Extras;
import unleashed.stages125.Stages125;

/**
 * The 240x320 stages on a PC: what the launcher saves (SETTINGS > VERSION and EXTRAS, in the settings
 * files) reaches the game process as the game reads it when it starts (PcGame: HdJar.apply and
 * applyExtras), for every VERSION and HUD, with ALL STAGES on and off. With VERSION: MOBILE and the
 * player's 240x320 jar the stages are offered (Stages125.available); with CLASSIC they aren't, whatever
 * their own switch says. Needs the player's 240x320 jar (game-files/ or -Dunleashed.hdJar); the jar
 * part is skipped without it. The stage selection itself (zones, rows, levels) is the desktop runner's
 * StageSelectTest.
 */
public class PcStagesTest {
    private static File hdJar() {
        String p = System.getProperty("unleashed.hdJar");
        return new File(p != null && !p.isEmpty() ? p : "../game-files/game_240x320_v125.jar");
    }

    @After
    public void reset() {
        HdArt.install(null);
        HdArt.setMobile(false);
        MobileHud.setMobile(false);
        Extras.stages125 = Extras.chunnan3 = Extras.unlockAllStages = Extras.skipNightStages = false;
    }

    /** The launcher's side: its settings files, as SETTINGS > VERSION and EXTRAS write them. */
    private static File launcherSaved(String version, String hud, boolean unlockAll) throws Exception {
        File dir = Files.createTempDirectory("pcstages").toFile();
        PcPrefs launcher = new PcPrefs(dir);
        launcher.putString(PrefKeys.ART, PrefKeys.KEY_ART, version);
        launcher.putString(PrefKeys.ART, PrefKeys.KEY_HUD, hud);
        launcher.putBoolean(PrefKeys.EXTRAS, PrefKeys.STAGES125, true);
        launcher.putBoolean(PrefKeys.EXTRAS, PrefKeys.CHUNNAN3, true);
        launcher.putBoolean(PrefKeys.EXTRAS, PrefKeys.UNLOCK_ALL, unlockAll);
        return dir;
    }

    @Test
    public void theStageSwitchesReachTheGameAsSaved() throws Exception {
        for (boolean unlockAll : new boolean[] {false, true}) {
            // the game process: its own reading of the files
            PcPrefs game = new PcPrefs(launcherSaved(PrefKeys.MOBILE, PrefKeys.MOBILE, unlockAll));
            PcGame.applyExtras(game);
            assertTrue(Extras.stages125);
            assertTrue(Extras.chunnan3);
            assertEquals(unlockAll, Extras.unlockAllStages);
        }
    }

    @Test
    public void mobileOffersBothStagesClassicNone() throws Exception {
        File jar = hdJar();
        Assume.assumeTrue("the 240x320 jar is not available", jar.isFile());
        for (String version : new String[] {PrefKeys.CLASSIC, PrefKeys.MOBILE}) {
            for (String hud : new String[] {PrefKeys.CLASSIC, PrefKeys.MOBILE}) {
                for (boolean unlockAll : new boolean[] {false, true}) {
                    String what = "VERSION " + version + ", HUD " + hud + ", ALL STAGES " + unlockAll;
                    PcPrefs game = new PcPrefs(launcherSaved(version, hud, unlockAll));
                    // as PcGame.run: the jar and the art first, then the switches
                    HdJar.apply(jar, PrefKeys.mobileArt(game, true), PrefKeys.mobileHud(game, true));
                    PcGame.applyExtras(game);
                    boolean mobile = PrefKeys.MOBILE.equals(version);
                    assertEquals(what, mobile, HdArt.active());
                    assertEquals(what, PrefKeys.MOBILE.equals(hud), MobileHud.mobileChosen());
                    assertEquals(what + ": Mazuri", mobile, Stages125.available(Stages125.MAZURI_1));
                    assertEquals(what + ": Chun-Nan act 3", mobile, Stages125.available(Stages125.CHUNNAN_3));
                    assertEquals(what, unlockAll, Extras.unlockAllStages);
                    reset();
                }
            }
        }
    }

    @Test
    public void withoutTheJarNoStageEvenWithMobileSaved() throws Exception {
        File dir = launcherSaved(PrefKeys.MOBILE, PrefKeys.MOBILE, true);
        PcPrefs game = new PcPrefs(dir);
        File none = new File(dir, "no-such.jar");
        HdJar.apply(none, PrefKeys.mobileArt(game, none.isFile()), PrefKeys.mobileHud(game, none.isFile()));
        PcGame.applyExtras(game);
        assertFalse(Stages125.available(Stages125.MAZURI_1));
        assertFalse(Stages125.available(Stages125.CHUNNAN_3));
    }
}
