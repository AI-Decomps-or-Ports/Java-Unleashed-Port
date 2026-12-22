import javax.microedition.lcdui.DisplayAccess;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.menus.MenuPack;
import unleashed.menus.MenuScenes;
import unleashed.port.MenuLook;

/**
 * PORT (MENU BACKGROUND, MENU EFFECTS; docs/GAME-CHANGES.md "Menu backgrounds"): not original code.
 * Puts the port's menu backgrounds on screen in place of the game's menu art (title art animation 1,
 * which every menu screen draws through Game.drawMenuBackground / drawTitleArt), and the widescreen
 * effects at the sides of that art. With MENU BACKGROUND: ORIGINAL and MENU EFFECTS: OFF (the
 * defaults, unleashed.port.MenuLook) nothing here draws anything: the game draws as before.
 *
 * <ul>
 *   <li>NIGHT CITY, DAY &amp; NIGHT: unleashed.menus.MenuScenes' pictures across the whole screen, the
 *       stars twinkling (the menu is drawn again when a star changes: {@link #changed}).</li>
 *   <li>STAGE: a day stage's background layer from the player's own game file (read here with
 *       unleashed.menus.MenuPack, never stored), scrolling slowly sideways as a camera moving right
 *       would scroll it: JAVA CLASSIC's background tile layer moves 1:1 with the camera (as in the
 *       game); with VERSION MOBILE the 240x320 build's painted background at its own rate
 *       (unleashed.hdart.MapObjects.drawBackground). The view is the layer's bottom, where the stage's
 *       ground is. By NIGHT the drawn pixels are recoloured (MenuScenes.night); SPLIT: night from the
 *       seam on, and the seam drawn over.</li>
 *   <li>Effects (widescreen, MENU BACKGROUND: ORIGINAL): the sides are reworked on the drawn screen
 *       (device pixels, so the 240x320 art keeps its pixels) or, for PIXEL PATTERN, tiled.</li>
 * </ul>
 * Everything is drawn on the game's pixel grid: pictures are made in game pixels and drawn through the
 * screen's Graphics (nearest), recolours and blocks follow game pixels.
 */
final class MenuBackgrounds {
    private MenuBackgrounds() {
    }

    /** The camera speed STAGE pretends (game pixels per second). */
    static final int STAGE_CAMERA_SPEED = 20;
    /** The v1.2.9 day level each zone shows, by MenuLook zone (CHUN_NAN, APOTOS, SPAGONIA, MAZURI). */
    private static final int[] ZONE_LEVEL = {-1, 0, 2, 5, 8};
    /** Their tileset (pack "/8" + tileset): Game.stageTypeFlags' low byte for those levels. */
    private static final int[] ZONE_TILESET = {-1, 0, 1, 2, -1};
    /**
     * JAVA CLASSIC: the background layer's row (16 px) that sits at the screen's bottom, or 0 for the
     * layer's last row: Chun-Nan's sea horizon (rows 22 to 24) then shows in the lower half, not the open
     * sea under it; Apotos' sky and Spagonia's city show their bottom.
     */
    private static final int[] ZONE_BOTTOM_ROW = {0, 28, 0, 0, 0};

    // ---- what was drawn, to know when to draw again ----

    /** The game state the last animated background was drawn in (-1: none), and the look it had. */
    private static int drawnState = -1;
    private static long drawnKey;

    /**
     * Called once a frame before the state draws: true when the screen shows an animated background
     * (stars, a scrolling stage) in {@code state} and it would look different now, so the menu must be
     * drawn again. Always false with the defaults.
     */
    static boolean changed(int state) {
        if (drawnState < 0 || state != drawnState || MenuLook.background == MenuLook.ORIGINAL) {
            return false;
        }
        return lookKey() != drawnKey;
    }

    /** What makes the animated background look different from one moment to the next. */
    private static long lookKey() {
        long ms = unleashed.port.Clock.millis();
        if (MenuLook.background == MenuLook.STAGE) {
            return ms * STAGE_CAMERA_SPEED / 1000;
        }
        return ms / MenuScenes.TWINKLE_MS;
    }

    // ---- the backgrounds ----

    private static int[] scene;
    private static int[][] stars;
    private static Image sceneImage;
    private static String sceneKey;

