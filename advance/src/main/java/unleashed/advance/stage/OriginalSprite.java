package unleashed.advance.stage;

import javax.microedition.lcdui.Graphics;

/**
 * One of the original game's sprites (tilesets, objects), decoded and drawn by the decomp's own
 * Sprite class. The game classes live in Java's unnamed package, which named packages cannot
 * import, so the work is done by the small bridge class {@code AdvanceSpriteBridge} (unnamed
 * package, in this module), found once by name.
 */
public interface OriginalSprite {
    int frameCount();

    /** Number of animation frames of {@code anim}. */
    int aframeCount(int anim);

    void setPalette(int palette);

    /**
     * Draws a tile like Entity.drawLayerTiles: a module when the sprite has no frames, otherwise a
     * frame whose flipped origin is moved to the far edge of the 16x16 cell.
     */
    void paintTile(Graphics g, int tile, int x, int y, int flip);

    void paintFrame(Graphics g, int frame, int x, int y, int flip);

    void paintAFrame(Graphics g, int anim, int aframe, int x, int y, int flip);

    /** Number of animations (0 if none). */
    int animCount();

    /**
     * The box an animation frame covers when drawn at (0, 0): {minX, minY, maxX, maxY}
     * (Sprite.getAFrameBounds).
     */
    void aframeBounds(int anim, int aframe, int flip, int[] out4);

    /** Number of collision rectangles of an animation frame (0 if none). */
    int aframeRectCount(int anim, int aframe);

    /** Collision rectangle {@code rect} of an animation frame: {x, y, width, height} relative to the origin (Sprite.getAFrameRect). */
    void aframeRect(int anim, int aframe, int rect, int flip, int[] out4);

    /** The offset (x, y) of animation frame {@code aframe} (unflipped), which the original adds to a collision rect. */
    void aframeOffset(int anim, int aframe, int[] out2);

    /** How long frame {@code aframe} of {@code anim} lasts, in ms (Sprite.getAFrameTime x 40 ms, as Entity). */
    int aframeTimeMs(int anim, int aframe);

    /**
     * Draws text with this sprite as a font (Sprite.drawString); only for sprites loaded with
     * {@link #loadFont}. Anchors as the game's: 0 left, 1 centre-x, 2 centre-y, 3 centre.
     */
    void drawString(Graphics g, String text, int x, int y, int anchor);

    /** Font sprites: the text with line breaks so no line is wider than {@code maxWidth} (Sprite.wrapText). */
    String wrapText(String text, int maxWidth);

    /** Font sprites: the line spacing (Sprite.getLineSpacing / setLineSpacing). */
    int lineSpacing();

    void setLineSpacing(int spacing);

    /** Creates sprites; implemented by AdvanceSpriteBridge. */
    interface Factory {
        /** Decodes sprite file {@code data} (a pack entry payload); builds the image cache for each palette bit set in {@code paletteMask}. */
        OriginalSprite load(byte[] data, int paletteMask);

        /** A font sprite: sprite data plus its character map (a pack array entry, as GameLib.readPackArray reads it). */
        OriginalSprite loadFont(byte[] data, byte[] charMapEntry, int paletteMask);
    }

    /** Loads a font sprite through the bridge (the game's font: pack "/2", entries 0 and 1). */
    static OriginalSprite loadFont(byte[] data, byte[] charMapEntry, int paletteMask) {
        return Bridge.FACTORY.loadFont(data, charMapEntry, paletteMask);
    }

    /** Loads a sprite through the bridge. */
    static OriginalSprite load(byte[] data, int paletteMask) {
        return Bridge.FACTORY.load(data, paletteMask);
    }

    /** Holds the bridge instance. */
    final class Bridge {
        static final Factory FACTORY;
        static {
            try {
                FACTORY = (Factory) Class.forName("AdvanceSpriteBridge").getConstructor().newInstance();
            } catch (Exception e) {
                throw new ExceptionInInitializerError(e);
            }
        }

        private Bridge() {}
    }
}
