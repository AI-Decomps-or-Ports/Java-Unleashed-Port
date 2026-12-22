package javax.microedition.lcdui;

import javax.microedition.midlet.MIDlet;

/**
 * MIDP Display: the one screen. Its pixels are an ARGB framebuffer that each paint draws into and
 * that is then handed to the platform ({@code unleashed.port.Host.present}).
 *
 * <p>Threading: everything that calls into the application's Displayable (paint, key events,
 * showNotify, hideNotify, sizeChanged, and the MIDlet lifecycle calls made by the shim's event
 * thread) runs while holding {@link #LOCK}, so they never overlap, as MIDP guarantees.
 * {@link #setCurrent} takes effect at once (MIDP allows that), calling hideNotify on the old
 * displayable and sizeChanged (if the size changed since it last knew) then showNotify on the
 * new one, and requests a full repaint.
 */
public class Display {
    /** Serializes paint, events and lifecycle calls (see the class comment). */
    static final Object LOCK = new Object();

    public static final int LIST_ELEMENT = 1;
    public static final int CHOICE_GROUP_ELEMENT = 2;
    public static final int ALERT = 3;
    public static final int COLOR_BACKGROUND = 0;
    public static final int COLOR_FOREGROUND = 1;
    public static final int COLOR_HIGHLIGHTED_BACKGROUND = 2;
    public static final int COLOR_HIGHLIGHTED_FOREGROUND = 3;
    public static final int COLOR_BORDER = 4;
    public static final int COLOR_HIGHLIGHTED_BORDER = 5;

    static int screenWidth = 176;
    static int screenHeight = 220;
    /** The screen: screenWidth * screenHeight opaque ARGB pixels; kept between frames. */
    static int[] framebuffer = newFramebuffer(screenWidth, screenHeight);
    /**
     * PORT (ART: MOBILE JAVA, docs/ART.md): the screen is drawn at renderNum/renderDen times the game's
     * size (5/4 for the 240x320 art at its own pixel size); 1/1 = the plain MIDP screen.
     */
    static int renderNum = 1, renderDen = 1;

    /** Device pixels of the framebuffer for a game size of {@code v}. */
    static int devSize(int v) {
        return (int) ((long) v * renderNum / renderDen);
    }
    /** False while the application is in the background (paused). */
    static boolean foreground = true;

    private static Display instance;

    private Displayable current;

    private Display() {
    }

    public static Display getDisplay(MIDlet m) {
        if (m == null) {
            throw new NullPointerException();
        }
        return get();
    }

    static synchronized Display get() {
        if (instance == null) {
            instance = new Display();
        }
        return instance;
    }

    public Displayable getCurrent() {
        return current;
    }

    public void setCurrent(Displayable next) {
        if (next == null) {
            return; // MIDP: may move the application to the background; the shim ignores it
        }
        synchronized (LOCK) {
            if (next == current) {
                return;
            }
            Displayable old = current;
            current = next;
            if (old != null && old.shownNotified) {
                old.shownNotified = false;
                old.notifyHidden();
            }
            if (foreground) {
                show(next);
            }
        }
    }

    public boolean isColor() {
        return true;
    }

    public int numColors() {
        return 1 << 24;
    }

    public int numAlphaLevels() {
        return 256;
    }

    public boolean vibrate(int duration) {
        if (duration < 0) {
            throw new IllegalArgumentException();
        }
        return false;
    }

    public boolean flashBacklight(int duration) {
        if (duration < 0) {
            throw new IllegalArgumentException();
        }
        return false;
    }

    public int getColor(int colorSpecifier) {
        switch (colorSpecifier) {
            case COLOR_BACKGROUND: return 0xFFFFFF;
            case COLOR_FOREGROUND: return 0x000000;
            case COLOR_HIGHLIGHTED_BACKGROUND: return 0x000000;
            case COLOR_HIGHLIGHTED_FOREGROUND: return 0xFFFFFF;
            case COLOR_BORDER: return 0x000000;
            case COLOR_HIGHLIGHTED_BORDER: return 0x000000;
            default: throw new IllegalArgumentException();
        }
    }

    public int getBorderStyle(boolean highlighted) {
        return highlighted ? Graphics.SOLID : Graphics.SOLID;
    }

    public int getBestImageWidth(int imageType) {
        return screenWidth;
    }

    public int getBestImageHeight(int imageType) {
        return screenHeight;
    }

    /** Runs {@code r} on the event thread, after the events already queued. */
    public void callSerially(Runnable r) {
        EventQueue.post(r);
    }

