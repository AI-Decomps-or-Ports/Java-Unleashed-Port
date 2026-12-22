package unleashed.hdart;

import java.util.HashMap;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * The ART setting: JAVA CLASSIC (the v1.2.9 art the game ships with) or MOBILE JAVA (the art of the
 * player's own 240x320 jar, v1.2.5). Game logic, levels, timing and hitboxes always stay v1.2.9's;
 * only drawing switches, sprite by sprite, through the {@link Binding} the area tables give.
 *
 * <p>Sprites are recognised by their payload (CRC32 and length, see {@link ClassicIds}), so every
 * loader (Classic, Advance) gets the same art without knowing about this class.
 */
public final class HdArt {
    private HdArt() {}

    /** Loads v1.2.5 sprite payloads with the game's own Sprite class (HdArtBridge, unnamed package). */
    public interface Factory {
        SpriteView load(byte[] payload);

        /** A v1.2.5 font with its character map (a pack-2 short array), or null. */
        default HdFont loadFont(byte[] payload, short[] charMap) {
            return null;
        }
    }

    private static volatile boolean mobile;

    /**
     * How the 240x320 art meets the v1.2.9 world (owner rule: never blurred).
     * HIRES: the screen is drawn at 5/4 (Graphics render scale), so the art is drawn at its own pixel
     * size and the Classic art nearest-neighbour at 5/4 (default). BIG: plain screen, the art at its
     * own pixel size, 25% bigger than the Classic world (hitboxes unchanged). NEAREST: plain screen,
     * the art scaled 4/5 nearest-neighbour. Screen art made for 240 px (title, menus) is always
     * nearest-neighbour to its Classic size.
     */
    public static final int HIRES = 1, BIG = 2, NEAREST = 3;

    /**
     * PORT (stages125, docs/STAGES125.md): true while a binding made with {@link Binding#turnedExact()} renders
     * (a 240x320 stage's own sprites): Sprite then builds a module turned a quarter from a picture of the
     * module's own size, as the 240x320 build does (the game built it at the turned size: its rows scrambled).
     */
    public static boolean renderingTurnedExact;
    private static volatile int drawMode = HIRES;

    public static void setDrawMode(int mode) {
        drawMode = mode;
    }

    public static int drawMode() {
        return drawMode;
    }

    /**
     * The scale {n, d, hires} for art bound at {@code num/den} (v1.2.5 pixels to game pixels) drawn
     * with {@code g}: hires = 1 when {@code g} is a 5/4 screen (n/d then goes to device pixels).
     */
    public static int[] effectiveScale(javax.microedition.lcdui.Graphics g, int num, int den) {
        int rn = g == null ? 1 : g.renderScaleNum(), rd = g == null ? 1 : g.renderScaleDen();
        int n, d;
        if (rn != rd) {
            n = num * rn;
            d = den * rd;
        } else if (drawMode == BIG && num * 5 == den * 4) {
            n = 1;
            d = 1;
        } else {
            n = num;
            d = den;
        }
        int k = Resample.gcd(n, d);
        return new int[] {n / k, d / k, rn != rd ? 1 : 0};
    }
    private static volatile HdPacks packs;
    private static volatile Factory factory;
    private static final Map<String, Binding> BINDINGS = new HashMap<String, Binding>();
    private static final Map<String, SpriteView> HD = new HashMap<String, SpriteView>();
    private static final java.util.List<Binding> EXTRA = new java.util.ArrayList<Binding>();
    private static final AreaMap[] AREAS = {new MapCharacters(), new MapObjects(), new MapUi()};

    // ---- the animation clock for MOBILE JAVA's own-clock animations ----
    private static long artMs, lastWall = -1;
    private static volatile boolean inLevel;

    /** A level starts: its animations run on level time (see {@link #animClockMs}). */
    public static void enterLevel() {
        inLevel = true;
        lastWall = -1;
    }

    /** The level is left: animations go back to the wall clock (menus, title). */
    public static void leaveLevel() {
        inLevel = false;
    }

    /** One level update ran: level time moves on by the time since the last one (at most 125 ms). */
    public static void levelUpdate() {
        long now = unleashed.port.Clock.millis();
        if (lastWall >= 0) {
            artMs += Math.max(0, Math.min(125, now - lastWall));
        }
        lastWall = now;
    }

    /**
     * Time for own-clock animations: level time while a level is on (it stops with the game: pause,
     * dialogs that hold the level), the wall clock elsewhere.
     */
    public static long animClockMs() {
        return inLevel ? artMs : unleashed.port.Clock.millis();
    }

    /** Sets the art: true = MOBILE JAVA, false = JAVA CLASSIC. */
    public static void setMobile(boolean on) {
        mobile = on;
    }

    /** The setting as chosen (it only takes effect if a 240x320 jar is installed). */
    public static boolean mobileChosen() {
        return mobile;
    }

    /** Installs the player's 240x320 jar (null removes it). */
    public static synchronized void install(HdPacks p) {
        packs = p;
        HD.clear();
        MapObjects.clearBackgrounds();
        for (Binding b : EXTRA) {
            b.clear();
        }
        for (Binding b : BINDINGS.values()) {
            if (b != null) {
                b.clear();
            }
        }
    }

    public static HdPacks packs() {
        return packs;
    }

    /** True while MOBILE JAVA art is drawn (setting on and a 240x320 jar installed). */
    /** Registers a binding an area keeps itself (not tied to a Classic sprite), so a new jar resets it. */
    static synchronized Binding keep(Binding b) {
        EXTRA.add(b);
        return b;
    }

    public static boolean active() {
        return mobile && packs != null;
    }

    /**
     * True when the screen should be drawn at 5/4 (Graphics render scale) so that the 240x320 art
     * keeps its own pixels: MOBILE JAVA art, or the MOBILE HUD where the platform can't draw it as a
     * layer of its own (DisplayAccess.setHudLayerSupported; docs/ART.md "HUD layer": the CLASSIC art
     * then keeps the plain screen), a 240x320 jar, and HIRES.
     */
    public static boolean hiresScreen() {
        boolean hudNeedsIt = MobileHud.mobileChosen() && !javax.microedition.lcdui.DisplayAccess.hudLayerSupported();
        return (mobile || hudNeedsIt) && packs != null && drawMode == HIRES;
    }

    public static void setFactory(Factory f) {
        factory = f;
    }

    private static Factory factory() {
        Factory f = factory;
        if (f == null) {
            try {
                Class.forName("HdArtBridge"); // registers itself
            } catch (ClassNotFoundException e) {
                return null;
            }
            f = factory;
        }
        return f;
    }

    /** Decodes a v1.2.5 font sprite with its character map, or null. */
    static HdFont decodeFont(byte[] payload, short[] charMap) {
        Factory f = factory();
        return f == null ? null : f.loadFont(payload, charMap);
    }

    /** Decodes any sprite payload with the game's Sprite class (tools: the v1.2.9 side of a comparison). */
    public static SpriteView decode(byte[] payload) {
        Factory f = factory();
        return f == null ? null : f.load(payload);
    }

    /** Decoded v1.2.5 sprite {@code entry} of pack {@code pack}, or null. */
    public static synchronized SpriteView hdSprite(String pack, int entry) {
        String key = pack + "/" + entry;
        if (HD.containsKey(key)) {
            return HD.get(key);
        }
        SpriteView v = null;
        HdPacks p = packs;
        Factory f = factory();
        if (p != null && f != null) {
            try {
                byte[] data = p.entry(pack, entry);
                if (data.length > 6 && (data[0] & 0xFF) == 0xDF && data[1] == 0x05) {
                    v = f.load(data);
                }
            } catch (Exception e) {
                v = null;
            }
        }
        HD.put(key, v);
        return v;
    }

    /**
     * The binding for the Classic sprite whose payload is {@code data}, or null (Classic art only).
     * Called by Sprite.load for every sprite; cheap when no 240x320 jar is installed.
     */
    public static Binding bindClassic(byte[] data) {
        if (data == null || packs == null) {
            return null;
        }
        String id = classicId(data);
        if (id == null) {
            return null;
        }
        int slash = id.indexOf('/');
        return binding(id.substring(0, slash), Integer.parseInt(id.substring(slash + 1)));
    }

    /** "pack/entry" of a v1.2.9 sprite payload, or null if it isn't one of the jar's sprites. */
    public static String classicId(byte[] data) {
        CRC32 crc = new CRC32();
        crc.update(data, 0, data.length);
        return ClassicIds.find((int) crc.getValue(), data.length);
    }

    /**
     * Mobile Java only: draws the 240x320 build's boost aura for Sonic's animation {@code sonicAnim}
     * (Classic numbering) at his position, {@code tick} picking the flicker frame. Returns false when
     * nothing was drawn (Classic art, or no aura for that animation): then draw the Classic boost
     * effect. See {@link MapCharacters#paintBoostAura}.
     */
    public static boolean boostAura(javax.microedition.lcdui.Graphics g, int sonicAnim, int tick, int x, int y, int flip) {
        return active() && MapCharacters.paintBoostAura(g, sonicAnim, tick, x, y, flip);
    }

    /**
     * Mobile Java, 240x320 stages: the number of frames of the 240x320 build's protection sparkle animation for
     * Sonic's animation {@code sonicAnim} (its sprite 7/40 has one per Sonic animation), 0 if none.
     */
    public static int sparkleFrames(int sonicAnim) {
        return active() ? MapCharacters.sparkleFrames(sonicAnim) : 0;
    }

    /** Mobile Java, 240x320 stages: draws frame {@code aframe} of that sparkle animation at (x, y); false if nothing was drawn. */
    public static boolean sparkle(javax.microedition.lcdui.Graphics g, int sonicAnim, int aframe, int x, int y, int flip) {
        return active() && MapCharacters.paintSparkle(g, sonicAnim, aframe, x, y, flip);
    }

    /** The binding for Classic sprite (pack, entry), or null. */
    public static synchronized Binding binding(String pack, int entry) {
        String key = pack + "/" + entry;
        if (BINDINGS.containsKey(key)) {
            return BINDINGS.get(key);
        }
        Binding b = null;
        for (AreaMap a : AREAS) {
            b = a.bind(pack, entry);
            if (b != null) {
                break;
            }
        }
        BINDINGS.put(key, b);
        return b;
    }
}
