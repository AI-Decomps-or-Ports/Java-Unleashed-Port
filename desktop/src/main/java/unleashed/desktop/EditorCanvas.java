package unleashed.desktop;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Stroke;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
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
import unleashed.editor.StageDoc;
import unleashed.editor.TestPlay;

/**
 * The PC editor's stage view: the stage drawn from {@link ChunkRenderer} pieces at any zoom,
 * with section frames, the tile grid, the collision and layer overlays, paths, regions, the
 * selection and the brush. Mouse: left uses the tool, right picks the tile under it, middle
 * drag (or space + left drag) pans, the wheel zooms around the pointer.
 */
final class EditorCanvas extends JPanel {
    enum Tool { BRUSH, ERASE, FILL, SELECT, OBJECT }

    static final double[] ZOOMS = {0.25, 0.5, 1, 2, 3, 4, 6, 8};

    final Editor editor;
    final ChunkRenderer renderer = new ChunkRenderer(640);
    final TestPlay.Built built = new TestPlay.Built();
    Tool tool = Tool.BRUSH;
    Palettes.ObjectEntry objectBrush;
    boolean showGrid = true, showCollision, showLayers, showRegions = true;
    /** Top-left of the view in stage pixels, and the zoom. */
    double viewX, viewY;
    int zoomIndex = 3;
    /** Mouse in stage pixels (or MIN_VALUE outside). */
    int mouseX = Integer.MIN_VALUE, mouseY;
    Runnable onChange = () -> {};
    Runnable onSelect = () -> {};
    java.util.function.Consumer<String> status = s -> {};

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

    EditorCanvas(Editor editor) {
        this.editor = editor;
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
        int h = Math.max(16, d.heightTiles() * 16);
        zoomIndex = 0;
        for (int i = 0; i < ZOOMS.length; i++) if (h * ZOOMS[i] <= Math.max(200, getHeight())) zoomIndex = i;
        viewX = -16 / zoom();
        viewY = -(Math.max(200, getHeight()) / zoom() - h) / 2;
        repaint();
    }

