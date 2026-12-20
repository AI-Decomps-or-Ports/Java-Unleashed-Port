package unleashed.advance.game;

import java.util.HashMap;
import java.util.Map;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.rms.RecordStore;
import unleashed.advance.stage.OriginalSprite;

/**
 * The Extras "ghost run" for Advance stages in Time Attack: Sonic's feet, animation, frame and
 * facing at every update of the best Advance run, kept in the record store {@code xaghost<level>}
 * (its own store: the Classic ghost, {@code xghost<level>}, records the Classic engine, whose
 * positions and frames differ). Drawn like the Classic ghost: a pale see-through Sonic with a thin
 * dark edge, keyed by the stage clock (updates since the start, so a respawn rewinds it).
 */
final class AdvanceGhost {
    static final int MAX = 60 * 60 * 15; // 15 minutes of updates
    private static final int VERSION = 1;
    private static final int GHOST_COLOR = 0xE8F8FF, EDGE_COLOR = 0x10205A, ALPHA = 0x90;

    private final int level;
    private short[] recX = new short[1024], recY = new short[1024], recAnim = new short[1024];
    private byte[] recFrame = new byte[1024], recFlags = new byte[1024];
    private int recCount;
    private short[] gX, gY, gAnim;
    private byte[] gFrame, gFlags;
    private int gCount, gTimeFrames;
    private final Map<Integer, Image> cache = new HashMap<Integer, Image>();
    private final int[] bounds = new int[4];

    AdvanceGhost(int level) {
        this.level = level;
        load();
    }

    static String storeName(int level) {
        return "xaghost" + level;
    }

    /** Has a ghost to race. */
    boolean loaded() {
        return gCount > 1;
    }

    /** The recorded update {@code frame} of the clock (frames since the start). */
    void record(int frame, int x, int y, int anim, int aframe, boolean left, boolean hidden) {
        if (frame < 0 || frame >= MAX) return;
        if (frame < recCount) recCount = frame; // the clock went back (respawn at a checkpoint)
        while (recCount < frame) { // the clock jumped: hold the last pose
            if (recCount == 0) break;
            put(recCount, recX[recCount - 1], recY[recCount - 1], recAnim[recCount - 1], recFrame[recCount - 1], recFlags[recCount - 1]);
        }
        put(frame, (short) x, (short) y, (short) anim, (byte) aframe, (byte) ((left ? 1 : 0) | (hidden ? 2 : 0)));
    }

    private void put(int i, short x, short y, short anim, byte frame, byte flags) {
        if (i >= recX.length) {
            int n = recX.length * 2;
            recX = java.util.Arrays.copyOf(recX, n);
            recY = java.util.Arrays.copyOf(recY, n);
            recAnim = java.util.Arrays.copyOf(recAnim, n);
            recFrame = java.util.Arrays.copyOf(recFrame, n);
            recFlags = java.util.Arrays.copyOf(recFlags, n);
        }
        recX[i] = x; recY[i] = y; recAnim[i] = anim; recFrame[i] = frame; recFlags[i] = flags;
        recCount = i + 1;
    }

    /** The run reached the goal at {@code timeFrames}: keep it when it beats the ghost (or there is none). */
    boolean finished(int timeFrames) {
        if (recCount < 2 || (gCount > 1 && timeFrames >= gTimeFrames)) return false;
        save(timeFrames);
        load();
        return true;
    }

    private void save(int timeFrames) {
        int n = recCount;
        byte[] d = new byte[12 + n * 8];
        int p = 0;
        p = putInt(d, p, VERSION);
        p = putInt(d, p, timeFrames);
        p = putInt(d, p, n);
        for (int i = 0; i < n; i++) {
            p = putShort(d, p, recX[i]);
            p = putShort(d, p, recY[i]);
            p = putShort(d, p, recAnim[i]);
            d[p++] = recFrame[i];
            d[p++] = recFlags[i];
        }
        RecordStore s = null;
        try {
            s = RecordStore.openRecordStore(storeName(level), true);
            if (s.getNumRecords() > 0) s.setRecord(1, d, 0, d.length);
            else s.addRecord(d, 0, d.length);
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            close(s);
        }
    }

