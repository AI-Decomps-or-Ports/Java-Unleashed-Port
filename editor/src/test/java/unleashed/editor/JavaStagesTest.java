package unleashed.editor;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.LevelData;

/**
 * The Java port's side: every stage the editor opens, saved unchanged as the player's stage file, is the
 * jar's level (tiles, flips, collision, tasks the same bytes); an edit survives the file; the hidden
 * Advance side shows nothing; the Java checks. Needs the player's jars (skipped without them); writes no files.
 */
public class JavaStagesTest {
    static boolean classic, mobile;

    @BeforeClass
    public static void jars() throws Exception {
        classic = EditorTest.installGameJar();
        String m = System.getProperty("unleashed.mobileJar");
        if (m == null || m.isEmpty()) m = "/home/claude/gamefiles/game_240x320_v125.jar";
        mobile = classic && new File(m).isFile();
        if (mobile) GameData.installAlternatePath(new File(m));
    }

    @Test
    public void advanceSideIsHidden() {
        assertFalse("the Advance side is off unless a developer turns it on", EditorFeatures.ADVANCE);
        for (int l : JavaStages.LEVELS) {
            assertEquals(l, JavaStages.javaLevel(JavaStages.variant(l), JavaStages.buildLevel(l)));
        }
        assertEquals(GameVariant.MOBILE, JavaStages.variant(JavaStages.MAZURI_1));
        assertEquals(8, JavaStages.buildLevel(JavaStages.MAZURI_1));
        assertEquals(2, JavaStages.buildLevel(JavaStages.CHUNNAN_3));
    }

    @Test
    public void unchangedStagesSaveAsTheJarsLevels() throws Exception {
        Assume.assumeTrue("176x220 jar", classic);
        JarStageSource jar = new JarStageSource();
        for (int l : JavaStages.LEVELS) {
            if (!JavaStages.available(l)) continue;
            StageDoc doc = JavaStages.open(l);
            assertEquals(l, JavaStages.levelOf(doc));
            byte[] file = JavaStages.save(doc);
            LevelData back = JavaStages.source().read(file);
            assertEquals(JavaStages.variant(l), back.variant);
            assertEquals(JavaStages.buildLevel(l), back.levelIndex);
            byte[][] got = LevelEntries.of(back), want = jar.entries(l);
            boolean m = JavaStages.isMobile(l);
            int coll = m ? 6 : 7, tasks = m ? 8 : 9;
            for (int e : new int[] {1, 2, 4, 5, coll, tasks}) assertArrayEquals("level " + l + " entry " + e, want[e], got[e]);
            for (int e : new int[] {0, 3}) {
                for (int b = 0; b < 4; b++) assertEquals("level " + l + " header " + e, want[e][b], got[e][b]);
            }
            // the records: the jar's byte for byte (ids and order kept: the level tasks name records by id), plus
            // the port's own level fixes (unleashed.levelfix) appended on the 176x220 levels that have one
            byte[] wr = want[m ? 7 : 8], gr = got[m ? 7 : 8];
            assertTrue("level " + l + " records", gr.length >= wr.length);
            assertArrayEquals("level " + l + " records", wr, java.util.Arrays.copyOf(gr, wr.length));
            if (m || !unleashed.levelfix.LevelPatches.hasFix(String.valueOf(12 + l), 8)) assertEquals("level " + l + " records", wr.length, gr.length);
            // and the stage opens again from the file
            StageDoc again = JavaStages.read(file);
            assertEquals(l, again.javaLevel);
            assertEquals(doc.widthTiles(), again.widthTiles());
            StageDoc.use(GameVariant.CLASSIC);
        }
    }

    @Test
    public void anEditIsInTheFile() throws Exception {
        Assume.assumeTrue("176x220 jar", classic);
        StageDoc doc = JavaStages.open(0);
        Editor ed = new Editor(doc);
        Section s = doc.sections.get(0);
        int tx = 10, ty = 5, before = s.tile(tx, ty);
        ed.brushTile = before == 3 ? 4 : 3;
        assertTrue(ed.paint(tx, ty));
        LevelData d = JavaStages.source().read(JavaStages.save(doc));
        assertEquals(ed.brushTile, d.tile(1, tx, ty));
        // a part added and one removed: the others keep their ids, the new one gets an id above the original's
        DocObject gone = null;
        for (DocObject o : s.objects) if (o.kind == 6) { gone = o; break; }
        ed.delete(gone);
        Palettes.ObjectEntry ring = null;
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.name.equals("RING")) ring = e;
        DocObject added = ed.place(ring, 300, 100);
        assertTrue("a placed part wakes up in the game (activation bit 1, as the originals')", (added.activation & 1) != 0);
        java.util.List<short[]> recs = LevelEntries.javaRecords(JavaStages.level(doc, null).records);
        int maxOriginal = 0;
        for (short[] r : JavaStages.parseRecords(new JarStageSource().entries(0)[8])) maxOriginal = Math.max(maxOriginal, r[1]);
        boolean goneThere = false, addedThere = false;
        for (short[] r : recs) {
            if (r[1] == gone.id && r[0] == 6 && r[2] == gone.x && r[3] == gone.y) goneThere = true;
            if (r[0] == added.kind && r[2] == added.x && r[3] == added.y && r[1] > maxOriginal) addedThere = true;
        }
        assertFalse(goneThere);
        assertTrue(addedThere);
        StageDoc back = JavaStages.read(JavaStages.save(doc));
        assertEquals(ed.brushTile, back.sections.get(0).tile(tx, ty));
    }

    @Test
    public void javaChecks() throws Exception {
        Assume.assumeTrue("176x220 jar", classic);
        StageDoc doc = JavaStages.open(0);
        Validator.Report r = Validator.quick(doc);
        for (Validator.Issue i : r.issues) assertFalse("an unchanged original passes the game's checks: " + i.text, i.error);
        for (Validator.Issue i : r.issues) {
            assertFalse("no Redux / SA2 words on the Java side: " + i.text, i.text.contains("Redux") || i.text.contains("SA2"));
        }
        // more records than the game's table holds
        Editor ed = new Editor(doc);
        Palettes.ObjectEntry ring = null;
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.name.equals("RING")) ring = e;
        Assume.assumeTrue("a RING part", ring != null);
        for (int i = 0; i < Validator.JAVA_RECORDS; i++) ed.place(ring, 64 + (i % 100) * 8, 64 + (i / 100) * 8);
        boolean found = false;
        for (Validator.Issue i : Validator.quick(doc).issues) found |= i.error && i.text.startsWith("In the game:");
        assertTrue("the record table check", found);
    }
}
