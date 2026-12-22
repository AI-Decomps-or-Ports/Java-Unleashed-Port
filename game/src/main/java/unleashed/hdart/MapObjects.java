package unleashed.hdart;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * AREA (b): objects, enemies, bosses, items and stage backgrounds, Classic pack 7 and the tilesets.
 * Only this file changes for this area (plus the background drawing
 * hooks in Entity.drawLayer and LoadedStage.drawLayer, which only call
 * {@link #drawBackground}).
 *
 * <p>Sprites: every Classic animation is listed (C = keep the Classic art). Matched by role and look
 * on side-by-side sheets, then checked by bounding box at world scale (feet, contact points and
 * anchors within a few pixels of the Classic frame, see docs/ART.md). Rules for every table:
 * a Classic animation (or animation frame) that draws nothing never gets v1.2.5 art (v1.2.5 often
 * has art in slots that are empty in v1.2.9: Eggman on foot in 7/30, pillars and vines in 7/1, ...);
 * v1.2.5 slots that moved are followed (v1.2.9's piranha 7/38 and caterpillar 7/39 are part of
 * v1.2.5's enemy sheet 7/4; v1.2.9's curls 7/40 are v1.2.5's 7/38).
 *
 * <p>Ground tilesets (8-11 entry 1) stay Classic: v1.2.5's levels are different maps. The
 * background (layer 0) is replaced by v1.2.5's painted background of the same city, see
 * {@link #drawBackground}.
 */
public final class MapObjects implements AreaMap {
    private static final int C = Binding.CLASSIC, A = Binding.AUTO;

    @Override
    public Binding bind(String pack, int entry) {
        if (!"7".equals(pack)) {
            return null; // tilesets: Classic (backgrounds go through the layer hook, not a binding)
        }
        switch (entry) {
            case 1: // springs, rainbow hoops, dash pads
                return Binding.to("7", 1)
                        .anims(C, C, C, C, C, C, C, C, C, C, C, C, C, C, C, C, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, C, C, C, 44, C, C, C, C, C, C, C, C, C, C, C, C, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68, 69, 70, 71, 72, C, C, C, C, C)
                        .note("springs, rainbow hoops, dash pads");
            case 4: // Egg Fighter (blue robot)
                return Binding.to("7", 4)
                        .anims(13, 14, 15, 16, C, 18, 57, 32, 32, 49, 50, 51, 52, 53, 54, 55)
                        .aframes(5, A, A, A, A, A, A, A, A, C, A)
                        .note("Egg Fighter (blue robot): its own pixels, about 5 px taller than Classic (no-blur rule)");
            case 5: // vines
                return Binding.to("7", 5)
                        .anims(14, 15, C)
                        .note("vines");
            case 6: // rings, monitors, emeralds
                return Binding.to("7", 6)
                        .anims(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 19, 18, 22, 21, 25, 24, 28, 27, 31, 30, 34, 33, 37, 36, 17)
                        .aframes(31, 0)
                        .ownTime(8) // F-ART1: the ring shows all of v1.2.5's spin frames at its own pace
                        .animOffset(9, 0, -16)
                        .animOffset(17, 0, -25)
                        .animOffset(19, 0, -25)
                        .animOffset(21, 0, -25)
                        .animOffset(23, 0, -25)
                        .animOffset(25, 0, -25)
                        .animOffset(27, 0, -25)
                        .animOffset(29, 0, -25)
                        .note("still emeralds and the ring sparkle sit lower in v1.2.5: offset to the Classic anchor");
            case 7: // goal ring
                return Binding.to("7", 7)
                        .anims(0, 1, 2, 3, 4, 5, 6, 7)
                        .animOffset(3, 0, -21)
                        .animOffset(4, 0, -21)
                        .note("goal ring");
            case 8: // bubbles, seaweed
                return Binding.to("7", 8)
                        .anims(0, 1, 1, 1, 1)
                        .aframes(2, 0)
                        .aframes(3, 0)
                        .aframes(4, 0)
                        .note("bubbles, seaweed");
            case 10: // flower, bubble pod
                return Binding.to("7", 10)
                        .anims(0, 1, 2)
                        .note("flower, bubble pod");
            case 11: // wood debris, breakable logs
                return Binding.to("7", 11)
                        .anims(C, C, 2, 3, 4, 5, C, C, C, 9, 10, 11, 12, C, C, 15, 16, 17, 18, C, C, C, C, C, C, C)
                        .note("wood debris, breakable logs");
            case 12: // platforms
                return Binding.to("7", 12)
                        .anims(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, C, C, C, 18, 19, C, C, C, C, 24, 25)
                        .note("platforms");
            case 14: // fish robot boss
                return Binding.to("7", 14)
                        .anims(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 12, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, C)
                        .aframes(14, 0)
                        .note("fish robot boss");
            case 15: // Spagonia scenery
                return Binding.to("7", 15)
                        .anims(18, 31, 34)
                        .note("Spagonia scenery");
            case 20: // crystals, ENEMY tag
                return Binding.to("7", 20)
                        .anims(0, 1, 2, C)
                        .aframes(0, C, A, A, A, A, A, A, A, A, A, A)
                        .note("crystals, ENEMY tag");
            case 21: // explosion
                return Binding.to("7", 21)
                        .anims(0)
                        .note("explosion");
            case 24: // small fx
                return Binding.to("7", 24)
                        .anims(C, C, C, C, C, 5, 6)
                        .note("small fx");
            case 26: // star posts
                return Binding.to("7", 26)
                        .anims(0, 1, 2)
                        .note("star posts");
            case 27: // crusher
                return Binding.to("7", 27)
                        .anims(0)
                        .note("crusher");
            case 28: // flame jets
                return Binding.to("7", 28)
                        .anims(C, 1, C, 3, C, C, 6, 1, 1, C, C)
                        .aframes(7, 0)
                        .aframes(8, 0)
                        .note("flame jets");
            case 30: // Eggman boss
                return Binding.to("7", 30)
                        .anims(C, C, C, C, C, C, C, C, C, C, 10, 11, 12, 13, 14, 15, C, C, 18, 19, 20, C, C, 23, C, C, 26, C, 28, C, C, C, C, C, C, C, 36, 37, 38, 39, 40, C, C, C, C, C, C, C, C, 49, 50, C, C, C, C, 55, 56, 57)
                        .note("Eggman boss");
            case 34: // magnets
                return Binding.to("7", 34)
                        .anims(0, 1, 2, 3)
                        .note("magnets");
            case 36: // spikes
                return Binding.to("7", 36)
                        .anims(0, 0)
                        .note("spikes");
            case 37: // big platforms
                return Binding.to("7", 37)
                        .anims(C, C, 2, C, C, C, C, C, 8, C, 10, C, 12, C, C, C)
                        .note("big platforms");
            case 38: // piranha (v1.2.5 enemy sheet)
                return Binding.to("7", 4)
                        .anims(0, 1, 2, 3, 4, 59)
                        .aframes(4, A, A, A, A, A, A, A, A, A, A, C, A)
                        .note("piranha (v1.2.5 enemy sheet)");
            case 39: // caterpillar (v1.2.5 enemy sheet)
                return Binding.to("7", 4)
                        .anims(5, 6, 7, 8, 27, 10, 11, 12, 30, 30, C, 59)
                        .aframes(5, C, C, A, A, A, A, A, A, A, A, A, A, A, A)
                        .aframes(7, C, C, A, A, A, A, A, A, A, A, A)
                        .note("caterpillar (v1.2.5 enemy sheet)");
            case 40: // curls
                return Binding.to("7", 38)
                        .anims(0, 1)
                        .note("curls");
            default:
                return null; // 7/22 trick buttons: MapUi; 7/25, 7/29: no Classic art; characters: MapCharacters
        }
    }

    // ---- backgrounds ----

    /**
     * v1.2.5 level packs 12..22 (its stage table): tileset pack = 8 + (value & 0xFF); 0x100 = night
     * (the tileset's palette 1).
     */
    private static final int[] HD_LEVEL_TILESET = {0, 256, 0, 1025, 1, 513, 3, 259, 2, 258, 514};
    /**
     * v1.2.9 level -> v1.2.5 level pack whose painted background replaces layer 0: Chun-Nan day
     * (p12), Chun-Nan night (p13), Apotos 1, 2 and boss (p15, p16, p17), Spagonia day (p18),
     * Spagonia night (p19), Spagonia boss (p18: v1.2.5's last boss stage p22 is drawn with the
     * Mazuri tileset, a desert town, so it isn't Spagonia's city). Level 8 (only with the stages125
     * extra): Mazuri act 1, p20; level 9 (only with the chunnan3 extra): Chun-Nan act 3, p14.
     */
    private static final int[] BG_LEVEL = {12, 13, 15, 16, 17, 18, 19, 18,
        20, // PORT (stages125): level 8 is Mazuri act 1 (only while it is played, docs/STAGES125.md)
        14, // PORT (stages125): level 9 is Chun-Nan act 3 (only while it is played)
    };

    private static final Object LOCK = new Object();
    private static Object bgPacks;
    private static Image[] bgImages = new Image[BG_LEVEL.length];
    /** The pictures' pixels, and nearest-neighbour copies at another scale (key "level n/d"). */
    private static int[][] bgPixels = new int[BG_LEVEL.length][];
    private static final java.util.Map<String, Image> bgScaled = new java.util.HashMap<String, Image>();
    private static boolean[] bgFailed = new boolean[BG_LEVEL.length];

    /**
     * Draws the MOBILE JAVA background of v1.2.9 level {@code level} in place of Classic layer 0.
     * Returns false (draw the Classic layer) when the art is off, no 240x320 jar is installed, or
     * the background can't be built.
     *
     * <p>The painted picture is scaled to world size (4/5, the 20 px tiles become 16 px). Scroll:
     * across, v1.2.5's own rule, camera x * bgCols / levelCols (the picture moves at the share of
     * the stage its width is: 768 / 4000 px on Chun-Nan 1), repeating; down, proportional over the
     * stage's height so the picture always covers the view (v1.2.5's levels are 2-3 times taller
     * than its picture's share; ours aren't, so the same factor would scroll past its bottom).
     *
     * @param camX camera (map pixel at the view's left), @param camY camera top
     * @param x0 screen x of the view's left, @param y0 screen y of its top, @param w view width,
     * @param h view height, @param levelW stage width in pixels, @param levelH stage height
     */
    public static boolean drawBackground(Graphics g, int level, int camX, int camY, int x0, int y0, int w, int h,
            int levelW, int levelH) {
        return drawBackground(g, level, camX, camY, x0, y0, w, h, levelW, levelH, 0, 0);
    }

    /**
     * As {@link #drawBackground(Graphics, int, int, int, int, int, int, int, int, int)}, and also into
     * {@code extTop} rows above and {@code extBottom} rows below the view (HUD = MOBILE: the stage
     * shows under the 240x320 HUD). The picture sits exactly where it sits for the view alone: its
     * scroll is worked out from the view's own camera and height; rows the picture doesn't reach take
     * its top or bottom colour.
     */
    public static boolean drawBackground(Graphics g, int level, int camX, int camY, int x0, int y0, int w, int h,
            int levelW, int levelH, int extTop, int extBottom) {
        if (!HdArt.active() || g == null || level < 0 || level >= BG_LEVEL.length) {
            return false;
        }
        int[] eff = HdArt.effectiveScale(g, 4, 5);
        Image bg = background(level, eff[0], eff[1]);
        if (bg == null) {
            return false;
        }
        // in the pixels the picture is drawn in: device pixels on a 5/4 screen, game pixels otherwise
        int rn = eff[2] != 0 ? g.renderScaleNum() : 1, rd = eff[2] != 0 ? g.renderScaleDen() : 1;
        long levelWs = (long) levelW * rn / rd, levelHs = (long) levelH * rn / rd, hs = (long) h * rn / rd;
        long ws = (long) w * rn / rd + 1, camXs = (long) camX * rn / rd, camYs = (long) camY * rn / rd;
        int bw = bg.getWidth(), bh = bg.getHeight();
        long sx = camXs * bw / Math.max(1, levelWs);
        long sy = coverScroll(camYs, levelHs, hs, bh);
        // BACKGROUND SCROLL: PARALLAX: also down at the rate it moves across, from where it is at the stage's start
        boolean parallax = unleashed.port.GameOptions.backgroundParallax;
        long anchor = (long) parallaxAnchor(level, camY) * rn / rd;
        if (parallax) {
            sy = coverScroll(anchor, levelHs, hs, bh) + Math.floorDiv((camYs - anchor) * bw, Math.max(1, levelWs));
        }
        int cx = g.getClipX(), cy = g.getClipY(), cw = g.getClipWidth(), ch = g.getClipHeight();
        g.clipRect(x0, y0 - extTop, w, h + extTop + extBottom);
        if (parallax) {
            repeatEdgeRows(g, bg, x0, y0, -sy, (long) -extTop * rn / rd - 1, (long) (h + extBottom) * rn / rd + 1, sx, ws);
            for (long ox = -floorMod((int) (sx % bw), bw); ox < ws; ox += bw) {
                g.drawNative(bg, x0, y0, (int) ox, (int) -sy, 0);
            }
            g.setClip(cx, cy, cw, ch);
            return true;
        }
        // picture top above the (extended) view's top? if not, its top colour fills the rows above it
        long topGap = (-sy * rd + rn - 1) / rn + extTop; // game rows from the extended top to the picture
        if (topGap > 0) {
            g.setColor(topColor[level]);
            g.fillRect(x0, y0 - extTop, w, (int) topGap);
        }
        long picBottom = ((long) bh - sy) * rd / rn; // game rows from y0 to the picture's bottom
        if (picBottom < h + extBottom) {
            g.setColor(bottomColor[level]);
            g.fillRect(x0, y0 + (int) Math.max(0, picBottom), w, (int) (h + extBottom - Math.max(0, picBottom)));
        }
        for (long ox = -floorMod((int) (sx % bw), bw); ox < ws; ox += bw) {
            g.drawNative(bg, x0, y0, (int) ox, (int) -sy, 0);
        }
        g.setClip(cx, cy, cw, ch);
        return true;
    }

    /**
     * PORT (stages125, docs/STAGES125.md): a 240x320 stage's background as that build places it: its
     * picture (its background layer) with its top-left at ({@code sx}, {@code sy}) of the picture in that
     * build's pixels (repeating across), drawn from ({@code x0}, {@code y0}) over {@code w} x {@code h} and
     * the bands above and below. Returns false when there is no picture.
     */
    public static boolean drawBackgroundAt(Graphics g, int level, int sx, int sy, int x0, int y0, int w, int h, int extTop, int extBottom) {
        return drawBackgroundAt(g, level, sx, sy, x0, y0, w, h, extTop, extBottom, false);
    }

    /**
     * As above; {@code repeatRows} (BACKGROUND SCROLL: PARALLAX, where the picture can come down or go up into
     * the view): above the picture its top row goes on up, below it its bottom row goes on down (whole rows,
     * no blending) instead of the plain colours.
     */
    public static boolean drawBackgroundAt(Graphics g, int level, int sx, int sy, int x0, int y0, int w, int h, int extTop, int extBottom,
            boolean repeatRows) {
        if (!HdArt.active() || g == null || level < 0 || level >= BG_LEVEL.length) {
            return false;
        }
        Image base = background(level);
        int[] eff = HdArt.effectiveScale(g, 4, 5);
        Image bg = background(level, eff[0], eff[1]);
        if (bg == null || base == null) {
            return false;
        }
        int rn = eff[2] != 0 ? g.renderScaleNum() : 1, rd = eff[2] != 0 ? g.renderScaleDen() : 1;
        int bw = bg.getWidth();
        // its pixels -> the picture's drawn pixels
        long sxs = (long) sx * bw / base.getWidth(), sys = (long) sy * bw / base.getWidth();
        long ws = (long) w * rn / rd + 1;
        int cx = g.getClipX(), cy = g.getClipY(), cw = g.getClipWidth(), ch = g.getClipHeight();
        g.clipRect(x0, y0 - extTop, w, h + extTop + extBottom);
        if (repeatRows) {
            repeatEdgeRows(g, bg, x0, y0, -sys, (long) -extTop * rn / rd - 1, (long) (h + extBottom) * rn / rd + 1, sxs, ws);
            for (long ox = -floorMod((int) (sxs % bw), bw); ox < ws; ox += bw) {
                g.drawNative(bg, x0, y0, (int) ox, (int) -sys, 0);
            }
            g.setClip(cx, cy, cw, ch);
            return true;
        }
        long topGap = (-(sys - (long) extTop * rn / rd) * rd + rn - 1) / rn; // game rows above the picture's top
        if (topGap > 0) {
            g.setColor(topColor[level]);
            g.fillRect(x0, y0 - extTop, w, (int) Math.min(topGap, h + extTop + extBottom));
        }
        long picBottom = ((long) bg.getHeight() - sys) * rd / rn;
        if (picBottom < h + extBottom) {
            g.setColor(bottomColor[level]);
            g.fillRect(x0, y0 + (int) Math.max(-extTop, picBottom), w, (int) (h + extBottom - Math.max(-extTop, picBottom)));
        }
        for (long ox = -floorMod((int) (sxs % bw), bw); ox < ws; ox += bw) {
            g.drawNative(bg, x0, y0, (int) ox, (int) -sys, 0);
        }
        g.setClip(cx, cy, cw, ch);
        return true;
    }

    /**
     * The picture's scroll down as the art switch places it on a 176x220 stage (BACKGROUND SCROLL: ORIGINAL):
     * proportional over the stage's height so the picture always covers the view, or its bottom at the
     * view's bottom when it can't (camera, stage, view and picture heights in the picture's drawn pixels).
     */
    public static long coverScroll(long camY, long levelH, long viewH, long picH) {
        return levelH > viewH && picH > viewH ? Math.max(0, Math.min(camY, levelH - viewH)) * (picH - viewH) / (levelH - viewH) : picH - viewH;
    }

    // ---- BACKGROUND SCROLL: PARALLAX (unleashed.port.GameOptions.backgroundParallax) ----

    private static int anchorLevel = -1, anchorCamera = Integer.MIN_VALUE;

    /** A stage starts (again, from its start): the next background drawn takes its camera as the anchor. */
    public static void resetParallaxAnchor() {
        synchronized (LOCK) {
            anchorLevel = -1;
            anchorCamera = Integer.MIN_VALUE;
        }
    }

    /**
     * PARALLAX's anchor: the camera (y) the background of {@code level} was first drawn with since the stage
     * started, so the picture's horizon is where ORIGINAL puts it at the stage's start (its camera units: game
     * pixels, or that build's for the 240x320 stages). Taken whatever the setting, so switching it is the same.
     */
    public static int parallaxAnchor(int level, int camera) {
        synchronized (LOCK) {
            if (anchorLevel != level || anchorCamera == Integer.MIN_VALUE) {
                anchorLevel = level;
                anchorCamera = camera;
            }
            return anchorCamera;
        }
    }

    private static final java.util.Map<Image, Image[]> edgeStrips = new java.util.IdentityHashMap<Image, Image[]>();
    private static final int STRIP_H = 16;

    /**
     * Above the picture (its top at device row {@code top} from {@code y0}) its top row repeated up to device row
     * {@code from}, below it its bottom row repeated down to {@code to}; across as the picture repeats
     * ({@code sx}: the picture's pixel at the left, {@code ws}: the width in device pixels). Whole rows only.
     */
    private static void repeatEdgeRows(Graphics g, Image bg, int x0, int y0, long top, long from, long to, long sx, long ws) {
        Image[] strips;
        synchronized (LOCK) {
            strips = edgeStrips.get(bg);
            if (strips == null) {
                int bw = bg.getWidth(), bh = bg.getHeight();
                int[] row = new int[bw];
                strips = new Image[2];
                for (int k = 0; k < 2; k++) {
                    bg.getRGB(row, 0, bw, 0, k == 0 ? 0 : bh - 1, bw, 1);
                    int[] px = new int[bw * STRIP_H];
                    for (int y = 0; y < STRIP_H; y++) {
                        for (int x = 0; x < bw; x++) {
                            px[y * bw + x] = row[x] | 0xFF000000;
                        }
                    }
                    strips[k] = Image.createRGBImage(px, bw, STRIP_H, false);
                }
                if (edgeStrips.size() > 16) {
                    edgeStrips.clear();
                }
                edgeStrips.put(bg, strips);
            }
        }
        int bw = bg.getWidth();
        long bottom = top + bg.getHeight();
        for (long ox = -floorMod((int) (sx % bw), bw); ox < ws; ox += bw) {
            for (long oy = top - STRIP_H; oy + STRIP_H > from; oy -= STRIP_H) {
                g.drawNative(strips[0], x0, y0, (int) ox, (int) oy, 0);
            }
            for (long oy = bottom; oy < to; oy += STRIP_H) {
                g.drawNative(strips[1], x0, y0, (int) ox, (int) oy, 0);
            }
        }
    }

    /** The background picture (world size) of v1.2.9 level {@code level}, or null. */
    public static Image backgroundImage(int level) {
        if (!HdArt.active() || level < 0 || level >= BG_LEVEL.length) {
            return null;
        }
        int[] eff = HdArt.effectiveScale(null, 4, 5);
        return background(level, eff[0], eff[1]);
    }

    /** The picture of {@code level} at n/d of its own size (nearest-neighbour), or null. */
    private static Image background(int level, int n, int d) {
        Image bg = background(level);
        if (bg == null || n == d) {
            return bg;
        }
        synchronized (LOCK) {
            String key = level + " " + n + "/" + d;
            Image img = bgScaled.get(key);
            if (img == null && bgPixels[level] != null) {
                Resample.Out o = Resample.scale(bgPixels[level], bg.getWidth(), bg.getHeight(), 0, 0, n, d);
                img = Image.createRGBImage(o.argb, o.w, o.h, false);
                bgScaled.put(key, img);
            }
            return img;
        }
    }

    private static final int[] topColor = new int[BG_LEVEL.length];
    private static final int[] bottomColor = new int[BG_LEVEL.length];

    private static Image background(int level) {
        synchronized (LOCK) {
            HdPacks packs = HdArt.packs();
            if (packs != bgPacks) { // jar changed: rebuild
                bgPacks = packs;
                bgImages = new Image[BG_LEVEL.length];
                bgPixels = new int[BG_LEVEL.length][];
                bgScaled.clear();
                bgFailed = new boolean[BG_LEVEL.length];
            }
            if (bgImages[level] == null && !bgFailed[level]) {
                try {
                    bgImages[level] = build(packs, level);
                } catch (Exception e) {
                    bgImages[level] = null;
                }
                bgFailed[level] = bgImages[level] == null;
            }
            return bgImages[level];
        }
    }

    private static Image build(HdPacks packs, int level) throws java.io.IOException {
        if (packs == null) {
            return null;
        }
        int lv = BG_LEVEL[level];
        String pack = String.valueOf(lv);
        if (!packs.has(pack)) {
            return null;
        }
        byte[] dims = packs.entry(pack, 0);
        byte[] ids = packs.entry(pack, 1);
        byte[] attrs = packs.entry(pack, 2);
        int cols = (dims[0] & 0xFF) | (dims[1] & 0xFF) << 8, rows = (dims[2] & 0xFF) | (dims[3] & 0xFF) << 8;
        SpriteView ts = HdArt.hdSprite(String.valueOf(8 + (HD_LEVEL_TILESET[lv - 12] & 0xFF)), 0);
        if (ts == null || cols <= 0 || rows <= 0 || cols * rows > ids.length) {
            return null;
        }
        int palette = (HD_LEVEL_TILESET[lv - 12] & 0x100) != 0 && ts.paletteCount() > 1 ? 1 : 0;
        final int tile = 20;
        int W = cols * tile, H = rows * tile;
        int[] px = new int[W * H];
        java.util.Map<Integer, int[]> cache = new java.util.HashMap<Integer, int[]>();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int i = c + r * cols;
                int id = ids[i] & 0xFF;
                // F-ART5: Chun-Nan's picture uses all 256 tiles of its tileset, and its last one
                // (number 255) can't be addressed because 255 means "empty": the original leaves two
                // black holes in the bottom row. A background layer has no empty cells otherwise, so
                // there it is tile 255.
                if ((id == 255 && ts.frameCount() <= 255) || id >= ts.frameCount()) {
                    continue;
                }
                int fl = i < attrs.length ? attrs[i] & 3 : 0;
                int key = id << 4 | fl;
                int[] t = cache.get(key);
                if (t == null) {
                    int dx = (fl & 1) != 0 ? tile : 0, dy = (fl & 2) != 0 ? tile : 0;
                    int[] box = ts.frameBounds(id, dx, dy, fl);
                    if (box == null || box[2] <= box[0] || box[3] <= box[1]) {
                        t = new int[0];
                    } else {
                        int[] p = ts.renderFrame(id, palette, dx, dy, fl, box);
                        t = new int[4 + p.length];
                        System.arraycopy(box, 0, t, 0, 4);
                        System.arraycopy(p, 0, t, 4, p.length);
                    }
                    cache.put(key, t);
                }
                if (t.length == 0) {
                    continue;
                }
                int bw = t[2] - t[0];
                for (int y = t[1]; y < t[3]; y++) {
                    int Y = r * tile + y;
                    if (Y < 0 || Y >= H) {
                        continue;
                    }
                    for (int x = t[0]; x < t[2]; x++) {
                        int X = c * tile + x;
                        int s = t[4 + (y - t[1]) * bw + (x - t[0])];
                        if (X < 0 || X >= W || (s >>> 24) == 0) {
                            continue;
                        }
                        px[Y * W + X] = s;
                    }
                }
            }
        }
        // The picture is opaque: fill any gap from the pixel above (or the first one below at the top)
        for (int x = 0; x < W; x++) {
            int last = 0;
            for (int y = 0; y < H; y++) {
                int v = px[y * W + x];
                if ((v >>> 24) == 0xFF) {
                    last = v;
                } else if (last != 0) {
                    px[y * W + x] = last;
                }
            }
            for (int y = H - 1, below = 0; y >= 0; y--) {
                int v = px[y * W + x];
                if ((v >>> 24) == 0xFF) {
                    below = v;
                } else if (below != 0) {
                    px[y * W + x] = below;
                }
            }
        }
        for (int i = 0; i < px.length; i++) {
            px[i] |= 0xFF000000;
        }
        topColor[level] = px.length > 0 ? px[W / 2] & 0xFFFFFF : 0;
        bottomColor[level] = px.length > 0 ? px[(H - 1) * W + W / 2] & 0xFFFFFF : 0;
        bgPixels[level] = px;
        return Image.createRGBImage(px, W, H, false); // its own pixel size (20 px tiles)
    }

    private static int floorMod(int a, int b) {
        int m = a % b;
        return m < 0 ? m + b : m;
    }

    /** Drops the built backgrounds (the art setting or the jar changed). */
    public static void clearBackgrounds() {
        synchronized (LOCK) {
            bgPacks = null;
            bgImages = new Image[BG_LEVEL.length];
            bgPixels = new int[BG_LEVEL.length][];
            bgScaled.clear();
            bgFailed = new boolean[BG_LEVEL.length];
        }
    }
}
