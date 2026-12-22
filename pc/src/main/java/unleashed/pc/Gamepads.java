package unleashed.pc;

import com.studiohartman.jamepad.ControllerManager;
import com.studiohartman.jamepad.ControllerState;
import unleashed.launcher.Ui;

/**
 * Game controllers through Jamepad (SDL2's GameController database: Xbox, PlayStation, Switch Pro and
 * many others, on Windows, macOS and Linux; natives bundled in its jar). Polled 120 times a second on
 * its own thread. In the game the buttons become the game's keys through the player's {@link PadMap}
 * (the Android defaults unless changed on SETTINGS > CONTROLLER); the left stick follows the D-pad's
 * bindings. In the launcher they move the selection (A / Start choose, B / Back go back, Y is the
 * screen's second action, LB / RB the previous / next tab) and report raw presses (for binding a
 * button). If the library can't load on this computer, controllers are simply not read.
 */
final class Gamepads implements Runnable {
    interface Sink {
        /** In the game: controller input {@code source} now holds game key {@code code} (0 none). */
        void game(String source, int code);

        /** In the launcher: a navigation key (Ui.NAV_*) was pressed. Called on the polling thread. */
        void nav(int navKey);

        /** A button (PadMap.BUTTONS name) went down. Called on the polling thread. */
        default void button(String name) {}

        /** A button went down on a controller of SDL type {@code type} (null if not known; BUTTON STYLE: AUTO). */
        default void used(String type) {}
    }

    static final int MAX = 4;
    private static final float STICK = 0.5f;
    private static final int[] NAV = {Ui.NAV_UP, Ui.NAV_DOWN, Ui.NAV_LEFT, Ui.NAV_RIGHT, Ui.NAV_OK, Ui.NAV_BACK, Ui.NAV_ALT,
        Ui.NAV_PREV_TAB, Ui.NAV_NEXT_TAB};

    static final String MAPPINGS = "/unleashed/pc/pad-mappings.txt";

    private final ControllerManager manager;
    private final Sink sink;
    private volatile PadMap map;
    private final boolean[][] lastNav = new boolean[MAX][NAV.length];
    private final boolean[][] lastButton = new boolean[MAX][PadMap.BUTTONS.length];
    private volatile boolean running = true;
    private Thread thread;

    private Gamepads(ControllerManager m, Sink sink, PadMap map) {
        this.manager = m;
        this.sink = sink;
        this.map = map;
    }

    /** Starts reading controllers; null if that isn't possible here (the reason is logged). */
    static Gamepads start(Sink sink, PadMap map) {
        try {
            // SDL's built-in mappings; the named file only keeps Jamepad from looking for a missing one
            ControllerManager m = new ControllerManager(new com.studiohartman.jamepad.Configuration(), MAPPINGS);
            m.initSDLGamepad();
            Gamepads g = new Gamepads(m, sink, map);
            Thread t = new Thread(g, "gamepads");
            t.setDaemon(true);
            g.thread = t;
            t.start();
            return g;
        } catch (Throwable e) {
            System.err.println("controllers: not available (" + e + ")");
            return null;
        }
    }

    /** The bindings changed (SETTINGS > CONTROLLER). */
    void setMap(PadMap m) {
        map = m;
    }

    void stop() {
        running = false;
    }

    /**
     * Stops reading and waits (at most {@code ms}) for the thread to let go of SDL itself (quitSDLGamepad on
     * the thread that used it), so the process never ends with SDL in the middle of a read.
     */
    void stopAndWait(long ms) {
        running = false;
        Thread t = thread;
        if (t == null || t == Thread.currentThread()) return;
        try {
            t.join(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void run() {
        try {
            while (running) {
                manager.update();
                for (int i = 0; i < MAX; i++) poll(i, manager.getState(i));
                Thread.sleep(8);
            }
        } catch (Throwable e) {
            System.err.println("controllers: stopped (" + e + ")");
        } finally {
            for (int i = 0; i < MAX; i++) poll(i, null);
            try {
                manager.quitSDLGamepad();
            } catch (Throwable ignored) {
                // closing anyway
            }
        }
    }

    /** Which of PadMap.BUTTONS are down (the stick counts as the D-pad). */
    static boolean[] pressed(ControllerState s) {
        boolean on = s != null && s.isConnected;
        boolean[] p = new boolean[PadMap.BUTTONS.length];
        if (!on) return p;
        // Jamepad reports the sticks' Y with up positive
        boolean[] v = {s.a, s.b, s.x, s.y, s.lb, s.rb, s.leftTrigger > STICK, s.rightTrigger > STICK, s.start, s.back,
            s.dpadUp || s.leftStickY > STICK, s.dpadDown || s.leftStickY < -STICK,
            s.dpadLeft || s.leftStickX < -STICK, s.dpadRight || s.leftStickX > STICK};
        System.arraycopy(v, 0, p, 0, p.length);
        return p;
    }

    private void poll(int i, ControllerState s) {
        boolean[] p = pressed(s);
        PadMap m = map;
        String prefix = "pad" + i + ":";
        for (int b = 0; b < p.length; b++) {
            String name = PadMap.BUTTONS[b];
            sink.game(prefix + name, p[b] ? m.get(name) : 0);
            if (p[b] && !lastButton[i][b]) {
                sink.button(name);
                sink.used(s == null ? null : s.controllerType);
            }
            lastButton[i][b] = p[b];
        }
        // launcher navigation: D-pad / stick, A or Start, B or Back, Y, LB / RB (the previous / next tab)
        boolean[] nav = {p[10], p[11], p[12], p[13], p[0] || p[8], p[1] || p[9], p[3], p[4], p[5]};
        for (int k = 0; k < nav.length; k++) {
            if (nav[k] && !lastNav[i][k]) sink.nav(NAV[k]);
            lastNav[i][k] = nav[k];
        }
    }
}