    /**
     * Draws the chosen MENU BACKGROUND over the whole screen in place of the menu art, in game state
     * {@code state}; false when it is ORIGINAL (or a stage can't be drawn): the game draws its art.
     */
    static boolean drawBackdrop(Graphics g, int state) {
        int bg = MenuLook.background;
        if (bg == MenuLook.ORIGINAL) {
            return false;
        }
        int w = GameLib.getScreenWidth(), h = GameLib.getScreenHeight();
        int cx = g.getClipX(), cy = g.getClipY(), cw = g.getClipWidth(), ch = g.getClipHeight();
        g.setClip(0, 0, w, h);
        boolean drawn;
        try {
            drawn = bg == MenuLook.STAGE ? drawStage(g, w, h) : drawScene(g, w, h, bg == MenuLook.DAY_NIGHT);
        } finally {
            g.setClip(cx, cy, cw, ch);
        }
        if (drawn) {
            drawnState = state;
            drawnKey = lookKey();
        }
        return drawn;
    }

    /** NIGHT CITY or DAY &amp; NIGHT, with the stars as they twinkle now. */
    private static boolean drawScene(Graphics g, int w, int h, boolean dayNight) {
        boolean diagonal = MenuLook.splitLine == MenuLook.DIAGONAL;
        String key = w + "x" + h + (dayNight ? (diagonal ? " dn/" : " dn|") : " night");
        if (!key.equals(sceneKey)) {
            scene = dayNight ? MenuScenes.dayNight(w, h, diagonal) : MenuScenes.nightCity(w, h);
            stars = MenuScenes.stars(scene, w, h, 0x57A2);
            sceneImage = Image.createRGBImage(scene, w, h, false);
            sceneKey = key;
        }
        g.drawImage(sceneImage, 0, 0, Graphics.TOP | Graphics.LEFT);
        long step = unleashed.port.Clock.millis() / MenuScenes.TWINKLE_MS;
        for (int[] s : stars) {
            int state = MenuScenes.starState(s, step);
            if (state == 0) {
                continue;
            }
            g.setColor(MenuScenes.starColor(s, state));
            g.fillRect(s[0], s[1], 1, 1);
            if (state == 3) {
                g.fillRect(s[0] - 1, s[1], 3, 1);
                g.fillRect(s[0], s[1] - 1, 1, 3);
            }
        }
        return true;
    }

    // ---- STAGE ----

    /** The zones the menus can show now: Chun-Nan, Apotos, Spagonia, and Mazuri with MOBILE art (and its jar). */
    static int[] zones() {
        return unleashed.hdart.HdArt.active()
                ? new int[] {MenuLook.CHUN_NAN, MenuLook.APOTOS, MenuLook.SPAGONIA, MenuLook.MAZURI}
                : new int[] {MenuLook.CHUN_NAN, MenuLook.APOTOS, MenuLook.SPAGONIA};
    }

    /** The zone STAGE shows: the chosen one, or CYCLE's pick for this start of the game. */
    static int zone() {
        int[] z = zones();
        int chosen = MenuLook.stage;
        for (int i = 0; i < z.length; i++) {
            if (z[i] == chosen) {
                return chosen;
            }
        }
        return z[Math.abs(MenuLook.cyclePick) % z.length]; // CYCLE (or MAZURI without its art)
    }

    /** A zone's background layer (JAVA CLASSIC), read once from the game file. */
    private static final class Layer {
        Sprite tileset;
        byte[] tiles, flips;
        int cols, rows;
        /** The stage's own (ground layer's) width and height in pixels. */
        int levelW, levelH;
    }

    private static final Layer[] layers = new Layer[ZONE_LEVEL.length];
    private static final boolean[] layerFailed = new boolean[ZONE_LEVEL.length];

