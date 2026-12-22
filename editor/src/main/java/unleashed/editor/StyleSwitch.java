package unleashed.editor;

import java.util.HashMap;
import java.util.Map;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.GameVariant;
import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.Pack;

/**
 * The style switch (Mario Maker's game-style button): the stage being edited drawn with the art of the
 * other build, CLASSIC (the 176x220 game, v1.2.9) or MOBILE (the 240x320 game, v1.2.5). Only the
 * pictures change; the level data, the tile size and the file stay the stage's own (docs/EDITOR-V125-PLAN.md).
 *
 * <p>The call on the tile size: a stage keeps its grid. Each tile is drawn with its best counterpart in
 * the other build's tileset of the same zone, scaled to the cell with nearest-neighbour only (never
 * smoothed). The counterparts are found at run time from both jars: the picture (colours compared on a
 * common 16 x 16 grid) and the collision code the tile carries most often in the original stages
 * (empty, solid, deadly). A tile without a good counterpart, and every tile of a zone the other build
 * doesn't have (Mazuri has no CLASSIC tileset), is drawn greyed and hatched, as Mario Maker greys out
 * what a style lacks. Objects are drawn with the other build's sprite of the same kind and look, at
 * that build's own size (sprites aren't scaled); one the other build doesn't have is greyed with a
 * small badge. The background is the counterpart zone's own, with that build's scroll rule, drawn once
 * behind the view ({@link Backdrop}).
 *
 * <p>The other build's files are read with {@link Pack#open(String, GameVariant)} only, never by
 * switching the readers' selection, so drawing on any thread is safe.
 */
public final class StyleSwitch {
    private StyleSwitch() {}

    private static volatile GameVariant style;

    /** The style the editor draws in, or null: the stage's own build. */
    public static GameVariant style() {
        return style;
    }

    /** Sets the style (null or the stage's own build: its own art). Callers clear their picture caches. */
    public static void setStyle(GameVariant v) {
        style = v;
    }

    /** True when the stage is drawn with the other build's art. */
    public static boolean other() {
        GameVariant s = style;
        return s != null && s != GameVariant.current();
    }

    /** Whether the other build's files are here, so the switch can be used. */
    public static boolean available(GameVariant v) {
        return GameData.available(v);
    }

    /**
     * The tileset of the same zone in build {@code to}: Chun-Nan 0 = 0, Apotos 1 = 1, Spagonia
     * (176x220 2, 240x320 3); Mazuri (240x320 2) has none in the 176x220 build: -1.
     */
    public static int zoneTileset(GameVariant from, int tileset, GameVariant to) {
        if (from == to) return tileset;
        if (from == GameVariant.CLASSIC) return tileset == 2 ? 3 : tileset;
        return tileset == 3 ? 2 : tileset == 2 ? -1 : tileset;
    }

    // ------------------------------------------------------------------ the other build's tiles

    /** A tileset's tiles as ARGB pictures at their own size (0 = transparent), or null where there's none. */
    static final class TileArt {
        final int size;
        final int[][] px;
        final int[] code;

        TileArt(int size) {
            this.size = size;
            px = new int[256][];
            code = new int[256];
        }
    }

    private static final Map<String, TileArt> ART = new HashMap<String, TileArt>();

    /**
     * Tile pictures of build {@code v}'s tileset (layer 0 background, 1 stage), with each tile's usual collision code.
     * Made outside the lock and published whole (a thread getting ready in the background never holds up drawing).
     */
    static TileArt art(GameVariant v, int tileset, int layer) {
        String key = v.name() + tileset + "/" + layer;
        synchronized (StyleSwitch.class) {
            if (ART.containsKey(key)) return ART.get(key);
        }
        TileArt a;
        try {
            OriginalSprite ts = OriginalSprite.load(Pack.open("/" + (8 + tileset), v).entry(layer), 1);
            ts.setPalette(0);
            a = new TileArt(v.tile);
            int n = Math.min(255, ts.frameCount());
            Image img = Image.createImage(v.tile, v.tile);
            Graphics g = img.getGraphics();
            for (int t = 0; t < n; t++) {
                g.setColor(0xFF00FF);
                g.fillRect(0, 0, v.tile, v.tile);
                try {
                    ts.paintTile(g, t, 0, 0, 0);
                } catch (RuntimeException e) {
                    continue;
                }
                int[] p = new int[v.tile * v.tile];
                img.getRGB(p, 0, v.tile, 0, 0, v.tile, v.tile);
                for (int i = 0; i < p.length; i++) p[i] = (p[i] & 0xFFFFFF) == 0xFF00FF ? 0 : p[i] | 0xFF000000;
                a.px[t] = p;
            }
            if (layer == 1) codes(v, tileset, a.code);
        } catch (Exception e) {
            a = null;
        }
        synchronized (StyleSwitch.class) {
            if (ART.containsKey(key)) return ART.get(key); // made meanwhile on another thread: one copy for all
            ART.put(key, a);
        }
        return a;
    }

