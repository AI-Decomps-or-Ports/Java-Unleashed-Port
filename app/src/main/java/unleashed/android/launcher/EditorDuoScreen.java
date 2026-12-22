package unleashed.android.launcher;

import static unleashed.android.launcher.EditorUi.*;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import java.util.Locale;
import unleashed.editor.DocObject;
import unleashed.editor.Minimap;
import unleashed.editor.Section;

/**
 * The stage editor's map panel on the second screen of a dual-screen handheld (the Retroid Pocket
 * Duo's bottom screen): the whole stage, the editor's view box (tap or drag to go there), and the
 * tool and brush. While it is shown the editor drops its own map strip. Built like
 * {@link unleashed.android.duo.DuoScreen}: it comes and goes with the display, never takes the keys
 * (not focusable: a tap on it leaves the controller, Back included, with the editor), never closes
 * on Back (not cancelable), and hands any key or stick event that still reaches it to the editor.
 */
final class EditorDuoScreen implements DisplayManager.DisplayListener {
    private final Activity activity;
    private final EditorView editor;
    private final DisplayManager displays;
    private Presentation shown;

    EditorDuoScreen(Activity activity, EditorView editor) {
        this.activity = activity;
        this.editor = editor;
        displays = (DisplayManager) activity.getSystemService(Context.DISPLAY_SERVICE);
    }

    void start() {
        if (displays == null) return;
        displays.registerDisplayListener(this, new Handler(Looper.getMainLooper()));
        update();
    }

    void stop() {
        if (displays != null) displays.unregisterDisplayListener(this);
        dismiss();
    }

    private Display second() {
        for (Display d : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            if (d.getDisplayId() != Display.DEFAULT_DISPLAY && d.isValid()) return d;
        }
        return null;
    }

    private void update() {
        Display target = second();
        if (shown != null && (target == null || shown.getDisplay().getDisplayId() != target.getDisplayId())) dismiss();
        if (shown == null && target != null && !activity.isFinishing()) {
            Presentation p = new Screen(activity, target, editor);
            try {
                p.show();
                shown = p;
                editor.mapElsewhere = true;
                editor.invalidate();
            } catch (WindowManager.InvalidDisplayException | IllegalStateException e) {
                shown = null;
            }
        }
    }

    private void dismiss() {
        if (shown != null) {
            try {
                shown.dismiss();
            } catch (RuntimeException ignored) {
                // gone with its display
            }
            shown = null;
            editor.mapElsewhere = false;
            editor.invalidate();
        }
    }

    /** The window on the second display: shows and takes taps, never the keys or Back. */
    static final class Screen extends Presentation {
        private final Activity owner;
        private final EditorView editor;

        Screen(Activity owner, Display display, EditorView editor) {
            super(owner, display);
            this.owner = owner;
            this.editor = editor;
            setCancelable(false);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        }

        @Override
        protected void onCreate(Bundle b) {
            super.onCreate(b);
            setContentView(new MapView(getContext(), editor));
        }

        @Override
        public boolean dispatchKeyEvent(android.view.KeyEvent event) {
            return owner.dispatchKeyEvent(event);
        }

        @Override
        public boolean dispatchGenericMotionEvent(MotionEvent event) {
            return owner.dispatchGenericMotionEvent(event);
        }

        @SuppressWarnings("deprecation")
        @Override
        public void onBackPressed() {
            // never closes the map: the editor's own Back handling has the key (see dispatchKeyEvent)
        }
    }

    @Override public void onDisplayAdded(int id) { update(); }
    @Override public void onDisplayRemoved(int id) { update(); }
    @Override public void onDisplayChanged(int id) { update(); }

    /** The map, drawn in the launcher's style. */
    static final class MapView extends View {
        private final EditorUi ui;
        private final EditorView ed;
        private Bitmap frame;
        private Canvas frameCanvas;
        private final Paint sharp = new Paint();
        private float mapX, mapY, mapS = 1;

        MapView(Context ctx, EditorView ed) {
            super(ctx);
            this.ed = ed;
            ui = new EditorUi(ctx.getAssets());
            sharp.setFilterBitmap(false);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float vx = e.getX() / Math.max(0.01f, ui.scale), vy = e.getY() / Math.max(0.01f, ui.scale);
            if (mapS > 0 && vy > mapY - 10) {
                ed.centreOn((vx - mapX) / mapS * ed.T(), (vy - mapY) / mapS * ed.T());
                ed.invalidate();
                invalidate();
            }
            return true;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            int fh = 270, fw = Math.max(1, Math.round(270f * w / h));
            if (frame == null || frame.getWidth() != fw || frame.getHeight() != fh) {
                frame = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888);
                frameCanvas = new Canvas(frame);
            }
            ui.begin(frameCanvas, fw, fh, h);
            draw();
            ui.end();
            canvas.drawBitmap(frame, new Rect(0, 0, fw, fh), new Rect(0, 0, w, h), sharp);
            postInvalidateDelayed(120);
        }

        private void draw() {
            float W = ui.vw;
            ui.rect(0, 0, W, 540, rgb(K_NIGHT));
            ui.outlined(F_BOLD, 16, 16, 12, rgb(K_TEXT_Y), "STAGE MAP  " + String.valueOf(ed.editor.doc().name).toUpperCase(Locale.ROOT), 1, 2, K_NAVY);
            ui.text(F_REG, 16, 16, 36, rgb(K_PALE), "TOOL " + EditorView.TOOL_NAMES[ed.tool] + "   " + ed.brushText(), 0);
            Minimap m = ed.minimap();
            float T = ed.T();
            float top = 64, s = Math.min((W - 32) / m.width, (540 - top - 40) / (float) m.height);
            float mw = m.width * s, mh = m.height * s, mx = (W - mw) / 2, my = top;
            Bitmap b = ed.minimapBitmap();
            ui.c.drawBitmap(b, new Rect(0, 0, m.width, m.height), new RectF(mx, my, mx + mw, my + mh), sharp);
            for (Section sec : ed.editor.doc().sections) {
                for (DocObject o : sec.objects) {
                    int c = Minimap.dot(o);
                    if (c == 0) continue;
                    float px = mx + (sec.px() + o.x) / T * s, py = my + (sec.py() + o.y) / T * s;
                    float r = o.isStart() || o.isGoal() ? 3 : 1.5f;
                    ui.rect(px - r, py - r, 2 * r, 2 * r, c);
                }
            }
            float vx = ed.viewX / T * s, vy = ed.viewY / T * s, vw = ed.getWidth() / ed.zoom / T * s, vh = ed.getHeight() / ed.zoom / T * s;
            ui.rect(mx + vx, my + vy, vw, 2, rgb(K_YELLOW));
            ui.rect(mx + vx, my + vy + vh - 2, vw, 2, rgb(K_YELLOW));
            ui.rect(mx + vx, my + vy, 2, vh, rgb(K_YELLOW));
            ui.rect(mx + vx + vw - 2, my + vy, 2, vh, rgb(K_YELLOW));
            if (ed.session != null) {
                int px = ed.session.stage().player().x(), py = ed.session.stage().player().y();
                ui.rect(mx + px / T * s - 3, my + py / T * s - 5, 6, 6, rgb(0x30FFFF));
            }
            ui.text(F_REG, 16, 16, 540 - 30, rgb(K_PALE), "TAP THE MAP TO GO THERE", 0);
            mapX = mx;
            mapY = my;
            mapS = s;
        }
    }
}
