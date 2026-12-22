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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import unleashed.editor.Budget;
import unleashed.editor.BuildParts;
import unleashed.editor.DocObject;
import unleashed.editor.Editor;
import unleashed.editor.Icons;
import unleashed.editor.Minimap;
import unleashed.editor.Palettes;
import unleashed.editor.Pins;
import unleashed.editor.Section;
import unleashed.editor.Shapes;

/**
 * The stage editor's map and parts panel on the second screen of a dual-screen handheld (the Retroid
 * Pocket Duo's bottom screen): the whole stage with the last test-play's trail, the editor's view box
 * (tap or drag to go there), the limits meter, and the tray's parts by group with FIND and pins
 * ({@link MapView}). While it is shown the editor drops its own map strip. Built like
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
     * The bottom screen's panel, drawn in the launcher's style. From the top: the stage's name and the
     * tool (cut to whole words), the stage map with the last test-play's trail (tap or drag it to go
     * there), the limits meter (the Java game's tables: PARTS, PATH PTS, PATHS, CAM, AREAS), the tray's
     * tabs, the group chips with FIND (parts) or the ground chips with the corner-mark legend (tiles), and
     * the items in small cells: parts 3 x 4 with the pinned and recent ones first (hold one to pin it),
     * tiles in rows. The top screen keeps the stage.
     *
     * <p>Drawn at whole pixels: the frame is the screen at a whole-number scale (4 on the Duo's
     * 1080 x 1240), with the launcher's Silkscreen at its own 8 px (virtual units are half a frame pixel).
     */
    static final class MapView extends View {
        private final EditorUi ui;
        private final EditorView ed;
        private final Pins pins;
        private Bitmap frame;
        private Canvas frameCanvas;
        private final Paint sharp = new Paint();
        private float mapX, mapY, mapS = 1, mapW, mapH;
        private boolean onMap;
        private int page;
        /** The virtual height of the frame (540 or more: the panel uses the screen's whole height). */
        private float VH = 540;
        /** The scale from frame to screen pixels (whole), or 0 when the screen is too small for one. */
        private int k;
        static final int[] TABS = {EditorView.TAB_TILES, EditorView.TAB_BG, EditorView.TAB_OBJECTS, EditorView.TAB_STAMPS};

        /** The panel's own part group (-1: pinned + recent, then all), tile group and search. */
        private int group = -1;
        private Palettes.TileGroup tileGroup = Palettes.TileGroup.ALL;
        private String query = "";
        /** What the list was made for, to go back to the first page when it changes. */
        private String listKey = "";

        /** Long press (pins a part): where the finger went down, and whether the press was used. */
        private float downX, downY;
        private boolean down, longUsed;
        private final Runnable longPress = this::longPressed;
        /** The cells drawn last frame: {x, y, w, h} and what each holds. */
        private final List<float[]> cellRects = new ArrayList<>();
        private final List<Object> cellItems = new ArrayList<>();
        /** A short line in the footer (PINNED ...), until this time. */
        private String note = "";
        private long noteUntil;

        MapView(Context ctx, EditorView ed) {
            super(ctx);
            this.ed = ed;
            ui = new EditorUi(ctx.getAssets());
            sharp.setFilterBitmap(false);
            sharp.setAntiAlias(false);
            pins = new Pins(ed.host.editorDir());
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float vx = e.getX() / Math.max(0.01f, ui.scale), vy = e.getY() / Math.max(0.01f, ui.scale);
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                onMap = mapS > 0 && vx >= mapX - 8 && vx <= mapX + mapW + 8 && vy >= mapY - 8 && vy <= mapY + mapH + 8;
                down = true;
                longUsed = false;
                downX = vx;
                downY = vy;
                removeCallbacks(longPress);
                if (!onMap) postDelayed(longPress, LONG_MS);
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                down = false;
                removeCallbacks(longPress);
            } else if (a == MotionEvent.ACTION_MOVE && (Math.abs(vx - downX) > 24 || Math.abs(vy - downY) > 24)) {
                removeCallbacks(longPress);
            }
            if (onMap) {
                // the map: go there (drag along it)
                ed.centreOn((vx - mapX) / mapS * ed.T(), (vy - mapY) / mapS * ed.T());
                ed.invalidate();
            } else if (!longUsed) {
                ui.touch(a == MotionEvent.ACTION_POINTER_DOWN || a == MotionEvent.ACTION_POINTER_UP ? MotionEvent.ACTION_MOVE : a, e.getX(), e.getY());
            }
            invalidate();
            return true;
        }

        static final int LONG_MS = 500;

        /** A part held: pinned or unpinned (the press then picks nothing). */
        private void longPressed() {
            if (!down || longUsed) return;
            for (int i = 0; i < cellRects.size(); i++) {
                float[] r = cellRects.get(i);
                if (downX < r[0] || downX > r[0] + r[2] || downY < r[1] || downY > r[1] + r[3]) continue;
                Object it = cellItems.get(i);
                if (!(it instanceof Palettes.ObjectEntry)) return;
                Palettes.ObjectEntry e = (Palettes.ObjectEntry) it;
                if (!pins.pinned(e) && pins.list().size() >= Pins.MAX) {
                    say("PINS ARE FULL (" + Pins.MAX + "): HOLD ONE TO UNPIN IT");
                } else {
                    say((pins.toggle(e) ? "PINNED " : "UNPINNED ") + e.name);
                }
                longUsed = true;
                ui.touch(MotionEvent.ACTION_CANCEL, downX * ui.scale, downY * ui.scale);
                ed.host.vibrate();
                invalidate();
                return;
            }
        }

        private void say(String s) {
            note = s;
            noteUntil = System.currentTimeMillis() + 2500;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            // whole pixels: the largest whole scale with at least 270 frame rows (Silkscreen at its own 8 px)
            k = h / 270;
            int fw, fh;
            if (k >= 1) {
                fw = (w + k - 1) / k;
                fh = (h + k - 1) / k;
            } else {
                fh = 270; // a screen under 270 px: drawn small, as before
                fw = Math.max(1, Math.round(270f * w / h));
            }
            if (frame == null || frame.getWidth() != fw || frame.getHeight() != fh) {
                frame = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888);
                frameCanvas = new Canvas(frame);
            }
            VH = fh * 2f;
            ui.begin(frameCanvas, fw, 270, k >= 1 ? 270 * k : h);
            draw();
            ui.end();
            Rect src = new Rect(0, 0, fw, fh);
            canvas.drawBitmap(frame, src, k >= 1 ? new Rect(0, 0, fw * k, fh * k) : new Rect(0, 0, w, h), sharp);
            postInvalidateDelayed(120);
        }

        private boolean button(float x, float y, float w, float h, String label, boolean on) {
            int st = ui.widget(x, y, w, h);
            if ((st & 1) != 0 || on) ui.rect(x - 4, y - 4, w + 8, h + 8, rgb(K_YELLOW));
            ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
            ui.rect(x, y, w, h, rgb(K_BEVEL));
            ui.rect(x + 2, y + 2, w - 4, h - 4, rgb(on ? K_AZURE_DK2 : K_AZURE));
            ui.rect(x + 2, y + h - 6, w - 4, 4, rgb(on ? K_NAVY : K_AZURE_DK));
            String l = fit(F_BOLD, 16, label, 1, w - 8);
            float tw = ui.textW(F_BOLD, 16, l, 1);
            ui.outlined(F_BOLD, 16, even(x + (w - tw) / 2), even(y + (h - 18) / 2), rgb(on ? K_TEXT_Y : 0xFFFFFF), l, 1, 2, K_NAVY);
            return (st & 2) != 0;
        }

        /** A small chip (a group or a filter): flat, yellow edge when on. Returns true when tapped. */
        private boolean chip(float x, float y, float w, float h, String label, boolean on) {
            int st = ui.widget(x, y, w, h);
            ui.rect(x, y, w, h, rgb(on ? K_YELLOW : (st & 1) != 0 ? K_BEVEL : K_AZURE_DK2));
            ui.rect(x + 2, y + 2, w - 4, h - 4, rgb(on ? K_AZURE_DK2 : 0x0E1A40));
            ui.text(F_REG, 16, even(x + (w - ui.textW(F_REG, 16, label, 0)) / 2), even(y + (h - 16) / 2), rgb(on ? K_TEXT_Y : K_PALE), label, 0);
            return (st & 2) != 0;
        }

        /** Width of a chip for {@code label}. */
        private float chipW(String label) {
            return even(ui.textW(F_REG, 16, label, 0) + 16);
        }

        /** Rounded to whole frame pixels (2 virtual units). */
        private static float even(float v) {
            return 2 * Math.round(v / 2);
        }

        /** {@code s} cut to the whole words that fit {@code maxW} (never a cut letter); one word too long stays whole. */
        private String fit(int f, float size, String s, float spacing, float maxW) {
            if (ui.textW(f, size, s, spacing) <= maxW) return s;
            // the longest start of s that ends before a space and fits (s itself is kept as it is, spaces and all)
            String out = "";
            for (int i = s.indexOf(' '); i >= 0; i = s.indexOf(' ', i + 1)) {
                String t = s.substring(0, i).trim();
                if (t.isEmpty()) continue;
                if (ui.textW(f, size, t, spacing) > maxW) break;
                out = t;
            }
            if (!out.isEmpty()) return out;
            int sp = s.indexOf(' ');
            return sp > 0 ? s.substring(0, sp) : s; // one word too long stays whole (clipped by its box)
        }

        private void draw() {
            float W = ui.vw;
            ui.rect(0, 0, W, VH, rgb(K_NIGHT));
            cellRects.clear();
            cellItems.clear();
            // the name and the tool, in whole words
            boolean dirty = ed.editor.version() != ed.savedVersion;
            String star = dirty ? " *" : "";
            String name = fit(F_BOLD, 16, String.valueOf(ed.editor.doc().name).toUpperCase(Locale.ROOT), 1, W - 32 - ui.textW(F_BOLD, 16, star, 1)) + star;
            ui.outlined(F_BOLD, 16, 16, 10, rgb(K_TEXT_Y), name, 1, 2, K_NAVY);
            ui.text(F_REG, 16, 16, 34, rgb(K_PALE), fit(F_REG, 16, EditorView.TOOL_NAMES[ed.tool] + ":  " + ed.brushText(), 0, W - 32), 0);
            float y = map(56);
            y = meter(y + 10);
            parts(y + 10);
        }

        /** The stage map at {@code top} (at most 110 high), the view's box, the trail; returns its bottom. */
        private float map(float top) {
            float W = ui.vw;
            Minimap m = ed.minimap();
            float T = ed.T();
            float s = Math.min((W - 32) / m.width, 110f / m.height);
            float mw = m.width * s, mh = m.height * s, mx = even((W - mw) / 2), my = top;
            Bitmap b = ed.minimapBitmap();
            ui.c.drawBitmap(b, new Rect(0, 0, m.width, m.height), new RectF(mx, my, mx + mw, my + mh), sharp);
            for (Section sec : ed.editor.doc().sections) {
                for (DocObject o : sec.objects) {
                    int c = Minimap.dot(o);
                    if (c == 0) continue;
                    float px = mx + (sec.px() + o.x) / T * s, py = my + (sec.py() + o.y) / T * s;
                    float r = o.isStart() || o.isGoal() ? 4 : 2;
                    ui.rect(even(px - r), even(py - r), 2 * r, 2 * r, c);
                }
            }
            if (ed.showTrail) trail(mx, my, s / T);
            // the editor's view: its box, kept on the map
            float vx0 = Math.max(0, ed.viewX / T * s), vy0 = Math.max(0, ed.viewY / T * s);
            float vx1 = Math.min(mw, (ed.viewX + ed.getWidth() / ed.zoom) / T * s), vy1 = Math.min(mh, (ed.viewY + ed.getHeight() / ed.zoom) / T * s);
            if (vx1 > vx0 && vy1 > vy0) {
                float x0 = even(mx + vx0), y0 = even(my + vy0), x1 = even(mx + vx1), y1 = even(my + vy1);
                ui.rect(x0, y0, x1 - x0, 2, rgb(K_YELLOW));
                ui.rect(x0, y1 - 2, x1 - x0, 2, rgb(K_YELLOW));
                ui.rect(x0, y0, 2, y1 - y0, rgb(K_YELLOW));
                ui.rect(x1 - 2, y0, 2, y1 - y0, rgb(K_YELLOW));
            }
            if (ed.session != null) {
                int px = ed.session.stage().player().x(), py = ed.session.stage().player().y();
                ui.rect(even(mx + px / T * s - 3), even(my + py / T * s - 5), 6, 6, rgb(0x30FFFF));
            }
            mapX = mx;
            mapY = my;
            mapS = s;
            mapW = mw;
            mapH = mh;
            return my + mh;
        }

        /** The last test-play's trail on the map (one frame pixel a dot, a dot per frame pixel moved) and its deaths. */
        private void trail(float mx, float my, float k) {
            List<int[]> t = ed.trail;
            if (t == null || t.isEmpty()) return;
            int c = rgb(0x30FFFF);
            float lx = -99, ly = -99;
            for (int[] p : t) {
                if (p == null) continue;
                float x = even(mx + p[0] * k), y = even(my + (p[1] - 12) * k);
                if (Math.abs(x - lx) < 2 && Math.abs(y - ly) < 2) continue;
                ui.rect(x, y, 2, 2, c);
                lx = x;
                ly = y;
            }
            List<int[]> d = ed.deaths;
            if (d == null) return;
            int red = rgb(K_RED);
            for (int[] p : d) {
                float x = even(mx + p[0] * k), y = even(my + (p[1] - 12) * k);
                for (int j = -2; j <= 2; j++) {
                    ui.rect(x + 2 * j, y + 2 * j, 2, 2, red);
                    ui.rect(x + 2 * j, y - 2 * j, 2, 2, red);
                }
            }
        }

        /**
         * The limits meter: one column per table of the Java game (Budget), its label, its count and a bar,
         * yellow from 90% and red over the limit. Returns its bottom.
         */
        private float meter(float top) {
            float W = ui.vw;
            Budget b = Budget.of(ed.editor);
            Budget.Table[] ts = Budget.Table.values();
            float cw = even((W - 32 - (ts.length - 1) * 4) / ts.length);
            for (int i = 0; i < ts.length; i++) {
                Budget.Table t = ts[i];
                float x = 16 + i * (cw + 4);
                int col = b.known ? b.colour(t) : rgb(K_AZURE_DK);
                ui.text(F_REG, 16, x, top, rgb(K_PALE), fit(F_REG, 16, t.label, 0, cw), 0);
                String n = b.known ? b.used(t) + "/" + t.limit : "-/" + t.limit;
                ui.text(F_REG, 16, x, top + 18, b.known && b.level(t) != Budget.Level.OK ? col : rgb(0xFFFFFF), fit(F_REG, 16, n, 0, cw), 0);
                float by = top + 38;
                ui.rect(x, by, cw, 6, rgb(0x0E1A40));
                float f = b.known ? Math.min(1f, b.fill(t)) : 0;
                if (f > 0) ui.rect(x, by, Math.max(2, even(cw * f)), 6, col);
                if (b.known && b.level(t) == Budget.Level.OVER) ui.rect(x + cw - 4, by - 4, 4, 14, col);
            }
            return top + 46;
        }

        /** The tray: its tabs, the chips and the items, in small cells, with pages. */
        private void parts(float y) {
            float W = ui.vw;
            float tw = even((W - 32 - 3 * 8) / 4);
            for (int i = 0; i < TABS.length; i++) {
                if (button(16 + i * (tw + 8), y, tw, 28, EditorView.TAB_NAMES[TABS[i]], ed.tab == TABS[i])) {
                    ed.chooseTab(TABS[i]);
                    page = 0;
                }
            }
            y += 40;
            float footer = VH - 46;
            int tab = ed.tab;
            if (tab != EditorView.TAB_TILES && tab != EditorView.TAB_BG && tab != EditorView.TAB_OBJECTS && tab != EditorView.TAB_STAMPS) {
                ui.textWrap(F_REG, 16, 16, y, W - 32, 20, rgb(K_PALE), "THIS TAB IS ON THE TOP SCREEN'S TRAY: TAP ONE ABOVE FOR THIS PANEL", 0);
                return;
            }
            String hint;
            if (tab == EditorView.TAB_OBJECTS) {
                y = partChips(y);
                List<Palettes.ObjectEntry> list = objects();
                newList("O" + ed.view + group + "|" + query);
                cells(y, footer, list.size(), 3, 4, (i, x, yy, cw, ch) -> partCell(list.get(i), x, yy, cw, ch));
                hint = list.isEmpty() ? (query.isEmpty() ? "NOTHING IN THIS GROUP" : "NOTHING MATCHES: TAP FIND TO CHANGE IT") : "TAP: TAKE IT   HOLD: PIN IT";
            } else if (tab == EditorView.TAB_STAMPS) {
                newList("S");
                cells(y, footer, ed.stamps.size(), 2, 4, (i, x, yy, cw, ch) -> stampCell(i, x, yy, cw, ch));
                hint = "TAP: STAMP IT ON THE STAGE";
            } else {
                int layer = tab == EditorView.TAB_TILES ? 1 : 0;
                Palettes.TileGroup g = layer == 1 ? tileGroup : Palettes.TileGroup.ALL;
                if (layer == 1) y = tileChips(y);
                List<Palettes.TileEntry> list = Palettes.tiles(ed.editor.doc().tileset, layer, g);
                newList("T" + layer + g);
                float cell = 2 * ed.T() + 16;
                int cols = Math.max(1, (int) ((W - 32 + 8) / (cell + 8))), rows = Math.max(1, (int) ((footer - 4 - y + 8) / (cell + 8)));
                cells(y, footer, list.size(), cols, rows, (i, x, yy, cw, ch) -> tileCell(list.get(i), layer, x, yy, cw, ch));
                Palettes.TileEntry held = ed.editor.brushTile < 0 ? null : Palettes.tile(ed.editor.doc().tileset, layer, ed.editor.brushTile);
                boolean onLayer = ed.editor.layer == (layer == 1 ? Editor.Layer.STAGE : Editor.Layer.BACKGROUND);
                hint = held != null && onLayer ? Palettes.groundLine(ed.editor.doc().tileset, held) : list.isEmpty() ? "NO TILES IN THIS GROUP" : "TAP A TILE, THEN PAINT THE STAGE";
            }
            if (System.currentTimeMillis() < noteUntil) hint = note;
            footer(footer, hint);
        }

        /** Back to the first page when the list shown changes. */
        private void newList(String key) {
            if (!key.equals(listKey)) {
                listKey = key;
                page = 0;
            }
        }

        private interface CellDraw {
            void draw(int i, float x, float y, float w, float h);
        }

        private int pages = 1;

        /** {@code n} items in {@code cols} x {@code rows} cells between {@code top} and {@code bottom}, page {@link #page}. */
        private void cells(float top, float bottom, int n, int cols, int rows, CellDraw d) {
            float W = ui.vw;
            float cw = (float) Math.floor((W - 32 - (cols - 1) * 8) / cols / 2) * 2;
            float ch = (float) Math.floor((bottom - 6 - top - (rows - 1) * 8) / rows / 2) * 2;
            int per = cols * rows;
            pages = Math.max(1, (n + per - 1) / per);
            page = Math.max(0, Math.min(page, pages - 1));
            for (int kk = 0; kk < per; kk++) {
                int i = page * per + kk;
                if (i >= n) break;
                float x = 16 + (kk % cols) * (cw + 8), yy = top + (kk / cols) * (ch + 8);
                d.draw(i, x, yy, cw, ch);
            }
        }

        /** Page buttons (when there is more than one page) and the hint, at the bottom. */
        private void footer(float y, String hint) {
            float W = ui.vw;
            float x = 16;
            if (pages > 1) {
                if (button(x, y, 56, 34, "<", false)) page = Math.max(0, page - 1);
                String pg = (page + 1) + "/" + pages;
                float pw = Math.max(56, ui.textW(F_BOLD, 16, pg, 1) + 12);
                ui.outlined(F_BOLD, 16, even(x + 64 + (pw - ui.textW(F_BOLD, 16, pg, 1)) / 2), y + 8, rgb(K_TEXT_Y), pg, 1, 2, K_NAVY);
                if (button(x + 72 + pw, y, 56, 34, ">", false)) page = Math.min(pages - 1, page + 1);
                x += 72 + pw + 56 + 16;
            }
            float hw = W - 16 - x;
            if (hw <= 40) return;
            String h1 = fit(F_REG, 16, hint, 0, hw);
            String rest = h1.length() < hint.length() ? hint.substring(h1.length()).trim() : "";
            if (rest.isEmpty()) {
                ui.text(F_REG, 16, x, y + 10, rgb(K_PALE), h1, 0);
            } else {
                ui.text(F_REG, 16, x, y, rgb(K_PALE), h1, 0);
                ui.text(F_REG, 16, x, y + 18, rgb(K_PALE), fit(F_REG, 16, rest, 0, hw), 0);
            }
        }

        // ---------------------------------------------------------------- parts

        /** The part groups as chips (flowing in rows) with FIND; returns the bottom. */
        private float partChips(float y) {
            float W = ui.vw, x = 16, h = 26;
            boolean build = ed.view == unleashed.editor.EditorViews.View.BUILD;
            List<String> labels = new ArrayList<>();
            labels.add("FIRST"); // pinned + recent, then all
            for (Object g : groups(build)) labels.add(chipLabel(g));
            String find = query.isEmpty() ? "FIND" : "FIND: " + query.toUpperCase(Locale.ROOT);
            for (int i = 0; i < labels.size(); i++) {
                String l = labels.get(i);
                float w = chipW(l);
                if (x + w > W - 16) {
                    x = 16;
                    y += h + 6;
                }
                if (chip(x, y, w, h, l, query.isEmpty() && group == i - 1)) {
                    group = i - 1;
                    query = "";
                }
                x += w + 6;
            }
            float fw = Math.min(W - 32, chipW(find) + 28);
            if (x + fw > W - 16) {
                x = 16;
                y += h + 6;
            }
            if (chip(x, y, fw, h, "", !query.isEmpty())) {
                ed.host.askText("FIND A PART (A NAME OR WHAT IT DOES)", query, q -> {
                    if (q != null) query = q.trim();
                    postInvalidate();
                });
            }
            icon(Icons.Icon.FIND, x + 6, y + 1, rgb(query.isEmpty() ? K_PALE : K_TEXT_Y));
            ui.clip(x + 32, y, fw - 34, h);
            ui.text(F_REG, 16, x + 32, even(y + (h - 16) / 2), rgb(query.isEmpty() ? K_PALE : K_TEXT_Y), fit(F_REG, 16, find, 0, fw - 36), 0);
            ui.noclip();
            return y + h + 10;
        }

        /** The groups the tray uses in this view: BUILD's part groups, PRO's object categories (with parts). */
        private static List<Object> groups(boolean build) {
            List<Object> out = new ArrayList<>();
            if (build) {
                out.addAll(BuildParts.groups());
            } else {
                for (Palettes.Category c : Palettes.Category.values()) if (!Palettes.inCategory(c).isEmpty()) out.add(c);
            }
            return out;
        }

        /** A chip's word for a group: its title's first word ("SPRINGS & BOOSTERS" -> "SPRINGS"). */
        private static String chipLabel(Object g) {
            String t = g instanceof BuildParts.Group ? ((BuildParts.Group) g).title : ((Palettes.Category) g).title;
            if (g == BuildParts.Group.GOAL) return "GOAL";
            if (g == BuildParts.Group.TOOLS) return "TOOLS";
            int amp = t.indexOf(" &");
            return amp > 0 ? t.substring(0, amp) : t;
        }

        /** The parts the panel lists: pinned and recent first (FIRST), a group, or a search. */
        private List<Palettes.ObjectEntry> objects() {
            List<Palettes.ObjectEntry> out = new ArrayList<>();
            List<Palettes.ObjectEntry> pinned = pins.list();
            if (!query.isEmpty()) {
                for (Palettes.ObjectEntry e : pinned) if (e.matches(query)) out.add(e);
                for (Palettes.ObjectEntry e : Palettes.filter(query)) if (!out.contains(e)) out.add(e);
                return out;
            }
            boolean build = ed.view == unleashed.editor.EditorViews.View.BUILD;
            List<Object> gs = groups(build);
            if (group >= gs.size()) group = -1;
            List<Palettes.ObjectEntry> all;
            if (group < 0) {
                out.addAll(pins.withRecent(ed.recentParts.recent()));
                all = new ArrayList<>();
                if (build) for (Object g : gs) all.addAll(BuildParts.parts((BuildParts.Group) g));
                else all.addAll(Palettes.filter(""));
            } else {
                Object g = gs.get(group);
                all = build ? BuildParts.parts((BuildParts.Group) g) : Palettes.inCategory((Palettes.Category) g);
                for (Palettes.ObjectEntry e : pinned) if (all.contains(e)) out.add(e);
            }
            for (Palettes.ObjectEntry e : all) if (!out.contains(e)) out.add(e);
            return out;
        }

        private void partCell(Palettes.ObjectEntry e, float x, float y, float cw, float ch) {
            int st = ui.widget(x, y, cw, ch);
            boolean sel = e == ed.objectBrush;
            ui.rect(x, y, cw, ch, rgb(0x0E1A40));
            // the picture on the left in a square, at one frame pixel a pixel (2 virtual units) where it
            // fits, else exactly half; a part still too big shows its middle. The name on the right.
            Bitmap t = ed.objectThumb(e);
            float box = ch - 8;
            float s2 = t.getWidth() * 2 <= box && t.getHeight() * 2 <= box ? 2 : 1;
            float dw = t.getWidth() * s2, dh = t.getHeight() * s2;
            float dx = even(x + 4 + (box - dw) / 2), dy = even(y + 4 + (box - dh) / 2);
            ui.clip(x + 4, y + 4, box, box);
            ui.c.drawBitmap(t, new Rect(0, 0, t.getWidth(), t.getHeight()), new RectF(dx, dy, dx + dw, dy + dh), sharp);
            ui.noclip();
            float nx = x + box + 10, nw = cw - box - 14;
            String n1 = fit(F_REG, 16, e.name, 0, nw);
            String rest = n1.length() < e.name.length() ? e.name.substring(n1.length()).trim() : "";
            float ny = even(y + (ch - (rest.isEmpty() ? 16 : 34)) / 2);
            ui.text(F_REG, 16, nx, ny, rgb(0xFFFFFF), n1, 0);
            if (!rest.isEmpty()) ui.text(F_REG, 16, nx, ny + 18, rgb(0xFFFFFF), fit(F_REG, 16, rest, 0, nw), 0);
            if (pins.pinned(e)) {
                // a yellow corner with the pin
                for (int j = 0; j < 14; j++) ui.rect(x + cw - 2 * (14 - j), y + 2 * j, 2 * (14 - j), 2, rgb(K_YELLOW));
                icon(Icons.Icon.PIN, x + cw - 26, y + 2, rgb(K_NAVY));
            }
            edge(x, y, cw, ch, sel || (st & 1) != 0);
            cellRects.add(new float[] {x, y, cw, ch});
            cellItems.add(e);
            if ((st & 2) != 0) {
                ed.objectBrush = e;
                if (ed.tool != EditorView.T_RINGS || e.template.kind != 6) ed.tool = EditorView.T_OBJECT;
                ed.toast(e.help);
                ed.invalidate();
            }
        }

        // ---------------------------------------------------------------- tiles and stamps

        /** ALL / SOLID / SLOPES / DEADLY / DECOR and the corner marks' legend; returns the bottom. */
        private float tileChips(float y) {
            float x = 16, h = 26;
            for (Palettes.TileGroup g : Palettes.TileGroup.values()) {
                float w = chipW(g.title) + (g == Palettes.TileGroup.ALL ? 0 : 12);
                if (chip(x, y, w, h, g.title, tileGroup == g)) tileGroup = g;
                if (g != Palettes.TileGroup.ALL) {
                    int c = g == Palettes.TileGroup.SOLID ? Palettes.markColour(Shapes.SOLID) : g == Palettes.TileGroup.DEADLY ? Palettes.markColour(Shapes.DEADLY)
                            : g == Palettes.TileGroup.SLOPES ? Palettes.markColour(Shapes.SLOPE_UP) : 0;
                    if (c != 0) ui.rect(x + 4, y + 4, 6, 6, c);
                }
                x += w + 6;
            }
            y += h + 6;
            String legend = fit(F_REG, 16, Palettes.LEGEND, 0, ui.vw - 32);
            ui.text(F_REG, 16, 16, y, rgb(K_PALE), legend, 0);
            return y + 24;
        }

        private void tileCell(Palettes.TileEntry e, int layer, float x, float y, float cw, float ch) {
            int st = ui.widget(x, y, cw, ch);
            Editor.Layer l = layer == 1 ? Editor.Layer.STAGE : Editor.Layer.BACKGROUND;
            boolean sel = ed.editor.brushTile == e.tile && ed.editor.layer == l;
            ui.rect(x, y, cw, ch, rgb(0x0E1A40));
            Bitmap t = ed.tileThumb(layer, e.tile);
            float ds = Math.min(2f * t.getWidth(), (float) Math.floor(Math.min(cw, ch) - 8));
            float dx = even(x + (cw - ds) / 2), dy = even(y + (ch - ds) / 2);
            ui.c.drawBitmap(t, new Rect(0, 0, t.getWidth(), t.getHeight()), new RectF(dx, dy, dx + ds, dy + ds), sharp);
            if (layer == 1) {
                int c = Palettes.markColour(e.shape);
                if (c != 0) ui.rect(dx, dy, 6, 6, c); // the corner mark, as the tray draws it
            }
            edge(x, y, cw, ch, sel || (st & 1) != 0);
            cellRects.add(new float[] {x, y, cw, ch});
            cellItems.add(e);
            if ((st & 2) != 0) {
                ed.editor.layer = l;
                ed.editor.brushTile = e.tile;
                if (ed.tool != EditorView.T_FILL) ed.tool = EditorView.T_PAINT;
                ed.invalidate();
            }
        }

        private void stampCell(int i, float x, float y, float cw, float ch) {
            int st = ui.widget(x, y, cw, ch);
            unleashed.editor.Stamp stp = ed.stamps.get(i);
            ui.rect(x, y, cw, ch, rgb(0x0E1A40));
            ui.outlined(F_BOLD, 16, x + 8, y + 8, rgb(stp.builtIn ? K_TEXT_Y : 0x50FFA0), fit(F_BOLD, 16, stp.name, 1, cw - 16), 1, 2, K_NAVY);
            ui.text(F_REG, 16, x + 8, y + 30, rgb(K_PALE), stp.cols() + "x" + stp.rows() + (stp.builtIn ? "" : "  MINE"), 0);
            edge(x, y, cw, ch, stp == ed.stampBrush || (st & 1) != 0);
            cellRects.add(new float[] {x, y, cw, ch});
            cellItems.add(stp);
            if ((st & 2) != 0) {
                ed.pickItem(i);
                ed.invalidate();
            }
        }

        /** The yellow edge of a cell that is taken or under the finger. */
        private void edge(float x, float y, float cw, float ch, boolean on) {
            if (!on) return;
            int c = rgb(K_YELLOW);
            ui.rect(x, y, cw, 4, c);
            ui.rect(x, y + ch - 4, cw, 4, c);
            ui.rect(x, y, 4, ch, c);
            ui.rect(x + cw - 4, y, 4, ch, c);
        }

        /** One of our 12 x 12 icons in one colour at whole frame pixels (2 virtual units a pixel). */
        private void icon(Icons.Icon which, float x, float y, int argb) {
            int[] px = Icons.mono(which, argb);
            x = even(x);
            y = even(y);
            for (int j = 0; j < Icons.SIZE; j++) {
                for (int i = 0; i < Icons.SIZE; i++) {
                    int c = px[j * Icons.SIZE + i];
                    if (c != 0) ui.rect(x + 2 * i, y + 2 * j, 2, 2, c);
                }
            }
        }
    }
}
