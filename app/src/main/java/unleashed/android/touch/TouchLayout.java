package unleashed.android.touch;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

import unleashed.android.Viewport;

/**
 * Where each touch control is and how big (plain Java, unit-tested). Immutable.
 *
 * <p>Positions are kept relative to the screen so a layout survives other phones: each control's
 * centre is measured from its nearest side and its nearest top or bottom edge, and that distance and
 * the control's height are in units of the screen's short side. So a button 0.2 from the right edge
 * stays 0.2 from the right edge on a wider or narrower phone, and everything scales with the screen.
 *
 * <p>Saved form ({@link #serialize}, SharedPreferences "input" / {@link #PREF_KEY}):
 * {@code 2;dpad:L0.3500:B0.3800:0.4000;jump:R0.2000:B0.3000:0.2400;...}, that is a version, then per
 * control its id, L or R and the distance of its centre from that side, T or B and the distance from
 * that edge, and its height. A missing control takes its default place.
 */
public final class TouchLayout {
    public static final String PREF_KEY = "touch_layout";
    private static final String VERSION = "2";
    /** Version 1 had OK small in the top left corner; reading one, OK takes its new default place. */
    private static final String VERSION_1 = "1";

    /** One control's place, in units of the screen's short side. */
    public static final class Placement {
        public final boolean fromRight;
        public final boolean fromBottom;
        /** Distance of the centre from the left (or right) side. */
        public final float x;
        /** Distance of the centre from the top (or bottom) edge. */
        public final float y;
        /** Height (the width is {@code size * aspect}). */
        public final float size;

