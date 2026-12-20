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

    /** Opens a data file by its jar path ("/12"), or returns null if it is missing. */
    public static InputStream open(String path) {
        Host h = Port.host();
        if (h == null) {
            h = fallback;
        }
        if (h == null) {
            throw new IllegalStateException("no game files: start the game or call GameData.install*");
        }
        return h.openResource(path);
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
