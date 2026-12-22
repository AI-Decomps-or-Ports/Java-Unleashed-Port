package unleashed.pc.editor;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import javax.swing.JComponent;
import unleashed.editor.DocObject;
import unleashed.editor.Editor;
import unleashed.editor.Minimap;
import unleashed.editor.Section;

/** The whole stage small (one pixel per tile, scaled to fit), the view's box on it; click or drag to go there. */
final class EditorMinimap extends JComponent {
    private final Editor editor;
    private final EditorCanvas canvas;
    private int T() {
        return editor.doc().tile;
    }
    private BufferedImage img;
    private int version = -1;
    private Object doc;
    /**
     * The flow strip under the map (plan item 16): along the stage's width, where Sonic runs fast, runs,
     * slows or stops (from the physics run made at CHECK, or the last test-play's trail); null: none yet.
     */
    volatile unleashed.editor.Flow flow;
    static final int STRIP = 8;

    EditorMinimap(Editor editor, EditorCanvas canvas) {
        this.editor = editor;
        this.canvas = canvas;
        setPreferredSize(new Dimension(330, 90));
        setToolTipText("");
        MouseAdapter m = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { go(e); }
            @Override public void mouseDragged(MouseEvent e) { go(e); }
        };
        addMouseListener(m);
        addMouseMotionListener(m);
    }

    private double scale() {
        int w = Math.max(1, editor.doc().widthTiles()), h = Math.max(1, editor.doc().heightTiles());
        return Math.min((getWidth() - 4) / (double) w, (getHeight() - 4 - stripRoom()) / (double) h);
    }

    private int stripRoom() {
        return flow != null ? STRIP + 3 : 0;
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        unleashed.editor.Flow f = flow;
        if (f != null && img != null && e.getY() >= 2 + (int) Math.round(img.getHeight() * scale()) + 2) {
            double s = scale();
            int x = (int) ((e.getX() - 2) / s * T());
            return "FLOW " + (f.fromTrail ? "(YOUR LAST TEST-PLAY)" : "(HOLDING RIGHT, FROM CHECK)") + " HERE: " + paceWords(f.at(x));
        }
        return "The whole stage: click or drag to go there";
    }

    static String paceWords(unleashed.editor.Flow.Pace p) {
        switch (p) {
            case FAST: return "FAST";
            case RUN: return "RUNNING";
            case SLOW: return "SLOW (PLATFORMING)";
            case STOP: return "STOPPED (BLOCKED)";
            default: return "NOT REACHED";
        }
    }

    private void go(MouseEvent e) {
        double s = scale();
        canvas.centreOn((e.getX() - 2) / s * T(), (e.getY() - 2) / s * T());
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0;
        g.setColor(EditorPalettes.NAVY);
        g.fillRect(0, 0, getWidth(), getHeight());
        if (img == null || version != editor.version() || doc != editor.doc()) {
            Minimap m = Minimap.of(editor.doc());
            img = new BufferedImage(m.width, m.height, BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, m.width, m.height, m.px, 0, m.width);
            version = editor.version();
            doc = editor.doc();
        }
        double s = scale();
        int w = (int) Math.round(img.getWidth() * s), h = (int) Math.round(img.getHeight() * s);
        g.drawImage(img, 2, 2, w, h, null);
        for (Section sec : editor.doc().sections) {
            for (DocObject o : sec.objects) {
                int c = Minimap.dot(o);
                if (c == 0) continue;
                g.setColor(new Color(c, true));
                int x = 2 + (int) ((sec.px() + o.x) / (double) T() * s), y = 2 + (int) ((sec.py() + o.y) / (double) T() * s);
                int r = o.isStart() || o.isGoal() ? 3 : 1;
                g.fillRect(x - r, y - r - 1, 2 * r + 1, 2 * r + 1);
            }
        }
        unleashed.editor.Flow f = flow;
        if (f != null && f.bins.length > 0) {
            // whole pixels: each bin from its left edge to the next one's, the strip's own row under the map
            int y0 = Math.min(getHeight() - STRIP - 1, 2 + h + 3); // just under the map
            g.setColor(new Color(0x0E1A40));
            g.fillRect(2, y0, Math.max(1, w), STRIP);
            for (int i = 0; i < f.bins.length; i++) {
                int c = unleashed.editor.Flow.colour(f.bins[i]);
                if (c == 0) continue;
                int x0 = 2 + (int) Math.floor(i * unleashed.editor.Flow.BIN_PX / (double) T() * s);
                int x1 = 2 + (int) Math.floor((i + 1) * unleashed.editor.Flow.BIN_PX / (double) T() * s);
                g.setColor(new Color(c, true));
                g.fillRect(x0, y0 + 1, Math.max(1, x1 - x0), STRIP - 2);
            }
        }
        Rectangle v = canvas.viewRect();
        g.setColor(new Color(0xF8EA04));
        g.setStroke(new BasicStroke(1.5f));
        g.drawRect(2 + (int) (v.x / (double) T() * s), 2 + (int) (v.y / (double) T() * s), Math.max(3, (int) (v.width / (double) T() * s)), Math.max(3, (int) (v.height / (double) T() * s)));
    }
}
