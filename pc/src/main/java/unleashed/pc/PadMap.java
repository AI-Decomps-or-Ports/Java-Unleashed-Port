package unleashed.pc;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Controller buttons to the game's MIDP key codes. Buttons by name: A B X Y LB RB LT RT START BACK and
 * the D-pad UP DOWN LEFT RIGHT (the left stick follows the D-pad's bindings). The defaults are the
 * Android app's controller defaults: X and Y jump (2) like B since 0.3.1 (they were the diagonal jumps 1
 * and 3 before; a saved map that is exactly the old defaults, never changed by the player, reads as the
 * new defaults). Saved in the "input" settings, key "padmap", as "NAME:code,..."; changed on the KEYS &
 * BUTTONS screen.
 */
public final class PadMap {
    public static final String[] BUTTONS = {"A", "B", "X", "Y", "LB", "RB", "LT", "RT", "START", "BACK",
        "UP", "DOWN", "LEFT", "RIGHT"};
    public static final String PREF_KEY = "padmap";

    private final Map<String, Integer> map = new LinkedHashMap<>();

    public static PadMap defaults() {
        PadMap m = new PadMap();
        m.map.put("A", 53);
        m.map.put("B", 50);
        m.map.put("X", 50);
        m.map.put("Y", 50);
        m.map.put("LB", 55);
        m.map.put("RB", 57);
        m.map.put("LT", 56);
        m.map.put("RT", 53);
        m.map.put("START", PcKeyMap.SOFT_LEFT);
        m.map.put("BACK", PcKeyMap.SOFT_RIGHT);
        m.map.put("UP", 50);
        m.map.put("DOWN", 56);
        m.map.put("LEFT", 52);
        m.map.put("RIGHT", 54);
        return m;
    }

    /** The defaults before 0.3.1 (X / Y: the diagonal jumps 1 / 3), as saved. */
    static final String LEGACY_DEFAULTS = "A:53,B:50,X:49,Y:51,LB:55,RB:57,LT:56,RT:53,START:-6,BACK:-7,UP:50,DOWN:56,LEFT:52,RIGHT:54";

    static boolean known(String button) {
        for (String b : BUTTONS) if (b.equals(button)) return true;
        return false;
    }

    /** The game key of a button, or 0. */
    public int get(String button) {
        Integer v = map.get(button);
        return v == null ? 0 : v;
    }

    public void put(String button, int midp) {
        if (!known(button)) throw new IllegalArgumentException("unknown button " + button);
        if (midp == 0) map.remove(button);
        else if (PcKeyMap.isValid(midp)) map.put(button, midp);
        else throw new IllegalArgumentException("not a MIDP key code: " + midp);
    }

    public String serialize() {
        StringBuilder sb = new StringBuilder();
        for (String b : BUTTONS) {
            Integer v = map.get(b);
            if (v == null) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(b).append(':').append(v);
        }
        return sb.toString();
    }

    /**
     * Reads {@link #serialize}'s format; unknown entries are skipped; null or blank gives the defaults, and
     * so does a map that is exactly the old defaults ({@link #LEGACY_DEFAULTS}: never changed by the player).
     */
    public static PadMap parse(String s) {
        if (s == null || s.trim().isEmpty()) return defaults();
        if (s.replace(" ", "").equals(LEGACY_DEFAULTS)) return defaults();
        PadMap m = new PadMap();
        for (String part : s.split(",")) {
            int colon = part.indexOf(':');
            if (colon <= 0) continue;
            String b = part.substring(0, colon).trim();
            try {
                int to = Integer.parseInt(part.substring(colon + 1).trim());
                if (known(b) && PcKeyMap.isValid(to)) m.map.put(b, to);
            } catch (NumberFormatException ignored) {
                // skip
            }
        }
        return m;
    }
}