    private static Layer layer(int zone, boolean withTiles) {
        Layer l = layers[zone];
        if (l != null && (l.tileset != null || !withTiles)) {
            return l;
        }
        if (layerFailed[zone] || ZONE_LEVEL[zone] < 0 || ZONE_LEVEL[zone] > 7) {
            return null;
        }
        try {
            MenuPack level = MenuPack.open("/" + (12 + ZONE_LEVEL[zone]));
            if (level == null) {
                layerFailed[zone] = true;
                return null;
            }
            l = new Layer();
            byte[] head = level.entry(0), mainHead = level.entry(3);
            l.cols = head[0] & 0xFF | (head[1] & 0xFF) << 8;
            l.rows = head[2] & 0xFF | (head[3] & 0xFF) << 8;
            l.tiles = level.entry(1);
            l.flips = level.entry(2);
            l.levelW = (mainHead[0] & 0xFF | (mainHead[1] & 0xFF) << 8) * 16;
            l.levelH = (mainHead[2] & 0xFF | (mainHead[3] & 0xFF) << 8) * 16;
            if (withTiles) {
                MenuPack set = MenuPack.open("/" + (8 + ZONE_TILESET[zone]));
                if (set == null || l.cols <= 0 || l.rows <= 0) {
                    layerFailed[zone] = true;
                    return null;
                }
                Sprite s = new Sprite();
                s.load(set.entry(0), 0);
                s.buildImageCache(0, 0, -1, -1);
                s.setPalette(0);
                l.tileset = s;
            }
            layers[zone] = l;
            return l;
        } catch (RuntimeException e) {
            layerFailed[zone] = true;
            return null;
        }
    }

    /** The day stage, then by night or split as chosen. */
    private static boolean drawStage(Graphics g, int w, int h) {
        int zone = zone();
        long cam = unleashed.port.Clock.millis() * STAGE_CAMERA_SPEED / 1000;
        boolean drawn = false;
        if (unleashed.hdart.HdArt.active()) {
            // the 240x320 build's painted background, across at its own rate (camera x * its width / the
            // stage's), the bottom of it showing
            Layer l = zone == MenuLook.MAZURI ? null : layer(zone, false);
            Image bg = unleashed.hdart.MapObjects.backgroundImage(ZONE_LEVEL[zone]);
            int levelW = l != null ? l.levelW : bg != null ? bg.getWidth() * 5 : 4000;
            drawn = unleashed.hdart.MapObjects.drawBackground(g, ZONE_LEVEL[zone], (int) (cam % ((long) levelW * 64)), 0, 0, 0, w, h, levelW, h);
        }
        if (!drawn) {
            Layer l = layer(zone == MenuLook.MAZURI ? MenuLook.CHUN_NAN : zone, true);
            if (l == null) {
                return false;
            }
            int z = zone == MenuLook.MAZURI ? MenuLook.CHUN_NAN : zone;
            int bottom = ZONE_BOTTOM_ROW[z] > 0 ? Math.min(l.rows, ZONE_BOTTOM_ROW[z]) : l.rows;
            drawLayer(g, l, (int) (cam % (l.cols * 16)), Math.max(0, bottom * 16 - h), w, h);
        }
        int style = MenuLook.stageStyle;
        if (style != MenuLook.DAY) {
            boolean diagonal = MenuLook.splitLine == MenuLook.DIAGONAL;
            int[] from = null;
            if (style == MenuLook.SPLIT) {
                from = new int[h];
                for (int y = 0; y < h; y++) {
                    from[y] = MenuScenes.seamLeft(w, h, y, diagonal) + MenuScenes.SEAM.length;
                }
            }
            int sn = g.renderScaleNum(), sd = g.renderScaleDen();
            int[] px = DisplayAccess.copyScreen(screen);
            screen = px;
            int dw = DisplayAccess.screenWidth() * sn / sd;
            if (dw > 0 && px.length % dw == 0) {
                MenuScenes.nightPixels(px, dw, px.length / dw, sn, sd, from);
                DisplayAccess.restoreScreen(px);
            }
            if (style == MenuLook.SPLIT) {
                drawSeam(g, w, h, diagonal);
            }
        }
        return true;
    }

    private static int[] screen;

    /** The glowing seam's lines, row by row. */
    static void drawSeam(Graphics g, int w, int h, boolean diagonal) {
        for (int y = 0; y < h; y++) {
            int s = MenuScenes.seamLeft(w, h, y, diagonal);
            for (int k = 0; k < MenuScenes.SEAM.length; k++) {
                g.setColor(MenuScenes.SEAM[k]);
                g.fillRect(s + k, y, 1, 1);
            }
        }
    }

