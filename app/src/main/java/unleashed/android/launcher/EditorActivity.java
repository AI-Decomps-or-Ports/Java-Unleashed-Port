package unleashed.android.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import unleashed.advance.stage.GameData;
import unleashed.editor.DocFormat;
import unleashed.editor.StageDoc;

/**
 * The phone stage editor (EditorView) as its own screen, opened from the launcher's main menu.
 * Reads the game's pictures from the unpacked game files ({@code files/game}), keeps stages in
 * {@code files/stages/*.stage.json} and shares them through the Android share sheet
 * ({@link unleashed.android.StageFileProvider}) so they can go to a PC for the Redux build.
 */
public final class EditorActivity extends Activity implements EditorView.Host {
    private static final int IMPORT = 2;
    static final String STAGES_DIR = "stages";
    private EditorView view;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        File game = new File(getFilesDir(), "game");
        if (!GameFile.installed(game)) {
            finish();
            return;
        }
        try {
            GameData.installFolder(game);
        } catch (Exception e) {
            finish();
            return;
        }
        // the last stage worked on, or Chun-Nan ACT 1
        StageDoc doc = null;
        String name = getSharedPreferences("editor", MODE_PRIVATE).getString("last", null);
        if (name != null) doc = open(name);
        if (doc == null) {
            name = null;
            doc = StageDoc.fromOriginal(0);
        }
        view = new EditorView(this, this, doc);
        view.fileName = name;
        setContentView(view);
        view.requestFocus();
        view.post(view::fit);
        // a version every three minutes while something changed
        autosaver = new Runnable() {
            int last = -1;
            @Override public void run() {
                if (view.editor.version() != last && view.editor.version() != view.savedVersion) {
                    view.keepVersion();
                    last = view.editor.version();
                }
                handler.postDelayed(this, 180_000);
            }
        };
        handler.postDelayed(autosaver, 180_000);
        duo = new EditorDuoScreen(this, view);
        duo.start();
    }

    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable autosaver;
    private EditorDuoScreen duo;

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (autosaver != null) handler.removeCallbacks(autosaver);
        if (duo != null) duo.stop();
    }

    static File stagesDir(Context c) {
        File d = new File(c.getFilesDir(), STAGES_DIR);
        d.mkdirs();
        return d;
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
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        view.back();
    }

    @Override
    protected void onPause() {
        super.onPause();
        // keep the work: an autosave next to the named files
        if (view != null && view.editor.version() != view.savedVersion) {
            view.keepVersion();
            save(view.editor.doc(), view.fileName != null ? view.fileName : "autosave.stage.json");
        }
    }

    // ---- EditorView.Host

    @Override
    public void close() {
        finish();
    }

    @Override
    public String save(StageDoc doc, String name) {
        if (name == null) {
            String base = doc.name.replaceAll("[^A-Za-z0-9]+", "-").toLowerCase(Locale.ROOT);
            name = base + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + ".stage.json";
        }
        File f = new File(stagesDir(this), name);
        File tmp = new File(f.getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            DocFormat.write(doc, out);
        } catch (Exception e) {
            view.toast("COULDN'T SAVE: " + e.getMessage());
            return null;
        }
        if (!tmp.renameTo(f)) {
            f.delete();
            if (!tmp.renameTo(f)) return null;
        }
        getSharedPreferences("editor", MODE_PRIVATE).edit().putString("last", name).apply();
        return name;
    }

    @Override
    public List<String> files() {
        File[] fs = stagesDir(this).listFiles((d, n) -> n.endsWith(".stage.json"));
        List<String> out = new ArrayList<>();
        if (fs == null) return out;
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File f : fs) out.add(f.getName());
        return out;
    }

    @Override
    public StageDoc open(String name) {
        try (InputStream in = new FileInputStream(new File(stagesDir(this), name))) {
            StageDoc d = DocFormat.read(in);
            getSharedPreferences("editor", MODE_PRIVATE).edit().putString("last", name).apply();
            return d;
        } catch (Exception e) {
            if (view != null) view.toast("COULDN'T OPEN: " + e.getMessage());
            return null;
        }
    }

    @Override
    public void share(String name) {
        Uri uri = unleashed.android.StageFileProvider.uri(this, name);
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("application/json");
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.putExtra(Intent.EXTRA_SUBJECT, name);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(send, "Share " + name));
        } catch (RuntimeException e) {
            view.toast("NO APP TO SHARE WITH");
        }
    }

    @Override
    public void importFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try {
            startActivityForResult(i, IMPORT);
        } catch (RuntimeException e) {
            view.toast("NO FILE PICKER");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != IMPORT || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try (InputStream in = getContentResolver().openInputStream(data.getData())) {
            StageDoc d = DocFormat.read(in);
            String name = save(d, null);
            view.openDoc(d, name);
        } catch (Exception e) {
            view.toast("NOT A STAGE FILE: " + e.getMessage());
        }
    }

    @Override
    public void askText(String title, String value, java.util.function.Consumer<String> done) {
        final android.widget.EditText in = new android.widget.EditText(this);
        in.setSingleLine(true);
        in.setText(value);
        in.setSelection(in.getText().length());
        new android.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setView(in)
                .setPositiveButton("OK", (d, w) -> done.accept(in.getText().toString()))
                .setNegativeButton("CANCEL", (d, w) -> done.accept(null))
                .setOnCancelListener(d -> done.accept(null))
                .show();
    }

    @Override
    public File editorDir() {
        File d = new File(getFilesDir(), "editor");
        d.mkdirs();
        return d;
    }

    @Override
    public boolean firstRun() {
        android.content.SharedPreferences p = getSharedPreferences("editor", MODE_PRIVATE);
        boolean first = !p.getBoolean("helpSeen", false);
        if (first) p.edit().putBoolean("helpSeen", true).apply();
        return first;
    }

    /** A short tick (no vibrate permission: the view's haptic feedback), unless VIBRATE is off in the options. */
    @Override
    public void vibrate() {
        if (view == null || !getSharedPreferences("input", MODE_PRIVATE).getBoolean("vibrate", true)) return;
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
    }
}
