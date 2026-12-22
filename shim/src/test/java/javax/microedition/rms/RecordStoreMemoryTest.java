package javax.microedition.rms;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The stage editor's test-play: after keepChangesInMemory no store file is written or deleted. */
public class RecordStoreMemoryTest {
    private File dir;

    @Before
    public void setUp() throws Exception {
        dir = Files.createTempDirectory("rms-memory-test").toFile();
        RecordStore.setDirectory(dir);
    }

    @After
    public void tearDown() {
        RecordStore.writeFilesAgainForTests();
        RecordStore.setDirectory(null);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                f.delete();
            }
        }
        dir.delete();
    }

    private byte[] fileBytes(String store) throws Exception {
        for (File f : dir.listFiles()) {
            if (f.getName().startsWith("rms-") && f.getName().contains(store)) {
                return Files.readAllBytes(f.toPath());
            }
        }
        return null;
    }

    @Test
    public void thePlayersSaveIsReadButNeverWritten() throws Exception {
        RecordStore rs = RecordStore.openRecordStore("sn", true);
        rs.addRecord(new byte[] {1, 2, 3}, 0, 3);
        rs.closeRecordStore();
        byte[] before = fileBytes("sn");
        String[] filesBefore = dir.list();
        Arrays.sort(filesBefore);

        RecordStore.keepChangesInMemory();
        assertTrue(RecordStore.changesKeptInMemory());
        rs = RecordStore.openRecordStore("sn", true);
        assertArrayEquals(new byte[] {1, 2, 3}, rs.getRecord(1)); // the save is read
        rs.setRecord(1, new byte[] {9}, 0, 1);
        rs.addRecord(new byte[] {4}, 0, 1);
        rs.closeRecordStore();
        RecordStore other = RecordStore.openRecordStore("x125", true);
        other.addRecord(new byte[] {5}, 0, 1);
        other.closeRecordStore();

        // the game sees its own changes, also after closing and opening again
        rs = RecordStore.openRecordStore("sn", true);
        assertArrayEquals(new byte[] {9}, rs.getRecord(1));
        assertEquals(2, rs.getNumRecords());
        rs.closeRecordStore();
        assertTrue(Arrays.asList(RecordStore.listRecordStores()).contains("x125"));

        // deleting is only in memory too
        RecordStore.deleteRecordStore("sn");
        try {
            RecordStore.openRecordStore("sn", false);
            fail("deleted");
        } catch (RecordStoreNotFoundException expected) {
        }
        assertFalse(Arrays.asList(RecordStore.listRecordStores()).contains("sn"));

        // nothing on disk changed
        assertArrayEquals(before, fileBytes("sn"));
        String[] filesAfter = dir.list();
        Arrays.sort(filesAfter);
        assertEquals(Arrays.asList(filesBefore), Arrays.asList(filesAfter));
    }
}
