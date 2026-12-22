package unleashed.hdart;

import java.util.HashMap;
import java.util.Map;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * HUD = MOBILE: the in-stage HUD of the player's 240x320 jar (v1.2.5), drawn in place of the Classic
 * bars. Drawing only: the game still counts the time, rings and lives and works out the meters; this
 * class gets those values and draws them with the 240x320 art and font (Game.paintMobileHud).
 *
 * <p>Layout as on the 240x320 screen: the lives icon and the TIME panel hang from the screen's top
 * left, the SPEED / RINGS panel (with the boost meter, and in boss fights the boss meter) from its
 * bottom left. The 240x320 build draws its whole HUD as one picture around the screen's centre
 * (120, 160) (5/2 frame 3, or 23 in boss fights), so the picture is cut in two at that line and each
 * half is placed against its own screen edge. Own pixel size on the 5/4 screen (no blur); on a plain
 * screen nearest-neighbour 4/5 like the rest of the 240x320 art.
 */
public final class MobileHud {
    private MobileHud() {}

    // 5/2 frames (v1.2.5): the whole HUD, its flashing-ring version, the meter fills
    static final int F_HUD = 3, F_HUD_RING = 9, F_BOSS = 23, F_BOSS_RING = 25;
    static final int F_SPEED = 12, F_BOOST = 13, F_BOSS_FILL = 27, F_GAUGE = 4, F_GAUGE_FILL = 5;
    /** The meter fills are drawn 15 rows below their frames' own place (aframe offset of anims 1, 2). */
    static final int FILL_DY = 15;
    /** Width of the player's boost slot in the boss HUD (the fill frame is cut to it). */
    static final int BOSS_BOOST_W = 49;
    /** 240x320 screen size; the HUD picture is centred on it. */
    static final int W240 = 240, H320 = 320, CX = 120, CY = 160;

    // Text: lives and time in the main font (2/0), the ring count in the small one (2/1), with the
    // palettes the 240x320 HUD uses; pen positions in 240x320 pixels (top numbers from the screen's top,
    // the ring count from its bottom), placing the digits' tops at rows 8, 31 and 306 as on the original
    static final int FONT_PALETTE = 0, SMALL_PALETTE = 1; // white on navy (2/0), white on black (2/1)
    static final int LIVES_X = 55, LIVES_Y = 16;
    static final int TIME_X = 2, TIME_Y = 40;
    static final int RINGS_X = 39, RINGS_Y = 315 - H320;

    private static volatile boolean chosen;
    private static SpriteView hud;
    private static HdFont font, small;
    private static HdPacks loadedFrom;
    private static boolean failed;
    private static final Map<Long, Piece> PIECES = new HashMap<Long, Piece>();

    /** Sets the HUD: true = MOBILE (needs the 240x320 jar), false = CLASSIC. */
    public static void setMobile(boolean on) {
        chosen = on;
    }

    public static boolean mobileChosen() {
        return chosen;
    }

    /** True while the MOBILE HUD is drawn: chosen, and the 240x320 jar's HUD and font can be read. */
    public static synchronized boolean active() {
        return chosen && load();
    }

    private static boolean load() {
        HdPacks p = HdArt.packs();
        if (p == null) {
            return false;
        }
        if (p != loadedFrom) {
            loadedFrom = p;
            failed = false;
            hud = null;
            font = null;
            small = null;
            PIECES.clear();
            GLYPHS.clear();
            try {
                hud = HdArt.hdSprite(HdPacks.UI, 2);
                short[] map = shortArray(p.entry(HdPacks.FONTS, 2));
                font = HdArt.decodeFont(p.entry(HdPacks.FONTS, 0), map);
                small = HdArt.decodeFont(p.entry(HdPacks.FONTS, 1), map);
            } catch (Exception e) {
                hud = null;
                font = null;
            }
            failed = hud == null || font == null || small == null || hud.frameCount() <= F_BOSS_FILL;
        }
        return !failed;
    }