    /**
     * The layer's tiles (repeating both ways, as the game's background layer does) with its pixel
     * ({@code sx}, {@code sy}) at the screen's top left, as Entity.drawLayerTiles draws them.
     */
    private static void drawLayer(Graphics g, Layer l, int sx, int sy, int w, int h) {
        int c0 = Math.floorDiv(sx, 16), r0 = Math.floorDiv(sy, 16);
        int c1 = Math.floorDiv(sx + w - 1, 16), r1 = Math.floorDiv(sy + h - 1, 16);
        for (int r = r0; r <= r1; r++) {
            int row = Math.floorMod(r, l.rows);
            for (int c = c0; c <= c1; c++) {
                int i = Math.floorMod(c, l.cols) + row * l.cols;
                if (i >= l.tiles.length) {
                    continue;
                }
                int tile = l.tiles[i] & 0xFF;
                if (tile == 255) {
                    continue;
                }
                int flip = l.flips == null || i >= l.flips.length ? 0 : l.flips[i] & 0xFF;
                int x = c * 16 - sx, y = r * 16 - sy;
                if (l.tileset.getFrameCount() == 0) {
                    l.tileset.paintModule(g, tile, x, y, flip);
                } else {
                    l.tileset.paintFrame(g, tile, x + ((flip & 1) != 0 ? 16 : 0), y + ((flip & 2) != 0 ? 16 : 0), flip);
                }
            }
        }
    }

    // ---- MENU EFFECTS ----

    /**
     * The effect for the sides of the menu art now: OFF unless widescreen, MENU BACKGROUND: ORIGINAL,
     * an effect chosen, and the clip covering the whole screen (the sides are reworked as a whole).
     */
    static int sideEffect(Graphics g, int width, int height) {
        int e = MenuLook.effects;
        if (e == MenuLook.OFF || MenuLook.background != MenuLook.ORIGINAL || width <= 176) {
            return MenuLook.OFF;
        }
        if (g.getClipX() > 0 || g.getClipY() > 0 || g.getClipX() + g.getClipWidth() < width || g.getClipY() + g.getClipHeight() < height) {
            return MenuLook.OFF;
        }
        return e;
    }

    private static Image patternTile;

    /** PIXEL PATTERN: the sides (outside columns {@code artLeft}..{@code artRight}-1) tiled. */
    static void drawPattern(Graphics g, int artLeft, int artRight, int width, int height) {
        if (patternTile == null) {
            patternTile = Image.createRGBImage(MenuScenes.patternTile(), 8, 8, false);
        }
        for (int side = 0; side < 2; side++) {
            int x0 = side == 0 ? 0 : artRight, x1 = side == 0 ? artLeft : width;
            if (x1 <= x0) {
                continue;
            }
            g.setClip(x0, 0, x1 - x0, height);
            // the tiles line up with the screen's own grid, so both sides run on as one pattern
            for (int y = 0; y < height; y += 8) {
                for (int x = x0 & ~7; x < x1; x += 8) {
                    g.drawImage(patternTile, x, y, Graphics.TOP | Graphics.LEFT);
                }
            }
        }
        g.setClip(0, 0, width, height);
    }

    /** DARKENED ART, PIXEL MOSAIC, BLUE MOSAIC: reworks the sides as drawn (the art carried out to them). */
    static void reworkSides(Graphics g, int effect, int artLeft, int artRight, int width, int height) {
        int sn = g.renderScaleNum(), sd = g.renderScaleDen();
        int[] px = DisplayAccess.copyScreen(screen);
        screen = px;
        int dw = DisplayAccess.screenWidth() * sn / sd;
        if (dw <= 0 || px.length % dw != 0) {
            return;
        }
        int dh = px.length / dw;
        if (effect == MenuLook.DARKENED) {
            MenuScenes.darkenSides(px, dw, dh, sn, sd, width, artLeft, artRight);
        } else {
            boolean blue = effect == MenuLook.BLUE_MOSAIC;
            MenuScenes.mosaicSides(px, dw, dh, sn, sd, width, height, artLeft, artRight, blue ? MenuScenes.BLUE_BLOCK : MenuScenes.MOSAIC_BLOCK, blue);
        }
        DisplayAccess.restoreScreen(px);
    }
}
