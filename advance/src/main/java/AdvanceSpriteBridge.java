import javax.microedition.lcdui.Graphics;
import unleashed.advance.stage.OriginalSprite;

/**
 * Bridge from the Advance code (named packages) to the decomp's Sprite class (unnamed package,
 * package-private methods). Only calls existing Sprite methods; the game sources are unchanged.
 * Found by name from {@link OriginalSprite#load}.
 */
public final class AdvanceSpriteBridge implements OriginalSprite.Factory {
    private static final int TILE_SIZE = 16;
    private static final int FLIP_X = 1;
    private static final int FLIP_Y = 2;

    public AdvanceSpriteBridge() {}

    @Override
    public OriginalSprite load(byte[] data, int paletteMask) {
        final Sprite s = new Sprite();
        s.load(data, 0);
        for (int palette = 0; paletteMask >> palette != 0; palette++) {
            if ((paletteMask >> palette & 1) != 0) {
                s.buildImageCache(palette, 0, -1, -1);
            }
        }
        return new Wrapped(s);
    }

    private static final class Wrapped implements OriginalSprite {
        private final Sprite s;

        Wrapped(Sprite s) {
            this.s = s;
        }

        @Override public int frameCount() { return s.getFrameCount(); }
        @Override public int aframeCount(int anim) { return s.getAFrameCount(anim); }
        @Override public void setPalette(int palette) { s.setPalette(palette); }

        @Override
        public void paintTile(Graphics g, int tile, int x, int y, int flip) {
            if (s.getFrameCount() == 0) {
                s.paintModule(g, tile, x, y, flip);
            } else {
                if ((flip & FLIP_X) != 0) {
                    x += TILE_SIZE;
                }
                if ((flip & FLIP_Y) != 0) {
                    y += TILE_SIZE;
                }
                s.paintFrame(g, tile, x, y, flip);
            }
        }

        @Override
        public void paintFrame(Graphics g, int frame, int x, int y, int flip) {
            s.paintFrame(g, frame, x, y, flip);
        }

        @Override
        public void paintAFrame(Graphics g, int anim, int aframe, int x, int y, int flip) {
            s.paintAFrame(g, anim, aframe, x, y, flip, 0, 0);
        }

        @Override
        public int animCount() {
            // Sprite keeps the count private; probe the animations until one fails
            int n = 0;
            try {
                while (n < 1024) {
                    s.getAFrameCount(n);
                    n++;
                }
            } catch (RuntimeException e) {
                // past the last animation
            }
            return n;
        }

        @Override
        public void aframeBounds(int anim, int aframe, int flip, int[] out4) {
            s.getAFrameBounds(out4, anim, aframe, 0, 0, flip);
        }

        @Override
        public int aframeRectCount(int anim, int aframe) {
            return s.getFrameRectCount(s.getAFrameFrame(anim, aframe));
        }

        @Override
        public void aframeRect(int anim, int aframe, int rect, int flip, int[] out4) {
            s.getAFrameRect(anim, aframe, rect, out4, flip);
        }
    }
}
