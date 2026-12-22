package unleashed.advance.game;

import javax.microedition.lcdui.Graphics;
import unleashed.advance.stage.OriginalSprite;

/**
 * The HUD, drawn like the original's (Game.drawLevelAndHud) from the original HUD sprite and font:
 * lives and timer in the top bar, ring counter, speed meter and boost gauge in the bottom bar, the
 * air countdown under water. On wide screens the bars are spread the way the Classic port spreads
 * them (docs/GAME-CHANGES.md, "Widescreen", HUD): the gaps repeat columns that are the same all
 * the way down, so no pixel is stretched.
 */
final class Hud {
    /** The level view: y 16 to 204 (Game.viewOffsetY, viewHeight = 220 - 32). */
    static final int VIEW_TOP = 16, VIEW_HEIGHT = 188;
    private static final int BASE = 176;
    private static final int PANEL = 5524879; // 0x544D8F, the timer and lives background

    private final OriginalSprite hud, font;
    private final int[] clip = new int[4];

    Hud(Art art) {
        this.hud = art.hud;
        this.font = art.font;
    }

    /** Values to show. */
    static final class Values {
        int lives, rings;
        long timeMs;
        /** 0..100 like the original's meters. */
        int speedPercent, boostPercent;
        /** Air left 0..20000, 20000 = full (not shown). */
        int air = 20000;
    }

    void draw(Graphics g, int w, int h, Values v) {
        int extra = w - BASE;
        g.setClip(0, 0, w, h);
        drawStatic(g, w, h);
        // timer and lives
        g.setColor(PANEL);
        g.fillRect((extra >> 1) + 70, 7, 45, 8);
        font.drawString(g, formatTime(v.timeMs), (extra >> 1) + 70, 7, 0);
        g.setColor(PANEL);
        g.fillRect(30, 5, 5, 8);
        font.drawString(g, "" + v.lives, 30, 5, 0);
        // speed meter (the original's width grows with the speed squared)
        int sp = Math.max(0, Math.min(100, v.speedPercent));
        g.setClip(38, 213, sp * sp * (125 + extra) / 10000, 5);
        paint(g, 1, w, h);
        g.setClip(0, 0, w, h);
        // rings
        int r = Math.max(0, Math.min(999, v.rings));
        font.setPalette(0);
        font.drawString(g, "" + r / 100 + r / 10 % 10 + r % 10, 21, 212, 0);
        // boost gauge
        g.setClip(42, h - 13, (122 + extra) * Math.max(0, Math.min(100, v.boostPercent)) / 100, 5);
        paint(g, 2, w, h);
        g.setClip(0, 0, w, h);
        // air countdown
        if (v.air < 20000) {
            g.setClip(0, 18, 55, 31);
            paint(g, 3, w, h);
            g.setClip(0, 18, 53 * Math.max(0, v.air) / 20000, 31);
            paint(g, 4, w, h);
        }
        g.setClip(0, 0, w, h);
    }

    /** The parts that never change: the bars, the meter frames, the ring icon (as the original draws them). */
    private void paintStatic(Graphics g, int w, int h) {
        g.setClip(0, 0, w, h);
        g.setColor(0);
        g.fillRect(0, 0, w, VIEW_TOP);
        g.fillRect(0, VIEW_TOP + VIEW_HEIGHT, w, h - VIEW_TOP - VIEW_HEIGHT);
        paint(g, 0, w, h);
        paint(g, 14, w, h);
        paint(g, 10, w, h);
        g.setClip(17, h - 9, 25, 8);
        paint(g, 11, w, h);
        g.setClip(42, h - 13, 125 + (w - BASE), 5);
        paint(g, 12, w, h);
        g.setClip(0, 0, w, h);
    }

    // the static parts drawn once per screen size into two see-through images (top and bottom rows)
    private int cacheW = -1, cacheH = -1, topRows, bottomFrom;
    private javax.microedition.lcdui.Image cacheTop, cacheBottom;
    /** Draw the static parts from the cache (false: every frame, for comparisons). */
    static boolean cache = true;

    private void drawStatic(Graphics g, int w, int h) {
        if (!cache) {
            paintStatic(g, w, h);
            return;
        }
        if (w != cacheW || h != cacheH) buildCache(w, h);
        if (cacheTop != null) g.drawImage(cacheTop, 0, 0, Graphics.TOP | Graphics.LEFT);
        if (cacheBottom != null) g.drawImage(cacheBottom, 0, bottomFrom, Graphics.TOP | Graphics.LEFT);
    }

