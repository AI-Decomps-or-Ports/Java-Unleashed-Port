package unleashed.port;

import javax.microedition.lcdui.DisplayAccess;
import javax.microedition.media.MediaAccess;
import javax.microedition.midlet.MIDlet;
import javax.microedition.midlet.MIDletAccess;

/**
 * Internal: the lifecycle behind {@link Port}, and the way back from the MIDlet
 * ({@link #midletDestroyed}). Platforms use Port, not this class.
 *
 * <p>Every lifecycle call (startApp, pauseApp, destroyApp) and every key event runs on the
 * shim's event thread, holding the display lock, so none of them overlaps a paint.
 */
public final class Shim {
    private static final int NOT_STARTED = 0;
    private static final int ACTIVE = 1;
    private static final int PAUSED = 2;
    private static final int DESTROYED = 3;

    private static int state = NOT_STARTED;
    private static MIDlet midlet;
    private static boolean exitReported;

    private Shim() {
    }

    static synchronized void start(final Host host) {
        if (state != NOT_STARTED) {
            throw new IllegalStateException("the game was already started in this process");
        }
        state = ACTIVE;
        DisplayAccess.init(host.screenWidth(), host.screenHeight());
        DisplayAccess.startEventThread();
        final String className = midletClassName(host);
        DisplayAccess.post(new Runnable() {
            public void run() {
                try {
                    midlet = MIDletAccess.create(className);
                    MIDletAccess.startApp(midlet);
                } catch (Throwable t) {
                    System.err.println("Could not start MIDlet " + className);
                    t.printStackTrace();
                    midletDestroyed();
                }
            }
        });
    }

    /** The class named in MIDlet-1 ("name, icon, class"), or GloftSOUN. */
    private static String midletClassName(Host host) {
        String spec = host.appProperty("MIDlet-1");
        if (spec != null) {
            int last = spec.lastIndexOf(',');
            if (last >= 0) {
                String name = spec.substring(last + 1).trim();
                if (name.length() > 0) {
                    return name;
                }
            }
        }
        return "GloftSOUN";
    }

    static void pause() {
        DisplayAccess.post(new Runnable() {
            public void run() {
                synchronized (Shim.class) {
                    if (state != ACTIVE || midlet == null) {
                        return;
                    }
                    state = PAUSED;
                }
                MediaAccess.suspendAll();
                DisplayAccess.setForeground(false);
                MIDletAccess.pauseApp(midlet);
            }
        });
    }

    static void resume() {
        DisplayAccess.post(new Runnable() {
            public void run() {
                synchronized (Shim.class) {
                    if (state != PAUSED || midlet == null) {
                        return;
                    }
                    state = ACTIVE;
                }
                try {
                    MIDletAccess.startApp(midlet);
                } catch (Throwable t) {
                    t.printStackTrace();
                }
                DisplayAccess.setForeground(true);
                MediaAccess.resumeAll();
            }
        });
    }

    static void stop() {
        DisplayAccess.post(new Runnable() {
            public void run() {
                synchronized (Shim.class) {
                    if (state == DESTROYED || state == NOT_STARTED || midlet == null) {
                        return;
                    }
                }
                try {
                    MIDletAccess.destroyApp(midlet, true);
                } catch (Throwable t) {
                    t.printStackTrace();
                }
            }
        });
    }

    static void sizeChanged() {
        DisplayAccess.post(new Runnable() {
            public void run() {
                Host host = Port.host();
                if (host != null) {
                    DisplayAccess.resize(host.screenWidth(), host.screenHeight());
                }
            }
        });
    }

    /** Called by MIDlet.notifyDestroyed (on any thread): stop the events and tell the platform. */
    public static void midletDestroyed() {
        synchronized (Shim.class) {
            state = DESTROYED;
            if (exitReported) {
                return;
            }
            exitReported = true;
        }
        DisplayAccess.stopEventThread();
        Host host = Port.host();
        if (host != null) {
            host.exit();
        }
    }
}
