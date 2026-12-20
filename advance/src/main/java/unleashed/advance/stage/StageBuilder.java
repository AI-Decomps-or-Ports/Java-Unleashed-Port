package unleashed.advance.stage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds a {@link Stage} from parts a tool made (the stage editor, module {@code editor}) instead
 * of an original level pack, with the same rules as {@link StageLoader}: tile collision codes 1
 * (solid) and 2 (deadly, with a HAZARD on top), ground bands, loops and layer switches from the
 * paths, scripted paths, pits and attach points. The tiles are drawn from the original tilesets,
 * read at run time from the player's game files like every other stage.
 */
public final class StageBuilder {
    private StageBuilder() {}

    /** Collision code (0 empty, 1 solid, 2 deadly floor, 3 nothing) of tile cell (tx, ty) of layer 1's grid. */
    public interface TileCodes {
        int code(int tx, int ty);
    }

    /** Adds more ground to the map after the tiles and paths (and before the pits are found). */
    public interface ExtraCollision {
        void apply(PixelCollisionMap map);
    }

    /** The parts of a stage. Arrays are row-major; tile id 255 is empty. */
    public static final class Spec {
        public String name;
        /** The original level it is based on: its music, palette and level tasks (dialogs). */
        public int sourceLevel;
        /** The tileset the tile ids refer to (0 Chun-Nan, 1 Apotos, 2 Spagonia). */
        public int tileset;
        /** Layer 1 (the stage) and layer 0 (the repeating background), in 16 px tiles. */
        public int cols, rows, bgCols, bgRows;
        public byte[] tiles, flips, bgTiles, bgFlips;
        public TileCodes codes;
        public ExtraCollision extra;
        public List<LevelData.Path> paths = new ArrayList<LevelData.Path>();
        /** The placed objects, after the ones the builder makes (as the loader orders them). */
        public List<StageObject> objects = new ArrayList<StageObject>();
    }

    public static Stage build(Spec s) {
        byte[] packed = new byte[(s.cols * s.rows + 3) / 4];
        for (int ty = 0; ty < s.rows; ty++) {
            for (int tx = 0; tx < s.cols; tx++) {
                int c = s.codes.code(tx, ty) & 3;
                int i = tx + ty * s.cols;
                packed[i / 4] |= (byte) (c << ((i % 4) * 2));
            }
        }
        LevelData d = LevelData.custom(s.sourceLevel, s.tileset, new int[] {s.bgCols, s.cols}, new int[] {s.bgRows, s.rows},
                new byte[][] {s.bgTiles, s.tiles}, new byte[][] {s.bgFlips, s.flips}, packed, s.paths);
        StageLoader.Parts p = StageLoader.parts(s.cols, s.rows, s.codes::code, s.paths, s.extra);
        p.objects.addAll(s.objects);
        return new LoadedStage(s.name, d, p.map, p.objects, p.scripted, p.ground);
    }

    /** The objects an original level's records become (no loader-made ones: no hazards from tiles, switches, paths). */
    public static List<StageObject> recordObjects(int levelIndex) {
        try {
            List<StageObject> out = new ArrayList<StageObject>();
            ObjectMapper.addRecords(LevelData.load(levelIndex), out);
            return out;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Sets an object's touch box from its original sprite (pack "/7", entry = originalKind, frame 0
     * of originalAnim), as the loader does; leaves it alone if the object has no sprite.
     */
    public static void measureBox(StageObject o) {
        ObjectMapper.measureBox(o);
    }
}
