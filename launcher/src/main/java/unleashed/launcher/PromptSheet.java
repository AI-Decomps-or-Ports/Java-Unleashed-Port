package unleashed.launcher;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The port's own button-prompt art (docs/KEYS.md, "Button prompts"), for the launcher's KEYBOARD and
 * CONTROLLER pages: PNG sheets with a manifest of one glyph a line, "id size x y w h" (size S or L), in
 * the program's resources under {@code /unleashed/port/prompts/} (the shim module): keyboard (key caps, their pixel font, the numpad
 * mark), controller (Xbox-style names) and ps (PlayStation-style names). The launcher draws the L size,
 * one art pixel to one launcher pixel (2 virtual units), so it stays whole pixels and is never blurred.
 *
 * <p>A keyboard key that has no cap of its own is built as the art's notes say: cap-left, cap-mid once
 * per pixel of lettering, cap-right, the letters ({@code key:font-<c>}, a one-pixel gap between them)
 * at the cap's x + 3, y + 2; a numpad key has the {@code key:NUM} mark first.
 */
public final class PromptSheet {
    /** A picture: its size in art pixels and its pixels (ARGB; alpha 0 or 255). */
    public static final class Glyph {
        public final int w, h;
        final int[] argb;
        /** Rows of same-coloured pixels: x, y, length, colour. */
        private int[] runs;

        Glyph(int w, int h, int[] argb) {
            this.w = w;
            this.h = h;
            this.argb = argb;
        }

        int at(int x, int y) {
            return argb[y * w + x];
        }

        int[] runs() {
            if (runs == null) {
                List<Integer> r = new ArrayList<Integer>();
                for (int y = 0; y < h; y++) {
                    int x = 0;
                    while (x < w) {
                        int c = at(x, y);
                        int e = x + 1;
                        while (e < w && at(e, y) == c) e++;
                        if ((c >>> 24) != 0) {
                            r.add(x);
                            r.add(y);
                            r.add(e - x);
                            r.add(c);
                        }
                        x = e;
                    }
                }
                runs = new int[r.size()];
                for (int i = 0; i < runs.length; i++) runs[i] = r.get(i);
            }
            return runs;
        }
    }

    /** Launcher virtual units per art pixel: one launcher pixel (the launcher picture is 270 pixels high). */
    public static final float PX = 2;

    private final Map<String, Glyph> glyphs = new HashMap<String, Glyph>();
    private final Map<String, Glyph> caps = new HashMap<String, Glyph>();

    private static PromptSheet shared;

    /** The sheets from the program's resources (loaded once; missing ones simply have no glyphs). */
    public static synchronized PromptSheet get() {
        if (shared == null) {
            PromptSheet s = new PromptSheet();
            for (String name : new String[] {"keyboard", "controller", "ps"}) {
                InputStream png = PromptSheet.class.getResourceAsStream("/unleashed/port/prompts/" + name + ".png");
                InputStream man = PromptSheet.class.getResourceAsStream("/unleashed/port/prompts/" + name + ".manifest");
                try {
                    if (png != null && man != null) s.add(png, man);
                } catch (IOException e) {
                    System.err.println("prompts: " + name + " not loaded (" + e.getMessage() + ")");
                } finally {
                    close(png);
                    close(man);
                }
            }
            shared = s;
        }
        return shared;
    }

    private static void close(InputStream in) {
        if (in == null) return;
        try {
            in.close();
        } catch (IOException ignored) {
            // read already
        }
    }