    // ---------------------------------------------------------------- shim internals

    /** Shows {@code d} (holding LOCK): sizeChanged if needed, showNotify, full repaint. */
    private static void show(Displayable d) {
        if (d.knownWidth != screenWidth || d.knownHeight != screenHeight) {
            d.knownWidth = screenWidth;
            d.knownHeight = screenHeight;
            d.sizeChanged(screenWidth, screenHeight);
        }
        d.shownNotified = true;
        d.notifyShown();
        if (d instanceof Canvas) {
            ((Canvas) d).repaint();
        }
    }

    static boolean isShownNow(Displayable d) {
        Display display = instance;
        return display != null && display.current == d && foreground && d.shownNotified;
    }

    static int[] newFramebuffer(int w, int h) {
        int[] fb = new int[w * h];
        java.util.Arrays.fill(fb, 0xFFFFFFFF);
        return fb;
    }

    /**
     * Paints {@code canvas}'s pending repaint into the framebuffer and presents it, if it is the
     * shown displayable. With {@code minAgeMs} > 0 only a request at least that old is painted.
     */
    static void service(Canvas canvas, long minAgeMs) {
        synchronized (LOCK) {
            Display display = instance;
            if (display == null || display.current != canvas || !foreground || !canvas.shownNotified) {
                return;
            }
            int[] r = canvas.takeRepaint(minAgeMs);
            if (r == null) {
                return;
            }
            Graphics g = new Graphics(framebuffer, devSize(screenWidth), devSize(screenHeight), null, renderNum, renderDen);
            g.setClip(r[0], r[1], r[2], r[3]);
            try {
                canvas.paint(g);
            } catch (RuntimeException e) {
                // MIDP: an exception thrown by paint does not reach the caller of serviceRepaints.
                e.printStackTrace();
            }
            unleashed.port.Host host = unleashed.port.Port.host();
            if (host != null) {
                if (HudLayer.supported) {
                    // PORT (HUD layer): the MOBILE HUD over this frame (null: none), before the frame itself
                    int[] hud = HudLayer.visible();
                    host.presentHud(hud, HudLayer.lw, HudLayer.lh);
                }
                host.present(framebuffer, devSize(screenWidth), devSize(screenHeight));
            }
        }
    }

    /** Event thread: paints a repaint request that no serviceRepaints took care of. */
    static void serviceStale(long minAgeMs) {
        Display display = instance;
        if (display == null) {
            return;
        }
        Displayable d = display.current;
        if (d instanceof Canvas) {
            service((Canvas) d, minAgeMs);
        }
    }

    /** Holding LOCK: delivers a key event to the shown canvas. type 0 = pressed, 1 = released, 2 = repeated. */
    static void deliverKey(int type, int keyCode) {
        Display display = instance;
        if (display == null || !foreground) {
            return;
        }
        Displayable d = display.current;
        if (!(d instanceof Canvas) || !d.shownNotified) {
            return;
        }
        Canvas c = (Canvas) d;
        if (type == 0) {
            c.keyPressed(keyCode);
        } else if (type == 1) {
            c.keyReleased(keyCode);
        } else {
            c.keyRepeated(keyCode);
        }
    }

    /** Holding LOCK: the application went to the background or came back. */
    static void setForeground(boolean fg) {
        if (fg == foreground) {
            return;
        }
        foreground = fg;
        Display display = instance;
        Displayable d = display == null ? null : display.current;
        if (d == null) {
            return;
        }
        if (!fg) {
            if (d.shownNotified) {
                d.shownNotified = false;
                d.notifyHidden();
            }
        } else {
            show(d);
        }
    }

    /** Holding LOCK: the screen changed size; the shown displayable gets sizeChanged at once. */
    static void resize(int w, int h) {
        if (w <= 0 || h <= 0) {
            throw new IllegalArgumentException("screen size " + w + "x" + h);
        }
        if (w == screenWidth && h == screenHeight) {
            return;
        }
        screenWidth = w;
        screenHeight = h;
        framebuffer = newFramebuffer(devSize(w), devSize(h));
        HudLayer.clear(); // PORT (HUD layer): drawn again at the new size
        Display display = instance;
        Displayable d = display == null ? null : display.current;
        if (d != null && foreground && d.shownNotified) {
            d.knownWidth = w;
            d.knownHeight = h;
            d.sizeChanged(w, h);
            if (d instanceof Canvas) {
                ((Canvas) d).repaint();
            }
        }
    }
}
