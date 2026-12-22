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
            if (o != null && (tool == Tool.OBJECT || tool == Tool.SELECT || tool == Tool.RINGS || tool == Tool.STAMP)) {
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
                status.accept(p == null ? "OUTSIDE EVERY SECTION" : "LOOP (RADIUS " + loopRadius + ") ADDED. ITS ART: USE A LOOP STAMP");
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
                    status.accept(added == null ? "OUTSIDE EVERY SECTION" : (tool == Tool.CURVE ? "CURVE" : "SLOPE") + " ADDED: GROUND WITH ITS SOLID SIDE BELOW (EDIT POINTS: V)");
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
     * 128 px piece it repeated in slabs): the 176x220 layer repeated 1:1, the 240x320 layer clamped to the
     * view and never repeated, its edge columns and rows carried on. Nearest only, clipped to the stage.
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
        // past a layer that isn't repeated (the 240x320 build's): the colour its edge mostly has (the game
        // never shows past it; a carried edge row looked like streaks)
        int bw = backdrop.width, bh = backdrop.height;
        if (!backdrop.wrapY) {
            fill(g, backdrop.fillBelow, l, toScreenY(at[1] + bh), r, b);
            fill(g, backdrop.fillAbove, l, t, r, toScreenY(at[1]));
        }
        if (!backdrop.wrapX) {
            fill(g, backdrop.fillLeft, l, t, toScreenX(at[0]), b);
            fill(g, backdrop.fillRight, toScreenX(at[0] + bw), t, r, b);
        }
        int[][] xs = segments(at[0], bw, backdrop.wrapX, toStageX(l), toStageX(r) + 1);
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
        Graphics2D g = (Graphics2D) g0;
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
        for (int cy = Math.max(0, cy0); cy <= cy1 && cy * c < sh; cy++) {
            for (int cx = Math.max(0, cx0); cx <= cx1 && cx * c < sw; cx++) {
                int x = toScreenX(cx * c), y = toScreenY(cy * c), x2 = toScreenX((cx + 1) * c), y2 = toScreenY((cy + 1) * c);
                g.drawImage(image(ChunkRenderer.PICTURE, cx, cy, null), x, y, x2 - x, y2 - y, null);
                g.setComposite(faint);
                if (showCollision) g.drawImage(image(ChunkRenderer.COLLISION, cx, cy, null), x, y, x2 - x, y2 - y, null);
                if (showLayers && b != null) {
                    BufferedImage l = image(ChunkRenderer.LAYERS, cx, cy, b);
                    if (l != null) g.drawImage(l, x, y, x2 - x, y2 - y, null);
                }
                g.setComposite(plain);
            }
        }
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
        drawBrush(g);
        if (showRuler) drawRulers(g);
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
        int[] b = Art.bounds(popObj);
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
            int[] b = Art.bounds(o);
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

    private void drawTrail(Graphics2D g) {
        if (trail.isEmpty()) return;
        g.setColor(new Color(0x30, 0xFF, 0xFF, 200));
        g.setStroke(new BasicStroke(2));
        int[] prev = null;
        for (int[] p : trail) {
            if (p != null && prev != null && Math.abs(p[0] - prev[0]) < 64 && Math.abs(p[1] - prev[1]) < 64) {
                g.drawLine(toScreenX(prev[0]), toScreenY(prev[1] - 12), toScreenX(p[0]), toScreenY(p[1] - 12));
            }
            prev = p;
        }
        g.setColor(new Color(0xFF3030));
        for (int[] d : deaths) {
            int x = toScreenX(d[0]), y = toScreenY(d[1] - 12);
            g.drawLine(x - 5, y - 5, x + 5, y + 5);
            g.drawLine(x - 5, y + 5, x + 5, y - 5);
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
