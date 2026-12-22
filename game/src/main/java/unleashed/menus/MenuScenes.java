package unleashed.menus;

/**
 * PORT (MENU BACKGROUND, MENU EFFECTS; docs/GAME-CHANGES.md "Menu backgrounds"): the port's own
 * menu pictures and pixel effects, as plain pixels (0xRRGGBB), so they can be made and checked
 * without the game. All original pixel art, drawn here in code: hard pixels, no blur, no alpha
 * fades (a fade is an ordered dither). The game puts them on screen (game/MenuBackgrounds).
 *
 * <ul>
 *   <li>NIGHT CITY ({@link #nightCity}): a banded night sky, twinkling stars ({@link #stars}), a
 *       stepped pixel moon, a distant ridge, a city skyline with lit windows, the ground.</li>
 *   <li>DAY &amp; NIGHT ({@link #dayNight}): a sunset (warm bands, a striped sun, warm ridges) on the
 *       left, the night city on the right, joined by a glowing stepped seam ({@link #seamLeft}):
 *       a slow wave down the middle (STRAIGHT) or a stepped diagonal (DIAGONAL).</li>
 *   <li>Widescreen sides of the game's menu art: DARKENED ART ({@link #darkenSides}), PIXEL PATTERN
 *       ({@link #patternTile}), PIXEL MOSAIC and BLUE MOSAIC ({@link #mosaicSides}).</li>
 *   <li>A stage by night ({@link #night}): one colour to one darker navy colour, pixel by pixel.</li>
 * </ul>
 * Sizes are in game pixels (the 176 to 528 x 220 screen); the screen effects work on device pixels
 * ({@code sn/sd} of a game pixel each way: 1/1, or 5/4 with the 240x320 art) and follow the game's
 * pixel grid.
 */
public final class MenuScenes {
    private MenuScenes() {
    }

    // ---- colours (the launcher's night palette, and the sunset's) ----

    /** Sky bands, top to bottom, and the row each band ends at. */
    public static final int[] NIGHT_BANDS = {0x010333, 0x0A0C5A, 0x1A1080, 0x271087, 0x35229C, 0x4335AE};
    public static final int[] SUNSET_BANDS = {0x160846, 0x281062, 0x42167E, 0x60269B, 0x8140AE, 0xA455B4};
    public static final int[] BAND_END = {41, 65, 89, 113, 137, 220};
    public static final int STAR_YELLOW = 0xFDF24C, STAR_PALE = 0xB4EDFF;
    static final int STAR_YELLOW_DIM = 0x8C8530, STAR_PALE_DIM = 0x5A7AB0;
    static final int MOON_LIGHT = 0xAFE3FE, MOON_SHADE = 0x6FAFE6, MOON_RIM = 0x4E78CB;
    static final int RIDGE = 0x17247A, BUILDING = 0x101247, WINDOW = 0x57C9FE, GROUND = 0x090C35;
    static final int SUN = 0xFFCA87, SUN_SHADE = 0xE894A9;
    static final int RIDGE_BACK = 0x492A78, RIDGE_FRONT = 0x30205D, GROUND_WARM = 0x332264;
    /** The seam, left to right: lavender, pale blue, white, pale blue. */
    public static final int[] SEAM = {0x785AD2, 0xB4EDFF, 0xF5F1FF, 0xB4EDFF};
    /** Rows: the ground line and the ground below it. */
    static final int GROUND_LINE = 187, GROUND_TOP = 189;

    // ---- the scenes ----

    /** NIGHT CITY, {@code w} x {@code h} game pixels, without its stars (see {@link #stars}). */
    public static int[] nightCity(int w, int h) {
        int[] px = new int[w * h];
        sky(px, w, h, NIGHT_BANDS);
        moon(px, w, h, moonX(w), moonY(), bodyRadius(w));
        ridge(px, w, h, 0x5EED);
        city(px, w, h, 0xC17E);
        ground(px, w, h, RIDGE, GROUND);
        return px;
    }

