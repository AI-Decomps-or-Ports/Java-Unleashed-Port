package unleashed.pc;

import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.util.Locale;
import javax.swing.JFrame;
import unleashed.launcher.PrefKeys;
import unleashed.launcher.Prefs;

/**
 * The launcher's and the game's windows: the screen mode (a window, borderless fullscreen, or
 * exclusive fullscreen), the window size presets, and the window's last size, place and monitor
 * (remembered per window in the "display" settings, used again if that place is still on a screen).
 */
final class PcWindows {
    static final String MODE = "screen_mode", SIZE = "window_size", VSYNC = "vsync";
    static final String WINDOW = "window", BORDERLESS = "borderless", FULLSCREEN = "fullscreen";
    /** Window size presets (the window's inside); "auto" is the largest whole-number size that fits the screen. */
    static final String[] SIZES = {"auto", "1280x720", "1600x900", "1920x1080", "2560x1440"};

    private PcWindows() {}

    /** The screen mode; the first prototype's "fullscreen" true reads as borderless. */
    static String mode(Prefs p) {
        String m = p.getString(PrefKeys.DISPLAY, MODE, null);
        if (WINDOW.equals(m) || BORDERLESS.equals(m) || FULLSCREEN.equals(m)) return m;
        return p.getBoolean(PrefKeys.DISPLAY, PrefKeys.FULLSCREEN, false) ? BORDERLESS : WINDOW;
    }

    /** The fullscreen kind F11 switches to: the last one chosen (borderless at first). */
    static String fullscreenKind(Prefs p) {
        return FULLSCREEN.equals(p.getString(PrefKeys.DISPLAY, "last_fullscreen", BORDERLESS)) ? FULLSCREEN : BORDERLESS;
    }

    /** Saves the screen mode (and which fullscreen kind F11 uses). */
    static void saveMode(Prefs p, String m) {
        p.putString(PrefKeys.DISPLAY, MODE, m);
        if (!WINDOW.equals(m)) p.putString(PrefKeys.DISPLAY, "last_fullscreen", m);
    }

    static String nextMode(String m) {
        return WINDOW.equals(m) ? BORDERLESS : BORDERLESS.equals(m) ? FULLSCREEN : WINDOW;
    }

    static String label(String mode) {
        return mode.toUpperCase(Locale.ROOT);
    }

    static String size(Prefs p) {
        String s = p.getString(PrefKeys.DISPLAY, SIZE, "auto");
        for (String k : SIZES) if (k.equals(s)) return s;
        return "auto";
    }

    static String nextSize(String s) {
        for (int i = 0; i < SIZES.length; i++) if (SIZES[i].equals(s)) return SIZES[(i + 1) % SIZES.length];
        return SIZES[0];
    }

