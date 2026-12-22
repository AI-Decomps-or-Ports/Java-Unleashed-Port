package unleashed.pc.editor;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Stroke;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.Stage;
import unleashed.editor.Art;
import unleashed.editor.ChunkRenderer;
import unleashed.editor.DocBuilder;
import unleashed.editor.DocObject;
import unleashed.editor.DocPath;
import unleashed.editor.Editor;
import unleashed.editor.Overlays;
import unleashed.editor.Palettes;
import unleashed.editor.PathTools;
import unleashed.editor.RingTool;
import unleashed.editor.Section;
import unleashed.editor.Stamp;
import unleashed.editor.StageDoc;

/**
 * The PC editor's stage view: the stage drawn from {@link ChunkRenderer} pieces at any zoom,
 * with section frames, the tile grid and rulers (stage pixels), the collision and layer overlays
 * (with an opacity), ground lines and their points, what objects do ({@link Overlays}: enemy boxes,
 * platform travel, launch arcs, layer switches), the selection, the tool's preview and the trail
 * of the last test-play. Mouse: left uses the tool, right picks the tile under it (or selects the
 * object), middle drag (or Space + left drag) pans, the wheel zooms around the pointer; objects can
 * be dragged in from the palette.
 */
final class EditorCanvas extends JPanel {
    enum Tool {
        BRUSH("BRUSH", 'B'), ERASE("ERASE", 'E'), FILL("FILL", 'G'), SELECT("SELECT", 'S'), OBJECT("OBJECT", 'O'), RINGS("RINGS", 'R'),
        LINE("SLOPE LINE", 'L'), CURVE("CURVE", 'C'), LOOP("LOOP", 'K'), POINTS("EDIT POINTS", 'V'), STAMP("STAMP", 'T');

        final String label;
        final char key;

        Tool(String label, char key) {
            this.label = label;
            this.key = key;
        }
    }

    static final double[] ZOOMS = {0.125, 0.25, 0.5, 1, 2, 3, 4, 6, 8};
    static final int RULER = 18;

    final Editor editor;
    /** The stage's tile size (16, or 20 for the 240x320 build's stages). */
    int T() {
        return editor.doc().tile;
    }
    final ChunkRenderer renderer = new ChunkRenderer(640);
    /** STYLE's change-over (Mario Maker's style change): the old picture swept away tile column by tile column. */
    final unleashed.editor.StyleSweep sweep = new unleashed.editor.StyleSweep();
    Tool tool = Tool.BRUSH;
    Palettes.ObjectEntry objectBrush;
    /** BUILD view: clicking the selected part again changes it (PartCycle). */
    boolean tapCycles = true;
    /** PRO: the gates to draw (null: none). */
    java.util.List<unleashed.editor.Overlays.Mark> gates;
    /** PRO: the built stage whose ground angles are drawn on collision layer {@link #angleLayer} (null: none). */
    Stage angles;
    int angleLayer;
    /** PLACE FEEL: the part just put down, and when (it pops in squashed); called after every placement. */
    DocObject popObj;
    long popAt;
    Runnable onPlaced = () -> {};

    void placed(DocObject o) {
        if (o == null) return;
        popObj = o;
        popAt = System.currentTimeMillis();
        onPlaced.run();
        repaint();
    }

    /** The last undo / redo, flashed with the mascot. */
    unleashed.editor.UndoFlash flash;
    Stamp stampBrush;
    RingTool.Shape ringShape = RingTool.Shape.LINE;
    int ringSpacing = RingTool.SPACING, bow = 32, loopRadius = PathTools.LOOP_RADIUS;
    boolean showGrid = true, showCollision, showLayers, showRegions = true, showBehaviour = true, showRuler = true, showTrail = true;
    /** Opacity of the collision and layer overlays, 0.1 to 1. */
    float overlayAlpha = 0.8f;
    /** Top-left of the view in stage pixels, and the zoom. */
    double viewX, viewY;
    int zoomIndex = 4;
    /** Mouse in stage pixels (or MIN_VALUE outside). */
    int mouseX = Integer.MIN_VALUE, mouseY;
    Runnable onChange = () -> {};
    Runnable onSelect = () -> {};
    java.util.function.Consumer<String> status = s -> {};
    /** Asks the window to switch the tool (and its button): a part dropped from the parts bar takes the OBJECT tool. */
    java.util.function.Consumer<Tool> toolRequest = t -> tool = t;
    /** A right-button stroke: erases tiles (or the part under the pointer) whatever the tool. */
    private boolean rightErase;
    /**
     * Right-click on a placed part with the part tools: the window's options menu for it (PLAY FROM
     * HERE, COPY, FLIP, DELETE, SAME KIND, PARAMS). Shift+right-click still deletes it at once.
     */
    java.util.function.BiConsumer<DocObject, MouseEvent> partMenu;
    /** Right-click on a point of a line (EDIT POINTS): the window's menu (ROUND THIS CORNER, DELETE THE POINT). */
    java.util.function.BiConsumer<Editor.PathHit, MouseEvent> pointMenu;
    /** The last test-play's trail (stage px, null = a break), and where Sonic died. */
    List<int[]> trail = new ArrayList<>(), deaths = new ArrayList<>();
    final Overlays overlays = new Overlays();

    private final Map<Long, Object[]> images = new HashMap<>();
    private Point panFrom;
    private double panViewX, panViewY;
    private boolean spaceDown;
    // select tool drag: a new rectangle, or moving the selection / an object
    private int[] dragStartTile;
    private boolean movingSelection;
    private DocObject draggingObject;
    private int dragObjX, dragObjY, dragDoneX, dragDoneY;
    private boolean stroke;
    // ring / line / curve drags (stage px), and the point being dragged
    private int[] dragFrom;
    private Editor.PathHit dragVertex;
    /** The selected point of the POINTS tool (Delete removes it). */
    Editor.PathHit pickedVertex;

    // ---- the built stage (layers, arcs, loop switches), built in the background
    private volatile Stage builtStage;
    private volatile int builtVersion = -1;
    private volatile StageDoc builtDoc;
    private Thread builder;

    EditorCanvas(Editor editor) {
        this.editor = editor;
        renderer.backdrop = true; // F-ED5: the background once behind the view (drawBackdrop), not in every piece
        setBackground(new Color(0x10, 0x10, 0x18));
        setFocusable(true);
        MouseAdapter m = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { pressed(e); }
            @Override public void mouseReleased(MouseEvent e) { released(e); }
            @Override public void mouseDragged(MouseEvent e) { dragged(e); }
            @Override public void mouseMoved(MouseEvent e) { moved(e); }
            @Override public void mouseExited(MouseEvent e) { mouseX = Integer.MIN_VALUE; repaint(); }
            @Override public void mouseWheelMoved(MouseWheelEvent e) { zoomAt(e.getX(), e.getY(), -e.getWheelRotation()); }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
        addMouseWheelListener(m);
        // objects dragged in from the palette
        setTransferHandler(new TransferHandler() {
            @Override
            public boolean canImport(TransferSupport s) {
                return s.isDataFlavorSupported(DataFlavor.stringFlavor);
            }

            @Override
            public boolean importData(TransferSupport s) {
                try {
                    String name = (String) s.getTransferable().getTransferData(DataFlavor.stringFlavor);
                    Point p = s.getDropLocation().getDropPoint();
                    for (Palettes.ObjectEntry e : Palettes.objects()) {
                        if (e.name.equals(name)) {
                            DocObject o = editor.place(e, toStageX(p.x), toStageY(p.y));
                            status.accept(o == null ? "OUTSIDE EVERY SECTION" : "PLACED " + e.name);
                            placed(o);
                            objectBrush = e;
                            // F-ED8: the part is now the OBJECT tool's, so the next click places or changes parts
                            // (it stayed on BRUSH and painted a tile over the part)
                            if (tool != Tool.OBJECT) toolRequest.accept(Tool.OBJECT);
                            onSelect.run();
                            changed();
                            return o != null;
                        }
                    }
                } catch (Exception ex) {
                    // not ours
                }
                return false;
            }
        });
    }

    double zoom() {
        return ZOOMS[zoomIndex];
    }

    int toStageX(int sx) {
        return (int) Math.floor(viewX + sx / zoom());
    }

    int toStageY(int sy) {
        return (int) Math.floor(viewY + sy / zoom());
    }

    int toScreenX(double x) {
        return (int) Math.round((x - viewX) * zoom());
    }

    int toScreenY(double y) {
        return (int) Math.round((y - viewY) * zoom());
    }

    void zoomAt(int sx, int sy, int dir) {
        int ni = Math.max(0, Math.min(ZOOMS.length - 1, zoomIndex + (dir > 0 ? 1 : -1)));
        if (ni == zoomIndex) return;
        double wx = viewX + sx / zoom(), wy = viewY + sy / zoom();
        zoomIndex = ni;
        viewX = wx - sx / zoom();
        viewY = wy - sy / zoom();
        repaint();
        status.accept(String.format("ZOOM %s%%", (int) (zoom() * 100)));
    }

    /** Centres the view on stage pixel (x, y). */
    void centreOn(double x, double y) {
        viewX = x - getWidth() / zoom() / 2;
        viewY = y - getHeight() / zoom() / 2;
        repaint();
    }

    /** Zooms so the whole stage height fits and shows its left end. */
    void fitHeight() {
        StageDoc d = editor.doc();
        int h = Math.max(T(), d.heightTiles() * T());
        zoomIndex = 0;
        for (int i = 0; i < ZOOMS.length; i++) if (h * ZOOMS[i] <= Math.max(200, getHeight())) zoomIndex = i;
        viewX = -16 / zoom();
        viewY = -(Math.max(200, getHeight()) / zoom() - h) / 2;
        repaint();
    }