    private void load() {
        gCount = 0;
        RecordStore s = null;
        try {
            s = RecordStore.openRecordStore(storeName(level), false);
            if (s.getNumRecords() == 0) return;
            byte[] d = s.getRecord(1);
            if (d == null || d.length < 12 || getInt(d, 0) != VERSION) return;
            int n = getInt(d, 8);
            if (n <= 1 || n > MAX || d.length < 12 + n * 8) return;
            gX = new short[n]; gY = new short[n]; gAnim = new short[n]; gFrame = new byte[n]; gFlags = new byte[n];
            for (int i = 0, p = 12; i < n; i++, p += 8) {
                gX[i] = (short) getShort(d, p);
                gY[i] = (short) getShort(d, p + 2);
                gAnim[i] = (short) getShort(d, p + 4);
                gFrame[i] = d[p + 6];
                gFlags[i] = d[p + 7];
            }
            gTimeFrames = getInt(d, 4);
            gCount = n;
        } catch (Exception e) {
            gCount = 0; // no ghost yet, or a damaged one
        } finally {
            close(s);
        }
    }

    /** Draws the ghost at clock update {@code frame} (alpha/256 of the way from the one before). */
    void draw(Graphics g, OriginalSprite sprite, int frame, int alpha, int camX, int camY) {
        if (gCount < 2 || frame < 0 || sprite == null) return;
        if (frame >= gCount) {
            if (frame - gCount > 60) return; // finished a second ago
            frame = gCount - 1;
        }
        if ((gFlags[frame] & 2) != 0) return;
        int x = gX[frame], y = gY[frame];
        if (frame > 0 && Math.abs(gX[frame - 1] - x) < 64 && Math.abs(gY[frame - 1] - y) < 64) {
            x = gX[frame - 1] + ((x - gX[frame - 1]) * alpha >> 8);
            y = gY[frame - 1] + ((y - gY[frame - 1]) * alpha >> 8);
        }
        int anim = gAnim[frame], af = gFrame[frame] & 255, flip = gFlags[frame] & 1;
        if (anim < 0 || anim >= sprite.animCount() || af >= sprite.aframeCount(anim)) return;
        sprite.aframeBounds(anim, af, flip, bounds);
        if (bounds[2] < bounds[0]) return;
        Image img = silhouette(sprite, anim, af, flip);
        if (img != null) g.drawImage(img, x - camX + bounds[0] - 1, y - camY + bounds[1] - 1, Graphics.TOP | Graphics.LEFT);
    }

    private Image silhouette(OriginalSprite sprite, int anim, int af, int flip) {
        Integer key = (anim << 9) | (af << 1) | flip;
        Image img = cache.get(key);
        if (img != null || cache.containsKey(key)) return img;
        int w = bounds[2] - bounds[0] + 3, h = bounds[3] - bounds[1] + 3;
        // the frame over two key colours gives its shape
        boolean[] solid = new boolean[w * h];
        int[] a = render(sprite, anim, af, flip, w, h, 0xFF00FF), b = render(sprite, anim, af, flip, w, h, 0x00FF00);
        for (int i = 0; i < w * h; i++) solid[i] = a[i] != (0xFF000000 | 0xFF00FF) || b[i] != (0xFF000000 | 0x00FF00);
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (solid[i]) {
                    boolean edge = x == 0 || y == 0 || x == w - 1 || y == h - 1
                            || !solid[i - 1] || !solid[i + 1] || !solid[i - w] || !solid[i + w];
                    out[i] = edge ? (0xC0 << 24) | EDGE_COLOR : (ALPHA << 24) | GHOST_COLOR;
                }
            }
        }
        img = Image.createRGBImage(out, w, h, true);
        cache.put(key, img);
        return img;
    }

    private int[] render(OriginalSprite sprite, int anim, int af, int flip, int w, int h, int key) {
        Image img = Image.createImage(w, h);
        Graphics g = img.getGraphics();
        g.setColor(key);
        g.fillRect(0, 0, w, h);
        sprite.paintAFrame(g, anim, af, 1 - bounds[0], 1 - bounds[1], flip);
        int[] px = new int[w * h];
        img.getRGB(px, 0, w, 0, 0, w, h);
        return px;
    }

    private static void close(RecordStore s) {
        if (s == null) return;
        try {
            s.closeRecordStore();
        } catch (Exception e) {
            // already closed
        }
    }

    private static int putInt(byte[] d, int p, int v) {
        d[p] = (byte) (v >> 24); d[p + 1] = (byte) (v >> 16); d[p + 2] = (byte) (v >> 8); d[p + 3] = (byte) v;
        return p + 4;
    }

    private static int putShort(byte[] d, int p, int v) {
        d[p] = (byte) (v >> 8); d[p + 1] = (byte) v;
        return p + 2;
    }

    private static int getInt(byte[] d, int p) {
        return (d[p] & 255) << 24 | (d[p + 1] & 255) << 16 | (d[p + 2] & 255) << 8 | (d[p + 3] & 255);
    }

    private static int getShort(byte[] d, int p) {
        return (short) ((d[p] & 255) << 8 | (d[p + 1] & 255));
    }
}
