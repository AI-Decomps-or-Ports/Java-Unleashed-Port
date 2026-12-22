package unleashed.android.launcher;

import static unleashed.android.launcher.EditorUi.*;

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
import unleashed.advance.stage.GameData;
import unleashed.editor.Art;
import unleashed.editor.ChunkRenderer;
import unleashed.editor.DocObject;
import unleashed.editor.DocPath;
import unleashed.editor.EditorFeatures;
import unleashed.editor.JavaStages;
import unleashed.editor.Minimap;
import unleashed.editor.Navigator;
import unleashed.editor.Overlays;
import unleashed.editor.PathTools;
import unleashed.editor.RingTool;
import unleashed.editor.Stamp;
import unleashed.editor.Stamps;
import unleashed.editor.Versions;
import unleashed.editor.Editor;
import unleashed.editor.Palettes;
import unleashed.editor.Section;
import unleashed.editor.Sections;
import unleashed.editor.Shapes;
import unleashed.editor.StageDoc;
import unleashed.editor.TestPlay;
import unleashed.editor.Validator;

/**
 * The phone stage editor (docs/EDITOR.md) for the Java port's own stages, drawn in the launcher's
 * game style (EditorUi's palette, Silkscreen, half-resolution chrome with sharp pixels) over the
 * stage, which is drawn at the screen's own resolution with nearest neighbour only. Touch: one
 * finger uses the tool (tap or drag), two fingers pan and pinch-zoom, a long press selects the
 * object under the finger (and opens its inspector) or starts a rectangle selection. The tray at the
 * bottom holds the tiles, background tiles, collision shapes, objects and sections. PLAY test-plays
 * the edited stage in the Java port itself (the host starts the game on it, the player's saves
 * untouched); the editor's own quick test-play on the Advance runner is only there with
 * {@link EditorFeatures#ADVANCE}.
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

        /**
         * Test-plays the stage in the Java port: the game starts straight into it, in a process of its
         * own that never writes the player's saves. {@code start}: where Sonic starts {x, y} (stage
         * pixels), or null for the stage's own start. Returns null, or why it can't play.
         */
        String testPlay(StageDoc doc, int[] start);

        void vibrate();

        /** Asks for a line of text (a stamp name, a search); {@code done} gets null if cancelled. */
        void askText(String title, String value, java.util.function.Consumer<String> done);

        /** The editor's own folder (autosaved versions, stamps). */
        java.io.File editorDir();

        /** True the first time the editor opens (then false). */
        boolean firstRun();

        /** A setting the editor keeps between runs (recent parts, TICKS), or {@code otherwise}. */
        default String pref(String key, String otherwise) {
            return otherwise;
        }

        default void setPref(String key, String value) {}

        /** Forgets the last test-play's trail (CLEAR THE TRAIL). */
        default void clearTrail() {}
    }

    final EditorUi ui;
    final Host host;
    final Editor editor;

    /** The stage's tile size (16, or 20 for the 240x320 build's stages). */
    int T() {
        return editor.doc().tile;
    }
    final ChunkRenderer renderer = new ChunkRenderer(96);
    final TestPlay.Built built = new TestPlay.Built();
    String fileName;
    int savedVersion;

    // ---- view
    float viewX, viewY;    // stage pixel at the screen's top-left
    float zoom = 3;        // screen pixels per stage pixel
    boolean showCollision, showLayers, showGrid = true, showBehaviour = true, showTrail = true, showMap = true;
    /** Opacity of the collision and layer overlays (0.1 to 1). */
    float overlayAlpha = 0.8f;
    /** A second screen shows the map (the Duo): then the strip above the tray goes. */
    boolean mapElsewhere;
    final Overlays overlays = new Overlays();

    // ---- tools and tray
    static final int T_PAINT = 0, T_ERASE = 1, T_FILL = 2, T_SELECT = 3, T_OBJECT = 4, T_RINGS = 5, T_LINE = 6, T_POINTS = 7, T_STAMP = 8;
    static final String[] TOOL_NAMES = {"PAINT", "ERASE", "FILL", "SELECT", "OBJECT", "RINGS", "LINE", "POINTS", "STAMP"};
    /** BUILD (Mario Maker's side: simple tools, tap a part to change it, TIDY, undo flash) or PRO (every tool, the Sonic editors' modes). */
    unleashed.editor.EditorViews.View view = unleashed.editor.EditorViews.View.BUILD;
    /** PRO overlays: gates, ground angles of collision A (0) or B (1), -1 off. */
    boolean showGates;
    int angleLayer = -1;
    final unleashed.editor.UndoFlash flash = new unleashed.editor.UndoFlash();
    /** STYLE's change-over (Mario Maker's style change): the old picture swept away tile column by tile column. */
    final unleashed.editor.StyleSweep sweep = new unleashed.editor.StyleSweep();
    /** The Duo's bottom panel while it is shown (it sweeps along). */
    View duoPanel;

    /** Whether a tool's button is shown in the current view (BUILD hides LINE and POINTS). */
    boolean toolShown(int t) {
        return view == unleashed.editor.EditorViews.View.PRO || t != T_LINE && t != T_POINTS;
    }
    static final String[] TOOL_HELP = {
        "TAP OR DRAG TO PAINT THE TILE (WITH ITS GROUND)",
        "TAP OR DRAG TO CLEAR",
        "TAP TO FILL AN AREA",
        "DRAG A BOX. TAP OBJECTS TO PICK SEVERAL",
        "TAP TO PLACE. HOLD AN OBJECT TO OPEN IT",
        "DRAG FROM START TO END. TAP: ONE RING",
        "DRAG A SLOPE OR CURVE. LOOP: TAP ABOVE FLAT GROUND",
        "TAP A POINT, DRAG IT. ADD / DELETE ON THE BAR",
        "TAP TO DROP THE STAMP",
    };
    int tool = T_PAINT;
    static final int TAB_TILES = 0, TAB_BG = 1, TAB_SHAPES = 2, TAB_OBJECTS = 3, TAB_STAMPS = 4, TAB_SECTIONS = 5;
    static final String[] TAB_NAMES = {"TILES", "BG", "SHAPES", "OBJECTS", "STAMPS", "SECTIONS"};
    /** The object group shown (-1 all) and the search. */
    int objectGroup = -1;
    /** BUILD: the BuildParts group the tray shows (-1: the recent parts and all). */
    int buildGroup = -1;
    String objectQuery = "";
    Stamp stampBrush;
    List<Stamp> stamps = new ArrayList<>();
    RingTool.Shape ringShape = RingTool.Shape.LINE;
    int ringSpacing = RingTool.SPACING, bow = 32, loopRadius = PathTools.LOOP_RADIUS;
    static final int LINE_SLOPE = 0, LINE_CURVE = 1, LINE_LOOP = 2;
    int lineMode = LINE_SLOPE;
    Editor.PathHit pickedVertex;
    /** The last test-play's trail and where Sonic died. */
    List<int[]> trail = new ArrayList<>(), deaths = new ArrayList<>();
    TestPlay.Run run;
    boolean showNumbers = true;
    Validator.Report lastReport;
    List<Navigator.Target> targets = new ArrayList<>();
    int listPage;
    List<Versions.Version> versionList = new ArrayList<>();
    Runnable afterUnsaved;
    int checkpointTurn;
    // ---- controller editing: a cursor on the stage (stage px), on while the pad is used on the stage
    boolean cursorOn;
    int cursorX = 64, cursorY = 64;
    int tab = TAB_TILES;
    float trayScroll;
    Palettes.ObjectEntry objectBrush;
    int sectionIndex;
    Sections.Mode addMode = Sections.Mode.RUNWAY;
    int addWidth = 40;
    boolean inspectorOpen;
    int paramStep = 1;

    // ---- the polish round (docs/EDITOR.md: limits, tour, pins, history, starters, tile groups, flow)
    /** The parts tray's pins (hold a part in the tray), kept in the editor's folder. */
    final unleashed.editor.Pins pins;
    /** The TILES tab's filter chip (what the tile's ground does). */
    Palettes.TileGroup tileGroup = Palettes.TileGroup.ALL;
    /** A light haptic tick on place, paint, erase and the finger taps (VIEW > TICKS; the system's touch feedback setting rules too). */
    boolean haptics = true;
    /** Where the last test-play started (null: the stage's own start); lastPlaySet false: none yet. */
    int[] lastPlay;
    boolean lastPlaySet;
    /** The first-run tour's cards (M_TOUR) and the one shown. */
    List<unleashed.editor.Tour.Card> tourCards = new ArrayList<>();
    int tourCard;
    /** The buttons the tour points at, as drawn this frame ({x, y, w, h}, virtual units). */
    final Map<unleashed.editor.Tour.Target, float[]> anchors = new HashMap<>();
    /** The flow strip under the map (from CHECK's run, or the last test-play's trail), or null. */
    unleashed.editor.Flow flow;
    /** A tile held in the tray: its ground line shows in the tray's caption until heldUntil. */
    Palettes.TileEntry heldTile;
    long heldUntil;

    // ---- dialogs
    static final int M_NONE = 0, M_FILE = 1, M_OPEN = 2, M_CHECK = 3, M_NEW = 4, M_VIEW = 5, M_GO = 6, M_PLAY = 7, M_HELP = 8, M_VERSIONS = 9,
            M_UNSAVED = 10, M_STAMP = 11, M_GROUP = 12, M_HISTORY = 13, M_LIMITS = 14, M_TOUR = 15;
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
    private final Paint overlayPaint = new Paint();
    private final Paint fillPaint = new Paint();
    private final Paint line = new Paint();
    private final Map<Long, Object[]> pieces = new HashMap<>();
    private final Map<Integer, Bitmap> tileThumbs = new HashMap<>();
    private final Map<String, Bitmap> objectThumbs = new HashMap<>();

    EditorView(Context ctx, Host host, StageDoc doc) {
        super(ctx);
        this.host = host;
        ui = new EditorUi(ctx.getAssets());
        editor = new Editor(doc);
        setFocusable(true);
        setFocusableInTouchMode(true);
        blit.setFilterBitmap(false);
        stagePaint.setFilterBitmap(false);
        stagePaint.setAntiAlias(false);
        line.setStyle(Paint.Style.STROKE);
        line.setAntiAlias(false);
        // the background once behind the view, as the game scrolls it (not repeated per piece: F-ED5)
        renderer.backdrop = true;
        router = new unleashed.android.input.InputRouter((code, down) -> {
            if (session != null) session.keyEvent(code, down);
        });
        controllers = new unleashed.android.input.ControllerInput(router, unleashed.android.input.KeyMap.defaults(), this::stopPlay);
        savedVersion = editor.version();
        stamps = loadStamps();
        pins = new unleashed.editor.Pins(host.editorDir());
        recentParts.load(host.pref("recentParts", ""));
        haptics = !"off".equals(host.pref("haptics", "on"));
        // the first time: TOCK's short tour (HELP has it again); after that the help card once, as before
        if (host.firstRun()) {
            if (!unleashed.editor.Tour.seen(host.editorDir())) startTour();
            if (modal != M_TOUR) modal = M_HELP;
        }
    }

    List<Stamp> loadStamps() {
        List<Stamp> out = new ArrayList<>(Stamps.builtIns(editor.doc().tileset));
        out.addAll(Stamps.load(stampsDir()));
        return out;
    }

    java.io.File stampsDir() {
        return new java.io.File(host.editorDir(), "stamps");
    }

    Versions versions() {
        return new Versions(new java.io.File(host.editorDir(), "versions"));
    }

    void toast(String s) {
        toast = s;
        toastUntil = SystemClock.uptimeMillis() + 2400;
        toastFromTray = false;
    }

    /** True when the toast is about the tray's page (a pin): a tab change clears it. */
    boolean toastFromTray;

    /** A toast about what the tray's page shows (PINNED ...): gone when the tray shows another tab. */
    void trayToast(String s) {
        toast(s);
        toastFromTray = true;
    }

    /** Whether a toast is up now. */
    boolean toastShowing() {
        return !toast.isEmpty() && SystemClock.uptimeMillis() <= toastUntil;
    }

    // ======================================================================== layout (virtual units)

    static final float TOP = 52, TRAY = 150, TOOLS_W = 132, MAP_H = 38, TRAY_SLIM = 40;

    float trayTop() {
        return 540 - (trayCollapsed() ? TRAY_SLIM : TRAY);
    }

    /**
     * On a Duo the bottom screen holds the tray's TILES, BG, OBJECTS and STAMPS: then the top screen keeps
     * only the tray's tabs and the stage gets the room (SHAPES and SECTIONS still open here).
     */
    boolean trayCollapsed() {
        return mapElsewhere && tab != TAB_SHAPES && tab != TAB_SECTIONS;
    }

    boolean inStage(float vx, float vy) {
        if (inspectorOpen && vy > inspectorTop()) return false;
        return vx > TOOLS_W && vy > TOP && vy < stageBottom();
    }

    /** The bottom of the stage area: the tray, or the map strip above it. */
    float stageBottom() {
        return mapStrip() ? trayTop() - MAP_H : trayTop();
    }

    boolean mapStrip() {
        return showMap && !mapElsewhere && !inspectorOpen;
    }

    boolean inMap(float vx, float vy) {
        return mapStrip() && vy >= trayTop() - MAP_H && vy < trayTop() && vx > TOOLS_W;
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
        float stageH = (stageBottom() - TOP) * unit();
        int h = Math.max(T(), d.heightTiles() * T());
        zoom = Math.max(0.25f, Math.min(4, stageH / h));
        List<Object[]> st = d.starts();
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
        float midX = (TOOLS_W + (ui.vw - TOOLS_W) / 2) * unit(), midY = (TOP + (stageBottom() - TOP) / 2) * unit();
        viewX = x - midX / zoom;
        viewY = y - midY / zoom;
        invalidate();
    }

    /** The stage pixel in the middle of the stage area. */
    int[] centre() {
        float midX = (TOOLS_W + (ui.vw - TOOLS_W) / 2) * unit(), midY = (TOP + (stageBottom() - TOP) / 2) * unit();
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

    private static final int G_NONE = 0, G_UI = 1, G_STAGE = 2, G_TRAY = 3, G_PLAY = 4, G_MAP = 5;
    private int gesture;
    private float downX, downY, lastX, lastY;
    private long downTime;
    private boolean strokeStarted, multi, longPressed, moved;
    private float pinchDist, pinchZoom, pinchFX, pinchFY, pinchVX, pinchVY;
    private DocObject dragObject;
    private int dragDX, dragDY;
    /** RINGS and LINE drags (stage px), and a point being dragged. */
    int[] dragFrom, dragTo;
    private Editor.PathHit dragVertex;
    private boolean vertexMoved;
    private int[] selAnchor;
    private float trayDown;
    static final long LONG_PRESS_MS = 450;
    static final float SLOP = 10;
    /** Two or three fingers down and up again within this, without a pan or pinch: undo / redo (as in drawing apps). */
    static final long FINGER_TAP_MS = 320;
    /** The most fingers down in this gesture, whether they panned or pinched, and the view before they came. */
    int maxPointers;
    private boolean multiMoved;
    private float[] multiView;

    /** The line just drawn with the LINE tool (its section's own path), kept with drag handles until another is drawn. */
    DocPath lineMade;
    /** Its shape (stage px): the kind (LINE_SLOPE / CURVE / LOOP); the ends and bow; or the loop's foot, floor, radius. */
    int lineKind, lineX0, lineY0, lineX1, lineY1, lineBow, loopCx, loopFloor, loopR;
    /** The handle being dragged: 0 none, 1 the start, 2 the end, 3 the bow, 4 the loop's radius. */
    int handle;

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
        // any touch ends STYLE's change-over at once (the touch itself goes on as always)
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) sweep.finish();
        if (action == MotionEvent.ACTION_DOWN) {
            gesture = G_UI;
            cursorOn = false;
            if (modal == M_NONE && !onWidget(vx, vy)) {
                if (inMap(vx, vy)) gesture = G_MAP;
                else if (inStage(vx, vy)) gesture = G_STAGE;
                else if (!inspectorOpen && vy > trayTop() + 36 && tab != TAB_SECTIONS && !trayCollapsed()) gesture = G_TRAY;
            }
            downX = lastX = e.getX();
            downY = lastY = e.getY();
            downTime = SystemClock.uptimeMillis();
            strokeStarted = multi = longPressed = moved = false;
            dragObject = null;
            selAnchor = null;
            trayDown = trayScroll;
            trayHeld = false;
            maxPointers = 1;
            multiMoved = false;
            handler.removeCallbacks(longPress);
            handler.removeCallbacks(uiHold);
            handler.removeCallbacks(trayHold);
            if (gesture == G_STAGE) {
                handler.postDelayed(longPress, LONG_PRESS_MS);
                // the hint slides away at the first touch on the stage
                if (hintOffset() == 0) hintAt = Math.min(hintAt, SystemClock.uptimeMillis() - HINT_MS);
                stageDown(e.getX(), e.getY());
            } else if (gesture == G_UI) {
                handler.postDelayed(uiHold, LONG_PRESS_MS);
            } else if (gesture == G_TRAY) {
                handler.postDelayed(trayHold, LONG_PRESS_MS);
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
            case G_MAP:
                mapTouch(vx);
                break;
            default:
                break;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            handler.removeCallbacks(longPress);
            handler.removeCallbacks(uiHold);
            handler.removeCallbacks(trayHold);
            gesture = G_NONE;
        }
        invalidate();
        return true;
    }

    /** A finger held on a button: the button's hold (UNDO: the history list, PLAY: play again). */
    private final Runnable uiHold = this::onUiHold;

    private void onUiHold() {
        if (gesture == G_UI && ui.hold()) invalidate();
    }

    /** A finger held on the tray: a part is pinned (or unpinned), a tile shows what its ground does. */
    private final Runnable trayHold = this::onTrayHold;

    private void onTrayHold() {
        if (gesture == G_TRAY && !moved && !partDrag) {
            trayHeld = true;
            trayHoldAt(downX / ui.scale, downY / ui.scale);
            invalidate();
        }
    }
    private boolean trayHeld;

    /** The light tick (VIEW > TICKS): the view's own haptic feedback, which the system's touch feedback setting rules. */
    void tick() {
        if (haptics) performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
    }

    private boolean onWidget(float vx, float vy) {
        for (RectF r : ui.lastFocusables) if (r.contains(vx, vy)) return true;
        return false;
    }

    private void stageDown(float x, float y) {
        int sx = stageX(x), sy = stageY(y);
        dragFrom = dragTo = null;
        dragVertex = null;
        vertexMoved = false;
        handle = 0;
        if (tool == T_LINE && (handle = handleAt(x, y)) != 0) {
            editor.history.begin("adjust line");
            return;
        }
        if (tool == T_RINGS || tool == T_LINE && lineMode != LINE_LOOP) {
            dragFrom = new int[] {snapped(sx), snapped(sy)};
            return;
        }
        if (tool == T_POINTS) {
            Editor.PathHit h = editor.pathAt(sx, sy, Math.round(12 / zoom * unit()));
            if (h != null && h.vertex >= 0) {
                dragVertex = h;
                pickedVertex = h;
            }
            return;
        }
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
            maxPointers = 2;
            multiView = new float[] {viewX, viewY, zoom};
            handler.removeCallbacks(longPress);
            pinchStart(e);
            return;
        }
        if (multi) {
            if (vertexMoved) {
                editor.history.end();
                vertexMoved = false;
            }
            if (handle != 0) {
                editor.history.end();
                handle = 0;
            }
            dragVertex = null;
            dragFrom = dragTo = null;
            if (action == MotionEvent.ACTION_POINTER_DOWN) maxPointers = Math.max(maxPointers, e.getPointerCount());
            if (action == MotionEvent.ACTION_MOVE && e.getPointerCount() >= 2) {
                pinchMove(e);
                // a pan or a pinch, not a tap
                if (multiView != null && (Math.abs(zoom / multiView[2] - 1) > 0.08f
                        || Math.hypot((viewX - multiView[0]) * zoom, (viewY - multiView[1]) * zoom) > 2 * SLOP * unit())) multiMoved = true;
            }
            if (action == MotionEvent.ACTION_POINTER_UP) {
                // keep panning with the finger that stays? stop instead: simpler and predictable
                pinchDist = 0;
            }
            if (action == MotionEvent.ACTION_UP && !multiMoved && SystemClock.uptimeMillis() - downTime < FINGER_TAP_MS) fingerTap();
            return;
        }
        float x = e.getX(), y = e.getY();
        if (action == MotionEvent.ACTION_MOVE) {
            if (Math.hypot(x - downX, y - downY) > SLOP * unit()) moved = true;
            if (!moved && !longPressed) return;
            if (longPressed && selAnchor != null) {
                editor.select(selAnchor[0], selAnchor[1], Math.floorDiv(stageX(x), T()), Math.floorDiv(stageY(y), T()));
                return;
            }
            if (handle != 0) {
                dragHandle(snapped(stageX(x)), snapped(stageY(y)));
                return;
            }
            if (dragVertex != null) {
                if (!vertexMoved) {
                    editor.history.begin("move point");
                    vertexMoved = true;
                }
                editor.moveVertex(dragVertex.section, dragVertex.path, dragVertex.vertex, snapped(stageX(x)), snapped(stageY(y)));
                return;
            }
            if (dragFrom != null) {
                dragTo = new int[] {snapped(stageX(x)), snapped(stageY(y))};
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
                        tick();
                    }
                    // fill in the cells between the last point and this one
                    float d = (float) Math.hypot(x - lastX, y - lastY);
                    int n = Math.max(1, (int) (d / Math.max(1, 8 * zoom)));
                    for (int i = 1; i <= n; i++) applyAt(lastX + (x - lastX) * i / n, lastY + (y - lastY) * i / n);
                    break;
                case T_SELECT:
                    if (selAnchor == null) selAnchor = new int[] {Math.floorDiv(stageX(downX), T()), Math.floorDiv(stageY(downY), T())};
                    editor.select(selAnchor[0], selAnchor[1], Math.floorDiv(stageX(x), T()), Math.floorDiv(stageY(y), T()));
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
            if (handle != 0) {
                editor.history.end();
                handle = 0;
                return;
            }
            if (strokeStarted) {
                editor.history.end();
                strokeStarted = false;
                return;
            }
            if (vertexMoved) {
                editor.history.end();
                vertexMoved = false;
                dragVertex = null;
                return;
            }
            dragVertex = null;
            if (dragFrom != null && dragTo != null && moved) {
                finishDrag();
                dragFrom = dragTo = null;
                return;
            }
            dragFrom = dragTo = null;
            if (dragObject != null && (dragDX != 0 || dragDY != 0)) {
                editor.history.end();
                // the part just dragged stays picked and the next tap works on parts (F-ED8: it used to paint a tile)
                if (tool != T_OBJECT && tool != T_SELECT) setTool(T_OBJECT);
                editor.selectedObject = dragObject;
                return;
            }
            if (longPressed && dragObject != null && tool != T_OBJECT && tool != T_SELECT) setTool(T_OBJECT);
            if (longPressed || moved) return;
            tap(x, y);
        }
    }

    private void applyAt(float x, float y) {
        int tx = Math.floorDiv(stageX(x), T()), ty = Math.floorDiv(stageY(y), T());
        if (tool == T_PAINT) editor.paint(tx, ty);
        else editor.erase(tx, ty);
    }

    private void tap(float x, float y) {
        int sx = stageX(x), sy = stageY(y), tx = Math.floorDiv(sx, T()), ty = Math.floorDiv(sy, T());
        switch (tool) {
            case T_PAINT:
            case T_ERASE: {
                // a tap on the part just moved or placed opens it rather than painting a tile over it (F-ED8)
                DocObject sel = editor.objectAt(sx, sy);
                if (sel != null && sel == editor.selectedObject) {
                    setTool(T_OBJECT);
                    selectObject(sel);
                    break;
                }
                boolean ok = tool == T_PAINT ? editor.paint(tx, ty) : editor.erase(tx, ty);
                if (!ok) toast("OUTSIDE EVERY SECTION");
                else tick();
                break;
            }
            case T_FILL:
                toast("FILLED " + editor.fill(tx, ty) + " CELLS");
                break;
            case T_SELECT: {
                DocObject o = editor.objectAt(sx, sy);
                if (o != null) {
                    editor.togglePicked(o);
                    toast(editor.picked.size() + " PICKED: LINE THEM UP ON THE BAR");
                } else {
                    editor.picked.clear();
                    editor.clearSelection();
                    editor.selectedObject = null;
                }
                break;
            }
            case T_RINGS: {
                Palettes.ObjectEntry ring = ringEntry();
                if (ring != null && editor.place(ring, sx, sy) != null) {
                    toast("RING. DRAG FOR A LINE, AN ARC OR A CIRCLE");
                    tick();
                }
                editor.selectedObject = null;
                break;
            }
            case T_LINE:
                if (lineMode == LINE_LOOP) placeLoop(sx, sy);
                else toast("DRAG FROM ONE END TO THE OTHER");
                break;
            case T_POINTS: {
                Editor.PathHit h = editor.pathAt(sx, sy, Math.round(12 / zoom * unit()));
                pickedVertex = h;
                if (h == null) {
                    showCollision = true;
                    toast("NO LINE HERE (THE WHITE LINES ARE GROUND)");
                } else {
                    toast(h.vertex >= 0 ? "POINT " + h.vertex + ": DRAG IT OR DELETE IT" : "LINE: ADD A POINT HERE ON THE BAR");
                }
                break;
            }
            case T_STAMP:
                if (stampBrush == null) {
                    toast("CHOOSE A STAMP IN THE STAMPS TAB");
                } else {
                    editor.pasteStamp(stampBrush, tx - stampBrush.cols() / 2, ty - stampBrush.rows() + 1);
                    editor.clearSelection();
                    toast("STAMPED " + stampBrush.name);
                    tick();
                }
                break;
            case T_OBJECT: {
                DocObject o = editor.objectAt(sx, sy);
                if (o != null && view == unleashed.editor.EditorViews.View.BUILD && o == editor.selectedObject && !unleashed.editor.PartCycle.options(o).isEmpty()) {
                    toast(unleashed.editor.PartCycle.next(editor, o)); // BUILD: tap the part again to change it
                } else if (o != null) {
                    selectObject(o);
                } else if (objectBrush != null) {
                    DocObject p = editor.place(objectBrush, sx, sy);
                    toast(p == null ? "OUTSIDE EVERY SECTION" : "PLACED " + objectBrush.name);
                    placed(p, objectBrush);
                } else {
                    toast("CHOOSE AN OBJECT IN THE TRAY");
                }
                break;
            }
            default:
                break;
        }
    }

    int snapped(int v) {
        int st = Math.max(1, editor.snap);
        return Math.round(v / (float) st) * st;
    }

    Palettes.ObjectEntry ringEntry() {
        if (objectBrush != null && objectBrush.template.kind == 6) return objectBrush;
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.name.equals("RING")) return e;
        return null;
    }

    /** The rings a ring drag would place, or null. */
    List<int[]> ringPreview() {
        if (dragFrom == null || dragTo == null) return null;
        int b = ringShape == RingTool.Shape.ARC ? -Math.max(bow, 8) * (dragTo[0] >= dragFrom[0] ? 1 : -1) : 0;
        return RingTool.forDrag(ringShape, dragFrom[0], dragFrom[1], dragTo[0], dragTo[1], b, ringSpacing);
    }

    DocPath linePreview() {
        if (dragFrom == null || dragTo == null || dragTo[0] == dragFrom[0] && dragTo[1] == dragFrom[1]) return null;
        return lineMode == LINE_CURVE ? PathTools.curve(dragFrom[0], dragFrom[1], dragTo[0], dragTo[1], bow) : PathTools.slope(dragFrom[0], dragFrom[1], dragTo[0], dragTo[1]);
    }

    /** Ends a RINGS or LINE drag: places the rings or adds the line. */
    void finishDrag() {
        if (tool == T_RINGS) {
            List<int[]> pts = ringPreview();
            Palettes.ObjectEntry ring = ringEntry();
            if (pts != null && ring != null) {
                toast("PLACED " + editor.placeAll(ring, pts) + " RINGS");
                tick();
            }
        } else if (tool == T_LINE) {
            DocPath p = linePreview();
            if (p != null) {
                DocPath added = editor.addPath(p);
                toast(added == null ? "OUTSIDE EVERY SECTION" : (lineMode == LINE_CURVE ? "CURVE" : "SLOPE") + " ADDED: DRAG ITS HANDLES TO SHAPE IT");
                showCollision = true;
                if (added != null) {
                    tick();
                    lineMade = added;
                    lineKind = lineMode;
                    boolean flip = dragTo[0] < dragFrom[0];
                    lineX0 = flip ? dragTo[0] : dragFrom[0];
                    lineY0 = flip ? dragTo[1] : dragFrom[1];
                    lineX1 = flip ? dragFrom[0] : dragTo[0];
                    lineY1 = flip ? dragFrom[1] : dragTo[1];
                    lineBow = bow;
                }
            }
        }
    }

    /** A loop standing on the ground under (x, y). */
    void placeLoop(int x, int y) {
        unleashed.advance.stage.CollisionMap m = built.get(editor).collision();
        for (int yy = Math.max(1, y); yy < m.height(); yy++) {
            if (m.solid(x, yy, 0) != 0 && m.solid(x, yy - 1, 0) == 0) {
                DocPath p = editor.addPath(PathTools.loop(x, yy - 1, loopRadius, Math.max(96, loopRadius * 2)));
                toast(p == null ? "OUTSIDE EVERY SECTION" : "LOOP ADDED: DRAG ITS TOP HANDLE TO SIZE IT (FOR ITS ART USE A LOOP STAMP)");
                showCollision = true;
                if (p != null) {
                    tick();
                    lineMade = p;
                    lineKind = LINE_LOOP;
                    loopCx = x;
                    loopFloor = yy - 1;
                    loopR = loopRadius;
                }
                return;
            }
        }
        toast("NO GROUND UNDER IT: TAP JUST ABOVE FLAT GROUND");
    }

    void selectObject(DocObject o) {
        editor.selectedObject = o;
        inspectorOpen = o != null;
    }

    /** A two-finger tap undoes, a three-finger tap redoes (the view goes back to where it was before the fingers came). */
    void fingerTap() {
        if (multiView != null) {
            viewX = multiView[0];
            viewY = multiView[1];
            zoom = multiView[2];
        }
        long now = System.currentTimeMillis();
        if (maxPointers >= 3) flash.redo(editor, now);
        else if (!flash.undo(editor, now)) flash.at = now;
        fixSelection();
        tick();
    }

    // ---- the LINE tool's handles (item 17: shape a line after drawing it; still the game's path records)

    /** The section the line just drawn is in, or null (undone, deleted, another stage). */
    Section lineSection() {
        if (lineMade == null) return null;
        for (Section s : editor.doc().sections) if (s.paths.contains(lineMade)) return s;
        return null;
    }

    /** The handles of the line just drawn: {which, stage x, stage y}. */
    List<int[]> lineHandles() {
        List<int[]> out = new ArrayList<>();
        if (lineSection() == null) return out;
        if (lineKind == LINE_LOOP) {
            int r = Math.max(PathTools.MIN_RADIUS, Math.min(PathTools.MAX_RADIUS, loopR));
            out.add(new int[] {4, loopCx, loopFloor - 2 * r});
            return out;
        }
        out.add(new int[] {1, lineX0, lineY0});
        out.add(new int[] {2, lineX1, lineY1});
        if (lineKind == LINE_CURVE) {
            double dx = lineX1 - lineX0, dy = lineY1 - lineY0, l = Math.max(1, Math.hypot(dx, dy));
            double nx = dy / l, ny = -dx / l;
            out.add(new int[] {3, (int) Math.round((lineX0 + lineX1) / 2.0 + nx * lineBow), (int) Math.round((lineY0 + lineY1) / 2.0 + ny * lineBow)});
        }
        return out;
    }

    /** The handle under screen point (x, y), or 0. */
    int handleAt(float x, float y) {
        float reach = 16 * unit();
        int best = 0;
        double bd = Double.MAX_VALUE;
        for (int[] h : lineHandles()) {
            double d = Math.hypot(screenX(h[1]) - x, screenY(h[2]) - y);
            if (d < reach && d < bd) {
                bd = d;
                best = h[0];
            }
        }
        return best;
    }

    /** Drags the held handle to stage px (x, y): the line is made again with its new shape (one undo step from grab to release). */
    void dragHandle(int x, int y) {
        Section s = lineSection();
        if (s == null) {
            handle = 0;
            return;
        }
        int kx0 = lineX0, ky0 = lineY0, kx1 = lineX1, ky1 = lineY1, kb = lineBow, kr = loopR;
        if (handle == 1) { lineX0 = x; lineY0 = y; }
        else if (handle == 2) { lineX1 = x; lineY1 = y; }
        else if (handle == 3) {
            double dx = lineX1 - lineX0, dy = lineY1 - lineY0, l = Math.max(1, Math.hypot(dx, dy));
            double nx = dy / l, ny = -dx / l;
            lineBow = (int) Math.max(-256, Math.min(256, Math.round((x - (lineX0 + lineX1) / 2.0) * nx + (y - (lineY0 + lineY1) / 2.0) * ny)));
        } else if (handle == 4) {
            loopR = Math.max(PathTools.MIN_RADIUS, Math.min(PathTools.MAX_RADIUS, (loopFloor - y) / 2));
        }
        if (lineKind != LINE_LOOP && lineX1 < lineX0) {
            // the ends crossed: keep the line left to right (as the game walks it)
            int t = lineX0; lineX0 = lineX1; lineX1 = t;
            t = lineY0; lineY0 = lineY1; lineY1 = t;
            handle = handle == 1 ? 2 : handle == 2 ? 1 : handle;
            lineBow = -lineBow;
        }
        DocPath np = lineKind == LINE_LOOP ? PathTools.loop(loopCx, loopFloor, loopR, Math.max(96, loopR * 2))
                : lineKind == LINE_CURVE ? PathTools.curve(lineX0, lineY0, lineX1, lineY1, lineBow) : PathTools.slope(lineX0, lineY0, lineX1, lineY1);
        StageDoc d = editor.doc();
        int fx = np.xs[0], fy = np.ys[0];
        boolean inside = np.points() >= 2 && (d.sectionAt(Math.floorDiv(fx, d.tile), Math.floorDiv(fy, d.tile)) != null || d.sectionAtColumn(Math.floorDiv(fx, d.tile)) != null);
        if (!inside || lineX0 == lineX1 && lineY0 == lineY1 && lineKind != LINE_LOOP) {
            lineX0 = kx0; lineY0 = ky0; lineX1 = kx1; lineY1 = ky1; lineBow = kb; loopR = kr;
            return;
        }
        editor.removePath(s, lineMade);
        DocPath added = editor.addPath(np);
        if (added != null) lineMade = added;
    }

    /**
     * ROUND THIS CORNER (POINTS tool, a point inside a line): the corner becomes a short curve, the point
     * moved back along the line in and four more points added up to the same distance along the line out.
     */
    void roundCorner(Editor.PathHit h) {
        DocPath p = h.path;
        Section s = h.section;
        int i = h.vertex, n = p.points();
        if (i <= 0 || i >= n - 1) {
            toast("ROUND WORKS ON A POINT INSIDE A LINE, NOT AN END");
            return;
        }
        double cx = s.px() + p.xs[i], cy = s.py() + p.ys[i];
        double ax = s.px() + p.xs[i - 1], ay = s.py() + p.ys[i - 1], bx = s.px() + p.xs[i + 1], by = s.py() + p.ys[i + 1];
        double la = Math.hypot(ax - cx, ay - cy), lb = Math.hypot(bx - cx, by - cy);
        double d = Math.min(32, Math.min(la, lb) / 2);
        if (d < 4) {
            toast("THE LINES BY THIS POINT ARE TOO SHORT TO ROUND");
            return;
        }
        double a1x = cx + (ax - cx) / la * d, a1y = cy + (ay - cy) / la * d, b1x = cx + (bx - cx) / lb * d, b1y = cy + (by - cy) / lb * d;
        editor.history.begin("round a corner");
        try {
            editor.moveVertex(s, p, i, (int) Math.round(a1x), (int) Math.round(a1y));
            int seg = i;
            for (int k = 1; k <= 5; k++) {
                double t = k / 5.0, u = 1 - t;
                int x = (int) Math.round(u * u * a1x + 2 * u * t * cx + t * t * b1x), y = (int) Math.round(u * u * a1y + 2 * u * t * cy + t * t * b1y);
                seg = editor.insertVertex(s, p, seg, x, y);
            }
        } finally {
            editor.history.end();
        }
        pickedVertex = null;
        toast("CORNER ROUNDED (5 POINTS ADDED)");
        tick();
    }

    // ---- options on a placed part (item 9)

    /** COPY: the same part (params, flip, activation) two tiles beside it, picked so a drag puts it in place. */
    void copyPart(DocObject o) {
        Section s = editor.sectionOf(o);
        if (s == null) return;
        if (o.isStart() || o.isGoal()) {
            toast("A STAGE HAS ONE START AND ONE GOAL: DRAG IT TO MOVE IT");
            return;
        }
        final DocObject c = o.copy();
        int dx = 2 * T();
        if (o.x + dx > s.widthPx() - T()) dx = -dx;
        c.x += dx;
        c.id = s.nextObjectId();
        final Section sec = s;
        editor.history.apply("copy " + Palettes.name(o), new unleashed.editor.History.Change() {
            @Override public void redo() { sec.objects.add(c); }
            @Override public void undo() { sec.objects.remove(c); }
        });
        selectObject(c);
        toast("A COPY BESIDE IT: HOLD AND DRAG IT WHERE IT GOES");
        tick();
    }

    /** SAME KIND: every part of this kind is picked (SELECT tool: line them up, space them out, delete them). */
    void pickSameKind(DocObject o) {
        editor.picked.clear();
        editor.clearSelection();
        for (Section s : editor.doc().sections) for (DocObject x : s.objects) if (x.kind == o.kind) editor.picked.add(x);
        int n = editor.picked.size();
        inspectorOpen = false;
        editor.selectedObject = null;
        setTool(T_SELECT);
        toast(n + " " + Palettes.name(o) + (n == 1 ? "" : " PARTS") + " PICKED: LINE UP, SPACE OR DELETE THEM");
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
            selAnchor = new int[] {Math.floorDiv(sx, T()), Math.floorDiv(sy, T())};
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

    /** A part being dragged from the tray onto the stage (finger at partX, partY, screen px). */
    boolean partDrag;
    float partX, partY;

    private void trayTouch(MotionEvent e, int action) {
        float vx = e.getX() / ui.scale, vy = e.getY() / ui.scale;
        if (trayHeld) {
            // a held part was pinned (or a tile looked at): the release does nothing more
            partDrag = false;
            return;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            float dx = e.getX() - downX, dy = e.getY() - downY;
            if (!moved && !partDrag && tab == TAB_OBJECTS && -dy > 2 * SLOP * unit() && -dy > Math.abs(dx)) {
                // dragged up out of the tray: the part under the finger goes with it onto the stage
                trayPick(downX / ui.scale, downY / ui.scale);
                partDrag = objectBrush != null;
            }
            if (partDrag) {
                partX = e.getX();
                partY = e.getY();
                return;
            }
            if (Math.hypot(dx, dy) > SLOP * unit()) moved = true;
            if (moved) trayScroll = Math.max(0, trayDown - dx / ui.scale);
        } else if (action == MotionEvent.ACTION_UP && partDrag) {
            partDrag = false;
            if (inStage(vx, vy) && objectBrush != null) {
                DocObject p = editor.place(objectBrush, stageX(e.getX()), stageY(e.getY()));
                toast(p == null ? "OUTSIDE EVERY SECTION" : "PLACED " + objectBrush.name);
                placed(p, objectBrush);
                // dropped from the tray: the next tap works on parts, never paints over it (F-ED8)
                setTool(T_OBJECT);
                if (p != null) editor.selectedObject = p;
            }
        } else if (action == MotionEvent.ACTION_CANCEL) {
            partDrag = false;
        } else if (action == MotionEvent.ACTION_UP && !moved) {
            trayPick(vx, vy);
        }
    }

    /** PLACE FEEL: the part just put down pops in (squashed, nearest only) with the blip. */
    DocObject popObj;
    Palettes.ObjectEntry popEntry;
    long popAt;

    void placed(DocObject o, Palettes.ObjectEntry e) {
        if (o == null) return;
        popObj = o;
        popEntry = e;
        popAt = System.currentTimeMillis();
        recentParts.used(e);
        host.setPref("recentParts", recentParts.save());
        tick();
        if (unleashed.editor.PlaceFeel.sound) blip();
        invalidate();
    }

    /** The BUILD view's recent parts (shown first in the tray). */
    final unleashed.editor.BuildParts recentParts = new unleashed.editor.BuildParts();

    private static short[] blipPcm;

    /** Our own synthesized blip (PlaceFeel), played once without waiting. */
    private static void blip() {
        if (blipPcm == null) blipPcm = unleashed.editor.PlaceFeel.blip();
        play(blipPcm);
    }

    /** One of our own synthesized sounds (16-bit mono at PlaceFeel.RATE), played once without waiting. */
    private static void play(short[] pcm) {
        try {
            android.media.AudioTrack t = new android.media.AudioTrack(android.media.AudioManager.STREAM_MUSIC, unleashed.editor.PlaceFeel.RATE,
                    android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT, pcm.length * 2, android.media.AudioTrack.MODE_STATIC);
            t.write(pcm, 0, pcm.length);
            t.setNotificationMarkerPosition(pcm.length - 1);
            t.setPlaybackPositionUpdateListener(new android.media.AudioTrack.OnPlaybackPositionUpdateListener() {
                @Override public void onMarkerReached(android.media.AudioTrack a) { a.release(); }
                @Override public void onPeriodicNotification(android.media.AudioTrack a) {}
            });
            t.play();
        } catch (RuntimeException e) {
            // no audio: silent
        }
    }

    /** TIDY of the parts in view (also on a shake of the phone). */
    void tidyInView() {
        int[] box = {stageX(0), stageY(0), stageX(getWidth()), stageY(getHeight())};
        toast(unleashed.editor.Tidy.tidy(editor, unleashed.editor.Tidy.targets(editor, box), built.get(editor)).toString());
        invalidate();
    }

    // ---- keys (keyboards and controllers: play mode and back)

    private boolean aHeld;

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (session != null) {
            if (keyCode == KeyEvent.KEYCODE_BUTTON_SELECT || keyCode == KeyEvent.KEYCODE_R && run != null) {
                restartPlay();
                return true;
            }
            return controllers.onKeyEvent(event) || super.onKeyDown(keyCode, event);
        }
        if (sweep.finish()) invalidate(); // any key or button ends STYLE's change-over at once
        if (modal == M_NONE && padKey(keyCode, event.getRepeatCount())) {
            invalidate();
            return true;
        }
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
        if (keyCode == KeyEvent.KEYCODE_BUTTON_A || keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
            if (aHeld && strokeStarted) {
                editor.history.end();
                strokeStarted = false;
            }
            aHeld = false;
        }
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (session != null && controllers.onGenericMotionEvent(event)) return true;
        return super.onGenericMotionEvent(event);
    }

    /**
     * Editing with a controller (the Retroid): the d-pad moves a cursor over the stage (one tile a
     * press), A uses the tool there (held: paints as the cursor moves; RINGS and LINE: A at the
     * start, A at the end), B cancels, L1 / R1 cycle the tools, L2 / R2 the tray's items, X undoes,
     * Y test-plays from the cursor, SELECT switches between the cursor and the buttons. Returns
     * true if the key was used.
     */
    boolean padKey(int keyCode, int repeat) {
        boolean dpad = keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || keyCode == KeyEvent.KEYCODE_DPAD_UP
                || keyCode == KeyEvent.KEYCODE_DPAD_DOWN;
        if (keyCode == KeyEvent.KEYCODE_BUTTON_SELECT) {
            cursorOn = !cursorOn;
            if (cursorOn) startCursor();
            else ui.key(KeyEvent.KEYCODE_DPAD_UP);
            toast(cursorOn ? "CURSOR: D-PAD MOVES, A USES THE TOOL" : "BUTTONS: D-PAD MOVES, A PRESSES, SELECT: BACK TO THE CURSOR");
            return true;
        }
        if (!cursorOn) {
            // the first d-pad press on the editor goes to the cursor; SELECT reaches the buttons
            if (dpad && !ui.usingPad && !inspectorOpen) {
                startCursor();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_BUTTON_L1 || keyCode == KeyEvent.KEYCODE_BUTTON_R1) {
                startCursor();
            } else {
                return false;
            }
        }
        int step = T(); // a tile a press (16 or 20 px)
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT: moveCursor(-step, 0); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: moveCursor(step, 0); return true;
            case KeyEvent.KEYCODE_DPAD_UP: moveCursor(0, -step); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: moveCursor(0, step); return true;
            case KeyEvent.KEYCODE_BUTTON_L1: cycleTool(-1); return true;
            case KeyEvent.KEYCODE_BUTTON_R1: cycleTool(1); return true;
            case KeyEvent.KEYCODE_BUTTON_L2: cycleItem(-1); return true;
            case KeyEvent.KEYCODE_BUTTON_R2: cycleItem(1); return true;
            case KeyEvent.KEYCODE_BUTTON_X: editor.history.undo(); fixSelection(); toast("UNDO"); return true;
            case KeyEvent.KEYCODE_BUTTON_Y: startPlay(cursorX, cursorY); return true;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER:
                if (repeat > 0) return true;
                aHeld = true;
                cursorUse();
                return true;
            case KeyEvent.KEYCODE_BUTTON_B:
                if (dragFrom != null) { dragFrom = dragTo = null; toast("CANCELLED"); return true; }
                if (editor.selection() != null || !editor.picked.isEmpty()) { editor.clearSelection(); editor.picked.clear(); return true; }
                cursorOn = false;
                return false;
            default:
                return false;
        }
    }

    /** L1 / R1: the previous / next tool this view shows (BUILD skips LINE and POINTS). */
    private void cycleTool(int d) {
        int t = tool;
        for (int i = 0; i < TOOL_NAMES.length; i++) {
            t = Math.floorMod(t + d, TOOL_NAMES.length);
            if (toolShown(t)) break;
        }
        setTool(t);
        toast(TOOL_NAMES[tool] + ": " + TOOL_HELP[tool]);
    }

    void setTool(int t) {
        if (t != tool) showHint();
        tool = t;
        if (t == T_OBJECT && tab != TAB_OBJECTS) { leaveTab(); tab = TAB_OBJECTS; }
        if (t == T_STAMP && tab != TAB_STAMPS) { leaveTab(); tab = TAB_STAMPS; }
        if (t == T_POINTS || t == T_LINE) showCollision = true;
        dragFrom = dragTo = null;
    }

    private void startCursor() {
        cursorOn = true;
        int[] c = centre();
        cursorX = Math.floorDiv(c[0], T()) * T() + T() / 2;
        cursorY = Math.floorDiv(c[1], T()) * T() + T() / 2;
    }

    private void moveCursor(int dx, int dy) {
        cursorX += dx;
        cursorY += dy;
        float sx = screenX(cursorX) / unit(), sy = screenY(cursorY) / unit();
        if (sx < TOOLS_W + 30 || sx > ui.vw - 30 || sy < TOP + 30 || sy > stageBottom() - 30) centreOn(cursorX, cursorY);
        if (dragFrom != null) dragTo = new int[] {snapped(cursorX), snapped(cursorY)};
        if (aHeld && (tool == T_PAINT || tool == T_ERASE)) {
            if (!strokeStarted) {
                editor.history.begin(tool == T_PAINT ? "paint" : "erase");
                strokeStarted = true;
            }
            applyAt(screenX(cursorX), screenY(cursorY));
        }
    }

    /** A at the cursor: the tool's tap (RINGS / LINE: the first A starts, the second ends). */
    private void cursorUse() {
        if (tool == T_RINGS || tool == T_LINE && lineMode != LINE_LOOP) {
            if (dragFrom == null) {
                dragFrom = new int[] {snapped(cursorX), snapped(cursorY)};
                dragTo = dragFrom.clone();
                toast("MOVE TO THE OTHER END, THEN A");
            } else {
                finishDrag();
                dragFrom = dragTo = null;
            }
            return;
        }
        if (tool == T_PAINT || tool == T_ERASE) {
            editor.history.begin(tool == T_PAINT ? "paint" : "erase");
            strokeStarted = true;
            applyAt(screenX(cursorX), screenY(cursorY));
            return;
        }
        tap(screenX(cursorX), screenY(cursorY));
    }

    /** L2 / R2: the tray's previous / next item becomes the brush. */
    private void cycleItem(int d) {
        int n = itemCount();
        if (n == 0) return;
        int cur = 0;
        for (int i = 0; i < n; i++) if (itemSelected(i)) cur = i;
        int next = Math.floorMod(cur + d, n);
        pickItem(next);
        float cw = cellW();
        int col = next / rowsInTray();
        trayScroll = Math.max(0, col * cw - (ui.vw - 16) / 2);
        toast(brushText());
    }

    /** Back: leaves play, closes a dialog or the inspector, or leaves the editor. */
    void back() {
        if (session != null) stopPlay();
        else if (modal == M_TOUR) endTour();
        else if (modal != M_NONE) modal = M_NONE;
        else if (inspectorOpen) { inspectorOpen = false; editor.selectedObject = null; }
        else if (dragFrom != null) dragFrom = dragTo = null;
        else if (editor.selection() != null || !editor.picked.isEmpty()) { editor.clearSelection(); editor.picked.clear(); }
        else if (pickedVertex != null) pickedVertex = null;
        else leave();
        invalidate();
    }

    /** Leaving with unsaved changes asks first (a version is kept either way). */
    void leave() {
        if (editor.version() == savedVersion) {
            host.close();
            return;
        }
        afterUnsaved = host::close;
        modal = M_UNSAVED;
    }

    /** Runs {@code r} now, or after asking about unsaved changes. */
    void unsavedThen(Runnable r) {
        if (editor.version() == savedVersion) {
            r.run();
            return;
        }
        afterUnsaved = r;
        modal = M_UNSAVED;
    }

    /** Keeps a version of the stage (the newest 20 per stage stay). */
    void keepVersion() {
        try {
            versions().save(fileName != null ? fileName : editor.doc().name, editor.doc());
        } catch (Exception e) {
            // not kept
        }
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
        beginPieces();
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
            mascotCaption();
        }
        drawToast();
        ui.end();
        canvas.drawBitmap(frame, new Rect(0, 0, fw, fh), new Rect(0, 0, vwPx, vh), blit);
        drawPartFeel(canvas);
        if (piecesPending) postInvalidateOnAnimation(); // the pieces this frame left: the next frames draw them
        if (back) back();
    }

    // ---- drawing the stage progressively: never seconds of piece drawing in one frame (an ANR on a phone)

    /** Piece drawing per frame on the screen (ms): what's left goes to the next frames. */
    static final long PIECE_BUDGET_MS = 12;
    private long pieceDeadline;
    private int piecesMade;
    /** True when this frame left pieces to draw (the next frame goes on with them). */
    boolean piecesPending;

    /**
     * A frame begins: the piece-drawing budget (only on a screen; a picture drawn off screen, as in the
     * tests, is drawn whole), and the caches made big enough for what the view shows, so a frame never
     * pushes out the pieces it draws.
     */
    private void beginPieces() {
        piecesPending = false;
        piecesMade = 0;
        pieceDeadline = isAttachedToWindow() ? SystemClock.uptimeMillis() + PIECE_BUDGET_MS : Long.MAX_VALUE;
        int s = ChunkRenderer.SIZE;
        float z = Math.max(0.05f, zoom);
        int cols = (int) Math.ceil(getWidth() / z / s) + 2, rows = (int) Math.ceil(getHeight() / z / s) + 2;
        StageDoc d = editor.doc();
        cols = Math.min(cols, d.widthTiles() * T() / s + 2);
        rows = Math.min(rows, d.heightTiles() * T() / s + 2);
        int views = 1 + (showCollision ? 1 : 0) + (showLayers ? 1 : 0);
        renderer.ensureCapacity(cols * rows * views + 16);
        pieceMapMax = Math.max(200, renderer.capacity());
    }

    /** The bitmaps kept for the pieces (see {@link #beginPieces}). */
    private int pieceMapMax = 200;

    /** The part following the finger out of the tray, and the pop of the part just put down (nearest, whole-number or stepped). */
    private void drawPartFeel(Canvas c) {
        int k = Math.max(1, Math.round(zoom));
        if (partDrag && objectBrush != null) {
            if (inStage(partX / ui.scale, partY / ui.scale)) {
                // over the stage: the ghost where it will land
                drawGhost(c, objectBrush, stageX(partX), stageY(partY));
            } else {
                Bitmap b = objectThumb(objectBrush);
                c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()),
                        new RectF(partX - b.getWidth() * k / 2f, partY - b.getHeight() * k, partX + b.getWidth() * k / 2f, partY), blit);
            }
        } else if (tool == T_OBJECT && objectBrush != null && modal == M_NONE && !inspectorOpen) {
            // the finger held on an empty spot (a tap places on release), or the controller's cursor
            if (gesture == G_STAGE && !multi && !moved && !longPressed && dragObject == null) {
                int sx = stageX(downX), sy = stageY(downY);
                if (editor.objectAt(sx, sy) == null) drawGhost(c, objectBrush, sx, sy);
            } else if (cursorOn) {
                drawGhost(c, objectBrush, cursorX, cursorY);
            }
        }
        if (popObj == null || popEntry == null) return;
        int[] sq = unleashed.editor.PlaceFeel.squash(System.currentTimeMillis() - popAt);
        Section s = editor.sectionOf(popObj);
        if (sq == null || s == null) {
            popObj = null;
            return;
        }
        Bitmap b = objectThumb(popEntry);
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h], size = new int[2];
        b.getPixels(px, 0, w, 0, 0, w, h);
        int[] out = unleashed.editor.PlaceFeel.squashed(px, w, h, sq, size);
        Bitmap q = Bitmap.createBitmap(out, size[0], size[1], Bitmap.Config.ARGB_8888);
        int[] bd = Art.drawnBounds(popObj);
        float cx = screenX(s.px() + popObj.x + (bd[0] + bd[2]) / 2f), by = screenY(s.py() + popObj.y + bd[3] + 1);
        float sw = size[0] * zoom, sh = size[1] * zoom;
        c.drawBitmap(q, new Rect(0, 0, size[0], size[1]), new RectF(cx - sw / 2, by - sh, cx + sw / 2, by), blit);
        postInvalidateDelayed(30);
    }

    private final Map<String, Bitmap> ghosts = new HashMap<>();

    /**
     * The ghost of a part before it is placed (item 19): its picture with every other pixel left out (a
     * dithered checker, whole pixels, no see-through blending) where it would land at stage px (x, y).
     */
    private void drawGhost(Canvas c, Palettes.ObjectEntry e, int x, int y) {
        // keyed by the style too: the picture (and its box) is the style's
        String gk = unleashed.editor.StyleSwitch.style() + "/" + e.name;
        Bitmap g = ghosts.get(gk);
        if (g == null) {
            Bitmap b = objectThumb(e);
            int w = b.getWidth(), h = b.getHeight();
            int[] px = new int[w * h];
            b.getPixels(px, 0, w, 0, 0, w, h);
            for (int yy = 0; yy < h; yy++) for (int xx = 0; xx < w; xx++) if (((xx + yy) & 1) != 0) px[xx + yy * w] = 0;
            g = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
            if (ghosts.size() > 64) ghosts.clear();
            ghosts.put(gk, g);
        }
        int[] bd = Art.drawnBounds(e.template);
        int ox = snapped(x), oy = snapped(y);
        float l = screenX(ox + bd[0]), t = screenY(oy + bd[1]);
        c.drawBitmap(g, new Rect(0, 0, g.getWidth(), g.getHeight()), new RectF(l, t, l + g.getWidth() * zoom, t + g.getHeight() * zoom), blit);
    }

    private Bitmap piece(int view, int cx, int cy) {
        Stage b = view == ChunkRenderer.LAYERS ? built.get(editor) : null;
        long key = ((long) view << 56) ^ ((long) (cy & 0xFFFFFF) << 28) ^ (cx & 0xFFFFFFF);
        if (piecesMade > 0 && SystemClock.uptimeMillis() > pieceDeadline && !renderer.ready(editor.doc(), view, cx, cy, b)) {
            // this frame's budget is spent: the piece as it was (or nothing yet), drawn afresh next frame
            piecesPending = true;
            Object[] old = pieces.get(key);
            return old == null ? null : (Bitmap) old[1];
        }
        if (!renderer.ready(editor.doc(), view, cx, cy, b)) piecesMade++;
        int[] px = renderer.piece(editor.doc(), view, cx, cy, b);
        if (px == null) return null;
        Object[] e = pieces.get(key);
        if (e != null && e[0] == px) return (Bitmap) e[1];
        Bitmap bm = e != null && e[1] != null ? (Bitmap) e[1] : Bitmap.createBitmap(ChunkRenderer.SIZE, ChunkRenderer.SIZE, Bitmap.Config.ARGB_8888);
        bm.setPixels(px, 0, ChunkRenderer.SIZE, 0, 0, ChunkRenderer.SIZE, ChunkRenderer.SIZE);
        if (pieces.size() > pieceMapMax) pieces.clear();
        pieces.put(key, new Object[] {px, bm});
        return bm;
    }

    private void drawStage(Canvas c) {
        StageDoc doc = editor.doc();
        int w = getWidth(), h = getHeight();
        int s = ChunkRenderer.SIZE;
        int cx0 = (int) Math.floor(viewX / s), cx1 = (int) Math.floor((viewX + w / zoom) / s);
        int cy0 = (int) Math.floor(viewY / s), cy1 = (int) Math.floor((viewY + h / zoom) / s);
        int sw = doc.widthTiles() * T(), sh = doc.heightTiles() * T();
        Rect src = new Rect(0, 0, s, s);
        RectF dst = new RectF();
        // STYLE's change-over: right of the front the old picture (a piece wholly there isn't even made yet)
        long now = SystemClock.uptimeMillis();
        boolean sweeping = !sweepKeeping && sweep.active(now);
        if (sweeping && (sweepOld == null || sweepOld.getWidth() != w || sweepOld.getHeight() != h)) {
            sweeping = false; // the screen changed size: the kept picture doesn't fit, the new style at once
            sweep.finish();
        }
        float front = sweeping ? sweepFront(now) : 0;
        drawBackdrop(c, sw, sh);
        for (int cy = Math.max(0, cy0); cy <= cy1 && cy * s < sh; cy++) {
            for (int cx = Math.max(0, cx0); cx <= cx1 && cx * s < sw; cx++) {
                dst.set(screenX(cx * s), screenY(cy * s), screenX((cx + 1) * s), screenY((cy + 1) * s));
                Bitmap p = sweeping && dst.left >= front ? null : piece(ChunkRenderer.PICTURE, cx, cy);
                if (p != null) c.drawBitmap(p, src, dst, stagePaint);
                if (sweeping) drawSweepOld(c, dst, front);
                if (sweepKeeping) continue;
                overlayPaint.setAlpha(Math.round(255 * Math.max(0.1f, Math.min(1, overlayAlpha))));
                if (showCollision) {
                    p = piece(ChunkRenderer.COLLISION, cx, cy);
                    if (p != null) c.drawBitmap(p, src, dst, overlayPaint);
                }
                if (showLayers) {
                    p = piece(ChunkRenderer.LAYERS, cx, cy);
                    if (p != null) c.drawBitmap(p, src, dst, overlayPaint);
                }
            }
        }
        if (sweepKeeping) return; // the old picture only
        float u = unit();
        if (showGrid && zoom >= 3) {
            line.setColor(0x1CFFFFFF);
            line.setStrokeWidth(1);
            for (Section sec : doc.sections) {
                for (int tx = 0; tx <= sec.cols; tx++) {
                    float x = screenX(sec.px() + tx * T());
                    if (x >= 0 && x <= w) c.drawLine(x, screenY(sec.py()), x, screenY(sec.py() + sec.heightPx()), line);
                }
                for (int ty = 0; ty <= sec.rows; ty++) {
                    float y = screenY(sec.py() + ty * T());
                    if (y >= 0 && y <= h) c.drawLine(screenX(sec.px()), y, screenX(sec.px() + sec.widthPx()), y, line);
                }
            }
        }
        if (showCollision || tool == T_POINTS || tool == T_LINE) {
            line.setStrokeWidth(Math.max(2, u * 1.5f));
            fillPaint.setStyle(Paint.Style.FILL);
            for (Section sec : doc.sections) {
                for (DocPath p : sec.paths) {
                    for (int i = 0; i + 1 < p.points(); i++) {
                        int f = (p.flags & 0x8000) != 0 ? p.segFlags[i] : 0;
                        line.setColor((p.flags & 0x1000) != 0 ? 0xFF40E0FF : (f & 0x200) != 0 ? 0xFFFFE040 : (f & 0x100) != 0 && (f & 0x8000) == 0 ? 0xFFFF9030 : 0xFFFFFFFF);
                        c.drawLine(screenX(sec.px() + p.xs[i]), screenY(sec.py() + p.ys[i]), screenX(sec.px() + p.xs[i + 1]), screenY(sec.py() + p.ys[i + 1]), line);
                    }
                    if (tool == T_POINTS) {
                        // big handles to grab
                        float r = 6 * u;
                        for (int i = 0; i < p.points(); i++) {
                            boolean sel = pickedVertex != null && pickedVertex.path == p && pickedVertex.vertex == i;
                            fillPaint.setColor(sel ? 0xFFF8EA04 : 0xFFFFFFFF);
                            float x = screenX(sec.px() + p.xs[i]), y = screenY(sec.py() + p.ys[i]);
                            c.drawRect(x - r, y - r, x + r, y + r, fillPaint);
                            fillPaint.setColor(0xFF020662);
                            c.drawRect(x - r / 2, y - r / 2, x + r / 2, y + r / 2, fillPaint);
                        }
                    }
                }
            }
            if (pickedVertex != null && pickedVertex.vertex < 0 && pickedVertex.segment >= 0 && pickedVertex.segment + 1 < pickedVertex.path.points()) {
                DocPath p = pickedVertex.path;
                Section sec = pickedVertex.section;
                line.setColor(0xFFF8EA04);
                line.setStrokeWidth(Math.max(3, u * 3));
                int i = pickedVertex.segment;
                c.drawLine(screenX(sec.px() + p.xs[i]), screenY(sec.py() + p.ys[i]), screenX(sec.px() + p.xs[i + 1]), screenY(sec.py() + p.ys[i + 1]), line);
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
        // what objects do (enemy boxes, platform travel, launch arcs, switches), regions
        drawMarks(c, doc, u);
        drawPro(c, doc, u);
        // the selected and picked objects
        List<DocObject> sels = new ArrayList<>(editor.picked);
        if (editor.selectedObject != null && !sels.contains(editor.selectedObject)) sels.add(editor.selectedObject);
        for (DocObject sel : sels) {
            Section ss = editor.sectionOf(sel);
            if (ss == null) continue;
            int[] b = Art.drawnBounds(sel);
            line.setColor(editor.picked.contains(sel) ? 0xFF50FFA0 : 0xFFF8EA04);
            line.setStrokeWidth(Math.max(3, u * 2));
            c.drawRect(screenX(ss.px() + sel.x + b[0]) - 3, screenY(ss.py() + sel.y + b[1]) - 3, screenX(ss.px() + sel.x + b[2] + 1) + 3,
                    screenY(ss.py() + sel.y + b[3] + 1) + 3, line);
        }
        if (showTrail) drawTrail(c, u);
        drawPreview(c, u);
        drawHandles(c, u);
        line.setStrokeWidth(Math.max(2, u * 1.5f));
        for (Section sec : doc.sections) {
            line.setColor(0xFF03A1FB);
            c.drawRect(screenX(sec.px()), screenY(sec.py()), screenX(sec.px() + sec.widthPx()), screenY(sec.py() + sec.heightPx()), line);
        }
        int[] r = editor.selection();
        if (r != null) {
            Paint fill = new Paint();
            fill.setColor(0x30FFFFFF);
            c.drawRect(screenX(r[0] * T()), screenY(r[1] * T()), screenX((r[2] + 1) * T()), screenY((r[3] + 1) * T()), fill);
            line.setColor(0xFFFFFFFF);
            c.drawRect(screenX(r[0] * T()), screenY(r[1] * T()), screenX((r[2] + 1) * T()), screenY((r[3] + 1) * T()), line);
        }
        if (cursorOn) {
            float x = screenX(cursorX), y = screenY(cursorY), k = 10 * u;
            line.setColor(0xFF000000);
            line.setStrokeWidth(Math.max(5, u * 4));
            c.drawLine(x - k, y, x + k, y, line);
            c.drawLine(x, y - k, x, y + k, line);
            line.setColor(0xFFF8EA04);
            line.setStrokeWidth(Math.max(2, u * 2));
            c.drawLine(x - k, y, x + k, y, line);
            c.drawLine(x, y - k, x, y + k, line);
            float tx = Math.floorDiv(cursorX, T()) * T();
            float ty = Math.floorDiv(cursorY, T()) * T();
            c.drawRect(screenX(tx), screenY(ty), screenX(tx + T()), screenY(ty + T()), line);
        }
        if (sweeping && !sweep.preparing()) {
            drawSweepEdge(c, front, now);
            postInvalidateOnAnimation();
        }
    }

    private Stage lastBuiltForMarks;

    // ---- the backdrop (F-ED5): the background layer once behind the whole view, as the game scrolls it
    private Bitmap backdropBitmap;
    private unleashed.editor.Backdrop backdrop;
    private long backdropKey;
    private Object backdropDoc;

    private void drawBackdrop(Canvas c, int sw, int sh) {
        StageDoc doc = editor.doc();
        if (!renderer.backdropShown(doc)) return;
        long key = unleashed.editor.Backdrop.key(doc);
        if (backdropDoc != doc || key != backdropKey) {
            backdrop = unleashed.editor.Backdrop.of(doc);
            backdropBitmap = backdrop == null ? null : Bitmap.createBitmap(backdrop.px, backdrop.width, backdrop.height, Bitmap.Config.ARGB_8888);
            backdropKey = key;
            backdropDoc = doc;
        }
        if (backdrop == null || backdropBitmap == null) return;
        int w = getWidth(), h = getHeight();
        // only over the stage (outside it the pieces' own dark colour, or nothing)
        float l = Math.max(0, screenX(0)), t = Math.max(0, screenY(0)), r = Math.min(w, screenX(sw)), b = Math.min(h, screenY(sh));
        if (l >= r || t >= b) return;
        c.save();
        c.clipRect(l, t, r, b);
        int camX = (int) Math.floor(viewX), camY = (int) Math.floor(viewY);
        int[] at = backdrop.place(camX, camY, Math.round(w / zoom), Math.round(h / zoom));
        int bw = backdrop.width, bh = backdrop.height;
        // copies of the layer covering the view: repeated where the game repeats it, else one
        int x0 = at[0], y0 = at[1];
        if (backdrop.wrapX) x0 = at[0] + Math.floorDiv(stageX(l) - at[0], bw) * bw;
        if (backdrop.wrapY) y0 = at[1] + Math.floorDiv(stageY(t) - at[1], bh) * bh;
        int xEnd = backdrop.wrapX ? stageX(r) + 1 : at[0] + bw - 1, yEnd = backdrop.wrapY ? stageY(b) + 1 : at[1] + bh - 1;
        Rect src = new Rect();
        RectF dst = new RectF();
        for (int y = y0; y <= yEnd; y += bh) {
            for (int x = x0; x <= xEnd; x += bw) {
                src.set(0, 0, bw, bh);
                dst.set(screenX(x), screenY(y), screenX(x + bw), screenY(y + bh));
                c.drawBitmap(backdropBitmap, src, dst, stagePaint);
            }
        }
        // past a layer that isn't repeated: the colour its edge mostly has (the game never shows past it)
        float lx = screenX(at[0]), rx = screenX(at[0] + bw), ty = screenY(at[1]), by = screenY(at[1] + bh);
        if (!backdrop.wrapX) {
            if (lx > l) { fillPaint.setColor(backdrop.fillLeft); c.drawRect(l, backdrop.wrapY ? t : Math.max(t, ty), lx, backdrop.wrapY ? b : Math.min(b, by), fillPaint); }
            if (rx < r) { fillPaint.setColor(backdrop.fillRight); c.drawRect(rx, backdrop.wrapY ? t : Math.max(t, ty), r, backdrop.wrapY ? b : Math.min(b, by), fillPaint); }
        }
        if (backdrop.repeatRows) {
            // BACKGROUND SCROLL: PARALLAX: above the picture its top row goes on, below it its bottom row (one row
            // stretched with the stage's paint: whole pixels, as the game's repeated rows)
            for (int x = x0; x <= xEnd; x += bw) {
                if (ty > t) {
                    src.set(0, 0, bw, 1);
                    dst.set(screenX(x), t, screenX(x + bw), ty);
                    c.drawBitmap(backdropBitmap, src, dst, stagePaint);
                }
                if (by < b) {
                    src.set(0, bh - 1, bw, bh);
                    dst.set(screenX(x), by, screenX(x + bw), b);
                    c.drawBitmap(backdropBitmap, src, dst, stagePaint);
                }
            }
        } else if (!backdrop.wrapY) {
            if (ty > t) { fillPaint.setColor(backdrop.fillAbove); c.drawRect(l, t, r, ty, fillPaint); }
            if (by < b) { fillPaint.setColor(backdrop.fillBelow); c.drawRect(l, by, r, b, fillPaint); }
        }
        c.restore();
    }

    /** PRO: the gates and the ground angles; and the undo flash with the mascot (both views). */
    private void drawPro(Canvas c, StageDoc doc, float u) {
        if (showGates) {
            line.setPathEffect(null);
            for (Overlays.Mark m : unleashed.editor.Gates.marks(doc, built.get(editor))) {
                line.setColor(m.argb);
                line.setStrokeWidth(Math.max(3, u * 2));
                if (m.type == Overlays.Mark.RECT) c.drawRect(screenX(m.pts[0]), screenY(m.pts[1]), screenX(m.pts[2]), screenY(m.pts[3]), line);
                else for (int i = 0; i + 3 < m.pts.length; i += 2) c.drawLine(screenX(m.pts[i]), screenY(m.pts[i + 1]), screenX(m.pts[i + 2]), screenY(m.pts[i + 3]), line);
            }
        }
        if (angleLayer >= 0) {
            int t = doc.tile;
            int[] box = {(int) stageX(0), (int) stageY(0), (int) stageX(getWidth()), (int) stageY(getHeight())};
            line.setPathEffect(null);
            line.setStrokeWidth(Math.max(2, u * 1.5f));
            for (int[] a : unleashed.editor.EditorViews.angles(built.get(editor), angleLayer, t, box)) {
                float cx = screenX(a[0] * t + t / 2f), cy = screenY(a[1] * t + t / 2f);
                double r = Math.toRadians(a[2]), len = t * zoom / 2;
                line.setColor(a[2] == 0 ? 0xFF50FFA0 : Math.abs(a[2]) <= 45 ? 0xFFF8EA04 : 0xFFFF6040);
                c.drawLine((float) (cx - Math.cos(r) * len), (float) (cy + Math.sin(r) * len), (float) (cx + Math.cos(r) * len), (float) (cy - Math.sin(r) * len), line);
            }
        }
        long now = System.currentTimeMillis();
        if (flash.showing(now)) {
            Paint f = new Paint();
            f.setColor(((int) (160 * flash.flash(now)) << 24) | 0xFFFFFF);
            for (int[] r : flash.rects) c.drawRect(screenX(r[0]), screenY(r[1]), Math.max(screenX(r[0]) + 2, screenX(r[2])), Math.max(screenY(r[1]) + 2, screenY(r[3])), f);
            int sz = unleashed.editor.Mascot.SIZE, k = unleashed.editor.Mascot.scaleFor((int) (48 * u));
            Bitmap m = Bitmap.createBitmap(unleashed.editor.Mascot.frame(flash.direction, now - flash.at), sz, sz, Bitmap.Config.ARGB_8888);
            float mx = getWidth() - sz * k - 16, my = getHeight() - sz * k - 16 - (540 - stageBottom()) * u;
            mascotTop = my / u;
            mascotLeft = mx / u;
            c.drawBitmap(m, new Rect(0, 0, sz, sz), new RectF(mx, my, mx + sz * k, my + sz * k), blit); // whole-number scale, no filtering
            postInvalidateDelayed(40);
        }
    }

    /** Where TOCK is (virtual units), for its caption. */
    private float mascotTop, mascotLeft;

    /**
     * TOCK's caption ("UNDO PAINT  (12 LEFT)") beside the mascot, kept whole on the screen: wrapped onto a
     * second line rather than cut off (F-ED9).
     */
    private void mascotCaption() {
        if (!flash.showing(System.currentTimeMillis()) || mascotLeft <= 0) return;
        String cap = flash.caption(editor);
        float right = mascotLeft - 8, maxW = Math.max(120, right - TOOLS_W - 16);
        float tw = ui.textW(F_BOLD, 16, cap, 1);
        int lines = tw + 24 <= maxW ? 1 : ui.textLines(F_BOLD, 16, maxW - 24, cap, 1);
        float w = Math.min(maxW, tw + 24), h = lines * 20 + 16;
        float x = Math.max(TOOLS_W + 8, right - w), y = Math.max(TOP + 4, Math.min(mascotTop, stageBottom() - h - 4));
        bar(x, y, w, h);
        if (lines == 1) ui.outlined(F_BOLD, 16, x + 12, y + 8, rgb(K_TEXT_Y), cap, 1, 2, K_NAVY);
        else ui.textWrap(F_BOLD, 16, x + 12, y + 8, w - 24, 20, rgb(K_TEXT_Y), cap, 1);
    }

    private void drawMarks(Canvas c, StageDoc doc, float u) {
        overlays.enemies = overlays.platforms = overlays.arcs = showBehaviour;
        overlays.switches = showBehaviour || showLayers;
        overlays.regions = true;
        // the launch arcs need the built stage: built when shown, else the last one
        Stage b = null;
        if (showBehaviour || showLayers) b = built.get(editor);
        Paint text = new Paint();
        text.setColor(0xFFFFFFFF);
        text.setTextSize(Math.max(12, 8 * u));
        text.setAntiAlias(false);
        text.setTypeface(ui.fonts[F_REG]);
        int w = getWidth(), h = getHeight();
        for (Overlays.Mark m : overlays.all(doc, b)) {
            int[] bd = m.bounds();
            if (screenX(bd[2]) < 0 || screenX(bd[0]) > w || screenY(bd[3]) < 0 || screenY(bd[1]) > h) continue;
            line.setColor(m.argb);
            line.setStrokeWidth(Math.max(2, u * (m.dashed ? 1f : 1.5f)));
            line.setPathEffect(m.dashed ? new android.graphics.DashPathEffect(new float[] {6 * u, 4 * u}, 0) : null);
            if (m.type == Overlays.Mark.RECT) {
                c.drawRect(screenX(m.pts[0]), screenY(m.pts[1]), screenX(m.pts[2]), screenY(m.pts[3]), line);
                if (m.label != null && zoom >= 1.5f) {
                    text.setColor(m.argb);
                    c.drawText(m.label, screenX(m.pts[0]) + 3, screenY(m.pts[1]) + text.getTextSize(), text);
                }
            } else if (m.type == Overlays.Mark.LINE) {
                for (int i = 0; i + 3 < m.pts.length; i += 2) c.drawLine(screenX(m.pts[i]), screenY(m.pts[i + 1]), screenX(m.pts[i + 2]), screenY(m.pts[i + 3]), line);
            } else {
                fillPaint.setColor(m.argb);
                c.drawCircle(screenX(m.pts[0]), screenY(m.pts[1]), 4 * u, fillPaint);
            }
        }
        line.setPathEffect(null);
    }

    /** Two trail points farther apart than this (px, either way) aren't joined (a jump the file didn't mark). */
    static final int TRAIL_JUMP = 256;

    private void drawTrail(Canvas c, float u) {
        if (trail.isEmpty()) return;
        // opaque cyan on a dark edge one pixel wider each side (it reads on a light sky), no blending
        float w = Math.max(2, u * 2), edge = Math.max(1, Math.round(u));
        Paint.Cap cap = line.getStrokeCap();
        line.setStrokeCap(Paint.Cap.SQUARE);
        for (int pass = 0; pass < 2; pass++) {
            line.setColor(pass == 0 ? 0xFF020662 : 0xFF30FFFF);
            line.setStrokeWidth(pass == 0 ? w + 2 * edge : w);
            int[] prev = null;
            for (int[] p : trail) {
                // the file marks a death's jump with a break (null); the distance is only a guard: at full speed
                // the points (every TestPlayTrailFile.FRAME_STEP frames) are 90 px and more apart
                if (p != null && prev != null && Math.abs(p[0] - prev[0]) < TRAIL_JUMP && Math.abs(p[1] - prev[1]) < TRAIL_JUMP) {
                    c.drawLine(screenX(prev[0]), screenY(prev[1] - 12), screenX(p[0]), screenY(p[1] - 12), line);
                }
                prev = p;
            }
            line.setColor(pass == 0 ? 0xFF020662 : 0xFFFF3030);
            for (int[] d : deaths) {
                float x = screenX(d[0]), y = screenY(d[1] - 12), k = 6 * u;
                c.drawLine(x - k, y - k, x + k, y + k, line);
                c.drawLine(x - k, y + k, x + k, y - k, line);
            }
        }
        line.setStrokeCap(cap);
    }

    /** The LINE tool's handles on the line just drawn: white squares at the ends, yellow ones for the bow and the loop's size. */
    private void drawHandles(Canvas c, float u) {
        if (tool != T_LINE) return;
        List<int[]> hs = lineHandles();
        if (hs.isEmpty()) return;
        float r = 7 * u;
        fillPaint.setStyle(Paint.Style.FILL);
        for (int[] h : hs) {
            float x = screenX(h[1]), y = screenY(h[2]);
            if (h[0] >= 3) {
                // a thin line from the line's middle (or the loop's foot) to the shape handle
                float mx = h[0] == 4 ? screenX(loopCx) : screenX((lineX0 + lineX1) / 2f), my = h[0] == 4 ? screenY(loopFloor) : screenY((lineY0 + lineY1) / 2f);
                line.setColor(0xFFF8EA04);
                line.setStrokeWidth(Math.max(2, u));
                c.drawLine(mx, my, x, y, line);
            }
            fillPaint.setColor(0xFF020662);
            c.drawRect(x - r - 2, y - r - 2, x + r + 2, y + r + 2, fillPaint);
            fillPaint.setColor(h[0] >= 3 ? 0xFFF8EA04 : 0xFFFFFFFF);
            c.drawRect(x - r, y - r, x + r, y + r, fillPaint);
            if (handle == h[0]) {
                fillPaint.setColor(0xFF020662);
                c.drawRect(x - r / 2, y - r / 2, x + r / 2, y + r / 2, fillPaint);
            }
        }
    }

    /** The RINGS, LINE and STAMP tools' preview. */
    private void drawPreview(Canvas c, float u) {
        line.setColor(0xFFF8EA04);
        line.setStrokeWidth(Math.max(2, u * 2));
        if (tool == T_RINGS) {
            List<int[]> pts = ringPreview();
            if (pts != null) for (int[] p : pts) c.drawCircle(screenX(p[0]), screenY(p[1] - 6), Math.max(4, 5 * zoom), line);
        } else if (tool == T_LINE) {
            DocPath p = linePreview();
            if (p != null) {
                for (int i = 0; i + 1 < p.points(); i++) c.drawLine(screenX(p.xs[i]), screenY(p.ys[i]), screenX(p.xs[i + 1]), screenY(p.ys[i + 1]), line);
            }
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
        return (buttonState(x, y, w, h, label, on) & 2) != 0;
    }

    /** A button with an icon of ours left of its name (Icons: 12 x 12, whole pixels). */
    boolean iconButton(float x, float y, float w, float h, String label, unleashed.editor.Icons.Icon icon, boolean on) {
        boolean hit = button(x, y, w, h, "", on);
        int k = 2; // one bitmap pixel per icon pixel
        float iw = unleashed.editor.Icons.SIZE * k, tw = ui.textW(F_BOLD, 16, label, 1);
        float gap = 4, total = iw + gap + tw;
        if (total > w - 4) {
            // too narrow for both: the name alone
            ui.outlined(F_BOLD, 16, x + (w - tw) / 2, y + (h - 17.6f) / 2, rgb(on ? K_TEXT_Y : 0xFFFFFF), label, 1, 2, K_NAVY);
            return hit;
        }
        float x0 = Math.round((x + (w - total) / 2) / 2) * 2, iy = Math.round((y + (h - iw) / 2 - 1) / 2) * 2;
        ui.pixels(unleashed.editor.Icons.mono(icon, 0xFF000000 | K_NAVY), unleashed.editor.Icons.SIZE, unleashed.editor.Icons.SIZE, x0 + k, iy + k, k);
        ui.pixels(unleashed.editor.Icons.mono(icon, 0xFF000000 | (on ? K_TEXT_Y : 0xFFFFFF)), unleashed.editor.Icons.SIZE, unleashed.editor.Icons.SIZE, x0, iy, k);
        ui.outlined(F_BOLD, 16, x0 + iw + gap, y + (h - 17.6f) / 2, rgb(on ? K_TEXT_Y : 0xFFFFFF), label, 1, 2, K_NAVY);
        return hit;
    }

    /** A tool's icon (LINE shows its mode's). */
    unleashed.editor.Icons.Icon toolIcon(int t) {
        switch (t) {
            case T_PAINT: return unleashed.editor.Icons.Icon.BRUSH;
            case T_ERASE: return unleashed.editor.Icons.Icon.ERASER;
            case T_FILL: return unleashed.editor.Icons.Icon.BUCKET;
            case T_SELECT: return unleashed.editor.Icons.Icon.BOX;
            case T_OBJECT: return unleashed.editor.Icons.Icon.PART;
            case T_RINGS: return unleashed.editor.Icons.Icon.RING;
            case T_LINE: return lineMode == LINE_CURVE ? unleashed.editor.Icons.Icon.CURVE : lineMode == LINE_LOOP ? unleashed.editor.Icons.Icon.LOOP : unleashed.editor.Icons.Icon.LINE;
            case T_POINTS: return unleashed.editor.Icons.Icon.POINTS;
            default: return unleashed.editor.Icons.Icon.STAMP;
        }
    }

    /** Where a button the tour points at was drawn this frame. */
    void anchor(unleashed.editor.Tour.Target t, float x, float y, float w, float h) {
        anchors.put(t, new float[] {x, y, w, h});
    }

    /** A button's state bits (EditorUi.widget: 2 tapped, 4 held). */
    int buttonState(float x, float y, float w, float h, String label, boolean on) {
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
        if (!label.isEmpty()) ui.outlined(F_BOLD, fs, x + (w - tw) / 2, y + (h - fs * 1.1f) / 2, rgb(on ? K_TEXT_Y : 0xFFFFFF), label, 1, 2, K_NAVY);
        return s;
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
        anchors.clear();
        // top bar
        bar(-4, 0, W + 8, TOP - 6);
        if (button(8, 6, 64, 34, "BACK", false)) leave();
        if (button(78, 6, 64, 34, "FILE", false)) modal = M_FILE;
        unleashed.advance.stage.GameVariant shown = unleashed.editor.StyleSwitch.style() == null ? editor.doc().variant : unleashed.editor.StyleSwitch.style();
        String styleName = styleLoading ? "LOADING..." : shown == unleashed.advance.stage.GameVariant.MOBILE ? "MOBILE" : "CLASSIC";
        String[] names = {"UNDO", "REDO", "SAVE", styleName, "VIEW", "GO", "CHECK", "PLAY", "?"};
        float gap = 4, total = 0;
        float[] bws = new float[names.length];
        for (int i = 0; i < names.length; i++) {
            bws[i] = Math.max(i == names.length - 1 ? 34 : 54, ui.textW(F_BOLD, 16, names[i], 1) + 18);
            total += bws[i] + gap;
        }
        float bx = W - total - 4;
        String dirty = editor.version() != savedVersion ? " *" : "";
        float room = bx - 156 - ui.textW(F_BOLD, 16, dirty, 1);
        if (room >= 60) {
            // the stage's name in the whole words that fit (a narrow screen: the DUO map and FILE show it all)
            String title = ui.fitWords(F_BOLD, 16, String.valueOf(editor.doc().name).toUpperCase(Locale.ROOT), 1, room);
            if (!title.isEmpty()) ui.outlined(F_BOLD, 16, 152, 14, rgb(K_TEXT_Y), title + dirty, 1, 2, K_NAVY);
        }
        float at = bx;
        for (int i = 0; i < names.length; i++) {
            float x0 = at;
            at += bws[i] + gap;
            if (i == 2) anchor(unleashed.editor.Tour.Target.SAVE, x0, 6, bws[i], 34);
            if (i == 7) anchor(unleashed.editor.Tour.Target.PLAY, x0, 6, bws[i], 34);
            if (i == 4 && !toolShown(T_LINE)) anchor(unleashed.editor.Tour.Target.LINE, x0, 6, bws[i], 34);
            int st = buttonState(x0, 6, bws[i], 34, names[i], false);
            if ((st & 4) != 0 && (i == 0 || i == 1 || i == 7)) {
                // held: UNDO / REDO open the list of steps, PLAY plays again from the same place
                ui.useHold();
                tick();
                if (i == 7) playAgain();
                else openHistory();
                continue;
            }
            if ((st & 2) == 0) continue;
            switch (i) {
                case 0: if (!flash.undo(editor, System.currentTimeMillis())) flash.at = System.currentTimeMillis(); fixSelection(); break;
                case 1: flash.redo(editor, System.currentTimeMillis()); fixSelection(); break;
                case 2: save(fileName); break;
                case 3: toggleStyle(shown); break;
                case 4: modal = M_VIEW; break;
                case 5: targets = Navigator.targets(editor.doc(), lastReport); listPage = 0; modal = M_GO; break;
                case 6: check(); break;
                case 7: modal = M_PLAY; break;
                default: modal = M_HELP; showHint(); break;
            }
        }
        // tools on the left: big, with our icons, the chosen one yellow
        ui.rect(0, TOP - 4, TOOLS_W, trayTop() - TOP + 4, rgba(K_NAVY, 220));
        for (int i = 0, row = 0; i < 8; i++) {
            if (!toolShown(i)) continue;
            float by = TOP + 4 + row * 41;
            if (i == T_PAINT) anchor(unleashed.editor.Tour.Target.PAINT, 6, by, TOOLS_W - 12, 35);
            if (i == T_LINE) anchor(unleashed.editor.Tour.Target.LINE, 6, by, TOOLS_W - 12, 35);
            if (iconButton(6, by, TOOLS_W - 12, 35, TOOL_NAMES[i], toolIcon(i), tool == i)) {
                // the hint strip at the top of the stage says what it does (no toast as well)
                if (tool == i) showHint();
                setTool(i);
            }
            row++;
        }
        // the tool's state: what it does, its options
        boolean bar = editor.selection() != null || editor.picked.size() >= 1 && tool == T_SELECT;
        if (bar && !inspectorOpen) selectionBar();
        else if (!inspectorOpen) toolStrip();
        if (mapStrip()) mapStrip(trayTop() - MAP_H);
        if (inspectorOpen && editor.selectedObject != null && editor.sectionOf(editor.selectedObject) != null) inspector();
        else {
            inspectorOpen = false;
            tray();
        }
    }

    // ---- the hint strip (item 3: it slides away after a few seconds or at the first touch, and never covers the stage while drawing)

    static final long HINT_MS = 4000, HINT_SLIDE_MS = 240;
    /** When the tool's hint was last shown. */
    long hintAt = SystemClock.uptimeMillis();

    void showHint() {
        hintAt = SystemClock.uptimeMillis();
    }

    /** 0 while the hint shows, rising to 1 as it slides away, 1 when gone. */
    float hintOffset() {
        long t = SystemClock.uptimeMillis() - hintAt - HINT_MS;
        if (t <= 0) return 0;
        return Math.min(1, t / (float) HINT_SLIDE_MS);
    }

    /** The width the tool's options take in the strip (0: none). */
    float toolOptionsWidth() {
        if (tool == T_RINGS) return 3 * 124;
        if (tool == T_LINE) return lineMode == LINE_SLOPE ? 124 : 2 * 124;
        if (tool == T_POINTS && pickedVertex != null) return 3 * 124;
        return 0;
    }

    /** The strip at the top of the stage: what the tool does (for a few seconds), "?" to see it again, and the tool's options. */
    private void toolStrip() {
        if (gesture == G_STAGE) return; // drawing: nothing over the stage
        float x = TOOLS_W + 8, y = TOP + 4;
        float opts = toolOptionsWidth();
        float ox = ui.vw - 8 - opts;
        if (opts > 0) {
            bar(ox - 6, y - 2, opts + 6, 38);
            toolOptions(ox, y);
        }
        float off = hintOffset();
        float maxW = (opts > 0 ? ox - 14 : ui.vw - 8) - x;
        if (off >= 1) {
            // gone: a small "?" brings it back
            if (button(x, y + 2, 34, 30, "?", false)) showHint();
            return;
        }
        String help = TOOL_NAMES[tool] + ": " + TOOL_HELP[tool];
        float textW = ui.textW(F_BOLD, 16, help, 1);
        int lines = textW + 24 <= maxW ? 1 : ui.textLines(F_BOLD, 16, maxW - 24, help, 1);
        float w = lines == 1 ? textW + 24 : maxW, h = 18 + lines * 20;
        // slides up under the top bar, in whole bitmap pixels
        float dy = Math.round(off * (h + 8) / 2) * 2;
        ui.clip(TOOLS_W, TOP - 2, maxW + 16, h + 8);
        bar(x - 4, y - 2 - dy, w + 4, h);
        if (lines == 1) ui.outlined(F_BOLD, 16, x + 8, y + 7 - dy, rgb(K_TEXT_Y), help, 1, 2, K_NAVY);
        else ui.textWrap(F_BOLD, 16, x + 8, y + 7 - dy, w - 20, 20, rgb(K_TEXT_Y), help, 1);
        ui.noclip();
        postInvalidateDelayed(off > 0 ? 30 : Math.max(30, HINT_MS - (SystemClock.uptimeMillis() - hintAt)));
    }

    /** The tool's options (RINGS: shape, spacing, bow; LINE: mode, bow or radius; POINTS: add / round / delete). */
    private void toolOptions(float ox, float y) {
        if (tool == T_RINGS) {
            if (button(ox, y + 2, 118, 30, ringShape.name(), false)) ringShape = RingTool.Shape.values()[(ringShape.ordinal() + 1) % 3];
            if (button(ox + 124, y + 2, 118, 30, "APART " + ringSpacing, false)) ringSpacing = ringSpacing >= 48 ? 16 : ringSpacing == 16 ? 24 : ringSpacing == 24 ? 32 : 48;
            if (button(ox + 248, y + 2, 118, 30, "BOW " + bow, false)) bow = bow >= 128 ? 16 : bow * 2;
        } else if (tool == T_LINE) {
            if (button(ox, y + 2, 118, 30, lineMode == LINE_SLOPE ? "SLOPE" : lineMode == LINE_CURVE ? "CURVE" : "LOOP", false)) {
                lineMode = (lineMode + 1) % 3;
                showHint();
            }
            if (lineMode == LINE_CURVE && button(ox + 124, y + 2, 118, 30, "BOW " + bow, false)) bow = bow >= 128 ? -128 : bow == -16 ? 16 : bow < 0 ? bow / 2 : bow * 2;
            if (lineMode == LINE_LOOP && button(ox + 124, y + 2, 118, 30, "RADIUS " + loopRadius, false)) loopRadius = loopRadius >= 96 ? 48 : loopRadius + 12;
        } else if (tool == T_POINTS && pickedVertex != null) {
            Editor.PathHit h = pickedVertex;
            if (h.vertex < 0 && button(ox, y + 2, 118, 30, "ADD POINT", false)) {
                int sx = h.section.px() + (h.path.xs[h.segment] + h.path.xs[h.segment + 1]) / 2, sy = h.section.py() + (h.path.ys[h.segment] + h.path.ys[h.segment + 1]) / 2;
                int v = editor.insertVertex(h.section, h.path, h.segment, sx, sy);
                pickedVertex = editor.pathAt(sx, sy, 1);
                toast("POINT " + v + " ADDED: DRAG IT");
            }
            if (h.vertex > 0 && h.vertex < h.path.points() - 1 && button(ox, y + 2, 118, 30, "ROUND", false)) {
                roundCorner(h);
                return;
            }
            if (h.vertex >= 0 && button(ox + 124, y + 2, 118, 30, "DELETE", false)) {
                editor.deleteVertex(h.section, h.path, h.vertex);
                pickedVertex = null;
            }
            if (button(ox + 248, y + 2, 118, 30, "DONE", false)) pickedVertex = null;
        }
    }

    /**
     * The map row: the whole stage small with the view's box (tap or drag it to go there), the flow strip
     * under it, and the limits meter on the right (tap it for every table). A wide screen gives the map
     * the row's room (stretched across, never more than 3 to 1).
     */
    private void mapStrip(float y) {
        float x = TOOLS_W, w = ui.vw - TOOLS_W;
        ui.rect(x, y, w, MAP_H, rgb(K_NAVY));
        float meterW = meter(x + w - 6, y, w * 0.5f);
        float mapW = w - 12 - (meterW > 0 ? meterW + 12 : 0);
        Minimap m = minimap();
        float mh0 = MAP_H - 12; // the flow strip goes under it
        float sy = mh0 / m.height, sx = Math.min((mapW - 4) / m.width, sy * 3);
        if (sx >= 2) sx = (float) Math.floor(sx / 2) * 2; // whole bitmap pixels per tile where it can
        sx = Math.max(sx, Math.min(sy, (mapW - 4) / m.width));
        float mw = m.width * sx, mh = m.height * sy, mx = x + 6, my = y + 2 + (mh0 - mh) / 2;
        ui.c.drawBitmap(mapBitmap, new Rect(0, 0, m.width, m.height), new RectF(mx, my, mx + mw, my + mh), blit);
        for (Section sec : editor.doc().sections) {
            for (DocObject o : sec.objects) {
                int col = Minimap.dot(o);
                if (col == 0) continue;
                float px = mx + (sec.px() + o.x) / (float) T() * sx, py = my + (sec.py() + o.y) / (float) T() * sy;
                ui.rect(px - 1, py - 2, o.isStart() || o.isGoal() ? 4 : 2, o.isStart() || o.isGoal() ? 4 : 2, col);
            }
        }
        float tp = T();
        // the view's box, kept on the map
        float vx0 = Math.max(0, viewX / tp * sx), vx1 = Math.min(mw, (viewX + getWidth() / zoom) / tp * sx);
        float vy0 = Math.max(0, viewY / tp * sy), vy1 = Math.min(mh, (viewY + getHeight() / zoom) / tp * sy);
        if (vx1 > vx0 + 2 && vy1 > vy0 + 2) {
            ui.rect(mx + vx0, my + vy0, vx1 - vx0, 2, rgb(K_YELLOW));
            ui.rect(mx + vx0, my + vy1 - 2, vx1 - vx0, 2, rgb(K_YELLOW));
            ui.rect(mx + vx0, my + vy0, 2, vy1 - vy0, rgb(K_YELLOW));
            ui.rect(mx + vx1 - 2, my + vy0, 2, vy1 - vy0, rgb(K_YELLOW));
        }
        // the flow strip: how fast Sonic goes along the stage (CHECK's run, or the last test-play)
        float fy = y + MAP_H - 8;
        if (flow != null && flow.bins.length > 0) {
            for (int i = 0; i < flow.bins.length; i++) {
                int c = unleashed.editor.Flow.colour(flow.bins[i]);
                if (c == 0) continue;
                float bx0 = mx + i * unleashed.editor.Flow.BIN_PX / tp * sx, bx1 = mx + (i + 1) * unleashed.editor.Flow.BIN_PX / tp * sx;
                ui.rect(bx0, fy, Math.max(2, bx1 - bx0), 4, c);
            }
        }
        mapScale = sx;
        mapX0 = mx;
    }

    /**
     * The limits meter (item 1), right-aligned at {@code right}: the fullest tables first, as many as fit
     * in {@code maxW}; each a "PARTS 212/360" line over a bar (yellow from 90%, red over). A tap opens
     * every table (LIMITS). Returns the width it took (0 while the counts aren't known).
     */
    private float meter(float right, float y, float maxW) {
        unleashed.editor.Budget b = unleashed.editor.Budget.of(editor);
        if (!b.known) return 0;
        List<unleashed.editor.Budget.Table> order = new ArrayList<>(java.util.Arrays.asList(unleashed.editor.Budget.Table.values()));
        java.util.Collections.sort(order, (p1, p2) -> Float.compare(b.fill(p2), b.fill(p1)));
        List<unleashed.editor.Budget.Table> shown = new ArrayList<>();
        float used = 0;
        for (unleashed.editor.Budget.Table t : order) {
            float cw = ui.textW(F_REG, 16, b.line(t), 0) + 14;
            if (used + cw > maxW && !shown.isEmpty()) break;
            shown.add(t);
            used += cw;
        }
        // in the meter's order, left to right
        java.util.Collections.sort(shown);
        float x = right - used;
        if ((ui.widget(x - 4, y, used + 8, MAP_H) & 2) != 0) modal = M_LIMITS;
        for (unleashed.editor.Budget.Table t : shown) {
            String l = b.line(t);
            float cw = ui.textW(F_REG, 16, l, 0) + 14;
            unleashed.editor.Budget.Level lv = b.level(t);
            ui.text(F_REG, 16, x + 4, y + (b.hard ? 4 : 10), lv == unleashed.editor.Budget.Level.OK ? rgb(K_PALE) : b.colour(t), l, 0);
            if (b.hard) {
                // the 176x220 game's limits: a bar each (a 240x320 stage: the counts only)
                ui.rect(x + 4, y + 26, cw - 12, 4, rgb(K_INK));
                ui.rect(x + 4, y + 26, Math.max(2, Math.round((cw - 12) * Math.min(1, b.fill(t)) / 2) * 2), 4, b.colour(t));
            }
            x += cw;
        }
        return used;
    }

    private float mapScale = 1, mapX0;
    private Bitmap mapBitmap;
    private int mapVersion = -1;
    private Object mapDoc;
    private Minimap mapCache;

    Minimap minimap() {
        if (mapCache == null || mapVersion != editor.version() || mapDoc != editor.doc()) {
            mapCache = Minimap.of(editor.doc());
            mapBitmap = Bitmap.createBitmap(mapCache.width, mapCache.height, Bitmap.Config.ARGB_8888);
            mapBitmap.setPixels(mapCache.px, 0, mapCache.width, 0, 0, mapCache.width, mapCache.height);
            mapVersion = editor.version();
            mapDoc = editor.doc();
        }
        return mapCache;
    }

    /** The minimap's picture (one pixel per tile), kept until the stage changes. */
    Bitmap minimapBitmap() {
        minimap();
        return mapBitmap;
    }

    private void mapTouch(float vx) {
        float stageXpx = (vx - mapX0) / Math.max(0.01f, mapScale) * T();
        int[] c = centre();
        centreOn(stageXpx, c[1]);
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
        List<DocObject> many = editor.selectedObjects();
        float w = Math.min(ui.vw - x - 6, 760);
        bar(x - 4, y - 4, w, 84);
        String what = r != null ? (r[2] - r[0] + 1) + "x" + (r[3] - r[1] + 1) : many.size() + " OBJ";
        ui.outlined(F_BOLD, 16, x + 4, y + 8, rgb(K_TEXT_Y), what, 1, 2, K_NAVY);
        float bx = x + 96;
        if (r != null) {
            if (button(bx, y, 66, 32, "COPY", false)) toast(editor.copy() ? "COPIED: TAP PASTE TO DROP IT IN THE MIDDLE" : "");
            if (button(bx + 72, y, 56, 32, "CUT", false)) toast(editor.cutSelection() ? "CUT" : "");
            if (button(bx + 134, y, 70, 32, "PASTE", false) && editor.clipboard() != null) {
                int[] c = centre();
                editor.paste(Math.floorDiv(c[0], T()) - editor.clipboard().cols / 2, Math.floorDiv(c[1], T()) - editor.clipboard().rows / 2);
            }
            if (button(bx + 210, y, 56, 32, "DEL", false)) editor.deleteSelection();
            if (button(bx + 272, y, 34, 32, "<", false)) editor.moveSelection(-1, 0);
            if (button(bx + 310, y, 34, 32, "^", false)) editor.moveSelection(0, -1);
            if (button(bx + 348, y, 34, 32, "v", false)) editor.moveSelection(0, 1);
            if (button(bx + 386, y, 34, 32, ">", false)) editor.moveSelection(1, 0);
        } else if (button(bx, y, 66, 32, "DEL", false)) {
            editor.deleteAll(many);
        }
        if (button(x + w - 92, y, 80, 32, "DONE", false)) { editor.clearSelection(); editor.picked.clear(); }
        float y2 = y + 40;
        if (r != null && button(x, y2, 96, 32, "MIRROR", false)) { editor.flipSelection(); toast("MIRRORED LEFT TO RIGHT"); }
        if (r != null && button(x + 102, y2, 96, 32, "STAMP", false)) {
            host.askText("NAME OF THE STAMP", "MY STAMP", n -> {
                if (n == null || n.trim().isEmpty()) return;
                try {
                    Stamps.save(stampsDir(), editor.stampFromSelection(n.trim().toUpperCase(Locale.ROOT)));
                    stamps = loadStamps();
                    toast("SAVED THE STAMP " + n.trim().toUpperCase(Locale.ROOT));
                } catch (Exception e) {
                    toast("COULDN'T SAVE: " + e.getMessage());
                }
                invalidate();
            });
        }
        float ax = x + 210;
        ui.outlined(F_BOLD, 16, ax, y2 + 8, rgb(K_TEXT_Y), "LINE UP", 1, 2, K_NAVY);
        ax += ui.textW(F_BOLD, 16, "LINE UP", 1) + 10;
        String[] al = {"LEFT", "TOP", "BOTTOM", "SPACE X", "SPACE Y"};
        for (int i = 0; i < al.length; i++) {
            float aw = ui.textW(F_BOLD, 16, al[i], 1) + 16;
            float a0 = ax;
            ax += aw + 6;
            if (!button(a0, y2, aw, 32, al[i], false)) continue;
            if (many.size() < 2 || i >= 3 && many.size() < 3) { toast("PICK MORE OBJECTS (SELECT TOOL: TAP THEM)"); continue; }
            if (i == 0) editor.align(many, Editor.Align.LEFT);
            else if (i == 1) editor.align(many, Editor.Align.TOP);
            else if (i == 2) editor.align(many, Editor.Align.BOTTOM);
            else editor.distribute(many, i == 3);
        }
    }

    // ---- the tray

    float cellW() {
        return tab == TAB_OBJECTS ? 150 : tab == TAB_STAMPS ? 176 : tab == TAB_SHAPES ? 112 : tab == TAB_TILES && T() > 16 ? 48 : 44;
    }

    int rowsInTray() {
        // the TILES tab's chips leave room for one row of the 240x320 build's 20 px tiles at twice their size
        return tab == TAB_OBJECTS || tab == TAB_SHAPES || tab == TAB_STAMPS || tab == TAB_TILES && T() > 16 ? 1 : 2;
    }

    static final String[] GROUP_CHIPS = {"ALL", "PLAYER", "RINGS", "SPRINGS", "ENEMIES", "HAZARDS", "PLATFORMS", "TRIGGERS", "GOAL", "DECOR"};

    /** The objects the tray shows: the group chosen and the search. */
    List<Palettes.ObjectEntry> shownObjects() {
        List<Palettes.ObjectEntry> out = new ArrayList<>();
        if (view == unleashed.editor.EditorViews.View.BUILD && objectQuery.isEmpty()) {
            // BUILD: the pinned parts and the recent ones, then the chosen group's
            if (buildGroup < 0) out.addAll(pins.withRecent(recentParts.recent()));
            for (unleashed.editor.BuildParts.Group g : unleashed.editor.BuildParts.groups()) {
                if (buildGroup >= 0 && g.ordinal() != buildGroup) continue;
                for (Palettes.ObjectEntry e : unleashed.editor.BuildParts.parts(g)) if (!out.contains(e)) out.add(e);
            }
            return out;
        }
        // PRO: the pinned parts first when every group shows
        if (objectGroup < 0 && objectQuery.isEmpty()) out.addAll(pins.list());
        for (Palettes.ObjectEntry e : Palettes.filter(objectQuery)) {
            if ((objectGroup < 0 || e.category.ordinal() == objectGroup) && !out.contains(e)) out.add(e);
        }
        return out;
    }

    /**
     * The tiles a tile tab shows: the TILES tab through its filter chip (ALL / SOLID / SLOPES / DEADLY /
     * DECOR), the BG tab all of them. The Duo's bottom panel uses this too, so both screens agree.
     */
    List<Palettes.TileEntry> shownTiles(int layer) {
        return Palettes.tiles(editor.doc().tileset, layer, layer == 1 ? tileGroup : Palettes.TileGroup.ALL);
    }

    int itemCount() {
        switch (tab) {
            case TAB_TILES: return shownTiles(1).size();
            case TAB_BG: return shownTiles(0).size();
            case TAB_SHAPES: return Shapes.LIST.length;
            case TAB_OBJECTS: return shownObjects().size();
            case TAB_STAMPS: return stamps.size();
            default: return 0;
        }
    }

    /** The top of the tray's items (below the tabs, and the group chips on OBJECTS). */
    float itemsTop() {
        return trayTop() + (tab == TAB_OBJECTS ? 68 : tab == TAB_TILES ? 62 : 40);
    }

    private void tray() {
        float W = ui.vw, y = trayTop();
        ui.rect(0, y, W, TRAY, rgb(K_NAVY));
        ui.rect(0, y, W, 2, rgb(K_AZURE));
        float tw = Math.min(104, (W - 260) / TAB_NAMES.length - 6);
        for (int i = 0; i < TAB_NAMES.length; i++) {
            if (button(8 + i * (tw + 8), y + 6, tw, 26, TAB_NAMES[i], tab == i)) chooseTab(i);
        }
        anchor(unleashed.editor.Tour.Target.PARTS, 8 + TAB_OBJECTS * (tw + 8), y + 6, tw, 26);
        // the caption: what the brush is, in the whole words that fit (a held tile: what its ground does)
        String hint = heldTile != null && SystemClock.uptimeMillis() < heldUntil ? Palettes.groundLine(editor.doc().tileset, heldTile)
                : trayCollapsed() ? brushText() + "  (PARTS ON THE BOTTOM SCREEN)" : brushText();
        float hx = 8 + TAB_NAMES.length * (tw + 8) + 8;
        String fit = ui.fitPhrase(F_REG, 16, hint, 0, W - hx - 16);
        if (fit.isEmpty() || trayCollapsed() && !fit.equals(hint)) fit = ui.fitPhrase(F_REG, 16, brushText(), 0, W - hx - 16);
        float hw = ui.textW(F_REG, 16, fit, 0);
        ui.text(F_REG, 16, Math.max(hx, W - hw - 12), y + 12, rgb(K_PALE), fit, 0);
        if (heldTile != null && SystemClock.uptimeMillis() < heldUntil) postInvalidateDelayed(300);
        if (trayCollapsed()) return;
        if (tab == TAB_TILES) tileChips(y + 36);
        if (tab == TAB_SECTIONS) {
            sectionsTray(y + 40);
            return;
        }
        if (tab == TAB_OBJECTS) {
            // the group (a dialog of big buttons), < > through the groups, and FIND
            float cx = 8, cy = y + 38;
            boolean build = view == unleashed.editor.EditorViews.View.BUILD;
            int ng = build ? unleashed.editor.BuildParts.Group.values().length : Palettes.Category.values().length;
            int cur = build ? buildGroup : objectGroup;
            String g = "GROUP: " + (cur < 0 ? (build ? "RECENT + ALL" : "ALL") : build ? unleashed.editor.BuildParts.Group.values()[cur].title : Palettes.Category.values()[cur].title);
            float gw = ui.textW(F_BOLD, 16, g, 1) + 24;
            int prev = cur <= -1 ? ng - 1 : cur - 1, next = cur >= ng - 1 ? -1 : cur + 1;
            if (button(cx, cy, 40, 24, "<", false)) { if (build) buildGroup = prev; else objectGroup = prev; trayScroll = 0; }
            if (button(cx + 46, cy, gw, 24, g, cur >= 0)) modal = M_GROUP;
            if (button(cx + 52 + gw, cy, 40, 24, ">", false)) { if (build) buildGroup = next; else objectGroup = next; trayScroll = 0; }
            cx += 100 + gw;
            String find = objectQuery.isEmpty() ? "FIND" : "FIND: " + objectQuery.toUpperCase(Locale.ROOT);
            float fw = Math.min(W - cx - 8, ui.textW(F_BOLD, 16, find, 1) + 18);
            if (fw > 40 && button(cx, cy, fw, 24, find, !objectQuery.isEmpty())) {
                host.askText("FIND AN OBJECT (A NAME OR WHAT IT DOES)", objectQuery, q -> {
                    if (q != null) objectQuery = q.trim();
                    trayScroll = 0;
                    invalidate();
                });
            }
        }
        float top = itemsTop(), cw = cellW();
        int rows = rowsInTray(), n = itemCount();
        float rh = (y + TRAY - 4 - top) / rows;
        int cols = (n + rows - 1) / rows;
        float maxScroll = Math.max(0, cols * cw - (W - 16));
        trayScroll = Math.min(trayScroll, maxScroll);
        ui.clip(8, top, W - 16, y + TRAY - top - 2);
        int first = (int) (trayScroll / cw);
        List<Palettes.ObjectEntry> objs = tab == TAB_OBJECTS ? shownObjects() : null;
        for (int col = first; col < cols && col * cw - trayScroll < W; col++) {
            for (int row = 0; row < rows; row++) {
                int i = col * rows + row;
                if (i >= n) continue;
                float x = 8 + col * cw - trayScroll, yy = top + row * rh;
                drawItem(i, x, yy, cw - 4, rh - 4, objs);
            }
        }
        if (n == 0) ui.text(F_REG, 16, 16, top + 20, rgb(K_PALE), tab == TAB_OBJECTS ? "NOTHING MATCHES: TAP ALL OR FIND" : "NOTHING HERE YET", 0);
        ui.noclip();
        if (maxScroll > 0) {
            float bw2 = (W - 16) * (W - 16) / (cols * cw);
            ui.rect(8 + (W - 16 - bw2) * trayScroll / maxScroll, 538, bw2, 2, rgb(K_TEXT_Y));
        }
    }

    /**
     * The TILES tab's filter chips, which are also the legend of the tiles' corner marks: each chip but ALL
     * and DECOR carries its mark's colour (red solid, cyan shaped ground, pink deadly; no mark: no ground).
     */
    private void tileChips(float cy) {
        float cx = 8;
        for (Palettes.TileGroup g : Palettes.TileGroup.values()) {
            int mark = g == Palettes.TileGroup.SOLID ? Palettes.markColour(Shapes.SOLID) : g == Palettes.TileGroup.DEADLY ? Palettes.markColour(Shapes.DEADLY)
                    : g == Palettes.TileGroup.SLOPES ? 0xFF30E0FF : 0;
            String label = g.title;
            float cw = ui.textW(F_BOLD, 16, label, 1) + 22 + (mark != 0 ? 14 : 0);
            if (button(cx, cy, cw, 22, mark != 0 ? "" : label, tileGroup == g)) {
                tileGroup = g;
                trayScroll = 0;
            }
            if (mark != 0) {
                ui.rect(cx + 10, cy + 6, 8, 8, rgb(K_NAVY));
                ui.rect(cx + 10, cy + 6, 6, 6, mark);
                ui.outlined(F_BOLD, 16, cx + 24, cy + (22 - 17.6f) / 2, rgb(tileGroup == g ? K_TEXT_Y : 0xFFFFFF), label, 1, 2, K_NAVY);
            }
            cx += cw + 8;
        }
        // the rest of the line: the marks in words, where they fit
        String legend = "HOLD A TILE: WHAT ITS GROUND DOES";
        if (ui.textW(F_REG, 16, legend, 0) > ui.vw - cx - 16) legend = "HOLD A TILE: ITS GROUND";
        if (ui.textW(F_REG, 16, legend, 0) <= ui.vw - cx - 16) ui.text(F_REG, 16, cx + 4, cy + 3, rgb(K_PALE), legend, 0);
    }

    /** The tray leaves its tab: that page's messages don't follow to the next one (a pin's toast, a held tile's ground line). */
    private void leaveTab() {
        if (toastFromTray) toastUntil = 0;
        heldTile = null;
        heldUntil = 0;
    }

    /** The tray shows tab i (the tool follows: OBJECTS places, STAMPS stamps, the tile tabs paint). */
    void chooseTab(int i) {
        if (i != tab) leaveTab();
        tab = i;
        trayScroll = 0;
        if (i == TAB_OBJECTS) setTool(T_OBJECT);
        else if (i == TAB_STAMPS) setTool(T_STAMP);
        else if (i != TAB_SECTIONS && (tool == T_OBJECT || tool == T_STAMP)) setTool(T_PAINT);
        invalidate();
    }

    String brushText() {
        switch (tab) {
            case TAB_TILES: return editor.brushTile < 0 ? "PICK A TILE" : "TILE " + editor.brushTile + "  GROUND " + Shapes.name(editor.shapeFor(editor.brushTile));
            case TAB_BG: return "BACKGROUND TILE " + editor.brushTile;
            case TAB_SHAPES: return "COLLISION " + Shapes.name(editor.collisionShape);
            case TAB_OBJECTS: return objectBrush == null ? "PICK AN OBJECT, TAP THE STAGE" : objectBrush.name;
            case TAB_STAMPS: return stampBrush == null ? "PICK A STAMP, TAP THE STAGE" : stampBrush.name + (stampBrush.builtIn ? "" : " (MINE: TAP IT AGAIN TO DELETE)");
            default: return editor.doc().sections.size() + " SECTIONS  " + editor.doc().widthTiles() * T() + "x" + editor.doc().heightTiles() * T() + " PX";
        }
    }

    boolean itemSelected(int i) {
        switch (tab) {
            case TAB_TILES: return editor.brushTile == shownTiles(1).get(i).tile && editor.layer == Editor.Layer.STAGE;
            case TAB_BG: return editor.brushTile == shownTiles(0).get(i).tile && editor.layer == Editor.Layer.BACKGROUND;
            case TAB_SHAPES: return editor.collisionShape == Shapes.LIST[i] && editor.layer == Editor.Layer.COLLISION;
            case TAB_OBJECTS: return shownObjects().get(i) == objectBrush;
            case TAB_STAMPS: return stamps.get(i) == stampBrush;
            default: return false;
        }
    }

    private void drawItem(int i, float x, float y, float w, float h, List<Palettes.ObjectEntry> objs) {
        ui.rect(x, y, w, h, rgb(0x0E1A40));
        switch (tab) {
            case TAB_TILES:
            case TAB_BG: {
                int layer = tab == TAB_TILES ? 1 : 0;
                Palettes.TileEntry t = shownTiles(layer).get(i);
                Bitmap b = tileThumb(layer, t.tile);
                // twice the tile's size (whole-number scale: sharp, even pixels), or 1:1 if that doesn't fit the cell
                int ds = Math.min(w, h) - 4 >= b.getWidth() * 2 ? b.getWidth() * 2 : b.getWidth();
                ui.c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), new RectF(x + (w - ds) / 2, y + (h - ds) / 2, x + (w + ds) / 2, y + (h + ds) / 2), blit);
                int mark = layer == 1 ? Palettes.markColour(t.shape) : 0;
                if (mark != 0) ui.rect(x + w - 8, y + 2, 6, 6, mark);
                break;
            }
            case TAB_SHAPES:
                shapeIcon(Shapes.LIST[i], x + 6, y + (h - 32) / 2, 32);
                ui.textWrap(F_REG, 16, x + 44, y + 8, w - 48, 18, rgb(0xFFFFFF), Shapes.name(Shapes.LIST[i]), 0);
                break;
            case TAB_STAMPS: {
                Stamp st = stamps.get(i);
                ui.clip(x, y, w, h);
                ui.outlined(F_BOLD, 16, x + 6, y + 6, rgb(st.builtIn ? K_TEXT_Y : 0x50FFA0), st.name, 1, 2, K_NAVY);
                ui.text(F_REG, 16, x + 6, y + 28, rgb(K_PALE), st.cols() + "x" + st.rows() + (st.hasTiles() ? " TILES" : ""), 0);
                ui.text(F_REG, 16, x + 6, y + 46, rgb(K_PALE), st.objectCount() + " OBJ" + (st.pathCount() > 0 ? " " + st.pathCount() + " LINE" : ""), 0);
                if (!st.builtIn) ui.text(F_REG, 16, x + 6, y + 64, rgb(0x50FFA0), "MINE", 0);
                ui.noclip();
                break;
            }
            default: {
                Palettes.ObjectEntry e = objs.get(i);
                if (pins.pinned(e)) {
                    // pinned: a yellow corner and our pin icon
                    ui.rect(x, y, 26, 26, rgb(K_NAVY));
                    ui.rect(x, y, 24, 24, rgb(K_YELLOW));
                    ui.pixels(unleashed.editor.Icons.mono(unleashed.editor.Icons.Icon.PIN, 0xFF000000 | K_NAVY), unleashed.editor.Icons.SIZE, unleashed.editor.Icons.SIZE, x, y, 2);
                }
                Bitmap b = objectThumb(e);
                boolean two = ui.textW(F_REG, 16, e.name, 0) > w - 6;
                float lab = two ? 38 : 20;
                float s = Math.min(2, Math.min((w - 8) / b.getWidth(), (h - lab - 6) / b.getHeight()));
                float dw = b.getWidth() * s, dh = b.getHeight() * s;
                ui.c.drawBitmap(b, new Rect(0, 0, b.getWidth(), b.getHeight()), new RectF(x + (w - dw) / 2, y + 2 + (h - lab - 4 - dh) / 2, x + (w + dw) / 2, y + 2 + (h - lab - 4 + dh) / 2), blit);
                ui.clip(x, y, w, h);
                if (two) {
                    ui.textWrap(F_REG, 16, x + 4, y + h - lab, w - 8, 18, rgb(0xFFFFFF), e.name, 0);
                } else {
                    float tw = ui.textW(F_REG, 16, e.name, 0);
                    ui.text(F_REG, 16, x + Math.max(2, (w - tw) / 2), y + h - 20, rgb(0xFFFFFF), e.name, 0);
                }
                ui.noclip();
                break;
            }
        }
        if (itemSelected(i)) {
            ui.rect(x, y, w, 3, rgb(K_YELLOW));
            ui.rect(x, y + h - 3, w, 3, rgb(K_YELLOW));
            ui.rect(x, y, 3, h, rgb(K_YELLOW));
            ui.rect(x + w - 3, y, 3, h, rgb(K_YELLOW));
        }
    }

    private void shapeIcon(int shape, float x, float y, float size) {
        float px = size / 16;
        int[] pic = Shapes.picture(shape);
        for (int py = 0; py < 16; py++) {
            for (int qx = 0; qx < 16; qx++) {
                int col = pic[qx + py * 16];
                if (col != 0) ui.rect(x + qx * px, y + py * px, px, px, col | 0xFF000000);
            }
        }
    }

    private void trayPick(float vx, float vy) {
        int i = trayIndexAt(vx, vy);
        if (i >= 0) pickItem(i);
    }

    /** The tray item under virtual point (vx, vy), or -1. */
    int trayIndexAt(float vx, float vy) {
        float top = itemsTop(), cw = cellW();
        int rows = rowsInTray();
        float rh = (trayTop() + TRAY - 4 - top) / rows;
        int col = (int) ((vx - 8 + trayScroll) / cw), row = (int) ((vy - top) / rh);
        if (row < 0 || row >= rows || vx < 8 || vy < top) return -1;
        int i = col * rows + row;
        return i < 0 || i >= itemCount() ? -1 : i;
    }

    /** A long press on the tray: a part is pinned or unpinned (pinned ones come first); a tile becomes the brush and says what its ground does. */
    void trayHoldAt(float vx, float vy) {
        int i = trayIndexAt(vx, vy);
        if (i < 0) return;
        if (tab == TAB_OBJECTS) {
            Palettes.ObjectEntry e = shownObjects().get(i);
            pickItem(i); // it is the brush as well
            if (!pins.pinned(e) && pins.list().size() >= unleashed.editor.Pins.MAX) {
                trayToast("PINS ARE FULL (" + unleashed.editor.Pins.MAX + "): HOLD ONE TO UNPIN IT");
            } else {
                boolean on = pins.toggle(e);
                trayToast(on ? "PINNED " + e.name + ": IT COMES FIRST IN THE TRAY" : "UNPINNED " + e.name);
            }
            tick();
        } else if (tab == TAB_TILES || tab == TAB_BG) {
            heldTile = shownTiles(tab == TAB_TILES ? 1 : 0).get(i);
            heldUntil = SystemClock.uptimeMillis() + 4000;
            pickItem(i);
            tick();
        }
    }

    /** Item i of the tray becomes the brush (the tool follows). */
    void pickItem(int i) {
        switch (tab) {
            case TAB_TILES:
                editor.layer = Editor.Layer.STAGE;
                editor.brushTile = shownTiles(1).get(i).tile;
                if (tool != T_FILL) tool = T_PAINT;
                break;
            case TAB_BG:
                editor.layer = Editor.Layer.BACKGROUND;
                editor.brushTile = shownTiles(0).get(i).tile;
                if (tool != T_FILL) tool = T_PAINT;
                break;
            case TAB_SHAPES:
                editor.layer = Editor.Layer.COLLISION;
                editor.collisionShape = Shapes.LIST[i];
                showCollision = true;
                if (tool != T_FILL) tool = T_PAINT;
                break;
            case TAB_STAMPS: {
                Stamp st = stamps.get(i);
                if (st == stampBrush && !st.builtIn) {
                    modal = M_STAMP;
                } else {
                    stampBrush = st;
                    tool = T_STAMP;
                    toast(st.name + ": TAP WHERE ITS BOTTOM MIDDLE GOES");
                }
                break;
            }
            default:
                objectBrush = shownObjects().get(i);
                if (tool != T_RINGS || objectBrush.template.kind != 6) tool = T_OBJECT;
                toast(objectBrush.help);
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
        if (button(574, y2, 110, 40, "LONGER >", false)) { toast(editor.extendSection(s, 0, addWidth)); goToSection(); }
        if (button(690, y2, 110, 40, "SHORTER", false)) toast(editor.extendSection(s, 0, -addWidth));
        ui.textWrap(F_REG, 16, 644, y + 6, ui.vw - 654, 18, rgb(K_PALE),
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
        heading(24, y + 22, ui.fitWords(F_BOLD, 16, Palettes.name(o) + "   AT " + (s.px() + o.x) + "," + (s.py() + o.y) + "   IN " + s.name, 0.5f, W - 200));
        if (button(W - 160, y + 18, 128, 30, "STEP " + paramStep, false)) paramStep = paramStep == 1 ? 8 : paramStep == 8 ? 64 : 1;
        String[] names = Palettes.paramNames(o);
        int n = Math.max(names.length, o.params.length);
        float colW = (W - 64) / 2, rx = 24, ry = y + 48;
        // position first, then the params
        for (int i = -2; i < n; i++) {
            int k = i + 2;
            float x = rx + (k % 2) * (colW + 16), yy = ry + (k / 2) * 38;
            if (yy > 540 - 96) break;
            int v = i == -2 ? s.px() + o.x : i == -1 ? s.py() + o.y : o.param(i, 0);
            String name = i == -2 ? "X" : i == -1 ? "Y" : i < names.length ? names[i].toUpperCase(Locale.ROOT) : "P" + i;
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
        // the part's options (item 9): what a long press on a placed part offers, the PARAMS above
        float by = 540 - 58, bx = 24;
        String[] opt = {"PLAY HERE", "COPY", "FLIP", "DELETE", "SAME KIND"};
        for (int i = 0; i < opt.length; i++) {
            float bw = ui.textW(F_BOLD, 16, opt[i], 1) + 28;
            if (bx + bw > W - 150) break;
            float b0 = bx;
            bx += bw + 8;
            if (i == 2 && !o.canFlip()) continue;
            if (!button(b0, by, bw, 36, opt[i], false)) continue;
            switch (i) {
                case 0: startPlay(s.px() + o.x, s.py() + o.y); break;
                case 1: copyPart(o); break;
                case 2: editor.toggleFlip(o); break;
                case 3: editor.delete(o); inspectorOpen = false; tick(); break;
                default: pickSameKind(o); break;
            }
            return;
        }
        if (button(W - 140, by, 108, 36, "CLOSE", false)) { inspectorOpen = false; editor.selectedObject = null; }
    }

    // ---- dialogs

    /** A list of buttons, six to a page, with < > to page. Returns the index tapped, or -1. */
    private int pagedList(float x, float y, float w, List<String> items, int perPage) {
        int pages = Math.max(1, (items.size() + perPage - 1) / perPage);
        listPage = Math.max(0, Math.min(listPage, pages - 1));
        int hit = -1;
        for (int k = 0; k < perPage; k++) {
            int i = listPage * perPage + k;
            if (i >= items.size()) break;
            // a long line (a tip, a step) in the whole words that fit the button
            if (button(x, y + k * 48, w, 40, ui.fitPhrase(F_BOLD, 16, items.get(i), 1, w - 24), false)) hit = i;
        }
        if (pages > 1) {
            float py = y + perPage * 48;
            if (button(x, py, 60, 36, "<", false)) listPage = Math.max(0, listPage - 1);
            ui.text(F_BOLD, 16, x + 76, py + 10, rgb(K_INK), (listPage + 1) + " / " + pages, 1);
            if (button(x + 160, py, 60, 36, ">", false)) listPage = Math.min(pages - 1, listPage + 1);
        }
        return hit;
    }

    private void drawModal() {
        if (modal == M_TOUR) {
            drawTour();
            return;
        }
        ui.rect(0, 0, ui.vw, 540, rgba(K_NIGHT, 170));
        float w = Math.min(820, ui.vw - 60), h = 460, x = (ui.vw - w) / 2, y = 40;
        panel(x, y, w, h);
        float bx = x + 30, by = y + 66, bw = (w - 80) / 2;
        switch (modal) {
            case M_FILE: {
                heading(x + 30, y + 30, "FILE   " + String.valueOf(editor.doc().name).toUpperCase(Locale.ROOT) + (editor.version() != savedVersion ? " *" : ""));
                if (button(bx, by, bw, 44, "SAVE", false)) { save(fileName); modal = M_NONE; }
                if (button(bx + bw + 20, by, bw, 44, "SAVE AS NEW", false)) { save(null); modal = M_NONE; }
                if (button(bx, by + 56, bw, 44, "OPEN (NEWEST FIRST)", false)) { fileList = host.files(); listPage = 0; modal = M_OPEN; }
                if (button(bx + bw + 20, by + 56, bw, 44, "NEW FROM ORIGINAL", false)) modal = M_NEW;
                if (button(bx, by + 112, bw, 44, "DUPLICATE STAGE", false)) {
                    try {
                        StageDoc d = Versions.duplicate(editor.doc());
                        openDoc(d, null);
                        savedVersion = -1;
                        toast("A COPY: SAVE AS NEW KEEPS IT (THE FIRST FILE STAYS AS IT WAS)");
                    } catch (Exception e) {
                        toast("COULDN'T COPY: " + e.getMessage());
                    }
                    modal = M_NONE;
                }
                if (button(bx + bw + 20, by + 112, bw, 44, "VERSIONS (AUTOSAVES)", false)) {
                    keepVersion();
                    versionList = versions().list(fileName != null ? fileName : editor.doc().name);
                    listPage = 0;
                    modal = M_VERSIONS;
                }
                ui.textWrap(F_REG, 16, bx, by + 180, w - 60, 20, rgb(K_INK),
                        "Your stages are your own files in the app: the stage the game plays and the editor's notes beside it. "
                                + "Your game file is never changed. A version is kept every few minutes and when you leave "
                                + "(the newest 20 per stage). The files hold tile numbers and positions only: the pictures come from your game file.", 0);
                if (button(x + w - 150, y + h - 60, 120, 40, "CLOSE", false)) modal = M_NONE;
                break;
            }
            case M_OPEN: {
                heading(x + 30, y + 30, fileList.isEmpty() ? "NO SAVED STAGES YET" : "OPEN A SAVED STAGE (NEWEST FIRST)");
                List<String> names = new ArrayList<>();
                for (String f : fileList) names.add(f.toUpperCase(Locale.ROOT));
                int i = pagedList(x + 30, y + 60, w - 60, names, 6);
                if (i >= 0) {
                    final String f = fileList.get(i);
                    modal = M_NONE;
                    unsavedThen(() -> {
                        StageDoc d = host.open(f);
                        // a stage file opened alone is saved with its document beside it from now on
                        if (d != null) openDoc(d, EditorActivity.base(f) + EditorActivity.DOC_EXT);
                    });
                }
                if (button(x + w - 150, y + h - 60, 120, 40, "BACK", false)) modal = M_FILE;
                break;
            }
            case M_NEW: {
                if (!EditorFeatures.ADVANCE) {
                    newJavaStage(x, y, w, h);
                    break;
                }
                heading(x + 30, y + 30, "OPEN AN ORIGINAL STAGE (IT BECOMES SECTION 1)");
                // two columns: the 176x220 game's day stages (16 px tiles) and the 240x320 game's (20 px tiles)
                unleashed.advance.stage.GameVariant[] builds = unleashed.advance.stage.GameVariant.values();
                float colW = (w - 90) / 2f;
                for (int b = 0; b < builds.length; b++) {
                    unleashed.advance.stage.GameVariant v = builds[b];
                    float cx = x + 30 + b * (colW + 30);
                    ui.text(F_BOLD, 16, cx, y + 58, rgb(K_INK), v == unleashed.advance.stage.GameVariant.MOBILE ? "240x320 (MOBILE)" : "176x220 (CLASSIC)", 1);
                    if (!GameData.available(v)) {
                        ui.textWrap(F_REG, 16, cx, y + 86, colW, 20, rgb(K_INK), v == unleashed.advance.stage.GameVariant.MOBILE
                                ? "ADD YOUR 240x320 JAR ON THE MAIN MENU (ADD MY 240x320 JAR) TO EDIT ITS STAGES." : "NO 176x220 GAME FILES.", 0);
                        continue;
                    }
                    int[] levels = v.dayStages();
                    String[] names = v == unleashed.advance.stage.GameVariant.MOBILE
                            ? new String[] {"CHUN-NAN ACT 1", "CHUN-NAN ACT 3", "APOTOS ACT 1", "APOTOS ACT 2", "SPAGONIA ACT 1", "MAZURI ACT 1"}
                            : new String[] {"CHUN-NAN ACT 1", "APOTOS ACT 1", "APOTOS ACT 2", "SPAGONIA ACT 1"};
                    for (int i = 0; i < levels.length && i < names.length; i++) {
                        if (button(cx, y + 82 + i * 50, colW, 42, names[i], false)) {
                            final int lv = levels[i];
                            modal = M_NONE;
                            unsavedThen(() -> openDoc(StageDoc.fromOriginal(v, lv), null));
                        }
                    }
                }
                if (button(x + w - 150, y + h - 60, 120, 40, "BACK", false)) modal = M_FILE;
                break;
            }
            case M_VERSIONS: {
                heading(x + 30, y + 30, versionList.isEmpty() ? "NO VERSIONS YET" : "RESTORE A VERSION (NEWEST FIRST)");
                List<String> names = new ArrayList<>();
                for (Versions.Version v : versionList) names.add(v.label());
                int i = pagedList(x + 30, y + 60, w - 60, names, 6);
                if (i >= 0) {
                    try {
                        StageDoc d = Versions.restore(versionList.get(i));
                        String keep = fileName;
                        openDoc(d, keep);
                        savedVersion = -1;
                        toast("RESTORED " + versionList.get(i).label() + ": SAVE TO KEEP IT");
                    } catch (Exception e) {
                        toast("COULDN'T RESTORE: " + e.getMessage());
                    }
                    modal = M_NONE;
                }
                if (button(x + w - 150, y + h - 60, 120, 40, "BACK", false)) modal = M_FILE;
                break;
            }
            case M_UNSAVED: {
                heading(x + 30, y + 30, "UNSAVED CHANGES");
                ui.textWrap(F_REG, 16, x + 30, y + 64, w - 60, 20, rgb(K_INK), "Save " + editor.doc().name.toUpperCase(Locale.ROOT)
                        + " first? A version is kept either way (FILE > VERSIONS).", 0);
                Runnable then = afterUnsaved;
                if (button(bx, y + 130, bw, 48, "SAVE", false)) { save(fileName); modal = M_NONE; if (then != null) then.run(); }
                if (button(bx + bw + 20, y + 130, bw, 48, "DON'T SAVE", false)) { keepVersion(); savedVersion = editor.version(); modal = M_NONE; if (then != null) then.run(); }
                if (button(bx, y + 190, bw, 48, "CANCEL", false)) modal = M_NONE;
                break;
            }
            case M_STAMP: {
                heading(x + 30, y + 30, "DELETE THE STAMP " + (stampBrush == null ? "" : stampBrush.name) + "?");
                if (button(bx, y + 100, bw, 48, "DELETE", false) && stampBrush != null) {
                    Stamps.delete(stampsDir(), stampBrush);
                    stampBrush = null;
                    stamps = loadStamps();
                    modal = M_NONE;
                }
                if (button(bx + bw + 20, y + 100, bw, 48, "KEEP IT", false)) modal = M_NONE;
                break;
            }
            case M_GROUP: {
                if (view == unleashed.editor.EditorViews.View.BUILD) {
                    heading(x + 30, y + 30, "WHICH PARTS?");
                    unleashed.editor.BuildParts.Group[] gs = unleashed.editor.BuildParts.Group.values();
                    float cw = (w - 60 - 20) / 3;
                    for (int i = 0; i <= gs.length; i++) {
                        float cx = x + 30 + (i % 3) * (cw + 10), cy = y + 60 + (i / 3) * 56;
                        if (button(cx, cy, cw, 46, i == 0 ? "RECENT + ALL" : gs[i - 1].title, buildGroup == i - 1)) {
                            buildGroup = i - 1;
                            trayScroll = 0;
                            modal = M_NONE;
                        }
                    }
                    break;
                }
                heading(x + 30, y + 30, "WHICH OBJECTS?");
                float cw = (w - 60 - 20) / 3;
                for (int i = 0; i < GROUP_CHIPS.length; i++) {
                    float cx = x + 30 + (i % 3) * (cw + 10), cy = y + 60 + (i / 3) * 56;
                    String label = i == 0 ? "ALL" : Palettes.Category.values()[i - 1].title;
                    if (button(cx, cy, cw, 46, label, objectGroup == i - 1)) {
                        objectGroup = i - 1;
                        trayScroll = 0;
                        modal = M_NONE;
                    }
                }
                break;
            }
            case M_VIEW: {
                heading(x + 30, y + 30, "VIEW");
                String[] lab = {"COLLISION", "LAYERS", "WHAT THEY DO", "GRID", "TRAIL", "MAP", "SNAP 8", "BG", "TILES", "OBJECTS", "TICKS"};
                boolean[] on = {showCollision, showLayers, showBehaviour, showGrid, showTrail, showMap, editor.snap > 1, renderer.showBackground, renderer.showStage,
                    renderer.showObjects, haptics};
                float cw = (w - 60 - 20) / 3;
                for (int i = 0; i < lab.length; i++) {
                    float cx = x + 30 + (i % 3) * (cw + 10), cy = y + 60 + (i / 3) * 52;
                    if (!button(cx, cy, cw, 42, lab[i], on[i])) continue;
                    switch (i) {
                        case 0: showCollision = !showCollision; break;
                        case 1: showLayers = !showLayers; break;
                        case 2: showBehaviour = !showBehaviour; break;
                        case 3: showGrid = !showGrid; break;
                        case 4: showTrail = !showTrail; break;
                        case 5: showMap = !showMap; break;
                        case 6: editor.snap = editor.snap > 1 ? 1 : 8; break;
                        case 7: renderer.showBackground = !renderer.showBackground; break;
                        case 8: renderer.showStage = !renderer.showStage; break;
                        case 9: renderer.showObjects = !renderer.showObjects; break;
                        default:
                            haptics = !haptics;
                            host.setPref("haptics", haptics ? "on" : "off");
                            tick();
                            break;
                    }
                }
                float vy = y + 60 + 3 * 52; // the row under the toggles
                String[] pro = {"VIEW: " + view.name(), "TIDY", "GATES", "ANGLES A", "ANGLES B", "CHUNK"};
                boolean[] pon = {view == unleashed.editor.EditorViews.View.PRO, false, showGates, angleLayer == 0, angleLayer == 1, false};
                float pw = (w - 60 - 50) / 6;
                for (int i = 0, col = 0; i < pro.length; i++) {
                    if (i >= 2 && view != unleashed.editor.EditorViews.View.PRO) break;
                    if (i == 2 && !EditorFeatures.ADVANCE) continue; // GATES: the Advance side's layer gates
                    if (!button(x + 30 + col++ * (pw + 10), vy + 52, pw, 42, pro[i], pon[i])) continue;
                    switch (i) {
                        case 0:
                            view = view == unleashed.editor.EditorViews.View.BUILD ? unleashed.editor.EditorViews.View.PRO : unleashed.editor.EditorViews.View.BUILD;
                            if (!toolShown(tool)) setTool(T_OBJECT);
                            showGates = false;
                            angleLayer = -1;
                            toast(view == unleashed.editor.EditorViews.View.BUILD ? "BUILD: TAP A PART AGAIN TO CHANGE IT, SHAKE OR VIEW > TIDY"
                                    : EditorFeatures.ADVANCE ? "PRO: EVERY TOOL, GATES, ANGLES, TEST WITH SPEED IN PLAY" : "PRO: EVERY TOOL, GATES, ANGLES, CHUNKS");
                            break;
                        case 1: tidyInView(); modal = M_NONE; break;
                        case 2: showGates = !showGates; break;
                        case 3: angleLayer = angleLayer == 0 ? -1 : 0; break;
                        case 4: angleLayer = angleLayer == 1 ? -1 : 1; break;
                        default: {
                            // LAYERS / CHUNKS: the chunk under the cursor (or the middle) becomes the selection: STAMP or COPY it
                            int[] c = cursorOn ? new int[] {cursorX, cursorY} : centre();
                            int[] r = unleashed.editor.EditorViews.chunkAt(editor.doc(), c[0], c[1]);
                            editor.select(r[0], r[1], r[2], r[3]);
                            setTool(T_SELECT);
                            modal = M_NONE;
                            toast("CHUNK SELECTED: STAMP SAVES IT, COPY / PASTE PUTS IT ELSEWHERE");
                            break;
                        }
                    }
                }
                float oy = vy + 52 * 2;
                ui.text(F_BOLD, 16, x + 30, oy + 12, rgb(K_INK), "OVERLAY " + Math.round(overlayAlpha * 100) + "%", 1);
                if (button(x + 230, oy, 60, 40, "-", false)) overlayAlpha = Math.max(0.1f, overlayAlpha - 0.2f);
                if (button(x + 296, oy, 60, 40, "+", false)) overlayAlpha = Math.min(1, overlayAlpha + 0.2f);
                if (button(x + 380, oy, 160, 40, "FIT ALL", false)) { fitAll(); modal = M_NONE; }
                if (button(x + w - 150, y + h - 60, 120, 40, "CLOSE", false)) modal = M_NONE;
                break;
            }
            case M_GO: {
                heading(x + 30, y + 30, "GO TO");
                List<String> names = new ArrayList<>();
                for (Navigator.Target t : targets) names.add(t.label.toUpperCase(Locale.ROOT));
                int i = pagedList(x + 30, y + 60, w - 60, names, 6);
                if (i >= 0) {
                    Navigator.Target t = targets.get(i);
                    centreOn(t.x, t.y);
                    if (t.kind == Navigator.Kind.PROBLEM) for (Validator.Issue is : lastReport.issues) if (is.x == t.x && is.y == t.y) toast(is.hint);
                    modal = M_NONE;
                }
                if (button(x + w - 150, y + h - 60, 120, 40, "CLOSE", false)) modal = M_NONE;
                break;
            }
            case M_PLAY: {
                if (!EditorFeatures.ADVANCE) {
                    playJavaDialog(x, y, w, h, bx, by, bw);
                    break;
                }
                heading(x + 30, y + 30, "TEST-PLAY FROM...");
                if (button(bx, by, bw, 48, "HERE (THE MIDDLE)", false)) { modal = M_NONE; startPlay(-1, -1); }
                if (button(bx + bw + 20, by, bw, 48, "THE START", false)) { modal = M_NONE; startPlay(-2, -2); }
                int[] cp = TestPlay.checkpointFoot(editor.doc(), checkpointTurn);
                if (cp != null && button(bx, by + 60, bw, 48, "CHECKPOINT " + (Math.floorMod(checkpointTurn, Math.max(1, countCheckpoints())) + 1), false)) {
                    modal = M_NONE;
                    checkpointTurn++;
                    startPlay(cp[0], cp[1] - 2);
                }
                if (cp != null && button(bx + bw + 20, by + 60, bw, 48, "NEXT CHECKPOINT", false)) checkpointTurn++;
                if (cursorOn && button(bx, by + 120, bw, 48, "THE CURSOR", false)) { modal = M_NONE; startPlay(cursorX, cursorY); }
                if (button(bx + bw + 20, by + 120, bw, 48, "CLEAR THE TRAIL", false)) { trail.clear(); deaths.clear(); modal = M_NONE; }
                if (view == unleashed.editor.EditorViews.View.PRO && EditorFeatures.ADVANCE) {
                    // TEST FROM HERE WITH SPEED: the cursor (or the middle), already running or at full boost
                    int[] c = cursorOn ? new int[] {cursorX, cursorY} : centre();
                    if (button(bx, by + 240, bw, 48, "HERE, RUNNING", false)) { modal = M_NONE; startPlayWithSpeed(c[0], c[1], unleashed.editor.EditorViews.Speed.RUN); }
                    if (button(bx + bw + 20, by + 240, bw, 48, "HERE, FULL BOOST", false)) { modal = M_NONE; startPlayWithSpeed(c[0], c[1], unleashed.editor.EditorViews.Speed.BOOST); }
                }
                ui.textWrap(F_REG, 16, bx, by + 186, w - 60, 20, rgb(K_INK),
                        "Dying sends Sonic back to the last checkpoint. RESTART starts again at once, 123 shows his speed and state. "
                                + "Back in the editor a cyan line shows where he went.", 0);
                if (button(x + w - 150, y + h - 60, 120, 40, "CLOSE", false)) modal = M_NONE;
                break;
            }
            case M_HELP: {
                heading(x + 30, y + 30, "HOW THE EDITOR WORKS");
                String[] lines = {
                    "ONE FINGER: USE THE TOOL (THE YELLOW ONE ON THE LEFT)",
                    "TWO FINGERS: MOVE AND PINCH TO ZOOM",
                    "HOLD ON AN OBJECT: OPEN IT (DRAG TO MOVE IT)",
                    "HOLD ON EMPTY SPACE: SELECT A BOX. TWO-FINGER TAP: UNDO, THREE: REDO",
                    "HOLD UNDO: EVERY STEP. HOLD PLAY: PLAY AGAIN. HOLD A PART IN THE TRAY: PIN IT",
                    "TRAY AT THE BOTTOM: TILES, OBJECTS (BY GROUP), STAMPS, SECTIONS",
                    "MAKE IT LONGER: SECTIONS > + AFTER (RUNWAY), THEN STAMPS AND RINGS",
                    "BUILD: SHAKE THE PHONE OR VIEW > TIDY TO TIDY THE PARTS IN VIEW",
                    EditorFeatures.ADVANCE ? "CHECK FINDS PROBLEMS, PLAY TRIES IT, BACK LEAVES PLAY" : "CHECK FINDS PROBLEMS, PLAY TRIES IT IN THE GAME",
                    "CONTROLLER: D-PAD CURSOR, A USE, B CANCEL, L1 / R1 TOOLS, Y PLAY",
                };
                float ly = y + 62;
                for (String l : lines) ly += ui.textWrap(F_BOLD, 16, x + 30, ly, w - 60, 20, rgb(K_INK), l, 1) + 6;
                if (button(x + 30, y + h - 60, 160, 40, "TOUR", false)) startTour();
                else if (button(x + w - 190, y + h - 60, 160, 40, "GOT IT", false)) { modal = M_NONE; showHint(); }
                break;
            }
            case M_CHECK: {
                heading(x + 30, y + 30, "CHECK");
                float used = ui.textWrap(F_REG, 16, x + 30, y + 54, w - 60, 20, rgb(K_INK), checkText, 0);
                List<String> names = new ArrayList<>();
                List<Validator.Issue> list = new ArrayList<>();
                if (lastReport != null) {
                    list.addAll(lastReport.issues);
                    list.addAll(lastReport.tips);
                }
                int nIssues = lastReport == null ? 0 : lastReport.issues.size();
                for (int k = 0; k < list.size(); k++) {
                    Validator.Issue is = list.get(k);
                    names.add((k >= nIssues ? "TIP: " : is.error ? "! " : "") + is.text.toUpperCase(Locale.ROOT));
                }
                // the list under the summary (a summary of four lines or more: a row fewer a page)
                float listY = Math.max(y + 120, y + 54 + used + 8);
                int i = pagedList(x + 30, listY, w - 60, names, listY > y + 130 ? 4 : 5);
                if (i >= 0) {
                    Validator.Issue is = list.get(i);
                    if (is.hasPlace()) centreOn(is.x, is.y);
                    toast(is.hint.isEmpty() ? is.text : "FIX: " + is.hint.toUpperCase(Locale.ROOT));
                    modal = M_NONE;
                }
                if (button(x + w - 290, y + h - 60, 120, 40, "LIMITS", false)) modal = M_LIMITS;
                if (button(x + w - 150, y + h - 60, 120, 40, "OK", false)) modal = M_NONE;
                break;
            }
            case M_HISTORY: {
                // the steps, newest first; the one the stage is at is marked NOW; a tap goes back (or forward) to it
                heading(x + 30, y + 30, "STEPS: TAP ONE TO GO BACK TO IT");
                List<String> labels = editor.history.labels();
                int cur = editor.history.current();
                List<String> names = new ArrayList<>();
                for (int k = labels.size() - 1; k >= -1; k--) {
                    String l = k < 0 ? "AS IT WAS OPENED" : labels.get(k);
                    names.add(k == cur ? "NOW: " + l : k > cur ? "(UNDONE) " + l : l);
                }
                int i = pagedList(x + 30, y + 60, w - 60, names, 6);
                if (i >= 0) {
                    int to = labels.size() - 1 - i;
                    if (to != cur) {
                        flash.jumpTo(editor, to, System.currentTimeMillis());
                        fixSelection();
                        tick();
                    }
                    modal = M_NONE;
                }
                if (button(x + w - 150, y + h - 60, 120, 40, "CLOSE", false)) modal = M_NONE;
                break;
            }
            case M_LIMITS: {
                heading(x + 30, y + 30, "LIMITS: WHAT THE GAME CAN HOLD");
                unleashed.editor.Budget b = unleashed.editor.Budget.of(editor);
                float ly = y + 70;
                for (unleashed.editor.Budget.Table t : unleashed.editor.Budget.Table.values()) {
                    ui.text(F_BOLD, 16, x + 30, ly + 6, rgb(K_INK), t.label, 1);
                    float bx0 = x + 200, bw0 = w - 200 - 190;
                    if (!b.known || b.hard) {
                        ui.rect(bx0, ly, bw0, 28, rgb(K_NAVY));
                        ui.rect(bx0 + 2, ly + 2, bw0 - 4, 24, rgb(0x0E1A40));
                        if (b.known) ui.rect(bx0 + 2, ly + 2, Math.round((bw0 - 4) * Math.min(1, b.fill(t)) / 2) * 2, 24, b.colour(t));
                    }
                    String n = !b.known ? "? / " + t.limit : b.hard ? b.used(t) + " / " + t.limit : "" + b.used(t);
                    ui.text(F_BOLD, 16, x + w - 170, ly + 6, rgb(b.level(t) == unleashed.editor.Budget.Level.OVER ? K_RED : K_INK), n, 1);
                    ly += 44;
                }
                ui.textWrap(F_REG, 16, x + 30, ly + 8, w - 60, 20, rgb(K_INK), !b.known ? "The counts come once the stage can be made into the game's level."
                        : b.hard ? "A 176x220 stage over a limit won't load in the game. A bar turns yellow from " + unleashed.editor.Budget.NEAR_PERCENT
                                + "% and red past the limit. Ring lines count every ring."
                                : "A 240x320 stage isn't held to the 176x220 game's limits: these are its counts, for reference. Ring lines count every ring.", 0);
                if (button(x + w - 150, y + h - 60, 120, 40, "OK", false)) modal = M_NONE;
                break;
            }
            default:
                break;
        }
    }

    // ---- the first-run tour with TOCK (item 6)

    /** Starts the tour at its first card (nothing happens if there are no cards). */
    void startTour() {
        tourCards = unleashed.editor.Tour.cards(unleashed.editor.Tour.Host.PHONE);
        if (tourCards.isEmpty()) return;
        tourCard = 0;
        modal = M_TOUR;
    }

    void endTour() {
        unleashed.editor.Tour.markSeen(host.editorDir());
        modal = M_NONE;
        showHint();
    }

    /** A card: the editor dimmed but for the real button it is about (framed in yellow), TOCK and the words, SKIP / BACK / NEXT. */
    private void drawTour() {
        if (tourCards.isEmpty()) {
            modal = M_NONE;
            return;
        }
        tourCard = Math.max(0, Math.min(tourCard, tourCards.size() - 1));
        unleashed.editor.Tour.Card card = tourCards.get(tourCard);
        float[] a = anchors.get(card.target);
        int dim = rgba(K_NIGHT, 190);
        if (a == null) {
            ui.rect(0, 0, ui.vw, 540, dim);
        } else {
            float l = a[0] - 6, t = a[1] - 6, r = a[0] + a[2] + 6, b = a[1] + a[3] + 6;
            ui.rect(0, 0, ui.vw, t, dim);
            ui.rect(0, b, ui.vw, 540 - b, dim);
            ui.rect(0, t, l, b - t, dim);
            ui.rect(r, t, ui.vw - r, b - t, dim);
            int yel = rgb(K_YELLOW);
            ui.rect(l, t, r - l, 4, yel);
            ui.rect(l, b - 4, r - l, 4, yel);
            ui.rect(l, t, 4, b - t, yel);
            ui.rect(r - 4, t, 4, b - t, yel);
        }
        List<String> lines = new ArrayList<>(java.util.Arrays.asList(card.lines));
        if (card.target == unleashed.editor.Tour.Target.LINE && !toolShown(T_LINE)) lines.add("IN BUILD IT IS UNDER VIEW: SWITCH TO PRO TO SEE THE LINE TOOL.");
        float w = Math.min(620, ui.vw - TOOLS_W - 40), tx = 24 + 96 + 20, textW = w - (tx - 0) - 24;
        int n = 0;
        for (String l : lines) n += ui.textLines(F_REG, 16, textW, l, 0);
        float h = Math.max(150, 60 + n * 20 + 64) + 24;
        boolean low = a == null || a[1] + a[3] / 2 < 270;
        float x = Math.round((ui.vw - w) / 4) * 2, y = low ? 540 - h - 24 : TOP + 20;
        if (a != null && a[0] + a[2] / 2 < ui.vw / 2 && x < a[0] + a[2] + 12) x = Math.min(ui.vw - w - 12, a[0] + a[2] + 24);
        panel(x, y, w, h);
        // TOCK, at a whole-number size
        long now = System.currentTimeMillis();
        ui.pixels(unleashed.editor.Mascot.frame(1, now % 1400), unleashed.editor.Mascot.SIZE, unleashed.editor.Mascot.SIZE, x + 24, y + 28, 4);
        heading(x + tx, y + 24, card.title.toUpperCase(Locale.ROOT)); // the card's title has its "1 / 5"
        float ly = y + 52;
        for (String l : lines) ly += ui.textWrap(F_REG, 16, x + tx, ly, textW, 20, rgb(K_INK), l, 0);
        float by = y + h - 52;
        String foot = unleashed.editor.Tour.footer(unleashed.editor.Tour.Host.PHONE);
        float fw = ui.textW(F_REG, 16, foot, 0);
        if (fw <= w - 48) ui.text(F_REG, 16, x + (w - fw) / 2, by - 26, rgb(K_INK), foot, 0);
        if (button(x + 24, by, 100, 36, "SKIP", false)) { endTour(); return; }
        if (tourCard > 0 && button(x + w - 260, by, 110, 36, "BACK", false)) tourCard--;
        boolean last = tourCard == tourCards.size() - 1;
        if (button(x + w - 140, by, 116, 36, last ? "DONE" : "NEXT", true)) {
            if (last) endTour();
            else tourCard++;
        }
        postInvalidateDelayed(100);
    }

    /** The list of steps (a long press on UNDO or REDO). */
    void openHistory() {
        listPage = 0;
        int n = editor.history.labels().size(), cur = editor.history.current();
        listPage = Math.max(0, (n - 1 - cur) / 6);
        modal = M_HISTORY;
    }

    /** PLAY AGAIN (a long press on PLAY): the same start as the last test-play. */
    void playAgain() {
        if (!lastPlaySet) {
            toast("NOTHING PLAYED YET: TAP PLAY");
            return;
        }
        if (lastPlay == null) startPlay(-2, -2);
        else startPlay(lastPlay[0], lastPlay[1]);
    }

    /** The Java port's stages in the stage selection's order (JavaStages.LEVELS). */
    static String javaStageName(int level) {
        switch (level) {
            case 0: return "CHUN-NAN ACT 1";
            case 2: return "APOTOS ACT 1";
            case 3: return "APOTOS ACT 2";
            case 5: return "SPAGONIA ACT 1";
            case JavaStages.MAZURI_1: return "MAZURI ACT 1";
            case JavaStages.CHUNNAN_3: return "CHUN-NAN ACT 3";
            default: return "LEVEL " + level;
        }
    }

    /** NEW FROM ORIGINAL on the Java side: the port's day stages, the 240x320 ones with that jar. */
    private void newJavaStage(float x, float y, float w, float h) {
        heading(x + 30, y + 30, newKind < 0 ? "OPEN A STAGE OF THE GAME (IT BECOMES SECTION 1)" : "A NEW " + unleashed.editor.Starters.Kind.values()[newKind].title + ": WHICH ZONE?");
        // what to start from (item 11): the game's stage as it is, or a starter in that stage's zone
        String[] kinds = {"THE GAME'S STAGE", unleashed.editor.Starters.Kind.BLANK_RUNWAY.title, unleashed.editor.Starters.Kind.SHORT_COURSE.title};
        float kw = (w - 60 - 20) / 3;
        for (int k = 0; k < kinds.length; k++) if (button(x + 30 + k * (kw + 10), y + 60, kw, 40, kinds[k], newKind == k - 1)) newKind = k - 1;
        int[] levels = JavaStages.LEVELS;
        float colW = (w - 90) / 2f;
        for (int i = 0; i < levels.length; i++) {
            final int lv = levels[i];
            float cx = x + 30 + (i % 2) * (colW + 30), cy = y + 114 + (i / 2) * 52;
            boolean have = JavaStages.available(lv);
            String label = javaStageName(lv) + (have ? "" : " (NO JAR)");
            if (!button(cx, cy, colW, 44, label, false)) continue;
            if (!have) {
                toast("ADD YOUR 240x320 JAR IN THE LAUNCHER (OPTIONS > ART) FOR THIS STAGE");
                continue;
            }
            modal = M_NONE;
            final int kind = newKind;
            unsavedThen(() -> {
                try {
                    if (kind < 0) {
                        openDoc(JavaStages.open(lv), null);
                    } else {
                        makeStarter(unleashed.editor.Starters.Kind.values()[kind], lv);
                    }
                } catch (RuntimeException e) {
                    toast("COULDN'T OPEN: " + e.getMessage());
                }
            });
        }
        String about = newKind < 0 ? "The stage is read from your own game file and saved as a new file of yours: the game file isn't changed."
                : unleashed.editor.Starters.Kind.values()[newKind].help + ". Made from your own game file's tiles; the game file isn't changed.";
        ui.textWrap(F_REG, 16, x + 30, y + 114 + 3 * 52 + 6, w - 60, 20, rgb(K_INK), about, 0);
        if (button(x + w - 150, y + h - 60, 120, 40, "BACK", false)) modal = M_FILE;
    }

    /** A starter being made (a second NEW waits for it). */
    boolean makingStarter;

    /** Makes a starter stage off the UI thread (it takes a moment), then opens it unsaved. */
    void makeStarter(unleashed.editor.Starters.Kind kind, int level) {
        if (makingStarter) return;
        makingStarter = true;
        toast("MAKING A " + kind.title + " IN " + javaStageName(level) + "'S TILES...");
        invalidate();
        new Thread(() -> {
            StageDoc d = null;
            String why = null;
            try {
                d = unleashed.editor.Starters.make(kind, level);
            } catch (Throwable e) {
                why = String.valueOf(e.getMessage());
            }
            final StageDoc made = d;
            final String err = why;
            handler.post(() -> {
                makingStarter = false;
                if (made == null) {
                    toast("COULDN'T MAKE IT: " + err);
                } else {
                    openDoc(made, null);
                    savedVersion = -1; // a new stage: SAVE keeps it
                    toast(kind.title + " IN " + javaStageName(level) + "'S TILES: SAVE KEEPS IT");
                }
                invalidate();
            });
        }, "editor-starter").start();
    }

    /** NEW: -1 the game's stage as it is, else a Starters.Kind's ordinal. */
    int newKind = -1;

    int countCheckpoints() {
        int n = 0;
        for (Navigator.Target t : Navigator.targets(editor.doc(), null)) if (t.kind == Navigator.Kind.CHECKPOINT) n++;
        return n;
    }

    /** PLAY on the Java side: the stage opens in the game itself, from where Sonic should start. */
    private void playJavaDialog(float x, float y, float w, float h, float bx, float by, float bw) {
        heading(x + 30, y + 30, "PLAY IT IN THE GAME, FROM...");
        if (button(bx, by, bw, 48, "THE START", false)) { modal = M_NONE; startPlay(-2, -2); }
        if (button(bx + bw + 20, by, bw, 48, "HERE (THE MIDDLE)", false)) { modal = M_NONE; startPlay(-1, -1); }
        int[] cp = TestPlay.checkpointFoot(editor.doc(), checkpointTurn);
        if (cp != null && button(bx, by + 60, bw, 48, "CHECKPOINT " + (Math.floorMod(checkpointTurn, Math.max(1, countCheckpoints())) + 1), false)) {
            modal = M_NONE;
            checkpointTurn++;
            startPlay(cp[0], cp[1] - 2);
        }
        if (cp != null && button(bx + bw + 20, by + 60, bw, 48, "NEXT CHECKPOINT", false)) checkpointTurn++;
        if (cursorOn && button(bx, by + 120, bw, 48, "THE CURSOR", false)) { modal = M_NONE; startPlay(cursorX, cursorY); }
        if (lastPlaySet && button(bx + bw + 20, by + 120, bw, 48, "AGAIN (SAME PLACE)", false)) { modal = M_NONE; playAgain(); }
        if (!trail.isEmpty() && button(bx, by + 180, bw, 40, "CLEAR THE TRAIL", false)) { clearTrail(); modal = M_NONE; }
        ui.textWrap(F_REG, 16, bx, by + 232, w - 60, 20, rgb(K_INK),
                "The game starts straight into your stage. Your saves aren't touched: nothing you do in a test-play is kept. "
                        + "Leave the game to come back here, where a cyan line shows where Sonic went. Hold PLAY to play again from the same place.", 0);
        if (button(x + w - 150, y + h - 60, 120, 40, "CLOSE", false)) modal = M_NONE;
    }

    /** Zooms out so the whole stage fits. */
    void fitAll() {
        StageDoc d = editor.doc();
        float w = (ui.vw - TOOLS_W) * unit(), h = (stageBottom() - TOP) * unit();
        int sw = Math.max(T(), d.widthTiles() * T()), sh = Math.max(T(), d.heightTiles() * T());
        zoom = Math.max(0.1f, Math.min(4, Math.min(w / sw, h / sh)));
        centreOn(sw / 2f, sh / 2f);
    }

    private void drawToast() {
        if (toast.isEmpty() || SystemClock.uptimeMillis() > toastUntil) return;
        if (modal != M_NONE) {
            postInvalidateDelayed(300);
            return;
        }
        float tw = ui.textW(F_BOLD, 16, toast, 1), maxW = ui.vw - TOOLS_W - 32;
        if (tw + 48 <= maxW) {
            float x = (ui.vw - tw - 48) / 2, y = stageBottom() - 46;
            bar(x, y, tw + 48, 36);
            ui.outlined(F_BOLD, 16, x + 24, y + 10, rgb(K_TEXT_Y), toast, 1, 2, K_NAVY);
        } else {
            // too long for one line: whole words on two or more (never cut off at the screen's edge)
            int lines = ui.textLines(F_BOLD, 16, maxW - 48, toast, 1);
            float h = 16 + lines * 20, x = TOOLS_W + 16, y = stageBottom() - h - 10;
            bar(x, y, maxW, h);
            ui.textWrap(F_BOLD, 16, x + 24, y + 9, maxW - 48, 20, rgb(K_TEXT_Y), toast, 1);
        }
        postInvalidateDelayed(300);
    }

    /**
     * STYLE (Mario Maker's game style button): the stage drawn with the other game's art, CLASSIC (176x220)
     * or MOBILE (240x320); the stage itself doesn't change. Without the other game's files it says how to add them.
     */
    void toggleStyle(unleashed.advance.stage.GameVariant shown) {
        unleashed.advance.stage.GameVariant own = editor.doc().variant;
        if (styleLoading) {
            // STYLE again while the other style is still loading: it stays as it is (as two quick switches)
            styleLoading = false;
            toast("STYLE: " + (own == unleashed.advance.stage.GameVariant.MOBILE ? "MOBILE" : "CLASSIC") + " (AS IT WAS)");
            invalidate();
            return;
        }
        unleashed.advance.stage.GameVariant to = shown == unleashed.advance.stage.GameVariant.MOBILE ? unleashed.advance.stage.GameVariant.CLASSIC
                : unleashed.advance.stage.GameVariant.MOBILE;
        if (to != own && !GameData.available(to)) {
            toast(to == unleashed.advance.stage.GameVariant.MOBILE ? "NO 240x320 JAR: ADD IT ON THE MAIN MENU (ADD MY 240x320 JAR)" : "NO CLASSIC GAME FILES");
            return;
        }
        if (to != own && !styleWarm.ready(editor.doc())) {
            // the other jar isn't read yet: the editor goes on, the button says LOADING..., the switch comes when ready
            styleLoading = true;
            toast("STYLE: LOADING THE " + (to == unleashed.advance.stage.GameVariant.MOBILE ? "240x320" : "176x220") + " ART (KEEP EDITING)");
            StageDoc doc = editor.doc();
            styleWarm.whenReady(doc, () -> {
                if (!styleLoading || editor.doc() != doc) return; // pressed again, or another stage opened
                styleLoading = false;
                switchStyle(own, to);
            });
            invalidate();
            return;
        }
        switchStyle(own, to);
    }

    /** True while a STYLE press waits for the other style to be ready (the button says LOADING...). */
    boolean styleLoading;
    /** Gets the other style ready in the background (StyleSwitch.prepare), from when the editor is shown. */
    final unleashed.editor.StyleWarm styleWarm = new unleashed.editor.StyleWarm(r -> handler.post(r));

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // the editor is up: get the other style ready while the player looks around (low priority)
        handler.postDelayed(() -> styleWarm.start(editor.doc()), 400);
    }

    /** Switches the style now: the old picture kept, the style set, the new pictures made, then the sweep runs. */
    private void switchStyle(unleashed.advance.stage.GameVariant own, unleashed.advance.stage.GameVariant to) {
        // the change-over: the old picture is kept, the style set, the new pictures made, then the sweep runs
        sweep.finish();
        keepOldPicture();
        int n = sweep.begin(to == own ? null : to);
        restyled();
        if (duoPanel != null) duoPanel.invalidate();
        handler.post(() -> prepareSweep(n));
        toast("STYLE: " + (to == unleashed.advance.stage.GameVariant.MOBILE ? "MOBILE (240x320 ART)" : "CLASSIC (176x220 ART)") + (to == own ? "" : " - GREY: NONE IN THIS STYLE"));
    }

    /** Draws the stage and the palettes again after a style change. */
    void restyled() {
        renderer.clear();
        pieces.clear();
        tileThumbs.clear();
        objectThumbs.clear();
        invalidate();
    }

    // ---- STYLE's change-over (unleashed.editor.StyleSweep)
    /** The stage's picture (background, tiles, parts) as it was before the switch, screen-sized; drawn where the front hasn't been. */
    private Bitmap sweepOld;
    private Canvas sweepOldCanvas;
    /** True while {@link #drawStage} draws only the picture, into {@link #sweepOld}. */
    private boolean sweepKeeping;

    /** Keeps the stage's picture as it is now (the old style), before the switch. */
    private void keepOldPicture() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) {
            sweepOld = null;
            return;
        }
        if (sweepOld == null || sweepOld.getWidth() != w || sweepOld.getHeight() != h) {
            sweepOld = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            sweepOldCanvas = new Canvas(sweepOld);
        }
        sweepOld.eraseColor(0xFF10101A); // onDraw's own ground under a see-through sky
        sweepKeeping = true;
        try {
            drawStage(sweepOldCanvas);
        } finally {
            sweepKeeping = false;
        }
    }

    /**
     * Makes the new style's pictures of the view (the pieces and the backdrop), then starts sweep {@code n} with its
     * chime: the front never waits on a picture. Nothing if input ended it meanwhile or another switch replaced it.
     */
    private void prepareSweep(int n) {
        if (!sweep.preparing() || sweep.serial() != n) return;
        StageDoc doc = editor.doc();
        int s = ChunkRenderer.SIZE, w = getWidth(), h = getHeight();
        int sw = doc.widthTiles() * T(), sh = doc.heightTiles() * T();
        int cx0 = (int) Math.floor(viewX / s), cx1 = (int) Math.floor((viewX + w / zoom) / s);
        int cy0 = (int) Math.floor(viewY / s), cy1 = (int) Math.floor((viewY + h / zoom) / s);
        for (int cy = Math.max(0, cy0); cy <= cy1 && cy * s < sh; cy++) {
            for (int cx = Math.max(0, cx0); cx <= cx1 && cx * s < sw; cx++) renderer.piece(doc, ChunkRenderer.PICTURE, cx, cy, null);
        }
        drawBackdrop(new Canvas(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)), sw, sh);
        if (sweep.ready(n, SystemClock.uptimeMillis())) chime();
        if (duoPanel != null) duoPanel.invalidate();
        invalidate();
    }

    /** The sweep's front on the screen (x px, on a tile's edge): the new style left of it, the old one from it on. */
    float sweepFront(long now) {
        int left = stageX(TOOLS_W * unit()), right = stageX(getWidth()) + 1;
        return screenX(sweep.front(now, left, right, T()));
    }

    /** The old picture over the part of {@code dst} (a piece on the screen) right of the front. */
    private void drawSweepOld(Canvas c, RectF dst, float front) {
        if (dst.right <= front) return;
        c.save();
        c.clipRect(Math.max(dst.left, front), dst.top, dst.right, dst.bottom);
        c.drawBitmap(sweepOld, 0, 0, blit);
        c.restore();
    }

    /** The front's edge and sparkles (our own pixel shapes, whole frame pixels) over the stage's part of the screen. */
    private void drawSweepEdge(Canvas c, float front, long now) {
        int sw = editor.doc().widthTiles() * T(), sh = editor.doc().heightTiles() * T();
        if (front <= screenX(0) || front >= screenX(sw)) return;
        int k = Math.max(1, Math.round(2 * unit())); // a frame pixel of the launcher's UI
        float top = Math.max(TOP * unit(), screenY(0)), bottom = Math.min(stageBottom() * unit(), screenY(sh));
        if (bottom <= top) return;
        int fx = Math.round(front);
        fillPaint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < unleashed.editor.StyleSweep.EDGE.length; i++) {
            fillPaint.setColor(unleashed.editor.StyleSweep.EDGE[i]);
            int x = fx + (i - unleashed.editor.StyleSweep.EDGE_LEFT) * k;
            c.drawRect(x, top, x + k, bottom, fillPaint);
        }
        int col = unleashed.editor.StyleSweep.column(sweep.front(now, stageX(TOOLS_W * unit()), stageX(getWidth()) + 1, T()), T());
        int n = unleashed.editor.StyleSweep.SPARK;
        for (int[] sp : unleashed.editor.StyleSweep.sparkles(col, Math.round((bottom - top) / k))) {
            int[] px = unleashed.editor.StyleSweep.spark(sp[2]);
            float x0 = fx + sp[0] * k, y0 = top + sp[1] * k;
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    int v = px[x + y * n];
                    if (v == 0) continue;
                    fillPaint.setColor(v);
                    c.drawRect(x0 + x * k, y0 + y * k, x0 + (x + 1) * k, y0 + (y + 1) * k, fillPaint);
                }
            }
        }
    }

    /** The change-over's chime (ours, synthesized), at the launcher's effects volume (EXTRAS: SFX VOLUME). */
    private void chime() {
        int volume;
        try {
            volume = unleashed.android.ExtrasSettings.load(getContext()).sfxVolume;
        } catch (RuntimeException e) {
            volume = unleashed.android.ExtrasSettings.DEFAULT_SFX_VOLUME;
        }
        short[] pcm = unleashed.editor.StyleSweep.chime(volume);
        if (pcm != null) play(pcm);
    }

    void openDoc(StageDoc d, String name) {
        sweep.finish();
        styleLoading = false;
        editor.open(d);
        handler.post(() -> styleWarm.start(editor.doc())); // the other style for this stage's zone, in the background
        if (unleashed.editor.StyleSwitch.style() == d.variant) unleashed.editor.StyleSwitch.setStyle(null); // its own art
        objectThumbs.clear();
        fileName = name;
        savedVersion = editor.version();
        renderer.clear();
        pieces.clear();
        tileThumbs.clear();
        inspectorOpen = false;
        sectionIndex = 0;
        editor.picked.clear();
        pickedVertex = null;
        trail.clear();
        deaths.clear();
        lastReport = null;
        lineMade = null;
        flow = null;
        heldTile = null;
        lastPlaySet = false;
        lastPlay = null;
        stamps = loadStamps();
        stampBrush = null;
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
        lastReport = r;
        listPage = 0;
        StringBuilder b = new StringBuilder();
        b.append(r.ok() ? "READY TO PLAY." : "FIX THESE FIRST.").append('\n');
        if (EditorFeatures.ADVANCE) {
            b.append(String.format(Locale.ROOT, "%d x %d px, about %d of %d tiles, %d of %d collision shapes.", r.widthPx, r.heightPx, r.tiles8,
                    Validator.MAX_TILES, r.shapes8, Validator.MAX_SHAPES)).append('\n');
        } else {
            b.append(String.format(Locale.ROOT, "%d x %d px.", r.widthPx, r.heightPx)).append('\n');
        }
        if (r.walk != null) b.append(r.goalReached ? "The walker reaches the goal." : "The walker doesn't reach the goal.").append('\n');
        String tips = r.tips.isEmpty() ? "" : " " + r.tips.size() + (r.tips.size() == 1 ? " tip" : " tips") + " (advice: they never stop PLAY).";
        b.append(r.issues.isEmpty() ? "No problems found." + tips : "Tap a problem to go there." + tips);
        checkText = b.toString();
        modal = M_CHECK;
        // the flow strip from the same kind of run (a test-play's trail replaces it when you come back): a
        // heavy run, so off the UI thread; kept only if the same stage is still open and unchanged
        final StageDoc doc = editor.doc();
        final int version = editor.version();
        new Thread(() -> {
            unleashed.editor.Flow f;
            try {
                f = unleashed.editor.Flow.of(doc);
            } catch (Throwable e) {
                return; // edited while it ran, or no stage to run: no strip this time
            }
            final unleashed.editor.Flow made = f;
            handler.post(() -> {
                if (editor.doc() == doc && editor.version() == version) {
                    flow = made;
                    invalidate();
                }
            });
        }, "editor-flow").start();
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

    Bitmap tileThumb(int layer, int tile) {
        int key = editor.doc().variant.ordinal() << 24 | (unleashed.editor.StyleSwitch.other() ? 1 << 28 : 0) | layer << 16 | tile;
        Bitmap b = tileThumbs.get(key);
        if (b == null) {
            final int ts = editor.doc().tileset, size = T();
            b = shimBitmap(size, size, g -> Art.paintTileStyled(g, ts, layer, tile, 0, 0, 0));
            tileThumbs.put(key, b);
        }
        return b;
    }

    Bitmap objectThumb(Palettes.ObjectEntry e) {
        Bitmap b = objectThumbs.get(e.name);
        if (b == null) {
            DocObject o = e.template;
            int[] bd = Art.drawnBounds(o); // the picture's box in the chosen style (the 240x320 sprites are bigger)
            int w = Math.max(1, Math.min(200, bd[2] - bd[0] + 1)), h = Math.max(1, Math.min(200, bd[3] - bd[1] + 1));
            if (Art.look(o) != null) {
                b = shimBitmap(w, h, g -> Art.paintObjectStyled(g, o, -bd[0], -bd[1]));
            } else {
                b = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(b);
                Paint p = new Paint();
                p.setColor(o.isGoal() ? 0xFFFFD020 : o.kind == DocObject.SWITCH ? 0xFF50FFA0 : 0xFFF040F0);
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
        if (!EditorFeatures.ADVANCE) {
            playInGame(x, y);
            return;
        }
        if (x == -1) {
            int[] c = centre();
            x = c[0];
            y = c[1];
        }
        if (x < 0 && editor.doc().starts().isEmpty()) {
            toast("NO PLAYER START: PLAYING FROM THE MIDDLE");
            int[] c = centre();
            x = c[0];
            y = c[1];
        }
        try {
            // test-play in the chosen style: a 176x220 stage in MOBILE with the port's art switch; a 240x320 stage
            // in CLASSIC keeps its own art (the 176x220 game has no tiles for its levels)
            hdBefore = null;
            if (unleashed.editor.StyleSwitch.style() == unleashed.advance.stage.GameVariant.MOBILE
                    && editor.doc().variant == unleashed.advance.stage.GameVariant.CLASSIC && unleashed.hdart.HdArt.packs() != null) {
                hdBefore = unleashed.hdart.HdArt.mobileChosen();
                unleashed.hdart.HdArt.setMobile(true);
            } else if (unleashed.editor.StyleSwitch.other()) {
                toast("TEST-PLAY IN 240x320 ART: THE CLASSIC GAME HAS NO TILES FOR THESE LEVELS");
            }
            run = new TestPlay.Run(editor.doc(), x < 0 ? -1 : x, y, true);
            session = run.session;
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

    /**
     * Test-play in the Java port (the host starts the game on the stage): from the stage's own start
     * (x -2), the middle of the view (x -1), or stage pixel (x, y).
     */
    void playInGame(int x, int y) {
        int[] start = null;
        if (x == -1) {
            start = centre();
        } else if (x >= 0) {
            start = new int[] {x, y};
        } else if (editor.doc().starts().isEmpty()) {
            toast("NO PLAYER START: PLAYING FROM THE MIDDLE");
            start = centre();
        }
        keepVersion();
        String why = host.testPlay(editor.doc(), start);
        if (why != null) {
            toast(why);
            return;
        }
        // PLAY AGAIN (hold PLAY) starts from here too
        lastPlaySet = true;
        lastPlay = start == null ? null : start.clone();
    }

    /**
     * Back from a test-play in the game (item 5): the view, zoom, tool and selection are as they were;
     * the trail of where Sonic went (feet, stage px), where he died and whether he reached the goal, or null.
     */
    void backFromPlay(unleashed.editor.TestPlayTrailFile.Trail t) {
        if (t == null || t.isEmpty()) {
            toast("BACK FROM THE TEST: HOLD PLAY TO PLAY AGAIN FROM THE SAME PLACE");
            invalidate();
            return;
        }
        trail = new ArrayList<>(t.points);
        deaths = new ArrayList<>(t.deaths);
        showTrail = true;
        try {
            flow = unleashed.editor.Flow.fromTrail(t.pointsOnly(), unleashed.editor.TestPlayTrailFile.FRAME_STEP, editor.doc().widthTiles() * T());
        } catch (RuntimeException e) {
            // keep the strip there was
        }
        toast(t.summary() + ": THE CYAN LINE IS WHERE SONIC WENT. HOLD PLAY TO GO AGAIN");
        invalidate();
    }

    /** CLEAR THE TRAIL: the cyan line and the death marks go (the flow strip from the trail too). */
    void clearTrail() {
        trail.clear();
        deaths.clear();
        if (flow != null && flow.fromTrail) flow = null;
        host.clearTrail();
    }

    // ---- what a recreated screen gets back (item 5: back from test-play exactly where you were)

    void saveState(android.os.Bundle b) {
        b.putFloatArray("ed.view", new float[] {viewX, viewY, zoom, trayScroll});
        b.putIntArray("ed.ints", new int[] {tool, tab, view.ordinal(), lineMode, objectGroup, buildGroup, tileGroup.ordinal(), editor.brushTile, editor.layer.ordinal(),
            editor.collisionShape, editor.snap});
        b.putBoolean("ed.inspector", inspectorOpen);
        if (objectBrush != null) b.putString("ed.brush", objectBrush.name);
        DocObject o = editor.selectedObject;
        Section s = o == null ? null : editor.sectionOf(o);
        if (s != null) b.putIntArray("ed.selected", new int[] {editor.doc().sections.indexOf(s), s.objects.indexOf(o)});
        b.putBoolean("ed.playSet", lastPlaySet);
        if (lastPlay != null) b.putIntArray("ed.play", lastPlay);
    }

    void restoreState(android.os.Bundle b) {
        float[] v = b.getFloatArray("ed.view");
        int[] in = b.getIntArray("ed.ints");
        if (v == null || in == null || in.length < 11) {
            fit();
            return;
        }
        viewX = v[0];
        viewY = v[1];
        zoom = Math.max(0.1f, Math.min(16, v[2]));
        trayScroll = v[3];
        unleashed.editor.EditorViews.View[] views = unleashed.editor.EditorViews.View.values();
        view = views[Math.max(0, Math.min(views.length - 1, in[2]))];
        tab = Math.max(0, Math.min(TAB_NAMES.length - 1, in[1]));
        tool = Math.max(0, Math.min(TOOL_NAMES.length - 1, in[0]));
        if (!toolShown(tool)) tool = T_PAINT;
        lineMode = Math.floorMod(in[3], 3);
        objectGroup = in[4];
        buildGroup = in[5];
        Palettes.TileGroup[] gs = Palettes.TileGroup.values();
        tileGroup = gs[Math.max(0, Math.min(gs.length - 1, in[6]))];
        editor.brushTile = in[7];
        Editor.Layer[] ls = Editor.Layer.values();
        editor.layer = ls[Math.max(0, Math.min(ls.length - 1, in[8]))];
        editor.collisionShape = in[9];
        editor.snap = Math.max(1, in[10]);
        String brush = b.getString("ed.brush");
        if (brush != null) objectBrush = unleashed.editor.BuildParts.entry(brush);
        int[] sel = b.getIntArray("ed.selected");
        if (sel != null && sel[0] >= 0 && sel[0] < editor.doc().sections.size()) {
            Section s = editor.doc().sections.get(sel[0]);
            if (sel[1] >= 0 && sel[1] < s.objects.size()) {
                editor.selectedObject = s.objects.get(sel[1]);
                inspectorOpen = b.getBoolean("ed.inspector");
            }
        }
        lastPlaySet = b.getBoolean("ed.playSet");
        lastPlay = b.getIntArray("ed.play");
        invalidate();
    }

    /** Test-play from (x, y) already moving (PRO: TEST FROM HERE WITH SPEED). */
    void startPlayWithSpeed(int x, int y, unleashed.editor.EditorViews.Speed sp) {
        startPlay(x, y);
        if (run != null && sp != unleashed.editor.EditorViews.Speed.STAND) {
            unleashed.advance.physics.Tuning t = unleashed.advance.physics.Tuning.unleashed();
            run.session.stage().player().launch(sp == unleashed.editor.EditorViews.Speed.BOOST ? t.boostSpeed : t.topSpeed, 0);
            if (sp == unleashed.editor.EditorViews.Speed.BOOST) run.session.stage().player().setBoostEnergy(t.boostEnergyMax);
            toast("FROM HERE, " + sp.title);
        }
    }

    void restartPlay() {
        if (run == null) return;
        run.restart();
        session = run.session;
        toast("RESTART");
    }

    /** The art switch as it was before a test-play in MOBILE style, or null. */
    private Boolean hdBefore;

    void stopPlay() {
        if (hdBefore != null) {
            unleashed.hdart.HdArt.setMobile(hdBefore);
            hdBefore = null;
        }
        if (run != null) {
            trail = new ArrayList<>(run.trail);
            deaths = new ArrayList<>(run.deathsAt);
            if (run.cleared) toast("CLEARED! THE CYAN LINE IS WHERE SONIC WENT");
        }
        keepVersion();
        session = null;
        router.releaseAll();
        padDown.clear();
        if (run == null || !run.cleared) toast("BACK IN THE EDITOR: THE CYAN LINE IS WHERE SONIC WENT");
        run = null;
        invalidate();
    }

    /** Updates without the clock (tests). */
    void stepPlay(int n) {
        for (int i = 0; i < n && session != null; i++) {
            if (run != null) {
                run.tick();
                session = run.session;
            } else {
                session.tick();
            }
        }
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
            boolean on = true;
            if (run != null) on = run.tick();
            else session.tick();
            if (run != null) session = run.session;
            playUpdates++;
            if (!on || run == null && session.status() != unleashed.port.Gameplay.RUNNING) {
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
        if (showNumbers && run != null) {
            String[] lines = run.overlay();
            float lw = 0;
            for (String l : lines) lw = Math.max(lw, ui.textW(F_BOLD, 16, l, 1));
            lines[lines.length - 1] = "DEATHS " + run.deaths;
            float oy = 64;
            ui.rect(8, oy, lw + 24, lines.length * 22 + 12, rgba(K_NAVY, 190));
            for (int i = 0; i < lines.length; i++) ui.outlined(F_BOLD, 16, 20, oy + 8 + i * 22, rgb(K_TEXT_Y), lines[i], 1, 2, K_NAVY);
        }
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
    /** The buttons that aren't game keys: leave, restart, the numbers. {x, y, w, h} (virtual units). */
    float[][] playButtons() {
        float W = ui.vw;
        return new float[][] {{W - 176, 160, 160, 40}, {W - 176, 210, 160, 40}, {W - 176, 260, 160, 40}};
    }

    static final String[] PLAY_BUTTONS = {"X EDITOR", "RESTART", "123"};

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
        // leave, restart, numbers
        float[][] b = playButtons();
        for (int i = 0; i < b.length; i++) {
            boolean lit = i == 2 && showNumbers;
            ui.rect(b[i][0], b[i][1], b[i][2], b[i][3], rgba(lit ? K_AZURE : K_NAVY, 170));
            ui.outlined(F_BOLD, 16, b[i][0] + 12, b[i][1] + 12, rgb(K_TEXT_Y), PLAY_BUTTONS[i], 1, 2, K_NAVY);
        }
    }

    private void playTouch(MotionEvent e) {
        int action = e.getActionMasked();
        int idx = e.getActionIndex();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            float vx = e.getX(idx) / ui.scale, vy = e.getY(idx) / ui.scale;
            float[][] b = playButtons();
            for (int i = 0; i < b.length; i++) {
                if (vx >= b[i][0] && vx <= b[i][0] + b[i][2] && vy >= b[i][1] - 4 && vy <= b[i][1] + b[i][3] + 4) {
                    if (i == 0) stopPlay();
                    else if (i == 1) restartPlay();
                    else showNumbers = !showNumbers;
                    return;
                }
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
