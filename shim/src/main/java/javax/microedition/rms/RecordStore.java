package javax.microedition.rms;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Vector;

/**
 * MIDP 2.0 RecordStore, kept as one file per store in the platform's storage folder
 * ({@code Host.storageDir()}). Record ids start at 1 and are never reused. Every change is
 * written to the file at once (to a temporary file, then renamed over the old one), so nothing
 * is lost if the application is killed without closing the store.
 *
 * <p>Opening a store that is already open returns the same object; it closes when it has been
 * closed as many times as it was opened.
 */
public class RecordStore {
    public static final int AUTHMODE_PRIVATE = 0;
    public static final int AUTHMODE_ANY = 1;

    private static final int FILE_MAGIC = 0x4A524D53; // "JRMS"
    private static final int FILE_FORMAT = 1;
    private static final String PREFIX = "rms-";
    private static final String SUFFIX = ".rs";

    private static final Map<String, RecordStore> open = new HashMap<String, RecordStore>();
    private static File directoryOverride;
    /**
     * Not MIDP (PORT, stage editor test-play, docs/STAGE-FORMAT.md): once set, no store file is written
     * or deleted again in this process; stores keep their changes in memory ({@link #memory}).
     */
    private static volatile boolean memoryOnly;
    /** Every store opened since {@link #keepChangesInMemory} (kept after it is closed). */
    private static final Map<String, RecordStore> memory = new HashMap<String, RecordStore>();
    /** Stores deleted since {@link #keepChangesInMemory} (their files are still there). */
    private static final java.util.Set<String> deletedInMemory = new java.util.HashSet<String>();

    private final String name;
    private final File file;
    private final TreeMap<Integer, byte[]> records = new TreeMap<Integer, byte[]>();
    private int nextId = 1;
    private int version;
    private long lastModified;
    private int authMode = AUTHMODE_PRIVATE;
    private boolean writable;
    private int openCount;
    private final Vector<RecordListener> listeners = new Vector<RecordListener>();

    private RecordStore(String name, File file) {
        this.name = name;
        this.file = file;
    }

    // ---------------------------------------------------------------- opening and closing

    public static RecordStore openRecordStore(String recordStoreName, boolean createIfNecessary)
            throws RecordStoreException, RecordStoreFullException, RecordStoreNotFoundException {
        return open(recordStoreName, createIfNecessary, AUTHMODE_PRIVATE, true);
    }

    public static RecordStore openRecordStore(String recordStoreName, boolean createIfNecessary,
            int authmode, boolean writable)
            throws RecordStoreException, RecordStoreFullException, RecordStoreNotFoundException {
        if (authmode != AUTHMODE_PRIVATE && authmode != AUTHMODE_ANY) {
            throw new IllegalArgumentException("authmode");
        }
        return open(recordStoreName, createIfNecessary, authmode, writable);
    }

    /** Stores of other MIDlet suites: there are none here, so the store must be our own. */
    public static RecordStore openRecordStore(String recordStoreName, String vendorName, String suiteName)
            throws RecordStoreException, RecordStoreNotFoundException {
        if (vendorName == null || suiteName == null) {
            throw new IllegalArgumentException("vendor or suite");
        }
        return open(recordStoreName, false, AUTHMODE_PRIVATE, true);
    }

    private static RecordStore open(String name, boolean create, int authmode, boolean writable)
            throws RecordStoreException {
        checkName(name);
        synchronized (open) {
            RecordStore rs = open.get(name);
            if (rs == null && memoryOnly) {
                rs = memory.get(name);
            }
            if (rs == null) {
                File f = fileFor(name);
                rs = new RecordStore(name, f);
                if (f.exists() && !(memoryOnly && deletedInMemory.contains(name))) {
                    rs.load();
                } else if (create) {
                    rs.authMode = authmode;
                    rs.writable = writable;
                    rs.lastModified = unleashed.port.Clock.millis();
                    rs.save();
                } else {
                    throw new RecordStoreNotFoundException(name);
                }
                open.put(name, rs);
                if (memoryOnly) {
                    memory.put(name, rs);
                    deletedInMemory.remove(name);
                }
            } else if (!open.containsKey(name)) {
                open.put(name, rs); // memoryOnly: a store closed earlier, with its changes
            }
            rs.openCount++;
            return rs;
        }
    }