        public Placement(boolean fromRight, float x, boolean fromBottom, float y, float size) {
            this.fromRight = fromRight;
            this.x = x;
            this.fromBottom = fromBottom;
            this.y = y;
            this.size = size;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof Placement)) {
                return false;
            }
            Placement p = (Placement) o;
            return p.fromRight == fromRight && p.fromBottom == fromBottom
                    && Math.abs(p.x - x) < 1e-4f && Math.abs(p.y - y) < 1e-4f && Math.abs(p.size - size) < 1e-4f;
        }

        @Override
        public int hashCode() {
            return (fromRight ? 1 : 0) + (fromBottom ? 2 : 0) + Math.round(x * 1000) * 3 + Math.round(y * 1000) * 7;
        }
    }

    /** A control placed on a screen, in pixels: centre and half width / height. */
    public static final class Bounds {
        public final TouchControl control;
        public final float cx;
        public final float cy;
        public final float halfW;
        public final float halfH;

        public Bounds(TouchControl control, float cx, float cy, float halfW, float halfH) {
            this.control = control;
            this.cx = cx;
            this.cy = cy;
            this.halfW = halfW;
            this.halfH = halfH;
        }

        public float left() { return cx - halfW; }
        public float top() { return cy - halfH; }
        public float right() { return cx + halfW; }
        public float bottom() { return cy + halfH; }

        /** True if the drawn shapes' bounding boxes overlap. */
        public boolean overlaps(Bounds o) {
            return left() < o.right() && o.left() < right() && top() < o.bottom() && o.top() < bottom();
        }

        @Override
        public String toString() {
            return control + String.format(Locale.ROOT, "[%.0f,%.0f %.0fx%.0f]", cx, cy, halfW * 2, halfH * 2);
        }
    }

    private final EnumMap<TouchControl, Placement> places;

    private TouchLayout(EnumMap<TouchControl, Placement> places) {
        this.places = places;
    }

    public Placement get(TouchControl c) {
        return places.get(c);
    }

    private static float unit(int w, int h) {
        return Math.max(1, Math.min(w, h));
    }

    /** Where {@code c} is on a {@code w} x {@code h} screen, kept fully on the screen. */
    public Bounds bounds(TouchControl c, int w, int h) {
        Placement p = places.get(c);
        float u = unit(w, h);
        float halfH = p.size * u / 2;
        float halfW = halfH * c.aspect;
        float cx = p.fromRight ? w - p.x * u : p.x * u;
        float cy = p.fromBottom ? h - p.y * u : p.y * u;
        return new Bounds(c, clamp(cx, halfW, w - halfW), clamp(cy, halfH, h - halfH), halfW, halfH);
    }

    /** Every control's {@link #bounds}, in {@link TouchControl} order. */
    public Bounds[] resolve(int w, int h) {
        TouchControl[] all = TouchControl.values();
        Bounds[] out = new Bounds[all.length];
        for (int i = 0; i < all.length; i++) {
            out[i] = bounds(all[i], w, h);
        }
        return out;
    }

    private static float clamp(float v, float lo, float hi) {
        if (hi < lo) {
            return (lo + hi) / 2;
        }
        return Math.max(lo, Math.min(hi, v));
    }

    /** A copy with {@code c}'s centre at pixel ({@code cx}, {@code cy}) on a {@code w} x {@code h} screen. */
    public TouchLayout moved(TouchControl c, float cx, float cy, int w, int h) {
        float size = places.get(c).size;
        float halfH = size * unit(w, h) / 2;
        float halfW = halfH * c.aspect;
        return with(c, placementAt(clamp(cx, halfW, w - halfW), clamp(cy, halfH, h - halfH), size, w, h));
    }

    /** A copy with {@code c} {@code heightPx} tall (within its limits), its centre kept. */
    public TouchLayout resized(TouchControl c, float heightPx, int w, int h) {
        Bounds b = bounds(c, w, h);
        float size = clamp(heightPx / unit(w, h), c.minSize, c.maxSize);
        return with(c, placementAt(b.cx, b.cy, size, w, h));
    }

    private static Placement placementAt(float cx, float cy, float size, int w, int h) {
        float u = unit(w, h);
        boolean right = cx > w / 2f;
        boolean bottom = cy > h / 2f;
        return new Placement(right, (right ? w - cx : cx) / u, bottom, (bottom ? h - cy : cy) / u, size);
    }

    private TouchLayout with(TouchControl c, Placement p) {
        EnumMap<TouchControl, Placement> m = new EnumMap<>(places);
        m.put(c, p);
        return new TouchLayout(m);
    }

    // ---- Defaults ----

    /**
     * The default layout for a {@code w} x {@code h} screen whose game picture is at {@code vp}
     * (empty if not known yet): D-pad on the left, JUMP and BOOST on the right, in the side bars
     * beside the picture when they are wide enough, otherwise low over the picture's corners; the
     * Werehog's 1 and 3 above BOOST and JUMP; OK low on the right by the thumb (under JUMP in the bar,
     * else left of BOOST); PAUSE small in the top right corner. Sizes follow the screen but are capped in dp so they don't
     * grow huge on tablets.
     *
     * @param density pixels per dp
     */
    public static TouchLayout defaults(int w, int h, Viewport vp, float density) {
        float u = unit(w, h);
        float d = density > 0 ? density : 1;
        float m = 0.05f * u; // margin from the screen edges
        float leftBar = vp != null && vp.width > 0 ? vp.left : 0;
        float rightBar = vp != null && vp.width > 0 ? w - (vp.left + vp.width) : 0;

        EnumMap<TouchControl, Placement> p = new EnumMap<>(TouchControl.class);

        // D-pad: centred in the left bar if it fits (not too far in), else in the lower left corner.
        float dpad = Math.min(0.40f * u, 200 * d);
        boolean dpadInBar = leftBar >= dpad + 2 * m;
        float dpadX = dpadInBar ? Math.min(leftBar / 2, m + dpad / 2 + 0.10f * u) : m + dpad / 2;
        float dpadY = dpadInBar ? h - 0.62f * h : m + dpad / 2; // from the bottom
        p.put(TouchControl.DPAD, new Placement(false, dpadX / u, true, dpadY / u, dpad / u));

        // JUMP low on the right, BOOST up and to its left.
        float jump = Math.min(0.24f * u, 120 * d);
        float boost = Math.min(0.20f * u, 100 * d);
        float apart = (jump + boost) / 2 + 0.04f * u;
        float jumpX = m + jump / 2;
        float boostDx = apart * 0.92f;
        float boostDy = apart * 0.40f;
        float clusterWidth = jumpX + boostDx + boost / 2;
        boolean clusterInBar = rightBar >= clusterWidth + m;
        float shift = clusterInBar ? Math.min((rightBar - clusterWidth - m) / 2, 0.10f * u) : 0;
        jumpX += shift;
        float jumpY = clusterInBar ? h - 0.66f * h : m + jump / 2; // from the bottom
        p.put(TouchControl.JUMP, new Placement(true, jumpX / u, true, jumpY / u, jump / u));
        p.put(TouchControl.BOOST, new Placement(true, (jumpX + boostDx) / u, true, (jumpY + boostDy) / u, boost / u));
        // The Werehog's 1 and 3 (jump up-left / up-right), smaller: 3 above 2, 1 above 5
        float small = Math.min(0.16f * u, 80 * d);
        float up = (jump + small) / 2 + 0.03f * u;
        p.put(TouchControl.JUMP_RIGHT, new Placement(true, jumpX / u, true, (jumpY + up) / u, small / u));
        p.put(TouchControl.JUMP_LEFT, new Placement(true, (jumpX + boostDx) / u, true, (jumpY + boostDy + (boost + small) / 2 + 0.03f * u) / u, small / u));

        // OK (left soft key): big enough for a thumb, low on the right.
        float ok = Math.max(Math.min(0.12f * u, 60 * d), Math.min(52 * d, 0.25f * u));
        float okW = ok * TouchControl.SELECT.aspect;
        if (clusterInBar) {
            p.put(TouchControl.SELECT, new Placement(true, jumpX / u, true, (jumpY - jump / 2 - 0.03f * u - ok / 2) / u, ok / u));
        } else {
            float okX = jumpX + boostDx + boost / 2 + 0.04f * u + okW / 2;
            p.put(TouchControl.SELECT, new Placement(true, okX / u, true, (m + ok / 2) / u, ok / u));
        }

        // PAUSE top right, small.
        float pill = Math.min(0.09f * u, 44 * d);
        float pillW = pill * TouchControl.PAUSE.aspect;
        float edge = 0.6f * m;
        p.put(TouchControl.PAUSE, new Placement(true, (edge + pillW / 2) / u, false, (edge + pill / 2) / u, pill / u));
        return new TouchLayout(p);
    }

    // ---- Saving ----

    public String serialize() {
        StringBuilder sb = new StringBuilder(VERSION);
        for (Map.Entry<TouchControl, Placement> e : places.entrySet()) {
            Placement p = e.getValue();
            sb.append(';').append(e.getKey().id).append(':')
                    .append(p.fromRight ? 'R' : 'L').append(fmt(p.x)).append(':')
                    .append(p.fromBottom ? 'B' : 'T').append(fmt(p.y)).append(':')
                    .append(fmt(p.size));
        }
        return sb.toString();
    }

    private static String fmt(float f) {
        return String.format(Locale.ROOT, "%.4f", f);
    }

    /**
     * Reads a saved layout; controls it doesn't have come from {@code fallback}. Returns null if
     * {@code s} is null, of another version, or has no readable control (then use the defaults).
     */
    public static TouchLayout parse(String s, TouchLayout fallback) {
        if (s == null || fallback == null) {
            return null;
        }
        String[] parts = s.trim().split(";");
        boolean v1 = VERSION_1.equals(parts[0]);
        if (parts.length < 2 || !(v1 || VERSION.equals(parts[0]))) {
            return null;
        }
        EnumMap<TouchControl, Placement> m = new EnumMap<>(fallback.places);
        int read = 0;
        for (int i = 1; i < parts.length; i++) {
            Placement p = null;
            String[] f = parts[i].split(":");
            TouchControl c = f.length == 4 ? TouchControl.byId(f[0]) : null;
            if (c == TouchControl.SELECT && v1) {
                continue; // the old top-corner OK: use the new place
            }
            if (c != null) {
                p = parsePlacement(c, f);
            }
            if (p != null) {
                m.put(c, p);
                read++;
            }
        }
        return read == 0 ? null : new TouchLayout(m);
    }

    private static Placement parsePlacement(TouchControl c, String[] f) {
        try {
            if (f[1].length() < 2 || f[2].length() < 2) {
                return null;
            }
            char hx = f[1].charAt(0);
            char vy = f[2].charAt(0);
            if ((hx != 'L' && hx != 'R') || (vy != 'T' && vy != 'B')) {
                return null;
            }
            float x = Float.parseFloat(f[1].substring(1));
            float y = Float.parseFloat(f[2].substring(1));
            float size = Float.parseFloat(f[3]);
            if (!isSane(x) || !isSane(y) || !isSane(size)) {
                return null;
            }
            return new Placement(hx == 'R', x, vy == 'B', y, clamp(size, c.minSize, c.maxSize));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isSane(float f) {
        return !Float.isNaN(f) && !Float.isInfinite(f) && f >= 0 && f <= 10;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof TouchLayout && ((TouchLayout) o).places.equals(places);
    }

    @Override
    public int hashCode() {
        return places.hashCode();
    }

    @Override
    public String toString() {
        return serialize();
    }
}