    /** A preset's inside size, or null for auto. */
    static Dimension presetSize(String s) {
        int x = s.indexOf('x');
        if (x <= 0) return null;
        try {
            return new Dimension(Integer.parseInt(s.substring(0, x)), Integer.parseInt(s.substring(x + 1)));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** "x,y,w,h" to a rectangle, or null. */
    static Rectangle parseBounds(String v) {
        if (v == null) return null;
        String[] p = v.split(",");
        if (p.length != 4) return null;
        try {
            Rectangle r = new Rectangle(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()),
                    Integer.parseInt(p[2].trim()), Integer.parseInt(p[3].trim()));
            return r.width >= 200 && r.height >= 150 ? r : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String formatBounds(Rectangle r) {
        return r.x + "," + r.y + "," + r.width + "," + r.height;
    }

    /** True if the middle of {@code r} is on one of {@code screens} (so a saved place on an unplugged monitor is dropped). */
    static boolean onAScreen(Rectangle r, Rectangle[] screens) {
        int cx = r.x + r.width / 2, cy = r.y + Math.min(r.height / 2, 40);
        for (Rectangle s : screens) if (s.contains(cx, cy)) return true;
        return false;
    }

    static Rectangle[] screens() {
        GraphicsDevice[] ds = GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices();
        Rectangle[] r = new Rectangle[ds.length];
        for (int i = 0; i < ds.length; i++) r[i] = ds[i].getDefaultConfiguration().getBounds();
        return r;
    }

    /**
     * The launcher's screen when it started the game ("x,y,w,h" in the display settings): a game
     * window with no remembered place opens there, not always on the main monitor.
     */
    static final String LAUNCHER_SCREEN = "launcher_screen";

    /**
     * The screen a window opens on: the one its remembered place ({@code key}) is on, else the one
     * whose bounds are saved under {@code fallbackKey} (if that monitor is still there), else the main one.
     */
    static GraphicsConfiguration openingScreen(Prefs p, String key, String fallbackKey) {
        GraphicsDevice[] ds;
        try {
            ds = GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices();
        } catch (RuntimeException e) {
            return null;
        }
        Rectangle[] r = new Rectangle[ds.length];
        for (int i = 0; i < ds.length; i++) r[i] = ds[i].getDefaultConfiguration().getBounds();
        int i = openingScreen(parseBounds(p.getString(PrefKeys.DISPLAY, key, null)),
                fallbackKey == null ? null : parseBounds(p.getString(PrefKeys.DISPLAY, fallbackKey, null)), r);
        return i >= 0 ? ds[i].getDefaultConfiguration() : null;
    }

    /** Which of {@code screens} a window opens on (see above), or -1 for the main one (unit-tested). */
    static int openingScreen(Rectangle saved, Rectangle fallback, Rectangle[] screens) {
        if (saved != null && onAScreen(saved, screens)) {
            int cx = saved.x + saved.width / 2, cy = saved.y + Math.min(saved.height / 2, 40);
            for (int i = 0; i < screens.length; i++) if (screens[i].contains(cx, cy)) return i;
        }
        if (fallback != null) for (int i = 0; i < screens.length; i++) if (screens[i].equals(fallback)) return i;
        return -1;
    }

    /**
     * The window's inside size for "auto": the picture times the largest whole number that fits the
     * usable part of the screen (without the taskbar, the title bar and the borders). Sharp at either
     * PIXELS choice, and as big as the screen allows (a 1366x768 laptop gets 3x, not 2x).
     */
    static Dimension autoInside(JFrame f, int w, int h) {
        Rectangle u = usable(f);
        Insets in = frameInsets(f);
        int s = PixelFit.wholeScale(u.width - in.left - in.right, u.height - in.top - in.bottom, w, h);
        return new Dimension(w * s, h * s);
    }

    /** A decorated window's borders; before it is shown some systems don't know them yet, so Windows' usual ones. */
    static Insets frameInsets(JFrame f) {
        if (!f.isDisplayable()) f.addNotify();
        Insets in = f.getInsets();
        if (in == null || in.top <= 0) return new Insets(31, 8, 8, 8);
        return in;
    }

    /** True if the window is maximized (both ways). */
    static boolean maximized(JFrame f) {
        return (f.getExtendedState() & JFrame.MAXIMIZED_BOTH) == JFrame.MAXIMIZED_BOTH;
    }

    /** The device the window is (mostly) on. */
    static GraphicsDevice device(JFrame f) {
        GraphicsConfiguration gc = f.getGraphicsConfiguration();
        return gc != null ? gc.getDevice() : GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
    }

    /** The usable area of the screen a window is on (without the taskbar). */
    static Rectangle usable(JFrame f) {
        GraphicsConfiguration gc = f.getGraphicsConfiguration();
        Rectangle b = gc.getBounds();
        Insets in = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        return new Rectangle(b.x + in.left, b.y + in.top, b.width - in.left - in.right, b.height - in.top - in.bottom);
    }

    /**
     * Sizes and places a packed window: its remembered place if still on a screen and no preset was
     * chosen since, else the preset (or {@code auto}: the content size given) centred.
     */
    static void place(JFrame f, java.awt.Component content, Prefs p, String key, Dimension auto) {
        Rectangle saved = parseBounds(p.getString(PrefKeys.DISPLAY, key, null));
        if (saved != null && onAScreen(saved, screens())) {
            f.setBounds(saved);
        } else {
            applySize(f, content, p, auto);
        }
        if (p.getBoolean(PrefKeys.DISPLAY, key + MAXIMIZED, false)) f.setExtendedState(JFrame.MAXIMIZED_BOTH);
    }

    /** A preset was chosen: the window's inside becomes that size (auto: {@code auto}), centred on its screen. */
    static void applySize(JFrame f, java.awt.Component content, Prefs p, Dimension auto) {
        Dimension preset = presetSize(size(p));
        Dimension want = preset != null ? preset : auto;
        Rectangle u = usable(f);
        Insets in = frameInsets(f);
        content.setPreferredSize(new Dimension(Math.min(want.width, u.width - in.left - in.right),
                Math.min(want.height, u.height - in.top - in.bottom)));
        f.pack();
        // centred on the window's own screen (setLocationRelativeTo(null) would use the main monitor)
        Rectangle b = f.getBounds();
        f.setLocation(u.x + Math.max(0, (u.width - b.width) / 2), u.y + Math.max(0, (u.height - b.height) / 2));
    }

    /** Settings key suffix: the window was maximized (its place is then the size it had before). */
    static final String MAXIMIZED = "_maximized";

    /**
     * Remembers a window's place (only for a plain window, not fullscreen or minimized); a maximized
     * window keeps the place it had before and remembers that it was maximized.
     */
    static void remember(JFrame f, Prefs p, String key) {
        if (f.isUndecorated() || (f.getExtendedState() & JFrame.ICONIFIED) != 0 || !f.isShowing()) return;
        boolean max = maximized(f);
        if (max != p.getBoolean(PrefKeys.DISPLAY, key + MAXIMIZED, false)) p.putBoolean(PrefKeys.DISPLAY, key + MAXIMIZED, max);
        if (max) return;
        String v = formatBounds(f.getBounds());
        if (!v.equals(p.getString(PrefKeys.DISPLAY, key, null))) p.putString(PrefKeys.DISPLAY, key, v);
    }

    /**
     * Shows the window in {@code mode} on its current screen: a decorated window at {@code windowed}
     * (maximized again if it was), a borderless window covering the whole screen (no title bar, over
     * the taskbar), or exclusive fullscreen on that screen's device.
     *
     * <p>A maximized window is made normal first: a frame shown again keeps its maximized state, and
     * on Windows it would then come back maximized to the screen's work area (or keep the title bar's
     * place) instead of covering the screen. Windows hides the taskbar while the active window covers
     * the whole monitor.
     */
    static void show(JFrame f, String mode, Rectangle windowed, boolean maximized) {
        GraphicsDevice dev = device(f);
        if (dev.getFullScreenWindow() == f) dev.setFullScreenWindow(null);
        Rectangle screen = dev.getDefaultConfiguration().getBounds();
        boolean bare = !WINDOW.equals(mode);
        f.dispose(); // decorations can only change while the window is not shown
        f.setExtendedState(JFrame.NORMAL);
        f.setUndecorated(bare);
        f.setBounds(bare ? screen : windowed);
        if (!bare && maximized) f.setExtendedState(JFrame.MAXIMIZED_BOTH);
        f.setVisible(true);
        if (FULLSCREEN.equals(mode) && dev.isFullScreenSupported()) dev.setFullScreenWindow(f);
        if (bare) f.toFront();
    }
}
