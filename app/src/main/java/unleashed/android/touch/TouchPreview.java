package unleashed.android.touch;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import unleashed.android.Settings;
import unleashed.android.Viewport;

/**
 * OPTIONS > TOUCH's preview of a touch layout (docs/KEYS.md, "Touch layouts"): a screen of the device's shape in a
 * plain phone frame, in the game picture's place a still of a stage drawn at runtime from the player's
 * own game files (Chun-Nan act 1 for the day layout, Chun-Nan act 2 for the Werehog's;
 * unleashed.editor.StageStill; plain sky and ground bands until it is ready or without the files), and
 * the touch buttons where that layout keeps them, at their true size for that screen, in
 * the chosen style and opacity, read from the settings every time it is drawn (so a change of STYLE or
 * OPACITY, or a saved edit, shows at once). The launcher draws it at the screen's own resolution, by the
 * same painter as the real buttons (whole pixels for CLASSIC, its shapes for ROUND).
 */
public final class TouchPreview {
    private final Context context;
    private final TouchPainter painter;
    private final Paint fill = new Paint();
    private final RectF r = new RectF();
    private int lastW, lastH;
    /** The stage stills (day, Werehog), the game width each was drawn for, and which are being drawn. */
    private final Bitmap[] stills = new Bitmap[2];
    private final int[] stillWidth = new int[2];
    private final boolean[] drawing = new boolean[2], failed = new boolean[2];
    private final Paint sharp = new Paint();
    /** Tests: draw the stills at once on the caller's thread. */
    static boolean drawStillsNow;

    /** What the last {@link #draw} showed, for tests: the buttons' places on the preview screen. */
    TouchLayout.Bounds[] lastBounds = new TouchLayout.Bounds[0];
    boolean lastRound;
    int lastAlpha;
    /** The last {@link #draw} showed the buttons' faces (BUTTON PROMPTS: YOUR CONTROLS). */
    boolean lastFaces;

    public TouchPreview(Context context) {
        this.context = context;
        painter = new TouchPainter(new TouchArt(TouchArt.loadFont(context)));
        fill.setAntiAlias(false);
        sharp.setFilterBitmap(false);
        sharp.setAntiAlias(false);
    }

    /**
     * The stage still for a {@code gameW} x 220 game picture, drawn in the background the first time
     * (null until it's ready, and without the game files).
     */
    private Bitmap still(final boolean werehog, final int gameW) {
        final int i = werehog ? 1 : 0;
        synchronized (stills) {
            if (stills[i] != null && stillWidth[i] == gameW) return stills[i];
            if (drawing[i] || failed[i] && stillWidth[i] == gameW) return stills[i];
            drawing[i] = true;
            stillWidth[i] = gameW;
        }
        Runnable job = () -> {
            Bitmap b = null;
            try {
                java.io.File game = new java.io.File(context.getFilesDir(), unleashed.android.AndroidHost.GAME_DIR);
                if (!unleashed.advance.stage.GameData.available() && unleashed.launcher.GameFile.installed(game)) {
                    unleashed.advance.stage.GameData.installFolder(game);
                }
                int[] px = unleashed.editor.StageStill.render(werehog ? unleashed.editor.StageStill.WEREHOG_LEVEL
                        : unleashed.editor.StageStill.DAY_LEVEL, gameW, Settings.HEIGHT);
                if (px != null) b = Bitmap.createBitmap(px, gameW, Settings.HEIGHT, Bitmap.Config.ARGB_8888);
            } catch (Exception | LinkageError e) {
                b = null;
            }
            synchronized (stills) {
                stills[i] = b;
                failed[i] = b == null;
                drawing[i] = false;
            }
        };
        if (drawStillsNow) {
            job.run();
        } else {
            Thread t = new Thread(job, "touch-preview-still");
            t.setDaemon(true);
            t.start();
        }
        synchronized (stills) {
            return stills[i];
        }
    }