    void setSpace(boolean down) {
        spaceDown = down;
        setCursor(Cursor.getPredefinedCursor(down ? Cursor.MOVE_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    // ------------------------------------------------------------------ mouse

    private void pressed(MouseEvent e) {
        requestFocusInWindow();
        int x = toStageX(e.getX()), y = toStageY(e.getY());
        int tx = Math.floorDiv(x, 16), ty = Math.floorDiv(y, 16);
        if (SwingUtilities.isMiddleMouseButton(e) || SwingUtilities.isLeftMouseButton(e) && spaceDown) {
            panFrom = e.getPoint();
            panViewX = viewX;
            panViewY = viewY;
            return;
        }
        if (SwingUtilities.isRightMouseButton(e)) {
            DocObject o = editor.objectAt(x, y);
            if (tool == Tool.OBJECT || tool == Tool.SELECT) {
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
                if (o != null && (sel == null || !inside(sel, tx, ty))) {
                    startObjectDrag(o, x, y);
                } else if (sel != null && inside(sel, tx, ty)) {
                    movingSelection = true;
                    dragStartTile = new int[] {tx, ty};
                } else {
                    editor.selectedObject = null;
                    dragStartTile = new int[] {tx, ty};
                    editor.select(tx, ty, tx, ty);
                    onSelect.run();
                }
                break;
            }
            case OBJECT: {
                DocObject o = editor.objectAt(x, y);
                if (o != null) {
                    startObjectDrag(o, x, y);
                } else if (objectBrush != null) {
                    DocObject p = editor.place(objectBrush, x, y);
                    status.accept(p == null ? "OUTSIDE EVERY SECTION" : "PLACED " + objectBrush.name);
                    onSelect.run();
                    changed();
                }
                break;
            }
            default:
                break;
        }
        repaint();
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
        boolean ok = tool == Tool.BRUSH ? editor.paint(tx, ty) : editor.erase(tx, ty);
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
        int tx = Math.floorDiv(x, 16), ty = Math.floorDiv(y, 16);
        if (stroke) {
            apply(tx, ty);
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

    private void released(MouseEvent e) {
        if (panFrom != null) {
            panFrom = null;
            return;
        }
        int tx = Math.floorDiv(toStageX(e.getX()), 16), ty = Math.floorDiv(toStageY(e.getY()), 16);
        if (stroke) {
            editor.history.end();
            stroke = false;
        }
        if (draggingObject != null) {
            editor.history.end();
            draggingObject = null;
            onSelect.run();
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

    private BufferedImage image(int view, int cx, int cy) {
        Stage b = null;
        if (view == ChunkRenderer.LAYERS) {
            b = built.get(editor);
        }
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

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        StageDoc doc = editor.doc();
        double z = zoom();
        int w = getWidth(), h = getHeight();
        int c = ChunkRenderer.SIZE;
        int cx0 = (int) Math.floor(viewX / c), cx1 = (int) Math.floor((viewX + w / z) / c);
        int cy0 = (int) Math.floor(viewY / c), cy1 = (int) Math.floor((viewY + h / z) / c);
        int sw = doc.widthTiles() * 16, sh = doc.heightTiles() * 16;
        for (int cy = Math.max(0, cy0); cy <= cy1 && cy * c < sh; cy++) {
            for (int cx = Math.max(0, cx0); cx <= cx1 && cx * c < sw; cx++) {
                int x = toScreenX(cx * c), y = toScreenY(cy * c), x2 = toScreenX((cx + 1) * c), y2 = toScreenY((cy + 1) * c);
                g.drawImage(image(ChunkRenderer.PICTURE, cx, cy), x, y, x2 - x, y2 - y, null);
                if (showCollision) g.drawImage(image(ChunkRenderer.COLLISION, cx, cy), x, y, x2 - x, y2 - y, null);
                if (showLayers) {
                    BufferedImage l = image(ChunkRenderer.LAYERS, cx, cy);
                    if (l != null) g.drawImage(l, x, y, x2 - x, y2 - y, null);
                }
            }
        }
        if (showGrid && z >= 2) {
            g.setColor(new Color(255, 255, 255, 28));
            for (Section s : doc.sections) {
                for (int tx = 0; tx <= s.cols; tx++) {
                    int x = toScreenX(s.px() + tx * 16);
                    if (x >= 0 && x <= w) g.drawLine(x, toScreenY(s.py()), x, toScreenY(s.py() + s.heightPx()));
                }
                for (int ty = 0; ty <= s.rows; ty++) {
                    int y = toScreenY(s.py() + ty * 16);
                    if (y >= 0 && y <= h) g.drawLine(toScreenX(s.px()), y, toScreenX(s.px() + s.widthPx()), y);
                }
            }
        }
        if (showCollision) drawPaths(g, doc);
        if (showLayers) drawSwitches(g);
        if (showRegions) drawRegions(g, doc);
        drawSections(g, doc);
        drawSelection(g);
        drawBrush(g);
    }

    private static final Color[] PATH_COLOURS = {Color.WHITE, new Color(0xFFE040), new Color(0xFF9030), new Color(0x40E0FF), new Color(0xB0B0B0)};

    private void drawPaths(Graphics2D g, StageDoc doc) {
        Stroke old = g.getStroke();
        g.setStroke(new BasicStroke(2));
        for (Section s : doc.sections) {
            for (DocPath p : s.paths) {
                for (int i = 0; i + 1 < p.points(); i++) {
                    int f = (p.flags & 0x8000) != 0 ? p.segFlags[i] : 0;
                    int col = (p.flags & 0x4000) != 0 ? 4 : (p.flags & 0x1000) != 0 ? 3 : (f & 0x200) != 0 ? 1 : (f & 0x100) != 0 && (f & 0x8000) == 0 ? 2 : 0;
                    g.setColor(PATH_COLOURS[col]);
                    g.drawLine(toScreenX(s.px() + p.xs[i]), toScreenY(s.py() + p.ys[i]), toScreenX(s.px() + p.xs[i + 1]), toScreenY(s.py() + p.ys[i + 1]));
                }
                g.fillRect(toScreenX(s.px() + p.xs[0]) - 2, toScreenY(s.py() + p.ys[0]) - 2, 5, 5);
            }
        }
        g.setStroke(old);
    }

    private void drawSwitches(Graphics2D g) {
        Stage b = built.get(editor);
        g.setFont(getFont().deriveFont(Font.PLAIN, 10f));
        for (StageObject o : b.objects()) {
            if (o.kind != Kind.LAYER_SWITCH) continue;
            int w = o.param(0, 16), hh = o.param(1, 64);
            int x = toScreenX(o.x - w / 2), y = toScreenY(o.y - hh), x2 = toScreenX(o.x + w / 2), y2 = toScreenY(o.y);
            g.setColor(new Color(80, 255, 160, 70));
            g.fillRect(x, y, x2 - x, y2 - y);
            g.setColor(new Color(80, 255, 160));
            g.drawRect(x, y, x2 - x, y2 - y);
            g.drawString("\u2192" + o.param(2, 0) + " \u2190" + o.param(3, 0) + (o.param(4, 0) != 0 ? " G" : ""), x, y - 2);
        }
    }

    private void drawRegions(Graphics2D g, StageDoc doc) {
        for (Section s : doc.sections) {
            for (DocObject o : s.objects) {
                int[] r = o.region();
                int bx = s.px(), by = s.py();
                if (r != null) {
                    Color col = o.isGoal() ? new Color(0xFFD020) : o.kind == DocObject.SWITCH ? new Color(0x50FFA0)
                            : o.kind == 105 ? new Color(0x3090FF) : new Color(0xA0A0C0);
                    int x = toScreenX(bx + r[0]), y = toScreenY(by + r[1]), x2 = toScreenX(bx + r[2]), y2 = toScreenY(by + r[3]);
                    g.setColor(new Color(col.getRed(), col.getGreen(), col.getBlue(), 40));
                    g.fillRect(x, y, x2 - x, y2 - y);
                    g.setColor(col);
                    g.drawRect(x, y, x2 - x, y2 - y);
                    g.setFont(getFont().deriveFont(Font.PLAIN, 10f));
                    g.drawString(Palettes.name(o), x + 2, y + 11);
                } else if (Art.look(o) == null) {
                    int x = toScreenX(bx + o.x), y = toScreenY(by + o.y);
                    g.setColor(new Color(0xFF60A0));
                    g.drawRect(x - 4, y - 8, 8, 8);
                }
                if (o.type() == Kind.ENEMY) {
                    // patrol box: p2 / p3 relative left / top, p4 / p5 size
                    int x = toScreenX(bx + o.x + o.param(2, 0)), y = toScreenY(by + o.y + o.param(3, 0));
                    int x2 = toScreenX(bx + o.x + o.param(2, 0) + o.param(4, 0)), y2 = toScreenY(by + o.y + o.param(3, 0) + o.param(5, 0));
                    g.setColor(new Color(255, 80, 80, 120));
                    g.drawRect(Math.min(x, x2), Math.min(y, y2), Math.abs(x2 - x), Math.abs(y2 - y));
                }
            }
        }
        DocObject sel = editor.selectedObject;
        Section ss = sel == null ? null : editor.sectionOf(sel);
        if (ss != null) {
            int[] b = Art.bounds(sel);
            int x = toScreenX(ss.px() + sel.x + b[0]), y = toScreenY(ss.py() + sel.y + b[1]);
            int x2 = toScreenX(ss.px() + sel.x + b[2] + 1), y2 = toScreenY(ss.py() + sel.y + b[3] + 1);
            g.setColor(new Color(0xF8EA04));
            g.setStroke(new BasicStroke(2));
            g.drawRect(x - 2, y - 2, x2 - x + 4, y2 - y + 4);
            g.setStroke(new BasicStroke(1));
            int bx = toScreenX(ss.px() + sel.x), by = toScreenY(ss.py() + sel.y);
            g.fillOval(bx - 3, by - 3, 7, 7);
        }
    }

    private void drawSections(Graphics2D g, StageDoc doc) {
        g.setFont(getFont().deriveFont(Font.BOLD, 12f));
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
        int x = toScreenX(r[0] * 16), y = toScreenY(r[1] * 16), x2 = toScreenX((r[2] + 1) * 16), y2 = toScreenY((r[3] + 1) * 16);
        g.setColor(new Color(255, 255, 255, 40));
        g.fillRect(x, y, x2 - x, y2 - y);
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10, new float[] {6, 4}, 0));
        g.drawRect(x, y, x2 - x, y2 - y);
        g.setStroke(new BasicStroke(1));
    }

    private void drawBrush(Graphics2D g) {
        if (mouseX == Integer.MIN_VALUE || tool == Tool.SELECT) return;
        int tx = Math.floorDiv(mouseX, 16), ty = Math.floorDiv(mouseY, 16);
        int x = toScreenX(tx * 16), y = toScreenY(ty * 16), s = (int) Math.round(16 * zoom());
        if (tool == Tool.OBJECT) {
            g.setColor(new Color(0xF8EA04));
            int sx = toScreenX(mouseX), sy = toScreenY(mouseY);
            g.drawLine(sx - 6, sy, sx + 6, sy);
            g.drawLine(sx, sy - 6, sx, sy + 6);
            return;
        }
        g.setColor(tool == Tool.ERASE ? new Color(0xE83030) : new Color(0xF8EA04));
        g.setStroke(new BasicStroke(2));
        g.drawRect(x, y, s, s);
        g.setStroke(new BasicStroke(1));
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