    /**
     * The collision code each stage tile carries most often in build {@code v}'s day stages of that
     * tileset, read straight from the level packs (the 176x220 build: entry 7, 2 bits per tile; the
     * 240x320 build: entry 6, one byte per tile, the code minus 1).
     */
    private static void codes(GameVariant v, int tileset, int[] out) throws java.io.IOException {
        int[][] votes = new int[256][4];
        for (int level : v.dayStages()) {
            if (v.tileset(level) != tileset) continue;
            Pack p = Pack.open("/" + (12 + level), v);
            byte[] h = p.entry(3), tiles = p.entry(4), coll = p.entry(v == GameVariant.MOBILE ? 6 : 7);
            int cols = (h[0] & 0xFF) | (h[1] & 0xFF) << 8, rows = (h[2] & 0xFF) | (h[3] & 0xFF) << 8;
            for (int i = 0; i < cols * rows && i < tiles.length; i++) {
                int t = tiles[i] & 0xFF;
                if (t == 255) continue;
                int c;
                if (v == GameVariant.MOBILE) c = i < coll.length ? ((coll[i] & 0xFF) + 1) & 0xFF : 0;
                else c = i / 4 < coll.length ? (coll[i / 4] >> ((i % 4) * 2)) & 3 : 0;
                votes[t][Math.min(3, c)]++;
            }
        }
        for (int t = 0; t < 256; t++) {
            int best = 0;
            for (int c = 1; c < 3; c++) if (votes[t][c] > votes[t][best]) best = c;
            out[t] = best;
        }
    }

