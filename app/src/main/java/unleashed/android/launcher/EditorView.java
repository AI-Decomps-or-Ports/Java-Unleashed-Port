package unleashed.android.launcher;

import static unleashed.android.launcher.Ui.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import unleashed.advance.game.AdvanceSession;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;
import unleashed.editor.Art;
import unleashed.editor.ChunkRenderer;
import unleashed.editor.DocObject;
import unleashed.editor.DocPath;
import unleashed.editor.Editor;
import unleashed.editor.Palettes;
import unleashed.editor.Section;
import unleashed.editor.Sections;
import unleashed.editor.Shapes;
import unleashed.editor.StageDoc;
import unleashed.editor.TestPlay;
import unleashed.editor.Validator;

/**
 * The phone stage editor (docs/EDITOR.md), drawn in the launcher's game style (Ui's palette,
 * Silkscreen, half-resolution chrome with sharp pixels) over the stage, which is drawn at the
 * screen's own resolution. Touch: one finger uses the tool (tap or drag), two fingers pan and
 * pinch-zoom, a long press selects the object under the finger (and opens its inspector) or starts
 * a rectangle selection. The tray at the bottom holds the tiles, background tiles, collision
 * shapes, objects and sections. PLAY test-plays the stage from the middle of the view with the
 * Advance runner and on-screen buttons (controllers work too).
 */
final class EditorView extends View {
    interface Host {
        /** Leave the editor. */
        void close();

        /** Save the document; null file name = a new file. Returns the name saved, or null. */
        String save(StageDoc doc, String name);

        /** The saved stage files, newest first. */
        List<String> files();

        StageDoc open(String name);

        void share(String name);

        void importFile();

        void vibrate();
    }

    final Ui ui;
    final Host host;
    final Editor editor;
    final ChunkRenderer renderer = new ChunkRenderer(96);
    final TestPlay.Built built = new TestPlay.Built();
    String fileName;
    int savedVersion;

    // ---- view
    float viewX, viewY;    // stage pixel at the screen's top-left
    float zoom = 3;        // screen pixels per stage pixel
    boolean showCollision, showLayers, showGrid = true;

    // ---- tools and tray
    static final int T_PAINT = 0, T_ERASE = 1, T_FILL = 2, T_SELECT = 3, T_OBJECT = 4;
    static final String[] TOOL_NAMES = {"PAINT", "ERASE", "FILL", "SELECT", "OBJECT"};
    int tool = T_PAINT;
    static final int TAB_TILES = 0, TAB_BG = 1, TAB_SHAPES = 2, TAB_OBJECTS = 3, TAB_SECTIONS = 4;
    static final String[] TAB_NAMES = {"TILES", "BG", "SHAPES", "OBJECTS", "SECTIONS"};
    int tab = TAB_TILES;
    float trayScroll;
    Palettes.ObjectEntry objectBrush;
    int sectionIndex;
    Sections.Mode addMode = Sections.Mode.RUNWAY;
    int addWidth = 40;
    boolean inspectorOpen;
    int paramStep = 1;

    // ---- dialogs
    static final int M_NONE = 0, M_FILE = 1, M_OPEN = 2, M_CHECK = 3, M_NEW = 4;
    int modal;
    String checkText = "";
    List<String> fileList = new ArrayList<>();
    String toast = "";
    long toastUntil;

    // ---- test-play
    AdvanceSession session;
    private javax.microedition.lcdui.Image playImage;
    private Bitmap playBitmap;
    private int[] playPx;
    private long playStartNs;
    private int playUpdates;
    final unleashed.android.input.InputRouter router;
    final unleashed.android.input.ControllerInput controllers;
    private final Map<Integer, Integer> padDown = new HashMap<>();

    // ---- drawing
    private Bitmap frame;
    private Canvas frameCanvas;
    private final Paint blit = new Paint();
    private final Paint stagePaint = new Paint();
    private final Paint line = new Paint();
    private final Map<Long, Object[]> pieces = new HashMap<>();
    private final Map<Integer, Bitmap> tileThumbs = new HashMap<>();
    private final Map<String, Bitmap> objectThumbs = new HashMap<>();

    EditorView(Context ctx, Host host, StageDoc doc) {
        super(ctx);
        this.host = host;
        ui = new Ui(ctx.getAssets());
        editor = new Editor(doc);
        setFocusable(true);
        setFocusableInTouchMode(true);
        blit.setFilterBitmap(false);
        stagePaint.setFilterBitmap(false);
        stagePaint.setAntiAlias(false);
        line.setStyle(Paint.Style.STROKE);
        line.setAntiAlias(false);
        router = new unleashed.android.input.InputRouter((code, down) -> {
            if (session != null) session.keyEvent(code, down);
        });
        controllers = new unleashed.android.input.ControllerInput(router, unleashed.android.input.KeyMap.defaults(), this::stopPlay);
        savedVersion = editor.version();
    }

    void toast(String s) {
        toast = s;
        toastUntil = SystemClock.uptimeMillis() + 2400;
    }

    // ======================================================================== layout (virtual units)

    static final float TOP = 52, TRAY = 150, TOOLS_W = 84;

    float trayTop() {
        return 540 - TRAY;
    }

    boolean inStage(float vx, float vy) {
        if (inspectorOpen && vy > inspectorTop()) return false;
        return vx > TOOLS_W && vy > TOP && vy < trayTop();
    }

    float inspectorTop() {
        return 228;
    }

    /** Screen px per virtual unit. */
    float unit() {
        return getHeight() / 540f;
    }

    // ======================================================================== view

    void fit() {
        StageDoc d = editor.doc();
        float stageH = (trayTop() - TOP) * unit();
        int h = Math.max(16, d.heightTiles() * 16);
        zoom = Math.max(0.25f, Math.min(4, stageH / h));
        List<Object[]> st = d.all(Kind.PLAYER_START);
        float cx = 0, cy = h / 2f;
        if (!st.isEmpty()) {
            Section s = (Section) st.get(0)[0];
            DocObject o = (DocObject) st.get(0)[1];
            cx = s.px() + o.x;
        }
        centreOn(cx, cy);
        // don't leave the stage's left end in the middle of the screen
        float left = (TOOLS_W + 12) * unit();
        if (screenX(0) > left) viewX = -left / zoom;
    }

    void centreOn(float x, float y) {
        float midX = (TOOLS_W + (ui.vw - TOOLS_W) / 2) * unit(), midY = (TOP + (trayTop() - TOP) / 2) * unit();
        viewX = x - midX / zoom;
        viewY = y - midY / zoom;
        invalidate();
    }

    /** The stage pixel in the middle of the stage area. */
    int[] centre() {
        float midX = (TOOLS_W + (ui.vw - TOOLS_W) / 2) * unit(), midY = (TOP + (trayTop() - TOP) / 2) * unit();
        return new int[] {Math.round(viewX + midX / zoom), Math.round(viewY + midY / zoom)};
    }

    int stageX(float sx) {
        return (int) Math.floor(viewX + sx / zoom);
    }

    int stageY(float sy) {
        return (int) Math.floor(viewY + sy / zoom);
    }

    float screenX(float x) {
        return (x - viewX) * zoom;
    }

    float screenY(float y) {
        return (y - viewY) * zoom;
    }

    // ======================================================================== input

    private static final int G_NONE = 0, G_UI = 1, G_STAGE = 2, G_TRAY = 3, G_PLAY = 4;
    private int gesture;
    private float downX, downY, lastX, lastY;
    private long downTime;
    private boolean strokeStarted, multi, longPressed, moved;
    private float pinchDist, pinchZoom, pinchFX, pinchFY, pinchVX, pinchVY;
    private DocObject dragObject;
    private int dragDX, dragDY;
    private int[] selAnchor;
    private float trayDown;
    static final long LONG_PRESS_MS = 450;
    static final float SLOP = 10;

