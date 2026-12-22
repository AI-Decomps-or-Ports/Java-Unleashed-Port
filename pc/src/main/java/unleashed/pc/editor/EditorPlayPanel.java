package unleashed.pc.editor;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.Set;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Image;
import javax.swing.JPanel;
import javax.swing.Timer;
import unleashed.advance.game.AdvanceSession;
import unleashed.editor.TestPlay;
import unleashed.port.Gameplay;

/**
 * Test-play inside the PC editor: the Advance runner on the edited stage, 60 updates a second,
 * drawn at the game's 220 lines (as wide as the panel's shape allows, 176 to 528) and scaled up
 * with sharp pixels. Keys as the desktop runner's (arrows, Enter boost, W pause) plus Space /
 * X jump and Shift / C boost, R restarts at once, F1 shows / hides the speed and state overlay.
 * Dying sends Sonic back to the last checkpoint (99 lives). Esc (or clearing the stage) goes back
 * to the editor, which then draws the run's trail.
 */
final class EditorPlayPanel extends JPanel {
    private AdvanceSession session;
    TestPlay.Run run;
    boolean showOverlay = true;
    private Image frame;
    private BufferedImage shown;
    private int[] px;
    private final Set<Integer> down = new HashSet<>();
    private final Timer timer;
    private long startNs;
    private int updates;
    Runnable onExit = () -> {};
    String label = "";

    EditorPlayPanel() {
        setBackground(Color.BLACK);
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);
        timer = new Timer(4, e -> tick());
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    stop();
                    return;
                }
                if (e.getKeyCode() == KeyEvent.VK_R && run != null) {
                    run.restart();
                    session = run.session;
                    return;
                }
                if (e.getKeyCode() == KeyEvent.VK_F1 || e.getKeyCode() == KeyEvent.VK_TAB) {
                    showOverlay = !showOverlay;
                    repaint();
                    return;
                }
                int code = code(e.getKeyCode());
                if (code != 0 && session != null && down.add(code)) session.keyEvent(code, true);
            }

            @Override
            public void keyReleased(KeyEvent e) {
                int code = code(e.getKeyCode());
                if (code != 0 && session != null && down.remove(code)) session.keyEvent(code, false);
            }
        });
    }

    static int code(int vk) {
        switch (vk) {
            case KeyEvent.VK_SPACE: case KeyEvent.VK_X: return Canvas.KEY_NUM2;
            case KeyEvent.VK_SHIFT: case KeyEvent.VK_C: return Canvas.KEY_NUM5;
            case KeyEvent.VK_P: return -7;
            default: return fromAwt(vk);
        }
    }

    void start(TestPlay.Run r, String label) {
        run = r;
        start(r.session, label);
    }

    void start(AdvanceSession s, String label) {
        session = s;
        this.label = label;
        down.clear();
        startNs = System.nanoTime();
        updates = 0;
        timer.start();
        requestFocusInWindow();
    }

    void stop() {
        timer.stop();
        session = null;
        onExit.run();
    }

    boolean running() {
        return session != null;
    }

    /** Runs the updates the clock asks for (60 a second), then redraws. */
    private void tick() {
        if (session == null) return;
        long due = (System.nanoTime() - startNs) * 60 / 1_000_000_000L;
        if (due - updates > 10) updates = (int) due - 1; // after a stall: don't catch up
        while (updates < due) {
            if (run != null) {
                boolean on = run.tick();
                session = run.session;
                updates++;
                if (!on) {
                    stop();
                    return;
                }
                continue;
            }
            session.tick();
            updates++;
            if (session.status() != Gameplay.RUNNING) {
                stop();
                return;
            }
        }
        repaint();
    }

    /** One update without the clock (for tools and shots). */
    void step(int n) {
        for (int i = 0; i < n && session != null; i++) {
            if (run != null) {
                run.tick();
                session = run.session;
            } else {
                session.tick();
            }
        }
    }

    int gameWidth() {
        int w = getWidth() > 0 ? getWidth() : 704, h = getHeight() > 0 ? getHeight() : 440;
        int gw = Math.round(220f * w / Math.max(1, h)) & ~1;
        return Math.max(176, Math.min(528, gw));
    }

    BufferedImage render() {
        int gw = gameWidth();
        if (frame == null || frame.getWidth() != gw) {
            frame = Image.createImage(gw, 220);
            shown = new BufferedImage(gw, 220, BufferedImage.TYPE_INT_RGB);
            px = new int[gw * 220];
        }
        if (session != null) session.draw(frame.getGraphics(), gw, 220, 256);
        frame.getRGB(px, 0, gw, 0, 0, gw, 220);
        shown.setRGB(0, 0, gw, 220, px, 0, gw);
        return shown;
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        if (session == null) return;
        Graphics2D g = (Graphics2D) g0;
        BufferedImage img = render();
        int scale = Math.max(1, Math.min(getWidth() / img.getWidth(), getHeight() / img.getHeight()));
        int w = img.getWidth() * scale, h = img.getHeight() * scale;
        g.drawImage(img, (getWidth() - w) / 2, (getHeight() - h) / 2, w, h, null);
        g.setFont(getFont().deriveFont(Font.BOLD, 12f));
        g.setColor(new Color(0xFDF24C));
        g.drawString("TEST PLAY " + label + "   ESC: EDITOR   R: RESTART   F1: NUMBERS   ARROWS RUN, SPACE JUMP, SHIFT BOOST, P PAUSE", 10, getHeight() - 10);
        if (showOverlay && run != null) {
            String[] lines = run.overlay();
            g.setColor(new Color(2, 6, 98, 200));
            g.fillRect(8, 8, 470, 18 * lines.length + 10);
            g.setColor(new Color(0xFDF24C));
            for (int i = 0; i < lines.length; i++) g.drawString(lines[i], 16, 26 + i * 18);
        }
    }

    /** AWT key -> the game's key code (the desktop runner's mapping). */
    private static int fromAwt(int vk) {
        switch (vk) {
            case KeyEvent.VK_UP: return Canvas.KEY_NUM2;
            case KeyEvent.VK_DOWN: return Canvas.KEY_NUM8;
            case KeyEvent.VK_LEFT: return Canvas.KEY_NUM4;
            case KeyEvent.VK_RIGHT: return Canvas.KEY_NUM6;
            case KeyEvent.VK_ENTER: return Canvas.KEY_NUM5;
            case KeyEvent.VK_Q: return -6;
            case KeyEvent.VK_W: return -7;
            case KeyEvent.VK_E: return Canvas.KEY_STAR;
            case KeyEvent.VK_R: return Canvas.KEY_POUND;
            case KeyEvent.VK_A: return -1;
            case KeyEvent.VK_Z: return -2;
            default:
                if (vk >= KeyEvent.VK_0 && vk <= KeyEvent.VK_9) return Canvas.KEY_NUM0 + (vk - KeyEvent.VK_0);
                if (vk >= KeyEvent.VK_NUMPAD0 && vk <= KeyEvent.VK_NUMPAD9) return Canvas.KEY_NUM0 + (vk - KeyEvent.VK_NUMPAD0);
                return 0;
        }
    }
}
