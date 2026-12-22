import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.hdart.HdArt;
import unleashed.hdart.SpriteView;

/**
 * PORT (ART: MOBILE JAVA): bridge from the art switch (unleashed.hdart, named package) to the
 * decomp's Sprite class (unnamed package). v1.2.5 sprites use the same file format, so they are
 * decoded and drawn by the game's own Sprite code; this class only exposes what the mapping and the
 * extractor need. Registers itself with HdArt when loaded.
 */
public final class HdArtBridge implements HdArt.Factory {
    static {
        HdArt.setFactory(new HdArtBridge());
    }

    private HdArtBridge() {}

    /** Makes sure the bridge is registered (called from Sprite.load). */
    static void touch() {}

    @Override
    public SpriteView load(byte[] payload) {
        Sprite s = new Sprite();
        s.hdLoading = true;
        s.load(payload, 0);
        s.hdLoading = false;
        if (s.hdModuleCount() <= 0) {
            return null;
        }
        return new View(s);
    }

    @Override
    public unleashed.hdart.HdFont loadFont(byte[] payload, short[] charMap) {
        Sprite s = new Sprite();
        s.hdLoading = true;
        s.load(payload, 0);
        s.hdLoading = false;
        if (s.hdModuleCount() <= 0 || charMap == null || charMap.length < 3) {
            return null;
        }
        s.setCharMap(charMap);
        final Sprite font = s;
        final View view = new View(s);
        return new unleashed.hdart.HdFont() {
            @Override public SpriteView view() { return view; }
            @Override public int charFrame(int ch) { return font.hdCharFrame(ch); }
            @Override public int advance(int frame) { return font.hdCharAdvance(frame); }
            @Override public int spaceWidth() { return font.hdSpaceWidth(); }
        };
    }

    /** HUD = MOBILE: true while the 240x320 HUD replaces the Classic one (Game.drawLevelAndHud). */
    static boolean mobileHud() {
        return unleashed.hdart.MobileHud.active();
    }

    /** A view of a Classic sprite (for the mapping's counts and timing). */
    static SpriteView view(Sprite s) {
        return new View(s);
    }

    static final class View implements SpriteView {
        final Sprite s;

        View(Sprite s) {
            this.s = s;
        }

        @Override public int moduleCount() { return s.hdModuleCount(); }
        @Override public int frameCount() { return s.getFrameCount(); }
        @Override public int animCount() { return s.hdAnimCount(); }
        @Override public int aframeCount(int anim) { return anim < s.hdAnimCount() ? s.getAFrameCount(anim) : 0; }
        @Override public int aframeTime(int anim, int aframe) { return s.getAFrameTime(anim, aframe); }
        @Override public int aframeFrame(int anim, int aframe) { return s.getAFrameFrame(anim, aframe); }
        @Override public int aframeX(int anim, int aframe) { return s.hdAFrameX(anim, aframe); }
        @Override public int aframeY(int anim, int aframe) { return s.hdAFrameY(anim, aframe); }
        @Override public int aframeFlags(int anim, int aframe) { return s.hdAFrameFlags(anim, aframe); }
        @Override public int paletteCount() { return s.hdPaletteCount(); }
        @Override public int frameRectCount(int frame) { return s.getFrameRectCount(frame); }

        @Override
        public int[] frameBounds(int frame, int dx, int dy, int flipFlags) {
            int[] b = s.hdFrameBounds(frame, dx, dy, flipFlags);
            if (b == null) {
                return null;
            }
            // Measuring ignores rotation; leave room for it
            int pad = (flipFlags & 4) != 0 || s.hdHasRotatedModules(frame) ? Math.max(b[Entity.BOX_RIGHT] - b[Entity.BOX_LEFT], b[Entity.BOX_BOTTOM] - b[Entity.BOX_TOP]) : 0;
            return new int[] {b[Entity.BOX_LEFT] - pad, b[Entity.BOX_TOP] - pad, b[Entity.BOX_RIGHT] + pad, b[Entity.BOX_BOTTOM] + pad};
        }

        @Override
        public synchronized int[] renderFrame(int frame, int palette, int dx, int dy, int flipFlags, int[] box) {
            int w = box[Entity.BOX_RIGHT] - box[Entity.BOX_LEFT], h = box[Entity.BOX_BOTTOM] - box[Entity.BOX_TOP];
            // Drawn on black and on white: the difference gives each pixel's alpha exactly
            int[] black = paint(frame, palette, dx - box[Entity.BOX_LEFT], dy - box[Entity.BOX_TOP], flipFlags, w, h, 0xFF000000);
            int[] white = paint(frame, palette, dx - box[Entity.BOX_LEFT], dy - box[Entity.BOX_TOP], flipFlags, w, h, 0xFFFFFFFF);
            int[] out = new int[w * h];
            for (int i = 0; i < out.length; i++) {
                int b = black[i], wt = white[i];
                if (b == wt) {
                    out[i] = b | 0xFF000000;
                    continue;
                }
                int a = 255 - Math.min(255, Math.max(((wt >> 16 & 255) - (b >> 16 & 255)),
                        Math.max((wt >> 8 & 255) - (b >> 8 & 255), (wt & 255) - (b & 255))));
                if (a <= 0) {
                    out[i] = 0;
                } else {
                    int r = Math.min(255, (b >> 16 & 255) * 255 / a);
                    int g = Math.min(255, (b >> 8 & 255) * 255 / a);
                    int bl = Math.min(255, (b & 255) * 255 / a);
                    out[i] = a << 24 | r << 16 | g << 8 | bl;
                }
            }
            return out;
        }

        @Override
        public int frameModuleCount(int frame) {
            return s.hdFrameModuleCount(frame);
        }

        @Override
        public int[] frameModuleBounds(int frame, int index, int dx, int dy, int flipFlags) {
            return s.hdFrameModuleBounds(frame, index, dx, dy, flipFlags);
        }

        @Override
        public synchronized int[] renderFrameModule(int frame, int index, int palette, int dx, int dy, int flipFlags, int[] box) {
            module = index;
            try {
                return renderFrame(frame, palette, dx, dy, flipFlags, box);
            } finally {
                module = -1;
            }
        }

        /** While {@link #renderFrameModule} runs: the one module of the frame painted. */
        private int module = -1;

        private int[] paint(int frame, int palette, int x, int y, int flipFlags, int w, int h, int bg) {
            Image img = Image.createImage(w, h);
            Graphics g = img.getGraphics();
            g.setColor(bg & 0xFFFFFF);
            g.fillRect(0, 0, w, h);
            if (module >= 0) {
                s.hdPaintFrameModule(g, frame, module, x, y, flipFlags, palette);
                int[] px = new int[w * h];
                img.getRGB(px, 0, w, 0, 0, w, h);
                return px;
            }
            s.hdPaintFrame(g, frame, x, y, flipFlags, palette);
            int[] px = new int[w * h];
            img.getRGB(px, 0, w, 0, 0, w, h);
            return px;
        }
    }
}
