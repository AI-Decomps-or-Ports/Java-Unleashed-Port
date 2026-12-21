package unleashed.pc;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Saves and settings in one file the player chooses (a zip): {@code manifest.properties} (format,
 * port version, date), {@code saves/rms-<store>.rs} (the game's saves) and
 * {@code settings/<file>.properties}. Never the game's data (the unpacked game files and the 240x320
 * jar stay out), logs or news.
 *
 * <p>Restoring checks the whole file first (only those names, sizes within limits, settings files
 * readable, the format known), copies the current saves and settings to the backups folder, and only
 * then replaces them: the saves completely, the settings files that the backup has.
 */
final class SaveBackup {
    static final int FORMAT = 1;
    static final String MANIFEST = "manifest.properties";
    private static final Pattern SAVE = Pattern.compile("saves/rms-[A-Za-z0-9_.-]{1,64}\\.rs");
    private static final Pattern SETTINGS = Pattern.compile("settings/[a-z_]{1,32}\\.properties");
    private static final int MAX_SAVE = 64 * 1024, MAX_SETTINGS = 256 * 1024, MAX_ENTRIES = 64;
    /** Settings files that are not backed up (fetched news is not the player's). */
    private static final String[] SKIP = {"news.properties"};

    private SaveBackup() {}

    /** What a backup holds (after {@link #read}). */
    static final class Contents {
        final Properties manifest = new Properties();
        final Map<String, byte[]> files = new LinkedHashMap<>();

        int saves() {
            int n = 0;
            for (String k : files.keySet()) if (k.startsWith("saves/")) n++;
            return n;
        }

        int settings() {
            return files.size() - saves();
        }
    }

    /** Writes the current saves and settings to {@code out}. Returns how many files went in. */
    static int export(PcPaths paths, File out) throws IOException {
        int n = 0;
        File tmp = new File(out.getPath() + ".part");
        try (ZipOutputStream z = new ZipOutputStream(new FileOutputStream(tmp))) {
            Properties m = new Properties();
            m.setProperty("format", String.valueOf(FORMAT));
            m.setProperty("app", "Sonic Unleashed (Java Edition) PC");
            m.setProperty("version", PcMain.version());
            m.setProperty("created", new SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date()));
            z.putNextEntry(new ZipEntry(MANIFEST));
            m.store(z, "Saves and settings backup");
            z.closeEntry();
            for (File f : list(paths.saves, ".rs")) {
                if (!SAVE.matcher("saves/" + f.getName()).matches()) continue;
                n += put(z, "saves/" + f.getName(), f);
            }
            for (File f : list(paths.settings, ".properties")) {
                if (skipped(f.getName()) || !SETTINGS.matcher("settings/" + f.getName()).matches()) continue;
                n += put(z, "settings/" + f.getName(), f);
            }
        }
        Files.move(tmp.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return n;
    }

    private static boolean skipped(String name) {
        for (String s : SKIP) if (s.equals(name)) return true;
        return false;
    }

    private static File[] list(File dir, String suffix) {
        File[] fs = dir.listFiles((d, n) -> n.endsWith(suffix));
        if (fs == null) return new File[0];
        java.util.Arrays.sort(fs);
        return fs;
    }

    private static int put(ZipOutputStream z, String name, File f) throws IOException {
        z.putNextEntry(new ZipEntry(name));
        Files.copy(f.toPath(), z);
        z.closeEntry();
        return 1;
    }

    /** Reads and checks a backup; throws with a short, player-facing reason if it isn't one. */
    static Contents read(InputStream in) throws IOException {
        Contents c = new Contents();
        boolean manifest = false;
        int entries = 0;
        try (ZipInputStream z = new ZipInputStream(in)) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                if (++entries > MAX_ENTRIES) throw new IOException("That file has too many entries to be a backup.");
                String name = e.getName();
                if (e.isDirectory() && (name.equals("saves/") || name.equals("settings/"))) continue;
                if (name.equals(MANIFEST)) {
                    c.manifest.load(new java.io.ByteArrayInputStream(readMax(z, 4096)));
                    manifest = true;
                } else if (SAVE.matcher(name).matches()) {
                    c.files.put(name, readMax(z, MAX_SAVE));
                } else if (SETTINGS.matcher(name).matches()) {
                    byte[] b = readMax(z, MAX_SETTINGS);
                    new Properties().load(new java.io.ByteArrayInputStream(b)); // must be readable settings
                    c.files.put(name, b);
                } else {
                    throw new IOException("That file has something a backup never holds: " + safe(name));
                }
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("That file isn't a readable backup.");
        }
        if (!manifest || !String.valueOf(FORMAT).equals(c.manifest.getProperty("format"))) {
            throw new IOException("That isn't a saves backup from this program.");
        }
        return c;
    }

    private static String safe(String name) {
        String s = name.replaceAll("[^A-Za-z0-9_./-]", "?");
        return s.length() > 40 ? s.substring(0, 40) + "..." : s;
    }

    private static byte[] readMax(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) {
            out.write(buf, 0, n);
            if (out.size() > max) throw new IOException("A file in that backup is too big.");
        }
        return out.toByteArray();
    }

    /**
     * Replaces the saves (all of them) and the settings files the backup has, after copying what is
     * there now to a zip in the backups folder. Returns that copy.
     */
    static File restore(PcPaths paths, Contents c) throws IOException {
        paths.backups.mkdirs();
        File safety = new File(paths.backups, "before-restore-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date()) + ".zip");
        export(paths, safety);
        paths.saves.mkdirs();
        paths.settings.mkdirs();
        for (File f : list(paths.saves, ".rs")) Files.delete(f.toPath());
        List<String> names = new ArrayList<>(c.files.keySet());
        for (String name : names) {
            File dir = name.startsWith("saves/") ? paths.saves : paths.settings;
            File target = new File(dir, name.substring(name.indexOf('/') + 1));
            File tmp = new File(dir, target.getName() + ".new");
            try (OutputStream o = new FileOutputStream(tmp)) {
                o.write(c.files.get(name));
            }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        return safety;
    }

    /** "12 Dec 2026" style summary for the confirmation. */
    static String describe(Contents c) {
        String when = c.manifest.getProperty("created", "an unknown date");
        String ver = c.manifest.getProperty("version", "?");
        return c.saves() + " save file(s) and " + c.settings() + " settings file(s), made " + plain(when)
                + " by version " + plain(ver) + ".";
    }

    static Contents read(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return read(in);
        }
    }

    /** Text from a backup's manifest, reduced to plain characters and a short length. */
    static String plain(String v) {
        int end = 0;
        while (end < v.length() && !Character.isISOControl(v.charAt(end))) end++;
        String s = v.substring(0, end).replaceAll("[^A-Za-z0-9 _.:+-]", "");
        return s.length() > 24 ? s.substring(0, 24) : s;
    }
}
