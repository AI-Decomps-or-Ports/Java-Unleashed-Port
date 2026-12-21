package unleashed.advance.stage;

import java.util.Collections;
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

    /** Stage size in pixels (the collision map's size). */
    default int width() {
        return collision().width();
    }

    default int height() {
        return collision().height();
    }

    /** Path stretches the runner must script (rails, corkscrews, water runs); see StagePath. */
    default List<StagePath> scriptedPaths() {
        return Collections.emptyList();
    }

    /**
     * The original walkable path stretches that were turned into ground bands (behavior
     * {@link StageObject#BEHAVIOR_GROUND}), in the original's travel order. For tools, cameras and
     * debugging; the collision map already holds them.
     */
    default List<StagePath> groundPaths() {
        return Collections.emptyList();
    }

    /** The first object of a kind, or null. */
    default StageObject first(StageObject.Kind kind) {
        for (StageObject o : objects()) {
            if (o.kind == kind) {
                return o;
            }
        }
        return null;
    }
}
