package unleashed.android.touch;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns fingers on the touch controls into key presses (plain Java, unit-tested; UI thread).
 *
 * <ul>
 *   <li>Each finger (pointer id) is tracked on its own, so the D-pad and a button can be held at once.</li>
 *   <li>A finger that goes down on the D-pad belongs to it until it lifts, wherever it slides: the
 *       directions follow it (8-way, see {@link DpadDirections}), with no need to lift between them.</li>
 *   <li>Any other finger presses the button under it: sliding off a button releases it, sliding onto
 *       another presses that one.</li>
 *   <li>Hit areas are larger than the drawn shapes ({@link #HIT_SCALE}, at least {@code minHitPx}
 *       across); where two overlap the nearer control (relative to its size) wins.</li>
 *   <li>A key is sent down when the first finger presses it and up when the last one lets go, so
 *       two fingers on JUMP don't release each other.</li>
 * </ul>
 */
public final class TouchTracker {
    /** Where key presses go (the game, through GameActivity.sendKey). */
    public interface Sink {
        void key(int midpCode, boolean down);
    }

    /** Told when a control is newly pressed (for a haptic tick, a redraw, long-press timing). */
    public interface Listener {
        void onPressed(TouchControl control);

        void onChanged();
    }

    /** Hit areas are this much larger than the drawn shapes. */
    public static final float HIT_SCALE = 1.3f;
    /** The D-pad catches fingers a little further out still (thumbs land wide of it). */
    public static final float DPAD_HIT_SCALE = 1.4f;

    private static final class Finger {
        /** True if the finger went down on the D-pad. */
        boolean onDpad;
        int dirs;
        /** The button under a non-D-pad finger, or null. */
        TouchControl button;
    }

    private final Sink sink;
    private Listener listener;
    private TouchLayout.Bounds[] bounds = new TouchLayout.Bounds[0];
    private float minHitPx;
    /** The Werehog is played: his buttons (TouchControl.werehogOnly) can be pressed. */
    private boolean werehog;

    private final Map<Integer, Finger> fingers = new HashMap<>();
    /** MIDP code -> how many fingers hold it. */
    private final Map<Integer, Integer> counts = new HashMap<>();
    /** Per control, how many fingers hold it (for drawing it pressed). */
    private final int[] controlCounts = new int[TouchControl.values().length];
    private int dpadDirs;

    public TouchTracker(Sink sink) {
        this.sink = sink;
    }

    public void setListener(Listener l) {
        listener = l;
    }

    /** New control positions (lets go of everything first). */
    public void setBounds(TouchLayout.Bounds[] b, float minHitPx) {
        cancelAll();
        bounds = b.clone();
        this.minHitPx = minHitPx;
    }

    /**
     * Whether the Werehog's own buttons are there. Turning them off lets go of fingers on them
     * (other controls stay held).
     */
    public void setWerehog(boolean on) {
        if (on == werehog) {
            return;
        }
        werehog = on;
        if (!on) {
            for (Finger f : fingers.values()) {
                if (f.button != null && f.button.werehogOnly) {
                    setButton(f, null);
                }
            }
        }
    }

    public boolean werehog() {
        return werehog;
    }

    // ---- Fingers ----

    public void pointerDown(int id, float x, float y) {
        Finger f = fingers.get(id);
        if (f != null) {
            pointerUp(id); // a down for a finger we think is down: start over
        }
        f = new Finger();
        fingers.put(id, f);
        TouchControl c = hit(x, y, true);
        if (c == TouchControl.DPAD) {
            f.onDpad = true;
            setDirs(f, dirsAt(x, y));
        } else if (c != null) {
            setButton(f, c);
        }
    }

    public void pointerMove(int id, float x, float y) {
        Finger f = fingers.get(id);
        if (f == null) {
            return;
        }
        if (f.onDpad) {
            setDirs(f, dirsAt(x, y));
        } else {
            setButton(f, hit(x, y, false));
        }
    }

    public void pointerUp(int id) {
        Finger f = fingers.remove(id);
        if (f == null) {
            return;
        }
        if (f.onDpad) {
            setDirs(f, 0);
        } else {
            setButton(f, null);
        }
    }

    /** Lets go of every finger (ACTION_CANCEL, the screen lost focus, the controls were hidden). */
    public void cancelAll() {
        Integer[] ids = fingers.keySet().toArray(new Integer[0]);
        for (Integer id : ids) {
            pointerUp(id);
        }
    }

    // ---- State ----

    /** True while any finger holds {@code c}. */
    public boolean isPressed(TouchControl c) {
        return controlCounts[c.ordinal()] > 0;
    }

    /** The directions held on the D-pad by all fingers on it ({@link DpadDirections} bits). */
    public int dpadDirections() {
        return dpadDirs;
    }

    /** True while any finger is down. */
    public boolean anyFinger() {
        return !fingers.isEmpty();
    }

    // ---- Hit testing ----

    /** The control under ({@code x}, {@code y}), or null. */
    public TouchControl hit(float x, float y, boolean includeDpad) {
        TouchControl best = null;
        float bestD = Float.MAX_VALUE;
        for (TouchLayout.Bounds b : bounds) {
            if (b.control == TouchControl.DPAD && !includeDpad || b.control.werehogOnly && !werehog) {
                continue;
            }
            float d = hitDistance(b, x, y);
            if (d <= 1 && d < bestD) {
                bestD = d;
                best = b.control;
            }
        }
        return best;
    }

    /** 0 at the centre, 1 at the edge of the hit area. */
    private float hitDistance(TouchLayout.Bounds b, float x, float y) {
        float scale = b.control == TouchControl.DPAD ? DPAD_HIT_SCALE : HIT_SCALE;
        float hw = Math.max(b.halfW * scale, minHitPx / 2);
        float hh = Math.max(b.halfH * scale, minHitPx / 2);
        float dx = (x - b.cx) / hw;
        float dy = (y - b.cy) / hh;
        if (b.control.shape == TouchControl.Shape.PILL) {
            return Math.max(Math.abs(dx), Math.abs(dy)); // a box
        }
        return (float) Math.hypot(dx, dy); // round (the D-pad too: its corners are empty)
    }

    private int dirsAt(float x, float y) {
        for (TouchLayout.Bounds b : bounds) {
            if (b.control == TouchControl.DPAD) {
                return DpadDirections.of(x - b.cx, y - b.cy, b.halfW);
            }
        }
        return 0;
    }

    // ---- Pressing ----

    private void setDirs(Finger f, int dirs) {
        if (dirs == f.dirs) {
            return;
        }
        int added = dirs & ~f.dirs;
        int removed = f.dirs & ~dirs;
        boolean wasHolding = f.dirs != 0;
        f.dirs = dirs;
        for (int bit = 1; bit <= DpadDirections.RIGHT; bit <<= 1) {
            if ((removed & bit) != 0) {
                release(DpadDirections.midpCode(bit));
            }
        }
        for (int bit = 1; bit <= DpadDirections.RIGHT; bit <<= 1) {
            if ((added & bit) != 0) {
                press(DpadDirections.midpCode(bit));
            }
        }
        if (wasHolding != (dirs != 0)) {
            controlCounts[TouchControl.DPAD.ordinal()] += dirs != 0 ? 1 : -1;
        }
        recomputeDpadDirs();
        if (added != 0 && listener != null) {
            listener.onPressed(TouchControl.DPAD);
        }
        changed();
    }

    private void recomputeDpadDirs() {
        int d = 0;
        for (Finger f : fingers.values()) {
            if (f.onDpad) {
                d |= f.dirs;
            }
        }
        dpadDirs = d;
    }

    private void setButton(Finger f, TouchControl c) {
        if (c == f.button) {
            return;
        }
        TouchControl old = f.button;
        f.button = c;
        if (old != null) {
            controlCounts[old.ordinal()]--;
            release(old.midpCode);
        }
        if (c != null) {
            controlCounts[c.ordinal()]++;
            press(c.midpCode);
            if (listener != null) {
                listener.onPressed(c);
            }
        }
        changed();
    }

    private void press(int code) {
        int n = counts.getOrDefault(code, 0);
        counts.put(code, n + 1);
        if (n == 0) {
            sink.key(code, true);
        }
    }

    private void release(int code) {
        int n = counts.getOrDefault(code, 0);
        if (n <= 1) {
            counts.remove(code);
            if (n == 1) {
                sink.key(code, false);
            }
        } else {
            counts.put(code, n - 1);
        }
    }

    private void changed() {
        if (listener != null) {
            listener.onChanged();
        }
    }
}