    /** Adds a sheet: its PNG and its manifest. */
    public void add(InputStream png, InputStream manifest) throws IOException {
        PngPixels p = PngPixels.read(png);
        BufferedReader r = new BufferedReader(new InputStreamReader(manifest, "UTF-8"));
        String line;
        while ((line = r.readLine()) != null) {
            String[] f = line.trim().split("\\s+");
            if (f.length != 6) continue;
            try {
                int x = Integer.parseInt(f[2]), y = Integer.parseInt(f[3]), w = Integer.parseInt(f[4]), h = Integer.parseInt(f[5]);
                if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > p.width || y + h > p.height) continue;
                int[] px = new int[w * h];
                for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) px[j * w + i] = p.at(x + i, y + j);
                glyphs.put(f[0] + " " + f[1], new Glyph(w, h, px));
            } catch (NumberFormatException ignored) {
                // skip the line
            }
        }
    }

    /** Glyph {@code id} ("pad:A", "key:SPACE") in size {@code size} ("L" or "S"), or null. */
    public Glyph glyph(String id, String size) {
        return glyphs.get(id + " " + size);
    }

    public boolean has(String id) {
        return glyph(id, "L") != null;
    }

    /**
     * The L-size key cap for keyboard key {@code name} (the prompt names: "SPACE", "A", "F5", "UP",
     * "NUM5", "NUM*", ";"): its own cap when the art has one, else built from the cap pieces and the
     * pixel font. Null if the art isn't there or a character has no letter.
     */
    public Glyph keyCap(String name) {
        Glyph c = caps.get(name);
        if (c != null || caps.containsKey(name)) return c;
        c = glyph("key:" + name, "L");
        if (c == null) c = buildCap(name);
        caps.put(name, c);
        return c;
    }

    private Glyph buildCap(String name) {
        Glyph left = glyph("key:cap-left", "L"), mid = glyph("key:cap-mid", "L"), right = glyph("key:cap-right", "L");
        if (left == null || mid == null || right == null) return null;
        List<Glyph> parts = new ArrayList<Glyph>();
        String text = name;
        if (name.startsWith("NUM") && name.length() > 3) {
            Glyph num = glyph("key:NUM", "L");
            if (num == null) return null;
            parts.add(num);
            text = numpadText(name.substring(3));
        }
        for (int i = 0; i < text.length(); i++) {
            Glyph g = glyph("key:font-" + text.charAt(i), "L");
            if (g == null) return null;
            parts.add(g);
        }
        int content = 0;
        for (Glyph g : parts) content += g.w;
        content += Math.max(0, parts.size() - 1);
        int w = left.w + content + right.w, h = left.h;
        int[] px = new int[w * h];
        blit(px, w, left, 0, 0);
        for (int i = 0; i < content; i++) blit(px, w, mid, left.w + i, 0);
        blit(px, w, right, left.w + content, 0);
        int x = left.w;
        for (Glyph g : parts) {
            blit(px, w, g, x, 2);
            x += g.w + 1;
        }
        return new Glyph(w, h, px);
    }

    /** A numpad key's lettering after the NUM mark: its arrows are the numpad's 8 2 4 6. */
    static String numpadText(String rest) {
        if (rest.equals("UP")) return "8";
        if (rest.equals("DOWN")) return "2";
        if (rest.equals("LEFT")) return "4";
        if (rest.equals("RIGHT")) return "6";
        return rest;
    }

    private static void blit(int[] dst, int dw, Glyph g, int ox, int oy) {
        int dh = dst.length / dw;
        for (int y = 0; y < g.h; y++) {
            for (int x = 0; x < g.w; x++) {
                int c = g.at(x, y);
                int tx = ox + x, ty = oy + y;
                if ((c >>> 24) != 0 && tx >= 0 && tx < dw && ty >= 0 && ty < dh) dst[ty * dw + tx] = c;
            }
        }
    }

    /** Width of {@code g} in virtual units. */
    public static float width(Glyph g) {
        return g == null ? 0 : g.w * PX;
    }

    /** Draws {@code g} with its top-left at ({@code x}, {@code y}) (moved onto whole launcher pixels). */
    public static void draw(Ui ui, Glyph g, float x, float y) {
        if (g == null) return;
        float sx = snap(x), sy = snap(y);
        int[] r = g.runs();
        for (int i = 0; i < r.length; i += 4) ui.rect(sx + r[i] * PX, sy + r[i + 1] * PX, r[i + 2] * PX, PX, r[i + 3]);
    }

    /** A position on a whole launcher pixel (2 virtual units). */
    public static float snap(float v) {
        return Math.round(v / PX) * PX;
    }
}
