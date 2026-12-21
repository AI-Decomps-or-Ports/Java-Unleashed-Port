package unleashed.pc;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.HashMap;
import java.util.Map;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Prefs;
import unleashed.port.Port;

/**
 * The game's window: the game's frames scaled up with sharp pixels (nearest neighbour, whole-number
 * scale by default; never smoothed), black around them; a window or borderless fullscreen (F11 or
 * Alt+Enter switch, and the choice is kept); the keyboard through {@link PcKeyMap}. Minimizing pauses
 * the game; closing the window asks the game to quit (saves are written as they happen).
 */
final class GameWindow extends JPanel implements PcHost.Screen {
    private static final boolean LINUX = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("linux");

    private static final java.awt.Cursor BLANK_CURSOR = Toolkit.getDefaultToolkit().createCustomCursor(
            new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), new java.awt.Point(0, 0), "none");

    private final Prefs prefs;
    private final PcKeyMap keys;
    private final HeldKeys held;
    private final boolean whole;
    private final Object frameLock = new Object();
    private BufferedImage front, back;
    private JFrame frame;
    private boolean fullscreen;
    private Rectangle windowedBounds;
    /** Linux key auto-repeat sends release+press pairs: a release waits a moment in case a press follows. */
    private final Map<Integer, Timer> pendingRelease = new HashMap<>();

    private GameWindow(Prefs prefs, HeldKeys held) {
        this.prefs = prefs;
        this.held = held;
        this.keys = PcKeyMap.parse(prefs.getString(PrefKeys.INPUT, PrefKeys.KEYMAP, null));
        this.whole = prefs.getBoolean(PrefKeys.DISPLAY, PrefKeys.INTEGER_SCALE, true);
        setBackground(Color.BLACK);
        setFocusable(true);
        setFocusTraversalKeysEnabled(false);
        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                int vk = e.getKeyCode();
                if (vk == KeyEvent.VK_F11 || (vk == KeyEvent.VK_ENTER && e.isAltDown())) {
                    setFullscreen(!fullscreen);
                    return;
                }
                Timer t = pendingRelease.remove(vk);
                if (t != null) t.stop(); // auto-repeat: the key is still held
                held.set("key" + vk, keys.get(vk));
                e.consume();
            }

            @Override
            public void keyReleased(KeyEvent e) {
                int vk = e.getKeyCode();
                if (!LINUX) {
                    held.set("key" + vk, 0);
                    return;
                }
                Timer old = pendingRelease.remove(vk);
                if (old != null) old.stop();
                Timer t = new Timer(25, a -> {
                    pendingRelease.remove(vk);
                    held.set("key" + vk, 0);
                });
                t.setRepeats(false);
                pendingRelease.put(vk, t);
                t.start();
            }
        });
        addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                held.releaseAll(); // no keys stuck down while another window has the keyboard
            }
        });
    }

    /** Opens the window (on the Swing thread) for frames of about {@code w} x {@code h}. */
    static GameWindow open(Prefs prefs, HeldKeys held, int w, int h) throws Exception {
        GameWindow[] made = new GameWindow[1];
        SwingUtilities.invokeAndWait(() -> {
            GameWindow panel = new GameWindow(prefs, held);
            JFrame f = new JFrame("Sonic Unleashed");
            f.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            f.setBackground(Color.BLACK);
            PcIcon.apply(f);
            f.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    panel.quit();
                }

                @Override
                public void windowIconified(WindowEvent e) {
                    held.releaseAll();
                    Port.pause();
                }

                @Override
                public void windowDeiconified(WindowEvent e) {
                    Port.resume();
                }
            });
            f.setContentPane(panel);
            panel.frame = f;
            GraphicsConfiguration gc = f.getGraphicsConfiguration();
            Rectangle screen = gc.getBounds();
            java.awt.Insets in = Toolkit.getDefaultToolkit().getScreenInsets(gc);
            int s = PixelFit.wholeScale((screen.width - in.left - in.right) * 9 / 10,
                    (screen.height - in.top - in.bottom) * 9 / 10 - 40, w, h);
            panel.setPreferredSize(new Dimension(w * s, h * s));
            f.pack();
            f.setLocationRelativeTo(null);
            panel.windowedBounds = f.getBounds();
            if (prefs.getBoolean(PrefKeys.DISPLAY, PrefKeys.FULLSCREEN, false)) panel.setFullscreen(true);
            else f.setVisible(true);
            panel.requestFocusInWindow();
            made[0] = panel;
        });
        return made[0];
    }

    /** Window / borderless fullscreen on the window's screen; the choice is saved. Swing thread. */
    void setFullscreen(boolean on) {
        if (frame.isDisplayable() && on == fullscreen && frame.isVisible()) return;
        if (!fullscreen) windowedBounds = frame.getBounds();
        fullscreen = on;
        Rectangle screen = frame.getGraphicsConfiguration().getBounds();
        frame.dispose(); // decorations can only change while the window is not shown
        frame.setUndecorated(on);
        frame.setBounds(on ? screen : windowedBounds);
        setCursor(on ? BLANK_CURSOR : java.awt.Cursor.getDefaultCursor()); // no mouse pointer over a fullscreen game
        frame.setVisible(true);
        requestFocusInWindow();
        prefs.putBoolean(PrefKeys.DISPLAY, PrefKeys.FULLSCREEN, on);
    }

    /** Asks the game to quit; if it hasn't in 3 seconds, the process ends anyway. */
    void quit() {
        Port.stop();
        Timer t = new Timer(3000, a -> System.exit(0));
        t.setRepeats(false);
        t.start();
    }

    // ---- frames (game thread) ----

    @Override
    public void present(int[] argb, int w, int h) {
        BufferedImage b = back;
        if (b == null || b.getWidth() != w || b.getHeight() != h) b = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int[] px = ((DataBufferInt) b.getRaster().getDataBuffer()).getData();
        System.arraycopy(argb, 0, px, 0, w * h);
        synchronized (frameLock) {
            back = front;
            front = b;
        }
        repaint();
    }

    @Override
    public void gameExited() {
        SwingUtilities.invokeLater(() -> {
            if (frame != null) frame.dispose();
            System.exit(0);
        });
    }

    @Override
    protected void paintComponent(Graphics g) {
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, getWidth(), getHeight());
        synchronized (frameLock) {
            BufferedImage img = front;
            if (img == null) return;
            int[] r = PixelFit.fit(getWidth(), getHeight(), img.getWidth(), img.getHeight(), whole);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);
            g2.drawImage(img, r[0], r[1], r[2], r[3], null);
        }
        Toolkit.getDefaultToolkit().sync();
    }
}
