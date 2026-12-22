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

    /**
     * The bottom screen's panel, drawn in the launcher's style: the stage map (tap or drag it to go there)
     * and the parts of the tray's tab in big buttons (tap one to take it; TILES / BG / OBJECTS / STAMPS
     * switch the tab, < > page through them), so the top screen keeps the stage.
     */
    static final class MapView extends View {
        private final EditorUi ui;
        private final EditorView ed;
        private Bitmap frame;
        private Canvas frameCanvas;
        private final Paint sharp = new Paint();
        private float mapX, mapY, mapS = 1, mapW, mapH;
        private boolean onMap;
        private int page;
        static final int[] TABS = {EditorView.TAB_TILES, EditorView.TAB_BG, EditorView.TAB_OBJECTS, EditorView.TAB_STAMPS};

        MapView(Context ctx, EditorView ed) {
            super(ctx);
            this.ed = ed;
            ui = new EditorUi(ctx.getAssets());
            sharp.setFilterBitmap(false);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float vx = e.getX() / Math.max(0.01f, ui.scale), vy = e.getY() / Math.max(0.01f, ui.scale);
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) onMap = mapS > 0 && vx >= mapX - 8 && vx <= mapX + mapW + 8 && vy >= mapY - 8 && vy <= mapY + mapH + 8;
            if (onMap) {
                // the map: go there (drag along it)
                ed.centreOn((vx - mapX) / mapS * ed.T(), (vy - mapY) / mapS * ed.T());
                ed.invalidate();
            } else {
                ui.touch(a == MotionEvent.ACTION_POINTER_DOWN || a == MotionEvent.ACTION_POINTER_UP ? MotionEvent.ACTION_MOVE : a, e.getX(), e.getY());
            }
            invalidate();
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

        private boolean button(float x, float y, float w, float h, String label, boolean on) {
            int st = ui.widget(x, y, w, h);
            if ((st & 1) != 0 || on) ui.rect(x - 4, y - 4, w + 8, h + 8, rgb(K_YELLOW));
            ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
            ui.rect(x, y, w, h, rgb(K_BEVEL));
            ui.rect(x + 2, y + 2, w - 4, h - 4, rgb(on ? K_AZURE_DK2 : K_AZURE));
            ui.rect(x + 2, y + h - 8, w - 4, 6, rgb(on ? K_NAVY : K_AZURE_DK));
            float tw = ui.textW(F_BOLD, 16, label, 1);
            ui.outlined(F_BOLD, 16, x + (w - tw) / 2, y + (h - 17.6f) / 2, rgb(on ? K_TEXT_Y : 0xFFFFFF), label, 1, 2, K_NAVY);
            return (st & 2) != 0;
        }

        private void draw() {
            float W = ui.vw;
            ui.rect(0, 0, W, 540, rgb(K_NIGHT));
            String name = String.valueOf(ed.editor.doc().name).toUpperCase(Locale.ROOT) + (ed.editor.version() != ed.savedVersion ? " *" : "");
            ui.clip(0, 0, W, 60);
            ui.outlined(F_BOLD, 16, 16, 12, rgb(K_TEXT_Y), name, 1, 2, K_NAVY);
            ui.text(F_REG, 16, 16, 36, rgb(K_PALE), "TOOL " + EditorView.TOOL_NAMES[ed.tool] + "   " + ed.brushText(), 0);
            ui.noclip();
            // the map, at most a third of the screen
            Minimap m = ed.minimap();
            float T = ed.T();
            float top = 64, s = Math.min((W - 32) / m.width, 150f / m.height);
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
            // the editor's view: its box, kept on the map
            float vx0 = Math.max(0, ed.viewX / T * s), vy0 = Math.max(0, ed.viewY / T * s);
            float vx1 = Math.min(mw, (ed.viewX + ed.getWidth() / ed.zoom) / T * s), vy1 = Math.min(mh, (ed.viewY + ed.getHeight() / ed.zoom) / T * s);
            if (vx1 > vx0 && vy1 > vy0) {
                ui.rect(mx + vx0, my + vy0, vx1 - vx0, 2, rgb(K_YELLOW));
                ui.rect(mx + vx0, my + vy1 - 2, vx1 - vx0, 2, rgb(K_YELLOW));
                ui.rect(mx + vx0, my + vy0, 2, vy1 - vy0, rgb(K_YELLOW));
                ui.rect(mx + vx1 - 2, my + vy0, 2, vy1 - vy0, rgb(K_YELLOW));
            }
            if (ed.session != null) {
                int px = ed.session.stage().player().x(), py = ed.session.stage().player().y();
                ui.rect(mx + px / T * s - 3, my + py / T * s - 5, 6, 6, rgb(0x30FFFF));
            }
            mapX = mx;
            mapY = my;
            mapS = s;
            mapW = mw;
            mapH = mh;
            parts(my + mh + 16);
        }

        /** The tray's parts in big buttons, under the map. */
        private void parts(float y) {
            float W = ui.vw;
            float tw = (W - 32 - 3 * 8) / 4;
            for (int i = 0; i < TABS.length; i++) {
                if (button(16 + i * (tw + 8), y, tw, 30, EditorView.TAB_NAMES[TABS[i]], ed.tab == TABS[i])) {
                    ed.chooseTab(TABS[i]);
                    page = 0;
                }
            }
            float top = y + 44, bottom = 540 - 60;
            int tab = ed.tab;
            boolean tiles = tab == EditorView.TAB_TILES || tab == EditorView.TAB_BG;
            if (!tiles && tab != EditorView.TAB_OBJECTS && tab != EditorView.TAB_STAMPS) {
                ui.textWrap(F_REG, 16, 16, top, W - 32, 20, rgb(K_PALE), "THIS TAB IS ON THE TOP SCREEN'S TRAY", 0);
                return;
            }
            float cw = tiles ? 56 : (W - 32 - 8) / 2, ch = tiles ? 56 : 84;
            int cols = Math.max(1, (int) ((W - 32 + 8) / (cw + 8))), rows = Math.max(1, (int) ((bottom - top + 8) / (ch + 8)));
            int per = cols * rows, n = ed.itemCount(), pages = Math.max(1, (n + per - 1) / per);
            page = Math.max(0, Math.min(page, pages - 1));
            java.util.List<unleashed.editor.Palettes.ObjectEntry> objs = tab == EditorView.TAB_OBJECTS ? ed.shownObjects() : null;
            for (int k = 0; k < per; k++) {
                int i = page * per + k;
                if (i >= n) break;
                float x = 16 + (k % cols) * (cw + 8), yy = top + (k / cols) * (ch + 8);
                int st = ui.widget(x, yy, cw, ch);
                boolean sel = ed.itemSelected(i);
                ui.rect(x, yy, cw, ch, rgb(0x0E1A40));
                if (tiles) {
                    int layer = tab == EditorView.TAB_TILES ? 1 : 0;
                    int id = unleashed.editor.Palettes.tiles(ed.editor.doc().tileset, layer).get(i).tile;
                    Bitmap t = ed.tileThumb(layer, id);
                    float ds = t.getWidth() * 2 <= cw - 8 ? t.getWidth() * 2 : t.getWidth();
                    ui.c.drawBitmap(t, new Rect(0, 0, t.getWidth(), t.getHeight()), new RectF(x + (cw - ds) / 2, yy + (ch - ds) / 2, x + (cw + ds) / 2, yy + (ch + ds) / 2), sharp);
                } else if (objs != null) {
                    unleashed.editor.Palettes.ObjectEntry e = objs.get(i);
                    Bitmap t = ed.objectThumb(e);
                    float fit = Math.min((cw - 8) / t.getWidth(), (ch - 30) / (float) t.getHeight());
                    float k2 = fit >= 1 ? Math.min(2, (float) Math.floor(fit)) : fit; // whole-number scale where it fits
                    float dw = t.getWidth() * k2, dh = t.getHeight() * k2;
                    ui.c.drawBitmap(t, new Rect(0, 0, t.getWidth(), t.getHeight()), new RectF(x + (cw - dw) / 2, yy + 4 + (ch - 30 - dh) / 2, x + (cw + dw) / 2, yy + 4 + (ch - 30 + dh) / 2), sharp);
                    ui.clip(x, yy, cw, ch);
                    float nw = ui.textW(F_REG, 16, e.name, 0);
                    ui.text(F_REG, 16, x + Math.max(4, (cw - nw) / 2), yy + ch - 22, rgb(0xFFFFFF), e.name, 0);
                    ui.noclip();
                } else {
                    unleashed.editor.Stamp stp = ed.stamps.get(i);
                    ui.clip(x, yy, cw, ch);
                    ui.outlined(F_BOLD, 16, x + 8, yy + 10, rgb(stp.builtIn ? K_TEXT_Y : 0x50FFA0), stp.name, 1, 2, K_NAVY);
                    ui.text(F_REG, 16, x + 8, yy + 36, rgb(K_PALE), stp.cols() + "x" + stp.rows(), 0);
                    ui.noclip();
                }
                if (sel || (st & 1) != 0) {
                    int c = rgb(K_YELLOW);
                    ui.rect(x, yy, cw, 3, c);
                    ui.rect(x, yy + ch - 3, cw, 3, c);
                    ui.rect(x, yy, 3, ch, c);
                    ui.rect(x + cw - 3, yy, 3, ch, c);
                }
                if ((st & 2) != 0) {
                    ed.pickItem(i);
                    ed.invalidate();
                }
            }
            if (n == 0) ui.text(F_REG, 16, 16, top + 10, rgb(K_PALE), "NOTHING HERE YET", 0);
            float py = 540 - 48;
            if (pages > 1) {
                if (button(16, py, 70, 36, "<", false)) page = Math.max(0, page - 1);
                String pg = (page + 1) + " / " + pages;
                ui.outlined(F_BOLD, 16, 100, py + 10, rgb(K_TEXT_Y), pg, 1, 2, K_NAVY);
                if (button(100 + ui.textW(F_BOLD, 16, pg, 1) + 16, py, 70, 36, ">", false)) page = Math.min(pages - 1, page + 1);
            }
            else ui.text(F_REG, 16, 16, py + 10, rgb(K_PALE), "TAP THE MAP TO GO THERE", 0);
        }
    }
}
