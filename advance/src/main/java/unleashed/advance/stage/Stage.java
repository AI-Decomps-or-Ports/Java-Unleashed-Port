package unleashed.advance.stage;

import java.util.List;
import javax.microedition.lcdui.Graphics;

/** A day stage rebuilt for the Advance engine, made at run time from the player's own game files. */
public interface Stage {
    /** Original level number (the decomp's levelIndex). */
    int levelIndex();
    String name();
    CollisionMap collision();
    List<StageObject> objects();
    /** Draws a tile layer (0 = background, 1 = foreground) with the original tiles. */
    void drawLayer(Graphics g, int layer, int cameraX, int cameraY, int viewWidth, int viewHeight);
    /** The original sound-pack index of this stage's music. */
    int musicId();
}
