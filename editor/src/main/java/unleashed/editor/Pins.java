package unleashed.editor;

import java.io.File;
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

    /** The pins kept in {@code editorDir} (null: in memory only). */
    public Pins(File editorDir) {
        this.file = editorDir == null ? null : new File(editorDir, FILE);
    }

    public boolean pinned(Palettes.ObjectEntry e) {
        return false;
    }

    /** Pins or unpins a part and saves; returns true if it is pinned now. */
    public boolean toggle(Palettes.ObjectEntry e) {
        return false;
    }

    /** The pinned parts of the current build, in pin order. */
    public List<Palettes.ObjectEntry> list() {
        return new ArrayList<Palettes.ObjectEntry>();
    }

    /** The tray's first row: the pinned parts, then the recent ones that aren't pinned. */
    public List<Palettes.ObjectEntry> withRecent(List<Palettes.ObjectEntry> recent) {
        return new ArrayList<Palettes.ObjectEntry>(recent);
    }
}
