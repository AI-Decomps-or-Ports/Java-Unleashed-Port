package unleashed.pc;

import com.studiohartman.jamepad.ControllerManager;
import com.studiohartman.jamepad.ControllerState;
import unleashed.launcher.Ui;

/**
 * Game controllers through Jamepad (SDL2's GameController database: Xbox, PlayStation, Switch Pro and
 * many others, on Windows, macOS and Linux; natives bundled in its jar). Polled 120 times a second on
 * its own thread. In the game the buttons become the game's keys, the same as the Android app's
 * defaults (unleashed.android.input.KeyMap): D-pad / left stick 2 8 4 6, A 5 (boost, confirm), B 2
 * (jump), X / Y 1 / 3 (diagonal jumps), LB / RB 7 / 9, LT 8, RT 5, Start the left soft key, Back /
 * Select the right soft key (pause). In the launcher they move the selection (A / Start OK, B / Back
 * back). If the library can't load on this computer, controllers are simply not read.
 */
final class Gamepads implements Runnable {
    interface Sink {
        /** In the game: controller input {@code source} now holds game key {@code code} (0 none). */
        void game(String source, int code);

        /** In the launcher: a navigation key (Ui.NAV_*) was pressed. Called on the polling thread. */
        void nav(int navKey);
    }

    static final int MAX = 4;
    private static final float STICK = 0.5f;
    private static final int K1 = 49, K2 = 50, K3 = 51, K4 = 52, K5 = 53, K6 = 54, K7 = 55, K8 = 56, K9 = 57;

    private final ControllerManager manager;
    private final Sink sink;
    private final boolean[][] lastNav = new boolean[MAX][6];
    private volatile boolean running = true;

    private Gamepads(ControllerManager m, Sink sink) {
        this.manager = m;
        this.sink = sink;
    }

    /** Starts reading controllers; null if that isn't possible here (the reason is logged). */
    static Gamepads start(Sink sink) {
        try {
            ControllerManager m = new ControllerManager();
            m.initSDLGamepad();
            Gamepads g = new Gamepads(m, sink);
            Thread t = new Thread(g, "gamepads");
            t.setDaemon(true);
            t.start();
            return g;
        } catch (Throwable e) {
            System.err.println("controllers: not available (" + e + ")");
            return null;
        }
    }

    void stop() {
        running = false;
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

    private void poll(int i, ControllerState s) {
        boolean on = s != null && s.isConnected;
        // Jamepad reports the sticks' Y with up positive
        boolean up = on && (s.dpadUp || s.leftStickY > STICK);
        boolean down = on && (s.dpadDown || s.leftStickY < -STICK);
        boolean left = on && (s.dpadLeft || s.leftStickX < -STICK);
        boolean right = on && (s.dpadRight || s.leftStickX > STICK);
        String p = "pad" + i + ":";
        sink.game(p + "up", up ? K2 : 0);
        sink.game(p + "down", down ? K8 : 0);
        sink.game(p + "left", left ? K4 : 0);
        sink.game(p + "right", right ? K6 : 0);
        sink.game(p + "a", on && s.a ? K5 : 0);
        sink.game(p + "b", on && s.b ? K2 : 0);
        sink.game(p + "x", on && s.x ? K1 : 0);
        sink.game(p + "y", on && s.y ? K3 : 0);
        sink.game(p + "lb", on && s.lb ? K7 : 0);
        sink.game(p + "rb", on && s.rb ? K9 : 0);
        sink.game(p + "lt", on && s.leftTrigger > STICK ? K8 : 0);
        sink.game(p + "rt", on && s.rightTrigger > STICK ? K5 : 0);
        sink.game(p + "start", on && s.start ? PcKeyMap.SOFT_LEFT : 0);
        sink.game(p + "back", on && s.back ? PcKeyMap.SOFT_RIGHT : 0);
        boolean[] nav = {up, down, left, right, on && (s.a || s.start), on && (s.b || s.back)};
        int[] keys = {Ui.NAV_UP, Ui.NAV_DOWN, Ui.NAV_LEFT, Ui.NAV_RIGHT, Ui.NAV_OK, Ui.NAV_BACK};
        for (int k = 0; k < nav.length; k++) {
            if (nav[k] && !lastNav[i][k]) sink.nav(keys[k]);
            lastNav[i][k] = nav[k];
        }
    }
}
