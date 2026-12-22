package unleashed.hdart;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

/**
 * How one Classic (v1.2.9) sprite is drawn with Mobile Java (v1.2.5, 240x320) art: which v1.2.5
 * sprite, which animation / animation frame / frame stands for each Classic one, and the scale.
 * Only drawing changes: the game keeps using the Classic sprite for frame counts, timing, bounds and
 * hitboxes. Anything without a mapping (returns -1) is drawn with the Classic art, so a missing or
 * odd entry can never break the game.
 *
 * <p>Built by the area tables ({@link MapCharacters}, {@link MapObjects}, {@link MapUi}) with the
 * small builder methods below. Defaults: same animation number, animation frames matched by time,
 * frames matched by number only when both sprites have the same frame count, scale 4/5 (the 240x320
 * world is drawn 1.25x bigger: 20 px tiles instead of 16).
 */
public final class Binding {
    /** Mapping not decided by a table: use the default rule. */
    public static final int AUTO = -2;
    /** Draw this one with the Classic art. */
    public static final int CLASSIC = -1;

    private static final boolean TRACE = System.getProperty("unleashed.hdart.trace") != null;
    final String hdPack;
    final int hdEntry;
    int num = 4, den = 5;
    int dx, dy;
    int[] animTable;           // classic anim -> hd anim (AUTO / CLASSIC allowed)
    int[][] aframeTable;       // [classic anim][classic aframe] -> hd aframe (AUTO / CLASSIC)
    int[] frameTable;          // classic frame -> hd frame
    boolean framesByIndex;     // frames: same number (even when the counts differ)
    boolean framesOff;         // never map plain frames
    boolean animsOff;          // never map animations
    int[] paletteTable;        // classic palette -> hd palette
    int[] animDx, animDy;      // per classic anim extra offset (classic pixels)
    int[][] bottomStrip;       // per classic anim: {firstRow, endRow} of the v1.2.5 frame, also drawn at the Classic frame's bottom
    String note;
    /** Alignment rules (ALIGN_*) per Classic animation, for all animations, and for plain frames. */
    int[] alignAnim;
    int alignAll, alignFrames;
    /**
     * Animations played on v1.2.5's own clock (all its frames at its own pace) instead of being
     * stretched over the Classic frames: those listed, and every Classic animation that has one frame
     * (rings, poses that the 240x320 build animates). Drawing only: the game's own animation, timing
     * and hitboxes are untouched.
     */
    boolean[] ownTime;
    boolean autoOwnTime = true;
    /** v1.2.5's animation time unit: one game update (about 62 ms, measured on the original). */
    public static final int HD_TIME_UNIT_MS = 62;
    /** Opaque boxes of Classic animation frames (key anim, aframe, palette). */
    private final java.util.Map<Integer, int[]> classicOpaque = new java.util.HashMap<Integer, int[]>();

    /** Where the Classic frame draws nothing, nothing is drawn (default on: hidden stays hidden). */
    boolean keepEmpty = true;
    private final java.util.Map<Integer, Boolean> classicEmpty = new java.util.HashMap<Integer, Boolean>();

    /**
     * Alignment rules: the v1.2.5 frame is moved so that this edge (or centre) of it meets the same
     * edge of the Classic frame it stands for, at whatever size it is drawn. For screen art made for
     * a 240x320 layout, drawn at its own pixel size on the game's layout.
     */
    public static final int ALIGN_LEFT = 1, ALIGN_HCENTER = 2, ALIGN_RIGHT = 4, ALIGN_TOP = 8, ALIGN_VCENTER = 16,
            ALIGN_BOTTOM = 32, ALIGN_CENTER = ALIGN_HCENTER | ALIGN_VCENTER,
            /** Feet on the ground: the lowest opaque rows meet, centred across (slopes, runs). */
            ALIGN_FEET = ALIGN_BOTTOM | ALIGN_HCENTER;