    /** Over black and over white: where the two differ the HUD is see-through (as the stage's tile chunks). */
    private void buildCache(int w, int h) {
        cacheW = w;
        cacheH = h;
        javax.microedition.lcdui.Image img = javax.microedition.lcdui.Image.createImage(w, h);
        Graphics ig = img.getGraphics();
        int[] black = new int[w * h], white = new int[w * h];
        ig.setColor(0x000000);
        ig.fillRect(0, 0, w, h);
        paintStatic(ig, w, h);
        img.getRGB(black, 0, w, 0, 0, w, h);
        ig.setClip(0, 0, w, h);
        ig.setColor(0xFFFFFF);
        ig.fillRect(0, 0, w, h);
        paintStatic(ig, w, h);
        img.getRGB(white, 0, w, 0, 0, w, h);
        int[] out = new int[w * h];
        int firstEmpty = h, lastEmpty = -1;
        for (int y = 0; y < h; y++) {
            boolean any = false;
            for (int x = 0; x < w; x++) {
                int i = y * w + x, b = black[i], wh = white[i];
                if (b == wh) { out[i] = b | 0xFF000000; any = true; continue; }
                int a = 255 - (((wh >> 8) & 255) - ((b >> 8) & 255));
                if (a <= 0) continue;
                any = true;
                out[i] = a << 24 | Math.min(255, ((b >> 16) & 255) * 255 / a) << 16 | Math.min(255, ((b >> 8) & 255) * 255 / a) << 8
                        | Math.min(255, (b & 255) * 255 / a);
            }
            if (!any) { firstEmpty = Math.min(firstEmpty, y); lastEmpty = Math.max(lastEmpty, y); }
        }
        // rows from the first empty row to the last one are skipped if they are all empty
        topRows = h;
        bottomFrom = h;
        if (firstEmpty < h) {
            boolean allEmpty = true;
            for (int y = firstEmpty; y <= lastEmpty && allEmpty; y++) {
                for (int x = 0; x < w; x++) if (out[y * w + x] != 0) { allEmpty = false; break; }
            }
            if (allEmpty) { topRows = firstEmpty; bottomFrom = lastEmpty + 1; }
        }
        cacheTop = topRows > 0 ? javax.microedition.lcdui.Image.createRGBImage(java.util.Arrays.copyOf(out, topRows * w), w, topRows, true) : null;
        cacheBottom = bottomFrom < h ? javax.microedition.lcdui.Image.createRGBImage(java.util.Arrays.copyOfRange(out, bottomFrom * w, h * w), w, h - bottomFrom, true) : null;
    }

    /** Game.formatElapsedTime: "m : ss : hh". */
    static String formatTime(long ms) {
        long m = ms / 60000, s = ms / 1000 % 60, hh = ms % 1000 / 10;
        return m + " : " + (s < 10 ? "0" : "") + s + " : " + hh;
    }

    /** HUD anim {@code anim} (laid out for 176 x 220, anchor at the centre), spread across a wide screen. */
    private void paint(Graphics g, int anim, int w, int h) {
        if (hud == null) return; // no HUD sprite (a 240x320 stage without the 176x220 files): the numbers only
        int extra = w - BASE;
        if (extra <= 0) {
            hud.paintAFrame(g, anim, 0, w >> 1, h >> 1, 0);
            return;
        }
        int x = BASE >> 1, y = h >> 1;
        spread(g, anim, x, y, extra, -1000, 18, 40, 136, 8);
        spread(g, anim, x, y, extra, 18, h - 34, 1000, 1000, 8);
        spread(g, anim, x, y, extra, h - 34, 1000, 64, 64, 16);
    }

    /**
     * Rows y0..y1-1 of the anim: layout columns left of cut1 stay left, columns from cut2 go to the
     * right edge, the ones between to the middle; the gaps repeat the {@code period} columns left of
     * each cut.
     */
    private void spread(Graphics g, int anim, int x, int y, int extra, int y0, int y1, int cut1, int cut2, int period) {
        clip[0] = g.getClipX(); clip[1] = g.getClipY(); clip[2] = g.getClipWidth(); clip[3] = g.getClipHeight();
        int middle = cut1 < cut2 ? extra >> 1 : extra;
        piece(g, anim, x, y, -1000, cut1, y0, y1);
        repeat(g, anim, x, y, cut1, 0, period, cut1, cut1 + middle, y0, y1);
        if (cut1 < cut2) {
            piece(g, anim, x + middle, y, cut1 + middle, cut2 + middle, y0, y1);
            repeat(g, anim, x, y, cut2, middle, period, cut2 + middle, cut2 + extra, y0, y1);
        }
        piece(g, anim, x + extra, y, cut2 + extra, 1000 + extra, y0, y1);
        g.setClip(clip[0], clip[1], clip[2], clip[3]);
    }

    private void repeat(Graphics g, int anim, int x, int y, int cut, int offset, int period, int from, int to, int y0, int y1) {
        for (int shift = offset + period; cut - period + shift < to; shift += period) {
            piece(g, anim, x + shift, y, Math.max(cut - period + shift, from), Math.min(cut + shift, to), y0, y1);
        }
    }

    private void piece(Graphics g, int anim, int x, int y, int x0, int x1, int y0, int y1) {
        int l = Math.max(x0, clip[0]), t = Math.max(y0, clip[1]);
        int r = Math.min(x1, clip[0] + clip[2]), b = Math.min(y1, clip[1] + clip[3]);
        if (l < r && t < b) {
            g.setClip(l, t, r - l, b - t);
            hud.paintAFrame(g, anim, 0, x, y, 0);
        }
    }
}
