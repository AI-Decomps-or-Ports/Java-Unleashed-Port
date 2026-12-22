package unleashed.android.launcher;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import java.io.File;
import java.io.InputStream;
import unleashed.launcher.GameFile;
import unleashed.launcher.Launcher;

/**
 * The launcher: choose your own copy of the Java game once, unpack its data into private storage,
 * then play. Styled like the Sonic Advance PC launcher.
 */
public final class LauncherActivity extends Activity implements LauncherView.Actions {
    private static final int PICK_GAME = 1;
    private static final int PICK_HD_ART = 2;
    private LauncherView view;
    private LauncherSounds sounds;
    private UpdateController updater;
    private final LauncherMusic music = new LauncherMusic();
    private boolean resumed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        String version = "?";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            // shown as "?"
        }
        view = new LauncherView(this, this, new File(getFilesDir(), "game"), version);
        setContentView(view);
        view.requestFocus();
        sounds = new LauncherSounds(this);
        updater = new UpdateController(this, view);
        updater.start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (view != null) view.reloadGameSettings(); // SETTINGS IN GAME: the game may have changed some
        if (updater != null) updater.resume();
        musicChanged();
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        if (updater != null) updater.pause();
        music.pause();
    }

    @Override
    protected void onDestroy() {
        if (updater != null) updater.destroy();
        music.release();
        if (sounds != null) sounds.release();
        super.onDestroy();
    }

    @Override
    public void uiSound(int sound) {
        if (sounds != null) sounds.play(sound, unleashed.android.ExtrasSettings.load(this).sfxVolume);
    }

    @Override
    public void musicChanged() {
        File game = new File(getFilesDir(), "game");
        boolean on = getSharedPreferences("launcher", MODE_PRIVATE).getBoolean("music", true);
        if (!GameFile.installed(game)) {
            music.release();
            LauncherMusic.forget(getCacheDir());
        } else if (on && resumed) {
            // extras: the chosen launcher track and the music volume
            unleashed.android.ExtrasSettings x = unleashed.android.ExtrasSettings.load(this);
            music.start(game, getCacheDir(), x.launcherTrack, true, 0.6f * x.musicVolume / 100f, x.pcMusicSound);
        } else {
            music.pause();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    @SuppressWarnings("deprecation")
    private void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        // the launcher view handles Back itself (dialogs, screens); this only runs if it didn't
        view.ui.back = true;
        view.invalidate();
    }

    // ---- LauncherView.Actions ----

    @Override public void checkForUpdates() { updater.check(true); }
    @Override public void downloadUpdate() { updater.download(); }
    @Override public void installUpdate() { updater.install(); }
    @Override public void cancelUpdate() { updater.cancel(); }
    @Override public void automaticUpdatesChanged(boolean enabled) { updater.automaticChanged(enabled); }

    @Override
    public void chooseGameFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*"); // .jar files often have no proper type
        try {
            startActivityForResult(i, PICK_GAME);
        } catch (RuntimeException e) {
            view.error("NO FILE PICKER", "This phone has no app for choosing files.");
        }
    }

    @Override
    public void chooseHdArtJar() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, PICK_HD_ART);
        } catch (RuntimeException e) {
            view.error("NO FILE PICKER", "This phone has no app for choosing files.");
        }
    }

    @Override
    public void play() {
        music.pause();
        try {
            startActivity(new Intent().setClassName(this, "unleashed.android.GameActivity"));
        } catch (RuntimeException e) {
            view.error("COULDN'T START THE GAME", String.valueOf(e.getMessage()));
        }
    }

    @Override
    public void playTrack(int track) {
        File game = new File(getFilesDir(), "game");
        if (track == Launcher.TRACK_SILENCE) {
            music.release();
            return;
        }
        if (track < 0 || !GameFile.installed(game)) {
            music.release();
            musicChanged();
            return;
        }
        unleashed.android.ExtrasSettings x = unleashed.android.ExtrasSettings.load(this);
        float vol = Math.max(0.15f, 0.8f * x.musicVolume / 100f);
        music.start(game, getCacheDir(), track, unleashed.android.ExtrasSettings.isMusic(track), vol, x.pcMusicSound);
    }

    @Override
    public int playingTrack() {
        return music.isPlaying() ? music.track() : -1;
    }

    @Override
    public void openEditor() {
        try {
            startActivity(new Intent(this, EditorActivity.class));
        } catch (RuntimeException e) {
            view.error("COULDN'T OPEN THE STAGE EDITOR", String.valueOf(e.getMessage()));
        }
    }

    @Override
    public void editTouchLayout() {
        editTouchLayout(false);
    }

    @Override
    public void editTouchLayout(boolean werehog) {
        try {
            startActivity(unleashed.android.touch.TouchLayoutEditorActivity.intent(this, werehog));
        } catch (RuntimeException e) {
            view.error("COULDN'T OPEN THE EDITOR", String.valueOf(e.getMessage()));
        }
    }

    @Override
    public boolean openBugReport(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public boolean copyBugReport(String report) {
        try {
            ClipboardManager clipboard = getSystemService(ClipboardManager.class);
            if (clipboard == null) return false;
            clipboard.setPrimaryClip(ClipData.newPlainText("Bug report", report));
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public void quit() {
        finish();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == UpdateController.INSTALL_REQUEST) {
            if (updater != null) updater.installerResult(resultCode);
            return;
        }
        if (requestCode == PICK_HD_ART && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final Uri hd = data.getData();
            view.toast("CHECKING THE 240x320 JAR...");
            new Thread(() -> {
                String why;
                try (InputStream in = getContentResolver().openInputStream(hd)) {
                    why = in == null ? "Couldn't open the file." : unleashed.android.ArtSettings.install(this, in);
                } catch (Exception e) {
                    why = "Couldn't read the file: " + e.getMessage();
                }
                final String result = why;
                runOnUiThread(() -> view.hdArtJarChosen(result));
            }, "check-240x320").start();
            return;
        }
        if (requestCode != PICK_GAME || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        final String name = displayName(uri);
        new Thread(() -> {
            GameFile.Check c;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                c = in == null ? GameFile.check(new java.io.ByteArrayInputStream(new byte[0])) : GameFile.check(in);
            } catch (Exception e) {
                c = GameFile.check(new java.io.ByteArrayInputStream(new byte[0]));
            }
            final GameFile.Check checked = c;
            runOnUiThread(() -> view.fileChosen(name, checked));
        }, "check").start();
    }

    private String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (RuntimeException ignored) {
            // fall back to the last part of the address
        }
        String s = uri.getLastPathSegment();
        return s == null ? "game.jar" : s;
    }
}
