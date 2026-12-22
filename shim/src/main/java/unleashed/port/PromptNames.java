package unleashed.port;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * PORT: BUTTON PROMPTS, the glyph names and which binding a prompt shows first (docs/KEYS.md, "Button
 * prompts"). Names: "key:NAME" (keyboard: A-Z, 0-9, SPACE, ENTER, SHIFT, ESC, TAB, BKSP, CTRL, ALT, DEL,
 * INS, HOME, END, PGUP, PGDN, F1-F12, UP, DOWN, LEFT, RIGHT, NUM0-NUM9, NUM*, NUM/, NUM-, NUM+, NUM.,
 * NUMUP, NUMDOWN, NUMLEFT, NUMRIGHT, other keys by their own name), "pad:NAME" (controller: A B X Y LB RB
 * LT RT START BACK, and UP DOWN LEFT RIGHT for the D-pad, the left stick included), "touch:STYLE:ID" (STYLE
 * classic or round; ID jump boost jump1 jump3 pause select dpad-up dpad-down dpad-left dpad-right).
 */
public final class PromptNames {
    private PromptNames() {
    }

    /** The controller's buttons, in the order prompts prefer them. */
    public static final String[] PAD = {"A", "B", "X", "Y", "LB", "RB", "LT", "RT", "START", "BACK", "UP", "DOWN", "LEFT", "RIGHT"};

    /** The touch controls' ids (unleashed.android.touch.TouchControl), and the D-pad's arms. */
    public static final String[] TOUCH = {"jump", "boost", "jump1", "jump3", "pause", "select",
        "dpad-up", "dpad-down", "dpad-left", "dpad-right"};

    /** True for the codes of moving left, right and down (and their keypad numbers), where arrows come first. */
    static boolean direction(int midp) {
        return midp == 52 || midp == 54 || midp == 56 || midp == -2 || midp == -3 || midp == -4;
    }

    static boolean arrow(String k) {
        return k.equals("UP") || k.equals("DOWN") || k.equals("LEFT") || k.equals("RIGHT");
    }

    /**
     * How readily keyboard key {@code k} (a canonical name) is shown for {@code midp}, lowest first: Space,
     * Enter, Esc; the arrows; letters; other named keys; the digit row; the numpad (the phone's keypad
     * keys last). For moving (left, right, down) the arrows come first.
     */
    public static int keyRank(String k, int midp) {
        if (arrow(k)) return direction(midp) ? -1 : 1;
        if (k.equals("SPACE") || k.equals("ENTER") || k.equals("ESC")) return 0;
        if (k.length() == 1 && k.charAt(0) >= 'A' && k.charAt(0) <= 'Z') return 2;
        if (k.length() == 1 && k.charAt(0) >= '0' && k.charAt(0) <= '9') return 4;
        if (k.startsWith("NUM")) return 5;
        return 3;
    }

    /** Controller button {@code b}'s rank for {@code midp}: the order of {@link #PAD}, the D-pad first for moving. */
    public static int padRank(String b, int midp) {
        int i = 0;
        while (i < PAD.length && !PAD[i].equals(b)) i++;
        return direction(midp) && arrow(b) ? i - 100 : i;
    }

    /** Keyboard keys (canonical names) bound to {@code midp}, as "key:" glyph names, the best first. */
    public static String[] keys(List<String> names, final int midp) {
        List<String> l = new ArrayList<String>(names);
        Collections.sort(l, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                int d = keyRank(a, midp) - keyRank(b, midp);
                return d != 0 ? d : a.compareTo(b);
            }
        });
        String[] r = new String[l.size()];
        for (int i = 0; i < r.length; i++) r[i] = "key:" + l.get(i);
        return r;
    }

    /** Controller buttons ({@link #PAD} names) bound to {@code midp}, as "pad:" glyph names, the best first. */
    public static String[] pad(List<String> buttons, final int midp) {
        List<String> l = new ArrayList<String>(buttons);
        Collections.sort(l, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return padRank(a, midp) - padRank(b, midp);
            }
        });
        String[] r = new String[l.size()];
        for (int i = 0; i < r.length; i++) r[i] = "pad:" + l.get(i);
        return r;
    }

    /**
     * The touch controls for {@code midp}: JUMP (2), BOOST (5), the Werehog's 1 / 3 (only for him: Sonic's
     * DAY layout has no such buttons), SELECT (left soft key), PAUSE (right soft key), and the D-pad's arms.
     * {@code werehog}: the WEREHOG layout's controls ("touch:STYLE:were-ID").
     */
    public static String[] touch(String style, int midp, boolean werehog) {
        // the Werehog's own layout (WEREHOG) has its own pictures: "were-" ids, the DAY layout's are plain
        String s = "touch:" + ("round".equals(style) ? "round" : "classic") + ":" + (werehog ? "were-" : "");
        switch (midp) {
            case 50: case -1: return new String[] {s + "jump", s + "dpad-up"};
            case 53: case -5: return new String[] {s + "boost"};
            case 49: return werehog ? new String[] {s + "jump1"} : null;
            case 51: return werehog ? new String[] {s + "jump3"} : null;
            case 52: case -3: return new String[] {s + "dpad-left"};
            case 54: case -4: return new String[] {s + "dpad-right"};
            case 56: case -2: return new String[] {s + "dpad-down"};
            case -6: return new String[] {s + "select"};
            case -7: return new String[] {s + "pause"};
            default: return null;
        }
    }

    /**
     * True if a controller's type or name says it is a PlayStation one (BUTTON STYLE: AUTO): SDL's types PS3,
     * PS4, PS5, or a name with PlayStation, DualShock, DualSense, Sony or Wireless Controller (Sony's own name).
     */
    public static boolean playstationController(String typeOrName) {
        if (typeOrName == null) return false;
        String s = typeOrName.toLowerCase();
        return s.startsWith("ps") || s.contains("playstation") || s.contains("dualshock") || s.contains("dualsense")
                || s.contains("sony") || s.equals("wireless controller") || s.contains("ps4") || s.contains("ps5")
                || s.contains("ps3");
    }

    /** True if Android's vendor id {@code vendorId} is Sony's (0x054C): a PlayStation controller. */
    public static boolean playstationVendor(int vendorId) {
        return vendorId == 0x054C;
    }

    /** What a glyph shows when it has no picture of its own: "SPACE", "A", "2" (a touch button's own label). */
    public static String label(String glyph) {
        if (glyph == null) return "?";
        int c = glyph.indexOf(':');
        String kind = c < 0 ? "" : glyph.substring(0, c), rest = c < 0 ? glyph : glyph.substring(c + 1);
        if (kind.equals("touch")) {
            String id = rest.substring(rest.indexOf(':') + 1);
            if (id.startsWith("were-") || id.startsWith("day-")) id = id.substring(id.indexOf('-') + 1);
            if (id.equals("jump")) return "2";
            if (id.equals("boost")) return "5";
            if (id.equals("jump1")) return "1";
            if (id.equals("jump3")) return "3";
            if (id.equals("select")) return "OK";
            return "";
        }
        return rest;
    }
}
