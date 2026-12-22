package unleashed.android.touch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import unleashed.android.Settings;
import unleashed.android.Viewport;

/**
 * OPTIONS > TOUCH's preview of a touch layout (docs/KEYS.md, "Touch layouts"): a screen of the device's shape in a
 * plain phone frame, the game picture's place as a neutral stand-in (sky and ground bands, no game
 * pictures), and the touch buttons where that layout keeps them, at their true size for that screen, in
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

    /** What the last {@link #draw} showed, for tests: the buttons' places on the preview screen. */
    TouchLayout.Bounds[] lastBounds = new TouchLayout.Bounds[0];
    boolean lastRound;
    int lastAlpha;

    public TouchPreview(Context context) {
        this.context = context;
        painter = new TouchPainter(new TouchArt(TouchArt.loadFont(context)));
        fill.setAntiAlias(false);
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

        // the game picture's place: plain bands, no game pictures
        Viewport vp = Viewport.fit(screenW, screenH, s.width, Settings.HEIGHT, !s.smooth && s.integerScale);
        float k = pw / (float) screenW;
        int gl = left + Math.round(vp.left * k), gt = top + Math.round(vp.top * k);
        int gw = Math.round(vp.width * k), gh = Math.round(vp.height * k);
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
        // TODO(button-prompts): with BUTTON PROMPTS on YOUR CONTROLS the real buttons show picture faces
        // (touchface:<style>:day-<id> / were-<id>); draw the same faces here once that painter is in.
        for (TouchLayout.Bounds b : all) {
            if (!TouchLayouts.has(b.control, werehog)) continue;
            TouchLayout.Bounds sb = new TouchLayout.Bounds(b.control, b.cx * k, b.cy * k, b.halfW * k, b.halfH * k);
            shown.add(sb);
            painter.draw(c, sb, 0, alpha);
        }
        c.restore();
        lastBounds = shown.toArray(new TouchLayout.Bounds[0]);
        lastRound = s.touchRound;
        lastAlpha = alpha;
    }
}
