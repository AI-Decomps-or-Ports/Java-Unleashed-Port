package unleashed.desktop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

/**
 * The stage selection (Continue) as the player sees it, zone by zone, with the 240x320 stages' switches
 * set before the game starts (as the PC and Android game screens set them), for VERSION CLASSIC and
 * MOBILE, each HUD, and ALL STAGES on or a save that reached the final boss (a finished story). With
 * MOBILE: the game's three zones as they are, plus Chun-Nan act 3 as ZONE1's ACT 3 (level 9) and Mazuri
 * as a fourth zone (level 8); with CLASSIC the game's own three zones, every act there. Nothing replaces
 * an original act: every row's name goes with its own level. NIGHT STAGES: SKIP greys the Werehog acts
 * (Chun-Nan and Spagonia act 2) and nothing else. Needs both of the player's jars (game-files/ or
 * -Dunleashed.gameJar / -Dunleashed.hdJar); skipped without them.
 */
public class StageSelectTest {
    private static File jar;
    private static File hdJar;

    @BeforeClass
    public static void setUp() {
        String path = System.getProperty("unleashed.gameJar");
        jar = new File(path != null && !path.isEmpty() ? path : "../game-files/game.jar");
        String hd = System.getProperty("unleashed.hdJar");
        hdJar = new File(hd != null && !hd.isEmpty() ? hd : "../game-files/game_240x320_v125.jar");
    }

    /** Main menu, Continue, then the stage selection printed, and again after each of four RIGHT presses. */
    private static final String TO_STAGE_SELECT = "13 key Down\n14 key q\n18 key Return\n22 key Return\n23.5 stage-select\n"
            + "24 key Right\n25 stage-select\n26 key Right\n27 stage-select\n28 key Right\n29 stage-select\n30 key Right\n31 stage-select\n";

    /** The stage selection lines of a run, by zone (the open zone's number), with {@code extras} set before the start. */
    private static List<String> zones(String version, String hud, String extras, String save) throws Exception {
        File dir = Files.createTempDirectory("stageselect").toFile();
        File s = new File(dir, "script.txt");
        Files.write(s.toPath(), (save + TO_STAGE_SELECT).getBytes(StandardCharsets.UTF_8));
        List<String> cmd = new ArrayList<>(Arrays.asList(
                new File(System.getProperty("java.home"), "bin/java").getPath(),
                "-Djava.awt.headless=true",
                "-Dunleashed.extras=" + extras,
                "-cp", System.getProperty("java.class.path"),
                DesktopMain.class.getName(),
                "--jar", jar.getPath(),
                "--hd-jar", hdJar.getPath(), "--art", version, "--hud", hud,
                "--gameplay", "classic",
                "--fixed-clock",
                "--script", s.getPath(),
                "--out", new File(dir, "shots").getPath(),
                "--storage", new File(dir, "rms").getPath(),
                "--end", "32"));
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(new File(dir, "log.txt")).start();
        if (!p.waitFor(5, TimeUnit.MINUTES)) {
            p.destroyForcibly();
            fail("the runner did not finish in 5 minutes");
        }
        String log = new String(Files.readAllBytes(new File(dir, "log.txt").toPath()), StandardCharsets.UTF_8);
        assertEquals(log, 0, p.exitValue());
        assertFalse(log, log.contains("Exception"));
        List<String> lines = new ArrayList<>();
        for (String line : log.split("\n")) {
            if (line.startsWith("stage-select: ")) lines.add(line.substring("stage-select: ".length()).trim());
        }
        assertEquals(log, 5, lines.size());
        return lines;
    }

    private static final String Z1 = "name CHUN-NAN rows ACT 1=0,ACT 2=1", Z2 = "name APOTOS rows ACT 1=2,ACT 2=3,VS BOSS=4",
            Z3 = "name SPAGONIA rows ACT 1=5,ACT 2=6,VS BOSS=7";

    private static void check(String version, String hud, String extras, String save, boolean skipNight, int firstZone) throws Exception {
        String what = "VERSION " + version + ", HUD " + hud + ", extras " + extras + (save.isEmpty() ? "" : ", " + save.trim());
        boolean mobile = version.equals("mobile");
        String n = mobile ? "zones 4 " : "zones 3 ";
        String[] want = mobile
                ? new String[] {Z1 + ",ACT 3=9", Z2, Z3, "name MAZURI rows ACT 1=8"}
                : new String[] {Z1, Z2, Z3};
        if (skipNight) {
            want[0] = want[0].replace("ACT 2=1", "ACT 2=1(grey)");
            want[2] = want[2].replace("ACT 2=6", "ACT 2=6(grey)");
        }
        List<String> got = zones(version, hud, extras, save);
        for (int i = 0; i < got.size(); i++) {
            int zone = (firstZone + i) % want.length;
            assertEquals(what + ", zone " + (zone + 1), n + "open " + zone + " " + want[zone], got.get(i));
        }
    }

    @Test
    public void mobileHasTheExtraStagesInTheirOwnSlotsClassicTheGamesOwn() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        for (String version : new String[] {"classic", "mobile"}) {
            for (String hud : new String[] {"classic", "mobile"}) {
                // ALL STAGES: Continue opens on the first stage's zone
                check(version, hud, "stages125,chunnan3,unlockAll", "", false, 0);
                // a save that reached the final boss (ALL STAGES off): Continue opens on its zone
                check(version, hud, "stages125,chunnan3", "1 progress 7\n", false, 2);
            }
        }
    }

    @Test
    public void bothAndSkipNightGreyOnlyTheWerehogActs() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        // the PC player's set-up: MOBILE, both stages, ALL STAGES and NIGHT STAGES: SKIP, a finished story
        check("mobile", "mobile", "stages125,chunnan3,unlockAll,skipNight", "1 progress 7\n", true, 2);
        check("classic", "classic", "stages125,chunnan3,unlockAll,skipNight", "1 progress 7\n", true, 2);
    }

    @Test
    public void theStagesOffLeaveTheGamesThreeZonesWithMobile() throws Exception {
        Assume.assumeTrue("game jars not available", jar.isFile() && hdJar.isFile());
        List<String> got = zones("mobile", "mobile", "unlockAll", "");
        assertEquals("zones 3 open 0 " + Z1, got.get(0));
        assertEquals("zones 3 open 2 " + Z3, got.get(2));
    }
}
