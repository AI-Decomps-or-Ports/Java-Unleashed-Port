package unleashed.launcher;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * The player's own copy of the Java game: checks it is the supported build and unpacks its data
 * files (never its code: the port has its own, rebuilt from the decompilation) into private storage.
 * Plain Java (the same as the Android app's unleashed.android.launcher.GameFile, which it is
 * planned to replace).
 */
public final class GameFile {
    /** SHA-1 of the supported build: Sonic Unleashed 1.2.9, English, 176x220. */
    public static final String SHA1 = "0e42b102ca01b7796f9c4185e11b29e49d17d0cd";
    /** Size of that file in bytes. */
    public static final long SIZE = 246956;
    /** Data files the game opens; all must be present after unpacking. */
    public static final String[] REQUIRED = {
        "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16", "17",
        "18", "19", "999", "EN", "META-INF/MANIFEST.MF",
    };
    /** Biggest file we accept (protects against picking a huge file by mistake). */
    static final int MAX_BYTES = 8 * 1024 * 1024;

    /** Progress callback for {@link #install}. */
    public interface Progress {
        /** Step {@code step} (0..3) is running; {@code frac} is the overall progress 0..1. */
        void update(int step, double frac, String status);

        /** True if the player pressed Cancel. */
        boolean cancelled();
    }

    /** The result of {@link #check}. */
    public static final class Check {
        public final boolean ok;
        public final String message;
        final byte[] data;

        /** A check result; {@code data} is the file's bytes when ok (screenshot tests pass null and never install). */
        public Check(boolean ok, String message, byte[] data) {
            this.ok = ok;
            this.message = message;
            this.data = data;
        }
    }

    public static final String[] STEPS = {
        "Reading your game file",
        "Checking it's version 1.2.9 (English, 176x220)",
        "Unpacking the game's data",
        "Checking the unpacked data",
    };

    private GameFile() {}

    /** Reads the file and checks it is the supported build. Never throws. */
    public static Check check(InputStream in) {
        byte[] data;
        try {
            data = readAll(in, MAX_BYTES);
        } catch (IOException e) {
            return new Check(false, "Couldn't read the file: " + e.getMessage(), null);
        }
        if (data == null) return new Check(false, "That file is too big to be the game.", null);
        String sha = sha1(data);
        if (SHA1.equals(sha)) return new Check(true, "Sonic Unleashed 1.2.9 (English, 176x220). Good to go!", data);
        if (!looksLikeJar(data)) return new Check(false, "That isn't a Java game (.jar) file.", null);
        return new Check(false, "This is a different version of the game. Only 1.2.9 English 176x220 "
                + "(SHA-1 " + SHA1.substring(0, 8) + "\u2026) is supported.", null);
    }

    /**
     * Unpacks the checked file's data into {@code gameDir} (replacing what was there). Works in a
     * temporary folder first, so a cancelled or failed install leaves the old data untouched.
     * Returns null on success, or what went wrong.
     */
    public static String install(Check checked, File gameDir, Progress p) {
        if (checked == null || !checked.ok) return "Choose your game file first.";
        File tmp = new File(gameDir.getParentFile(), gameDir.getName() + ".new");
        deleteTree(tmp);
        try {
            p.update(0, 0.05, "Read " + checked.data.length + " bytes");
            p.update(1, 0.15, "SHA-1 " + SHA1);
            if (!SHA1.equals(sha1(checked.data))) return "The file changed while it was being read. Choose it again.";
            if (!tmp.mkdirs()) return "Couldn't create " + tmp;
            int count = 0, done = 0;
            try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(checked.data))) {
                for (ZipEntry e; (e = z.getNextEntry()) != null; ) count++;
            }
            try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(checked.data))) {
                for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                    if (p.cancelled()) {
                        deleteTree(tmp);
                        return "Cancelled.";
                    }
                    done++;
                    String name = e.getName();
                    if (e.isDirectory() || name.endsWith(".class")) continue; // the port brings its own code
                    if (!safeName(name)) return "The game file has an unexpected entry: " + name;
                    File out = new File(tmp, name);
                    File parent = out.getParentFile();
                    if (parent != null && !parent.isDirectory() && !parent.mkdirs()) return "Couldn't create " + parent;
                    try (OutputStream o = new FileOutputStream(out)) {
                        byte[] buf = new byte[16384];
                        for (int n; (n = z.read(buf)) > 0; ) o.write(buf, 0, n);
                    }
                    p.update(2, 0.2 + 0.7 * done / Math.max(1, count), name);
                }
            }
            p.update(3, 0.95, "Checking");
            for (String r : REQUIRED) {
                if (!new File(tmp, r).isFile()) return "The game's data file \"" + r + "\" is missing.";
            }
            deleteTree(gameDir);
            if (!tmp.renameTo(gameDir)) return "Couldn't move the data into place.";
            p.update(3, 1.0, "Done");
            return null;
        } catch (IOException e) {
            deleteTree(tmp);
            return "Unpacking failed: " + e.getMessage();
        }
    }

    /** True if {@code gameDir} has every data file the game needs. */
    public static boolean installed(File gameDir) {
        for (String r : REQUIRED) {
            if (!new File(gameDir, r).isFile()) return false;
        }
        return true;
    }

    /** Deletes a folder and everything in it (no error if it doesn't exist). */
    public static void deleteTree(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteTree(k);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    static boolean safeName(String name) {
        return !name.startsWith("/") && !name.contains("..") && !name.contains("\\") && !name.contains(":");
    }

    static boolean looksLikeJar(byte[] d) {
        return d.length > 4 && d[0] == 'P' && d[1] == 'K' && d[2] == 3 && d[3] == 4;
    }

    static String sha1(byte[] d) {
        try {
            StringBuilder sb = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-1").digest(d)) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Reads everything, or returns null if it is longer than {@code max} bytes. */
    static byte[] readAll(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream i = new BufferedInputStream(in)) {
            byte[] buf = new byte[16384];
            for (int n; (n = i.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > max) return null;
            }
        }
        return out.toByteArray();
    }
}
