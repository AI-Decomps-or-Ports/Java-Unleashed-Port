package unleashed.port;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.microedition.lcdui.DisplayAccess;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * PORT: BUTTON PROMPTS, the glyphs a prompt character ({@link KeyPrompts#isGlyph}) is drawn with, in the
 * line of the game's own font (Sprite measures them with {@link #advance} and draws them with
 * {@link #draw}). The pictures are the port's own pixel art ({@link Sheets}: resources
 * unleashed/port/prompts/*.png with a manifest each), size S on the 176x220 screen and L on the 240x320
 * art's bigger screen, drawn at their own pixels; a glyph the sheets lack is drawn by {@link Placeholder},
 * plain shapes in code. Whole pixels only, no blur.
 */
public final class PromptArt {
    private PromptArt() {
    }

    /** A set of glyph pictures. Sizes in game pixels. */
    public interface Glyphs {
        /** True if this set can draw glyph {@code name}. */
        boolean has(String name);

        /** Width of glyph {@code name} in game pixels (without the gap after it). */
        int width(String name);

        /** Draws glyph {@code name} at game x {@code x}, centred in the text line at {@code lineTop}, {@code lineHeight} high. */
        void draw(Graphics g, String name, int x, int lineTop, int lineHeight);
    }

    /** The glyphs in use: the port's sheets, the placeholder for anything they lack. */
    public static volatile Glyphs glyphs = Sheets.loadOr(new Placeholder());

    /**
     * A picture of the port's prompt art by id and size, as {w, h, ARGB pixels...}, or null (the Android
     * touch buttons' faces: "touchface:classic:jump" in size C1, C2, C3; "touchface:round:jump" in R9).
     */
    public static int[] picture(String id, String size) {
        Glyphs g = glyphs;
        return g instanceof Sheets ? ((Sheets) g).picture(id, size) : null;
    }

    /** The pen advance of prompt character {@code c}: the glyph and a one-pixel gap. */
    public static int advance(char c) {
        String name = KeyPrompts.glyphName(c);
        return name == null ? 0 : glyphs.width(name) + 1;
    }

    /**
     * Draws prompt character {@code c} at pen ({@code x}, {@code y}), the top of a text line
     * {@code lineHeight} high, centred in it; returns the pen advance.
     */
    public static int draw(Graphics g, char c, int x, int y, int lineHeight) {
        String name = KeyPrompts.glyphName(c);
        if (name == null) return 0;
        Glyphs gl = glyphs;
        gl.draw(g, name, x, y, lineHeight);
        return gl.width(name) + 1;
    }

    /** The PlayStation-style names of the controller's buttons (the same places: A is CROSS ...). */
    static String psName(String b) {
        String[][] t = {{"A", "CROSS"}, {"B", "CIRCLE"}, {"X", "SQUARE"}, {"Y", "TRIANGLE"}, {"LB", "L1"}, {"RB", "R1"},
            {"LT", "L2"}, {"RT", "R2"}, {"START", "OPTIONS"}, {"BACK", "SHARE"}, {"STICK", "LS"}};
        for (String[] e : t) if (e[0].equals(b)) return e[1];
        return b;
    }

    /** True while the screen is drawn bigger than the game (VERSION: MOBILE's 240x320 art): L glyphs. */
    static boolean large() {
        return DisplayAccess.renderScaleNum() != DisplayAccess.renderScaleDen();
    }

    // ---------------------------------------------------------------- sheets

    /**
     * The port's prompt art: PNG sheets with a manifest of "id size x y w h" lines (size S or L), in the
     * resources unleashed/port/prompts/ (controller, ps, keyboard, touch). A keyboard key without a cap of its
     * own is built as the keyboard sheet says: key:cap-left, key:cap-mid once per pixel of the content,
     * key:cap-right, the content (key:font-* glyphs, key:NUM, one pixel apart) at (3, 2) inside.
     */
    public static final class Sheets implements Glyphs {
        static final String DIR = "/unleashed/port/prompts/";
        static final String[] FILES = {"controller", "ps", "keyboard", "touch"};

        /** One picture of the sheets: where it is, and its Image once made. */
        private static final class Piece {
            final PromptPng.Picture sheet;
            final int x, y, w, h;
            Image image;

            Piece(PromptPng.Picture sheet, int x, int y, int w, int h) {
                this.sheet = sheet;
                this.x = x;
                this.y = y;
                this.w = w;
                this.h = h;
            }

            Image image() {
                if (image == null) {
                    int[] px = new int[w * h];
                    for (int r = 0; r < h; r++) System.arraycopy(sheet.argb, (y + r) * sheet.width + x, px, r * w, w);
                    image = Image.createRGBImage(px, w, h, true);
                }
                return image;
            }
        }

        /** A glyph as drawn: pieces at offsets, its size in its own pixels. */
        private static final class Built {
            final List<Piece> pieces = new ArrayList<Piece>();
            final List<int[]> at = new ArrayList<int[]>();
            int w, h;

            void add(Piece p, int x, int y) {
                pieces.add(p);
                at.add(new int[] {x, y});
                w = Math.max(w, x + p.w);
                h = Math.max(h, y + p.h);
            }
        }

        /** The glyphs by size (S, L, XL), then id. */
        private final Map<String, Map<String, Piece>> sized = new HashMap<String, Map<String, Piece>>();
        /** Every picture by "SIZE id" (other sizes too: the touch buttons' faces C1 C2 C3 R9). */
        private final Map<String, Piece> all = new HashMap<String, Piece>();
        private final Map<String, Built> built = new HashMap<String, Built>();
        private final Glyphs fallback;

        Sheets(Glyphs fallback) {
            this.fallback = fallback;
        }

        /** The sheets from the resources, or {@code fallback} alone when there are none. */
        static Glyphs loadOr(Glyphs fallback) {
            Sheets s = new Sheets(fallback);
            for (String f : FILES) {
                try {
                    s.add(PromptArt.class.getResourceAsStream(DIR + f + ".png"), PromptArt.class.getResourceAsStream(DIR + f + ".manifest"));
                } catch (IOException | RuntimeException e) {
                    System.err.println("button prompts: no " + f + " sheet (" + e + ")");
                }
            }
            return s.sized.isEmpty() ? fallback : s;
        }

        /** Adds a sheet and its manifest (both closed here). */
        void add(InputStream png, InputStream manifest) throws IOException {
            if (png == null || manifest == null) {
                if (png != null) png.close();
                if (manifest != null) manifest.close();
                throw new IOException("missing");
            }
            PromptPng.Picture pic;
            try {
                pic = PromptPng.read(png);
            } finally {
                png.close();
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(manifest, "UTF-8"));
            try {
                String line;
                while ((line = r.readLine()) != null) {
                    String[] f = line.trim().split("\\s+");
                    if (f.length != 6 || f[0].startsWith("#")) continue;
                    int x = Integer.parseInt(f[2]), y = Integer.parseInt(f[3]), w = Integer.parseInt(f[4]), h = Integer.parseInt(f[5]);
                    if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > pic.width || y + h > pic.height) continue;
                    Piece piece = new Piece(pic, x, y, w, h);
                    all.put(f[1] + " " + f[0], piece);
                    if (f[1].equals("S") || f[1].equals("L") || f[1].equals("XL")) {
                        Map<String, Piece> m = sized.get(f[1]);
                        if (m == null) sized.put(f[1], m = new HashMap<String, Piece>());
                        m.put(f[0], piece);
                    }
                }
            } finally {
                r.close();
            }
        }

        /** Picture {@code id} of size {@code size} as {w, h, ARGB pixels...}, or null. */
        int[] picture(String id, String size) {
            Piece p = all.get(size + " " + id);
            if (p == null) return null;
            int[] r = new int[2 + p.w * p.h];
            r[0] = p.w;
            r[1] = p.h;
            for (int row = 0; row < p.h; row++) System.arraycopy(p.sheet.argb, (p.y + row) * p.sheet.width + p.x, r, 2 + row * p.w, p.w);
            return r;
        }

        /** The glyph {@code name} in size {@code size} (S, L or XL), or null. */
        private synchronized Built build(String name, String size) {
            String key = size + " " + name + (KeyPrompts.playstation ? " ps" : "");
            if (built.containsKey(key)) return built.get(key);
            Map<String, Piece> m = sized.get(size);
            Built b = m == null ? null : make(name, m);
            built.put(key, b);
            return b;
        }

        private Built make(String name, Map<String, Piece> m) {
            List<String> tries = new ArrayList<String>();
            if (name.startsWith("pad:") && KeyPrompts.playstation) tries.add("pad-ps:" + psName(name.substring(4)));
            tries.add(name);
            if (name.startsWith("touch:")) {
                int c = name.lastIndexOf(':');
                String id = name.substring(c + 1);
                String plain = id.startsWith("were-") || id.startsWith("day-") ? id.substring(id.indexOf('-') + 1) : id;
                tries.add(name.substring(0, c + 1) + "day-" + plain); // the DAY layout's picture, then the plain one
                tries.add(name.substring(0, c + 1) + plain);
            }
            for (String t : tries) {
                Piece p = m.get(t);
                if (p != null) {
                    Built b = new Built();
                    b.add(p, 0, 0);
                    return b;
                }
            }
            return name.startsWith("key:") ? cap(name.substring(4), m) : null;
        }

        /** A key cap built from the pieces, or null if a piece is missing. */
        private Built cap(String key, Map<String, Piece> m) {
            List<Piece> content = new ArrayList<Piece>();
            String chars = key;
            if (key.startsWith("NUM") && key.length() > 3) {
                String rest = key.substring(3);
                if (PromptNames.arrow(rest)) return make("key:" + rest, m); // the numpad's arrows: the arrow's cap
                Piece num = m.get("key:NUM");
                if (num == null) return null;
                content.add(num);
                chars = rest;
            }
            if (chars.length() > 5) return null;
            for (int i = 0; i < chars.length(); i++) {
                Piece p = m.get("key:font-" + chars.charAt(i));
                if (p == null) return null;
                content.add(p);
            }
            Piece left = m.get("key:cap-left"), mid = m.get("key:cap-mid"), right = m.get("key:cap-right");
            if (left == null || mid == null || right == null || content.isEmpty()) return null;
            int cw = -1;
            for (Piece p : content) cw += p.w + 1;
            Built b = new Built();
            b.add(left, 0, 0);
            for (int i = 0; i < cw; i++) b.add(mid, left.w + i, 0);
            b.add(right, left.w + cw, 0);
            int x = left.w, contentH = 0;
            for (Piece p : content) contentH = Math.max(contentH, p.h);
            for (Piece p : content) {
                b.add(p, x, 2 + (contentH - p.h)); // one baseline: a smaller piece sits at the bottom
                x += p.w + 1;
            }
            return b;
        }

        /**
         * The glyph for the current screen, the biggest that fits the text lines, drawn at its own pixels
         * ({@code atOwnPixels[0]}): VERSION: CLASSIC's screen L (11 px, the S size's 9 px read small next to
         * the game's font), then S; VERSION: MOBILE's bigger screen XL (when the sheets have it), then L,
         * else S at game pixels.
         */
        private Built current(String name, boolean[] atOwnPixels) {
            atOwnPixels[0] = true;
            for (String size : large() ? new String[] {"XL", "L"} : new String[] {"L", "S"}) {
                Built b = build(name, size);
                if (b != null) return b;
            }
            atOwnPixels[0] = false;
            return build(name, "S");
        }

        @Override
        public boolean has(String name) {
            return build(name, "S") != null || build(name, "L") != null || build(name, "XL") != null;
        }

        @Override
        public int width(String name) {
            boolean[] l = new boolean[1];
            Built b = current(name, l);
            if (b == null) return fallback.width(name);
            if (!l[0]) return b.w;
            int num = DisplayAccess.renderScaleNum(), den = DisplayAccess.renderScaleDen();
            return (b.w * den + num - 1) / num;
        }

        @Override
        public void draw(Graphics g, String name, int x, int lineTop, int lineHeight) {
            boolean[] l = new boolean[1];
            Built b = current(name, l);
            if (b == null) {
                fallback.draw(g, name, x, lineTop, lineHeight);
                return;
            }
            int lineDev = l[0] ? lineHeight * g.renderScaleNum() / g.renderScaleDen() : lineHeight;
            int top = (lineDev - b.h) / 2;
            for (int i = 0; i < b.pieces.size(); i++) {
                int[] at = b.at.get(i);
                Piece p = b.pieces.get(i);
                if (l[0]) g.drawNative(p.image(), x, lineTop, at[0], top + at[1], 0);
                else g.drawRegion(p.image(), 0, 0, p.w, p.h, 0, x + at[0], lineTop + top + at[1], Graphics.TOP | Graphics.LEFT);
            }
        }
    }

    // ---------------------------------------------------------------- placeholder

    /**
     * Glyphs drawn in code until the port's art is there: an outline in the game's text navy, a light
     * fill, and the name in a small 3x5 pixel font.
     */
    public static final class Placeholder implements Glyphs {
        /** Placeholder glyph height in game pixels: the game font's capitals with their outline. */
        public static final int HEIGHT = 8;

        @Override
        public boolean has(String name) {
            return true;
        }

        @Override
        public void draw(Graphics g, String name, int x, int lineTop, int lineHeight) {
            draw(g, name, x, lineTop + (lineHeight - HEIGHT) / 2);
        }

        static final int NAVY = 0x010333, KEY = 0xE0E0F0, KEY_SHADE = 0x9098B8, PAD = 0x303848, TOUCH = 0x1E64D0,
                TOUCH_ROUND = 0x404858, WHITE = 0xFFFFFF, LIT = 0xFFE040;

        @Override
        public int width(String name) {
            String kind = kind(name), label = PromptNames.label(name);
            if (kind.equals("key")) {
                if (PromptNames.arrow(label)) return 9;
                return Math.max(9, textW(shortKey(label)) + 6);
            }
            if (kind.equals("pad")) {
                if (PromptNames.arrow(label)) return 9;
                return label.length() == 1 ? 9 : textW(label) + 6;
            }
            String id = touchId(name);
            if (id.startsWith("dpad")) return 9;
            if (id.equals("select") || id.equals("pause")) return 13;
            return 9;
        }

        /** Draws glyph {@code name} with its top-left at game pixel ({@code x}, {@code y}). */
        public void draw(Graphics g, String name, int x, int y) {
            String kind = kind(name), label = PromptNames.label(name);
            int w = width(name);
            if (kind.equals("key")) {
                box(g, x, y, w, NAVY, KEY, 1);
                g.setColor(KEY_SHADE);
                g.fillRect(x + 1, y + HEIGHT - 2, w - 2, 1);
                if (PromptNames.arrow(label)) arrow(g, label, x + 2, y + 1, NAVY);
                else text(g, shortKey(label), x + (w - textW(shortKey(label))) / 2, y + 1, NAVY);
                return;
            }
            if (kind.equals("pad")) {
                if (PromptNames.arrow(label)) {
                    dpad(g, x, y, label, PAD, WHITE);
                } else if (label.length() == 1) {
                    round(g, x, y, PAD);
                    text(g, label, x + 3, y + 1, WHITE);
                } else {
                    box(g, x, y, w, NAVY, PAD, 3);
                    text(g, label, x + 3, y + 1, WHITE);
                }
                return;
            }
            boolean roundStyle = name.startsWith("touch:round:");
            int fill = roundStyle ? TOUCH_ROUND : TOUCH;
            String id = touchId(name);
            if (id.startsWith("dpad")) {
                dpad(g, x, y, id.substring(5).toUpperCase(), fill, LIT);
            } else if (id.equals("select") || id.equals("pause")) {
                box(g, x, y, w, NAVY, fill, 3);
                if (id.equals("select")) {
                    text(g, "OK", x + (w - textW("OK")) / 2, y + 1, WHITE);
                } else {
                    g.setColor(WHITE);
                    g.fillRect(x + 4, y + 2, 2, 4);
                    g.fillRect(x + 7, y + 2, 2, 4);
                }
            } else {
                round(g, x, y, fill);
                text(g, label, x + (w - textW(label)) / 2 + 1, y + 1, WHITE);
            }
        }

        /** A touch glyph's control id, without its DAY / WEREHOG layout ("were-boost" is boost). */
        static String touchId(String name) {
            String id = name.substring(name.lastIndexOf(':') + 1);
            return id.startsWith("were-") || id.startsWith("day-") ? id.substring(id.indexOf('-') + 1) : id;
        }

        private static String kind(String name) {
            int c = name.indexOf(':');
            return c < 0 ? "" : name.substring(0, c);
        }

        /** Keyboard names short enough for a cap: NUM5 stays, ESCAPE-like long names are cut. */
        static String shortKey(String k) {
            if (k.startsWith("NUM") && k.length() > 3) {
                String rest = k.substring(3);
                if (PromptNames.arrow(rest)) return "N" + rest.charAt(0);
                return "N" + rest;
            }
            return k.length() > 5 ? k.substring(0, 5) : k;
        }

        /** A box {@code w} x HEIGHT with a one-pixel outline, its corners cut by {@code cut} (1 or 3). */
        private static void box(Graphics g, int x, int y, int w, int outline, int fill, int cut) {
            g.setColor(outline);
            g.fillRect(x + 1, y, w - 2, HEIGHT);
            g.fillRect(x, y + 1, w, HEIGHT - 2);
            g.setColor(fill);
            g.fillRect(x + 1, y + 1, w - 2, HEIGHT - 2);
            if (cut > 1) {
                g.setColor(outline);
                g.fillRect(x + 1, y + 1, 1, 1);
                g.fillRect(x + w - 2, y + 1, 1, 1);
                g.fillRect(x + 1, y + HEIGHT - 2, 1, 1);
                g.fillRect(x + w - 2, y + HEIGHT - 2, 1, 1);
            }
        }

        /** A round button 9 x 8. */
        private static void round(Graphics g, int x, int y, int fill) {
            g.setColor(NAVY);
            g.fillRect(x + 2, y, 5, HEIGHT);
            g.fillRect(x + 1, y + 1, 7, HEIGHT - 2);
            g.fillRect(x, y + 2, 9, HEIGHT - 4);
            g.setColor(fill);
            g.fillRect(x + 2, y + 1, 5, HEIGHT - 2);
            g.fillRect(x + 1, y + 2, 7, HEIGHT - 4);
        }

        /** A D-pad 9 x 8, the arm {@code dir} (UP DOWN LEFT RIGHT) lit. */
        private static void dpad(Graphics g, int x, int y, String dir, int fill, int lit) {
            g.setColor(NAVY);
            g.fillRect(x + 3, y, 3, HEIGHT);
            g.fillRect(x, y + 2, 9, 4);
            g.setColor(fill);
            g.fillRect(x + 4, y + 1, 1, HEIGHT - 2);
            g.fillRect(x + 1, y + 3, 7, 2);
            g.setColor(lit);
            if (dir.equals("UP")) g.fillRect(x + 4, y + 1, 1, 2);
            else if (dir.equals("DOWN")) g.fillRect(x + 4, y + 5, 1, 2);
            else if (dir.equals("LEFT")) g.fillRect(x + 1, y + 3, 2, 2);
            else g.fillRect(x + 6, y + 3, 2, 2);
        }

        /** A small arrow 5 x 5 pointing {@code dir}. */
        private static void arrow(Graphics g, String dir, int x, int y, int color) {
            g.setColor(color);
            for (int i = 0; i < 3; i++) {
                int len = 2 * i + 1;
                if (dir.equals("UP")) g.fillRect(x + 2 - i, y + 1 + i, len, 1);
                else if (dir.equals("DOWN")) g.fillRect(x + 2 - i, y + 3 - i, len, 1);
                else if (dir.equals("LEFT")) g.fillRect(x + 1 + i, y + 2 - i, 1, len);
                else g.fillRect(x + 3 - i, y + 2 - i, 1, len);
            }
        }

        // ---- a 3x5 pixel font: five rows of three bits, top row first ----

        static int textW(String s) {
            return Math.max(0, s.length() * 4 - 1);
        }

        static void text(Graphics g, String s, int x, int y, int color) {
            g.setColor(color);
            for (int i = 0; i < s.length(); i++) {
                int bits = glyph3x5(s.charAt(i));
                for (int r = 0; r < 5; r++) {
                    for (int col = 0; col < 3; col++) {
                        if ((bits >> ((4 - r) * 3 + (2 - col)) & 1) != 0) g.fillRect(x + i * 4 + col, y + r, 1, 1);
                    }
                }
            }
        }

        private static final String CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789*#+-./,;'[]=\\`";
        private static final int[] BITS = {
            0x2BED, 0x6BAE, 0x3923, 0x6B6E, 0x79A7, 0x79A4, 0x396B, 0x5BED, 0x7497, 0x126A, 0x5BAD, 0x4927, 0x5FED,
            0x6B6D, 0x2B6A, 0x6BA4, 0x2B73, 0x6BAD, 0x388E, 0x7492, 0x5B6F, 0x5B6A, 0x5BFD, 0x5AAD, 0x5A92, 0x72A7,
            0x7B6F, 0x2C97, 0x62A7, 0x628E, 0x5BC9, 0x798E, 0x39EF, 0x7292, 0x7BEF, 0x7BCE,
            0x0AA8, 0x5F7D, 0x05D0, 0x01C0, 0x0002, 0x12A4, 0x0014, 0x0414, 0x2400, 0x6926, 0x324B, 0x0E38, 0x4889, 0x4400,
        };

        static int glyph3x5(char c) {
            int i = CHARS.indexOf(Character.toUpperCase(c));
            return i < 0 ? 0 : BITS[i];
        }
    }
}
