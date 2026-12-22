package unleashed.pc;

import java.awt.BufferCapabilities;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.DisplayMode;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.ImageCapabilities;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferStrategy;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Prefs;
import unleashed.port.Port;

/**
 * The game's window: the game's frames scaled up with sharp pixels (nearest neighbour, never
 * smoothed; by default as big as fits, so fullscreen fills the screen's height, and with WIDESCREEN
 * on its width too; PIXELS: WHOLE keeps a whole-number scale), black around them, drawn by a render
 * thread on a {@link BufferStrategy}.
 * <ul>
 *   <li>Screen: a resizable window (its size, place and monitor remembered), borderless fullscreen, or
 *       exclusive fullscreen; F11 or Alt+Enter switches between the window and fullscreen.</li>
 *   <li>V-Sync: where Java2D's pipeline can wait for the screen (Direct3D on Windows) the buffer flip
 *       waits for it; elsewhere frames are paced to the monitor's refresh rate.</li>
 *   <li>When the window loses the focus the game pauses (as the Android app does in the background)
 *       and held keys are released; it resumes when the window is active again. With pausing turned
 *       off, the sound can be muted instead.</li>
 *   <li>F12 saves a screenshot of the game picture (PNG, whole-number scale, nearest neighbour) in the
 *       Pictures folder.</li>
 * </ul>
 * Closing the window asks the game to quit (saves are written as they happen).
 */
final class GameWindow implements PcHost.Screen {
    private static final boolean LINUX = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("linux");
    static final String BOUNDS = "game_bounds";

    private final Prefs prefs;
    private final PcPaths paths;
    private final PcKeyMap keys;
    private final HeldKeys held;
    private final boolean whole;
    private final boolean vsync;
    private final Object frameLock = new Object();
    private final Object renderLock = new Object();
    private BufferedImage front, back;
    private boolean newFrame;
    private JFrame frame;
    private Canvas canvas;
    private BufferStrategy strategy;
    private boolean trueVsync;
    private String mode;
    private Rectangle windowed;
    private boolean maximized;
    private volatile boolean switching;
    private boolean pausedByFocus, mutedByFocus;
    private volatile String notice;
    private volatile long noticeUntil;
    private final Map<Integer, Timer> pendingRelease = new HashMap<>();
    /** Ends the process (bounded, never on the Swing thread); its first step stops the render thread. */
    final PcExit exit = PcExit.forThisProcess();
    private volatile boolean closing;
    private Thread renderThread;

    private GameWindow(Prefs prefs, PcPaths paths, HeldKeys held) {
        this.prefs = prefs;
        this.paths = paths;
        this.held = held;
        this.keys = PcKeyMap.parse(prefs.getString(PrefKeys.INPUT, PrefKeys.KEYMAP, null));
        this.whole = wholePixels(prefs);
        this.vsync = prefs.getBoolean(PrefKeys.DISPLAY, PcWindows.VSYNC, true);
    }

    /**
     * PIXELS: WHOLE (true) or FILL. FILL is the default: a player who never chose gets a picture as
     * big as the screen; one who chose (either) keeps it.
     */
    static boolean wholePixels(Prefs prefs) {
        return prefs.getBoolean(PrefKeys.DISPLAY, PrefKeys.INTEGER_SCALE, false);
    }

    /** The screen the game window opens on: its remembered place's, else the launcher's, else the main one. */
    static java.awt.GraphicsConfiguration openingScreen(Prefs prefs) {
        return PcWindows.openingScreen(prefs, BOUNDS, PcWindows.LAUNCHER_SCREEN);
    }

    /** The bounds of the screen the window is on now (null before it is open). */
    Rectangle screenBounds() {
        JFrame f = frame;
        if (f == null) return null;
        java.awt.GraphicsConfiguration gc = f.getGraphicsConfiguration();
        return gc != null ? gc.getBounds() : null;
    }

    /** Opens the window (on the Swing thread) for frames of about {@code w} x {@code h}. */
    static GameWindow open(Prefs prefs, PcPaths paths, HeldKeys held, int w, int h) throws Exception {
        GameWindow win = new GameWindow(prefs, paths, held);
        SwingUtilities.invokeAndWait(() -> win.build(w, h));
        Thread t = new Thread(win::renderLoop, "render");
        t.setDaemon(true);
        win.renderThread = t;
        win.exit.beforeExit(win::stopRendering);
        t.start();
        return win;
    }