    /** The main thread's handler (View.postDelayed waits until the view is attached). */
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable longPress = () -> {
        if (gesture == G_STAGE && !multi && !moved && !strokeStarted) onLongPress();
    };

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (session != null) {
            playTouch(e);
            return true;
        }
        float vx = e.getX() / Math.max(0.01f, ui.scale), vy = e.getY() / Math.max(0.01f, ui.scale);
        if (action == MotionEvent.ACTION_DOWN) {
            gesture = G_UI;
            if (modal == M_NONE && !onWidget(vx, vy)) {
                if (inStage(vx, vy)) gesture = G_STAGE;
                else if (!inspectorOpen && vy > trayTop() + 36 && tab != TAB_SECTIONS) gesture = G_TRAY;
            }
            downX = lastX = e.getX();
            downY = lastY = e.getY();
            downTime = SystemClock.uptimeMillis();
            strokeStarted = multi = longPressed = moved = false;
            dragObject = null;
            selAnchor = null;
            trayDown = trayScroll;
            if (gesture == G_STAGE) {
                handler.removeCallbacks(longPress);
                handler.postDelayed(longPress, LONG_PRESS_MS);
                stageDown(e.getX(), e.getY());
            }
        }
        switch (gesture) {
            case G_UI:
                ui.touch(action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP ? MotionEvent.ACTION_MOVE : action, e.getX(), e.getY());
                break;
            case G_STAGE:
                stageTouch(e, action);
                break;
            case G_TRAY:
                trayTouch(e, action);
                break;
            default:
                break;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            handler.removeCallbacks(longPress);
            gesture = G_NONE;
        }
        invalidate();
        return true;
    }

    private boolean onWidget(float vx, float vy) {
        for (RectF r : ui.lastFocusables) if (r.contains(vx, vy)) return true;
        return false;
    }

    private void stageDown(float x, float y) {
        int sx = stageX(x), sy = stageY(y);
        if (tool == T_OBJECT || tool == T_SELECT || inspectorOpen) {
            DocObject o = editor.objectAt(sx, sy);
            if (o != null && (o == editor.selectedObject || tool == T_OBJECT)) {
                dragObject = o;
                dragDX = dragDY = 0;
            }
        }
    }

    private void stageTouch(MotionEvent e, int action) {
        if (action == MotionEvent.ACTION_POINTER_DOWN && e.getPointerCount() == 2) {
            // a second finger: pan and zoom (a stroke just started is taken back)
            if (strokeStarted) {
                editor.history.end();
                editor.history.undo();
                strokeStarted = false;
            }
            if (dragObject != null && (dragDX != 0 || dragDY != 0)) {
                editor.history.end();
            }
            dragObject = null;
            multi = true;
            handler.removeCallbacks(longPress);
            pinchStart(e);
            return;
        }
        if (multi) {
            if (action == MotionEvent.ACTION_MOVE && e.getPointerCount() >= 2) pinchMove(e);
            if (action == MotionEvent.ACTION_POINTER_UP) {
                // keep panning with the finger that stays? stop instead: simpler and predictable
                pinchDist = 0;
            }
            return;
        }
        float x = e.getX(), y = e.getY();
        if (action == MotionEvent.ACTION_MOVE) {
            if (Math.hypot(x - downX, y - downY) > SLOP * unit()) moved = true;
            if (!moved && !longPressed) return;
            if (longPressed && selAnchor != null) {
                editor.select(selAnchor[0], selAnchor[1], Math.floorDiv(stageX(x), 16), Math.floorDiv(stageY(y), 16));
                return;
            }
            if (dragObject != null) {
                int step = Math.max(1, editor.snap);
                int dx = Math.round((x - downX) / zoom) - dragDX, dy = Math.round((y - downY) / zoom) - dragDY;
                if (Math.abs(dx) >= step || Math.abs(dy) >= step) {
                    if (dragDX == 0 && dragDY == 0) editor.history.begin("move object");
                    int mx = dx / step * step, my = dy / step * step;
                    editor.move(dragObject, mx, my);
                    dragDX += mx;
                    dragDY += my;
                }
                return;
            }
            switch (tool) {
                case T_PAINT:
                case T_ERASE:
                    if (!strokeStarted) {
                        editor.history.begin(tool == T_PAINT ? "paint" : "erase");
                        strokeStarted = true;
                        applyAt(downX, downY);
                    }
                    // fill in the cells between the last point and this one
                    float d = (float) Math.hypot(x - lastX, y - lastY);
                    int n = Math.max(1, (int) (d / Math.max(1, 8 * zoom)));
                    for (int i = 1; i <= n; i++) applyAt(lastX + (x - lastX) * i / n, lastY + (y - lastY) * i / n);
                    break;
                case T_SELECT:
                    if (selAnchor == null) selAnchor = new int[] {Math.floorDiv(stageX(downX), 16), Math.floorDiv(stageY(downY), 16)};
                    editor.select(selAnchor[0], selAnchor[1], Math.floorDiv(stageX(x), 16), Math.floorDiv(stageY(y), 16));
                    break;
                default:
                    // OBJECT and FILL: one finger drags the view
                    viewX -= (x - lastX) / zoom;
                    viewY -= (y - lastY) / zoom;
                    break;
            }
            lastX = x;
            lastY = y;
            return;
        }
        if (action == MotionEvent.ACTION_UP) {
            if (strokeStarted) {
                editor.history.end();
                strokeStarted = false;
                return;
            }
            if (dragObject != null && (dragDX != 0 || dragDY != 0)) {
                editor.history.end();
                return;
            }
            if (longPressed || moved) return;
            tap(x, y);
        }
    }

    private void applyAt(float x, float y) {
        int tx = Math.floorDiv(stageX(x), 16), ty = Math.floorDiv(stageY(y), 16);
        if (tool == T_PAINT) editor.paint(tx, ty);
        else editor.erase(tx, ty);
    }

    private void tap(float x, float y) {
        int sx = stageX(x), sy = stageY(y), tx = Math.floorDiv(sx, 16), ty = Math.floorDiv(sy, 16);
        switch (tool) {
            case T_PAINT:
            case T_ERASE:
                boolean ok = tool == T_PAINT ? editor.paint(tx, ty) : editor.erase(tx, ty);
                if (!ok) toast("OUTSIDE EVERY SECTION");
                break;
            case T_FILL:
                toast("FILLED " + editor.fill(tx, ty) + " CELLS");
                break;
            case T_SELECT: {
                DocObject o = editor.objectAt(sx, sy);
                editor.clearSelection();
                selectObject(o);
                break;
            }
            case T_OBJECT: {
                DocObject o = editor.objectAt(sx, sy);
                if (o != null) {
                    selectObject(o);
                } else if (objectBrush != null) {
                    DocObject p = editor.place(objectBrush, sx, sy);
                    toast(p == null ? "OUTSIDE EVERY SECTION" : "PLACED " + objectBrush.name);
                } else {
                    toast("CHOOSE AN OBJECT IN THE TRAY");
                }
                break;
            }
            default:
                break;
        }
    }

    void selectObject(DocObject o) {
        editor.selectedObject = o;
        inspectorOpen = o != null;
    }

    private void onLongPress() {
        longPressed = true;
        host.vibrate();
        int sx = stageX(downX), sy = stageY(downY);
        DocObject o = editor.objectAt(sx, sy);
        if (o != null) {
            editor.clearSelection();
            selectObject(o);
            dragObject = o;
            dragDX = dragDY = 0;
            toast(Palettes.name(o) + ": DRAG TO MOVE");
        } else {
            selectObject(null);
            selAnchor = new int[] {Math.floorDiv(sx, 16), Math.floorDiv(sy, 16)};
            editor.select(selAnchor[0], selAnchor[1], selAnchor[0], selAnchor[1]);
        }
        invalidate();
    }

    private void pinchStart(MotionEvent e) {
        float x0 = e.getX(0), y0 = e.getY(0), x1 = e.getX(1), y1 = e.getY(1);
        pinchDist = (float) Math.max(1, Math.hypot(x1 - x0, y1 - y0));
        pinchZoom = zoom;
        pinchFX = (x0 + x1) / 2;
        pinchFY = (y0 + y1) / 2;
        pinchVX = viewX + pinchFX / zoom;
        pinchVY = viewY + pinchFY / zoom;
    }

    private void pinchMove(MotionEvent e) {
        if (pinchDist <= 0) {
            pinchStart(e);
            return;
        }
        float x0 = e.getX(0), y0 = e.getY(0), x1 = e.getX(1), y1 = e.getY(1);
        float d = (float) Math.max(1, Math.hypot(x1 - x0, y1 - y0));
        zoom = Math.max(0.25f, Math.min(16, pinchZoom * d / pinchDist));
        float fx = (x0 + x1) / 2, fy = (y0 + y1) / 2;
        viewX = pinchVX - fx / zoom;
        viewY = pinchVY - fy / zoom;
    }

    private void trayTouch(MotionEvent e, int action) {
        float vx = e.getX() / ui.scale, vy = e.getY() / ui.scale;
        if (action == MotionEvent.ACTION_MOVE) {
            if (Math.hypot(e.getX() - downX, e.getY() - downY) > SLOP * unit()) moved = true;
            if (moved) trayScroll = Math.max(0, trayDown - (e.getX() - downX) / ui.scale);
        } else if (action == MotionEvent.ACTION_UP && !moved) {
            trayPick(vx, vy);
        }
    }

    // ---- keys (keyboards and controllers: play mode and back)

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (session != null) return controllers.onKeyEvent(event) || super.onKeyDown(keyCode, event);
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE || keyCode == KeyEvent.KEYCODE_BUTTON_B) {
            back();
            return true;
        }
        if (ui.key(keyCode)) {
            invalidate();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (session != null) return controllers.onKeyEvent(event) || super.onKeyUp(keyCode, event);
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (session != null && controllers.onGenericMotionEvent(event)) return true;
        return super.onGenericMotionEvent(event);
    }

    /** Back: leaves play, closes a dialog or the inspector, or leaves the editor. */
    void back() {
        if (session != null) stopPlay();
        else if (modal != M_NONE) modal = M_NONE;
        else if (inspectorOpen) { inspectorOpen = false; editor.selectedObject = null; }
        else if (editor.selection() != null) editor.clearSelection();
        else host.close();
        invalidate();
    }

    // ======================================================================== drawing

    @Override
    protected void onDraw(Canvas canvas) {
        int vh = getHeight(), vwPx = getWidth();
        if (vh <= 0 || vwPx <= 0) return;
        if (session != null) {
            drawPlay(canvas);
            return;
        }
        canvas.drawColor(0xFF10101A);
        drawStage(canvas);
        int fh = 270, fw = Math.max(1, Math.round(270f * vwPx / vh));
        if (frame == null || frame.getWidth() != fw || frame.getHeight() != fh) {
            frame = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888);
            frameCanvas = new Canvas(frame);
        }
        frameCanvas.drawColor(0, PorterDuff.Mode.CLEAR);
        ui.begin(frameCanvas, fw, fh, vh);
        boolean back = ui.back;
        if (modal != M_NONE) {
            ui.inert = true;
            chrome();
            ui.inert = false;
            drawModal();
        } else {
            chrome();
        }
        drawToast();
        ui.end();
        canvas.drawBitmap(frame, new Rect(0, 0, fw, fh), new Rect(0, 0, vwPx, vh), blit);
        if (back) back();
    }

    private Bitmap piece(int view, int cx, int cy) {
        Stage b = view == ChunkRenderer.LAYERS ? built.get(editor) : null;
        int[] px = renderer.piece(editor.doc(), view, cx, cy, b);
        if (px == null) return null;
        long key = ((long) view << 56) ^ ((long) (cy & 0xFFFFFF) << 28) ^ (cx & 0xFFFFFFF);
        Object[] e = pieces.get(key);
        if (e != null && e[0] == px) return (Bitmap) e[1];
        Bitmap bm = e != null && e[1] != null ? (Bitmap) e[1] : Bitmap.createBitmap(ChunkRenderer.SIZE, ChunkRenderer.SIZE, Bitmap.Config.ARGB_8888);
        bm.setPixels(px, 0, ChunkRenderer.SIZE, 0, 0, ChunkRenderer.SIZE, ChunkRenderer.SIZE);
        if (pieces.size() > 200) pieces.clear();
        pieces.put(key, new Object[] {px, bm});
        return bm;
    }

    private void drawStage(Canvas c) {
        StageDoc doc = editor.doc();
        int w = getWidth(), h = getHeight();
        int s = ChunkRenderer.SIZE;
        int cx0 = (int) Math.floor(viewX / s), cx1 = (int) Math.floor((viewX + w / zoom) / s);
        int cy0 = (int) Math.floor(viewY / s), cy1 = (int) Math.floor((viewY + h / zoom) / s);
        int sw = doc.widthTiles() * 16, sh = doc.heightTiles() * 16;
        Rect src = new Rect(0, 0, s, s);
        RectF dst = new RectF();
        for (int cy = Math.max(0, cy0); cy <= cy1 && cy * s < sh; cy++) {
            for (int cx = Math.max(0, cx0); cx <= cx1 && cx * s < sw; cx++) {
                dst.set(screenX(cx * s), screenY(cy * s), screenX((cx + 1) * s), screenY((cy + 1) * s));
                Bitmap p = piece(ChunkRenderer.PICTURE, cx, cy);
                if (p != null) c.drawBitmap(p, src, dst, stagePaint);
                if (showCollision) {
                    p = piece(ChunkRenderer.COLLISION, cx, cy);
                    if (p != null) c.drawBitmap(p, src, dst, stagePaint);
                }
                if (showLayers) {
                    p = piece(ChunkRenderer.LAYERS, cx, cy);
                    if (p != null) c.drawBitmap(p, src, dst, stagePaint);
                }
            }
        }
        float u = unit();
        if (showGrid && zoom >= 3) {
            line.setColor(0x1CFFFFFF);
            line.setStrokeWidth(1);
            for (Section sec : doc.sections) {
                for (int tx = 0; tx <= sec.cols; tx++) {
                    float x = screenX(sec.px() + tx * 16);
                    if (x >= 0 && x <= w) c.drawLine(x, screenY(sec.py()), x, screenY(sec.py() + sec.heightPx()), line);
                }
                for (int ty = 0; ty <= sec.rows; ty++) {
                    float y = screenY(sec.py() + ty * 16);
                    if (y >= 0 && y <= h) c.drawLine(screenX(sec.px()), y, screenX(sec.px() + sec.widthPx()), y, line);
                }
            }
        }
        if (showCollision) {
            line.setStrokeWidth(Math.max(2, u * 1.5f));
            for (Section sec : doc.sections) {
                for (DocPath p : sec.paths) {
                    for (int i = 0; i + 1 < p.points(); i++) {
                        int f = (p.flags & 0x8000) != 0 ? p.segFlags[i] : 0;
                        line.setColor((p.flags & 0x1000) != 0 ? 0xFF40E0FF : (f & 0x200) != 0 ? 0xFFFFE040 : (f & 0x100) != 0 && (f & 0x8000) == 0 ? 0xFFFF9030 : 0xFFFFFFFF);
                        c.drawLine(screenX(sec.px() + p.xs[i]), screenY(sec.py() + p.ys[i]), screenX(sec.px() + p.xs[i + 1]), screenY(sec.py() + p.ys[i + 1]), line);
                    }
                }
            }
        }
        if (showLayers) {
            line.setStrokeWidth(Math.max(2, u));
            line.setColor(0xFF50FFA0);
            for (StageObject o : built.get(editor).objects()) {
                if (o.kind != Kind.LAYER_SWITCH) continue;
                c.drawRect(screenX(o.x - o.param(0, 16) / 2f), screenY(o.y - o.param(1, 64)), screenX(o.x + o.param(0, 16) / 2f), screenY(o.y), line);
            }
        }
        // regions, the selected object, sections, the selection
        line.setStrokeWidth(Math.max(2, u));
        for (Section sec : doc.sections) {
            for (DocObject o : sec.objects) {
                int[] r = o.region();
                if (r == null) continue;
                line.setColor(o.kind == Kind.GOAL ? 0xFFFFD020 : o.kind == Kind.LAYER_SWITCH ? 0xFF50FFA0 : o.kind == Kind.HAZARD ? 0xFFF040F0
                        : o.param(0, -1) == StageObject.BEHAVIOR_WATER ? 0xFF3090FF : 0x80A0A0C0);
                c.drawRect(screenX(sec.px() + r[0]), screenY(sec.py() + r[1]), screenX(sec.px() + r[2]), screenY(sec.py() + r[3]), line);
            }
        }
        DocObject sel = editor.selectedObject;
        Section ss = sel == null ? null : editor.sectionOf(sel);
        if (ss != null) {
            int[] b = Art.bounds(sel);
            line.setColor(0xFFF8EA04);
            line.setStrokeWidth(Math.max(3, u * 2));
            c.drawRect(screenX(ss.px() + sel.x + b[0]) - 3, screenY(ss.py() + sel.y + b[1]) - 3, screenX(ss.px() + sel.x + b[2] + 1) + 3,
                    screenY(ss.py() + sel.y + b[3] + 1) + 3, line);
        }
        line.setStrokeWidth(Math.max(2, u * 1.5f));
        for (Section sec : doc.sections) {
            line.setColor(0xFF03A1FB);
            c.drawRect(screenX(sec.px()), screenY(sec.py()), screenX(sec.px() + sec.widthPx()), screenY(sec.py() + sec.heightPx()), line);
        }
        int[] r = editor.selection();
        if (r != null) {
            Paint fill = new Paint();
            fill.setColor(0x30FFFFFF);
            c.drawRect(screenX(r[0] * 16), screenY(r[1] * 16), screenX((r[2] + 1) * 16), screenY((r[3] + 1) * 16), fill);
            line.setColor(0xFFFFFFFF);
            c.drawRect(screenX(r[0] * 16), screenY(r[1] * 16), screenX((r[2] + 1) * 16), screenY((r[3] + 1) * 16), line);
        }
    }

    // ---- the game-style pieces (as LauncherView's)

    void bar(float x, float y, float w, float h) {
        ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        ui.rect(x, y, w, h, rgb(K_AZURE));
        ui.rect(x, y + h * 0.62f, w, h * 0.38f, rgb(K_AZURE_DK));
        ui.rect(x, y, w, 2, rgb(0xA9D6FD));
    }

    boolean button(float x, float y, float w, float h, String label, boolean on) {
        int s = ui.widget(x, y, w, h);
        boolean sel = (s & 1) != 0;
        if (sel || on) {
            ui.rect(x - 4, y - 4, w + 8, h + 8, rgb(on ? K_YELLOW : K_TEXT_Y));
            ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        } else {
            ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        }
        ui.rect(x, y, w, h, rgb(K_BEVEL));
        ui.rect(x + 2, y + 2, w - 4, h - 4, rgb(on ? K_AZURE_DK2 : K_AZURE));
        ui.rect(x + 2, y + h - 8, w - 4, 6, rgb(on ? K_NAVY : K_AZURE_DK));
        float fs = 16;
        float tw = ui.textW(F_BOLD, fs, label, 1);
        ui.outlined(F_BOLD, fs, x + (w - tw) / 2, y + (h - fs * 1.1f) / 2, rgb(on ? K_TEXT_Y : 0xFFFFFF), label, 1, 2, K_NAVY);
        return (s & 2) != 0;
    }

    void panel(float x, float y, float w, float h) {
        ui.rect(x - 2, y - 2, w + 4, h + 4, rgb(K_NAVY));
        ui.rect(x, y, w, h, rgb(K_PALE));
        bar(x, y, w, 14);
        bar(x, y + h - 14, w, 14);
    }

    void heading(float x, float y, String s) {
        ui.outlined(F_BOLD, 16, x, y, rgb(K_TEXT_Y), s, 0.5f, 2, 0x000000);
    }

    private void chrome() {
        float W = ui.vw;
        // top bar
        bar(-4, 0, W + 8, TOP - 6);
        if (button(8, 6, 72, 34, "BACK", false)) host.close();
        if (button(88, 6, 72, 34, "FILE", false)) modal = M_FILE;
        String title = editor.doc().name.toUpperCase(Locale.ROOT) + (editor.version() != savedVersion ? " *" : "");
        ui.clip(170, 0, W - 170 - 420, TOP);
        ui.outlined(F_BOLD, 16, 172, 14, rgb(K_TEXT_Y), title, 1, 2, K_NAVY);
        ui.noclip();
        float bx = W - 412;
        if (button(bx, 6, 74, 34, "UNDO", false)) { editor.history.undo(); fixSelection(); }
        if (button(bx + 82, 6, 74, 34, "REDO", false)) { editor.history.redo(); fixSelection(); }
        if (button(bx + 164, 6, 74, 34, "SAVE", false)) save(fileName);
        if (button(bx + 246, 6, 74, 34, "CHECK", false)) check();
        if (button(bx + 328, 6, 76, 34, "PLAY", false)) startPlay(-1, -1);
        // tools on the left
        ui.rect(0, TOP - 4, TOOLS_W, trayTop() - TOP + 4, rgba(K_NAVY, 220));
        for (int i = 0; i < 5; i++) {
            if (button(8, TOP + 6 + i * 44, TOOLS_W - 16, 36, TOOL_NAMES[i], tool == i)) {
                tool = i;
                if (i == T_OBJECT && tab != TAB_OBJECTS) tab = TAB_OBJECTS;
            }
        }
        if (button(8, TOP + 6 + 5 * 44 + 8, TOOLS_W - 16, 36, "COLL", showCollision)) showCollision = !showCollision;
        if (button(8, TOP + 6 + 6 * 44 + 8, TOOLS_W - 16, 36, "LAYER", showLayers)) showLayers = !showLayers;
        // the selection's actions
        if (editor.selection() != null && !inspectorOpen) selectionBar();
        if (inspectorOpen && editor.selectedObject != null && editor.sectionOf(editor.selectedObject) != null) inspector();
        else {
            inspectorOpen = false;
            tray();
        }
    }

    private void fixSelection() {
        if (editor.selectedObject != null && editor.sectionOf(editor.selectedObject) == null) {
            editor.selectedObject = null;
            inspectorOpen = false;
        }
    }

    private void selectionBar() {
        float x = TOOLS_W + 10, y = TOP + 6;
        int[] r = editor.selection();
        bar(x - 4, y - 4, 640, 44);
        ui.outlined(F_BOLD, 16, x + 4, y + 8, rgb(K_TEXT_Y), (r[2] - r[0] + 1) + "x" + (r[3] - r[1] + 1), 1, 2, K_NAVY);
        x += 100;
        if (button(x, y, 70, 32, "COPY", false)) toast(editor.copy() ? "COPIED: TAP PASTE TO DROP IT IN THE MIDDLE" : "");
        if (button(x + 76, y, 60, 32, "CUT", false)) toast(editor.cutSelection() ? "CUT" : "");
        if (button(x + 142, y, 74, 32, "PASTE", false) && editor.clipboard() != null) {
            int[] c = centre();
            editor.paste(Math.floorDiv(c[0], 16) - editor.clipboard().cols / 2, Math.floorDiv(c[1], 16) - editor.clipboard().rows / 2);
        }
        if (button(x + 222, y, 60, 32, "DEL", false)) editor.deleteSelection();
        if (button(x + 288, y, 34, 32, "<", false)) editor.moveSelection(-1, 0);
        if (button(x + 326, y, 34, 32, "^", false)) editor.moveSelection(0, -1);
        if (button(x + 364, y, 34, 32, "v", false)) editor.moveSelection(0, 1);
        if (button(x + 402, y, 34, 32, ">", false)) editor.moveSelection(1, 0);
        if (button(x + 444, y, 80, 32, "DONE", false)) editor.clearSelection();
    }

    // ---- the tray

    float cellW() {
        return tab == TAB_OBJECTS ? 128 : tab == TAB_SHAPES ? 112 : 44;
    }

    int rowsInTray() {
        return tab == TAB_OBJECTS || tab == TAB_SHAPES ? 1 : 2;
    }

    int itemCount() {
        switch (tab) {
            case TAB_TILES: return Palettes.tiles(editor.doc().tileset, 1).size();
            case TAB_BG: return Palettes.tiles(editor.doc().tileset, 0).size();
            case TAB_SHAPES: return Shapes.COUNT;
            case TAB_OBJECTS: return Palettes.objects().size();
            default: return 0;
        }
    }

    private void tray() {
        float W = ui.vw, y = trayTop();
        ui.rect(0, y, W, TRAY, rgb(K_NAVY));
        ui.rect(0, y, W, 2, rgb(K_AZURE));
        for (int i = 0; i < TAB_NAMES.length; i++) {
            if (button(8 + i * 112, y + 6, 104, 26, TAB_NAMES[i], tab == i)) {
                tab = i;
                trayScroll = 0;
                if (i == TAB_OBJECTS) tool = T_OBJECT;
                else if (i != TAB_SECTIONS && tool == T_OBJECT) tool = T_PAINT;
            }
        }
        String hint = brushText();
        float hw = ui.textW(F_REG, 16, hint, 0);
        ui.text(F_REG, 16, W - hw - 12, y + 12, rgb(K_PALE), hint, 0);
        if (tab == TAB_SECTIONS) {
            sectionsTray(y + 40);
            return;
        }
        float top = y + 40, cw = cellW();
        int rows = rowsInTray(), n = itemCount();
        float rh = (TRAY - 44) / rows;
        int cols = (n + rows - 1) / rows;
        float maxScroll = Math.max(0, cols * cw - (W - 16));
        trayScroll = Math.min(trayScroll, maxScroll);
        ui.clip(8, top, W - 16, TRAY - 42);
        int first = (int) (trayScroll / cw);
        for (int col = first; col < cols && col * cw - trayScroll < W; col++) {
            for (int row = 0; row < rows; row++) {
                int i = col * rows + row;
                if (i >= n) continue;
                float x = 8 + col * cw - trayScroll, yy = top + row * rh;
                drawItem(i, x, yy, cw - 4, rh - 4);
            }
        }
        ui.noclip();
        if (maxScroll > 0) {
            float bw = (W - 16) * (W - 16) / (cols * cw);
            ui.rect(8 + (W - 16 - bw) * trayScroll / maxScroll, 538, bw, 2, rgb(K_TEXT_Y));
        }
    }

    String brushText() {
        switch (tab) {
            case TAB_TILES: return editor.brushTile < 0 ? "PICK A TILE" : "TILE " + editor.brushTile + "  GROUND " + Shapes.NAMES[editor.shapeFor(editor.brushTile)];
            case TAB_BG: return "BACKGROUND TILE " + editor.brushTile;
            case TAB_SHAPES: return "COLLISION " + Shapes.NAMES[editor.collisionShape];
            case TAB_OBJECTS: return objectBrush == null ? "PICK AN OBJECT, TAP THE STAGE" : objectBrush.name;
            default: return editor.doc().sections.size() + " SECTIONS  " + editor.doc().widthTiles() * 16 + "x" + editor.doc().heightTiles() * 16 + " PX";
        }
    }

    private void drawItem(int i, float x, float y, float w, float h) {
        boolean sel;
        ui.rect(x, y, w, h, rgb(0x0E1A40));
        switch (tab) {
            case TAB_TILES:
            case TAB_BG: {
                int layer = tab == TAB_TILES ? 1 : 0;
                Palettes.TileEntry t = Palettes.tiles(editor.doc().tileset, layer).get(i);
                Bitmap b = tileThumb(layer, t.tile);
                ui.c.drawBitmap(b, new Rect(0, 0, 16, 16), new RectF(x + (w - 32) / 2, y + (h - 32) / 2, x + (w + 32) / 2, y + (h + 32) / 2), blit);
                if (layer == 1 && t.shape != Shapes.EMPTY) {
                    ui.rect(x + w - 8, y + 2, 6, 6, rgb(t.shape == Shapes.DEADLY ? 0xF030F0 : t.shape == Shapes.SOLID ? 0xE03030 : 0x30E0FF));
                }
                sel = editor.brushTile == t.tile && (editor.layer == Editor.Layer.STAGE) == (layer == 1);
                break;
            }
            case TAB_SHAPES:
                shapeIcon(i, x + 6, y + (h - 32) / 2, 32);
                ui.textWrap(F_REG, 16, x + 44, y + 8, w - 48, 18, rgb(0xFFFFFF), Shapes.NAMES[i], 0);
                sel = editor.collisionShape == i && editor.layer == Editor.Layer.COLLISION;
                break;
            default: {
                Palettes.ObjectEntry e = Palettes.objects().get(i);
                Bitmap b = objectThumb(e);
                float s = Math.min(2, Math.min((w - 8) / b.getWidth(), (h - 30) / b.getHeight()));
                float dw = b.getWidth() * s, dh = b.getHeight() * s;
                ui.c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), new RectF(x + (w - dw) / 2, y + 4 + (h - 30 - dh) / 2, x + (w + dw) / 2, y + 4 + (h - 30 + dh) / 2), blit);
                ui.clip(x, y, w, h);
                float tw = ui.textW(F_REG, 16, e.name, 0);
                ui.text(F_REG, 16, x + Math.max(2, (w - tw) / 2), y + h - 22, rgb(0xFFFFFF), e.name, 0);
                ui.noclip();
                sel = e == objectBrush;
                break;
            }
        }
        if (sel) {
            ui.rect(x, y, w, 3, rgb(K_YELLOW));
            ui.rect(x, y + h - 3, w, 3, rgb(K_YELLOW));
            ui.rect(x, y, 3, h, rgb(K_YELLOW));
            ui.rect(x + w - 3, y, 3, h, rgb(K_YELLOW));
        }
    }

    private void shapeIcon(int shape, float x, float y, float size) {
        float px = size / 16;
        for (int py = 0; py < 16; py++) {
            for (int qx = 0; qx < 16; qx++) {
                int a = Shapes.pixel(shape, qx, py, 0, 0), b = Shapes.pixel(shape, qx, py, 1, 0);
                int col = shape == Shapes.TILE ? (qx + py) % 4 == 0 ? 0xFF30E0FF : 0 : shape == Shapes.DEADLY ? 0xFFF030F0 : colour(a, b);
                if (col != 0) ui.rect(x + qx * px, y + py * px, px, px, col | 0xFF000000);
            }
        }
    }

    private static int colour(int a, int b) {
        if (a == 0 && b == 0) return 0;
        if (a == b) return a == 1 ? 0xFFE03030 : 0xFFF8E030;
        return b == 0 ? 0xFFFF8C00 : 0xFF28FF28;
    }

    private void trayPick(float vx, float vy) {
        float top = trayTop() + 40, cw = cellW();
        int rows = rowsInTray();
        float rh = (TRAY - 44) / rows;
        int col = (int) ((vx - 8 + trayScroll) / cw), row = (int) ((vy - top) / rh);
        if (row < 0 || row >= rows || vx < 8) return;
        int i = col * rows + row;
        if (i < 0 || i >= itemCount()) return;
        switch (tab) {
            case TAB_TILES:
                editor.layer = Editor.Layer.STAGE;
                editor.brushTile = Palettes.tiles(editor.doc().tileset, 1).get(i).tile;
                if (tool != T_FILL) tool = T_PAINT;
                break;
            case TAB_BG:
                editor.layer = Editor.Layer.BACKGROUND;
                editor.brushTile = Palettes.tiles(editor.doc().tileset, 0).get(i).tile;
                if (tool != T_FILL) tool = T_PAINT;
                break;
            case TAB_SHAPES:
                editor.layer = Editor.Layer.COLLISION;
                editor.collisionShape = i;
                showCollision = true;
                if (tool != T_FILL) tool = T_PAINT;
                break;
            default:
                objectBrush = Palettes.objects().get(i);
                tool = T_OBJECT;
                break;
        }
    }

    private void sectionsTray(float y) {
        List<Section> secs = editor.doc().sections;
        sectionIndex = Math.max(0, Math.min(sectionIndex, secs.size() - 1));
        Section s = secs.get(sectionIndex);
        if (button(8, y + 4, 36, 40, "<", false)) { sectionIndex = Math.max(0, sectionIndex - 1); goToSection(); }
        ui.rect(50, y + 4, 300, 40, rgb(0x0E1A40));
        ui.outlined(F_BOLD, 16, 58, y + 8, rgb(K_TEXT_Y), (sectionIndex + 1) + "/" + secs.size() + " " + s.name, 1, 2, K_NAVY);
        ui.text(F_REG, 16, 58, y + 26, rgb(K_PALE), s.cols + "x" + s.rows + " TILES AT " + s.ox + "," + s.oy, 0);
        if (button(356, y + 4, 36, 40, ">", false)) { sectionIndex = Math.min(secs.size() - 1, sectionIndex + 1); goToSection(); }
        if (button(400, y + 4, 60, 40, "UP", false)) editor.nudgeSection(s, -1);
        if (button(466, y + 4, 72, 40, "DOWN", false)) editor.nudgeSection(s, 1);
        if (button(544, y + 4, 92, 40, "REMOVE", false)) {
            if (secs.size() > 1) { editor.removeSection(s); toast("REMOVED " + s.name + " (UNDO BRINGS IT BACK)"); }
            else toast("THE LAST SECTION STAYS");
        }
        float y2 = y + 52;
        if (button(8, y2, 130, 40, "+ BEFORE", false)) addSection(false);
        if (button(144, y2, 130, 40, "+ AFTER", false)) addSection(true);
        if (button(280, y2, 150, 40, addMode.name(), false)) addMode = Sections.Mode.values()[(addMode.ordinal() + 1) % 3];
        if (button(436, y2, 130, 40, "WIDTH " + addWidth, false)) addWidth = addWidth >= 160 ? 20 : addWidth * 2;
        ui.textWrap(F_REG, 16, 580, y2 + 2, ui.vw - 590, 18, rgb(K_PALE),
                addMode == Sections.Mode.RUNWAY ? "RUNWAY: EMPTY, THE FLOOR CARRIED ON" : addMode == Sections.Mode.BLANK ? "BLANK: EMPTY, SAME HEIGHT" : "COPY: THIS SECTION AGAIN, FLOORS LINED UP", 0);
    }

    private void addSection(boolean after) {
        Section n = editor.addSection(sectionIndex, after, addMode, addWidth);
        sectionIndex = editor.doc().sections.indexOf(n);
        goToSection();
        toast("ADDED " + n.name + (after ? " AFTER" : " BEFORE"));
    }

    private void goToSection() {
        Section s = editor.doc().sections.get(sectionIndex);
        centreOn(s.px() + Math.min(s.widthPx() / 2f, 300), s.py() + s.heightPx() / 2f);
    }

    // ---- the inspector sheet

    private void inspector() {
        DocObject o = editor.selectedObject;
        Section s = editor.sectionOf(o);
        float W = ui.vw, y = inspectorTop();
        panel(8, y, W - 16, 540 - y - 8);
        heading(24, y + 22, Palettes.name(o) + "   AT " + (s.px() + o.x) + "," + (s.py() + o.y) + "   IN " + s.name);
        String[] names = Palettes.paramNames(o);
        int n = Math.max(names.length, o.params.length);
        float colW = (W - 64) / 2, rx = 24, ry = y + 48;
        // position first, then the params
        for (int i = -2; i < n; i++) {
            int k = i + 2;
            float x = rx + (k % 2) * (colW + 16), yy = ry + (k / 2) * 38;
            if (yy > 540 - 96) break;
            String name = i == -2 ? "X" : i == -1 ? "Y" : i < names.length ? names[i].toUpperCase(Locale.ROOT) : "P" + i;
            int v = i == -2 ? s.px() + o.x : i == -1 ? s.py() + o.y : o.param(i, 0);
            ui.rect(x, yy, colW, 32, rgb(0xC8F4FF));
            ui.clip(x, yy, colW - 220, 32);
            ui.text(F_BOLD, 16, x + 8, yy + 8, rgb(K_INK), name, 1);
            ui.noclip();
            String vs = "" + v;
            ui.text(F_BOLD, 16, x + colW - 120 - ui.textW(F_BOLD, 16, vs, 1) / 2, yy + 8, rgb(K_NAVY), vs, 1);
            int delta = 0;
            if (button(x + colW - 210, yy + 2, 44, 28, "-", false)) delta = -paramStep;
            if (button(x + colW - 72, yy + 2, 44, 28, "+", false)) delta = paramStep;
            if (delta != 0) {
                if (i == -2) editor.move(o, delta, 0);
                else if (i == -1) editor.move(o, 0, delta);
                else editor.setParam(o, i, v + delta);
            }
        }
        float by = 540 - 58;
        if (button(24, by, 120, 36, "STEP " + paramStep, false)) paramStep = paramStep == 1 ? 8 : paramStep == 8 ? 64 : 1;
        if (button(152, by, 100, 36, "FLIP", false)) editor.toggleFlip(o);
        if (button(260, by, 120, 36, "DELETE", false)) { editor.delete(o); inspectorOpen = false; }
        if (button(388, by, 150, 36, "PLAY HERE", false)) startPlay(s.px() + o.x, s.py() + o.y);
        if (button(W - 140, by, 108, 36, "CLOSE", false)) { inspectorOpen = false; editor.selectedObject = null; }
    }

    // ---- dialogs

    private void drawModal() {
        ui.rect(0, 0, ui.vw, 540, rgba(K_NIGHT, 170));
        float w = Math.min(760, ui.vw - 60), h = 420, x = (ui.vw - w) / 2, y = 60;
        panel(x, y, w, h);
        switch (modal) {
            case M_FILE: {
                heading(x + 30, y + 30, "FILE");
                float bw = (w - 80) / 2, bx = x + 30, by = y + 66;
                if (button(bx, by, bw, 44, "SAVE", false)) { save(fileName); modal = M_NONE; }
                if (button(bx + bw + 20, by, bw, 44, "SAVE AS NEW", false)) { save(null); modal = M_NONE; }
                if (button(bx, by + 60, bw, 44, "OPEN", false)) { fileList = host.files(); modal = M_OPEN; }
                if (button(bx + bw + 20, by + 60, bw, 44, "NEW FROM ORIGINAL", false)) modal = M_NEW;
                if (button(bx, by + 120, bw, 44, "SHARE / EXPORT", false)) {
                    if (fileName == null || editor.version() != savedVersion) save(fileName);
                    if (fileName != null) host.share(fileName);
                    modal = M_NONE;
                }
                if (button(bx + bw + 20, by + 120, bw, 44, "IMPORT A FILE", false)) { host.importFile(); modal = M_NONE; }
                ui.textWrap(F_REG, 16, bx, by + 186, w - 60, 20, rgb(K_INK),
                        "Stages are saved in the app (" + unleashed.editor.DocFormat.V1.name() + "). SHARE sends a copy to another app, "
                                + "for example to put it on your PC for the Advance 2 Redux build. Files hold tile numbers and positions only: "
                                + "the pictures come from your game file.", 0);
                if (button(x + w - 150, y + h - 64, 120, 40, "CLOSE", false)) modal = M_NONE;
                break;
            }
            case M_OPEN: {
                heading(x + 30, y + 30, fileList.isEmpty() ? "NO SAVED STAGES YET" : "OPEN A SAVED STAGE");
                for (int i = 0; i < Math.min(6, fileList.size()); i++) {
                    if (button(x + 30, y + 64 + i * 50, w - 60, 42, fileList.get(i).toUpperCase(Locale.ROOT), false)) {
                        StageDoc d = host.open(fileList.get(i));
                        if (d != null) openDoc(d, fileList.get(i));
                        modal = M_NONE;
                    }
                }
                if (button(x + w - 150, y + h - 64, 120, 40, "BACK", false)) modal = M_FILE;
                break;
            }
            case M_NEW: {
                heading(x + 30, y + 30, "OPEN AN ORIGINAL STAGE (IT BECOMES SECTION 1)");
                int[] levels = unleashed.advance.stage.StageLoader.DAY_STAGES;
                String[] names = {"CHUN-NAN ACT 1", "APOTOS ACT 1", "APOTOS ACT 2", "SPAGONIA ACT 1"};
                for (int i = 0; i < levels.length; i++) {
                    if (button(x + 30, y + 64 + i * 54, w - 60, 44, names[i], false)) {
                        openDoc(StageDoc.fromOriginal(levels[i]), null);
                        modal = M_NONE;
                    }
                }
                if (button(x + w - 150, y + h - 64, 120, 40, "BACK", false)) modal = M_FILE;
                break;
            }
            case M_CHECK: {
                heading(x + 30, y + 30, "CHECK");
                ui.textWrap(F_REG, 16, x + 30, y + 60, w - 60, 20, rgb(K_INK), checkText, 0);
                if (button(x + w - 150, y + h - 64, 120, 40, "OK", false)) modal = M_NONE;
                break;
            }
            default:
                break;
        }
    }

    private void drawToast() {
        if (toast.isEmpty() || SystemClock.uptimeMillis() > toastUntil) return;
        float tw = ui.textW(F_BOLD, 16, toast, 1);
        float x = (ui.vw - tw - 48) / 2, y = trayTop() - 54;
        bar(x, y, tw + 48, 36);
        ui.outlined(F_BOLD, 16, x + 24, y + 10, rgb(K_TEXT_Y), toast, 1, 2, K_NAVY);
        postInvalidateDelayed(300);
    }

    void openDoc(StageDoc d, String name) {
        editor.open(d);
        fileName = name;
        savedVersion = editor.version();
        renderer.clear();
        pieces.clear();
        tileThumbs.clear();
        inspectorOpen = false;
        sectionIndex = 0;
        fit();
        toast("OPENED " + d.name.toUpperCase(Locale.ROOT));
    }

    void save(String name) {
        String saved = host.save(editor.doc(), name);
        if (saved != null) {
            fileName = saved;
            savedVersion = editor.version();
            toast("SAVED " + saved.toUpperCase(Locale.ROOT));
        }
    }

    void check() {
        Validator.Report r = Validator.deep(editor.doc());
        StringBuilder b = new StringBuilder();
        b.append(r.ok() ? "READY TO PLAY." : "FIX THESE FIRST.").append('\n');
        b.append(String.format(Locale.ROOT, "%d x %d px, about %d of %d tiles, %d of %d collision shapes.", r.widthPx, r.heightPx, r.tiles8,
                Validator.MAX_TILES, r.shapes8, Validator.MAX_SHAPES)).append('\n');
        if (r.walk != null) b.append(r.goalReached ? "The walker reaches the goal." : "The walker doesn't reach the goal.").append('\n');
        int shown = 0;
        for (Validator.Issue i : r.issues) if (shown++ < 7) b.append(i.error ? "ERROR: " : "NOTE: ").append(i.text).append('\n');
        checkText = b.toString();
        modal = M_CHECK;
    }

    // ---- thumbnails (drawn with the original tiles and sprites)

    /** Draws with the shim's Graphics. */
    interface Painter {
        void paint(javax.microedition.lcdui.Graphics g);
    }

    static Bitmap shimBitmap(int w, int h, Painter p) {
        javax.microedition.lcdui.Image a = javax.microedition.lcdui.Image.createImage(w, h), b = javax.microedition.lcdui.Image.createImage(w, h);
        javax.microedition.lcdui.Graphics ga = a.getGraphics(), gb = b.getGraphics();
        ga.setColor(0);
        ga.fillRect(0, 0, w, h);
        gb.setColor(0xFF00FF);
        gb.fillRect(0, 0, w, h);
        p.paint(ga);
        p.paint(gb);
        int[] pa = new int[w * h], pb = new int[w * h];
        a.getRGB(pa, 0, w, 0, 0, w, h);
        b.getRGB(pb, 0, w, 0, 0, w, h);
        for (int i = 0; i < pa.length; i++) pa[i] = (pa[i] & 0xFFFFFF) == (pb[i] & 0xFFFFFF) ? 0xFF000000 | pa[i] : 0;
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bm.setPixels(pa, 0, w, 0, 0, w, h);
        return bm;
    }

    private Bitmap tileThumb(int layer, int tile) {
        int key = layer << 16 | tile;
        Bitmap b = tileThumbs.get(key);
        if (b == null) {
            final int ts = editor.doc().tileset;
            b = shimBitmap(16, 16, g -> Art.paintTile(g, ts, layer, tile, 0, 0, 0));
            tileThumbs.put(key, b);
        }
        return b;
    }

    private Bitmap objectThumb(Palettes.ObjectEntry e) {
        Bitmap b = objectThumbs.get(e.name);
        if (b == null) {
            DocObject o = e.template;
            int[] bd = Art.bounds(o);
            int w = Math.max(1, Math.min(200, bd[2] - bd[0] + 1)), h = Math.max(1, Math.min(200, bd[3] - bd[1] + 1));
            if (Art.look(o) != null) {
                b = shimBitmap(w, h, g -> Art.paintObject(g, o, -bd[0], -bd[1]));
            } else {
                b = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(b);
                Paint p = new Paint();
                p.setColor(o.kind == Kind.GOAL ? 0xFFFFD020 : o.kind == Kind.LAYER_SWITCH ? 0xFF50FFA0 : 0xFFF040F0);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2);
                c.drawRect(1, 1, 15, 15, p);
            }
            objectThumbs.put(e.name, b);
        }
        return b;
    }

    // ======================================================================== test-play

    /** Plays the stage with the Advance runner from stage pixel (x, y) (the middle of the view if x &lt; 0). */
    void startPlay(int x, int y) {
        if (x < 0) {
            int[] c = centre();
            x = c[0];
            y = c[1];
        }
        try {
            session = TestPlay.start(editor.doc(), x, y, true);
        } catch (Exception e) {
            toast("COULDN'T START: " + e.getMessage());
            return;
        }
        playStartNs = System.nanoTime();
        playUpdates = 0;
        padDown.clear();
        router.releaseAll();
        invalidate();
    }

    void stopPlay() {
        session = null;
        router.releaseAll();
        padDown.clear();
        toast("BACK IN THE EDITOR");
        invalidate();
    }

    /** Updates without the clock (tests). */
    void stepPlay(int n) {
        for (int i = 0; i < n && session != null; i++) session.tick();
        playStartNs = System.nanoTime();
        playUpdates = 0;
    }

    int playWidth() {
        int w = Math.round(220f * getWidth() / Math.max(1, getHeight())) & ~1;
        return Math.max(176, Math.min(528, w));
    }

    private void drawPlay(Canvas canvas) {
        long due = (System.nanoTime() - playStartNs) * 60 / 1_000_000_000L;
        if (due - playUpdates > 10) {
            playUpdates = (int) due - 1;
        }
        while (playUpdates < due && session != null) {
            session.tick();
            playUpdates++;
            if (session.status() != unleashed.port.Gameplay.RUNNING) {
                stopPlay();
                return;
            }
        }
        int gw = playWidth();
        if (playImage == null || playImage.getWidth() != gw) {
            playImage = javax.microedition.lcdui.Image.createImage(gw, 220);
            playBitmap = Bitmap.createBitmap(gw, 220, Bitmap.Config.ARGB_8888);
            playPx = new int[gw * 220];
        }
        session.draw(playImage.getGraphics(), gw, 220, 256);
        playImage.getRGB(playPx, 0, gw, 0, 0, gw, 220);
        for (int i = 0; i < playPx.length; i++) playPx[i] |= 0xFF000000;
        playBitmap.setPixels(playPx, 0, gw, 0, 0, gw, 220);
        canvas.drawColor(0xFF000000);
        float s = Math.min(getWidth() / (float) gw, getHeight() / 220f);
        float dw = gw * s, dh = 220 * s;
        canvas.drawBitmap(playBitmap, new Rect(0, 0, gw, 220), new RectF((getWidth() - dw) / 2, (getHeight() - dh) / 2, (getWidth() + dw) / 2, (getHeight() + dh) / 2), blit);
        int fh = 270, fw = Math.max(1, Math.round(270f * getWidth() / getHeight()));
        if (frame == null || frame.getWidth() != fw || frame.getHeight() != fh) {
            frame = Bitmap.createBitmap(fw, fh, Bitmap.Config.ARGB_8888);
            frameCanvas = new Canvas(frame);
        }
        frameCanvas.drawColor(0, PorterDuff.Mode.CLEAR);
        ui.begin(frameCanvas, fw, fh, getHeight());
        drawPad();
        ui.end();
        canvas.drawBitmap(frame, new Rect(0, 0, fw, fh), new Rect(0, 0, getWidth(), getHeight()), blit);
        postInvalidateOnAnimation();
    }

    /** On-screen buttons: {virtual x, y, radius, MIDP key} (the d-pad on the left, jump and boost on the right). */
    float[][] pad() {
        float W = ui.vw;
        return new float[][] {
            {90, 430, 44, -3}, {250, 430, 44, -4}, {170, 350, 44, -1}, {170, 490, 40, -2},
            {W - 90, 440, 58, 50}, {W - 220, 470, 46, 53},
            {W - 70, 100, 34, -7},
        };
    }

    static final String[] PAD_LABELS = {"<", ">", "UP", "DOWN", "JUMP", "BOOST", "II"};

    private void drawPad() {
        float[][] p = pad();
        for (int i = 0; i < p.length; i++) {
            boolean held = padDown.containsValue(i);
            float x = p[i][0], y = p[i][1], r = p[i][2];
            ui.rect(x - r, y - r, 2 * r, 2 * r, rgba(K_NAVY, held ? 220 : 120));
            ui.rect(x - r + 4, y - r + 4, 2 * r - 8, 2 * r - 8, rgba(held ? K_YELLOW : K_AZURE, held ? 200 : 110));
            float tw = ui.textW(F_BOLD, 16, PAD_LABELS[i], 1);
            ui.outlined(F_BOLD, 16, x - tw / 2, y - 9, rgb(0xFFFFFF), PAD_LABELS[i], 1, 2, K_NAVY);
        }
        // leave
        ui.rect(ui.vw - 176, 160, 160, 40, rgba(K_NAVY, 160));
        ui.outlined(F_BOLD, 16, ui.vw - 164, 172, rgb(K_TEXT_Y), "X EDITOR", 1, 2, K_NAVY);
    }

    private void playTouch(MotionEvent e) {
        int action = e.getActionMasked();
        int idx = e.getActionIndex();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            float vx = e.getX(idx) / ui.scale, vy = e.getY(idx) / ui.scale;
            if (vx > ui.vw - 180 && vy > 150 && vy < 210) {
                stopPlay();
                return;
            }
            padPress(e.getPointerId(idx), vx, vy);
        } else if (action == MotionEvent.ACTION_MOVE) {
            for (int k = 0; k < e.getPointerCount(); k++) {
                int id = e.getPointerId(k);
                float vx = e.getX(k) / ui.scale, vy = e.getY(k) / ui.scale;
                int now = padAt(vx, vy);
                Integer was = padDown.get(id);
                if (was == null || was != now) {
                    padRelease(id);
                    if (now >= 0) padPress(id, vx, vy);
                }
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP || action == MotionEvent.ACTION_CANCEL) {
            if (action == MotionEvent.ACTION_CANCEL) {
                for (Integer id : new ArrayList<>(padDown.keySet())) padRelease(id);
            } else {
                padRelease(e.getPointerId(idx));
            }
        }
    }

    private int padAt(float vx, float vy) {
        float[][] p = pad();
        int best = -1;
        float bd = Float.MAX_VALUE;
        for (int i = 0; i < p.length; i++) {
            float d = (float) Math.hypot(vx - p[i][0], vy - p[i][1]);
            if (d < p[i][2] * 1.35f && d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    private void padPress(int pointer, float vx, float vy) {
        int i = padAt(vx, vy);
        if (i < 0) return;
        padDown.put(pointer, i);
        router.press(1000 + pointer, (int) pad()[i][3]);
        host.vibrate();
    }

    private void padRelease(int pointer) {
        if (padDown.remove(pointer) != null) router.release(1000 + pointer);
    }
}