    /** Zooms out so the whole stage fits the view. */
    void fitAll() {
        StageDoc d = editor.doc();
        int w = Math.max(T(), d.widthTiles() * T()), h = Math.max(T(), d.heightTiles() * T());
        zoomIndex = 0;
        for (int i = 0; i < ZOOMS.length; i++) if (w * ZOOMS[i] <= Math.max(200, getWidth() - 24) && h * ZOOMS[i] <= Math.max(200, getHeight() - 24)) zoomIndex = i;
        centreOn(w / 2.0, h / 2.0);
    }

    void setSpace(boolean down) {
        spaceDown = down;
        setCursor(Cursor.getPredefinedCursor(down ? Cursor.MOVE_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    /** The built stage if it is up to date, else the last one (and a new one is being built). */
    Stage built() {
        StageDoc d = editor.doc();
        int v = editor.version();
        if (builtStage == null || builtVersion != v || builtDoc != d) {
            synchronized (this) {
                if (builder == null) {
                    builder = new Thread(() -> {
                        try {
                            while (true) {
                                StageDoc doc = editor.doc();
                                int ver = editor.version();
                                if (builtStage != null && builtVersion == ver && builtDoc == doc) break;
                                Stage s;
                                try {
                                    s = DocBuilder.build(doc);
                                    overlays.flights(s);
                                } catch (RuntimeException e) {
                                    break;
                                }
                                builtStage = s;
                                builtVersion = ver;
                                builtDoc = doc;
                                SwingUtilities.invokeLater(this::repaint);
                            }
                        } finally {
                            synchronized (EditorCanvas.this) {
                                builder = null;
                            }
                        }
                    }, "build");
                    builder.setDaemon(true);
                    builder.start();
                }
            }
        }
        return builtStage;
    }

    /** Builds now (for the tour and tests). */
    Stage builtNow() {
        Stage s = DocBuilder.build(editor.doc());
        overlays.flights(s);
        builtStage = s;
        builtVersion = editor.version();
        builtDoc = editor.doc();
        return s;
    }

    // ------------------------------------------------------------------ mouse

    private int snapped(int v) {
        int s = Math.max(1, editor.snap);
        return Math.round(v / (float) s) * s;
    }

    private void pressed(MouseEvent e) {
        requestFocusInWindow();
        int x = toStageX(e.getX()), y = toStageY(e.getY());
        int tx = Math.floorDiv(x, T()), ty = Math.floorDiv(y, T());
        if (SwingUtilities.isMiddleMouseButton(e) || SwingUtilities.isLeftMouseButton(e) && spaceDown) {
            panFrom = e.getPoint();
            panViewX = viewX;
            panViewY = viewY;
            return;
        }
        if (SwingUtilities.isRightMouseButton(e) && !e.isAltDown()) {
            // right button: erase, as in most level editors (drag to erase along); Alt+right picks
            DocObject o = editor.objectAt(x, y);
            boolean partTool = tool == Tool.OBJECT || tool == Tool.SELECT || tool == Tool.RINGS || tool == Tool.STAMP;
            if (o != null && partTool && !e.isShiftDown() && partMenu != null) {
                // the part's options (Shift+right-click deletes at once, as before)
                if (!editor.picked.contains(o)) editor.picked.clear();
                editor.selectedObject = o;
                onSelect.run();
                repaint();
                partMenu.accept(o, e);
                return;
            }
            if (tool == Tool.POINTS && pointMenu != null) {
                Editor.PathHit h = editor.pathAt(x, y, (int) Math.max(4, 8 / zoom()));
                if (h != null && h.vertex >= 0) {
                    pickedVertex = h;
                    repaint();
                    pointMenu.accept(h, e);
                    return;
                }
            }
            if (o != null && partTool) {
                if (o == editor.selectedObject) editor.selectedObject = null;
                editor.picked.remove(o);
                editor.delete(o);
                status.accept("DELETED " + unleashed.editor.Palettes.name(o));
                onSelect.run();
                changed();
                return;
            }
            editor.history.begin("erase");
            stroke = true;
            rightErase = true;
            apply(tx, ty);
            return;
        }
        if (SwingUtilities.isRightMouseButton(e) || SwingUtilities.isLeftMouseButton(e) && e.isAltDown()) {
            // Alt+click: the eyedropper (the tile or shape under the pointer; with the part tools, the part)
            DocObject o = editor.objectAt(x, y);
            if (tool == Tool.OBJECT || tool == Tool.SELECT || tool == Tool.RINGS) {
                editor.selectedObject = o;
                onSelect.run();
            } else {
                editor.pick(tx, ty);
                onSelect.run();
            }
            repaint();
            return;
        }
        if (SwingUtilities.isLeftMouseButton(e) && grabHandle(e.getX(), e.getY())) {
            repaint();
            return;
        }
        switch (tool) {
            case BRUSH:
            case ERASE:
                editor.history.begin(tool == Tool.BRUSH ? "paint" : "erase");
                stroke = true;
                apply(tx, ty);
                break;
            case FILL:
                int n = editor.fill(tx, ty);
                status.accept("FILLED " + n + " CELLS");
                changed();
                break;
            case SELECT: {
                int[] sel = editor.selection();
                DocObject o = editor.objectAt(x, y);
                if (o != null && e.isShiftDown()) {
                    editor.togglePicked(o);
                    status.accept(editor.picked.size() + " OBJECTS PICKED (ALIGN AND SPREAD IN THE INSPECTOR)");
                    onSelect.run();
                } else if (o != null && (sel == null || !inside(sel, tx, ty))) {
                    editor.picked.clear();
                    startObjectDrag(o, x, y);
                } else if (sel != null && inside(sel, tx, ty)) {
                    movingSelection = true;
                    dragStartTile = new int[] {tx, ty};
                } else {
                    editor.selectedObject = null;
                    editor.picked.clear();
                    dragStartTile = new int[] {tx, ty};
                    editor.select(tx, ty, tx, ty);
                    onSelect.run();
                }
                break;
            }
            case OBJECT: {
                DocObject o = editor.objectAt(x, y);
                if (o != null && e.isShiftDown()) {
                    editor.togglePicked(o);
                    onSelect.run();
                } else if (o != null && tapCycles && o == editor.selectedObject && e.getClickCount() == 1 && !unleashed.editor.PartCycle.options(o).isEmpty()) {
                    // BUILD: a click on the selected part changes it (direction, look, row length ...)
                    status.accept(unleashed.editor.PartCycle.next(editor, o));
                    onSelect.run();
                    changed();
                } else if (o != null) {
                    startObjectDrag(o, x, y);
                } else if (objectBrush != null) {
                    DocObject p = editor.place(objectBrush, x, y);
                    status.accept(p == null ? "OUTSIDE EVERY SECTION" : "PLACED " + objectBrush.name);
                    placed(p);
                    onSelect.run();
                    changed();
                } else {
                    status.accept("CHOOSE AN OBJECT IN THE OBJECTS TAB (OR DRAG ONE IN)");
                }
                break;
            }
            case RINGS:
            case LINE:
            case CURVE:
                dragFrom = new int[] {snapped(x), snapped(y)};
                break;
            case LOOP: {
                int[] floor = floorBelow(x, y);
                if (floor == null) {
                    status.accept("NO FLOOR UNDER THE POINTER: CLICK JUST ABOVE FLAT GROUND");
                    break;
                }
                DocPath p = editor.addPath(PathTools.loop(floor[0], floor[1], loopRadius, Math.max(96, loopRadius * 2)));
                status.accept(p == null ? "OUTSIDE EVERY SECTION" : "LOOP (RADIUS " + loopRadius + ") ADDED: DRAG ITS HANDLES (SIZE ON TOP, PLACE AT THE BOTTOM). ITS ART: USE A LOOP STAMP");
                if (p != null) shaped = Shaped.loop(editor, p, floor[0], floor[1], loopRadius);
                showCollision = true;
                changed();
                break;
            }
            case POINTS: {
                Editor.PathHit h = editor.pathAt(x, y, (int) Math.max(4, 8 / zoom()));
                if (h != null && h.vertex < 0 && (e.getClickCount() >= 2 || e.isControlDown())) {
                    int v = editor.insertVertex(h.section, h.path, h.segment, x, y);
                    h = editor.pathAt(x, y, 2);
                    status.accept("ADDED POINT " + v);
                    changed();
                }
                pickedVertex = h != null && h.vertex >= 0 ? h : null;
                if (pickedVertex != null) {
                    editor.history.begin("move point");
                    dragVertex = pickedVertex;
                    status.accept("POINT " + h.vertex + " OF LINE " + h.path.id + ": DRAG IT, DELETE REMOVES IT, CTRL+CLICK ON A LINE ADDS ONE");
                } else if (h != null) {
                    status.accept("CTRL+CLICK (OR DOUBLE-CLICK) ON THE LINE TO ADD A POINT THERE");
                } else {
                    status.accept("NO LINE HERE (SHOW COLLISION SHOWS THE LINES)");
                }
                break;
            }
            case STAMP:
                if (stampBrush == null) {
                    status.accept("CHOOSE A STAMP IN THE STAMPS TAB");
                    break;
                }
                editor.pasteStamp(stampBrush, tx - stampBrush.cols() / 2, ty - stampBrush.rows() + 1);
                status.accept("STAMPED " + stampBrush.name);
                changed();
                break;
            default:
                break;
        }
        repaint();
    }

    /** The floor under a point: {x, path row y} of the first ground below it on the built stage, or null. */
    int[] floorBelow(int x, int y) {
        Stage s = builtStage != null ? builtStage : builtNow();
        CollisionMap m = s.collision();
        for (int yy = Math.max(1, y); yy < m.height(); yy++) {
            if (m.solid(x, yy, 0) != CollisionMap.EMPTY && m.solid(x, yy - 1, 0) == CollisionMap.EMPTY) return new int[] {x, yy - 1};
        }
        return null;
    }

    private void startObjectDrag(DocObject o, int x, int y) {
        editor.selectedObject = o;
        editor.clearSelection();
        draggingObject = o;
        dragObjX = x;
        dragObjY = y;
        dragDoneX = dragDoneY = 0;
        editor.history.begin("move object");
        onSelect.run();
    }

    private static boolean inside(int[] r, int tx, int ty) {
        return tx >= r[0] && tx <= r[2] && ty >= r[1] && ty <= r[3];
    }

    private void apply(int tx, int ty) {
        boolean ok = tool == Tool.BRUSH && !rightErase ? editor.paint(tx, ty) : editor.erase(tx, ty);
        if (!ok) status.accept("OUTSIDE EVERY SECTION");
        changed();
    }

    private void dragged(MouseEvent e) {
        moved(e);
        if (panFrom != null) {
            viewX = panViewX - (e.getX() - panFrom.x) / zoom();
            viewY = panViewY - (e.getY() - panFrom.y) / zoom();
            repaint();
            return;
        }
        if (reshaping != null) {
            reshaping.drag(handleId, snapped(mouseX), snapped(mouseY));
            status.accept(reshaping.describe());
            repaint();
            return;
        }
        int x = toStageX(e.getX()), y = toStageY(e.getY());
        int tx = Math.floorDiv(x, T()), ty = Math.floorDiv(y, T());
        if (stroke) {
            apply(tx, ty);
        } else if (dragVertex != null) {
            editor.moveVertex(dragVertex.section, dragVertex.path, dragVertex.vertex, snapped(x), snapped(y));
            changed();
        } else if (draggingObject != null) {
            int dx = x - dragObjX - dragDoneX, dy = y - dragObjY - dragDoneY;
            int step = Math.max(1, editor.snap);
            if (Math.abs(dx) >= step || Math.abs(dy) >= step) {
                int mx = dx / step * step, my = dy / step * step;
                editor.move(draggingObject, mx, my);
                dragDoneX += mx;
                dragDoneY += my;
                changed();
            }
        } else if (tool == Tool.SELECT && dragStartTile != null && !movingSelection) {
            editor.select(dragStartTile[0], dragStartTile[1], tx, ty);
            onSelect.run();
        }
        repaint();
    }

    /** The rings a ring drag would place. */
    List<int[]> ringPreview() {
        if (dragFrom == null || mouseX == Integer.MIN_VALUE) return null;
        int x1 = snapped(mouseX), y1 = snapped(mouseY);
        int b = ringShape == RingTool.Shape.ARC ? -Math.max(bow, 8) * (x1 >= dragFrom[0] ? 1 : -1) : 0;
        return RingTool.forDrag(ringShape, dragFrom[0], dragFrom[1], x1, y1, b, ringSpacing);
    }

    DocPath linePreview() {
        if (dragFrom == null || mouseX == Integer.MIN_VALUE) return null;
        int x1 = snapped(mouseX), y1 = snapped(mouseY);
        if (x1 == dragFrom[0] && y1 == dragFrom[1]) return null;
        return tool == Tool.CURVE ? PathTools.curve(dragFrom[0], dragFrom[1], x1, y1, bow) : PathTools.slope(dragFrom[0], dragFrom[1], x1, y1);
    }

    Palettes.ObjectEntry ringEntry() {
        if (objectBrush != null && objectBrush.template.kind == 6) return objectBrush;
        for (Palettes.ObjectEntry e : Palettes.objects()) if (e.name.equals("RING")) return e;
        return objectBrush;
    }

    private void released(MouseEvent e) {
        if (panFrom != null) {
            panFrom = null;
            return;
        }
        if (reshaping != null) {
            Shaped s = reshaping;
            reshaping = null;
            if (shaped != null && shaped.valid()) {
                status.accept(shaped.commit(editor, s) ? "RESHAPED: " + s.describe() + " (CTRL+Z UNDOES IT)" : "OUTSIDE ITS SECTION: UNCHANGED");
                changed();
            }
            repaint();
            return;
        }
        int tx = Math.floorDiv(toStageX(e.getX()), T()), ty = Math.floorDiv(toStageY(e.getY()), T());
        if (stroke) {
            editor.history.end();
            stroke = false;
            rightErase = false;
        }
        if (dragVertex != null) {
            editor.history.end();
            dragVertex = null;
        }
        if (draggingObject != null) {
            editor.history.end();
            draggingObject = null;
            onSelect.run();
        }
        if (dragFrom != null) {
            if (tool == Tool.RINGS) {
                List<int[]> pts = ringPreview();
                Palettes.ObjectEntry ring = ringEntry();
                if (pts != null && ring != null) {
                    int n = editor.placeAll(ring, pts);
                    status.accept("PLACED " + n + " x " + ring.name + " (" + ringShape + ", " + ringSpacing + " PX APART)");
                    changed();
                }
            } else {
                DocPath p = linePreview();
                if (p != null) {
                    DocPath added = editor.addPath(p);
                    status.accept(added == null ? "OUTSIDE EVERY SECTION" : (tool == Tool.CURVE ? "CURVE" : "SLOPE") + " ADDED: DRAG ITS HANDLES TO RESHAPE IT (EDIT POINTS: V)");
                    if (added != null) {
                        int x1 = snapped(mouseX), y1 = snapped(mouseY);
                        shaped = Shaped.line(editor, added, tool == Tool.CURVE, dragFrom[0], dragFrom[1], x1, y1, bow);
                    }
                    showCollision = true;
                    changed();
                }
            }
            dragFrom = null;
        }
        if (movingSelection && dragStartTile != null) {
            int dx = tx - dragStartTile[0], dy = ty - dragStartTile[1];
            if (dx != 0 || dy != 0) {
                editor.moveSelection(dx, dy);
                status.accept("MOVED THE SELECTION");
                changed();
            }
        }
        movingSelection = false;
        dragStartTile = null;
        repaint();
    }

    private void moved(MouseEvent e) {
        mouseX = toStageX(e.getX());
        mouseY = toStageY(e.getY());
        repaint();
    }

    void changed() {
        onChange.run();
        repaint();
    }

    // ------------------------------------------------------------------ handles on the last line drawn

    /** The last slope, curve or loop drawn (its handles reshape it while it is unedited), or null. */
    Shaped shaped;
    /** A handle drag in progress: a copy of {@link #shaped} with the new shape (drawn; applied on release). */
    private Shaped reshaping;
    private int handleId;

    /**
     * A slope, curve or loop drawn with its tool, with what made it, so its handles can make it again:
     * a slope or curve's two ends and a curve's bow, a loop's size (on top) and place (at the bottom).
     * Still the game's path records: a reshape replaces the line's points (one undo step a drag).
     */
    static final class Shaped {
        static final int SLOPE = 0, CURVE = 1, LOOP = 2;
        int kind;
        Section section;
        DocPath path;
        /** The section's origin and the points as made (moved sections or EDIT POINTS drop the handles). */
        private int spx, spy;
        private int[] madeXs, madeYs;
        int x0, y0, x1, y1, bow;
        int cx, floor, radius;

        private static Section sectionOf(Editor ed, DocPath p) {
            for (Section s : ed.doc().sections) if (s.paths.contains(p)) return s;
            return null;
        }

        private Shaped remember(Editor ed, DocPath p) {
            path = p;
            section = sectionOf(ed, p);
            if (section == null) return null;
            spx = section.px();
            spy = section.py();
            madeXs = p.xs.clone();
            madeYs = p.ys.clone();
            return this;
        }

        static Shaped line(Editor ed, DocPath p, boolean curve, int x0, int y0, int x1, int y1, int bow) {
            Shaped s = new Shaped();
            s.kind = curve ? CURVE : SLOPE;
            s.x0 = x0;
            s.y0 = y0;
            s.x1 = x1;
            s.y1 = y1;
            s.bow = bow;
            return s.remember(ed, p);
        }

        static Shaped loop(Editor ed, DocPath p, int cx, int floor, int radius) {
            Shaped s = new Shaped();
            s.kind = LOOP;
            s.cx = cx;
            s.floor = floor;
            s.radius = Math.max(PathTools.MIN_RADIUS, Math.min(PathTools.MAX_RADIUS, radius));
            return s.remember(ed, p);
        }

        Shaped copy() {
            Shaped s = new Shaped();
            s.kind = kind;
            s.section = section;
            s.path = path;
            s.spx = spx;
            s.spy = spy;
            s.madeXs = madeXs;
            s.madeYs = madeYs;
            s.x0 = x0; s.y0 = y0; s.x1 = x1; s.y1 = y1; s.bow = bow;
            s.cx = cx; s.floor = floor; s.radius = radius;
            return s;
        }

        /** Still the line as drawn (not undone, not moved, not edited point by point). */
        boolean valid() {
            return section != null && section.paths.contains(path) && section.px() == spx && section.py() == spy
                    && java.util.Arrays.equals(path.xs, madeXs) && java.util.Arrays.equals(path.ys, madeYs);
        }

        /** The line in stage pixels. */
        DocPath make() {
            switch (kind) {
                case LOOP: return PathTools.loop(cx, floor, radius, Math.max(96, radius * 2));
                case CURVE: return PathTools.curve(x0, y0, x1, y1, bow);
                default: return PathTools.slope(x0, y0, x1, y1);
            }
        }

        /** The curve's normal (up for a left-to-right line) and middle, as PathTools.curve has them. */
        private double[] frame() {
            int ax = x0, ay = y0, bx = x1, by = y1;
            if (bx < ax) { ax = x1; ay = y1; bx = x0; by = y0; }
            double l = Math.max(1, Math.hypot(bx - ax, by - ay));
            return new double[] {(ax + bx) / 2.0, (ay + by) / 2.0, (by - ay) / l, -(bx - ax) / l};
        }

        /** {x, y, id} of each handle (stage px). */
        int[][] handles() {
            if (kind == LOOP) return new int[][] {{cx, floor - 2 * radius, 0}, {cx, floor, 1}};
            if (kind == SLOPE) return new int[][] {{x0, y0, 0}, {x1, y1, 1}};
            double[] f = frame();
            return new int[][] {{x0, y0, 0}, {x1, y1, 1}, {(int) Math.round(f[0] + f[2] * bow), (int) Math.round(f[1] + f[3] * bow), 2}};
        }

        void drag(int id, int x, int y) {
            if (kind == LOOP) {
                if (id == 0) radius = Math.max(PathTools.MIN_RADIUS, Math.min(PathTools.MAX_RADIUS, (floor - y) / 2));
                else cx = x;
                return;
            }
            if (id == 0) { x0 = x; y0 = y; }
            else if (id == 1) { x1 = x; y1 = y; }
            else {
                double[] f = frame();
                bow = (int) Math.max(-400, Math.min(400, Math.round((x - f[0]) * f[2] + (y - f[1]) * f[3])));
            }
        }

        String describe() {
            if (kind == LOOP) return "LOOP RADIUS " + radius;
            double ang = Math.toDegrees(Math.atan2(-(y1 - y0), x1 - x0));
            return (kind == CURVE ? "CURVE, BOW " + bow + ", " : "SLOPE ") + String.format(java.util.Locale.ROOT, "%.0f DEG", ang);
        }

        /** Puts {@code to}'s shape into the line (one undo step). False if it would leave its section. */
        boolean commit(Editor ed, Shaped to) {
            DocPath p = to.make();
            p.shift(-section.px(), -section.py());
            if (p.points() < 2) return false;
            for (int i = 0; i < p.points(); i++) {
                if (p.xs[i] < -section.widthPx() || p.xs[i] > 2 * section.widthPx() || p.ys[i] < -section.heightPx() || p.ys[i] > 2 * section.heightPx()) return false;
            }
            final DocPath line = path;
            final int[] ox = line.xs, oy = line.ys, of = line.segFlags, nx = p.xs, ny = p.ys, nf = p.segFlags;
            final int oFlags = line.flags, nFlags = p.flags;
            ed.history.apply("reshape line", new unleashed.editor.History.Change() {
                @Override public void redo() { line.xs = nx; line.ys = ny; line.segFlags = nf; line.flags = nFlags; }
                @Override public void undo() { line.xs = ox; line.ys = oy; line.segFlags = of; line.flags = oFlags; }
            });
            kind = to.kind;
            x0 = to.x0; y0 = to.y0; x1 = to.x1; y1 = to.y1; bow = to.bow;
            cx = to.cx; floor = to.floor; radius = to.radius;
            madeXs = line.xs.clone();
            madeYs = line.ys.clone();
            return true;
        }
    }

    /** Whether the last line's handles show (its tools and EDIT POINTS). */
    boolean handlesShown() {
        return shaped != null && (tool == Tool.LINE || tool == Tool.CURVE || tool == Tool.LOOP || tool == Tool.POINTS) && shaped.valid();
    }

    /** A press on a handle of the last line: starts reshaping it. */
    private boolean grabHandle(int sx, int sy) {
        if (spaceDown || !handlesShown()) return false;
        for (int[] h : shaped.handles()) {
            if (Math.abs(toScreenX(h[0]) - sx) <= 7 && Math.abs(toScreenY(h[1]) - sy) <= 7) {
                reshaping = shaped.copy();
                handleId = h[2];
                status.accept("RESHAPING: " + reshaping.describe());
                return true;
            }
        }
        return false;
    }

    private void drawHandles(Graphics2D g) {
        if (!handlesShown()) return;
        Shaped s = reshaping != null ? reshaping : shaped;
        Stroke old = g.getStroke();
        if (reshaping != null) {
            DocPath p = s.make();
            g.setColor(new Color(0xF8EA04));
            g.setStroke(new BasicStroke(2));
            for (int i = 0; i + 1 < p.points(); i++) g.drawLine(toScreenX(p.xs[i]), toScreenY(p.ys[i]), toScreenX(p.xs[i + 1]), toScreenY(p.ys[i + 1]));
        }
        g.setStroke(new BasicStroke(1));
        g.setFont(EditorPalettes.pixelFont(8, false));
        for (int[] h : s.handles()) {
            int x = toScreenX(h[0]), y = toScreenY(h[1]);
            boolean round = s.kind == Shaped.CURVE && h[2] == 2 || s.kind == Shaped.LOOP && h[2] == 0;
            g.setColor(new Color(0x020662));
            g.fillRect(x - 6, y - 6, 13, 13);
            g.setColor(round ? new Color(0xF8EA04) : Color.WHITE);
            if (round) {
                // a diamond for the bow and the size, squares for the ends and the place (whole pixels)
                for (int k = 0; k <= 4; k++) g.drawLine(x - 4 + k, y - k, x + 4 - k, y - k);
                for (int k = 1; k <= 4; k++) g.drawLine(x - 4 + k, y + k, x + 4 - k, y + k);
            } else {
                g.fillRect(x - 4, y - 4, 9, 9);
            }
            String l = s.kind == Shaped.LOOP ? (h[2] == 0 ? "SIZE" : "PLACE") : h[2] == 2 ? "BOW" : null;
            if (l != null && zoom() >= 0.5) {
                g.setColor(Color.WHITE);
                g.drawString(l, x + 9, y + 4);
            }
        }
        g.setStroke(old);
    }

    /**
     * ROUND THIS CORNER: the point becomes a short curve between its two lines (cut back up to 32 px
     * each way, five points), keeping the lines' segment flags. Returns what happened, for the status line.
     */
    String roundCorner(Editor.PathHit h) {
        DocPath p = h.path;
        int i = h.vertex, n = p.points();
        if (i <= 0 || i >= n - 1) return "AN END OF A LINE HAS NO CORNER: PICK A POINT IN THE MIDDLE";
        double ax = p.xs[i - 1], ay = p.ys[i - 1], bx = p.xs[i], by = p.ys[i], cx = p.xs[i + 1], cy = p.ys[i + 1];
        double lab = Math.hypot(ax - bx, ay - by), lbc = Math.hypot(cx - bx, cy - by);
        double d = Math.min(32, Math.min(lab, lbc) / 2);
        if (d < 4) return "THE CORNER IS TOO TIGHT TO ROUND";
        double p1x = bx + (ax - bx) / lab * d, p1y = by + (ay - by) / lab * d, p2x = bx + (cx - bx) / lbc * d, p2y = by + (cy - by) / lbc * d;
        final int k = 5;
        int[] xs = new int[n + k - 1], ys = new int[n + k - 1], f = new int[n + k - 2];
        int j = 0;
        for (int q = 0; q < i; q++) { xs[j] = p.xs[q]; ys[j] = p.ys[q]; j++; }
        for (int q = 0; q < k; q++) {
            double t = q / (double) (k - 1), u = 1 - t;
            xs[j] = (int) Math.round(u * u * p1x + 2 * u * t * bx + t * t * p2x);
            ys[j] = (int) Math.round(u * u * p1y + 2 * u * t * by + t * t * p2y);
            j++;
        }
        for (int q = i + 1; q < n; q++) { xs[j] = p.xs[q]; ys[j] = p.ys[q]; j++; }
        int[] of = p.segFlags;
        for (int q = 0; q < f.length; q++) {
            // before the curve: as they were; the curve's first half: the line coming in, the rest: the line going out
            int src = q < i ? q : q < i + (k - 1) / 2 ? i - 1 : q - (k - 2);
            f[q] = of.length == 0 ? 0 : of[Math.max(0, Math.min(of.length - 1, src))];
        }
        final DocPath line = p;
        final int[] ox = p.xs, oy = p.ys, nf = f;
        final int[] nx = xs, ny = ys;
        editor.history.apply("round a corner", new unleashed.editor.History.Change() {
            @Override public void redo() { line.xs = nx; line.ys = ny; line.segFlags = nf; }
            @Override public void undo() { line.xs = ox; line.ys = oy; line.segFlags = of; }
        });
        pickedVertex = null;
        changed();
        return "ROUNDED THE CORNER (" + (k - 1) + " MORE POINTS ON LINE " + p.id + ")";
    }

    // ------------------------------------------------------------------ the part under the pointer, before placing

    private final Map<String, Object[]> ghosts = new HashMap<>();

    /**
     * The chosen part where a click would put it, before placing: its picture with every other pixel left
     * out (a checker, so the stage shows through in whole pixels; no see-through blending).
     */
    private void drawGhost(Graphics2D g) {
        if (objectBrush == null || mouseX == Integer.MIN_VALUE || draggingObject != null || spaceDown || panFrom != null) return;
        if (editor.objectAt(mouseX, mouseY) != null) return; // a click there picks that part instead
        String key = unleashed.advance.stage.GameVariant.current() + "/" + unleashed.editor.StyleSwitch.style() + "/" + objectBrush.name;
        Object[] gh = ghosts.get(key);
        if (gh == null) {
            DocObject t = objectBrush.template;
            int[] b = Art.drawnBounds(t); // the picture's box in the chosen style (the 240x320 sprites are bigger)
            int w = Math.max(1, b[2] - b[0] + 1), h = Math.max(1, b[3] - b[1] + 1);
            BufferedImage img = null;
            if (Art.look(t) != null && w <= 300 && h <= 300) {
                img = EditorPalettes.draw(w, h, gg -> Art.paintObjectStyled(gg, t, -b[0], -b[1]));
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (((x + y) & 1) != 0) img.setRGB(x, y, 0);
            }
            gh = new Object[] {img, b};
            if (ghosts.size() > 200) ghosts.clear();
            ghosts.put(key, gh);
        }
        if (gh[0] == null) return;
        BufferedImage img = (BufferedImage) gh[0];
        int[] b = (int[]) gh[1];
        int x = snapped(mouseX), y = snapped(mouseY);
        int sx = toScreenX(x + b[0]), sy = toScreenY(y + b[1]);
        g.drawImage(img, sx, sy, (int) Math.round(img.getWidth() * zoom()), (int) Math.round(img.getHeight() * zoom()), null);
    }

    // ------------------------------------------------------------------ nudging parts with the keys

    /** Arrows with parts picked (or one selected): move them 1 px, Shift 8 px, Ctrl a tile (one undo step each). */
    boolean nudge(KeyEvent e) {
        int dx = 0, dy = 0;
        switch (e.getKeyCode()) {
            case KeyEvent.VK_LEFT: dx = -1; break;
            case KeyEvent.VK_RIGHT: dx = 1; break;
            case KeyEvent.VK_UP: dy = -1; break;
            case KeyEvent.VK_DOWN: dy = 1; break;
            default: return false;
        }
        List<DocObject> parts = new ArrayList<>();
        for (DocObject o : editor.picked) if (editor.sectionOf(o) != null) parts.add(o);
        if (parts.isEmpty() && editor.selectedObject != null && editor.sectionOf(editor.selectedObject) != null) parts.add(editor.selectedObject);
        if (parts.isEmpty()) return false;
        int step = e.isControlDown() ? T() : e.isShiftDown() ? 8 : 1;
        int keep = editor.snap;
        editor.snap = 1; // a nudge moves by its own step, whatever SNAP 8 says
        try {
            // positions stay within the records' 16 bits
            for (DocObject o : parts) {
                int[] p = editor.stagePos(o);
                long nx = (long) p[0] + dx * step, ny = (long) p[1] + dy * step;
                if (nx < 0 || ny < 0 || nx > Short.MAX_VALUE || ny > Short.MAX_VALUE) {
                    status.accept("CAN'T NUDGE PAST THE STAGE'S EDGE");
                    return true;
                }
            }
            editor.moveAll(parts, dx * step, dy * step);
        } finally {
            editor.snap = keep;
        }
        status.accept("NUDGED " + (parts.size() == 1 ? Palettes.name(parts.get(0)) : parts.size() + " PARTS") + " " + step + " PX"
                + " (SHIFT 8 PX, CTRL A TILE; ESC: THE ARROWS PAN AGAIN)");
        changed();
        onSelect.run();
        return true;
    }

    // ------------------------------------------------------------------ drawing

    private BufferedImage image(int view, int cx, int cy, Stage b) {
        int[] px = renderer.piece(editor.doc(), view, cx, cy, b);
        if (px == null) return null;
        long key = ((long) view << 56) ^ ((long) (cy & 0xFFFFFF) << 28) ^ (cx & 0xFFFFFFF);
        Object[] e = images.get(key);
        if (e != null && e[0] == px) return (BufferedImage) e[1];
        BufferedImage img = new BufferedImage(ChunkRenderer.SIZE, ChunkRenderer.SIZE, BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, ChunkRenderer.SIZE, ChunkRenderer.SIZE, px, 0, ChunkRenderer.SIZE);
        if (images.size() > 1500) images.clear();
        images.put(key, new Object[] {px, img});
        return img;
    }

    // ------------------------------------------------------------------ the backdrop (F-ED5)

    private unleashed.editor.Backdrop backdrop;
    private BufferedImage backdropImage;
    private long backdropKey;
    private StageDoc backdropDoc;

    /**
     * The stage's background once behind the whole view, as the game scrolls it (F-ED5: drawn into each
     * 128 px piece it repeated in slabs), in either style: the rules are Backdrop's (the 176x220 layer
     * repeated 1:1, the 240x320 layer at its rate from that build's camera centred on the view, as the game's
     * widescreen draws it). Nearest only, clipped to the stage.
     */
    private void drawBackdrop(Graphics2D g, int sw, int sh) {
        StageDoc doc = editor.doc();
        if (!renderer.backdropShown(doc)) return;
        long key = unleashed.editor.Backdrop.key(doc);
        if (backdropDoc != doc || key != backdropKey) {
            backdrop = unleashed.editor.Backdrop.of(doc);
            backdropImage = null;
            if (backdrop != null) {
                backdropImage = new BufferedImage(backdrop.width, backdrop.height, BufferedImage.TYPE_INT_ARGB);
                backdropImage.setRGB(0, 0, backdrop.width, backdrop.height, backdrop.px, 0, backdrop.width);
            }
            backdropKey = key;
            backdropDoc = doc;
        }
        if (backdropImage == null) return;
        int w = getWidth(), h = getHeight();
        int l = Math.max(0, toScreenX(0)), t = Math.max(0, toScreenY(0)), r = Math.min(w, toScreenX(sw)), b = Math.min(h, toScreenY(sh));
        if (l >= r || t >= b) return;
        java.awt.Shape keep = g.getClip();
        g.clipRect(l, t, r - l, b - t);
        int camX = (int) Math.floor(viewX), camY = (int) Math.floor(viewY);
        int[] at = backdrop.place(camX, camY, (int) Math.round(w / zoom()), (int) Math.round(h / zoom()));
        // past a layer that isn't repeated (the 240x320 build's, down): the colour its edge mostly has (the game
        // never shows past it; a carried edge row looked like streaks)
        int bw = backdrop.width, bh = backdrop.height;
        int[][] xs = segments(at[0], bw, backdrop.wrapX, toStageX(l), toStageX(r) + 1);
        if (backdrop.repeatRows) {
            // BACKGROUND SCROLL: PARALLAX: above the picture its top row goes on, below it its bottom row (one
            // row stretched, nearest: the same pixels as the game's repeated rows)
            int top = toScreenY(at[1]), bottom = toScreenY(at[1] + bh);
            for (int[] x : xs) {
                if (top > t) g.drawImage(backdropImage, toScreenX(x[0]), t, toScreenX(x[1]), top, x[2], 0, x[3], 1, null);
                if (bottom < b) g.drawImage(backdropImage, toScreenX(x[0]), bottom, toScreenX(x[1]), b, x[2], bh - 1, x[3], bh, null);
            }
        } else if (!backdrop.wrapY) {
            fill(g, backdrop.fillBelow, l, toScreenY(at[1] + bh), r, b);
            fill(g, backdrop.fillAbove, l, t, r, toScreenY(at[1]));
        }
        if (!backdrop.wrapX) {
            fill(g, backdrop.fillLeft, l, t, toScreenX(at[0]), b);
            fill(g, backdrop.fillRight, toScreenX(at[0] + bw), t, r, b);
        }
        int[][] ys = segments(at[1], bh, backdrop.wrapY, toStageY(t), toStageY(b) + 1);
        for (int[] y : ys) {
            for (int[] x : xs) {
                g.drawImage(backdropImage, toScreenX(x[0]), toScreenY(y[0]), toScreenX(x[1]), toScreenY(y[1]), x[2], y[2], x[3], y[3], null);
            }
        }
        g.setClip(keep);
    }

    private static void fill(Graphics2D g, int argb, int x0, int y0, int x1, int y1) {
        if (x1 <= x0 || y1 <= y0) return;
        g.setColor(new Color(argb, false));
        g.fillRect(x0, y0, x1 - x0, y1 - y0);
    }

    /**
     * Pieces of one axis covering stage [from, to): {stage start, stage end, source start, source end}. A
     * repeated layer: whole copies from {@code at}; else the layer once.
     */
    private static int[][] segments(int at, int size, boolean wrap, int from, int to) {
        java.util.List<int[]> out = new java.util.ArrayList<int[]>();
        if (wrap) {
            for (int p = at + Math.floorDiv(from - at, size) * size; p < to; p += size) out.add(new int[] {p, p + size, 0, size});
        } else {
            out.add(new int[] {at, at + size, 0, size});
        }
        return out.toArray(new int[0][]);
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        paintView((Graphics2D) g0);
    }

    // ------------------------------------------------------------------ STYLE's change-over (unleashed.editor.StyleSweep)

    /** The stage's picture (background, tiles, parts) as it was before the switch, canvas-sized; drawn where the front hasn't been. */
    private BufferedImage sweepOld;
    /** True while {@link #paintView} draws only the picture, into {@link #sweepOld}. */
    private boolean sweepKeeping;
    /** Where the front was in the last paint (canvas x), or MIN_VALUE when no sweep ran (tests). */
    int lastSweepFront = Integer.MIN_VALUE;
    /** The change-over's clock (ms; tests set their own). */
    java.util.function.LongSupplier clock = System::currentTimeMillis;

    /** Keeps the stage's picture as it is now (the old style), before the switch. */
    void keepOldPicture() {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) {
            sweepOld = null;
            return;
        }
        if (sweepOld == null || sweepOld.getWidth() != w || sweepOld.getHeight() != h) sweepOld = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sweepOld.createGraphics();
        try {
            g.setColor(getBackground()); // paintComponent's own ground under a see-through sky
            g.fillRect(0, 0, w, h);
            sweepKeeping = true;
            paintView(g);
        } finally {
            sweepKeeping = false;
            g.dispose();
        }
    }

    /**
     * Makes the new style's pictures of the view (the pieces and the backdrop), then starts sweep {@code n}: the
     * front never waits on a picture. Returns true if it started (then the host plays the chime); false if input
     * ended it meanwhile or another switch replaced it.
     */
    boolean prepareSweep(int n) {
        if (!sweep.preparing() || sweep.serial() != n) return false;
        StageDoc doc = editor.doc();
        int c = ChunkRenderer.SIZE, w = getWidth(), h = getHeight();
        double z = zoom();
        int sw = doc.widthTiles() * T(), sh = doc.heightTiles() * T();
        int cx0 = (int) Math.floor(viewX / c), cx1 = (int) Math.floor((viewX + w / z) / c);
        int cy0 = (int) Math.floor(viewY / c), cy1 = (int) Math.floor((viewY + h / z) / c);
        for (int cy = Math.max(0, cy0); cy <= cy1 && cy * c < sh; cy++) {
            for (int cx = Math.max(0, cx0); cx <= cx1 && cx * c < sw; cx++) image(ChunkRenderer.PICTURE, cx, cy, null);
        }
        Graphics2D g = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB).createGraphics();
        drawBackdrop(g, sw, sh);
        g.dispose();
        boolean started = sweep.ready(n, clock.getAsLong());
        repaint();
        return started;
    }

    /** Any input: the change-over ends at once (the input itself goes on as always). */
    void endSweep() {
        if (sweep.finish()) repaint();
    }

    /** The sweep's front on the canvas (x px, on a tile's edge): the new style left of it, the old one from it on. */
    private int sweepFront(long now) {
        return toScreenX(sweep.front(now, toStageX(0), toStageX(getWidth()) + 1, T()));
    }

    /** The old picture over the part of piece {x, y, x2, y2} (canvas px) right of the front. */
    private void drawSweepOld(Graphics2D g, int x, int y, int x2, int y2, int front) {
        if (x2 <= front) return;
        int l = Math.max(x, front);
        g.drawImage(sweepOld, l, y, x2, y2, l, y, x2, y2, null);
    }

    /** The front's edge and sparkles: our own pixel shapes, each art pixel a whole k x k square. */
    private void drawSweepEdge(Graphics2D g, int front, long now) {
        StageDoc doc = editor.doc();
        int sw = doc.widthTiles() * T(), sh = doc.heightTiles() * T();
        if (front <= toScreenX(0) || front >= toScreenX(sw)) return;
        int k = Math.max(2, Math.min(4, (int) Math.round(zoom())));
        int top = Math.max(0, toScreenY(0)), bottom = Math.min(getHeight(), toScreenY(sh));
        if (bottom <= top) return;
        int[] edge = unleashed.editor.StyleSweep.EDGE;
        for (int i = 0; i < edge.length; i++) {
            g.setColor(new Color(edge[i], true));
            g.fillRect(front + (i - unleashed.editor.StyleSweep.EDGE_LEFT) * k, top, k, bottom - top);
        }
        int col = unleashed.editor.StyleSweep.column(sweep.front(now, toStageX(0), toStageX(getWidth()) + 1, T()), T());
        int n = unleashed.editor.StyleSweep.SPARK;
        for (int[] sp : unleashed.editor.StyleSweep.sparkles(col, (bottom - top) / k)) {
            int[] px = unleashed.editor.StyleSweep.spark(sp[2]);
            int x0 = front + sp[0] * k, y0 = top + sp[1] * k;
            for (int y = 0; y < n; y++) {
                for (int x = 0; x < n; x++) {
                    if (px[x + y * n] == 0) continue;
                    g.setColor(new Color(px[x + y * n], true));
                    g.fillRect(x0 + x * k, y0 + y * k, k, k);
                }
            }
        }
    }

    private void paintView(Graphics2D g) {
        // whole pixels only: every scaled picture is drawn nearest-neighbour, never smoothed
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_SPEED);
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        StageDoc doc = editor.doc();
        double z = zoom();
        int w = getWidth(), h = getHeight();
        int c = ChunkRenderer.SIZE;
        int cx0 = (int) Math.floor(viewX / c), cx1 = (int) Math.floor((viewX + w / z) / c);
        int cy0 = (int) Math.floor(viewY / c), cy1 = (int) Math.floor((viewY + h / z) / c);
        int sw = doc.widthTiles() * T(), sh = doc.heightTiles() * T();
        Stage b = showLayers || showBehaviour ? built() : null;
        drawBackdrop(g, sw, sh);
        Composite plain = g.getComposite(), faint = AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0.1f, Math.min(1, overlayAlpha)));
        // STYLE's change-over: right of the front the old picture (a piece wholly there isn't even made yet)
        long now = clock.getAsLong();
        boolean sweeping = !sweepKeeping && sweep.active(now);
        if (sweeping && (sweepOld == null || sweepOld.getWidth() != w || sweepOld.getHeight() != h)) {
            sweeping = false; // the window changed size: the kept picture doesn't fit, the new style at once
            sweep.finish();
        }
        int front = sweeping ? sweepFront(now) : 0;
        if (!sweepKeeping) lastSweepFront = sweeping && !sweep.preparing() ? front : Integer.MIN_VALUE;
        for (int cy = Math.max(0, cy0); cy <= cy1 && cy * c < sh; cy++) {
            for (int cx = Math.max(0, cx0); cx <= cx1 && cx * c < sw; cx++) {
                int x = toScreenX(cx * c), y = toScreenY(cy * c), x2 = toScreenX((cx + 1) * c), y2 = toScreenY((cy + 1) * c);
                if (!sweeping || x < front) g.drawImage(image(ChunkRenderer.PICTURE, cx, cy, null), x, y, x2 - x, y2 - y, null);
                if (sweeping) drawSweepOld(g, x, y, x2, y2, front);
                if (sweepKeeping) continue;
                g.setComposite(faint);
                if (showCollision) g.drawImage(image(ChunkRenderer.COLLISION, cx, cy, null), x, y, x2 - x, y2 - y, null);
                if (showLayers && b != null) {
                    BufferedImage l = image(ChunkRenderer.LAYERS, cx, cy, b);
                    if (l != null) g.drawImage(l, x, y, x2 - x, y2 - y, null);
                }
                g.setComposite(plain);
            }
        }
        if (sweepKeeping) return; // the old picture only
        if (showGrid && z >= 2) {
            g.setColor(new Color(255, 255, 255, 28));
            for (Section s : doc.sections) {
                for (int tx = 0; tx <= s.cols; tx++) {
                    int x = toScreenX(s.px() + tx * T());
                    if (x >= 0 && x <= w) g.drawLine(x, toScreenY(s.py()), x, toScreenY(s.py() + s.heightPx()));
                }
                for (int ty = 0; ty <= s.rows; ty++) {
                    int y = toScreenY(s.py() + ty * T());
                    if (y >= 0 && y <= h) g.drawLine(toScreenX(s.px()), y, toScreenX(s.px() + s.widthPx()), y);
                }
            }
        }
        if (showCollision || tool == Tool.POINTS || tool == Tool.LINE || tool == Tool.CURVE || tool == Tool.LOOP) drawPaths(g, doc);
        if (showRegions || showBehaviour) drawMarks(g, doc, b);
        if (gates != null) drawGates(g);
        if (angles != null) drawAngles(g, doc);
        if (flash != null) drawFlash(g);
        if (popObj != null) drawPop(g);
        drawSelected(g);
        if (showTrail) drawTrail(g);
        drawSections(g, doc);
        drawSelection(g);
        drawHandles(g);
        drawBrush(g);
        if (showRuler) drawRulers(g);
        if (sweeping && !sweep.preparing()) {
            drawSweepEdge(g, front, now);
            repaint(12);
        }
    }

    private static final Color[] PATH_COLOURS = {Color.WHITE, new Color(0xFFE040), new Color(0xFF9030), new Color(0x40E0FF), new Color(0xB0B0B0)};

    private void drawPaths(Graphics2D g, StageDoc doc) {
        Stroke old = g.getStroke();
        g.setStroke(new BasicStroke(2));
        boolean points = tool == Tool.POINTS;
        for (Section s : doc.sections) {
            for (DocPath p : s.paths) {
                for (int i = 0; i + 1 < p.points(); i++) {
                    int f = (p.flags & 0x8000) != 0 ? p.segFlags[i] : 0;
                    int col = (p.flags & 0x4000) != 0 ? 4 : (p.flags & 0x1000) != 0 ? 3 : (f & 0x200) != 0 ? 1 : (f & 0x100) != 0 && (f & 0x8000) == 0 ? 2 : 0;
                    g.setColor(PATH_COLOURS[col]);
                    g.drawLine(toScreenX(s.px() + p.xs[i]), toScreenY(s.py() + p.ys[i]), toScreenX(s.px() + p.xs[i + 1]), toScreenY(s.py() + p.ys[i + 1]));
                }
                int r = points ? 4 : 2;
                for (int i = 0; i < p.points(); i++) {
                    if (!points && i > 0) break;
                    boolean sel = pickedVertex != null && pickedVertex.path == p && pickedVertex.vertex == i;
                    g.setColor(sel ? new Color(0xF8EA04) : Color.WHITE);
                    int x = toScreenX(s.px() + p.xs[i]), y = toScreenY(s.py() + p.ys[i]);
                    g.fillRect(x - r, y - r, 2 * r + 1, 2 * r + 1);
                    if (points) {
                        g.setColor(new Color(0x020662));
                        g.drawRect(x - r, y - r, 2 * r + 1, 2 * r + 1);
                    }
                }
            }
        }
        g.setStroke(old);
    }

    private void drawGates(Graphics2D g) {
        g.setFont(EditorPalettes.pixelFont(16, true));
        for (unleashed.editor.Overlays.Mark m : gates) {
            g.setColor(new Color(m.argb, true));
            if (m.type == unleashed.editor.Overlays.Mark.RECT) {
                int x = toScreenX(m.pts[0]), y = toScreenY(m.pts[1]), x2 = toScreenX(m.pts[2]), y2 = toScreenY(m.pts[3]);
                g.drawRect(x, y, x2 - x, y2 - y);
                g.drawRect(x + 1, y + 1, x2 - x - 2, y2 - y - 2);
                if (m.label != null) g.drawString(m.label, x + 3, y + 13);
            } else {
                for (int i = 0; i + 3 < m.pts.length; i += 2) g.drawLine(toScreenX(m.pts[i]), toScreenY(m.pts[i + 1]), toScreenX(m.pts[i + 2]), toScreenY(m.pts[i + 3]));
            }
        }
    }

    /** The ground angle of every cell in view (SonLVL / RetroED style): a tick along the surface and the degrees. */
    private void drawAngles(Graphics2D g, StageDoc doc) {
        int t = doc.tile;
        int[] box = {(int) viewX, (int) viewY, (int) (viewX + getWidth() / zoom()), (int) (viewY + getHeight() / zoom())};
        g.setFont(EditorPalettes.pixelFont(8, false));
        for (int[] a : unleashed.editor.EditorViews.angles(angles, angleLayer, t, box)) {
            int cx = toScreenX(a[0] * t + t / 2), cy = toScreenY(a[1] * t + t / 2);
            double r = Math.toRadians(a[2]), len = t * zoom() / 2;
            g.setColor(a[2] == 0 ? new Color(0x50FFA0) : Math.abs(a[2]) <= 45 ? new Color(0xF8EA04) : new Color(0xFF6040));
            g.drawLine((int) (cx - Math.cos(r) * len), (int) (cy + Math.sin(r) * len), (int) (cx + Math.cos(r) * len), (int) (cy - Math.sin(r) * len));
            if (zoom() >= 2 && a[2] != 0) g.drawString(a[2] + "\u00b0", cx - 8, cy - 3);
        }
    }

    /** PLACE FEEL: the part just put down, squashed for a moment (nearest-neighbour steps), over the picture. */
    private void drawPop(Graphics2D g) {
        int[] sq = unleashed.editor.PlaceFeel.squash(System.currentTimeMillis() - popAt);
        Section s = editor.sectionOf(popObj);
        if (sq == null || s == null) {
            popObj = null;
            return;
        }
        int[] b = Art.drawnBounds(popObj);
        int w = Math.max(1, b[2] - b[0] + 1), h = Math.max(1, b[3] - b[1] + 1);
        if (w > 300 || h > 300) {
            popObj = null;
            return;
        }
        java.awt.image.BufferedImage src = EditorPalettes.draw(w, h, gg -> Art.paintObjectStyled(gg, popObj, -b[0], -b[1]));
        int[] px = src.getRGB(0, 0, w, h, null, 0, w), size = new int[2];
        int[] out = unleashed.editor.PlaceFeel.squashed(px, w, h, sq, size);
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size[0], size[1], java.awt.image.BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, size[0], size[1], out, 0, size[0]);
        int baseX = s.px() + popObj.x, baseY = s.py() + popObj.y;
        // anchored at the part's bottom middle; the stage behind it is covered by the picture's own pixels only
        int x0 = toScreenX(baseX + (b[0] + b[2]) / 2.0 - size[0] / 2.0), y0 = toScreenY(baseY + b[3] - size[1] + 1);
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(img, x0, y0, (int) Math.round(size[0] * zoom()), (int) Math.round(size[1] * zoom()), null);
        repaint(30);
    }

    /** What the last undo / redo changed, flashing; and the mascot (TOCK) in the corner. */
    private void drawFlash(Graphics2D g) {
        long now = System.currentTimeMillis();
        if (!flash.showing(now)) return;
        float f = flash.flash(now);
        g.setColor(new Color(255, 255, 255, (int) (160 * f)));
        for (int[] r : flash.rects) {
            int x = toScreenX(r[0]), y = toScreenY(r[1]), x2 = toScreenX(r[2]), y2 = toScreenY(r[3]);
            g.fillRect(x, y, Math.max(2, x2 - x), Math.max(2, y2 - y));
        }
        int[] px = unleashed.editor.Mascot.frame(flash.direction, now - flash.at);
        int s = unleashed.editor.Mascot.SIZE, k = unleashed.editor.Mascot.scaleFor(64);
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(s, s, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        img.setRGB(0, 0, s, s, px, 0, s);
        // whole-number scale, nearest (drawImage of a TYPE_INT_ARGB image without interpolation hints)
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(img, getWidth() - s * k - 12, getHeight() - s * k - 12, s * k, s * k, null);
        // F-ED9: the caption ends at the canvas's right edge (it started at TOCK's left and ran off)
        String cap = flash.caption(editor);
        int cw = g.getFontMetrics().stringWidth(cap);
        int cx = Math.max(4, getWidth() - 12 - cw), cy = getHeight() - s * k - 16;
        g.setColor(new Color(0x10, 0x20, 0x58, 200));
        g.fillRect(cx - 4, cy - g.getFontMetrics().getAscent() - 2, cw + 8, g.getFontMetrics().getHeight() + 2);
        g.setColor(Color.WHITE);
        g.drawString(cap, cx, cy);
        repaint(40);
    }

    private void drawMarks(Graphics2D g, StageDoc doc, Stage b) {
        overlays.enemies = overlays.platforms = overlays.arcs = showBehaviour;
        overlays.switches = showBehaviour || showLayers;
        overlays.regions = showRegions;
        g.setFont(EditorPalettes.pixelFont(8, false));
        Stroke old = g.getStroke();
        Stroke dash = new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] {5, 4}, 0), solid = new BasicStroke(1.5f);
        int l = (int) viewX - 200, r = (int) (viewX + getWidth() / zoom()) + 200, t = (int) viewY - 200, bt = (int) (viewY + getHeight() / zoom()) + 200;
        for (Overlays.Mark m : overlays.all(doc, b)) {
            int[] bd = m.bounds();
            if (bd[2] < l || bd[0] > r || bd[3] < t || bd[1] > bt) continue;
            Color col = new Color(m.argb, true);
            g.setStroke(m.dashed ? dash : solid);
            if (m.type == Overlays.Mark.RECT) {
                int x = toScreenX(m.pts[0]), y = toScreenY(m.pts[1]), x2 = toScreenX(m.pts[2]), y2 = toScreenY(m.pts[3]);
                g.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 34));
                g.fillRect(x, y, x2 - x, y2 - y);
                g.setColor(col);
                g.drawRect(x, y, x2 - x, y2 - y);
                if (m.label != null && zoom() >= 0.5) g.drawString(m.label, x + 2, y + 11);
            } else if (m.type == Overlays.Mark.LINE) {
                g.setColor(col);
                for (int i = 0; i + 3 < m.pts.length; i += 2) {
                    g.drawLine(toScreenX(m.pts[i]), toScreenY(m.pts[i + 1]), toScreenX(m.pts[i + 2]), toScreenY(m.pts[i + 3]));
                }
                if (m.label != null && zoom() >= 1) g.drawString(m.label, toScreenX(m.pts[m.pts.length - 2]) + 3, toScreenY(m.pts[m.pts.length - 1]) - 3);
            } else {
                g.setColor(col);
                g.fillOval(toScreenX(m.pts[0]) - 3, toScreenY(m.pts[1]) - 3, 7, 7);
            }
        }
        g.setStroke(old);
        // objects without a picture
        for (Section s : doc.sections) {
            for (DocObject o : s.objects) {
                if (o.region() == null && Art.look(o) == null) {
                    int x = toScreenX(s.px() + o.x), y = toScreenY(s.py() + o.y);
                    g.setColor(new Color(0xFF60A0));
                    g.drawRect(x - 4, y - 8, 8, 8);
                }
            }
        }
    }

    private void drawSelected(Graphics2D g) {
        List<DocObject> sel = new ArrayList<>(editor.picked);
        if (editor.selectedObject != null && !sel.contains(editor.selectedObject)) sel.add(editor.selectedObject);
        for (DocObject o : sel) {
            Section ss = editor.sectionOf(o);
            if (ss == null) continue;
            int[] b = Art.drawnBounds(o);
            int x = toScreenX(ss.px() + o.x + b[0]), y = toScreenY(ss.py() + o.y + b[1]);
            int x2 = toScreenX(ss.px() + o.x + b[2] + 1), y2 = toScreenY(ss.py() + o.y + b[3] + 1);
            g.setColor(editor.picked.contains(o) ? new Color(0x50FFA0) : new Color(0xF8EA04));
            g.setStroke(new BasicStroke(2));
            g.drawRect(x - 2, y - 2, x2 - x + 4, y2 - y + 4);
            g.setStroke(new BasicStroke(1));
            int bx = toScreenX(ss.px() + o.x), by = toScreenY(ss.py() + o.y);
            g.fillOval(bx - 3, by - 3, 7, 7);
        }
    }

    /** The trail's colours: an opaque cyan with a dark 1 px outline, so it reads on a light sky too. */
    /** Two trail points farther apart than this (px, either way) aren't joined (a jump the file didn't mark). */
    static final int TRAIL_JUMP = 256;
    static final Color TRAIL = new Color(0x30FFFF), TRAIL_EDGE = new Color(0x020662), DEATH = new Color(0xFF3030);

    private void drawTrail(Graphics2D g) {
        if (trail.isEmpty()) return;
        // whole pixels, no blending: the dark edge (2 px wider) first, then the cyan on it
        for (int pass = 0; pass < 2; pass++) {
            g.setColor(pass == 0 ? TRAIL_EDGE : TRAIL);
            g.setStroke(new BasicStroke(pass == 0 ? 4 : 2, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
            int[] prev = null;
            for (int[] p : trail) {
                // the file marks a death's jump with a break (null); the distance is only a guard: at full speed
                // the points (every TestPlayTrailFile.FRAME_STEP frames) are 90 px and more apart
                if (p != null && prev != null && Math.abs(p[0] - prev[0]) < TRAIL_JUMP && Math.abs(p[1] - prev[1]) < TRAIL_JUMP) {
                    g.drawLine(toScreenX(prev[0]), toScreenY(prev[1] - 12), toScreenX(p[0]), toScreenY(p[1] - 12));
                }
                prev = p;
            }
            g.setColor(pass == 0 ? TRAIL_EDGE : DEATH);
            g.setStroke(new BasicStroke(pass == 0 ? 4 : 2, BasicStroke.CAP_SQUARE, BasicStroke.JOIN_MITER));
            for (int[] d : deaths) {
                int x = toScreenX(d[0]), y = toScreenY(d[1] - 12);
                g.drawLine(x - 5, y - 5, x + 5, y + 5);
                g.drawLine(x - 5, y + 5, x + 5, y - 5);
            }
        }
        g.setStroke(new BasicStroke(1));
    }

    private void drawSections(Graphics2D g, StageDoc doc) {
        g.setFont(EditorPalettes.pixelFont(16, true));
        for (int i = 0; i < doc.sections.size(); i++) {
            Section s = doc.sections.get(i);
            int x = toScreenX(s.px()), y = toScreenY(s.py()), x2 = toScreenX(s.px() + s.widthPx()), y2 = toScreenY(s.py() + s.heightPx());
            g.setColor(new Color(0x03A1FB));
            g.setStroke(new BasicStroke(2));
            g.drawRect(x, y, x2 - x, y2 - y);
            g.setStroke(new BasicStroke(1));
            String label = (i + 1) + " " + s.name;
            int lw = g.getFontMetrics().stringWidth(label) + 10;
            g.setColor(new Color(0x020662));
            g.fillRect(x, y - 18, lw, 18);
            g.setColor(new Color(0xFDF24C));
            g.drawString(label, x + 5, y - 5);
        }
    }

    private void drawSelection(Graphics2D g) {
        int[] r = editor.selection();
        if (r == null) return;
        int x = toScreenX(r[0] * T()), y = toScreenY(r[1] * T()), x2 = toScreenX((r[2] + 1) * T()), y2 = toScreenY((r[3] + 1) * T());
        g.setColor(new Color(255, 255, 255, 40));
        g.fillRect(x, y, x2 - x, y2 - y);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] {6, 4}, 0));
        g.drawRect(x, y, x2 - x, y2 - y);
        g.setStroke(new BasicStroke(1));
        g.setFont(EditorPalettes.pixelFont(8, false));
        g.drawString((r[2] - r[0] + 1) * T() + " x " + (r[3] - r[1] + 1) * T() + " PX", x + 3, y2 + 12);
    }

    private void drawBrush(Graphics2D g) {
        if (mouseX == Integer.MIN_VALUE || tool == Tool.SELECT) return;
        int tx = Math.floorDiv(mouseX, T()), ty = Math.floorDiv(mouseY, T());
        int x = toScreenX(tx * T()), y = toScreenY(ty * T()), s = (int) Math.round(T() * zoom());
        Color yellow = new Color(0xF8EA04);
        switch (tool) {
            case OBJECT:
            case POINTS: {
                if (tool == Tool.OBJECT) drawGhost(g);
                g.setColor(yellow);
                int sx = toScreenX(mouseX), sy = toScreenY(mouseY);
                g.drawLine(sx - 6, sy, sx + 6, sy);
                g.drawLine(sx, sy - 6, sx, sy + 6);
                return;
            }
            case RINGS: {
                List<int[]> pts = ringPreview();
                g.setColor(yellow);
                if (pts == null) {
                    g.drawOval(toScreenX(snapped(mouseX)) - 4, toScreenY(snapped(mouseY)) - 10, 8, 8);
                } else {
                    for (int[] p : pts) g.drawOval(toScreenX(p[0]) - 5, toScreenY(p[1]) - 12, 10, 10);
                    g.drawString(pts.size() + " RINGS", toScreenX(mouseX) + 10, toScreenY(mouseY) + 18);
                }
                return;
            }
            case LINE:
            case CURVE: {
                DocPath p = linePreview();
                g.setColor(yellow);
                g.setStroke(new BasicStroke(2));
                if (p != null) {
                    for (int i = 0; i + 1 < p.points(); i++) g.drawLine(toScreenX(p.xs[i]), toScreenY(p.ys[i]), toScreenX(p.xs[i + 1]), toScreenY(p.ys[i + 1]));
                    double ang = Math.toDegrees(Math.atan2(-(p.ys[p.points() - 1] - p.ys[0]), p.xs[p.points() - 1] - p.xs[0]));
                    g.drawString(String.format("%.0f DEG", ang), toScreenX(mouseX) + 10, toScreenY(mouseY) + 18);
                } else {
                    g.drawRect(toScreenX(snapped(mouseX)) - 3, toScreenY(snapped(mouseY)) - 3, 6, 6);
                }
                g.setStroke(new BasicStroke(1));
                return;
            }
            case LOOP: {
                g.setColor(yellow);
                int r = loopRadius;
                int sx = toScreenX(mouseX), sy = toScreenY(mouseY);
                int rr = (int) (r * zoom());
                g.drawOval(sx - rr, sy - 2 * rr, 2 * rr, 2 * rr);
                g.drawString("LOOP R " + r + ": CLICK ABOVE FLAT GROUND", sx + rr + 6, sy - rr);
                return;
            }
            case STAMP: {
                g.setColor(yellow);
                if (stampBrush != null) {
                    int x0 = toScreenX((tx - stampBrush.cols() / 2) * T()), y0 = toScreenY((ty - stampBrush.rows() + 1) * T());
                    g.drawRect(x0, y0, (int) (stampBrush.cols() * T() * zoom()), (int) (stampBrush.rows() * T() * zoom()));
                    g.drawString(stampBrush.name, x0 + 3, y0 - 4);
                }
                return;
            }
            default:
                break;
        }
        g.setColor(tool == Tool.ERASE ? new Color(0xE83030) : yellow);
        g.setStroke(new BasicStroke(2));
        g.drawRect(x, y, s, s);
        g.setStroke(new BasicStroke(1));
    }

    /** Rulers along the top and left: stage pixels, with the pointer marked. */
    private void drawRulers(Graphics2D g) {
        int w = getWidth(), h = getHeight();
        g.setColor(new Color(0x020662));
        g.fillRect(0, 0, w, RULER);
        g.fillRect(0, 0, RULER + 22, h);
        g.setFont(EditorPalettes.pixelFont(8, false));
        double z = zoom();
        int step = 16;
        while (step * z < 60) step *= 2;
        g.setColor(new Color(0xB4EDFF));
        long x0 = (long) Math.floor(viewX / step) * step;
        for (long x = x0; toScreenX(x) < w; x += step) {
            int sx = toScreenX(x);
            if (sx < RULER + 22) continue;
            g.drawLine(sx, RULER - 6, sx, RULER);
            g.drawString(Long.toString(x), sx + 2, RULER - 7);
        }
        long y0 = (long) Math.floor(viewY / step) * step;
        for (long y = y0; toScreenY(y) < h; y += step) {
            int sy = toScreenY(y);
            if (sy < RULER) continue;
            g.drawLine(RULER + 16, sy, RULER + 22, sy);
            g.drawString(Long.toString(y), 2, sy + 10);
        }
        if (mouseX != Integer.MIN_VALUE) {
            g.setColor(new Color(0xF8EA04));
            int sx = toScreenX(mouseX), sy = toScreenY(mouseY);
            g.drawLine(sx, 0, sx, RULER);
            g.drawLine(0, sy, RULER + 22, sy);
        }
    }

    /** Keys the view handles itself (zoom, arrows pan). Returns true if used. */
    boolean key(KeyEvent e) {
        double step = 64 / zoom();
        switch (e.getKeyCode()) {
            case KeyEvent.VK_LEFT: viewX -= step; break;
            case KeyEvent.VK_RIGHT: viewX += step; break;
            case KeyEvent.VK_UP: viewY -= step; break;
            case KeyEvent.VK_DOWN: viewY += step; break;
            case KeyEvent.VK_EQUALS: case KeyEvent.VK_PLUS: case KeyEvent.VK_ADD: zoomAt(getWidth() / 2, getHeight() / 2, 1); return true;
            case KeyEvent.VK_MINUS: case KeyEvent.VK_SUBTRACT: zoomAt(getWidth() / 2, getHeight() / 2, -1); return true;
            default: return false;
        }
        repaint();
        return true;
    }

    Rectangle viewRect() {
        return new Rectangle((int) viewX, (int) viewY, (int) (getWidth() / zoom()), (int) (getHeight() / zoom()));
    }
}
