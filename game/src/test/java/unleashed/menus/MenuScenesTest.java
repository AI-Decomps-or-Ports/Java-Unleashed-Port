package unleashed.menus;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

/** MENU BACKGROUND's pictures and MENU EFFECTS' pixel work (no game data needed). */
public class MenuScenesTest {
    private static final int H = 220;

    private static Set<Integer> colours(int[] px) {
        Set<Integer> s = new HashSet<Integer>();
        for (int c : px) s.add(c & 0xFFFFFF);
        return s;
    }

    private static Set<Integer> nightPalette() {
        Set<Integer> s = new HashSet<Integer>();
        for (int c : MenuScenes.NIGHT_BANDS) s.add(c);
        for (int c : new int[] {MenuScenes.MOON_LIGHT, MenuScenes.MOON_SHADE, MenuScenes.MOON_RIM, MenuScenes.RIDGE,
                MenuScenes.BUILDING, MenuScenes.WINDOW, MenuScenes.GROUND}) s.add(c);
        return s;
    }

    @Test
    public void nightCityIsOnlyItsOwnPaletteAtEveryWidth() {
        for (int w : new int[] {176, 391, 528}) {
            int[] px = MenuScenes.nightCity(w, H);
            assertEquals(w * H, px.length);
            Set<Integer> used = colours(px);
            assertTrue(w + ": " + used, nightPalette().containsAll(used));
            assertTrue("moon, windows, ridge, ground", used.contains(MenuScenes.MOON_LIGHT) && used.contains(MenuScenes.WINDOW)
                    && used.contains(MenuScenes.RIDGE) && used.contains(MenuScenes.GROUND));
            assertArrayEquals("the same picture every time", px, MenuScenes.nightCity(w, H));
            // the sky bands in order down the left edge (above the ridge)
            assertEquals(MenuScenes.NIGHT_BANDS[0], px[20 * w]);
            assertEquals(MenuScenes.NIGHT_BANDS[3], px[100 * w]);
            assertEquals(MenuScenes.GROUND, px[200 * w]);
        }
    }

    @Test
    public void dayNightHasTheSunsetLeftTheNightRightAndTheSeamOnEveryRow() {
        for (boolean diagonal : new boolean[] {false, true}) {
            int w = 391;
            int[] px = MenuScenes.dayNight(w, H, diagonal);
            assertEquals(MenuScenes.SUNSET_BANDS[0], px[10 * w + 2]);
            assertEquals(MenuScenes.NIGHT_BANDS[0], px[10 * w + w - 2]);
            assertTrue(colours(px).contains(MenuScenes.SUN));
            for (int y = 0; y < H; y++) {
                int s = MenuScenes.seamLeft(w, H, y, diagonal);
                for (int k = 0; k < MenuScenes.SEAM.length; k++) {
                    assertEquals("row " + y, MenuScenes.SEAM[k], px[y * w + s + k]);
                }
                assertEquals("2-pixel steps", 0, Math.floorMod(s - MenuScenes.seamLeft(w, H, 0, diagonal), 2));
            }
        }
        int top = MenuScenes.seamLeft(391, H, 0, true), bottom = MenuScenes.seamLeft(391, H, H - 1, true);
        assertTrue("diagonal: left of the middle at the top, right of it at the bottom", top < 391 / 2 - 20 && bottom > 391 / 2 + 20);
        for (int y = 0; y < H; y++) {
            assertTrue("straight: within 4 of the middle", Math.abs(MenuScenes.seamLeft(391, H, y, false) - (391 / 2 - 2)) <= 4);
        }
    }

    @Test
    public void starsTwinkleOnTheSkyOnly() {
        int w = 391;
        int[] scene = MenuScenes.nightCity(w, H);
        int[][] stars = MenuScenes.stars(scene, w, H, 0x57A2);
        assertTrue("stars: " + stars.length, stars.length > 50);
        Set<Integer> bands = new HashSet<Integer>();
        for (int c : MenuScenes.NIGHT_BANDS) bands.add(c);
        for (int[] s : stars) {
            assertTrue("on the sky", bands.contains(scene[s[1] * w + s[0]]));
            boolean hidden = false, lit = false;
            for (int step = 0; step < 40; step++) {
                int st = MenuScenes.starState(s, step);
                hidden |= st == 0;
                lit |= st >= 2;
            }
            assertTrue("every star goes out and comes back", hidden && lit);
        }
        int changes = 0;
        for (int[] s : stars) {
            if (MenuScenes.starState(s, 7) != MenuScenes.starState(s, 8)) changes++;
        }
        assertTrue("a few change at each step, not all: " + changes, changes > 0 && changes < stars.length / 2);
    }

    /** A test "screen": game columns 100..275 are the art (one colour), the sides another, at sn/sd. */
    private static int[] screen(int w, int sn, int sd) {
        int dw = w * sn / sd, dh = H * sn / sd;
        int[] px = new int[dw * dh];
        for (int y = 0; y < dh; y++) {
            for (int x = 0; x < dw; x++) {
                int gx = MenuScenes.logical(x, sn, sd);
                px[y * dw + x] = 0xFF000000 | (gx >= 107 && gx < 283 ? 0x3080F0 : (gx * 7 + y * 3) % 256 << 8 | 0xC04020);
            }
        }
        return px;
    }

