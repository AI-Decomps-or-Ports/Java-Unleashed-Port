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
    /** Window size presets (the window's inside); "auto" is the largest whole-number size that fits. */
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
            return;
        }
        Dimension preset = presetSize(size(p));
        Dimension want = preset != null ? preset : auto;
        Rectangle u = usable(f);
        content.setPreferredSize(new Dimension(Math.min(want.width, u.width), Math.min(want.height, u.height - 40)));
        f.pack();
        f.setLocationRelativeTo(null);
    }

    /** A preset was chosen: the window's inside becomes that size (auto: {@code auto}), centred. */
    static void applySize(JFrame f, java.awt.Component content, Prefs p, Dimension auto) {
        Dimension preset = presetSize(size(p));
        Dimension want = preset != null ? preset : auto;
        Rectangle u = usable(f);
        content.setPreferredSize(new Dimension(Math.min(want.width, u.width), Math.min(want.height, u.height - 40)));
        f.pack();
        f.setLocationRelativeTo(null);
    }

    /** Remembers a window's place (only for a plain window, not fullscreen or minimized). */
    static void remember(JFrame f, Prefs p, String key) {
        if (f.isUndecorated() || (f.getExtendedState() & JFrame.ICONIFIED) != 0 || !f.isShowing()) return;
        String v = formatBounds(f.getBounds());
        if (!v.equals(p.getString(PrefKeys.DISPLAY, key, null))) p.putString(PrefKeys.DISPLAY, key, v);
    }

    /**
     * Shows the window in {@code mode} on its current screen: a decorated window at {@code windowed},
     * a borderless window covering the screen, or exclusive fullscreen on that screen's device.
     */
    static void show(JFrame f, String mode, Rectangle windowed) {
        GraphicsDevice dev = device(f);
        if (dev.getFullScreenWindow() == f) dev.setFullScreenWindow(null);
        Rectangle screen = dev.getDefaultConfiguration().getBounds();
        boolean bare = !WINDOW.equals(mode);
        f.dispose(); // decorations can only change while the window is not shown
        f.setUndecorated(bare);
        f.setBounds(bare ? screen : windowed);
        f.setVisible(true);
        if (FULLSCREEN.equals(mode) && dev.isFullScreenSupported()) dev.setFullScreenWindow(f);
    }
}