    public void closeRecordStore() throws RecordStoreNotOpenException, RecordStoreException {
        synchronized (open) {
            checkOpen();
            if (--openCount == 0) {
                open.remove(name);
                listeners.removeAllElements();
            }
        }
    }

    public static void deleteRecordStore(String recordStoreName)
            throws RecordStoreException, RecordStoreNotFoundException {
        checkName(recordStoreName);
        synchronized (open) {
            if (open.containsKey(recordStoreName)) {
                throw new RecordStoreException("record store is open: " + recordStoreName);
            }
            if (memoryOnly) {
                boolean exists = memory.remove(recordStoreName) != null
                        || (fileFor(recordStoreName).exists() && !deletedInMemory.contains(recordStoreName));
                if (!exists) {
                    throw new RecordStoreNotFoundException(recordStoreName);
                }
                deletedInMemory.add(recordStoreName);
                return;
            }
            File f = fileFor(recordStoreName);
            if (!f.exists()) {
                throw new RecordStoreNotFoundException(recordStoreName);
            }
            if (!f.delete()) {
                throw new RecordStoreException("cannot delete " + recordStoreName);
            }
        }
    }

    /** The names of this application's record stores, or null if it has none. */
    public static String[] listRecordStores() {
        File dir = directory();
        String[] files = dir.list();
        List<String> names = new ArrayList<String>();
        for (int i = 0; files != null && i < files.length; i++) {
            String f = files[i];
            if (f.startsWith(PREFIX) && f.endsWith(SUFFIX)) {
                String decoded = decodeName(f.substring(PREFIX.length(), f.length() - SUFFIX.length()));
                if (decoded != null) {
                    names.add(decoded);
                }
            }
        }
        if (memoryOnly) {
            synchronized (open) {
                names.removeAll(deletedInMemory);
                for (String n : memory.keySet()) {
                    if (!names.contains(n)) {
                        names.add(n);
                    }
                }
            }
        }
        if (names.isEmpty()) {
            return null;
        }
        Collections.sort(names);
        return names.toArray(new String[names.size()]);
    }

    public void setMode(int authmode, boolean writable) throws RecordStoreException {
        synchronized (open) {
            checkOpen();
            if (authmode != AUTHMODE_PRIVATE && authmode != AUTHMODE_ANY) {
                throw new IllegalArgumentException("authmode");
            }
            this.authMode = authmode;
            this.writable = writable;
            save();
        }
    }

    // ---------------------------------------------------------------- information

    public String getName() throws RecordStoreNotOpenException {
        synchronized (open) {
            checkOpen();
            return name;
        }
    }

    public int getVersion() throws RecordStoreNotOpenException {
        synchronized (open) {
            checkOpen();
            return version;
        }
    }

    public int getNumRecords() throws RecordStoreNotOpenException {
        synchronized (open) {
            checkOpen();
            return records.size();
        }
    }

    /** Bytes the store takes (its file's size). */
    public int getSize() throws RecordStoreNotOpenException {
        synchronized (open) {
            checkOpen();
            return encode().length;
        }
    }

    public int getSizeAvailable() throws RecordStoreNotOpenException {
        synchronized (open) {
            checkOpen();
            long free = directory().getUsableSpace();
            return (int) Math.min(Integer.MAX_VALUE, Math.max(0, free));
        }
    }

    public long getLastModified() throws RecordStoreNotOpenException {
        synchronized (open) {
            checkOpen();
            return lastModified;
        }
    }

    public int getNextRecordID() throws RecordStoreNotOpenException, RecordStoreException {
        synchronized (open) {
            checkOpen();
            return nextId;
        }
    }

    public void addRecordListener(RecordListener listener) {
        synchronized (open) {
            if (openCount > 0 && listener != null && !listeners.contains(listener)) {
                listeners.addElement(listener);
            }
        }
    }

