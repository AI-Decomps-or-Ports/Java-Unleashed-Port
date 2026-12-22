package unleashed.advance.stage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import unleashed.port.Host;
import unleashed.port.Port;
import unleashed.port.SoundPlayer;

/**
 * Where the Advance code reads the player's game files from. While the game runs this is the
 * normal {@code Port.host().openResource}. Tools and tests that do not start the game install a
 * file host first with {@link #installJar} or {@link #installFolder} (or {@link #install}).
 */
public final class GameData {
    private static volatile Host fallback;

    private GameData() {}

    /** Uses {@code host} to read files whenever the game itself has not started a host. */
    public static void install(Host host) {
        fallback = host;
    }

    /** Reads the game files from the player's jar (for tools and tests). */
    public static void installJar(File jar) throws IOException {
        install(new FileHost(jar));
    }

    /** Reads the game files from a folder holding the jar's unpacked files (for tools and tests). */
    public static void installFolder(File folder) throws IOException {
        install(new FileHost(folder));
    }

    /** Installs the jar or folder at {@code path}, whichever it is. */
    public static void installPath(File path) throws IOException {
        install(new FileHost(path));
    }

    /** True if a host (the game's own or an installed one) can read files. */
    public static boolean available() {
        return Port.host() != null || fallback != null;
    }

    private static Host variantHost;
    private static GameVariant variant;
    /** Files of the other build (the phone's 240x320 ART jar, the desktop's --hd-jar), or null. */
    private static volatile Host alternate;
    private static GameVariant alternateVariant;
    /** The build the readers use now; null: the installed files' own. */
    private static volatile GameVariant selected;

    /**
     * Files of the other build, next to the installed ones (the 240x320 jar while the 176x220 game is
     * installed, or the reverse), so one process can read both builds' stages: {@link #select} makes
     * the readers use them. Null takes them away (and goes back to the installed build).
     */
    public static synchronized void installAlternate(Host host) {
        alternate = host;
        alternateVariant = null;
        if (host != null) {
            InputStream in = host.openResource("/22");
            alternateVariant = in != null ? GameVariant.MOBILE : GameVariant.CLASSIC;
            if (in != null) {
                try { in.close(); } catch (IOException e) { /* nothing to do */ }
            }
        }
        if (selected != null && selected != hostVariant() && selected != alternateVariant) selected = null;
    }

    public static void installAlternatePath(File path) throws IOException {
        installAlternate(new FileHost(path));
    }

    /** True if the files of build {@code v} can be read (the installed ones or the alternate ones). */
    public static synchronized boolean available(GameVariant v) {
        return available() && hostVariant() == v || alternate != null && alternateVariant == v;
    }

    /**
     * Makes every reader (levels, tilesets, sprites, the runner's art) use build {@code v}: the
     * installed files if they are that build, else the alternate ones. The stage editors call it
     * for the stage they open; null goes back to the installed build. The vanilla game doesn't read
     * through here, so it is never affected.
     */
    public static synchronized void select(GameVariant v) {
        if (v != null && !available(v)) {
            throw new IllegalStateException("the " + v.descriptionName() + " build's game files are not installed");
        }
        selected = v == null || v == hostVariant() ? null : v;
    }

    /** The build of the installed game files (cached per host; GameVariant.current). */
    static synchronized GameVariant variant() {
        if (selected != null) {
            return selected;
        }
        return hostVariant();
    }

    private static synchronized GameVariant hostVariant() {
        Host h = Port.host();
        if (h == null) {
            h = fallback;
        }
        if (h == null) {
            return GameVariant.CLASSIC;
        }
        if (h != variantHost) {
            InputStream in = h.openResource("/22");
            variant = in != null ? GameVariant.MOBILE : GameVariant.CLASSIC;
            if (in != null) {
                try { in.close(); } catch (IOException e) { /* nothing to do */ }
            }
            variantHost = h;
        }
        return variant;
    }

    /** Opens a data file by its jar path ("/12"), or returns null if it is missing. */
    public static InputStream open(String path) {
        Host alt = alternate;
        if (selected != null && alt != null) {
            return alt.openResource(path);
        }
        Host h = Port.host();
        if (h == null) {
            h = fallback;
        }
        if (h == null) {
            throw new IllegalStateException("no game files: start the game or call GameData.install*");
        }
        return h.openResource(path);
    }

    /**
     * Opens a data file of build {@code v} (the installed files or the alternate ones), whichever
     * build is selected; null if it is missing or that build's files aren't here.
     */
    public static InputStream open(GameVariant v, String path) {
        Host h;
        synchronized (GameData.class) {
            if (available() && hostVariant() == v) {
                h = Port.host() != null ? Port.host() : fallback;
            } else if (alternate != null && alternateVariant == v) {
                h = alternate;
            } else {
                return null;
            }
        }
        return h.openResource(path);
    }

    /** Reads a whole data file of build {@code v} ({@link #open(GameVariant, String)}), or null. */
    public static byte[] read(GameVariant v, String path) throws IOException {
        return readAll(open(v, path));
    }

    private static byte[] readAll(InputStream in) throws IOException {
        if (in == null) {
            return null;
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    /** Reads a whole data file, or returns null if it is missing. */
    public static byte[] read(String path) throws IOException {
        InputStream in = open(path);
        if (in == null) {
            return null;
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    /** A read-only Host over a jar or folder; it only serves files (no screen, sound or saves). */
    public static final class FileHost implements Host {
        private final JarFile jar;
        private final File folder;
        private final Map<String, byte[]> cache = new HashMap<String, byte[]>();

        public FileHost(File path) throws IOException {
            if (path.isDirectory()) {
                jar = null;
                folder = path;
            } else if (path.isFile()) {
                jar = new JarFile(path);
                folder = null;
            } else {
                throw new IOException("no such jar or folder: " + path);
            }
        }

        @Override
        public synchronized InputStream openResource(String path) {
            String name = path.startsWith("/") ? path.substring(1) : path;
            byte[] bytes = cache.get(name);
            if (bytes == null) {
                try {
                    InputStream in;
                    if (jar != null) {
                        ZipEntry e = jar.getEntry(name);
                        if (e == null || e.isDirectory()) {
                            return null;
                        }
                        in = jar.getInputStream(e);
                    } else {
                        File f = new File(folder, name);
                        if (!f.isFile()) {
                            return null;
                        }
                        in = new FileInputStream(f);
                    }
                    try {
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                        }
                        bytes = out.toByteArray();
                    } finally {
                        in.close();
                    }
                } catch (IOException ex) {
                    return null;
                }
                cache.put(name, bytes);
            }
            return new ByteArrayInputStream(bytes);
        }

        @Override public int screenWidth() { return 176; }
        @Override public int screenHeight() { return 220; }
        @Override public void present(int[] argb, int width, int height) {}
        @Override public String appProperty(String key) { return null; }
        @Override public File storageDir() { return new File(System.getProperty("java.io.tmpdir")); }
        @Override public SoundPlayer createSoundPlayer(byte[] data, String mimeType) {
            throw new UnsupportedOperationException("FileHost has no sound");
        }
        @Override public void exit() {}
    }
}
