package unleashed.port;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PORT: BUTTON PROMPTS (docs/KEYS.md, "Button prompts"). The game's texts name the phone's keys ("PRESS 5",
 * "Jump: 2 or D-pad up", the loading tips "Press 7/8/9 to make Sonic crouch"); with {@link #enabled} (YOUR
 * CONTROLS, the launcher's default) they name what the player actually presses instead: a keyboard key, a
 * controller button or an on-screen touch button, following the device used last ({@link #used}), and the
 * soft-key labels in the screen's corners get the bound button in front. Off (ORIGINAL, and every desktop
 * or regression run unless asked) every text is the game's own, unchanged.
 *
 * <p>A prompt is one character from a private-use range ({@link #isGlyph}) standing for a named glyph
 * ("key:SPACE", "pad:A", "touch:classic:jump"); the game's font (Sprite) measures and draws it with
 * {@link PromptArt}. The platform says what is bound through {@link #source}, read each time a text is
 * shown, so changed bindings show at once.
 */
public final class KeyPrompts {
    private KeyPrompts() {
    }

    /** Devices, the last one used decides which names show. */
    public static final int KEYBOARD = 0, CONTROLLER = 1, TOUCH = 2;

    /** BUTTON PROMPTS: YOUR CONTROLS (true) or ORIGINAL (false, the game's own texts). */
    public static volatile boolean enabled;

    /** What the platform has bound; null = no prompts (the original texts). */
    public static volatile Source source;

    /**
     * BUTTON STYLE: controller prompts in the PlayStation style (CROSS CIRCLE SQUARE TRIANGLE L1 ... for the
     * same places as A B X Y LB ...); false: A B X Y. The platform sets it (AUTO: from the controller used).
     */
    public static volatile boolean playstation;

    private static volatile int device = KEYBOARD;

    /** What is bound to the game's keys on each device, read live. */
    public interface Source {
        /**
         * The glyph names bound to MIDP key {@code midp} on {@code device}, the one to show first; empty or
         * null for none. {@code werehog}: the text is about the Werehog (touch: his own 1 / 3 buttons).
         */
        String[] bound(int device, int midp, boolean werehog);
    }

    /** The player used {@code d} (KEYBOARD, CONTROLLER, TOUCH): prompts follow it from now on. */
    public static void used(int d) {
        if (d >= KEYBOARD && d <= TOUCH) device = d;
    }

    public static int device() {
        return device;
    }

    // ---- glyph characters ----

    /** The private-use characters that stand for glyphs. */
    public static final char FIRST_GLYPH = '\uE000', LAST_GLYPH = '\uE0FF';

    private static final List<String> glyphNames = new ArrayList<String>();
    private static final Map<String, Character> glyphChars = new HashMap<String, Character>();

    public static boolean isGlyph(char c) {
        return c >= FIRST_GLYPH && c <= LAST_GLYPH;
    }

    /** The character that stands for glyph {@code name} (the same one every time). */
    public static synchronized char glyph(String name) {
        Character c = glyphChars.get(name);
        if (c != null) return c;
        if (glyphNames.size() > LAST_GLYPH - FIRST_GLYPH) return '?';
        char n = (char) (FIRST_GLYPH + glyphNames.size());
        glyphNames.add(name);
        glyphChars.put(name, n);
        return n;
    }

    /** The glyph name of character {@code c}, or null. */
    public static synchronized String glyphName(char c) {
        int i = c - FIRST_GLYPH;
        return i >= 0 && i < glyphNames.size() ? glyphNames.get(i) : null;
    }

    // ---- the game's texts ----

    /** The game's texts that name keys: PRESS 5, PRESS 5 TO CONTINUE, HELP pages 1-4, the loading tips. */
    public static boolean namesKeys(int textId) {
        return textId == 63 || textId == 98 || textId >= 185 && textId <= 196;
    }

    /** Texts about the Werehog (his HELP pages and tips). */
    static boolean werehogText(int textId) {
        return textId == 187 || textId == 188 || textId >= 193 && textId <= 196;
    }

    /** "4 or D-pad left", "7/8/9 or \nD-pad down": one prompt for the direction. */
    private static final Pattern KEY_OR_DPAD = Pattern.compile(
            "[1-9](?:/[1-9])*[ \\t]+or[ \\t]*(?:\\n[ \\t]*)?D-pad[ \\t]+(left|right|up|down)", Pattern.CASE_INSENSITIVE);
    /** "5 or OK" (OK is the phone's middle key, the same as 5). */
    private static final Pattern KEY_OR_OK = Pattern.compile("5[ \\t]+or[ \\t]+OK\\b", Pattern.CASE_INSENSITIVE);
    /** A key number, or a group like 7/8/9, standing on its own. */
    private static final Pattern KEYS = Pattern.compile("(?<![\\w/])([1-9*#](?:/[1-9])*)(?![\\w/%])");

    /**
     * Text {@code textId} as shown: with prompts on, the key numbers of the texts that name keys become the
     * player's controls; anything else (or prompts off) is {@code text} itself.
     */
    public static String text(int textId, String text) {
        Source s = source;
        if (!enabled || s == null || text == null || !namesKeys(textId)) return text;
        return rewrite(text, s, device, werehogText(textId) || TouchHints.werehogInPlay);
    }

    /**
     * A key text the game builds itself (the stage dialogue's "5 >>"), as shown: with prompts on, its key
     * numbers name the player's controls.
     */
    public static String keyText(String text) {
        Source s = source;
        if (!enabled || s == null || text == null) return text;
        return rewrite(text, s, device, TouchHints.werehogInPlay);
    }

    /**
     * PORT (the stages' trick signs, sprite 7/22: an arrow with a key number in it): draws the player's
     * control for keypad key {@code key} ('1'-'9') centred in the number's place ({@code x}, {@code y},
     * {@code w} x {@code h}) instead of the number. False (draw the number) with prompts off or nothing bound.
     */
    public static boolean drawSignKey(javax.microedition.lcdui.Graphics g, char key, int x, int y, int w, int h) {
        Source s = source;
        if (!enabled || s == null || g == null || key < '1' || key > '9') return false;
        PromptArt.Glyphs gl = PromptArt.glyphs;
        String p = signPrompt(s, device, key - '0', TouchHints.werehogInPlay, gl);
        if (p == null) return false;
        int total = -1;
        for (int i = 0; i < p.length(); i++) {
            String n = glyphName(p.charAt(i));
            if (n != null) total += gl.width(n) + 1;
        }
        int pen = x + (w - total) / 2;
        for (int i = 0; i < p.length(); i++) {
            String n = glyphName(p.charAt(i));
            if (n == null) continue; // the "+" of a diagonal: the two glyphs side by side
            gl.draw(g, n, pen, y, h);
            pen += gl.width(n) + 1;
        }
        return true;
    }

    /** The widest glyph a trick sign takes (game pixels): a long key cap (SPACE) would cover the sign. */
    static final int SIGN_MAX_W = 13;

    /**
     * As {@link #prompt}, for a sign's small number: the first binding whose glyph fits ({@link #SIGN_MAX_W}),
     * else the narrowest ("Press SPACE" in a text, the UP arrow on a sign).
     */
    static String signPrompt(Source s, int dev, int key, boolean werehog, PromptArt.Glyphs gl) {
        String best = null;
        int bestW = Integer.MAX_VALUE;
        for (int code : codes(key)) {
            String[] names = s.bound(dev, code, werehog);
            if (names == null) continue;
            for (String n : names) {
                if (n == null) continue;
                int w = gl.width(n);
                if (w <= SIGN_MAX_W) return String.valueOf(glyph(n));
                if (w < bestW) {
                    bestW = w;
                    best = n;
                }
            }
        }
        if (best != null) return String.valueOf(glyph(best));
        int h = key == 1 || key == 7 ? 4 : key == 3 || key == 9 ? 6 : 0;
        int v = key == 1 || key == 3 ? 2 : key == 7 || key == 9 ? 8 : 0;
        if (h == 0) return null;
        String a = signPrompt(s, dev, h, werehog, gl), b = signPrompt(s, dev, v, werehog, gl);
        return a != null && b != null ? a + "+" + b : null;
    }

    /** {@link #text} for a given source and device (tests). */
    static String rewrite(String text, Source s, int dev, boolean werehog) {
        StringBuffer out = new StringBuffer();
        Matcher m = KEY_OR_DPAD.matcher(text);
        while (m.find()) {
            String dir = m.group(1).toLowerCase();
            int key = dir.equals("left") ? 4 : dir.equals("right") ? 6 : dir.equals("up") ? 2 : 8;
            m.appendReplacement(out, Matcher.quoteReplacement(promptOr(s, dev, key, werehog, m.group())));
        }
        m.appendTail(out);
        text = out.toString();

        out = new StringBuffer();
        m = KEY_OR_OK.matcher(text);
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement(promptOr(s, dev, 5, werehog, m.group())));
        m.appendTail(out);
        text = out.toString();

        out = new StringBuffer();
        m = KEYS.matcher(text);
        while (m.find()) {
            String g = m.group(1);
            char c = g.charAt(0);
            if (c == '*' || c == '#') {
                m.appendReplacement(out, Matcher.quoteReplacement(g)); // not used in play: as it is
                continue;
            }
            // a group (7/8/9 = crouch, any of them) is its middle key when it has one
            int key = g.indexOf('8') >= 0 ? 8 : c - '0';
            m.appendReplacement(out, Matcher.quoteReplacement(promptOr(s, dev, key, werehog, g)));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** The prompt for keypad key {@code key} (1-9), or {@code original} when nothing is bound to it. */
    private static String promptOr(Source s, int dev, int key, boolean werehog, String original) {
        String p = prompt(s, dev, key, werehog);
        return p != null ? p : original;
    }

    /** The MIDP codes the game treats as keypad key {@code key}: the number, and its d-pad twin. */
    static int[] codes(int key) {
        int num = 48 + key;
        switch (key) {
            case 2: return new int[] {num, -1};
            case 8: return new int[] {num, -2};
            case 4: return new int[] {num, -3};
            case 6: return new int[] {num, -4};
            case 5: return new int[] {num, -5};
            default: return new int[] {num};
        }
    }

    /**
     * The prompt (glyph characters) for keypad key {@code key} on {@code dev}, or null if nothing is bound.
     * A diagonal (1 3 7 9) with nothing of its own is its two directions together ("LEFT+B").
     */
    static String prompt(Source s, int dev, int key, boolean werehog) {
        String name = first(s, dev, codes(key), werehog);
        if (name != null) return String.valueOf(glyph(name));
        int h = key == 1 || key == 7 ? 4 : key == 3 || key == 9 ? 6 : 0;
        int v = key == 1 || key == 3 ? 2 : key == 7 || key == 9 ? 8 : 0;
        if (h == 0) return null;
        String a = prompt(s, dev, h, werehog), b = prompt(s, dev, v, werehog);
        return a != null && b != null ? a + "+" + b : null;
    }

    private static String first(Source s, int dev, int[] codes, boolean werehog) {
        for (int code : codes) {
            String[] names = s.bound(dev, code, werehog);
            if (names != null && names.length > 0 && names[0] != null) return names[0];
        }
        return null;
    }

    /**
     * A soft-key label (the screen's corners: SELECT, NEXT, SKIP, BACK ...) as shown: with prompts on,
     * the bound button's glyph in front of it ({@code left}: the left soft key, else the right one).
     */
    public static String softKey(String label, boolean left) {
        Source s = source;
        if (!enabled || s == null || label == null) return label;
        String[] names = s.bound(device, left ? -6 : -7, TouchHints.werehogInPlay);
        if (names == null || names.length == 0 || names[0] == null) return label;
        return glyph(names[0]) + " " + label;
    }

    /**
     * Sets {@link #enabled} and the device from the system property {@code unleashed.prompts} (desktop runs):
     * keyboard, controller, playstation (a controller in that style) or touch.
     */
    public static void configure(String value) {
        if (value == null) return;
        String v = value.trim().toLowerCase();
        if (v.equals("keyboard")) used(KEYBOARD);
        else if (v.equals("controller")) used(CONTROLLER);
        else if (v.equals("touch")) used(TOUCH);
        else if (v.equals("playstation")) {
            used(CONTROLLER);
            playstation = true;
        } else return;
        enabled = true;
        if (source == null) source = DefaultControls.SOURCE;
    }

    static {
        try {
            configure(System.getProperty("unleashed.prompts"));
        } catch (SecurityException ignored) {
            // no system properties here
        }
    }
}
