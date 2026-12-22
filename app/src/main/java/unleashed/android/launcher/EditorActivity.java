package unleashed.android.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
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
import unleashed.editor.JavaStages;
import unleashed.editor.StageDoc;

/**
 * The phone stage editor (EditorView) as its own screen: the Java port's own stages, read from the
 * player's game file ({@code files/game}) and, for Mazuri act 1 and Chun-Nan act 3, their 240x320 jar.
 * An edited stage is the player's own file in the app's storage, never written into a jar:
 * {@code files/stages/NAME.level} (the stage as the game plays it, JavaStages.save) with the editor's
 * document {@code NAME.stage.json} (ids, positions, params) beside it; versions and stamps are in
 * {@code files/editor}. PLAY starts the game
 * on the stage in its own process ({@link #testPlay}), the player's saves untouched.
 */
public final class EditorActivity extends Activity implements EditorView.Host {
    /** The editor's folder under files/: versions, stamps, test-play's throwaway files. */
    static final String EDITOR_DIR = "editor";
    static final String STAGES_DIR = "stages";
    /** A stage as the game plays it, and the editor's document beside it. */
    static final String STAGE_EXT = ".level", DOC_EXT = ".stage.json";
    private static final String PREFS = "editor";

    private EditorView view;
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable autosaver;
    private EditorDuoScreen duo;
    /** When the last test-play was started (ms), 0 if none is out: coming back reads its trail. */
    private long playLaunched;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        File game = unleashed.android.AndroidHost.gameDir(this);
        if (!unleashed.launcher.GameFile.installed(game)) {
            finish();
            return;
        }
        // Everything that reads the game's files, opens the stage and decodes its art runs on a thread of its
        // own while a LOADING screen shows (EditorLoadingView): on a phone it takes seconds, most of all when the
        // system let the editor's process go during a test-play and the editor is made again on the way back,
        // and seconds on this thread are an "isn't responding" (reported on a phone, coming back from the game).
        loading = new EditorLoadingView(this);
        setContentView(loading);
        pendingState = state;
        if (state != null) playLaunched = state.getLong("ed.playLaunched", 0);
        final android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        final int screenW = Math.max(dm.widthPixels, dm.heightPixels), screenH = Math.min(dm.widthPixels, dm.heightPixels);
        Thread t = new Thread(() -> {
            loadThread = Thread.currentThread();
            Loaded l;
            try {
                java.util.concurrent.CountDownLatch gate = loadGate;
                if (gate != null) gate.await(60, java.util.concurrent.TimeUnit.SECONDS);
                l = load(game, state, screenW, screenH);
            } catch (Exception | LinkageError e) { // InterruptedException too: the screen closes
                android.util.Log.w("UnleashedEditor", "the editor couldn't open", e);
                l = null;
            }
            final Loaded done = l;
            handler.post(() -> loaded(done));
        }, "editor-load");
        t.setPriority(Thread.NORM_PRIORITY);
        t.start();
    }

    /** What the loading thread hands the screen: the stage and how it came. */
    private static final class Loaded {
        StageDoc doc;
        String name;
        boolean restored, dirty;
        /** The stage built from doc (what the parts do, drawn over the stage), or null. */
        unleashed.advance.stage.Stage built;
    }

    /** Test hook: the thread that read the game's files and opened the stage (never the UI thread). */
    static volatile Thread loadThread;
    /** Test hook: when set, the loading thread waits for it (so a test sees the LOADING screen and times the UI thread alone). */
    static volatile java.util.concurrent.CountDownLatch loadGate;
    /** The LOADING screen until the editor is ready, then null. */
    private EditorLoadingView loading;
    /** The state the screen was made again with, until the editor has it. */
    private Bundle pendingState;

    /** Loading thread: the game's files, the stage, and the art the first frames need (decoded here, not on the UI thread). */
    private Loaded load(File game, Bundle state, int screenW, int screenH) throws Exception {
        GameData.installFolder(game);
        // the player's 240x320 jar (added for ART): Mazuri act 1 and Chun-Nan act 3 open in the editor too
        File hd = unleashed.android.ArtSettings.jar(this);
        GameData.installAlternate(null);
        if (hd.isFile()) {
            try {
                GameData.installAlternatePath(hd);
            } catch (Exception e) {
                GameData.installAlternate(null); // unreadable: only the 176x220 stages then
            }
        }
        JavaStages.install(null); // the built-in reader / writer, on the files just installed
        unleashed.android.ArtSettings.load(this).apply(this); // the editor shows the chosen art
        Loaded l = new Loaded();
        // the screen made again (the system let it go during a test-play): the stage as it was, unsaved changes too
        if (state != null) {
            String docFile = state.getString("ed.docFile");
            android.content.SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
            String keepLast = p.getString("last", null);
            if (docFile != null) {
                l.doc = open(docFile);
                // reading it isn't choosing it: the last stage stays the one the player opened
                if (keepLast != null) p.edit().putString("last", keepLast).apply();
                else p.edit().remove("last").apply();
                l.name = state.getString("ed.fileName");
            } else if (state.getInt("ed.level", -1) >= 0) {
                try {
                    l.doc = JavaStages.open(state.getInt("ed.level", -1));
                } catch (RuntimeException e) {
                    l.doc = null;
                }
            }
            l.restored = l.doc != null;
            l.dirty = l.restored && state.getBoolean("ed.dirty");
        }
        // the last stage worked on, or Chun-Nan act 1
        if (l.doc == null) {
            l.name = getSharedPreferences(PREFS, MODE_PRIVATE).getString("last", null);
            if (l.name != null) l.doc = open(l.name);
        }
        if (l.doc == null) {
            l.name = null;
            l.doc = JavaStages.open(JavaStages.LEVELS[0]);
        }
        warm(l.doc, l.restored ? state.getFloatArray("ed.view") : null, screenW, screenH);
        try {
            l.built = unleashed.editor.DocBuilder.build(l.doc); // the first frame's marks need it: built here, not there
        } catch (RuntimeException e) {
            l.built = null; // the view builds it when it needs it
        }
        return l;
    }

    /**
     * Loading thread: decodes the art the first frames draw (the stage's tiles, the parts' sprites, the
     * background, the stamps, the map) into the editor core's own caches, by drawing the pieces the view
     * will show into a renderer of its own (thrown away). The UI thread then only puts pictures together.
     * At most {@link #WARM_MS}; whatever is left is drawn progressively by the view.
     */
    static void warm(StageDoc doc, float[] savedView, int screenW, int screenH) {
        long until = System.currentTimeMillis() + WARM_MS;
        try {
            unleashed.editor.Stamps.builtIns(doc.tileset);
            unleashed.editor.Backdrop.of(doc);
            unleashed.editor.Minimap.of(doc);
            int s = unleashed.editor.ChunkRenderer.SIZE;
            int sw = doc.widthTiles() * doc.tile, sh = doc.heightTiles() * doc.tile;
            float zoom = savedView != null && savedView.length >= 3 && savedView[2] > 0 ? savedView[2] : 1;
            float x0 = savedView != null ? savedView[0] : 0, y0 = savedView != null ? savedView[1] : 0;
            if (savedView == null) {
                java.util.List<Object[]> st = doc.starts();
                if (!st.isEmpty()) {
                    unleashed.editor.Section sec = (unleashed.editor.Section) st.get(0)[0];
                    unleashed.editor.DocObject o = (unleashed.editor.DocObject) st.get(0)[1];
                    x0 = sec.px() + o.x - screenW / 2f;
                }
                y0 = 0;
            }
            int cx0 = Math.max(0, (int) Math.floor(x0 / s)), cy0 = Math.max(0, (int) Math.floor(y0 / s));
            int cx1 = Math.min((sw - 1) / s, (int) Math.floor((x0 + screenW / zoom) / s));
            int cy1 = Math.min((sh - 1) / s, (int) Math.floor((y0 + screenH / zoom) / s));
            unleashed.editor.ChunkRenderer r = new unleashed.editor.ChunkRenderer(16);
            r.backdrop = true;
            for (int cy = cy0; cy <= cy1; cy++) {
                for (int cx = cx0; cx <= cx1; cx++) {
                    if (System.currentTimeMillis() > until) return;
                    r.piece(doc, unleashed.editor.ChunkRenderer.PICTURE, cx, cy, null);
                }
            }
        } catch (RuntimeException e) {
            // only a head start: the view draws whatever is missing
        }
    }

    /** The art warm-up's limit on the loading thread (ms). */
    static final long WARM_MS = 6000;

    /** UI thread: the loading thread is done; the editor takes the screen (or, if the stage couldn't open, the screen closes). */
    private void loaded(Loaded l) {
        if (isFinishing() || isDestroyed()) return;
        if (l == null) {
            finish();
            return;
        }
        final Bundle state = pendingState;
        pendingState = null;
        loading = null;
        view = new EditorView(this, this, l.doc);
        view.built.offer(l.built, view.editor);
        view.fileName = l.name;
        if (l.dirty) view.savedVersion = -1;
        setContentView(view);
        view.requestFocus();
        if (l.restored) view.post(() -> view.restoreState(state));
        else view.post(view::fit);
        // a version every three minutes while something changed
        autosaver = new Runnable() {
            int last = -1;

            @Override
            public void run() {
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
        if (resumed) backFromPlayIfOut();
    }

    /** Between onResume and onPause. */
    private boolean resumed;

    /**
     * Back from a test-play (onResume, or when the editor has just been made again): the trail is read on a
     * thread of its own (a long run's file is big), then drawn; the stage, its art and the view stay as they were.
     */
    private void backFromPlayIfOut() {
        if (playLaunched == 0 || view == null) return;
        final long since = playLaunched;
        final int level = JavaStages.levelOf(view.editor.doc());
        final File dir = testPlayDir(this);
        playLaunched = 0;
        new Thread(() -> {
            unleashed.editor.TestPlayTrailFile.Trail t = null;
            try {
                t = unleashed.editor.TestPlayTrailFile.read(dir, level, since);
            } catch (RuntimeException e) {
                // no trail
            }
            final unleashed.editor.TestPlayTrailFile.Trail trail = t;
            handler.post(() -> {
                if (view != null && !isDestroyed()) view.backFromPlay(trail);
            });
        }, "editor-trail").start();
    }

    /** Test hook: the editor once the loading thread is done, else null. */
    EditorView editorView() {
        return view;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (autosaver != null) handler.removeCallbacks(autosaver);
        if (duo != null) duo.stop();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (view == null) {
            // still loading: what it was made with, so nothing is lost if it goes again
            if (pendingState != null) out.putAll(pendingState);
            out.putLong("ed.playLaunched", playLaunched);
            return;
        }
        boolean dirty = view.editor.version() != view.savedVersion;
        // onPause has written unsaved work to the open file (or autosave.stage.json)
        if (view.fileName != null || dirty) out.putString("ed.docFile", view.fileName != null ? view.fileName : "autosave" + DOC_EXT);
        else out.putInt("ed.level", JavaStages.levelOf(view.editor.doc()));
        out.putString("ed.fileName", view.fileName);
        out.putBoolean("ed.dirty", dirty);
        out.putLong("ed.playLaunched", playLaunched);
        view.saveState(out);
    }

    static File editorDir(Context c) {
        File d = new File(c.getFilesDir(), EDITOR_DIR);
        d.mkdirs();
        return d;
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
        if (view != null) view.back();
    }

    /**
     * Keys and sticks that reach the activity from elsewhere (the Duo's bottom screen hands them on): to
     * the editor, which has the focus on this screen.
     */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (view != null && !view.hasFocus()) view.requestFocus();
        return super.dispatchKeyEvent(event);
    }

    // ---- SHAKE: tidies the parts in view (BUILD; Mario Maker's shake)
    private android.hardware.SensorManager sensors;
    private long lastShake, shakeStart;
    private int shakes;
    private final android.hardware.SensorEventListener shake = new android.hardware.SensorEventListener() {
        @Override
        public void onSensorChanged(android.hardware.SensorEvent ev) {
            float x = ev.values[0], y = ev.values[1], z = ev.values[2];
            double g = Math.sqrt(x * x + y * y + z * z) / android.hardware.SensorManager.GRAVITY_EARTH;
            long now = android.os.SystemClock.uptimeMillis();
            if (g < 2.4) return;
            if (now - lastShake < 120) return; // one peak
            if (now - shakeStart > 900) {
                shakeStart = now;
                shakes = 0;
            }
            lastShake = now;
            // three strong peaks within 0.9 s: a real shake, not a bump
            if (++shakes >= 3 && view != null && view.view == unleashed.editor.EditorViews.View.BUILD) {
                shakes = 0;
                view.tidyInView();
            }
        }

        @Override
        public void onAccuracyChanged(android.hardware.Sensor sensor, int accuracy) {}
    };

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        // back from a test-play: where Sonic went, died and whether he reached the goal (only this run's), read
        // off the UI thread; while the editor is still loading, it does this once it is ready
        backFromPlayIfOut();
        sensors = (android.hardware.SensorManager) getSystemService(SENSOR_SERVICE);
        android.hardware.Sensor a = sensors == null ? null : sensors.getDefaultSensor(android.hardware.Sensor.TYPE_ACCELEROMETER);
        if (a != null) sensors.registerListener(shake, a, android.hardware.SensorManager.SENSOR_DELAY_UI);
    }

    @Override
    protected void onPause() {
        resumed = false;
        if (sensors != null) sensors.unregisterListener(shake);
        super.onPause();
        // keep the work: a version, and an autosave of the open file (or autosave.stage.json)
        if (view != null && view.editor.version() != view.savedVersion) {
            view.keepVersion();
            writeFiles(view.editor.doc(), view.fileName != null ? view.fileName : "autosave" + DOC_EXT);
        }
    }

    // ---- EditorView.Host

    @Override
    public void close() {
        finish();
    }

    /** The stage's base name: "NAME" of NAME.stage.json or NAME.level. */
    static String base(String docName) {
        if (docName.endsWith(DOC_EXT)) return docName.substring(0, docName.length() - DOC_EXT.length());
        if (docName.endsWith(STAGE_EXT)) return docName.substring(0, docName.length() - STAGE_EXT.length());
        return docName;
    }

    @Override
    public String save(StageDoc doc, String name) {
        if (name == null) {
            String b = (doc.name == null ? "stage" : doc.name).replaceAll("[^A-Za-z0-9]+", "-").toLowerCase(Locale.ROOT);
            name = b + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(new Date()) + DOC_EXT;
        }
        String why = writeFiles(doc, name);
        if (why != null) {
            view.toast("COULDN'T SAVE: " + why);
            return null;
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("last", name).apply();
        return name;
    }

    /** Writes the document and the stage the game plays beside it; null, or what went wrong. */
    private String writeFiles(StageDoc doc, String name) {
        File dir = stagesDir(this);
        try {
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            DocFormat.write(doc, b);
            writeAtomically(new File(dir, name), b.toByteArray());
        } catch (Exception e) {
            return e.getMessage();
        }
        try {
            // the stage as the game plays it (a document whose level is unknown keeps only its notes)
            if (JavaStages.levelOf(doc) >= 0) writeAtomically(new File(dir, base(name) + STAGE_EXT), JavaStages.save(doc));
        } catch (Exception e) {
            return "THE STAGE FOR THE GAME: " + e.getMessage();
        }
        return null;
    }

    /** A whole file (java.nio.file.Files needs Android 8; the app runs from Android 7). */
    public static byte[] readFile(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream((int) Math.max(0, Math.min(f.length(), 1 << 26)));
            byte[] buf = new byte[65536];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    /** Writes via a temporary file, so a stopped write never leaves half a file. */
    static void writeAtomically(File f, byte[] data) throws IOException {
        File tmp = new File(f.getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
        }
        if (!tmp.renameTo(f)) {
            f.delete();
            if (!tmp.renameTo(f)) throw new IOException("can't write " + f.getName());
        }
    }

    @Override
    public List<String> files() {
        // the documents, and stage files without one (a .level copied in by hand)
        File dir = stagesDir(this);
        File[] fs = dir.listFiles((d, n) -> n.endsWith(DOC_EXT)
                || n.endsWith(STAGE_EXT) && !new File(d, n.substring(0, n.length() - STAGE_EXT.length()) + DOC_EXT).isFile());
        List<String> out = new ArrayList<>();
        if (fs == null) return out;
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File f : fs) out.add(f.getName());
        return out;
    }

    @Override
    public StageDoc open(String name) {
        File f = new File(stagesDir(this), name);
        try (InputStream in = new FileInputStream(f)) {
            StageDoc d;
            if (name.endsWith(STAGE_EXT)) {
                // a stage file alone: read as the game reads it; it is saved with a document from now on
                d = JavaStages.read(readFile(f));
                name = base(name) + DOC_EXT;
            } else {
                d = DocFormat.read(in);
            }
            if (d.javaLevel < 0) d.javaLevel = JavaStages.levelOf(d);
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("last", name).apply();
            return d;
        } catch (Exception e) {
            keepBuild();
            if (view != null) view.toast("COULDN'T OPEN: " + e.getMessage());
            return null;
        }
    }

    /** Reading a file may have switched to the other build's files: back to the open stage's. */
    private void keepBuild() {
        try {
            if (view != null) StageDoc.use(view.editor.doc().variant);
        } catch (RuntimeException e) {
            // nothing to go back to
        }
    }

    // ---- test-play in the Java port

    /** The intent extras the game screen reads for a test-play (GameActivity). */
    public static final String EXTRA_LEVEL = "unleashed.editor.LEVEL", EXTRA_STAGE = "unleashed.editor.STAGE",
            EXTRA_TEST = "unleashed.editor.TEST";

    /** Test-play's throwaway folder: the stage played, and the saves the game keeps while testing. */
    static File testPlayDir(Context c) {
        File d = new File(editorDir(c), "testplay");
        d.mkdirs();
        return d;
    }

    @Override
    public String testPlay(StageDoc doc, int[] start) {
        int level = JavaStages.levelOf(doc);
        if (level < 0) return "THIS STAGE ISN'T ONE OF THE GAME'S: OPEN ONE WITH FILE > NEW FROM ORIGINAL";
        if (JavaStages.isMobile(level) && !unleashed.android.ArtSettings.load(this).mobile) {
            return "MAZURI AND CHUN-NAN 3 PLAY WITH ART: MOBILE JAVA (LAUNCHER OPTIONS)";
        }
        byte[] file;
        try {
            file = TestPlayFile.of(doc, start);
        } catch (Exception e) {
            keepBuild();
            return "COULDN'T MAKE THE STAGE: " + e.getMessage();
        }
        keepBuild();
        File f = new File(testPlayDir(this), "testplay" + STAGE_EXT);
        try {
            writeAtomically(f, file);
        } catch (IOException e) {
            return "COULDN'T WRITE THE STAGE: " + e.getMessage();
        }
        Intent i = new Intent().setClassName(this, "unleashed.android.GameActivity")
                .putExtra(EXTRA_LEVEL, level)
                .putExtra(EXTRA_STAGE, f.getAbsolutePath())
                .putExtra(EXTRA_TEST, true);
        try {
            // the last run's trail goes first: what comes back is this run's
            unleashed.editor.TestPlayTrailFile.clear(testPlayDir(this));
            playLaunched = System.currentTimeMillis();
            startActivity(i);
        } catch (RuntimeException e) {
            playLaunched = 0;
            return "COULDN'T START THE GAME";
        }
        return null;
    }

    @Override
    public void clearTrail() {
        unleashed.editor.TestPlayTrailFile.clear(testPlayDir(this));
    }

    @Override
    public String pref(String key, String otherwise) {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getString("pref." + key, otherwise);
    }

    @Override
    public void setPref(String key, String value) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("pref." + key, value).apply();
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
        return editorDir(this);
    }

    @Override
    public boolean firstRun() {
        android.content.SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        // "tourOffered" (not the old "helpSeen"): a player who had the editor before gets the new tour once too
        boolean first = !p.getBoolean("tourOffered", false);
        if (first) p.edit().putBoolean("tourOffered", true).putBoolean("helpSeen", true).apply();
        return first;
    }

    /** A short tick (no vibrate permission: the view's haptic feedback), unless VIBRATE is off in the options. */
    @Override
    public void vibrate() {
        if (view == null || !getSharedPreferences("input", MODE_PRIVATE).getBoolean("vibrate", true)) return;
        view.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
    }
}
