package unleashed.pc;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import unleashed.launcher.Prefs;

/**
 * The settings on a PC: one small properties file per settings file ({@code display.properties},
 * {@code extras.properties}, ...) in the settings folder, with the same keys as the Android app.
 * A change is written at once (to a temporary file, then moved into place). Read when first used;
 * the launcher is the only writer, the game process only reads them when it starts.
 */
public final class PcPrefs implements Prefs {
    private final File dir;
    private final Map<String, Properties> files = new HashMap<>();

    public PcPrefs(File dir) {
        this.dir = dir;
    }

    /** Forgets what was read, so the next read sees the files as they are now (another process wrote them). */
    public synchronized void reload() {
        files.clear();
    }

    private synchronized Properties file(String name) {
        Properties p = files.get(name);
        if (p == null) {
            p = new Properties();
            File f = new File(dir, name + ".properties");
            if (f.isFile()) {
                try (InputStream in = new FileInputStream(f)) {
                    p.load(in);
                } catch (IOException | IllegalArgumentException e) {
                    System.err.println("settings: can't read " + f + ": " + e);
                    p = new Properties();
                }
            }
            files.put(name, p);
        }
        return p;
    }

    private synchronized boolean save(String name) {
        Properties p = file(name);
        File f = new File(dir, name + ".properties");
        File tmp = new File(dir, name + ".properties.new");
        try {
            Files.createDirectories(dir.toPath());
            try (OutputStream out = Files.newOutputStream(tmp.toPath())) {
                p.store(out, "Sonic Unleashed (Java) PC: " + name);
            }
            try {
                Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            System.err.println("settings: can't save " + f + ": " + e);
            return false;
        }
    }

    @Override
    public synchronized String getString(String file, String key, String def) {
        return file(file).getProperty(key, def);
    }

    @Override
    public synchronized int getInt(String file, String key, int def) {
        String v = file(file).getProperty(key);
        if (v == null) return def;
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    @Override
    public synchronized boolean getBoolean(String file, String key, boolean def) {
        String v = file(file).getProperty(key);
        if (v == null) return def;
        v = v.trim();
        return v.equalsIgnoreCase("true") || (!v.equalsIgnoreCase("false") && def);
    }

    @Override
    public synchronized boolean contains(String file, String key) {
        return file(file).containsKey(key);
    }

    @Override
    public synchronized boolean putString(String file, String key, String value) {
        if (value == null) return remove(file, key);
        file(file).setProperty(key, value);
        return save(file);
    }

    @Override
    public boolean putInt(String file, String key, int value) {
        return putString(file, key, Integer.toString(value));
    }

    @Override
    public boolean putBoolean(String file, String key, boolean value) {
        return putString(file, key, Boolean.toString(value));
    }

    @Override
    public synchronized boolean remove(String file, String key) {
        file(file).remove(key);
        return save(file);
    }
}
