package unleashed.editor;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import org.junit.Assume;
import org.junit.Test;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.LevelData;
import unleashed.stages.pack.StageCodec;
import unleashed.stages.pack.StageOverride;

/**
 * JarStageSource on the player's jars (-Dunleashed.gameJar, -Dunleashed.mobileJar; each level is
 * skipped without its jar): every port level 0-9 loaded, saved as a stage file and read back gives
 * the jar's own entries, byte for byte, and the game's hook takes the file. Nothing is kept.
 */
public class JarStageSourceTest {
    static File jar(String property, String fallback) {
        String p = System.getProperty(property);
        return new File(p != null && !p.isEmpty() ? p : fallback);
    }

    static JarStageSource source() throws IOException {
        File classic = jar("unleashed.gameJar", "../game-files/game.jar");
        File mobile = jar("unleashed.mobileJar", "../game-files/game_240x320_v125.jar");
        return new JarStageSource(classic.isFile() ? classic : null, mobile.isFile() ? mobile : null);
    }

    static boolean have(int level) {
        String prop = JavaStages.isMobile(level) ? "unleashed.mobileJar" : "unleashed.gameJar";
        String fallback = JavaStages.isMobile(level) ? "../game-files/game_240x320_v125.jar" : "../game-files/game.jar";
        return jar(prop, fallback).isFile();
    }

    @Test
    public void everyPortLevelComesBackByteForByte() throws IOException {
        JarStageSource src = source();
        int done = 0;
        try {
            for (int level = 0; level < 10; level++) {
                if (!have(level)) {
                    continue;
                }
                byte[][] jarEntries = src.entries(level);
                LevelData d = src.load(level);
                assertEquals(JavaStages.variant(level), d.variant);
                assertEquals(JavaStages.buildLevel(level), d.levelIndex);
                assertEquals(level < 8 ? 16 : 20, d.tile);
                // the editor's own entry writer gives the jar's entries for an unchanged level
                byte[][] e = LevelEntries.of(d);
                assertEquals(jarEntries.length, e.length);
                for (int i = 0; i < e.length; i++) {
                    assertArrayEquals("level " + level + " entry " + i, jarEntries[i], e[i]);
                }
                byte[] file = src.save(d);
                LevelData back = src.read(file);
                assertEquals(d.variant, back.variant);
                assertEquals(d.levelIndex, back.levelIndex);
                byte[][] e2 = LevelEntries.of(back);
                for (int i = 0; i < e.length; i++) {
                    assertArrayEquals("level " + level + " entry " + i + " after save / read", jarEntries[i], e2[i]);
                }
                assertArrayEquals("save is stable", file, src.save(back));
                StageCodec.StageFile f = StageCodec.parseStageFile(file);
                assertEquals(level, f.level);
                // the game's hook takes it for its level (and only there)
                StageOverride.set(level, file);
                assertTrue(StageOverride.active(level));
                try {
                    StageOverride.set(level == 0 ? 2 : 0, file);
                    fail("level " + level + "'s file taken for another level");
                } catch (IOException expected) {
                }
                StageOverride.clear();
                done++;
            }
        } finally {
            StageOverride.clear();
        }
        Assume.assumeTrue("no jar available", done > 0);
    }

    @Test
    public void anEditIsKeptAndTheNameToo() throws IOException {
        Assume.assumeTrue("176x220 jar not available", have(0));
        JarStageSource src = source();
        LevelData d = src.load(0);
        short[] first = d.records.get(0);
        first[2] += 32;
        d.name = "Chun-Nan Remix";
        LevelData back = src.read(src.save(d));
        assertEquals(first[2], back.records.get(0)[2]);
        assertEquals("Chun-Nan Remix", back.name);
        assertEquals(GameVariant.CLASSIC, back.variant);
    }

    @Test
    public void notAStageFileIsRefused() throws IOException {
        JarStageSource src = new JarStageSource((File) null, null);
        try {
            src.read(new byte[] {1, 2, 3});
            fail();
        } catch (IOException expected) {
        }
        try {
            src.load(0);
            fail("no jar");
        } catch (IOException expected) {
        }
    }
}