    /** A pack's short array (the font's character map): header, length, then little-endian shorts. */
    static short[] shortArray(byte[] d) {
        if (d == null || d.length < 3) {
            return null;
        }
        int header = d[0] & 0xFF;
        int pos = 1, n;
        if ((header & 8) != 0) {
            n = (d[1] & 0xFF) | (d[2] & 0xFF) << 8;
            pos = 3;
        } else {
            n = d[1] & 0xFF;
            pos = 2;
        }
        if ((header & 7) != 1) {
            return null;
        }
        boolean bytes = (header >> 4) == 0;
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            if (bytes) {
                if (pos >= d.length) return null;
                out[i] = d[pos++];
            } else {
                if (pos + 1 >= d.length) return null;
                out[i] = (short) ((d[pos] & 0xFF) | (d[pos + 1] & 0xFF) << 8);
                pos += 2;
            }
        }
        return out;
    }

    /**
     * Draws the HUD. The values are the game's own (Classic) values; fractions are num/den and are
     * clamped to 0..1.
     *
     * @param screenW the game screen's width (game pixels)
     * @param screenH the game screen's height (game pixels); the bottom half hangs from it
     * @param lives lives as the Classic HUD shows them
     * @param time the timer text as the Classic HUD shows it
     * @param rings the ring count text as the Classic HUD shows it ("034")
     * @param boss true in a boss fight (boss HUD, bossNum/bossDen = the boss meter)
     * @param gaugeNum the countdown gauge (num/gaugeDen), drawn while gaugeNum < gaugeDen
     */
    public static void paint(Graphics g, int screenW, int screenH, int lives, String time, String rings, int speedNum, int speedDen,
            int boostNum, int boostDen, boolean boss, int bossNum, int bossDen, int gaugeNum, int gaugeDen, long clockMs) {
        if (!active()) {
            return;
        }
        // HUD layer (docs/ART.md): on a plain 1/1 screen (the CLASSIC art) the HUD goes on a layer of its own
        // at its own pixels, which the platform puts over the screen; else it is drawn on g (5/4 screen)
        Graphics layer = javax.microedition.lcdui.DisplayAccess.beginHudLayer(g);
        if (layer != null) {
            try {
                paintOn(layer, screenW, screenH, lives, time, rings, speedNum, speedDen, boostNum, boostDen, boss, bossNum, bossDen,
                        gaugeNum, gaugeDen, clockMs);
            } finally {
                javax.microedition.lcdui.DisplayAccess.endHudLayer();
            }
            return;
        }
        paintOn(g, screenW, screenH, lives, time, rings, speedNum, speedDen, boostNum, boostDen, boss, bossNum, bossDen,
                gaugeNum, gaugeDen, clockMs);
    }

    private static void paintOn(Graphics g, int screenW, int screenH, int lives, String time, String rings, int speedNum, int speedDen,
            int boostNum, int boostDen, boolean boss, int bossNum, int bossDen, int gaugeNum, int gaugeDen, long clockMs) {
        int[] eff = HdArt.effectiveScale(g, 4, 5);
        // ring icon flashes red at 0 rings, as in the 240x320 build (anims 3 / 11: 2 + 2 ticks of 40 ms)
        boolean red = "000".equals(rings) && (clockMs / 80) % 2 == 1;
        int whole = boss ? (red ? F_BOSS_RING : F_BOSS) : (red ? F_HUD_RING : F_HUD);
        // The boss panel is 230 px wide: on a screen narrower than that (176 game px = 220) it moves
        // left so that its BOSS label stays on the screen (the 240x320 screen shows it whole)
        int shift = 0;
        if (boss) {
            int[] b = hud.frameBounds(F_BOSS, 0, 0, 0);
            int over = (b == null ? 0 : CX + b[2]) - screenW * 5 / 4;
            shift = over > 0 ? -Resample.ceilDiv(over * eff[0], eff[1]) : 0;
        }
        // top half (rows above the 240x320 screen's centre) from the top, bottom half from the bottom
        draw(g, 0, piece(eff, whole, 0, 0, 0, CY, W240, true), true, 0);
        draw(g, screenH, piece(eff, whole, 0, 0, CY, H320, W240, false), false, shift);
        // meters (cut to their value from the left; the boss meter empties from its left end)
        int speedW = frac(59, speedNum, speedDen);
        if (speedW > 0) {
            draw(g, screenH, piece(eff, F_SPEED, 0, FILL_DY, 0, H320, frameLeft(F_SPEED) + speedW, false), false, shift);
        }
        int boostW = frac(boss ? BOSS_BOOST_W : 121, boostNum, boostDen);
        if (boostW > 0) {
            draw(g, screenH, piece(eff, F_BOOST, 0, FILL_DY, 0, H320, frameLeft(F_BOOST) + boostW, false), false, shift);
        }
        if (boss) {
            int bw = frac(53, bossNum, bossDen);
            if (bw > 0) {
                draw(g, screenH, pieceFrom(eff, F_BOSS_FILL, frameLeft(F_BOSS_FILL) + 53 - bw), false, shift);
            }
        }
        // countdown gauge (anims 6 and 7: frame and fill), under the TIME panel
        if (gaugeNum < gaugeDen) {
            draw(g, 0, piece(eff, F_GAUGE, 0, 0, 0, H320, W240, true), true, 0);
            int gw = frac(66, gaugeNum, gaugeDen);
            if (gw > 0) {
                int fill = F_GAUGE_FILL + (int) ((clockMs / 120) % 3);
                draw(g, 0, piece(eff, fill, 0, 0, 0, H320, frameLeft(fill) + gw, true), true, 0);
            }
        }
        // numbers
        text(g, eff, font, 0, 0, LIVES_X, LIVES_Y, String.valueOf(lives), true);
        text(g, eff, font, 0, 0, TIME_X, TIME_Y, time, true);
        text(g, eff, small, screenH, shift, RINGS_X, RINGS_Y, rings, false);
    }

    /**
     * The timer as the 240x320 HUD writes it: "1 : 02 . 7" (minutes, two-digit seconds, then the
     * hundredths after a full stop, unpadded), from the same arithmetic as the Classic timer
     * ("1 : 02 : 7"). The spaces give the original's spacing around ':' and '.'.
     */
    public static String timeText(long timeMs) {
        long minutes = timeMs / 1000L / 60L;
        long seconds = timeMs / 1000L - minutes * 60L;
        long hundredths = (timeMs - seconds * 1000L - minutes * 60L * 1000L) / 10L;
        return minutes + " : " + (seconds < 10L ? "0" : "") + seconds + " . " + hundredths;
    }

    static int frac(int full, int num, int den) {
        if (den <= 0 || num <= 0) {
            return 0;
        }
        long w = (long) full * num / den;
        return (int) Math.min(full, w);
    }

    /** Left edge of frame {@code f} on the 240x320 screen. */
    private static int frameLeft(int f) {
        int[] b = hud.frameBounds(f, 0, 0, 0);
        return b == null ? 0 : CX + b[0];
    }

    /** Image + where its top-left goes, in drawn pixels from the anchor (screen top-left or bottom-left). */
    static final class Piece {
        Image image;
        int x, y;
    }

    /**
     * Frame {@code f} of the HUD sprite (with aframe offset ax, ay), rows [row0, row1) and columns
     * left of {@code colEnd} of the 240x320 screen, scaled by eff; top = anchored to the top.
     */
    private static Piece piece(int[] eff, int f, int ax, int ay, int row0, int row1, int colEnd, boolean top) {
        long key = ((long) f << 48) | ((long) (row0 & 0x1FF) << 39) | ((long) (row1 & 0x1FF) << 30)
                | ((long) (colEnd & 0x3FF) << 20) | ((long) (ay & 0xFF) << 12) | ((eff[0] & 0xF) << 8) | ((eff[1] & 0xF) << 4) | (top ? 1 : 0);
        Piece p = PIECES.get(key);
        if (p == null) {
            p = make(eff, f, ax, ay, row0, row1, 0, colEnd, top);
            PIECES.put(key, p);
        }
        return p;
    }

    /** Frame {@code f}, columns from {@code colStart} on (bottom-anchored). */
    private static Piece pieceFrom(int[] eff, int f, int colStart) {
        long key = (1L << 62) | ((long) f << 48) | ((long) (colStart & 0x3FF) << 20) | ((eff[0] & 0xF) << 8) | ((eff[1] & 0xF) << 4);
        Piece p = PIECES.get(key);
        if (p == null) {
            p = make(eff, f, 0, 0, 0, H320, colStart, W240 * 2, false);
            PIECES.put(key, p);
        }
        return p;
    }

    private static Piece make(int[] eff, int f, int ax, int ay, int row0, int row1, int col0, int col1, boolean top) {
        Piece p = new Piece();
        int[] box = hud.frameBounds(f, ax, ay, 0);
        if (box == null) {
            return p;
        }
        int[] px = hud.renderFrame(f, 0, ax, ay, 0, box);
        int w = box[2] - box[0];
        // on the 240x320 screen
        int sx = CX + box[0], sy = CY + box[1];
        int x0 = Math.max(sx, col0), x1 = Math.min(sx + w, col1);
        int y0 = Math.max(sy, row0), y1 = Math.min(sy + (box[3] - box[1]), row1);
        if (x1 <= x0 || y1 <= y0) {
            return p;
        }
        int cw = x1 - x0, ch = y1 - y0;
        int[] cut = new int[cw * ch];
        for (int y = 0; y < ch; y++) {
            System.arraycopy(px, (y0 - sy + y) * w + (x0 - sx), cut, y * cw, cw);
        }
        // from the anchor: the top-left corner, or the bottom-left (320 rows up)
        int ay0 = top ? y0 : y0 - H320;
        Resample.Out o = Resample.scale(cut, cw, ch, x0, ay0, eff[0], eff[1]);
        if (o.w > 0 && o.h > 0) {
            p.image = Image.createRGBImage(o.argb, o.w, o.h, true);
            p.x = o.x;
            p.y = o.y;
        }
        return p;
    }

    private static void draw(Graphics g, int anchorY, Piece p, boolean top, int dx) {
        if (p != null && p.image != null) {
            g.drawNative(p.image, 0, top ? 0 : anchorY, p.x + dx, p.y, 0);
        }
    }

    /** Draws {@code s} with the 240x320 font, its top-left at (x, y) of the 240x320 screen (y from the anchor). */
    private static void text(Graphics g, int[] eff, HdFont font, int anchorY, int dx, int x, int y, String s, boolean top) {
        int pen = x;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ') {
                pen += font.spaceWidth();
                continue;
            }
            int f = font.charFrame(c);
            Piece p = glyph(eff, font, f, pen, y);
            if (p.image != null) {
                g.drawNative(p.image, 0, top ? 0 : anchorY, p.x + dx, p.y, 0);
            }
            pen += font.advance(f);
        }
    }

    private static final Map<Long, Piece> GLYPHS = new HashMap<Long, Piece>();

    private static Piece glyph(int[] eff, HdFont font, int f, int x, int y) {
        long key = (font == small ? 1L << 62 : 0) | ((long) (f & 0xFFFF) << 40) | ((long) (x & 0x3FF) << 28) | ((long) (y & 0x3FF) << 16)
                 | ((eff[0] & 0xF) << 4) | (eff[1] & 0xF);
        Piece p = GLYPHS.get(key);
        if (p == null) {
            p = new Piece();
            SpriteView v = font.view();
            int[] box = v.frameBounds(f, 0, 0, 0);
            if (box != null && box[2] > box[0] && box[3] > box[1]) {
                int[] px = v.renderFrame(f, font == small ? SMALL_PALETTE : FONT_PALETTE, 0, 0, 0, box);
                Resample.Out o = Resample.scale(px, box[2] - box[0], box[3] - box[1], x + box[0], y + box[1], eff[0], eff[1]);
                if (o.w > 0 && o.h > 0) {
                    p.image = Image.createRGBImage(o.argb, o.w, o.h, true);
                    p.x = o.x;
                    p.y = o.y;
                }
            }
            GLYPHS.put(key, p);
        }
        return p;
    }

    /** Drops the cached pictures (the jar or the screen scale changed). */
    public static synchronized void clear() {
        loadedFrom = null;
        PIECES.clear();
        GLYPHS.clear();
    }
}