    /** The sunset alone (DAY &amp; NIGHT's left side), {@code w} x {@code h}. */
    public static int[] sunset(int w, int h) {
        int[] px = new int[w * h];
        sky(px, w, h, SUNSET_BANDS);
        sun(px, w, h, sunX(w), sunY(), bodyRadius(w));
        hills(px, w, h, 149, 8, RIDGE_BACK, 0xA11E);
        hills(px, w, h, 166, 6, RIDGE_FRONT, 0xB0B);
        ground(px, w, h, GROUND_WARM, GROUND_WARM);
        return px;
    }

    /**
     * DAY &amp; NIGHT: the sunset left of the seam, the night city right of it, and the seam
     * ({@code diagonal}: the stepped diagonal, else the wave down the middle).
     */
    public static int[] dayNight(int w, int h, boolean diagonal) {
        int[] day = sunset(w, h), night = nightCity(w, h), px = new int[w * h];
        for (int y = 0; y < h; y++) {
            int s = seamLeft(w, h, y, diagonal);
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                px[i] = x < s ? day[i] : x < s + SEAM.length ? SEAM[x - s] : night[i];
            }
        }
        return px;
    }

    /** Moon and sun: their centres and radius for a screen {@code w} wide. */
    static int moonX(int w) {
        // on the narrow screens the buttons take the middle: the moon peeks in at the edge
        return w >= 300 ? w - w * 18 / 100 : w - 12;
    }

    static int moonY() {
        return 62;
    }

    static int sunX(int w) {
        return w >= 300 ? w * 18 / 100 : 12;
    }

    static int sunY() {
        return 80;
    }

    static int bodyRadius(int w) {
        return w >= 300 ? 24 : 17;
    }

    /**
     * The seam's left column on row {@code y} ({@link #SEAM} is drawn from there to the right).
     * STRAIGHT ({@code diagonal} false): the middle of the screen, stepping 2 pixels at a time along a
     * slow wave. DIAGONAL: from left of the middle at the top to right of it at the bottom (a third of
     * the width across, at most 120), in steps of 2 pixels.
     */
    public static int seamLeft(int w, int h, int y, boolean diagonal) {
        int mid = w / 2 - SEAM.length / 2;
        if (diagonal) {
            int span = Math.min(120, w / 3);
            int off = (2 * y - h) * span / (2 * Math.max(1, h)); // -span/2 at the top, span/2 at the bottom
            return mid + Math.floorDiv(off, 2) * 2;
        }
        int period = 48;
        int t = ((y % period) + period) % period;
        // a triangle wave -2..2, held for whole rows: 0, 1, 2, 1, 0, -1, -2, -1 (6 rows each)
        int[] steps = {0, 1, 2, 1, 0, -1, -2, -1};
        return mid + 2 * steps[t * steps.length / period];
    }

    private static void sky(int[] px, int w, int h, int[] bands) {
        for (int y = 0; y < h; y++) {
            int band = 0;
            while (band < BAND_END.length - 1 && y >= BAND_END[band]) band++;
            java.util.Arrays.fill(px, y * w, y * w + w, bands[Math.min(band, bands.length - 1)]);
        }
    }

    /** A stepped pixel disc test: inside when the pixel's centre is within r of (cx, cy). */
    private static boolean inDisc(int x, int y, int cx, int cy, int r) {
        int dx = 2 * (x - cx) + 1, dy = 2 * (y - cy) + 1;
        return dx * dx + dy * dy <= 4 * r * r;
    }

    private static void moon(int[] px, int w, int h, int cx, int cy, int r) {
        for (int y = cy - r - 1; y <= cy + r + 1; y++) {
            for (int x = cx - r - 1; x <= cx + r + 1; x++) {
                if (x < 0 || y < 0 || x >= w || y >= h || !inDisc(x, y, cx, cy, r)) continue;
                int c = MOON_RIM;
                if (inDisc(x, y, cx - 2, cy - 2, r - 1)) c = MOON_LIGHT;
                if (inDisc(x, y, cx + r / 4, cy - r / 6, r * 5 / 9)) c = MOON_SHADE;
                px[y * w + x] = c;
            }
        }
    }

    private static void sun(int[] px, int w, int h, int cx, int cy, int r) {
        for (int y = cy - r - 1; y <= cy + r + 1; y++) {
            int below = y - cy;
            // the lower part is cut by bars that get thicker further down (rows of sky show through)
            if (below >= 0 && below % 6 >= 4 - Math.min(2, below / 8)) continue;
            for (int x = cx - r - 1; x <= cx + r + 1; x++) {
                if (x < 0 || y < 0 || x >= w || y >= h || !inDisc(x, y, cx, cy, r)) continue;
                px[y * w + x] = inDisc(x, y, cx - 3, cy - 3, r) ? SUN : SUN_SHADE;
            }
        }
    }

    /** A small repeatable random: the same picture every time. */
    static int rnd(int seed, int i) {
        int v = seed * 0x9E3779B1 + i * 0x85EBCA6B;
        v ^= v >>> 15;
        v *= 0x2C1B3C6D;
        v ^= v >>> 12;
        v *= 0x297A2D39;
        v ^= v >>> 15;
        return v & 0x7FFFFFFF;
    }

    /** The distant ridge: stepped peaks, filled down to the ground line. */
    private static void ridge(int[] px, int w, int h, int seed) {
        int base = 132, height = 14, spacing = 36;
        int[] top = new int[w];
        java.util.Arrays.fill(top, base + height);
        int cx = -spacing / 2;
        for (int p = 0; cx < w + spacing; p++) {
            int peak = base + rnd(seed, p + 1000) % (height + 1);
            for (int x = Math.max(0, cx - 2 * height - 4); x < Math.min(w, cx + 2 * height + 4); x++) {
                int y = peak + (Math.abs(x - cx) + 1) / 2;
                if (y < top[x]) top[x] = y;
            }
            cx += spacing / 2 + rnd(seed, p) % spacing;
        }
        for (int x = 0; x < w; x++) {
            for (int y = top[x]; y < Math.min(h, GROUND_LINE); y++) px[y * w + x] = RIDGE;
        }
    }

    /** Rounded warm hills (the sunset): heights wander by 1 row every 3 or 4 columns. */
    private static void hills(int[] px, int w, int h, int base, int amp, int color, int seed) {
        int y = base, dir = 1;
        for (int x = 0; x < w; x++) {
            if (x % (3 + rnd(seed, x / 7) % 2) == 0) {
                if (rnd(seed, x + 5000) % 9 == 0) dir = -dir;
                y += dir;
                if (y < base - amp) {
                    y = base - amp;
                    dir = 1;
                } else if (y > base + amp) {
                    y = base + amp;
                    dir = -1;
                }
            }
            for (int yy = y; yy < Math.min(h, GROUND_LINE); yy++) px[yy * w + x] = color;
        }
    }

    /** The skyline: buildings standing on the ground line, with lit windows in pairs. */
    private static void city(int[] px, int w, int h, int seed) {
        int x = -(rnd(seed, 1) % 8), i = 0;
        while (x < w) {
            int bw = 10 + rnd(seed, i * 3) % 14;
            int top = 148 + rnd(seed, i * 3 + 1) % 26;
            for (int yy = top; yy < Math.min(h, GROUND_LINE); yy++) {
                for (int xx = Math.max(x, 0); xx < Math.min(x + bw, w); xx++) px[yy * w + xx] = BUILDING;
            }
            // windows: 2 x 1 lit dashes on a grid of 4 x 6, some rooms dark
            for (int wy = top + 5; wy < GROUND_LINE - 4; wy += 6) {
                for (int wx = x + 2; wx + 2 <= x + bw - 2; wx += 4) {
                    if (rnd(seed ^ 0x77, wx * 31 + wy) % 100 < 38) {
                        for (int k = 0; k < 2; k++) {
                            if (wx + k >= 0 && wx + k < w) px[wy * w + wx + k] = WINDOW;
                        }
                    }
                }
            }
            x += bw + rnd(seed, i * 3 + 2) % 3;
            i++;
        }
    }

    private static void ground(int[] px, int w, int h, int line, int fill) {
        for (int y = GROUND_LINE; y < h; y++) {
            java.util.Arrays.fill(px, y * w, y * w + w, y < GROUND_TOP ? line : fill);
        }
    }

    // ---- stars ----

    /** Stars of a scene: {x, y, colour (0 yellow, 1 pale), phase, period (steps), big (1/0)}. */
    public static int[][] stars(int[] scene, int w, int h, int seed) {
        java.util.List<int[]> out = new java.util.ArrayList<int[]>();
        int count = w * 130 / 115;
        for (int i = 0; i < count; i++) {
            int x = 2 + rnd(seed, i * 2) % Math.max(1, w - 4);
            int y = 2 + rnd(seed, i * 2 + 1) % 126;
            if (!skyAround(scene, w, h, x, y, 2)) continue;
            int r = rnd(seed, i + 9000);
            out.add(new int[] {x, y, r % 3 == 0 ? 1 : 0, r % 23, 10 + r % 13, r % 11 == 0 ? 1 : 0});
        }
        return out.toArray(new int[0][]);
    }

    /** True when every pixel within {@code d} of (x, y) is a plain sky band (no moon, sun, seam or ground). */
    private static boolean skyAround(int[] scene, int w, int h, int x, int y, int d) {
        for (int yy = y - d; yy <= y + d; yy++) {
            for (int xx = x - d; xx <= x + d; xx++) {
                if (xx < 0 || yy < 0 || xx >= w || yy >= h || !isBand(scene[yy * w + xx])) return false;
            }
        }
        return true;
    }

    private static boolean isBand(int c) {
        for (int i = 0; i < NIGHT_BANDS.length; i++) {
            if (c == NIGHT_BANDS[i] || c == SUNSET_BANDS[i]) return true;
        }
        return false;
    }

    /** The twinkle advances one step every this many ms. */
    public static final int TWINKLE_MS = 250;

    /** A star's look at twinkle step {@code step}: 0 hidden, 1 dim, 2 lit, 3 lit and big (a small cross). */
    public static int starState(int[] star, long step) {
        int period = star[4];
        int s = (int) ((step + star[3]) % period);
        if (s == 0) return 0;
        if (s == 1 || s == period - 1) return 1;
        return star[5] != 0 && s == period / 2 ? 3 : 2;
    }

    /** A star's colour in state {@code state} (see {@link #starState}). */
    public static int starColor(int[] star, int state) {
        boolean pale = star[2] == 1;
        return state == 1 ? (pale ? STAR_PALE_DIM : STAR_YELLOW_DIM) : pale ? STAR_PALE : STAR_YELLOW;
    }

    // ---- the widescreen sides of the menu art ----

    /** 4 x 4 ordered dither thresholds (0..15). */
    static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
    /** The dark the sides fade to, and the line along the art's edges. */
    public static final int SIDE_DARK = 0x040828, EDGE_LINE = 0x020628;

    /** A device pixel's game pixel (the shim's scaled screen: the game pixel the device pixel is in). */
    static int logical(int d, int sn, int sd) {
        return Math.floorDiv(sd * (d + 1) - 1, sn);
    }

    /** A game pixel's first device pixel. */
    static int dev(int v, int sn, int sd) {
        return Math.floorDiv(v * sn, sd);
    }

    /** DARKENED ART's dim: the art at about 40%, towards navy. */
    static int dim(int c) {
        int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
        return (r * 92 >> 8) + 2 << 16 | (g * 97 >> 8) + 4 << 8 | (b * 108 >> 8) + 18;
    }

    /**
     * DARKENED ART: the device pixels {@code px} ({@code dw} x {@code dh}, the screen at sn/sd) left of
     * game column {@code artLeft} and from {@code artRight} on (the menu art's edges; the art is already
     * drawn carried out to the sides) are dimmed, and dither to {@link #SIDE_DARK} towards the screen's
     * edges (ordered, on the game's pixel grid); the game column next to each art edge is
     * {@link #EDGE_LINE}.
     */
    public static void darkenSides(int[] px, int dw, int dh, int sn, int sd, int gameW, int artLeft, int artRight) {
        for (int dy = 0; dy < dh; dy++) {
            int gy = logical(dy, sn, sd);
            for (int dx = 0; dx < dw; dx++) {
                int gx = logical(dx, sn, sd);
                int dist, side;
                if (gx < artLeft) {
                    dist = artLeft - 1 - gx;
                    side = artLeft;
                } else if (gx >= artRight) {
                    dist = gx - artRight;
                    side = gameW - artRight;
                } else {
                    continue;
                }
                int i = dy * dw + dx;
                if (dist == 0) {
                    px[i] = 0xFF000000 | EDGE_LINE;
                    continue;
                }
                px[i] = 0xFF000000 | (BAYER[(gy & 3) * 4 + (gx & 3)] < ditherLevel(dist, side) ? SIDE_DARK : dim(px[i]));
            }
        }
    }

    /** How many of the 16 dither cells are dark {@code dist} columns out of a side {@code side} wide: none for the inner 40%, up to 15 at the edge. */
    static int ditherLevel(int dist, int side) {
        int t = side <= 1 ? 160 : dist * 160 / (side - 1); // 0..160
        return Math.max(0, Math.min(15, (t - 64) * 15 / 96));
    }

    /** PIXEL PATTERN's colours: the dark, the stripes, the checker between. */
    public static final int PATTERN_DARK = 0x060E46, PATTERN_STRIPE = 0x0C246E, PATTERN_CHECK = 0x081656;

    /** PIXEL PATTERN, one 8 x 8 tile (it repeats): 2-pixel diagonal stripes rising to the right, a faint checker. */
    public static int[] patternTile() {
        int[] t = new int[64];
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                int c = PATTERN_DARK;
                if ((x + y) % 8 >= 6) c = PATTERN_STRIPE;
                else if ((y >> 1 & 1) == 1 && (x + y) % 2 == 0) c = PATTERN_CHECK;
                t[y * 8 + x] = c;
            }
        }
        return t;
    }

    /** PIXEL MOSAIC's and BLUE MOSAIC's block sizes (game pixels). */
    public static final int MOSAIC_BLOCK = 8, BLUE_BLOCK = 6;
    /** BLUE MOSAIC's two tones, dark and light. */
    public static final int BLUE_DARK = 0x060D31, BLUE_LIGHT = 0x5890E0;

    /** PIXEL MOSAIC: a block's colour from the art's average there (dimmed). */
    static int mosaic(int avg) {
        int r = avg >> 16 & 0xFF, g = avg >> 8 & 0xFF, b = avg & 0xFF;
        return (r * 84 >> 8) + 2 << 16 | (g * 88 >> 8) + 3 << 8 | (b * 100 >> 8) + 12;
    }

    /** BLUE MOSAIC: a block's colour from the art's average there, on the navy to blue scale. */
    static int blue(int avg) {
        int l = ((avg >> 16 & 0xFF) * 77 + (avg >> 8 & 0xFF) * 150 + (avg & 0xFF) * 29) >> 8;
        return mix(BLUE_DARK, BLUE_LIGHT, l * 150 >> 8); // mostly dark, as the art is dimmed
    }

    static int mix(int a, int b, int t) {
        int r = (a >> 16 & 0xFF) + ((b >> 16 & 0xFF) - (a >> 16 & 0xFF)) * t / 255;
        int g = (a >> 8 & 0xFF) + ((b >> 8 & 0xFF) - (a >> 8 & 0xFF)) * t / 255;
        int bb = (a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t / 255;
        return r << 16 | g << 8 | bb;
    }

    /**
     * PIXEL MOSAIC ({@code blue} false) or BLUE MOSAIC: the sides (outside game columns
     * {@code artLeft}..{@code artRight}-1) of the device pixels {@code px} become hard square blocks
     * of {@code block} game pixels, each the average of the art under it, counted out from the art's
     * edges (past a 1-column {@link #EDGE_LINE}) and down from the top.
     */
    public static void mosaicSides(int[] px, int dw, int dh, int sn, int sd, int gameW, int gameH, int artLeft, int artRight, int block, boolean blue) {
        for (int side = 0; side < 2; side++) {
            int from = side == 0 ? 0 : artRight, to = side == 0 ? artLeft : gameW;
            if (to <= from) continue;
            for (int by = 0; by < gameH; by += block) {
                int y1 = Math.min(gameH, by + block);
                for (int k = 0;; k++) {
                    int x0, x1;
                    if (side == 0) {
                        x1 = artLeft - 1 - k * block;
                        x0 = Math.max(0, x1 - block);
                    } else {
                        x0 = artRight + 1 + k * block;
                        x1 = Math.min(gameW, x0 + block);
                    }
                    if (x1 <= x0) break;
                    fillBlock(px, dw, dh, sn, sd, x0, by, x1, y1, blue);
                    if (side == 0 && x0 == 0 || side == 1 && x1 == gameW) break;
                }
            }
            int edge = side == 0 ? artLeft - 1 : artRight;
            fillGame(px, dw, dh, sn, sd, edge, 0, edge + 1, gameH, EDGE_LINE);
        }
    }

    private static void fillBlock(int[] px, int dw, int dh, int sn, int sd, int x0, int y0, int x1, int y1, boolean blue) {
        int dx0 = Math.max(0, dev(x0, sn, sd)), dx1 = Math.min(dw, dev(x1, sn, sd));
        int dy0 = Math.max(0, dev(y0, sn, sd)), dy1 = Math.min(dh, dev(y1, sn, sd));
        long r = 0, g = 0, b = 0;
        int n = 0;
        for (int y = dy0; y < dy1; y++) {
            for (int x = dx0; x < dx1; x++) {
                int c = px[y * dw + x];
                r += c >> 16 & 0xFF;
                g += c >> 8 & 0xFF;
                b += c & 0xFF;
                n++;
            }
        }
        if (n == 0) return;
        int avg = (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
        int c = 0xFF000000 | (blue ? blue(avg) : mosaic(avg));
        for (int y = dy0; y < dy1; y++) {
            java.util.Arrays.fill(px, y * dw + dx0, y * dw + dx1, c);
        }
    }

    private static void fillGame(int[] px, int dw, int dh, int sn, int sd, int x0, int y0, int x1, int y1, int c) {
        int dx0 = Math.max(0, dev(x0, sn, sd)), dx1 = Math.min(dw, dev(x1, sn, sd));
        int dy0 = Math.max(0, dev(y0, sn, sd)), dy1 = Math.min(dh, dev(y1, sn, sd));
        for (int y = dy0; y < dy1; y++) {
            if (dx1 > dx0) java.util.Arrays.fill(px, y * dw + dx0, y * dw + dx1, 0xFF000000 | c);
        }
    }

    // ---- a stage by night ----

    /**
     * NIGHT: colour {@code c} (0xRRGGBB, alpha ignored) by night: a darker navy-blue tint of it. One
     * colour always gives the same colour (a palette mapping, pixel by pixel: no blur, no fades); light
     * colours stay lighter than dark ones, so clouds and buildings still read.
     */
    public static int night(int c) {
        int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
        int l = (r * 77 + g * 150 + b * 29) >> 8;
        int lc = l * l / 255;
        int nr = (r * 16 + lc * 48) >> 8;
        int ng = (g * 20 + lc * 72) >> 8;
        int nb = Math.min(255, ((b * 32 + lc * 150) >> 8) + 36);
        return nr << 16 | ng << 8 | nb;
    }

    /**
     * Recolours device pixels {@code px} ({@code dw} x {@code dh}, sn/sd) by night: on each row from the
     * device column of game column {@code fromX[game row]} to the row's end ({@code fromX} null: the
     * whole width).
     */
    public static void nightPixels(int[] px, int dw, int dh, int sn, int sd, int[] fromX) {
        java.util.HashMap<Integer, Integer> map = new java.util.HashMap<Integer, Integer>();
        for (int dy = 0; dy < dh; dy++) {
            int gy = logical(dy, sn, sd);
            int start = fromX == null ? 0 : Math.max(0, dev(fromX[Math.max(0, Math.min(fromX.length - 1, gy))], sn, sd));
            for (int dx = start; dx < dw; dx++) {
                int i = dy * dw + dx;
                int c = px[i] & 0xFFFFFF;
                Integer n = map.get(c);
                if (n == null) {
                    n = night(c);
                    map.put(c, n);
                }
                px[i] = 0xFF000000 | n;
            }
        }
    }
}