    @Test
    public void darkenedArtChangesOnlyTheSidesAndDithersToDarkAtTheEdges() {
        for (int[] scale : new int[][] {{1, 1}, {5, 4}}) {
            int sn = scale[0], sd = scale[1], w = 390, dw = w * sn / sd, dh = H * sn / sd;
            int[] before = screen(w, sn, sd), px = before.clone();
            MenuScenes.darkenSides(px, dw, dh, sn, sd, w, 107, 283);
            int dark = 0;
            for (int y = 0; y < dh; y++) {
                for (int x = 0; x < dw; x++) {
                    int gx = MenuScenes.logical(x, sn, sd), i = y * dw + x;
                    if (gx >= 107 && gx < 283) {
                        assertEquals("the art is untouched", before[i], px[i]);
                    } else {
                        assertNotEquals(before[i], px[i]);
                        if (gx == 106 || gx == 283) assertEquals(0xFF000000 | MenuScenes.EDGE_LINE, px[i]);
                        if (gx < 4 && (px[i] & 0xFFFFFF) == MenuScenes.SIDE_DARK) dark++;
                        if (gx > 106 - 30 && gx < 106) assertNotEquals("no dither next to the art", 0xFF000000 | MenuScenes.SIDE_DARK, px[i]);
                    }
                }
            }
            assertTrue("mostly dark at the screen's edge", dark > 4 * dh * sn / sd * 3 / 4);
        }
    }

    @Test
    public void mosaicMakesHardBlocksOfTheSidesOnly() {
        int sn = 5, sd = 4, w = 390, dw = w * sn / sd, dh = H * sn / sd;
        for (boolean blue : new boolean[] {false, true}) {
            int block = blue ? MenuScenes.BLUE_BLOCK : MenuScenes.MOSAIC_BLOCK;
            int[] before = screen(w, sn, sd), px = before.clone();
            MenuScenes.mosaicSides(px, dw, dh, sn, sd, w, H, 107, 283, block, blue);
            for (int y = 0; y < dh; y++) {
                for (int x = 0; x < dw; x++) {
                    int gx = MenuScenes.logical(x, sn, sd), gy = MenuScenes.logical(y, sn, sd), i = y * dw + x;
                    if (gx >= 107 && gx < 283) {
                        assertEquals(before[i], px[i]);
                    } else if (gx < 106) {
                        // the block this pixel is in: the same colour as the block's first device pixel
                        int bx = 106 - (106 - gx + block - 1) / block * block, by = gy / block * block;
                        int first = MenuScenes.dev(by, sn, sd) * dw + MenuScenes.dev(Math.max(0, bx), sn, sd);
                        assertEquals("one colour per block", px[first], px[i]);
                    }
                }
            }
            if (blue) {
                int c = px[10 * dw + 5] & 0xFFFFFF;
                assertTrue("navy to blue: blue leads", (c & 0xFF) > (c >> 16 & 0xFF));
            }
        }
    }

    @Test
    public void patternIsDiagonalStripes() {
        int[] t = MenuScenes.patternTile();
        Set<Integer> used = colours(t);
        assertEquals(3, used.size());
        for (int y = 0; y < 8; y++) {
            int stripes = 0;
            for (int x = 0; x < 8; x++) if (t[y * 8 + x] == MenuScenes.PATTERN_STRIPE) stripes++;
            assertEquals("two stripe pixels a row", 2, stripes);
            assertEquals("rising to the right", MenuScenes.PATTERN_STRIPE, t[y * 8 + Math.floorMod(6 - y, 8)]);
        }
    }

    @Test
    public void nightIsADarkerBluePaletteMapping() {
        int sky = 0x33DDF0, cloud = 0xF0F8F8, ground = 0x806040;
        for (int c : new int[] {sky, cloud, ground}) {
            int n = MenuScenes.night(c);
            assertEquals("the same colour every time", n, MenuScenes.night(c));
            assertTrue("blue leads", (n & 0xFF) >= (n >> 16 & 0xFF) && (n & 0xFF) >= (n >> 8 & 0xFF));
            assertTrue("darker", luma(n) < luma(c));
        }
        assertTrue("clouds stay lighter than the sky", luma(MenuScenes.night(cloud)) > luma(MenuScenes.night(sky)));
        // a split: the left of the seam untouched, every pixel right of it mapped
        int w = 100, h = 10;
        int[] px = new int[w * h];
        java.util.Arrays.fill(px, 0xFF000000 | sky);
        int[] from = new int[h];
        for (int y = 0; y < h; y++) from[y] = 40 + y;
        MenuScenes.nightPixels(px, w, h, 1, 1, from);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                assertEquals(x < 40 + y ? sky : MenuScenes.night(sky), px[y * w + x] & 0xFFFFFF);
            }
        }
    }

    private static int luma(int c) {
        return ((c >> 16 & 0xFF) * 77 + (c >> 8 & 0xFF) * 150 + (c & 0xFF) * 29) >> 8;
    }
}