    public void removeRecordListener(RecordListener listener) {
        listeners.removeElement(listener);
    }

    // ---------------------------------------------------------------- records

    public int addRecord(byte[] data, int offset, int numBytes)
            throws RecordStoreNotOpenException, RecordStoreException, RecordStoreFullException {
        int id;
        synchronized (open) {
            checkOpen();
            byte[] copy = copyIn(data, offset, numBytes);
            id = nextId++;
            records.put(Integer.valueOf(id), copy);
            changed();
        }
        for (RecordListener l : snapshotListeners()) {
            l.recordAdded(this, id);
        }
        return id;
    }

    public void deleteRecord(int recordId)
            throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        synchronized (open) {
            checkOpen();
            if (records.remove(Integer.valueOf(recordId)) == null) {
                throw new InvalidRecordIDException("record " + recordId);
            }
            changed();
        }
        for (RecordListener l : snapshotListeners()) {
            l.recordDeleted(this, recordId);
        }
    }

    public int getRecordSize(int recordId)
            throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        synchronized (open) {
            return record(recordId).length;
        }
    }

    public int getRecord(int recordId, byte[] buffer, int offset)
            throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        synchronized (open) {
            byte[] r = record(recordId);
            if (buffer == null) {
                throw new NullPointerException();
            }
            if (offset < 0 || offset + r.length > buffer.length) {
                throw new ArrayIndexOutOfBoundsException("record does not fit");
            }
            System.arraycopy(r, 0, buffer, offset, r.length);
            return r.length;
        }
    }

    /** A copy of the record's data, or null if the record is empty. */
    public byte[] getRecord(int recordId)
            throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException {
        synchronized (open) {
            byte[] r = record(recordId);
            return r.length == 0 ? null : (byte[]) r.clone();
        }
    }

    public void setRecord(int recordId, byte[] newData, int offset, int numBytes)
            throws RecordStoreNotOpenException, InvalidRecordIDException, RecordStoreException,
            RecordStoreFullException {
        synchronized (open) {
            checkOpen();
            Integer key = Integer.valueOf(recordId);
            if (!records.containsKey(key)) {
                throw new InvalidRecordIDException("record " + recordId);
            }
            records.put(key, copyIn(newData, offset, numBytes));
            changed();
        }
        for (RecordListener l : snapshotListeners()) {
            l.recordChanged(this, recordId);
        }
    }

    public RecordEnumeration enumerateRecords(RecordFilter filter, RecordComparator comparator,
            boolean keepUpdated) throws RecordStoreNotOpenException {
        synchronized (open) {
            checkOpen();
            return new Enumeration(filter, comparator, keepUpdated);
        }
    }

    // ---------------------------------------------------------------- internals

    private void checkOpen() throws RecordStoreNotOpenException {
        if (openCount <= 0) {
            throw new RecordStoreNotOpenException(name);
        }
    }

    private byte[] record(int recordId) throws RecordStoreNotOpenException, InvalidRecordIDException {
        checkOpen();
        byte[] r = records.get(Integer.valueOf(recordId));
        if (r == null) {
            throw new InvalidRecordIDException("record " + recordId);
        }
        return r;
    }

    private static byte[] copyIn(byte[] data, int offset, int numBytes) {
        if (numBytes < 0) {
            throw new ArrayIndexOutOfBoundsException("numBytes");
        }
        if (data == null) {
            if (numBytes > 0) {
                throw new NullPointerException();
            }
            return new byte[0];
        }
        if (offset < 0 || offset + numBytes > data.length) {
            throw new ArrayIndexOutOfBoundsException();
        }
        byte[] copy = new byte[numBytes];
        System.arraycopy(data, offset, copy, 0, numBytes);
        return copy;
    }

    private void changed() throws RecordStoreException {
        version++;
        lastModified = unleashed.port.Clock.millis();
        save();
    }

    private List<RecordListener> snapshotListeners() {
        synchronized (listeners) {
            return new ArrayList<RecordListener>(listeners);
        }
    }

    private byte[] encode() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(FILE_MAGIC);
            out.writeInt(FILE_FORMAT);
            out.writeInt(version);
            out.writeLong(lastModified);
            out.writeInt(nextId);
            out.writeInt(authMode);
            out.writeBoolean(writable);
            out.writeInt(records.size());
            for (Map.Entry<Integer, byte[]> e : records.entrySet()) {
                out.writeInt(e.getKey().intValue());
                out.writeInt(e.getValue().length);
                out.write(e.getValue());
            }
            out.flush();
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void save() throws RecordStoreException {
        if (memoryOnly) {
            return; // test-play: the change stays in memory
        }
        byte[] data = encode();
        File dir = file.getParentFile();
        if (dir != null && !dir.exists() && !dir.mkdirs()) {
            throw new RecordStoreException("cannot create " + dir);
        }
        File tmp = new File(file.getPath() + ".tmp");
        try {
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                out.write(data);
                out.getFD().sync();
            } finally {
                out.close();
            }
        } catch (IOException e) {
            throw new RecordStoreFullException("cannot write " + file + ": " + e);
        }
        if (!tmp.renameTo(file)) {
            file.delete();
            if (!tmp.renameTo(file)) {
                throw new RecordStoreException("cannot replace " + file);
            }
        }
    }

    private void load() throws RecordStoreException {
        try {
            DataInputStream in = new DataInputStream(new FileInputStream(file));
            try {
                if (in.readInt() != FILE_MAGIC || in.readInt() != FILE_FORMAT) {
                    throw new RecordStoreException("not a record store file: " + file);
                }
                version = in.readInt();
                lastModified = in.readLong();
                nextId = in.readInt();
                authMode = in.readInt();
                writable = in.readBoolean();
                int count = in.readInt();
                for (int i = 0; i < count; i++) {
                    int id = in.readInt();
                    byte[] r = new byte[in.readInt()];
                    in.readFully(r);
                    records.put(Integer.valueOf(id), r);
                }
            } finally {
                in.close();
            }
        } catch (IOException e) {
            throw new RecordStoreException("cannot read " + file + ": " + e);
        }
    }

    private static void checkName(String name) {
        if (name == null) {
            throw new NullPointerException();
        }
        if (name.length() < 1 || name.length() > 32) {
            throw new IllegalArgumentException("record store name must be 1 to 32 characters");
        }
    }

    /**
     * Not MIDP (PORT, stage editor test-play): from now on, for the rest of this process, no store file
     * is written or deleted. Stores still read what is on disk and keep their changes in memory, so
     * the game runs as usual and the player's saves stay as they were. Cannot be undone.
     */
    public static void keepChangesInMemory() {
        synchronized (open) {
            if (!memoryOnly) {
                memory.putAll(open);
                memoryOnly = true;
            }
        }
    }

    /** Tests only: back to writing files (drops what was kept in memory). */
    static void writeFilesAgainForTests() {
        synchronized (open) {
            memoryOnly = false;
            memory.clear();
            deletedInMemory.clear();
            open.clear();
        }
    }

    /** True after {@link #keepChangesInMemory}. */
    public static boolean changesKeptInMemory() {
        return memoryOnly;
    }

    /** Not MIDP: tests can keep their stores in a folder of their own (null: the platform's). */
    static void setDirectory(File dir) {
        synchronized (open) {
            directoryOverride = dir;
            open.clear();
        }
    }

    private static File directory() {
        if (directoryOverride != null) {
            return directoryOverride;
        }
        unleashed.port.Host host = unleashed.port.Port.host();
        if (host != null && host.storageDir() != null) {
            return host.storageDir();
        }
        return new File(System.getProperty("java.io.tmpdir"), "j2me-rms");
    }

    private static File fileFor(String name) {
        return new File(directory(), PREFIX + encodeName(name) + SUFFIX);
    }

    /** File-name-safe form: letters, digits, '-' and '_' stay; anything else becomes %XXXX. */
    private static String encodeName(String name) {
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '_') {
                sb.append(c);
            } else {
                String hex = Integer.toHexString(c);
                sb.append('%');
                for (int k = hex.length(); k < 4; k++) {
                    sb.append('0');
                }
                sb.append(hex);
            }
        }
        return sb.toString();
    }

    private static String decodeName(String encoded) {
        StringBuffer sb = new StringBuffer();
        for (int i = 0; i < encoded.length(); i++) {
            char c = encoded.charAt(i);
            if (c == '%') {
                if (i + 5 > encoded.length()) {
                    return null;
                }
                try {
                    sb.append((char) Integer.parseInt(encoded.substring(i + 1, i + 5), 16));
                } catch (NumberFormatException e) {
                    return null;
                }
                i += 4;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** A snapshot of matching record ids, sorted by the comparator (else by id); rebuilt on change if kept updated. */
    private final class Enumeration implements RecordEnumeration, RecordListener {
        private final RecordFilter filter;
        private final RecordComparator comparator;
        private boolean keepUpdated;
        private int[] ids = new int[0];
        /** Index of the next element for nextRecord; previous is index - 1. */
        private int index;
        private boolean destroyed;

        Enumeration(RecordFilter filter, RecordComparator comparator, boolean keepUpdated) {
            this.filter = filter;
            this.comparator = comparator;
            rebuild();
            keepUpdated(keepUpdated);
        }

        private void checkAlive() {
            if (destroyed) {
                throw new IllegalStateException("destroyed");
            }
        }

        public int numRecords() {
            checkAlive();
            return ids.length;
        }

        public byte[] nextRecord() throws InvalidRecordIDException, RecordStoreNotOpenException, RecordStoreException {
            return getRecord(nextRecordId());
        }

        public int nextRecordId() throws InvalidRecordIDException {
            checkAlive();
            if (index >= ids.length) {
                throw new InvalidRecordIDException("no next record");
            }
            return ids[index++];
        }

        public byte[] previousRecord() throws InvalidRecordIDException, RecordStoreNotOpenException, RecordStoreException {
            return getRecord(previousRecordId());
        }

        public int previousRecordId() throws InvalidRecordIDException {
            checkAlive();
            if (index <= 0) {
                throw new InvalidRecordIDException("no previous record");
            }
            return ids[--index];
        }

        public boolean hasNextElement() {
            checkAlive();
            return index < ids.length;
        }

        public boolean hasPreviousElement() {
            checkAlive();
            return index > 0;
        }

        public void reset() {
            checkAlive();
            index = 0;
        }

        public void rebuild() {
            checkAlive();
            final Map<Integer, byte[]> data = new HashMap<Integer, byte[]>();
            List<Integer> keys = new ArrayList<Integer>();
            synchronized (open) {
                Iterator<Map.Entry<Integer, byte[]>> it = records.entrySet().iterator();
                while (it.hasNext()) {
                    Map.Entry<Integer, byte[]> e = it.next();
                    byte[] copy = (byte[]) e.getValue().clone();
                    if (filter == null || filter.matches(copy)) {
                        keys.add(e.getKey());
                        data.put(e.getKey(), copy);
                    }
                }
            }
            if (comparator != null) {
                Collections.sort(keys, new Comparator<Integer>() {
                    public int compare(Integer a, Integer b) {
                        return comparator.compare(data.get(a), data.get(b));
                    }
                });
            }
            ids = new int[keys.size()];
            for (int i = 0; i < ids.length; i++) {
                ids[i] = keys.get(i).intValue();
            }
            index = 0;
        }

        public void keepUpdated(boolean keep) {
            checkAlive();
            keepUpdated = keep;
            if (keep) {
                addRecordListener(this);
                rebuild();
            } else {
                removeRecordListener(this);
            }
        }

        public boolean isKeptUpdated() {
            checkAlive();
            return keepUpdated;
        }

        public void destroy() {
            checkAlive();
            removeRecordListener(this);
            destroyed = true;
        }

        public void recordAdded(RecordStore recordStore, int recordId) {
            rebuild();
        }

        public void recordChanged(RecordStore recordStore, int recordId) {
            rebuild();
        }

        public void recordDeleted(RecordStore recordStore, int recordId) {
            rebuild();
        }
    }
}
