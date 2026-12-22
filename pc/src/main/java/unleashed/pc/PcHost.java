package unleashed.pc;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.function.IntSupplier;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import unleashed.port.Host;
import unleashed.port.SoundPlayer;

/**
 * The game's platform on a PC: data files from the unpacked game folder (the player's own game file,
 * unpacked by the launcher), saves in the per-user saves folder, MIDI sound through Java's
 * synthesizer, frames to the {@link GameWindow}.
 */
final class PcHost implements Host {
    interface Screen {
        void present(int[] argb, int w, int h);

        /** PORT (HUD layer): the MOBILE HUD over the next frame, or null (Host.presentHud). */
        default void presentHud(int[] argb, int w, int h) {
        }

        void gameExited();
    }

    private final File gameDir;
    private final File savesDir;
    private final int width;
    private final IntSupplier musicVolume;
    private volatile Screen screen;
    private Attributes manifest;

    PcHost(File gameDir, File savesDir, int width, IntSupplier musicVolume) {
        this.gameDir = gameDir;
        this.savesDir = savesDir;
        this.width = width;
        this.musicVolume = musicVolume;
    }

    void setScreen(Screen s) {
        screen = s;
    }

    @Override
    public int screenWidth() {
        return width;
    }

    @Override
    public int screenHeight() {
        return unleashed.launcher.PrefKeys.HEIGHT;
    }

    @Override
    public void present(int[] argb, int w, int h) {
        Screen s = screen;
        if (s != null) s.present(argb, w, h);
    }

    @Override
    public void presentHud(int[] argb, int w, int h) {
        Screen s = screen;
        if (s != null) s.presentHud(argb, w, h);
    }

    @Override
    public InputStream openResource(String path) {
        File f = resolve(gameDir, path);
        if (f == null || !f.isFile()) return null;
        try {
            return new BufferedInputStream(new FileInputStream(f), 8192);
        } catch (IOException e) {
            return null;
        }
    }

    /** The file for jar path {@code path} ("/0", "EN") inside {@code dir}, or null if it would leave it. */
    static File resolve(File dir, String path) {
        if (path == null) return null;
        String p = path.replace('\\', '/');
        while (p.startsWith("/")) p = p.substring(1);
        if (p.isEmpty()) return null;
        for (String part : p.split("/")) {
            if (part.equals("..") || part.equals(".") || part.contains(":")) return null;
        }
        return new File(dir, p);
    }

    @Override
    public synchronized String appProperty(String key) {
        if (manifest == null) {
            manifest = new Attributes();
            try (InputStream in = new FileInputStream(new File(gameDir, "META-INF/MANIFEST.MF"))) {
                manifest = new Manifest(in).getMainAttributes();
            } catch (IOException e) {
                System.err.println("can't read the game's manifest: " + e);
            }
        }
        String v = manifest.getValue(key);
        return v == null ? null : v.trim();
    }

    @Override
    public File storageDir() {
        if (!savesDir.isDirectory() && !savesDir.mkdirs()) System.err.println("can't create " + savesDir);
        return savesDir;
    }

    @Override
    public SoundPlayer createSoundPlayer(byte[] data, String mimeType) {
        return new MidiPlayer(data, musicVolume);
    }

    @Override
    public void exit() {
        unleashed.stages.pack.StageOverride.finishTestPlay(); // a test-play's trail complete before the editor reads it
        Screen s = screen;
        if (s != null) s.gameExited();
        else System.exit(0);
    }
}
