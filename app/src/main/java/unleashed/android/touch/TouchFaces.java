package unleashed.android.touch;

import android.graphics.Bitmap;

import java.util.HashMap;
import java.util.Map;

import unleashed.port.KeyPrompts;
import unleashed.port.PromptArt;

/**
 * BUTTON PROMPTS: YOUR CONTROLS on the touch buttons themselves (docs/KEYS.md): JUMP, BOOST and the Werehog's
 * diagonal jumps show pictures instead of the phone's key numbers 2, 5, 1, 3, from the port's prompt art
 * ("touchface:classic:day-jump" in sizes C1 C2 C3 for the CLASSIC style, "touchface:round:day-jump" in R9 for
 * ROUND; the WEREHOG layout's "were-" faces, so his 5 shows his attack). ORIGINAL keeps the numbers. Only
 * the faces: where the buttons are is the layout's business.
 */
final class TouchFaces {
    private TouchFaces() {
    }

    /** The Werehog is played: his faces (set with the touch controls' Werehog state). */
    static volatile boolean werehog;

    /** True when the buttons show faces (BUTTON PROMPTS: YOUR CONTROLS). */
    static boolean on() {
        return KeyPrompts.enabled;
    }

    /** The face's control id, or null for controls without one (D-pad, PAUSE, SELECT). */
    static String id(TouchControl c) {
        switch (c) {
            case JUMP: return "jump";
            case BOOST: return "boost";
            case JUMP_LEFT: return "jump1";
            case JUMP_RIGHT: return "jump3";
            default: return null;
        }
    }

    /** What the faces of {@code c} depend on right now, for caches ("" when it shows its number). */
    static String key(TouchControl c) {
        return on() && id(c) != null ? (werehog ? "were" : "day") : "";
    }

    /** The picture of {@code c}'s face in {@code style} ("classic" / "round") and {@code size}, as {w, h, ARGB...}, or null. */
    static int[] picture(TouchControl c, String style, String size) {
        String id = id(c);
        if (id == null || !on()) return null;
        String base = "touchface:" + style + ":";
        int[] p = PromptArt.picture(base + (werehog ? "were-" : "day-") + id, size);
        if (p == null) p = PromptArt.picture(base + "day-" + id, size);
        if (p == null) p = PromptArt.picture(base + id, size);
        return p;
    }

    private static final Map<String, Bitmap> bitmaps = new HashMap<>();

    /** The ROUND style's face of {@code c} (R9: 9x9 ink with its outline), or null. */
    static synchronized Bitmap face(TouchControl c) {
        String k = key(c) + ":" + c.name();
        if (bitmaps.containsKey(k)) return bitmaps.get(k);
        int[] p = picture(c, "round", "R9");
        Bitmap b = null;
        if (p != null) {
            b = Bitmap.createBitmap(p[0], p[1], Bitmap.Config.ARGB_8888);
            b.setPixels(p, 2, p[0], 0, 0, p[0], p[1]);
        }
        bitmaps.put(k, b);
        return b;
    }
}
