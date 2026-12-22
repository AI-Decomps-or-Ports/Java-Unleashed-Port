package unleashed.android.launcher;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import unleashed.port.ChipSfx;

/**
 * The launcher's menu sounds (LAUNCHER SOUND): the port's own chip sounds ({@link ChipSfx#renderMenu}), made and
 * loaded on a thread of their own when the launcher opens, played over the music with a {@link SoundPool}.
 */
final class LauncherSounds {
    private final SoundPool pool;
    private final int[] ids = new int[ChipSfx.MENU_COUNT];
    private final boolean[] ready = new boolean[ChipSfx.MENU_COUNT];
    private boolean released;

    LauncherSounds(Context c) {
        SoundPool p = null;
        try {
            p = new SoundPool.Builder().setMaxStreams(3).setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
            p.setOnLoadCompleteListener((q, id, status) -> {
                synchronized (this) {
                    for (int i = 0; i < ids.length; i++) if (ids[i] == id && status == 0) ready[i] = true;
                }
            });
            File dir = new File(c.getCacheDir(), "sfx");
            Thread t = new Thread(() -> load(dir), "menu-sounds");
            t.setDaemon(true);
            t.start();
        } catch (RuntimeException e) {
            Log.w("LauncherSounds", "no menu sounds", e);
        }
        pool = p;
    }

    private void load(File dir) {
        dir.mkdirs();
        for (int i = 0; i < ids.length; i++) {
            try {
                File f = new File(dir, "menu" + i + ".wav");
                try (FileOutputStream o = new FileOutputStream(f)) {
                    o.write(ChipSfx.toWav(ChipSfx.renderMenu(i)));
                }
                synchronized (this) {
                    if (released || pool == null) return;
                    ids[i] = pool.load(f.getPath(), 1);
                }
            } catch (IOException | RuntimeException e) {
                Log.w("LauncherSounds", "menu sound " + i + " not loaded", e);
            }
        }
    }

    /** Plays menu sound {@code sound} (Ui.SND_*) at {@code volumePercent} (EFFECTS VOLUME); nothing until it is loaded. */
    synchronized void play(int sound, int volumePercent) {
        if (pool == null || released || sound < 0 || sound >= ids.length || !ready[sound]) return;
        float v = Math.max(0, Math.min(100, volumePercent)) / 100f * 0.7f;
        if (v > 0) pool.play(ids[sound], v, v, 1, 0, 1f);
    }

    synchronized void release() {
        released = true;
        if (pool != null) pool.release();
    }
}
