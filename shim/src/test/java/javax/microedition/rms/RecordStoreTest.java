package javax.microedition.rms;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.nio.file.Files;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class RecordStoreTest {
    private File dir;

    @Before
    public void setUp() throws Exception {
        dir = Files.createTempDirectory("rms-test").toFile();
        RecordStore.setDirectory(dir);
    }

    @After
    public void tearDown() {
        RecordStore.setDirectory(null);
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                f.delete();
            }
        }
        dir.delete();
    }

    @Test
    public void recordIdsStartAtOneAndAreNotReused() throws Exception {
        RecordStore rs = RecordStore.openRecordStore("sn", true);
        assertEquals(0, rs.getNumRecords());
        assertEquals(1, rs.getNextRecordID());
        assertEquals(1, rs.addRecord(new byte[] {1, 2, 3}, 0, 3));
        assertEquals(2, rs.addRecord(new byte[] {4}, 0, 1));
        rs.deleteRecord(2);
        assertEquals(3, rs.addRecord(null, 0, 0));
        assertEquals(2, rs.getNumRecords());
        assertNull("empty record", rs.getRecord(3));
        try {
            rs.getRecord(2);
            fail();
        } catch (InvalidRecordIDException expected) {
        }
        rs.closeRecordStore();
    }

    @Test
    public void recordsSurviveClosingAndReopening() throws Exception {
        RecordStore rs = RecordStore.openRecordStore("sn", true);
        byte[] data = new byte[203];
        data[0] = 7;
        data[202] = 9;
        rs.addRecord(data, 0, data.length);
        data[1] = 5;
        rs.setRecord(1, data, 0, data.length); // the game never closes after setRecord
        RecordStore.setDirectory(dir); // forget open stores, as a new process would
        RecordStore again = RecordStore.openRecordStore("sn", false);
        byte[] buf = new byte[203];
        assertEquals(203, again.getRecord(1, buf, 0));
        assertArrayEquals(data, buf);
        assertEquals(2, again.getNextRecordID());
        again.closeRecordStore();
    }

    @Test
    public void openTwiceSharesTheStoreUntilClosedTwice() throws Exception {
        RecordStore a = RecordStore.openRecordStore("x", true);
        RecordStore b = RecordStore.openRecordStore("x", false);
        assertSame(a, b);
        a.closeRecordStore();
        assertEquals(0, b.getNumRecords());
        b.closeRecordStore();
        try {
            a.getNumRecords();
            fail();
        } catch (RecordStoreNotOpenException expected) {
        }
    }

    @Test
    public void missingStoreAndDelete() throws Exception {
        try {
            RecordStore.openRecordStore("none", false);
            fail();
        } catch (RecordStoreNotFoundException expected) {
        }
        assertNull(RecordStore.listRecordStores());
        RecordStore rs = RecordStore.openRecordStore("a b/c", true);
        assertArrayEquals(new String[] {"a b/c"}, RecordStore.listRecordStores());
        try {
            RecordStore.deleteRecordStore("a b/c");
            fail("open stores can't be deleted");
        } catch (RecordStoreException expected) {
        }
        rs.closeRecordStore();
        RecordStore.deleteRecordStore("a b/c");
        assertNull(RecordStore.listRecordStores());
    }

    @Test
    public void getRecordIntoABufferChecksTheSize() throws Exception {
        RecordStore rs = RecordStore.openRecordStore("sn", true);
        rs.addRecord(new byte[] {1, 2, 3}, 0, 3);
        byte[] buf = new byte[4];
        assertEquals(3, rs.getRecord(1, buf, 1));
        assertArrayEquals(new byte[] {0, 1, 2, 3}, buf);
        try {
            rs.getRecord(1, new byte[2], 0);
            fail();
        } catch (ArrayIndexOutOfBoundsException expected) {
        }
        rs.closeRecordStore();
    }

    @Test
    public void enumerationWithFilterAndComparator() throws Exception {
        RecordStore rs = RecordStore.openRecordStore("e", true);
        rs.addRecord(new byte[] {3}, 0, 1);
        rs.addRecord(new byte[] {1}, 0, 1);
        rs.addRecord(new byte[] {2}, 0, 1);
        rs.addRecord(new byte[] {9}, 0, 1);
        RecordEnumeration e = rs.enumerateRecords(new RecordFilter() {
            public boolean matches(byte[] c) {
                return c[0] < 9;
            }
        }, new RecordComparator() {
            public int compare(byte[] a, byte[] b) {
                return a[0] < b[0] ? PRECEDES : a[0] > b[0] ? FOLLOWS : EQUIVALENT;
            }
        }, false);
        assertEquals(3, e.numRecords());
        assertEquals(2, e.nextRecordId());
        assertEquals(3, e.nextRecordId());
        assertEquals(1, e.nextRecordId());
        assertTrue(!e.hasNextElement());
        e.destroy();
        rs.closeRecordStore();
    }

    @Test
    public void namesMustBeOneTo32Characters() throws Exception {
        try {
            RecordStore.openRecordStore("", true);
            fail();
        } catch (IllegalArgumentException expected) {
        }
        try {
            RecordStore.openRecordStore("123456789012345678901234567890123", true);
            fail();
        } catch (IllegalArgumentException expected) {
        }
    }
}