    /** A tile's colours on a 16 x 16 grid (nearest), RGB, -1 transparent: the common ground for comparing. */
    static int[] sample(int[] px, int size) {
        int[] s = new int[256];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int v = px[(x * size / 16) + (y * size / 16) * size];
                s[x + y * 16] = v == 0 ? -1 : v & 0xFFFFFF;
            }
        }
        return s;
    }

    /** How unlike two sampled tiles are: mean colour difference per pixel (0-765), 765 where only one is transparent. */
    static int distance(int[] a, int[] b) {
        long d = 0;
        for (int i = 0; i < 256; i++) {
            int p = a[i], q = b[i];
            if (p < 0 || q < 0) {
                d += p == q ? 0 : 765;
                continue;
            }
            d += Math.abs((p >> 16 & 255) - (q >> 16 & 255)) + Math.abs((p >> 8 & 255) - (q >> 8 & 255)) + Math.abs((p & 255) - (q & 255));
        }
        return (int) (d / 256);
    }

    /** A counterpart worse than this (mean difference per pixel, 0-765) is "none": the tile is drawn greyed. */
    public static final int POOR = 220;
    /** Different collision codes cost this much more. */
    static final int CODE_PENALTY = 120;

    /** Counterparts of one tileset layer into the other build: tile -> other tile, or -1 (none). */
    static final class Table {
        final int[] to = new int[256];
        final int[] score = new int[256];
        final int toTileset;
        final TileArt target;

        Table(int toTileset, TileArt target) {
            this.toTileset = toTileset;
            this.target = target;
            java.util.Arrays.fill(to, -1);
        }
    }

    private static final Map<String, Table> TABLES = new HashMap<String, Table>();

    /** The counterpart table from build {@code from}'s tileset layer into build {@code to} (cached; made outside the lock, published whole). */
    public static Table table(GameVariant from, int tileset, int layer, GameVariant to) {
        String key = from.name() + tileset + "/" + layer + ">" + to.name();
        synchronized (StyleSwitch.class) {
            if (TABLES.containsKey(key)) return TABLES.get(key);
        }
        int other = zoneTileset(from, tileset, to);
        TileArt src = art(from, tileset, layer), dst = other < 0 || !GameData.available(to) ? null : art(to, other, layer);
        Table t = new Table(other, dst);
        if (src != null && dst != null) {
            int[][] ds = new int[256][];
            for (int j = 0; j < 256; j++) if (dst.px[j] != null) ds[j] = sample(dst.px[j], dst.size);
            for (int i = 0; i < 256; i++) {
                if (src.px[i] == null) continue;
                int[] s = sample(src.px[i], src.size);
                int best = -1, bestD = Integer.MAX_VALUE;
                for (int j = 0; j < 256; j++) {
                    if (ds[j] == null) continue;
                    int d = distance(s, ds[j]) + (layer == 1 && src.code[i] != dst.code[j] ? CODE_PENALTY : 0);
                    if (d < bestD) {
                        bestD = d;
                        best = j;
                    }
                }
                t.score[i] = bestD;
                if (best >= 0 && bestD <= POOR) t.to[i] = best;
            }
        }
        synchronized (StyleSwitch.class) {
            if (TABLES.containsKey(key)) return TABLES.get(key);
            TABLES.put(key, t);
        }
        return t;
    }

    /** {from tile -> counterpart or -1} of a stage's tileset in the other build, for the palette and tests. */
    public static int counterpart(GameVariant from, int tileset, int layer, int tile, GameVariant to) {
        if (tile < 0 || tile > 255) return -1;
        return table(from, tileset, layer, to).to[tile];
    }

    // ------------------------------------------------------------------ getting the other style ready (StyleWarm)

    /** The zones made ready by {@link #prepare}: "from tileset > to / cell". */
    private static final java.util.Set<String> PREPARED = new java.util.HashSet<String>();

    private static String preparedKey(GameVariant from, int tileset, GameVariant to, int cell) {
        return from.name() + tileset + ">" + to.name() + "/" + cell;
    }

    /**
     * Makes everything the other style draws for a stage of build {@code from} in tileset {@code tileset} now, on the
     * calling thread (the editors call it on a low-priority background thread, {@link StyleWarm}, so a STYLE press
     * never waits on the other jar): both builds' tile pictures and the counterpart table (with the collision codes
     * read from the level packs), the counterpart zone's background, the other build's sprites of {@code objects}'
     * kinds and looks, and every stage tile drawn at {@code cell} px in each flip. Every cache entry is made whole
     * first and only then put where drawing finds it (under this class's lock), so drawing never reads one half-made;
     * drawing in the stage's own style doesn't take the lock at all. Returns false if the other build's files aren't
     * here (nothing to make).
     */
    public static boolean prepare(GameVariant from, int tileset, GameVariant to, int cell, Iterable<DocObject> objects) {
        if (from == null || to == null || from == to || !GameData.available(to)) return false;
        table(from, tileset, 1, to);
        background(from, tileset, to);
        backgroundPicture(from, tileset, to); // the backdrop's whole picture too, so the first switch doesn't build it
        for (DocObject o : objects) {
            int[] l = look(o, from, to);
            if (l != null) sprite(to, l[0]);
        }
        for (int tile = 0; tile < 255; tile++) {
            for (int flip = 0; flip < 4; flip++) drawn(from, to, tileset, 1, tile, flip, cell);
        }
        synchronized (StyleSwitch.class) {
            PREPARED.add(preparedKey(from, tileset, to, cell));
        }
        return true;
    }

    /** True once {@link #prepare} has made that zone's other style (and nothing has been forgotten since). */
    public static synchronized boolean prepared(GameVariant from, int tileset, GameVariant to, int cell) {
        if (from == null || to == null || from == to) return true;
        return PREPARED.contains(preparedKey(from, tileset, to, cell)) && TABLES.containsKey(from.name() + tileset + "/1>" + to.name());
    }

    /** A stage tile as {@link #paintTile} draws it in style {@code to} (the same cache and key), made now if it isn't. */
    private static void drawn(GameVariant from, GameVariant to, int tileset, int layer, int tile, int flip, int cell) {
        long key = ((long) to.ordinal() << 40) ^ ((long) tileset << 32) ^ ((long) layer << 24) ^ ((long) (flip & 3) << 16) ^ ((long) cell << 8) ^ tile;
        synchronized (StyleSwitch.class) {
            if (DRAWN.containsKey(key)) return;
        }
        Table t = table(from, tileset, layer, to);
        int[] px;
        int c = t.to[tile];
        if (c >= 0 && t.target != null && t.target.px[c] != null) {
            px = nearest(t.target.px[c], t.target.size, cell, flip);
        } else {
            TileArt own = art(from, tileset, layer);
            px = own == null || own.px[tile] == null ? null : greyed(nearest(own.px[tile], own.size, cell, flip), cell, cell);
        }
        synchronized (StyleSwitch.class) {
            if (!DRAWN.containsKey(key)) DRAWN.put(key, px);
        }
    }

    /** How many tiles have been drawn into the cache (tests: a switch after {@link #prepare} draws none anew). */
    static synchronized int drawnCount() {
        return DRAWN.size();
    }

    /** A picture scaled to {@code cell} px with nearest-neighbour only, flipped (bit 0 x, bit 1 y). */
    static int[] nearest(int[] px, int size, int cell, int flip) {
        int[] out = new int[cell * cell];
        for (int y = 0; y < cell; y++) {
            int sy = y * size / cell;
            if ((flip & 2) != 0) sy = size - 1 - sy;
            for (int x = 0; x < cell; x++) {
                int sx = x * size / cell;
                if ((flip & 1) != 0) sx = size - 1 - sx;
                out[x + y * cell] = px[sx + sy * size];
            }
        }
        return out;
    }

    /** A picture greyed and hatched (what the other style lacks). */
    static int[] greyed(int[] px, int w, int h) {
        int[] out = new int[px.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int v = px[x + y * w];
                if (v == 0) {
                    out[x + y * w] = (x + y) % 6 == 0 ? 0x80808080 : 0;
                    continue;
                }
                int l = ((v >> 16 & 255) * 3 + (v >> 8 & 255) * 6 + (v & 255)) / 10;
                l = 96 + l / 3;
                if ((x + y) % 6 == 0) l = 70;
                out[x + y * w] = 0xFF000000 | l << 16 | l << 8 | l;
            }
        }
        return out;
    }

    private static final Map<Long, int[]> DRAWN = new HashMap<Long, int[]>();

    /**
     * Draws stage-build tile {@code tile} of {@code tileset} in the other style into a cell of {@code cell} px:
     * its counterpart, or itself greyed and hatched. Returns false when the style is the stage's own.
     */
    public static boolean paintTile(Graphics g, int tileset, int layer, int tile, int flip, int x, int y, int cell) {
        GameVariant to = style, from = GameVariant.current();
        // the background layer is swapped as a whole (backgroundPicture, drawn by Backdrop); where the other build has none
        // (Mazuri in CLASSIC) the stage's own background stays
        if (to == null || to == from || tile < 0 || tile > 254 || layer == 0) return false;
        long key = ((long) to.ordinal() << 40) ^ ((long) tileset << 32) ^ ((long) layer << 24) ^ ((long) (flip & 3) << 16) ^ ((long) cell << 8) ^ tile;
        int[] px;
        synchronized (StyleSwitch.class) {
            px = DRAWN.get(key);
            if (px == null && !DRAWN.containsKey(key)) {
                Table t = table(from, tileset, layer, to);
                int c = t.to[tile];
                if (c >= 0 && t.target != null && t.target.px[c] != null) {
                    px = nearest(t.target.px[c], t.target.size, cell, flip);
                } else {
                    TileArt own = art(from, tileset, layer);
                    px = own == null || own.px[tile] == null ? null : greyed(nearest(own.px[tile], own.size, cell, flip), cell, cell);
                }
                DRAWN.put(key, px);
            }
        }
        if (px != null) g.drawRGB(px, 0, cell, x, y, cell, cell, true);
        return true;
    }

    // ------------------------------------------------------------------ the other build's sprites

    private static final Map<String, OriginalSprite> SPRITES = new HashMap<String, OriginalSprite>();

    /** Sprite pack 7 entry {@code kind} of build {@code v}, or null (made outside the lock, published whole). */
    static OriginalSprite sprite(GameVariant v, int kind) {
        String key = v.name() + kind;
        synchronized (StyleSwitch.class) {
            if (SPRITES.containsKey(key)) return SPRITES.get(key);
        }
        OriginalSprite s = null;
        try {
            Pack p = Pack.open("/7", v);
            if (kind >= 0 && kind < p.size()) {
                byte[] d = p.entry(kind);
                if (d.length > 0) {
                    s = OriginalSprite.load(d, 1);
                    s.setPalette(0);
                }
            }
        } catch (Exception e) {
            s = null;
        }
        synchronized (StyleSwitch.class) {
            if (SPRITES.containsKey(key)) return SPRITES.get(key);
            SPRITES.put(key, s);
        }
        return s;
    }

    /**
     * The other build's picture of an object: {sprite entry, animation, dx, dy} (offset in that build's
     * pixels), or null if it has none. The same mapping the port's ART toggle uses (unleashed.hdart's
     * object bindings: Classic animation -> 240x320 animation, "CLASSIC" = none, plus their offsets); the
     * 240x320 -> Classic direction is its inverse. Objects without a picture (regions, switches): {-1, ...}.
     */
    public static int[] counterpartLook(DocObject o, GameVariant from, GameVariant to) {
        int sprite = o.sprite(), anim = o.anim();
        if (sprite < 0) return new int[] {-1, 0, 0, 0};
        if (from == to) return new int[] {sprite, anim, 0, 0};
        if (from == GameVariant.CLASSIC) {
            unleashed.hdart.Binding b = unleashed.hdart.HdArt.binding("7", sprite);
            if (b == null || !"7".equals(b.hdPack())) return null;
            int a = b.hdAnim(anim);
            if (a == unleashed.hdart.Binding.CLASSIC) return null;
            if (a == unleashed.hdart.Binding.AUTO) a = anim;
            OriginalSprite s = sprite(to, b.hdEntry());
            if (s == null || a < 0 || a >= s.animCount() || s.aframeCount(a) == 0) return null;
            int[] off = b.offsetOf(anim);
            return new int[] {b.hdEntry(), a, off[0] * 5 / 4, off[1] * 5 / 4};
        }
        // 240x320 -> Classic: the Classic sprite and animation bound to this one (the same entry first)
        int[] order = new int[43];
        order[0] = sprite;
        for (int e = 0, n = 1; e < 42; e++) if (e != sprite) order[n++] = e;
        for (int k = 0; k < 42; k++) {
            int e = order[k];
            unleashed.hdart.Binding b = unleashed.hdart.HdArt.binding("7", e);
            if (b == null || !"7".equals(b.hdPack()) || b.hdEntry() != sprite) continue;
            OriginalSprite cs = sprite(to, e);
            if (cs == null) continue;
            for (int c = 0; c < cs.animCount(); c++) {
                int a = b.hdAnim(c);
                if (a == unleashed.hdart.Binding.CLASSIC) continue;
                if ((a == unleashed.hdart.Binding.AUTO ? c : a) != anim || cs.aframeCount(c) == 0) continue;
                int[] off = b.offsetOf(c);
                return new int[] {e, c, -off[0], -off[1]};
            }
        }
        return null;
    }

    /** True if the other build has a picture for this object's kind and look. */
    public static boolean hasCounterpart(DocObject o, GameVariant to) {
        return counterpartLook(o, GameVariant.current(), to) != null;
    }

    /** {sprite, anim, dx, dy} memo per (from build, kind, look). */
    private static final Map<String, int[]> LOOKS = new HashMap<String, int[]>();
    private static final int[] NONE = new int[0];

    private static int[] look(DocObject o, GameVariant from, GameVariant to) {
        String key = from.name() + ">" + to.name() + "/" + o.sprite() + "/" + o.anim();
        int[] l;
        synchronized (StyleSwitch.class) {
            l = LOOKS.get(key);
        }
        if (l == null) {
            l = counterpartLook(o, from, to); // reads the other jar: outside the lock
            if (l == null) l = NONE;
            synchronized (StyleSwitch.class) { LOOKS.put(key, l); }
        }
        return l == NONE ? null : l;
    }

    /**
     * The box an object's picture covers in the other style, relative to its base ({minX, minY, maxX, maxY},
     * with its copies): the other build's sprite at its own size, offset and flip, as {@link #paintObject}
     * draws it. Null when it is drawn as the stage's own (its own style, no counterpart: greyed at its own
     * box, or no picture): {@link Art#bounds} then. The 240x320 sprites are bigger than the 176x220 ones, so
     * a box from the stage's own sprite cut the picture off where it crossed into a piece the box didn't reach
     * (Sonic's head, in MOBILE style).
     */
    static int[] objectBounds(DocObject o) {
        GameVariant to = style;
        if (to == null || to == GameVariant.current() || o.sprite() < 0) return null;
        int[] cl = look(o, GameVariant.current(), to);
        if (cl == null) return null;
        OriginalSprite s = sprite(to, cl[0]);
        if (s == null) return null;
        int flip = o.flipped() ? 1 : 0;
        int[] f = new int[4];
        try {
            s.aframeBounds(cl[1], 0, flip, f);
        } catch (RuntimeException e) {
            return null;
        }
        if (f[0] > f[2] || f[0] == Integer.MAX_VALUE || f[2] - f[0] >= 400 || f[3] - f[1] >= 400) return null;
        int dx = flip != 0 ? -cl[2] : cl[2], dy = cl[3];
        int[] b = {f[0] + dx, f[1] + dy, f[2] + dx, f[3] + dy};
        int n = o.copies();
        if (n > 0) {
            int ex = n * o.param(4, 0), ey = n * o.param(5, 0);
            b = new int[] {Math.min(b[0], b[0] + ex), Math.min(b[1], b[1] + ey), Math.max(b[2], b[2] + ex), Math.max(b[3], b[3] + ey)};
        }
        return b;
    }

    private static final Map<String, Image> BADGED = new HashMap<String, Image>();

    /**
     * Draws an object in the other style: the other build's sprite of the same kind and look at its own
     * size, or the stage's own one greyed with a small badge. Returns false when the style is the stage's own
     * or the object has no picture.
     */
    public static boolean paintObject(Graphics g, DocObject o, int x, int y) {
        GameVariant to = style;
        if (to == null || to == GameVariant.current()) return false;
        int sprite = o.sprite();
        if (sprite < 0) return false;
        int flip = o.flipped() ? 1 : 0;
        int[] cl = look(o, GameVariant.current(), to);
        if (cl != null) {
            OriginalSprite s = sprite(to, cl[0]);
            int dx = flip != 0 ? -cl[2] : cl[2];
            try {
                for (int c = 0; c <= o.copies(); c++) s.paintAFrame(g, cl[1], 0, x + dx + c * o.param(4, 0), y + cl[3] + c * o.param(5, 0), flip);
                return true;
            } catch (RuntimeException e) {
                return false;
            }
        }
        // none in the other build: the stage's own sprite, greyed, with a badge
        int[] l = Art.look(o);
        if (l == null) return false;
        String key = GameVariant.current().name() + l[0] + "/" + l[1] + "/" + flip;
        Image img;
        int[] b = new int[4];
        Art.sprite(l[0]).aframeBounds(l[1], 0, flip, b);
        int w = Math.max(1, b[2] - b[0] + 1), h = Math.max(1, b[3] - b[1] + 1);
        if (w > 400 || h > 400) return false;
        synchronized (StyleSwitch.class) {
            img = BADGED.get(key);
            if (img == null) {
                Image tmp = Image.createImage(w, h);
                Graphics tg = tmp.getGraphics();
                tg.setColor(0xFF00FF);
                tg.fillRect(0, 0, w, h);
                Art.sprite(l[0]).paintAFrame(tg, l[1], 0, -b[0], -b[1], flip);
                int[] p = new int[w * h];
                tmp.getRGB(p, 0, w, 0, 0, w, h);
                for (int i = 0; i < p.length; i++) p[i] = (p[i] & 0xFFFFFF) == 0xFF00FF ? 0 : p[i] | 0xFF000000;
                int[] gp = greyed(p, w, h);
                // the badge: a small red square with a white bar in the top-right corner (our own mark)
                for (int yy = 0; yy < Math.min(5, h); yy++) {
                    for (int xx = Math.max(0, w - 5); xx < w; xx++) gp[xx + yy * w] = yy == 2 && xx > w - 5 && xx < w - 1 ? 0xFFFFFFFF : 0xFFE02020;
                }
                img = Image.createRGBImage(gp, w, h, true);
                BADGED.put(key, img);
            }
        }
        for (int c = 0; c <= o.copies(); c++) g.drawImage(img, x + b[0] + c * o.param(4, 0), y + b[1] + c * o.param(5, 0), 0);
        return true;
    }

    // ------------------------------------------------------------------ the other build's background

    /** A background layer: tiles and flips of the counterpart zone's first day stage (layer 0), or null. */
    static final class Bg {
        int cols, rows, tileset;
        int[] tiles, flips;
        TileArt art;
    }

    private static final Map<String, Bg> BGS = new HashMap<String, Bg>();

    static synchronized Bg background(GameVariant from, int tileset, GameVariant to) {
        String key = from.name() + tileset + ">" + to.name();
        if (BGS.containsKey(key)) return BGS.get(key);
        Bg bg = null;
        int other = zoneTileset(from, tileset, to);
        if (other >= 0 && GameData.available(to)) {
            try {
                for (int level : to.dayStages()) {
                    if (to.tileset(level) != other) continue;
                    Pack p = Pack.open("/" + (12 + level), to);
                    byte[] h = p.entry(0), t = p.entry(1), f = p.entry(2);
                    bg = new Bg();
                    bg.cols = (h[0] & 0xFF) | (h[1] & 0xFF) << 8;
                    bg.rows = (h[2] & 0xFF) | (h[3] & 0xFF) << 8;
                    bg.tileset = other;
                    bg.tiles = new int[bg.cols * bg.rows];
                    bg.flips = new int[bg.cols * bg.rows];
                    for (int i = 0; i < bg.tiles.length; i++) {
                        int v = i < t.length ? t[i] & 0xFF : 255;
                        bg.tiles[i] = v == 255 ? -1 : v;
                        bg.flips[i] = i < f.length ? f[i] & 0xFF : 0;
                    }
                    bg.art = art(to, other, 0);
                    if (bg.art == null) bg = null;
                    break;
                }
            } catch (Exception e) {
                bg = null;
            }
        }
        BGS.put(key, bg);
        return bg;
    }

    private static final Map<String, int[][]> BG_PICTURES = new HashMap<String, int[][]>();

    /**
     * The counterpart zone's background layer as one picture at the other build's own tile size:
     * {{width, height}, opaque ARGB pixels}, or null if there is none (Mazuri in CLASSIC). {@link Backdrop}
     * places it with that build's scroll rule, once behind the whole view (before, the MOBILE style drew it
     * one 240 x 320 screen at a time, each screen starting the picture again: it looked duplicated).
     */
    static synchronized int[][] backgroundPicture(GameVariant from, int tileset, GameVariant to) {
        String key = from.name() + tileset + ">" + to.name();
        if (BG_PICTURES.containsKey(key)) return BG_PICTURES.get(key);
        Bg bg = background(from, tileset, to);
        int[][] out = null;
        if (bg != null && bg.cols > 0 && bg.rows > 0) {
            int n = to.tile, w = bg.cols * n, h = bg.rows * n;
            int[] px = new int[w * h];
            java.util.Arrays.fill(px, 0xFF0E1A40); // the editor's sky where the layer has no tile
            for (int ty = 0; ty < bg.rows; ty++) {
                for (int tx = 0; tx < bg.cols; tx++) {
                    int i = tx + ty * bg.cols, tile = bg.tiles[i];
                    if (tile < 0 || bg.art.px[tile] == null) continue;
                    int[] t = bg.flips[i] == 0 ? bg.art.px[tile] : nearest(bg.art.px[tile], n, n, bg.flips[i] & 3);
                    for (int y = 0; y < n; y++) {
                        for (int x = 0; x < n; x++) {
                            int v = t[x + y * n];
                            if (v != 0) px[tx * n + x + (ty * n + y) * w] = v | 0xFF000000;
                        }
                    }
                }
            }
            out = new int[][] {{w, h}, px};
        }
        BG_PICTURES.put(key, out);
        return out;
    }

    /** Forgets everything worked out (tests, another jar). */
    public static synchronized void clear() {
        PREPARED.clear();
        ART.clear();
        TABLES.clear();
        DRAWN.clear();
        SPRITES.clear();
        BADGED.clear();
        BGS.clear();
        BG_PICTURES.clear();
        LOOKS.clear();
    }
}
