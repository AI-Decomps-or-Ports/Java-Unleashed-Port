package unleashed.pc.editor;

import java.awt.Color;
import java.awt.Component;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.function.Function;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import unleashed.editor.Mascot;
import unleashed.editor.Tour;

/**
 * The first-run tour on PC (plan item 6): TOCK's cards ({@link Tour#cards}) one at a time on the
 * window's glass pane, each with a frame round the real button it talks about. NEXT / BACK / SKIP by
 * mouse, or Enter / Right, Left, Esc. Shown once (Tour remembers it in the editor's folder), again
 * from HELP > TOUR. Drawn in whole pixels: Silkscreen at 16, TOCK at a whole-number scale, no blending.
 */
final class EditorTour extends JComponent {
    private final JFrame frame;
    private final File home;
    private final List<Tour.Card> cards;
    private final Function<Tour.Target, Component> targets;
    private final Runnable onEnd;
    private Component oldGlass;
    private int index;
    /** The card's buttons this frame: BACK, NEXT, SKIP (screen px of this pane). */
    private final Rectangle back = new Rectangle(), next = new Rectangle(), skip = new Rectangle();

    private EditorTour(JFrame frame, File home, List<Tour.Card> cards, Function<Tour.Target, Component> targets, Runnable onEnd) {
        this.frame = frame;
        this.home = home;
        this.cards = cards;
        this.targets = targets;
        this.onEnd = onEnd;
        setOpaque(false);
        MouseAdapter m = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                if (next.contains(e.getPoint())) go(1);
                else if (back.contains(e.getPoint())) go(-1);
                else if (skip.contains(e.getPoint())) end();
            }
        };
        // the tour has the mouse while it shows (clicks elsewhere don't reach the stage)
        addMouseListener(m);
        addMouseMotionListener(new MouseAdapter() {});
        addMouseWheelListener(e -> {});
    }

    /**
     * Starts the tour over the window; null if there are no cards. {@code targets} gives the component
     * each card points at (null: no frame). {@code onEnd} runs when it is finished or skipped.
     */
    static EditorTour start(JFrame frame, File home, Function<Tour.Target, Component> targets, Runnable onEnd) {
        List<Tour.Card> cards = Tour.cards(Tour.Host.PC);
        if (cards == null || cards.isEmpty()) return null;
        EditorTour t = new EditorTour(frame, home, cards, targets, onEnd);
        t.oldGlass = frame.getGlassPane();
        frame.setGlassPane(t);
        t.setVisible(true);
        t.repaint();
        return t;
    }

    boolean showing() {
        return isVisible();
    }

    /** Keys while the tour shows: Enter / Right next, Left back, Esc skip. True: used. */
    boolean key(KeyEvent e) {
        if (!isVisible()) return false;
        if (e.getID() != KeyEvent.KEY_PRESSED) return true;
        switch (e.getKeyCode()) {
            case KeyEvent.VK_ENTER: case KeyEvent.VK_RIGHT: case KeyEvent.VK_SPACE: go(1); break;
            case KeyEvent.VK_LEFT: go(-1); break;
            case KeyEvent.VK_ESCAPE: end(); break;
            default: break;
        }
        return true;
    }

    private void go(int d) {
        int n = index + d;
        if (n < 0) return;
        if (n >= cards.size()) {
            end();
            return;
        }
        index = n;
        repaint();
    }

    void end() {
        if (!isVisible()) return;
        setVisible(false);
        try {
            Tour.markSeen(home);
        } catch (RuntimeException e) {
            // shown again next time: no harm
        }
        if (oldGlass != null) frame.setGlassPane(oldGlass);
        frame.getRootPane().repaint();
        onEnd.run();
    }

    private static BufferedImage tock;

    private static BufferedImage tock() {
        if (tock == null) {
            int s = Mascot.SIZE;
            tock = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
            tock.setRGB(0, 0, s, s, Mascot.frame(1, 5000), 0, s);
        }
        return tock;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING, java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        Tour.Card c = cards.get(index);
        int W = getWidth(), H = getHeight();
        // the frame round the real button
        Rectangle tr = null;
        Component t = targets.apply(c.target);
        if (t != null && t.isShowing()) {
            tr = SwingUtilities.convertRectangle(t.getParent(), t.getBounds(), this);
            g.setColor(EditorPalettes.NAVY);
            g.fillRect(tr.x - 7, tr.y - 7, tr.width + 14, 3);
            g.fillRect(tr.x - 7, tr.y + tr.height + 4, tr.width + 14, 3);
            g.fillRect(tr.x - 7, tr.y - 7, 3, tr.height + 14);
            g.fillRect(tr.x + tr.width + 4, tr.y - 7, 3, tr.height + 14);
            g.setColor(EditorPalettes.YELLOW);
            g.fillRect(tr.x - 4, tr.y - 4, tr.width + 8, 4);
            g.fillRect(tr.x - 4, tr.y + tr.height, tr.width + 8, 4);
            g.fillRect(tr.x - 4, tr.y - 4, 4, tr.height + 8);
            g.fillRect(tr.x + tr.width, tr.y - 4, 4, tr.height + 8);
        }
        // the card: TOCK on the left, the title and lines, then the buttons
        java.awt.Font title = EditorPalettes.pixelFont(16, true), text = EditorPalettes.pixelFont(16, false);
        FontMetrics tm = g.getFontMetrics(text), hm = g.getFontMetrics(title);
        int k = 3, ts = Mascot.SIZE * k, pad = 16;
        int textW = hm.stringWidth(c.title);
        for (String l : c.lines) textW = Math.max(textW, tm.stringWidth(l));
        int cw = Math.min(W - 32, pad + ts + pad + textW + pad);
        int lineH = tm.getHeight() + 2;
        String foot = Tour.footer(Tour.Host.PC);
        java.awt.Font small = EditorPalettes.pixelFont(8, false);
        FontMetrics sm = g.getFontMetrics(small);
        int ch = Math.max(ts + 2 * pad, pad + hm.getHeight() + 6 + c.lines.length * lineH + 12 + 28 + 6 + sm.getHeight() + pad);
        int cx, cy;
        if (tr != null) {
            cx = Math.max(16, Math.min(W - cw - 16, tr.x));
            cy = tr.y + tr.height + 16 + ch <= H - 16 ? tr.y + tr.height + 16 : Math.max(16, tr.y - 16 - ch);
            // a card over its own button would hide it: then the middle of the window
            if (new Rectangle(cx, cy, cw, ch).intersects(tr)) { cx = (W - cw) / 2; cy = (H - ch) / 2; }
        } else {
            cx = (W - cw) / 2;
            cy = (H - ch) / 2;
        }
        g.setColor(new Color(0x0E1A40));
        g.fillRect(cx - 3, cy - 3, cw + 6, ch + 6);
        g.setColor(EditorPalettes.AZURE);
        g.fillRect(cx, cy, cw, ch);
        g.setColor(EditorPalettes.NAVY);
        g.fillRect(cx + 3, cy + 3, cw - 6, ch - 6);
        g.drawImage(tock(), cx + pad, cy + pad, ts, ts, null);
        int x = cx + pad + ts + pad, y = cy + pad + hm.getAscent();
        g.setFont(title);
        g.setColor(EditorPalettes.YELLOW);
        g.drawString(c.title, x, y);
        g.setFont(text);
        g.setColor(Color.WHITE);
        y += 6;
        for (String l : c.lines) {
            y += lineH;
            g.drawString(l, x, y);
        }
        // step count and buttons along the bottom
        int by = cy + ch - pad - 28 - 6 - sm.getHeight();
        g.setFont(small);
        g.setColor(EditorPalettes.PALE);
        g.drawString(foot, cx + pad, cy + ch - pad);
        // (the card's title carries its number: "1 / 5  PAINT GROUND")
        int bx = cx + cw - pad;
        bx = button(g, next, bx, by, index == cards.size() - 1 ? "DONE" : "NEXT >", true);
        bx = button(g, back, bx - 8, by, "< BACK", index > 0);
        button(g, skip, bx - 8, by, "SKIP", true);
    }

    /** A button ending at x {@code right}; returns its left edge. */
    private int button(Graphics2D g, Rectangle r, int right, int y, String label, boolean on) {
        g.setFont(EditorPalettes.pixelFont(16, true));
        int w = g.getFontMetrics().stringWidth(label) + 20;
        r.setBounds(right - w, y, w, 28);
        if (!on) {
            r.setBounds(0, 0, 0, 0);
            return right - w;
        }
        g.setColor(EditorPalettes.AZURE);
        g.fillRect(right - w, y, w, 28);
        g.setColor(Color.WHITE);
        g.drawString(label, right - w + 10, y + 21);
        return right - w;
    }
}
