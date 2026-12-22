package unleashed.editor;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Pinned parts (right-click on PC, long press on the phone and the Duo panel): kept first in the
 * parts tray, before the recent ones, and saved by name in the editor's folder ({@link #FILE}).
 * Names the current build doesn't have are kept in the file but left out of {@link #list()}.
 */
public final class Pins {
    /** The file in the editor's folder. */
    public static final String FILE = "pinned-parts.txt";
    /** At most this many pins. */
    public static final int MAX = 12;

    private final File file;
    private final List<String> names = new ArrayList<String>();
    /** The file's time and length when last read or written (another Pins on the same file may change it). */
    private long seenTime = -1, seenLength = -1;

    /** The pins kept in {@code editorDir} (null: in memory only). */
    public Pins(File editorDir) {
        this.file = editorDir == null ? null : new File(editorDir, FILE);
        load();
    }

    /** Reads the file again if it changed since this Pins last read or wrote it (a pin made on the other screen). */
    private void refresh() {
        if (file == null) return;
        long t = file.isFile() ? file.lastModified() : 0, n = file.isFile() ? file.length() : -1;
        if (t != seenTime || n != seenLength) load();
    }

    private void remember() {
        seenTime = file.isFile() ? file.lastModified() : 0;
        seenLength = file.isFile() ? file.length() : -1;
    }

    private void load() {
        names.clear();
        if (file == null) return;
        remember();
        if (!file.isFile()) return;
        try (InputStream in = new FileInputStream(file)) {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            for (int n; (n = in.read(buf)) > 0;) b.write(buf, 0, n);
            for (String line : new String(b.toByteArray(), "UTF-8").split("\\r?\\n")) {
                String n = line.trim();
                if (!n.isEmpty() && !names.contains(n) && names.size() < MAX * 2) names.add(n);
            }
        } catch (IOException e) {
            names.clear(); // unreadable: no pins
        }
    }

    private void save() {
        if (file == null) return;
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) return;
            StringBuilder b = new StringBuilder();
            for (String n : names) b.append(n).append('\n');
            File tmp = new File(file.getPath() + ".tmp");
            try (OutputStream out = new FileOutputStream(tmp)) {
                out.write(b.toString().getBytes("UTF-8"));
            }
            if (!tmp.renameTo(file)) {
                file.delete();
                tmp.renameTo(file);
            }
            remember();
        } catch (IOException e) {
            // not kept: the pins stay for this run
        }
    }

    public boolean pinned(Palettes.ObjectEntry e) {
        refresh();
        return e != null && names.contains(e.name);
    }

    /** Pins or unpins a part and saves; returns true if it is pinned now. */
    public boolean toggle(Palettes.ObjectEntry e) {
        if (e == null) return false;
        refresh();
        boolean now;
        if (names.remove(e.name)) {
            now = false;
        } else {
            if (list().size() >= MAX) return false; // full: unpin one first
            names.add(e.name);
            now = true;
        }
        save();
        return now;
    }

    /** True if no more parts can be pinned (in the current build). */
    public boolean full() {
        return list().size() >= MAX;
    }

    /** The pinned parts of the current build, in pin order. */
    public List<Palettes.ObjectEntry> list() {
        refresh();
        List<Palettes.ObjectEntry> out = new ArrayList<Palettes.ObjectEntry>();
        for (String n : names) {
            Palettes.ObjectEntry e = BuildParts.entry(n);
            if (e != null) out.add(e);
        }
        return out;
    }

    /** The tray's first row: the pinned parts, then the recent ones that aren't pinned. */
    public List<Palettes.ObjectEntry> withRecent(List<Palettes.ObjectEntry> recent) {
        List<Palettes.ObjectEntry> out = list();
        if (recent != null) for (Palettes.ObjectEntry e : recent) if (e != null && !names.contains(e.name)) out.add(e);
        return out;
    }
}