    private SpriteView hd;
    private boolean hdFailed;
    private final Map<Long, Unit> cache = new LinkedHashMap<Long, Unit>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Unit> e) {
            return size() > 1024;
        }
    };

    private Binding(String hdPack, int hdEntry) {
        this.hdPack = hdPack;
        this.hdEntry = hdEntry;
    }

    // ---- builder (used by the area tables) ----

    /** Draw with entry {@code hdEntry} of v1.2.5 pack {@code hdPack} ("7", "5", "2", "8"..."11"). */
    public static Binding to(String hdPack, int hdEntry) {
        return new Binding(hdPack, hdEntry);
    }

    /** Scale factor num/den from v1.2.5 pixels to Classic pixels (default 4/5). */
    public Binding scale(int num, int den) {
        this.num = num;
        this.den = den;
        return this;
    }

    /** Extra offset in Classic pixels, for anchors that differ between the builds. */
    public Binding offset(int dx, int dy) {
        this.dx = dx;
        this.dy = dy;
        return this;
    }

    /** Extra offset in Classic pixels for one Classic animation. */
    public Binding animOffset(int classicAnim, int dx, int dy) {
        if (animDx == null) {
            animDx = new int[256];
            animDy = new int[256];
        }
        animDx[classicAnim] = dx;
        animDy[classicAnim] = dy;
        return this;
    }

    /** Classic animation {@code classic} is v1.2.5 animation {@code hd} (CLASSIC = keep Classic art). */
    public Binding anim(int classic, int hd) {
        if (animTable == null) {
            animTable = new int[256];
            java.util.Arrays.fill(animTable, AUTO);
        }
        animTable[classic] = hd;
        return this;
    }

    /** Whole animation table: {@code table[classicAnim]} = v1.2.5 animation, CLASSIC or AUTO. */
    public Binding anims(int... table) {
        for (int i = 0; i < table.length; i++) {
            anim(i, table[i]);
        }
        return this;
    }

    /** Explicit animation-frame map for one animation: {@code hdAframes[classicAframe]}. */
    public Binding aframes(int classicAnim, int... hdAframes) {
        if (aframeTable == null) {
            aframeTable = new int[256][];
        }
        aframeTable[classicAnim] = hdAframes;
        return this;
    }

    /** No animation of this sprite is mapped (frames only, e.g. tiles and fonts). */
    public Binding noAnims() {
        animsOff = true;
        return this;
    }

    /** Plain frames: same number in both builds, even if the counts differ. */
    public Binding framesByIndex() {
        framesByIndex = true;
        return this;
    }

    /** Plain frames: {@code table[classicFrame]} = v1.2.5 frame or CLASSIC. */
    public Binding frames(int... table) {
        frameTable = table;
        return this;
    }

    /** Plain frames are never mapped (drawn Classic). */
    public Binding noFrames() {
        framesOff = true;
        return this;
    }

    /** Palette map {@code table[classicPalette]} = v1.2.5 palette. */
    public Binding palettes(int... table) {
        paletteTable = table;
        return this;
    }

    /** Classic animation {@code classicAnim} is lined up with the Classic frame by {@code rule} (ALIGN_*). */
    public Binding align(int classicAnim, int rule) {
        if (alignAnim == null) {
            alignAnim = new int[256];
        }
        alignAnim[classicAnim] = rule;
        return this;
    }

    /** Every animation without its own rule is lined up by {@code rule}. */
    public Binding alignAll(int rule) {
        alignAll = rule;
        return this;
    }

    /** Plain frames are lined up with the Classic frame by {@code rule}. */
    public Binding alignFrames(int rule) {
        alignFrames = rule;
        return this;
    }

    /**
     * Rows {@code firstRow..endRow-1} of the v1.2.5 frame (its own pixels, from its top) are drawn again
     * with their bottom on the Classic frame's bottom: for a picture too tall for the screen whose bottom
     * line must stay visible (the title's "(c) 2009 Gameloft").
     */
    public Binding bottomStrip(int classicAnim, int firstRow, int endRow) {
        if (bottomStrip == null) {
            bottomStrip = new int[256][];
        }
        bottomStrip[classicAnim] = new int[] {firstRow, endRow};
        return this;
    }

    /** Classic animations {@code anims} play the v1.2.5 animation on its own clock (see ownTime). */
    public Binding ownTime(int... anims) {
        if (ownTime == null) {
            ownTime = new boolean[256];
        }
        for (int a : anims) {
            ownTime[a] = true;
        }
        return this;
    }

    /** Classic animations from..to (inclusive) play on v1.2.5's own clock. */
    public Binding ownTimeRange(int from, int to) {
        for (int a = from; a <= to; a++) {
            ownTime(a);
        }
        return this;
    }

    /** One-frame Classic animations keep the v1.2.5 frame time-matching picks (no own clock). */
    public Binding noAutoOwnTime() {
        autoOwnTime = false;
        return this;
    }

    /** Modules turned a quarter are drawn whole, as the 240x320 build draws them (see HdArt.renderingTurnedExact). */
    boolean turnedExact;

    /** PORT (stages125): modules turned a quarter drawn whole (a 240x320 stage's own sprites). */
    public Binding turnedExact() {
        turnedExact = true;
        return this;
    }

    /** True if Classic animation {@code anim} plays v1.2.5 animation {@code hdAnim} on its own clock. */
    boolean playsOnOwnClock(SpriteView classic, int anim, int hdAnim) {
        if (ownTime != null && anim < ownTime.length && ownTime[anim]) {
            return true;
        }
        if (aframeTable != null && anim < aframeTable.length && aframeTable[anim] != null) {
            return false; // pinned v1.2.5 frames (a still emerald, a still bubble) stay still
        }
        return autoOwnTime && classic.aframeCount(anim) == 1 && hd().aframeCount(hdAnim) > 1;
    }

    /** The frame of v1.2.5 animation {@code hdAnim} at time {@code ms} on its own clock (looping). */
    int ownClockAFrame(int hdAnim, long ms) {
        SpriteView h = hd();
        int n = h.aframeCount(hdAnim);
        long cycle = 0;
        for (int j = 0; j < n; j++) {
            cycle += Math.max(1, h.aframeTime(hdAnim, j));
        }
        long t = Math.floorMod(ms / HD_TIME_UNIT_MS, cycle);
        for (int j = 0; j < n; j++) {
            t -= Math.max(1, h.aframeTime(hdAnim, j));
            if (t < 0) {
                return j;
            }
        }
        return n - 1;
    }

    /** Lets v1.2.5 art show where the Classic frame is empty (off by default). */
    public Binding drawWhereClassicEmpty() {
        keepEmpty = false;
        return this;
    }

    /** True if Classic animation frame (anim, aframe) draws nothing (cached). */
    private synchronized boolean emptyClassic(SpriteView classic, int anim, int aframe) {
        Integer key = anim << 12 | aframe;
        Boolean e = classicEmpty.get(key);
        if (e == null) {
            int f = classic.aframeFrame(anim, aframe);
            int[] b = f < 0 || f >= classic.frameCount() ? null
                    : classic.frameBounds(f, classic.aframeX(anim, aframe), classic.aframeY(anim, aframe), classic.aframeFlags(anim, aframe) & 7);
            e = b == null || b[2] <= b[0] || b[3] <= b[1];
            classicEmpty.put(key, e);
        }
        return e;
    }

    /** A note for the mapping report (why something maps the way it does). */
    public Binding note(String note) {
        this.note = note;
        return this;
    }

    // ---- lookups ----

    /** Tests: use {@code view} as the v1.2.5 sprite. */
    synchronized Binding withHd(SpriteView view) {
        hd = view;
        hdFailed = view == null;
        return this;
    }

    /** The alignment rule for Classic animation {@code anim} (0: none). */
    int alignRule(int anim) {
        return alignAnim != null && anim < alignAnim.length && alignAnim[anim] != 0 ? alignAnim[anim] : alignAll;
    }

    /** The v1.2.5 sprite, loaded on first use; null if it can't be read. */
    public synchronized SpriteView hd() {
        if (hd == null && !hdFailed) {
            hd = HdArt.hdSprite(hdPack, hdEntry);
            hdFailed = hd == null;
        }
        return hd;
    }

    /** PORT (stage editor, read only): the v1.2.5 pack this binding draws from ("7", "5", ...). */
    public String hdPack() {
        return hdPack;
    }

    /** PORT (stage editor, read only): the entry of {@link #hdPack()} this binding draws from. */
    public int hdEntry() {
        return hdEntry;
    }

    /**
     * PORT (stage editor, read only): the v1.2.5 animation Classic animation {@code classicAnim} is drawn with
     * by the table: a number, {@link #CLASSIC} (no counterpart) or {@link #AUTO} (the same number).
     */
    public int hdAnim(int classicAnim) {
        if (animsOff) return CLASSIC;
        if (animTable == null || classicAnim < 0 || classicAnim >= animTable.length) return AUTO;
        return animTable[classicAnim];
    }

    /** PORT (stage editor, read only): the extra offset of a Classic animation in Classic pixels, {dx, dy}. */
    public int[] offsetOf(int classicAnim) {
        int ax = animDx != null && classicAnim >= 0 && classicAnim < 256 ? animDx[classicAnim] : 0;
        int ay = animDy != null && classicAnim >= 0 && classicAnim < 256 ? animDy[classicAnim] : 0;
        return new int[] {dx + ax, dy + ay};
    }

    /** The v1.2.5 animation drawn for Classic animation {@code anim}, or CLASSIC. */
    public int mapAnim(SpriteView classic, int anim) {
        SpriteView h = hd();
        if (h == null || animsOff) {
            return CLASSIC;
        }
        int a = animTable != null && anim < animTable.length ? animTable[anim] : AUTO;
        if (a == AUTO) {
            a = anim < h.animCount() ? anim : CLASSIC;
        }
        return a >= 0 && a < h.animCount() && h.aframeCount(a) > 0 ? a : CLASSIC;
    }

    /** The v1.2.5 animation frame for Classic frame {@code aframe} of {@code anim}, or CLASSIC. */
    public int mapAFrame(SpriteView classic, int anim, int aframe, int hdAnim) {
        SpriteView h = hd();
        int n = h.aframeCount(hdAnim);
        if (aframeTable != null && anim < aframeTable.length && aframeTable[anim] != null) {
            int[] t = aframeTable[anim];
            int v = aframe < t.length ? t[aframe] : AUTO;
            if (v != AUTO) {
                return v >= 0 && v < n ? v : CLASSIC;
            }
        }
        int cn = classic.aframeCount(anim);
        if (cn == n) {
            return aframe;
        }
        // Same point in time: the middle of the Classic frame, as a share of the whole animation
        long total = 0, start = 0;
        for (int i = 0; i < cn; i++) {
            int t = Math.max(1, classic.aframeTime(anim, i));
            if (i < aframe) {
                start += t;
            }
            total += t;
        }
        long mid2 = 2 * start + Math.max(1, classic.aframeTime(anim, aframe)); // 2x midpoint
        long hdTotal = 0;
        for (int j = 0; j < n; j++) {
            hdTotal += Math.max(1, h.aframeTime(hdAnim, j));
        }
        // target = mid/total * hdTotal; find the HD frame covering it
        long acc = 0;
        for (int j = 0; j < n; j++) {
            acc += Math.max(1, h.aframeTime(hdAnim, j));
            if (acc * 2 * total > mid2 * hdTotal) {
                return j;
            }
        }
        return n - 1;
    }

    /** The v1.2.5 frame drawn for Classic frame {@code frame}, or CLASSIC. */
    public int mapFrame(SpriteView classic, int frame) {
        SpriteView h = hd();
        if (h == null || framesOff) {
            return CLASSIC;
        }
        int f = AUTO;
        if (frameTable != null) {
            f = frame < frameTable.length ? frameTable[frame] : CLASSIC;
        }
        if (f == AUTO) {
            f = framesByIndex || classic.frameCount() == h.frameCount() ? frame : CLASSIC;
        }
        return f >= 0 && f < h.frameCount() ? f : CLASSIC;
    }

    int mapPalette(int palette) {
        SpriteView h = hd();
        int p = paletteTable != null && palette < paletteTable.length ? paletteTable[palette] : palette;
        int count = Math.max(1, h.paletteCount());
        return p >= 0 && p < count ? p : 0;
    }

    // ---- drawing ----

    /**
     * Draws Classic animation frame (anim, aframe) at (x, y) with the Mobile Java art. False when
     * it is not mapped (the caller then draws the Classic art).
     */
    public boolean paintAFrame(Graphics g, SpriteView classic, int anim, int aframe, int x, int y, int flip, int palette) {
        if ((flip & 4) != 0 || hd() == null) {
            return false;
        }
        int ha = mapAnim(classic, anim);
        if (ha < 0 || (keepEmpty && emptyClassic(classic, anim, aframe))) {
            return false; // the Classic art draws it (or, where it is empty, draws nothing)
        }
        int hf = playsOnOwnClock(classic, anim, ha) ? ownClockAFrame(ha, "7".equals(hdPack) ? HdArt.animClockMs() : unleashed.port.Clock.millis()) /* world art: level time; menus: wall clock */
                : mapAFrame(classic, anim, aframe, ha);
        if (TRACE && "7".equals(hdPack) && hdEntry == 0) System.err.println("hdart 7/0 anim " + anim + "/" + aframe + " -> " + ha + "/" + hf);
        if (hf < 0) {
            return false;
        }
        SpriteView h = hd();
        int frame = h.aframeFrame(ha, hf);
        if (frame < 0 || frame >= h.frameCount()) {
            return false;
        }
        int rule0 = alignAnim != null && anim < alignAnim.length && alignAnim[anim] != 0 ? alignAnim[anim] : alignAll;
        if (rule0 == 0 && (animDx == null || anim >= animDx.length || animDx[anim] == 0 && animDy[anim] == 0)
                && (bottomStrip == null || anim >= bottomStrip.length || bottomStrip[anim] == null)
                && drawModulesWithAlpha(g, h, frame, h.aframeX(ha, hf), h.aframeY(ha, hf), h.aframeFlags(ha, hf) & 7, mapPalette(palette),
                        x + ((flip & 1) != 0 ? -dx : dx), y + ((flip & 2) != 0 ? -dy : dy), flip, 0, 0)) {
            rememberShift(anim, 0, 0);
            return true;
        }
        Unit u = unit(g, frame, h.aframeX(ha, hf), h.aframeY(ha, hf), h.aframeFlags(ha, hf) & 7, mapPalette(palette));
        if (u.image == null) {
            return false; // nothing to draw in v1.2.5: keep the Classic art
        }
        int rule = alignAnim != null && anim < alignAnim.length && alignAnim[anim] != 0 ? alignAnim[anim] : alignAll;
        if (rule != 0) {
            Unit a = aligned(g, u, rule, classicBox(classic, anim, aframe, palette));
            rememberShift(anim, a.x - u.x, a.y - u.y);
            u = a;
        } else {
            rememberShift(anim, 0, 0);
        }
        int ox = dx, oy = dy;
        if (animDx != null && anim < animDx.length) {
            ox += animDx[anim];
            oy += animDy[anim];
        }
        draw(g, u, x + ((flip & 1) != 0 ? -ox : ox), y + ((flip & 2) != 0 ? -oy : oy), flip);
        if (bottomStrip != null && anim < bottomStrip.length && bottomStrip[anim] != null && (flip & 3) == 0) {
            drawBottomStrip(g, u, bottomStrip[anim], classicBox(classic, anim, aframe, palette), x, y);
        }
        return true;
    }

    /** See {@link #bottomStrip}: rows of {@code u}'s picture, their bottom on the Classic box's bottom. */
    private void drawBottomStrip(Graphics g, Unit u, int[] rows, int[] cb, int x, int y) {
        if (u.image == null || cb == null) {
            return;
        }
        int[] eff = HdArt.effectiveScale(g, num, den);
        int r0 = Math.max(0, rows[0] * eff[0] / eff[1]), r1 = Math.min(u.h, rows[1] * eff[0] / eff[1]);
        if (r1 <= r0) {
            return;
        }
        int[] px = new int[u.w * (r1 - r0)];
        u.image.getRGB(px, 0, u.w, 0, r0, u.w, r1 - r0);
        Unit s = new Unit();
        s.image = Image.createRGBImage(px, u.w, r1 - r0, true);
        s.w = u.w;
        s.h = r1 - r0;
        s.hires = u.hires;
        int rn = u.hires ? g.renderScaleNum() : 1, rd = u.hires ? g.renderScaleDen() : 1;
        s.x = u.x;
        s.y = Resample.floorDiv(cb[3] * rn, rd) - s.h;
        draw(g, s, x, y, 0);
    }

    /** The alignment shift (in the drawn picture's pixels) last applied to each Classic animation; see {@link #shiftOf}. */
    private int[] lastShiftX, lastShiftY;

    private synchronized void rememberShift(int anim, int sx, int sy) {
        if (anim < 0) {
            return;
        }
        if (lastShiftX == null || anim >= lastShiftX.length) {
            int n = Math.max(anim + 1, 256);
            lastShiftX = lastShiftX == null ? new int[n] : java.util.Arrays.copyOf(lastShiftX, n);
            lastShiftY = lastShiftY == null ? new int[n] : java.util.Arrays.copyOf(lastShiftY, n);
        }
        lastShiftX[anim] = sx;
        lastShiftY[anim] = sy;
    }

    /**
     * How far the last drawn frame of Classic animation {@code anim} was moved to line up with the
     * Classic frame ({x, y}, in the drawn picture's pixels; 0, 0 if none). Art that belongs with that
     * frame (the boost aura round Sonic) moves with it.
     */
    public synchronized int[] shiftOf(int anim) {
        if (lastShiftX == null || anim < 0 || anim >= lastShiftX.length) {
            return new int[] {0, 0};
        }
        return new int[] {lastShiftX[anim], lastShiftY[anim]};
    }

    /**
     * Draws v1.2.5 animation frame (hdAnim, hdAframe) directly, for art that has no Classic
     * counterpart (the boost aura). False if there is nothing to draw.
     */
    public boolean paintHd(Graphics g, int hdAnim, int hdAframe, int x, int y, int flip, int palette) {
        return paintHd(g, hdAnim, hdAframe, x, y, flip, palette, 0, 0);
    }

    /** As {@link #paintHd(Graphics, int, int, int, int, int, int)}, the picture moved by ({@code sx}, {@code sy}) of its own pixels. */
    public boolean paintHd(Graphics g, int hdAnim, int hdAframe, int x, int y, int flip, int palette, int sx, int sy) {
        SpriteView h = hd();
        if ((flip & 4) != 0 || h == null || hdAnim < 0 || hdAnim >= h.animCount()) {
            return false;
        }
        int n = h.aframeCount(hdAnim);
        if (n <= 0) {
            return false;
        }
        int af = ((hdAframe % n) + n) % n;
        int frame = h.aframeFrame(hdAnim, af);
        if (frame < 0 || frame >= h.frameCount()) {
            return false;
        }
        if (drawModulesWithAlpha(g, h, frame, h.aframeX(hdAnim, af), h.aframeY(hdAnim, af), h.aframeFlags(hdAnim, af) & 7, mapPalette(palette),
                x + ((flip & 1) != 0 ? -dx : dx), y + ((flip & 2) != 0 ? -dy : dy), flip, sx, sy)) {
            return true;
        }
        Unit u = unit(g, frame, h.aframeX(hdAnim, af), h.aframeY(hdAnim, af), h.aframeFlags(hdAnim, af) & 7, mapPalette(palette));
        if (u.image == null) {
            return false;
        }
        if (sx != 0 || sy != 0) {
            Unit m = new Unit();
            m.image = u.image;
            m.x = u.x + sx;
            m.y = u.y + sy;
            m.w = u.w;
            m.h = u.h;
            m.hires = u.hires;
            m.opaque = u.opaque == null ? null : new int[] {u.opaque[0] + sx, u.opaque[1] + sy, u.opaque[2] + sx, u.opaque[3] + sy};
            u = m;
        }
        draw(g, u, x + ((flip & 1) != 0 ? -dx : dx), y + ((flip & 2) != 0 ? -dy : dy), flip);
        return true;
    }

    /**
     * With an alpha set (Graphics.setPortAlpha below 255, the 240x320 stages' after-images, aura and sparkles):
     * draws frame {@code frame}'s modules one by one, each blended by itself as the 240x320 build draws them (where
     * modules overlap they blend over each other; drawn as one picture they were blended once). Returns false, drawing
     * nothing, without an alpha or for a frame of one module (then the whole picture is the same).
     */
    private boolean drawModulesWithAlpha(Graphics g, SpriteView h, int frame, int ax, int ay, int aflags, int pal, int x, int y, int flip, int sx, int sy) {
        if (g.getPortAlpha() == 255 || h.frameModuleCount(frame) <= 1) {
            return false;
        }
        int count = h.frameModuleCount(frame);
        for (int i = 0; i < count; i++) {
            Unit u = moduleUnit(g, frame, i, ax, ay, aflags, pal);
            if (u.image == null) {
                continue;
            }
            if (sx != 0 || sy != 0) {
                Unit m = new Unit();
                m.image = u.image;
                m.x = u.x + sx;
                m.y = u.y + sy;
                m.w = u.w;
                m.h = u.h;
                m.hires = u.hires;
                u = m;
            }
            draw(g, u, x, y, flip);
        }
        return true;
    }

    /** As {@link #unit}, for module {@code index} of {@code frame} alone (cached apart). */
    private synchronized Unit moduleUnit(Graphics g, int frame, int index, int ax, int ay, int aflags, int palette) {
        int[] eff = HdArt.effectiveScale(g, num, den);
        String key = frame + "/" + index + "/" + eff[0] + "/" + eff[1] + "/" + eff[2] + "/" + ax + "/" + ay + "/" + aflags + "/" + palette;
        Unit u = moduleCache.get(key);
        if (u == null) {
            u = new Unit();
            u.hires = eff[2] != 0;
            SpriteView h = hd();
            int[] box = h.frameModuleBounds(frame, index, ax, ay, aflags);
            if (box != null && box[2] > box[0] && box[3] > box[1]) {
                HdArt.renderingTurnedExact = turnedExact;
                int[] px;
                try {
                    px = h.renderFrameModule(frame, index, palette, ax, ay, aflags, box);
                } finally {
                    HdArt.renderingTurnedExact = false;
                }
                if (px != null) {
                    Resample.Out o = Resample.scale(px, box[2] - box[0], box[3] - box[1], box[0], box[1], eff[0], eff[1]);
                    if (o.w > 0 && o.h > 0) {
                        u.image = Image.createRGBImage(o.argb, o.w, o.h, true);
                        u.x = o.x;
                        u.y = o.y;
                        u.w = o.w;
                        u.h = o.h;
                    }
                }
            }
            moduleCache.put(key, u);
        }
        return u;
    }

    private final Map<String, Unit> moduleCache = new java.util.HashMap<String, Unit>();

    /** Draws Classic frame {@code frame} at (x, y) with the Mobile Java art, or returns false. */
    public boolean paintFrame(Graphics g, SpriteView classic, int frame, int x, int y, int flip, int palette) {
        if ((flip & 4) != 0 || hd() == null) {
            return false;
        }
        int f = mapFrame(classic, frame);
        if (f < 0) {
            return false;
        }
        Unit u = unit(g, f, 0, 0, 0, mapPalette(palette));
        if (u.image == null) {
            return false;
        }
        if (alignFrames != 0) {
            u = aligned(g, u, alignFrames, classicFrameBox(classic, frame, palette));
        }
        draw(g, u, x + ((flip & 1) != 0 ? -dx : dx), y + ((flip & 2) != 0 ? -dy : dy), flip);
        return true;
    }

    /**
     * One v1.2.5 frame (with its animation-frame offset and flips), at the size it is drawn: its own
     * pixel size, or nearest-neighbour scaled (never smoothed). x, y, w, h are in the pixels it is
     * drawn in: device pixels on a 5/4 screen ({@code hires}), game pixels otherwise.
     */
    static final class Unit {
        Image image;
        int x, y, w, h;
        boolean hires;
        /** The opaque pixels' box (x0, y0, x1, y1) in the same pixels as x, y; null: use x, y, w, h. */
        int[] opaque;
    }

    /** Box (x0, y0, x1, y1) of the opaque pixels of {@code px} ({@code w} wide), offset by (ox, oy); null if none. */
    static int[] opaqueBox(int[] px, int w, int h, int ox, int oy) {
        int x0 = w, y0 = h, x1 = -1, y1 = -1;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((px[y * w + x] >>> 24) >= 128) {
                    if (x < x0) x0 = x;
                    if (x > x1) x1 = x;
                    if (y < y0) y0 = y;
                    if (y > y1) y1 = y;
                }
            }
        }
        return x1 < 0 ? null : new int[] {ox + x0, oy + y0, ox + x1 + 1, oy + y1 + 1};
    }

    /** Opaque box of Classic animation frame (anim, aframe) in game pixels (cached), or its module box. */
    private synchronized int[] classicBox(SpriteView classic, int anim, int aframe, int palette) {
        Integer key = (anim << 12 | aframe) << 4 | (palette & 15);
        int[] b = classicOpaque.get(key);
        if (b == null && !classicOpaque.containsKey(key)) {
            int cf = classic.aframeFrame(anim, aframe);
            int ax = classic.aframeX(anim, aframe), ay = classic.aframeY(anim, aframe), af = classic.aframeFlags(anim, aframe) & 7;
            b = opaqueOf(classic, cf, ax, ay, af, palette);
            classicOpaque.put(key, b);
        }
        return b;
    }

    /** Opaque box of Classic plain frame {@code frame} (cached). */
    private synchronized int[] classicFrameBox(SpriteView classic, int frame, int palette) {
        Integer key = -1 - ((frame << 4) | (palette & 15));
        int[] b = classicOpaque.get(key);
        if (b == null && !classicOpaque.containsKey(key)) {
            b = opaqueOf(classic, frame, 0, 0, 0, palette);
            classicOpaque.put(key, b);
        }
        return b;
    }

    private static int[] opaqueOf(SpriteView v, int frame, int ax, int ay, int flags, int palette) {
        int[] mb = v.frameBounds(frame, ax, ay, flags);
        if (mb == null || mb[2] <= mb[0] || mb[3] <= mb[1]) {
            return mb;
        }
        try {
            int[] px = v.renderFrame(frame, palette, ax, ay, flags, mb);
            int[] ob = opaqueBox(px, mb[2] - mb[0], mb[3] - mb[1], mb[0], mb[1]);
            return ob != null ? ob : mb; // pixels not available (freed module data): the module box
        } catch (RuntimeException e) {
            return mb;
        }
    }

    private synchronized Unit unit(Graphics g, int frame, int ax, int ay, int aflags, int palette) {
        int[] eff = HdArt.effectiveScale(g, num, den);
        long key = ((long) frame << 40) | ((long) (eff[0] & 0xFF) << 32) | ((long) (eff[1] & 0xFF) << 24)
                | ((long) (eff[2] & 1) << 23) | ((long) (ax & 0xFF) << 15) | ((long) (ay & 0xFF) << 7) | (aflags << 4) | (palette & 15);
        Unit u = cache.get(key);
        if (u == null) {
            u = new Unit();
            u.hires = eff[2] != 0;
            SpriteView h = hd();
            int[] box = h.frameBounds(frame, ax, ay, aflags);
            if (box != null && box[2] > box[0] && box[3] > box[1]) {
                HdArt.renderingTurnedExact = turnedExact;
                int[] px;
                try {
                    px = h.renderFrame(frame, palette, ax, ay, aflags, box);
                } finally {
                    HdArt.renderingTurnedExact = false;
                }
                Resample.Out o = Resample.scale(px, box[2] - box[0], box[3] - box[1], box[0], box[1], eff[0], eff[1]);
                if (o.w > 0 && o.h > 0) {
                    u.image = Image.createRGBImage(o.argb, o.w, o.h, true);
                    u.x = o.x;
                    u.y = o.y;
                    u.w = o.w;
                    u.h = o.h;
                    u.opaque = opaqueBox(o.argb, o.w, o.h, o.x, o.y);
                }
            }
            cache.put(key, u);
        }
        return u;
    }

    /** {@code u} moved so that its {@code rule} edges meet those of Classic box {@code cb} (game pixels). */
    static Unit aligned(Graphics g, Unit u, int rule, int[] cb) {
        if (cb == null || cb[2] <= cb[0]) {
            return u;
        }
        int rn = u.hires ? g.renderScaleNum() : 1, rd = u.hires ? g.renderScaleDen() : 1;
        int x0 = Resample.floorDiv(cb[0] * rn, rd), x1 = Resample.floorDiv(cb[2] * rn, rd);
        int y0 = Resample.floorDiv(cb[1] * rn, rd), y1 = Resample.floorDiv(cb[3] * rn, rd);
        // the v1.2.5 frame's opaque pixels against the Classic frame's opaque pixels
        int ux0 = u.opaque != null ? u.opaque[0] : u.x, uy0 = u.opaque != null ? u.opaque[1] : u.y;
        int uw = u.opaque != null ? u.opaque[2] - u.opaque[0] : u.w, uh = u.opaque != null ? u.opaque[3] - u.opaque[1] : u.h;
        int mx = 0, my = 0;
        if ((rule & ALIGN_LEFT) != 0) {
            mx = x0 - ux0;
        } else if ((rule & ALIGN_RIGHT) != 0) {
            mx = x1 - (ux0 + uw);
        } else if ((rule & ALIGN_HCENTER) != 0) {
            mx = Resample.floorDiv(x0 + x1 - 2 * ux0 - uw, 2);
        }
        if ((rule & ALIGN_TOP) != 0) {
            my = y0 - uy0;
        } else if ((rule & ALIGN_BOTTOM) != 0) {
            my = y1 - (uy0 + uh);
        } else if ((rule & ALIGN_VCENTER) != 0) {
            my = Resample.floorDiv(y0 + y1 - 2 * uy0 - uh, 2);
        }
        if (mx == 0 && my == 0) {
            return u;
        }
        Unit m = new Unit();
        m.image = u.image;
        m.x = u.x + mx;
        m.y = u.y + my;
        m.w = u.w;
        m.h = u.h;
        m.hires = u.hires;
        m.opaque = u.opaque == null ? null : new int[] {u.opaque[0] + mx, u.opaque[1] + my, u.opaque[2] + mx, u.opaque[3] + my};
        return m;
    }

    private static void draw(Graphics g, Unit u, int x, int y, int flip) {
        if (u.image == null) {
            return;
        }
        int t, ox, oy;
        switch (flip & 3) {
            case 1: t = 2; ox = -u.x - u.w; oy = u.y; break;          // TRANS_MIRROR
            case 2: t = 1; ox = u.x; oy = -u.y - u.h; break;          // TRANS_MIRROR_ROT180
            case 3: t = 3; ox = -u.x - u.w; oy = -u.y - u.h; break;   // TRANS_ROT180
            default: t = 0; ox = u.x; oy = u.y; break;
        }
        // on a 5/4 screen the offsets are device pixels from game position (x, y)
        g.drawNative(u.image, x, y, ox, oy, t);
    }

    /** Drops the scaled images (after the art setting or the jar changes). */
    public synchronized void clear() {
        cache.clear();
        moduleCache.clear();
        hd = null;
        hdFailed = false;
    }

    @Override
    public String toString() {
        return "v1.2.5 " + hdPack + "/" + hdEntry + " x" + num + "/" + den + (note != null ? " (" + note + ")" : "");
    }
}
