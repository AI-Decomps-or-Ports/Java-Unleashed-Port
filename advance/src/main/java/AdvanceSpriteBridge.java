import javax.microedition.lcdui.Graphics;
import unleashed.advance.stage.OriginalSprite;

/**
 * Bridge from the Advance code (named packages) to the decomp's Sprite class (unnamed package,
 * package-private methods). Only calls existing Sprite methods; the game sources are unchanged.
 * Found by name from {@link OriginalSprite#load}.
 */
public final class AdvanceSpriteBridge implements OriginalSprite.Factory {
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

    @Override
    public OriginalSprite loadFont(byte[] data, byte[] charMapEntry, int paletteMask) {
        Wrapped w = (Wrapped) load(data, paletteMask);
        w.s.setCharMap(readShortArray(charMapEntry));
        return w;
    }

    /** A short[] pack array (GameLib.readArray layout: header byte, u8 or u16 length, values little-endian). */
    static short[] readShortArray(byte[] b) {
        int header = b[0] & 0xFF;
        int sizeCode = header >> 4;
        int pos = 1;
        int length;
        if ((header & 8) != 0) {
            length = (b[pos] & 0xFF) | (b[pos + 1] & 0xFF) << 8;
            pos += 2;
        } else {
            length = b[pos++] & 0xFF;
        }
        if ((header & 7) != 1) {
            throw new IllegalArgumentException("not a short array: type " + (header & 7));
        }
        short[] out = new short[length];
        for (int i = 0; i < length; i++) {
            if (sizeCode == 0) {
                out[i] = b[pos++];
            } else {
                out[i] = (short) ((b[pos] & 0xFF) | (b[pos + 1] & 0xFF) << 8);
                pos += 2;
            }
        }
        return out;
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
                // 16 px in the 176x220 build, 20 px in the 240x320 one
                int size = unleashed.advance.stage.GameVariant.current().tile;
                if ((flip & FLIP_X) != 0) {
                    x += size;
                }
                if ((flip & FLIP_Y) != 0) {
                    y += size;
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
        public int aframeTimeMs(int anim, int aframe) {
            return s.getAFrameTime(anim, aframe) * 40;
        }

        @Override
        public void drawString(Graphics g, String text, int x, int y, int anchor) {
            s.drawString(g, text, x, y, anchor);
        }

        @Override
        public String wrapText(String text, int maxWidth) {
            return s.wrapText(text, maxWidth);
        }

        @Override
        public int lineSpacing() {
            return s.getLineSpacing();
        }

        @Override
        public void setLineSpacing(int spacing) {
            s.setLineSpacing(spacing);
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

        @Override
        public void aframeOffset(int anim, int aframe, int[] out2) {
            s.getAFrameOffset(anim, aframe, out2);
        }
    }
}
