package unleashed.android;

import android.app.Activity;
import android.util.Log;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

import unleashed.port.Host;
import unleashed.port.SoundPlayer;

/**
 * The game's platform on Android: data files from {@code files/game/} (extracted there from the
 * player's jar by the launcher, keeping their jar names), saves in {@code files/saves/}, sounds via
 * MediaPlayer, frames to the {@link GameView}.
 */
public final class AndroidHost implements Host {
    private static final String TAG = "UnleashedHost";

    /** Folder (under getFilesDir()) holding the jar's entries. */
    public static final String GAME_DIR = "game";
    /** Folder (under getFilesDir()) holding the saves. */
    public static final String SAVES_DIR = "saves";

    private volatile Activity activity;
    private volatile GameView view;
    private final File gameDir;
    private final File savesDir;
    private final int width;
    private final AudioEngine audio;
    /** MUSIC SOUND: PC: the game's MIDI music through Gervill, or null (PHONE: Android's MediaPlayer). */
    private final unleashed.android.pcsound.AndroidPcMusic pcMusic;
    private ManifestProperties manifest;
    /** The port's own sound effects (extras), or null when they are off. */
    private volatile SfxPlayer sfx;

    public AndroidHost(Activity activity, GameView view, int width) {
        this.activity = activity;
        this.view = view;
        this.width = width;
        this.gameDir = gameDir(activity);
        this.savesDir = editorTest(activity) ? testSaves(activity) : new File(activity.getFilesDir(), SAVES_DIR);
        this.audio = new AudioEngine(activity.getCacheDir());
        // Extras (docs/EXTRAS.md): hand the EXTRAS screen's switches to the game before it starts
        ExtrasSettings extras = ExtrasSettings.load(activity);
        extras.apply();
        this.sfx = SfxPlayer.startIfWanted(activity, extras);
        this.pcMusic = extras.pcMusicSound ? new unleashed.android.pcsound.AndroidPcMusic(activity.getCacheDir()) : null;
        // Gameplay switch (docs/ADVANCE.md): Advance (default) or Classic
        GameplaySettings.load(activity).apply();
    }

    /** True when the stage editor started this game screen to test-play a stage (its intent's TEST extra). */
    public static boolean editorTest(Activity a) {
        android.content.Intent i = a.getIntent();
        return i != null && i.getBooleanExtra(unleashed.android.launcher.EditorActivity.EXTRA_TEST, false);
    }

    /**
     * A test-play's saves folder (files/editor/testplay/saves), emptied first: the game keeps its save
     * writes in memory while testing (StageOverride.testing), and anything still written lands here,
     * never in the player's own saves.
     */
    public static File testSaves(Activity a) {
        File d = new File(new File(new File(a.getFilesDir(), "editor"), "testplay"), "saves");
        File[] old = d.listFiles();
        if (old != null) for (File f : old) f.delete();
        d.mkdirs();
        return d;
    }

    /** The system recreated the game screen: frames and exit go to the new one. */
    void attach(Activity activity, GameView view) {
        this.activity = activity;
        this.view = view;
    }

    /** The game screen the game draws to now. */
    Activity activity() {
        return activity;
    }

    /** SETTINGS IN GAME: the music volume changed; the playing music takes it. */
    void musicVolumeChanged() {
        audio.volumeChanged();
        if (pcMusic != null) pcMusic.synth.volumeChanged();
    }

    /** SETTINGS IN GAME: the effects volume changed (the effects start if they were on at volume 0). */
    void effectsVolumeChanged(int percent) {
        SfxPlayer s = sfx;
        if (s != null) {
            s.setVolume(percent);
        } else if (unleashed.port.Extras.soundEffects && percent > 0 && activity != null) {
            sfx = SfxPlayer.start(activity, percent);
        }
    }

    boolean isAttachedTo(Activity a) {
        return activity == a;
    }

    /** {@code files/game/}. */
    public static File gameDir(Activity a) {
        return new File(a.getFilesDir(), GAME_DIR);
    }

    /** True if the launcher has put the game's data in place. */
    public static boolean hasGameData(Activity a) {
        File dir = gameDir(a);
        return new File(dir, "META-INF/MANIFEST.MF").isFile() && new File(dir, "0").isFile();
    }

    @Override
    public int screenWidth() {
        return width;
    }

    @Override
    public int screenHeight() {
        return Settings.HEIGHT;
    }

    @Override
    public void presentHud(int[] argb, int w, int h) {
        view.presentHud(argb, w, h); // PORT (HUD layer, docs/ART.md)
    }

    @Override
    public void present(int[] argb, int w, int h) {
        view.present(argb, w, h);
    }

    @Override
    public InputStream openResource(String path) {
        File f = resolve(gameDir, path);
        if (f == null || !f.isFile()) {
            return null;
        }
        try {
            return new BufferedInputStream(new FileInputStream(f), 8192);
        } catch (IOException e) {
            Log.w(TAG, "cannot open " + path, e);
            return null;
        }
    }

    /** The file for jar path {@code path} ("/0", "EN", ...) inside {@code dir}, or null if it would leave it. */
    static File resolve(File dir, String path) {
        if (path == null) {
            return null;
        }
        String p = path.replace('\\', '/');
        while (p.startsWith("/")) {
            p = p.substring(1);
        }
        if (p.isEmpty()) {
            return null;
        }
        for (String part : p.split("/")) {
            if (part.equals("..") || part.equals(".")) {
                return null;
            }
        }
        return new File(dir, p);
    }

    @Override
    public synchronized String appProperty(String key) {
        if (manifest == null) {
            manifest = ManifestProperties.empty();
            File f = new File(gameDir, "META-INF/MANIFEST.MF");
            try (InputStream in = new FileInputStream(f)) {
                manifest = ManifestProperties.read(in);
            } catch (IOException e) {
                Log.w(TAG, "cannot read the game's manifest", e);
            }
        }
        return manifest.get(key);
    }

    @Override
    public File storageDir() {
        if (!savesDir.isDirectory() && !savesDir.mkdirs()) {
            Log.w(TAG, "cannot create " + savesDir);
        }
        return savesDir;
    }

    @Override
    public SoundPlayer createSoundPlayer(byte[] data, String mimeType) {
        boolean midi = data != null && data.length > 4 && data[0] == 'M' && data[1] == 'T' && data[2] == 'h' && data[3] == 'd';
        if (pcMusic != null && midi) {
            return new unleashed.android.pcsound.PcSoundPlayer(pcMusic.synth, data, () -> unleashed.port.Extras.musicVolume);
        }
        return new MidiSoundPlayer(audio, data, mimeType);
    }

    @Override
    public void exit() {
        unleashed.stages.pack.StageOverride.finishTestPlay(); // a test-play's trail complete before the editor reads it
        Activity a = activity;
        a.runOnUiThread(() -> {
            if (a instanceof GameActivity) {
                ((GameActivity) a).onGameExit();
            } else {
                a.finish();
            }
        });
    }

    /** The activity went to the background: silence every sound. */
    void onPause() {
        audio.suspend();
        if (pcMusic != null) pcMusic.suspend();
        if (sfx != null) {
            sfx.pause();
        }
    }

    /** The activity came back. */
    void onResume() {
        audio.resume();
        if (pcMusic != null) pcMusic.resume();
        if (sfx != null) {
            sfx.resume();
        }
    }

    /** The activity is closing: free all sounds. */
    void onDestroy() {
        audio.shutdown();
        if (pcMusic != null) pcMusic.shutdown();
        if (sfx != null) {
            sfx.release();
        }
    }
}
