package javax.microedition.lcdui;

import java.util.LinkedList;

/**
 * The shim's event thread (MIDP's "system" thread): runs queued events one at a time while
 * holding {@link Display#LOCK}, and paints repaint requests that nobody serviced within
 * {@link #STALE_REPAINT_MS}.
 */
final class EventQueue implements Runnable {
    /** A repaint request older than this is painted by the event thread. */
    static final long STALE_REPAINT_MS = 100;

    private static final LinkedList<Runnable> queue = new LinkedList<Runnable>();
    private static Thread thread;
    private static boolean running;

    private EventQueue() {
    }

    static void start() {
        synchronized (queue) {
            if (running) {
                return;
            }
            running = true;
            thread = new Thread(new EventQueue(), "j2me-events");
            thread.setDaemon(true);
            thread.start();
        }
    }

    /** Stops the thread after the events already queued. */
    static void stop() {
        synchronized (queue) {
            running = false;
            queue.notifyAll();
        }
    }

    /** True while the event thread takes events (false before start and after {@link #stop}). */
    static boolean isRunning() {
        synchronized (queue) {
            return running && thread != null && thread.isAlive();
        }
    }

    static boolean isEventThread() {
        return Thread.currentThread() == thread;
    }

    static void post(Runnable r) {
        if (r == null) {
            throw new NullPointerException();
        }
        synchronized (queue) {
            queue.addLast(r);
            queue.notifyAll();
        }
    }

    public void run() {
        while (true) {
            Runnable next = null;
            synchronized (queue) {
                if (queue.isEmpty()) {
                    if (!running) {
                        return;
                    }
                    try {
                        queue.wait(20);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                if (!queue.isEmpty()) {
                    next = queue.removeFirst();
                } else if (!running) {
                    return;
                }
            }
            if (next != null) {
                synchronized (Display.LOCK) {
                    try {
                        next.run();
                    } catch (Throwable t) {
                        t.printStackTrace();
                    }
                }
            }
            try {
                Display.serviceStale(STALE_REPAINT_MS);
            } catch (Throwable t) {
                t.printStackTrace();
            }
        }
    }
}
