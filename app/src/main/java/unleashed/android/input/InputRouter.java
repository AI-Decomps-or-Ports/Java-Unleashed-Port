package unleashed.android.input;

import java.util.HashMap;
import java.util.Map;

/**
 * Merges every input source (keys, d-pads, sticks, hats, touch) into presses and releases of MIDP
 * key codes. Each source is held at most once (key repeats are ignored), and a MIDP key is pressed
 * when the first source holding it goes down and released when the last one goes up, so a d-pad and
 * a stick (or a touch button) pressing the same key don't release each other. Thread-safe.
 */
public final class InputRouter {
    /** Where the merged key events go (the game: {@code Port.keyPressed/keyReleased}). */
    public interface Sink {
        void key(int midpCode, boolean down);
    }

    // Source ids: kind in the top bits, so the kinds never collide.
    private static final long KIND_KEY = 1L << 56;
    private static final long KIND_AXIS = 2L << 56;
    private static final long KIND_TOUCH = 3L << 56;

    /** A physical key of an input device. */
    public static long keySource(int deviceId, int androidKeyCode) {
        return KIND_KEY | ((deviceId & 0xFFFFFFFFL) << 16) | (androidKeyCode & 0xFFFF);
    }

    /** A virtual key made from an axis (stick or hat direction, analog trigger) of an input device. */
    public static long axisSource(int deviceId, int virtualKeyCode) {
        return KIND_AXIS | ((deviceId & 0xFFFFFFFFL) << 16) | (virtualKeyCode & 0xFFFF);
    }

    /** A touch control holding {@code midpCode}. */
    public static long touchSource(int midpCode) {
        return KIND_TOUCH | (midpCode & 0xFFFFFFFFL);
    }

    private final Sink sink;
    /** Source → the MIDP code it holds. */
    private final Map<Long, Integer> held = new HashMap<>();
    /** MIDP code → how many sources hold it. */
    private final Map<Integer, Integer> counts = new HashMap<>();

    public InputRouter(Sink sink) {
        this.sink = sink;
    }

    /** {@code source} went down and holds {@code midpCode}. Ignored if it is already down. */
    public void press(long source, int midpCode) {
        if (midpCode == 0) {
            return;
        }
        boolean send;
        synchronized (this) {
            if (held.containsKey(source)) {
                return;
            }
            held.put(source, midpCode);
            int n = counts.getOrDefault(midpCode, 0) + 1;
            counts.put(midpCode, n);
            send = n == 1;
        }
        if (send) {
            sink.key(midpCode, true);
        }
    }

    /** {@code source} went up. Ignored if it wasn't down. */
    public void release(long source) {
        int midpCode;
        boolean send;
        synchronized (this) {
            Integer code = held.remove(source);
            if (code == null) {
                return;
            }
            midpCode = code;
            int n = counts.getOrDefault(midpCode, 0) - 1;
            if (n <= 0) {
                counts.remove(midpCode);
                send = true;
            } else {
                counts.put(midpCode, n);
                send = false;
            }
        }
        if (send) {
            sink.key(midpCode, false);
        }
    }

    /** True while {@code source} is down. */
    public synchronized boolean isHeld(long source) {
        return held.containsKey(source);
    }

    /** True while any source holds {@code midpCode}. */
    public synchronized boolean isDown(int midpCode) {
        return counts.containsKey(midpCode);
    }

    /** Releases everything (the app lost focus, so no key stays stuck). */
    public void releaseAll() {
        Integer[] codes;
        synchronized (this) {
            codes = counts.keySet().toArray(new Integer[0]);
            held.clear();
            counts.clear();
        }
        for (Integer c : codes) {
            sink.key(c, false);
        }
    }
}
