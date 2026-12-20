package unleashed.advance.game;

import javax.microedition.lcdui.Graphics;
import unleashed.advance.physics.Player;

/**
 * How Sonic is drawn. {@link OriginalSonicSkin} uses the original game's frames; an optional
 * sprite pack the player adds themselves (docs/ADVANCE.md, "Optional sprite pack") would be
 * another implementation, loaded at run time and never shipped.
 */
public interface SonicSkin {
    /** What to draw this frame; filled by the runner. */
    final class Pose {
        public Player.AnimHint hint = Player.AnimHint.IDLE;
        /** Surface angle 0..255 (0 in the air), as Player.angle(). */
        public int angle;
        public boolean facingLeft;
        /** Ground speed or air speed, Q8 px per frame (for animation rates). */
        public int speed;
        /** On the ground. */
        public boolean onGround;
        /**
         * The original's player animation a launcher asked for (springs 52-59, boost rings 60-66),
         * or -1; shown while the hint is SPRING or DASH in the air.
         */
        public int launchAnim = -1;
        /** A scripted pose: an original player animation and frame to show as is, or -1. */
        public int scriptAnim = -1, scriptFrame;
        /** Hidden this frame (invulnerability blink). */
        public boolean hidden;
        /** Frames since the hint last changed. */
        public int hintFrames;
    }

    /** Advances the animation by one 60 Hz update. */
    void step(Pose pose);

    /** Draws Sonic with his feet at screen (x, y). */
    void draw(Graphics g, Pose pose, int x, int y);

    /** Credits to show while this skin is used, or null. */
    String credits();
}