    private void build(int w, int h) {
        java.awt.GraphicsConfiguration gc = openingScreen(prefs);
        frame = gc != null ? new JFrame(PcLauncher.TITLE, gc) : new JFrame(PcLauncher.TITLE);
        frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        frame.setBackground(Color.BLACK);
        PcIcon.apply(frame);
        canvas = new Canvas();
        canvas.setBackground(Color.BLACK);
        canvas.setIgnoreRepaint(true);
        canvas.setFocusable(true);
        canvas.setFocusTraversalKeysEnabled(false);
        frame.add(canvas);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                quit();
            }
        });
        frame.addWindowFocusListener(new WindowAdapter() {
            @Override
            public void windowLostFocus(WindowEvent e) {
                background(true);
            }

            @Override
            public void windowGainedFocus(WindowEvent e) {
                background(false);
            }
        });
        frame.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentMoved(ComponentEvent e) {
                windowChanged();
            }

            @Override
            public void componentResized(ComponentEvent e) {
                windowChanged();
            }
        });
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> {
            if (e.getComponent() == null || SwingUtilities.getWindowAncestor(e.getComponent()) != frame && e.getComponent() != frame) {
                return false;
            }
            if (e.getID() == KeyEvent.KEY_PRESSED) keyPressed(e);
            else if (e.getID() == KeyEvent.KEY_RELEASED) keyReleased(e);
            return e.getID() != KeyEvent.KEY_TYPED;
        });
        // auto size: the largest whole multiple of the game picture that fits the screen
        PcWindows.place(frame, canvas, prefs, BOUNDS, PcWindows.autoInside(frame, w, h));
        maximized = PcWindows.maximized(frame);
        windowed = frame.getBounds();
        mode = PcWindows.mode(prefs);
        switching = true;
        if (PcWindows.WINDOW.equals(mode)) frame.setVisible(true);
        else {
            PcWindows.show(frame, mode, windowed, maximized);
            canvas.setCursor(blankCursor());
        }
        switching = false;
        canvas.requestFocusInWindow();
    }

    // ---- keys ----

    private void keyPressed(KeyEvent e) {
        int vk = e.getKeyCode();
        if (vk == KeyEvent.VK_F11 || (vk == KeyEvent.VK_ENTER && e.isAltDown())) {
            setMode(PcWindows.WINDOW.equals(mode) ? fullscreenKind() : PcWindows.WINDOW);
            return;
        }
        if (vk == KeyEvent.VK_F12) {
            screenshot();
            return;
        }
        Timer t = pendingRelease.remove(vk);
        if (t != null) t.stop(); // auto-repeat: the key is still held
        held.set("key" + vk, keys.get(vk));
    }

    /** Linux key auto-repeat sends release+press pairs: a release waits a moment in case a press follows. */
    private void keyReleased(KeyEvent e) {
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

    private String fullscreenKind() {
        return PcWindows.fullscreenKind(prefs);
    }

    /** The window moved or changed size: remembered (a plain window), and its size kept for coming back from fullscreen. */
    private void windowChanged() {
        if (!PcWindows.WINDOW.equals(mode) || switching) return;
        PcWindows.remember(frame, prefs, BOUNDS);
        maximized = PcWindows.maximized(frame);
        if (!maximized && frame.isShowing()) windowed = frame.getBounds();
    }

    /** Window / borderless / exclusive fullscreen; the choice is saved. Swing thread. */
    void setMode(String m) {
        if (m.equals(mode)) return;
        if (PcWindows.WINDOW.equals(mode)) {
            maximized = PcWindows.maximized(frame);
            if (!maximized) windowed = frame.getBounds();
        }
        switching = true;
        synchronized (renderLock) {
            strategy = null;
            mode = m;
            PcWindows.show(frame, m, windowed, maximized);
        }
        canvas.setCursor(PcWindows.WINDOW.equals(m) ? java.awt.Cursor.getDefaultCursor() : blankCursor());
        canvas.requestFocusInWindow();
        PcWindows.saveMode(prefs, m);
        Timer t = new Timer(300, a -> switching = false); // focus comes and goes while the window is rebuilt
        t.setRepeats(false);
        t.start();
    }

    /** No mouse pointer over a fullscreen game (made when first needed). */
    private static java.awt.Cursor blankCursor() {
        return Toolkit.getDefaultToolkit().createCustomCursor(
                new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), new java.awt.Point(0, 0), "none");
    }

    /** The window went to the background (or came back): pause (or mute) and release the keys. */
    private void background(boolean away) {
        if (switching) return;
        if (away) {
            held.releaseAll();
            if (prefs.getBoolean(PrefKeys.LAUNCHER, PcLauncher.PAUSE_INACTIVE, true)) {
                if (!pausedByFocus) {
                    pausedByFocus = true;
                    System.err.println("window in the background: game paused");
                    Port.pause();
                }
            } else if (prefs.getBoolean(PrefKeys.LAUNCHER, PcLauncher.MUTE_INACTIVE, true)) {
                mutedByFocus = true;
                PcAudio.setMuted(true);
            }
        } else {
            if (pausedByFocus) {
                pausedByFocus = false;
                System.err.println("window active again: game resumed");
                Port.resume();
            }
            if (mutedByFocus) {
                mutedByFocus = false;
                PcAudio.setMuted(false);
            }
            canvas.requestFocusInWindow();
        }
    }

    /**
     * Asks the game to quit; if it hasn't in 3 seconds, the process ends anyway (PcExit: a plain thread,
     * not a Swing timer, so it still works if the Swing thread is stuck).
     */
    void quit() {
        Port.stop();
        exit.after(3000, 0);
    }

    /** PcExit's first step: the render thread stops drawing into the window (waited for at most PcExit.STEP_MS). */
    private void stopRendering() {
        closing = true;
        synchronized (frameLock) {
            frameLock.notifyAll();
        }
        Thread t = renderThread;
        if (t == null || t == Thread.currentThread()) return;
        try {
            t.join(PcExit.STEP_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- frames ----

    @Override
    public void present(int[] argb, int w, int h) {
        BufferedImage b = back;
        if (b == null || b.getWidth() != w || b.getHeight() != h) b = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        int[] px = ((DataBufferInt) b.getRaster().getDataBuffer()).getData();
        System.arraycopy(argb, 0, px, 0, w * h);
        synchronized (frameLock) {
            back = front;
            front = b;
            newFrame = true;
            frameLock.notifyAll();
        }
    }

    /**
     * The game ended (its EXIT, the editor's test-play's RETURN TO EDITOR, or after closing the window): the
     * process ends (PcExit: the render thread and the controllers stop first, nothing on the Swing
     * thread, bounded). The window goes with the process.
     */
    @Override
    public void gameExited() {
        exit.now(0);
    }

    /** The render thread: draws each new frame (and, while a notice shows, at least 20 times a second). */
    private void renderLoop() {
        long period = 1_000_000_000L / refreshRate();
        long next = System.nanoTime();
        while (!closing) {
            synchronized (frameLock) {
                if (!newFrame) {
                    try {
                        frameLock.wait(50);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                newFrame = false;
            }
            if (vsync && !trueVsync) {
                // paced to the monitor: show at the next refresh tick
                long now = System.nanoTime();
                if (next < now) next = now;
                long wait = next - now;
                if (wait > 0) {
                    try {
                        Thread.sleep(wait / 1_000_000L, (int) (wait % 1_000_000L));
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                next += period;
            }
            if (closing) return;
            synchronized (renderLock) {
                try {
                    draw();
                } catch (RuntimeException e) {
                    strategy = null; // the window was being rebuilt; try again next frame
                }
            }
        }
    }

    private int refreshRate() {
        try {
            DisplayMode dm = PcWindows.device(frame).getDisplayMode();
            int r = dm.getRefreshRate();
            return r == DisplayMode.REFRESH_RATE_UNKNOWN || r < 30 ? 60 : Math.min(r, 360);
        } catch (RuntimeException e) {
            return 60;
        }
    }

    /** A buffer strategy for the canvas; with V-Sync, one whose flip waits for the screen if Java2D can. */
    private BufferStrategy strategy() {
        if (strategy != null) return strategy;
        if (!canvas.isDisplayable() || canvas.getWidth() <= 0) return null;
        trueVsync = false;
        if (vsync) {
            try {
                Class<?> ext = Class.forName("sun.java2d.pipe.hw.ExtendedBufferCapabilities");
                @SuppressWarnings({"unchecked", "rawtypes"})
                Object on = Enum.valueOf((Class) Class.forName("sun.java2d.pipe.hw.ExtendedBufferCapabilities$VSyncType"), "VSYNC_ON");
                BufferCapabilities base = new BufferCapabilities(new ImageCapabilities(true), new ImageCapabilities(true),
                        BufferCapabilities.FlipContents.UNDEFINED);
                BufferCapabilities caps = (BufferCapabilities) ext.getConstructor(BufferCapabilities.class, on.getClass())
                        .newInstance(base, on);
                canvas.createBufferStrategy(2, caps);
                trueVsync = true;
            } catch (Throwable e) {
                trueVsync = false; // not on this pipeline: paced instead
            }
        }
        if (!trueVsync) canvas.createBufferStrategy(2);
        strategy = canvas.getBufferStrategy();
        return strategy;
    }

    private void draw() {
        BufferStrategy bs = strategy();
        if (bs == null) return;
        int cw = canvas.getWidth(), ch = canvas.getHeight();
        do {
            do {
                Graphics2D g = (Graphics2D) bs.getDrawGraphics();
                try {
                    g.setColor(Color.BLACK);
                    g.fillRect(0, 0, cw, ch);
                    synchronized (frameLock) {
                        BufferedImage img = front;
                        if (img != null) {
                            int[] r = PixelFit.fit(cw, ch, img.getWidth(), img.getHeight(), whole);
                            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);
                            g.drawImage(img, r[0], r[1], r[2], r[3], null);
                        }
                    }
                    drawNotice(g, ch);
                } finally {
                    g.dispose();
                }
            } while (bs.contentsRestored());
            bs.show();
        } while (bs.contentsLost());
        Toolkit.getDefaultToolkit().sync();
    }

    /** A short notice (screenshot saved) in the corner, in the launcher's pixel font, whole pixels. */
    private void drawNotice(Graphics2D g, int ch) {
        String n = notice;
        if (n == null || System.currentTimeMillis() > noticeUntil) return;
        int k = Math.max(1, Math.round(ch / 270f));
        Font f = Java2dGfx.base(1).deriveFont(8f * k);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        g.setFont(f);
        int tw = g.getFontMetrics().stringWidth(n);
        int x = 8 * k, y = 8 * k, w = tw + 12 * k, h = 14 * k;
        g.setColor(new Color(0x020662));
        g.fillRect(x - k, y - k, w + 2 * k, h + 2 * k);
        g.setColor(new Color(0x03A1FB));
        g.fillRect(x, y, w, h);
        g.setColor(new Color(0xFDF24C));
        g.drawString(n, x + 6 * k, y + 11 * k);
    }

    private void notice(String text) {
        notice = text;
        noticeUntil = System.currentTimeMillis() + 2500;
    }

    // ---- F12 ----

    /** Saves the game picture as a PNG (scaled by a whole number, nearest neighbour) in the Pictures folder. */
    void screenshot() {
        BufferedImage src;
        synchronized (frameLock) {
            if (front == null) return;
            src = new BufferedImage(front.getWidth(), front.getHeight(), BufferedImage.TYPE_INT_RGB);
            src.getGraphics().drawImage(front, 0, 0, null);
        }
        int scale = Math.max(1, Math.min(8, prefs.getInt(PrefKeys.LAUNCHER, PcLauncher.SCREENSHOT_SCALE, 2)));
        File dir = paths.pictures;
        String name = "SonicUnleashed-" + new SimpleDateFormat("yyyyMMdd-HHmmss-SSS").format(new Date()) + ".png";
        Thread t = new Thread(() -> {
            try {
                dir.mkdirs();
                ImageIO.write(scaleUp(src, scale), "png", new File(dir, name));
                notice("SCREENSHOT SAVED: " + name.toUpperCase(java.util.Locale.ROOT));
            } catch (Exception e) {
                notice("COULDN'T SAVE THE SCREENSHOT");
            }
        }, "screenshot");
        t.start();
    }

    /** Every pixel {@code s} x {@code s} (nearest neighbour, no blending). */
    static BufferedImage scaleUp(BufferedImage src, int s) {
        int w = src.getWidth(), h = src.getHeight();
        BufferedImage out = new BufferedImage(w * s, h * s, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < h * s; y++)
            for (int x = 0; x < w * s; x++) out.setRGB(x, y, src.getRGB(x / s, y / s));
        return out;
    }
}
