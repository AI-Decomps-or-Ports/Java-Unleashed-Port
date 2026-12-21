package unleashed.desktop;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;

/** The game's data files and manifest, read from the jar itself or from a folder of its files. Read-only. */
final class GameFiles {
    private final Map<String, byte[]> cache = new HashMap<>();
    private final JarFile jar;
    private final File folder;
    private final Attributes manifest;

    private GameFiles(JarFile jar, File folder, Attributes manifest) {
        this.jar = jar;
        this.folder = folder;
        this.manifest = manifest;
    }

    static GameFiles fromJar(File file) throws IOException {
        JarFile jar = new JarFile(file);
        Manifest m = jar.getManifest();
        return new GameFiles(jar, null, m != null ? m.getMainAttributes() : new Attributes());
    }

    static GameFiles fromFolder(File folder) throws IOException {
        if (!folder.isDirectory()) {
            throw new IOException("not a folder: " + folder);
        }
        File mf = new File(folder, "META-INF/MANIFEST.MF");
        Attributes attrs = new Attributes();
        if (mf.isFile()) {
            try (InputStream in = new FileInputStream(mf)) {
                attrs = new Manifest(in).getMainAttributes();
            }
        }
        return new GameFiles(null, folder, attrs);
    }

    /** A data file by its jar path ("/0", "/EN"), or null. */
    synchronized InputStream open(String path) {
        String name = path.startsWith("/") ? path.substring(1) : path;
        byte[] bytes = cache.get(name);
        if (bytes == null) {
            try {
                if (jar != null) {
                    ZipEntry e = jar.getEntry(name);
                    if (e == null || e.isDirectory()) {
                        return null;
                    }
                    try (InputStream in = jar.getInputStream(e)) {
                        bytes = in.readAllBytes();
                    }
                } else {
                    File f = new File(folder, name);
                    if (!f.isFile()) {
                        return null;
                    }
                    bytes = Files.readAllBytes(f.toPath());
                }
            } catch (IOException ex) {
                return null;
            }
            cache.put(name, bytes);
        }
        return new ByteArrayInputStream(bytes);
    }

    String property(String key) {
        String v = manifest.getValue(key);
        return v == null ? null : v.trim();
    }
}
