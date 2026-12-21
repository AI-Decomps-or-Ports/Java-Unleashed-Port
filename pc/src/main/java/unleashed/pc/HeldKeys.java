package unleashed.pc;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntConsumer;

/**
 * Presses and releases of the game's keys from several sources (keyboard keys, controller buttons
 * and sticks). Several sources can hold the same game key (Up and W are both 2): the game sees one
 * press when the first goes down and one release when the last comes up. Thread-safe.
 */
final class HeldKeys {
    private final IntConsumer press, release;
    /** "source" (a keyboard key or a controller input) to the game key it holds. */
    private final Map<String, Integer> held = new HashMap<>();
    private final Map<Integer, Integer> count = new HashMap<>();

    HeldKeys(IntConsumer press, IntConsumer release) {
        this.press = press;
        this.release = release;
    }

    /** Source {@code source} now holds {@code code} (0: nothing). */
    synchronized void set(String source, int code) {
        Integer old = held.get(source);
        int o = old == null ? 0 : old;
        if (o == code) return;
        if (o != 0) {
            held.remove(source);
            int n = count.getOrDefault(o, 0) - 1;
            if (n <= 0) {
                count.remove(o);
                release.accept(o);
            } else {
                count.put(o, n);
            }
        }
        if (code != 0) {
            held.put(source, code);
            int n = count.getOrDefault(code, 0) + 1;
            count.put(code, n);
            if (n == 1) press.accept(code);
        }
    }

    /** Lets go of everything (the window lost focus). */
    synchronized void releaseAll() {
        for (String s : held.keySet().toArray(new String[0])) set(s, 0);
    }
}
