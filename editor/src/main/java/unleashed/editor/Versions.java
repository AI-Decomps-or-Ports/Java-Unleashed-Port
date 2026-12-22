package unleashed.editor;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Keeping the work safe: autosaved versions of each stage (the last {@link #KEEP} per stage, in
 * {@code versions/<stage>/}), restoring one, the recent files list and duplicating a stage.
 * Versions are ordinary stage files (ids, positions and params only).
 */
public final class Versions {
    public static final int KEEP = 20;
    public static final int RECENT = 10;
    private final File root;

    /** Versions kept under {@code root} (for example the stages folder's "versions"). */
    public Versions(File root) {
        this.root = root;
    }

    public static final class Version {
        public final File file;
        public final long time;

        Version(File file) {
            this.file = file;
            this.time = file.lastModified();
        }

        /** "2026-12-20 14:03:11". */
        public String label() {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date(time));
        }
    }

    /** The folder name for a stage (its file name without .stage.json, or its name). */
    public static String key(String fileOrName) {
        String s = fileOrName == null || fileOrName.isEmpty() ? "unnamed" : new File(fileOrName).getName();
        if (s.endsWith(".stage.json")) s = s.substring(0, s.length() - ".stage.json".length());
        s = s.replaceAll("[^A-Za-z0-9._-]+", "-").toLowerCase(Locale.ROOT);
        return s.isEmpty() ? "unnamed" : s;
    }

    private int counter;

    /** Saves a version of a document; keeps the newest {@link #KEEP}. Returns the file. */
    public synchronized File save(String stage, StageDoc doc) throws IOException {
        File dir = new File(root, key(stage));
        dir.mkdirs();
        String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(new Date()) + "-" + (counter++ % 1000);
        File f = new File(dir, stamp + ".stage.json");
        File tmp = new File(dir, stamp + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            DocFormat.write(doc, out);
        }
        if (!tmp.renameTo(f)) throw new IOException("couldn't write " + f);
        prune(dir);
        return f;
    }

    private static void prune(File dir) {
        File[] fs = dir.listFiles((d, n) -> n.endsWith(".stage.json"));
        if (fs == null || fs.length <= KEEP) return;
        Arrays.sort(fs, (a, b) -> b.getName().compareTo(a.getName()));
        for (int i = KEEP; i < fs.length; i++) fs[i].delete();
    }

    /** The versions of a stage, newest first. */
    public List<Version> list(String stage) {
        List<Version> out = new ArrayList<Version>();
        File[] fs = new File(root, key(stage)).listFiles((d, n) -> n.endsWith(".stage.json"));
        if (fs == null) return out;
        Arrays.sort(fs, (a, b) -> b.getName().compareTo(a.getName()));
        for (File f : fs) out.add(new Version(f));
        return out;
    }

    /** Reads a version back. */
    public static StageDoc restore(Version v) throws IOException {
        try (InputStream in = new FileInputStream(v.file)) {
            return DocFormat.read(in);
        }
    }

    /** A copy of a document (through the file format), named "... COPY". */
    public static StageDoc duplicate(StageDoc doc) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        DocFormat.write(doc, b);
        StageDoc d = DocFormat.read(new java.io.ByteArrayInputStream(b.toByteArray()));
        d.name = (doc.name == null ? "Stage" : doc.name) + " copy";
        return d;
    }

    // ------------------------------------------------------------------ recent files

    /** The recent files kept in a small text file (one path per line, newest first). */
    public static List<String> recent(File list) {
        List<String> out = new ArrayList<String>();
        if (!list.isFile()) return out;
        try (InputStream in = new FileInputStream(list)) {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
            for (String l : new String(b.toByteArray(), "UTF-8").split("\n")) if (!l.trim().isEmpty() && !out.contains(l.trim())) out.add(l.trim());
        } catch (IOException e) {
            // no list then
        }
        return out;
    }

    /** Puts a file at the top of the recent list (at most {@link #RECENT}). */
    public static List<String> addRecent(File list, String path) {
        List<String> r = recent(list);
        r.remove(path);
        r.add(0, path);
        while (r.size() > RECENT) r.remove(r.size() - 1);
        StringBuilder b = new StringBuilder();
        for (String s : r) b.append(s).append('\n');
        list.getParentFile().mkdirs();
        try (OutputStream out = new FileOutputStream(list)) {
            out.write(b.toString().getBytes("UTF-8"));
        } catch (IOException e) {
            // not kept
        }
        return r;
    }
}