    /**
     * Draws layout {@code werehog} (or the day stages') in the box {@code x, y, w, h} (canvas pixels) for
     * a game screen {@code screenW} x {@code screenH} pixels.
     */
    public void draw(Canvas c, float x, float y, float w, float h, int screenW, int screenH, boolean werehog) {
        if (screenW <= 0 || screenH <= 0 || w < 8 || h < 8) return;
        Settings s = Settings.load(context);
        float aspect = screenW / (float) screenH;
        int bezel = Math.max(2, Math.round(Math.min(w, h) * 0.03f));
        int pw = (int) Math.floor(Math.min(w - 2 * bezel, (h - 2 * bezel) * aspect));
        int ph = Math.round(pw / aspect);
        if (pw < 4 || ph < 4) return;
        // as large as the box allows, at the top of it, centred across
        int left = Math.round(x + (w - pw) / 2f), top = Math.round(y + bezel + 1);
        // the phone: a dark frame with a navy outline, the screen black
        fill.setColor(0xFF010333);
        r.set(left - bezel - 1, top - bezel - 1, left + pw + bezel + 1, top + ph + bezel + 1);
        c.drawRoundRect(r, bezel + 1, bezel + 1, fill);
        fill.setColor(0xFF2A3040);
        r.set(left - bezel, top - bezel, left + pw + bezel, top + ph + bezel);
        c.drawRoundRect(r, bezel, bezel, fill);
        fill.setColor(0xFF000000);
        c.drawRect(left, top, left + pw, top + ph, fill);

        // the game picture's place: a still of the stage from the player's game, else plain bands
        Viewport vp = Viewport.fit(screenW, screenH, s.width, Settings.HEIGHT, !s.smooth && s.integerScale);
        float k = pw / (float) screenW;
        int gl = left + Math.round(vp.left * k), gt = top + Math.round(vp.top * k);
        int gw = Math.round(vp.width * k), gh = Math.round(vp.height * k);
        Bitmap still = still(werehog, s.width);
        lastStill = still != null;
        if (still != null) {
            c.drawBitmap(still, null, new android.graphics.Rect(gl, gt, gl + gw, gt + gh), sharp);
        } else {
            drawBands(c, gl, gt, gw, gh);
        }

        drawButtons(c, s, vp, k, left, top, pw, ph, gw, gh, screenW, screenH, werehog);
    }

    /** What the last {@link #draw} showed behind the buttons: the stage still (true) or the plain bands. */
    boolean lastStill;

    private void drawBands(Canvas c, int gl, int gt, int gw, int gh) {
        int[] bands = {0xFF2C5FA8, 0xFF3A74C0, 0xFF4C8AD2, 0xFF64A2E0, 0xFF7EB8EA};
        int sky = Math.round(gh * 0.7f);
        for (int i = 0; i < bands.length; i++) {
            fill.setColor(bands[i]);
            c.drawRect(gl, gt + sky * i / bands.length, gl + gw, gt + sky * (i + 1) / bands.length, fill);
        }
        fill.setColor(0xFF4A7A3A);
        c.drawRect(gl, gt + sky, gl + gw, gt + gh, fill);
        fill.setColor(0xFF6A9A4A);
        c.drawRect(gl, gt + sky, gl + gw, gt + sky + Math.max(1, gh / 40), fill);
    }

    private void drawButtons(Canvas c, Settings s, Viewport vp, float k, int left, int top, int pw, int ph, int gw, int gh,
            int screenW, int screenH, boolean werehog) {
        // the buttons
        float density = context.getResources().getDisplayMetrics().density;
        TouchLayout def = TouchLayout.defaults(screenW, screenH, vp, density);
        TouchLayout layout = TouchLayout.parse(TouchLayouts.saved(context, werehog), def);
        if (layout == null) layout = def;
        TouchLayout.Bounds[] all = layout.resolve(screenW, screenH);
        if (pw != lastW || ph != lastH) {
            painter.art.clear();
            lastW = pw;
            lastH = ph;
        }
        painter.setRound(s.touchRound);
        painter.setViewport(new Viewport(Math.round(vp.left * k), Math.round(vp.top * k), gw, gh), pw, ph);
        int alpha = Math.round(s.touchOpacity * 2.55f);
        java.util.List<TouchLayout.Bounds> shown = new java.util.ArrayList<>();
        c.save();
        c.clipRect(left, top, left + pw, top + ph);
        c.translate(left, top);
        // BUTTON PROMPTS: YOUR CONTROLS: the buttons show the game's picture faces (TouchFaces, the
        // layout's own: the Werehog's for his), drawn by the same painters; ORIGINAL keeps the numbers. The
        // faces follow the game's switches, so they are set for this drawing and put back after it.
        boolean wasOn = unleashed.port.KeyPrompts.enabled, wasWerehog = TouchFaces.werehog;
        unleashed.port.KeyPrompts.enabled = s.prompts;
        TouchFaces.werehog = werehog;
        try {
            for (TouchLayout.Bounds b : all) {
                if (!TouchLayouts.has(b.control, werehog)) continue;
                TouchLayout.Bounds sb = new TouchLayout.Bounds(b.control, b.cx * k, b.cy * k, b.halfW * k, b.halfH * k);
                shown.add(sb);
                painter.draw(c, sb, 0, alpha);
            }
        } finally {
            unleashed.port.KeyPrompts.enabled = wasOn;
            TouchFaces.werehog = wasWerehog;
        }
        c.restore();
        lastFaces = s.prompts;
        lastBounds = shown.toArray(new TouchLayout.Bounds[0]);
        lastRound = s.touchRound;
        lastAlpha = alpha;
    }
}
