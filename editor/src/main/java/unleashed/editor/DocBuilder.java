package unleashed.editor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.LevelData;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageDescription;
import unleashed.advance.stage.StageLoader;
import unleashed.advance.stage.StageObject;

/**
 * Turns a {@link StageDoc} into an Advance {@link Stage} the way the Redux build does:
 * the document as a stage description ({@link DocFormat#toMap}), {@link StageDescription#toLevel},
 * then {@link StageLoader#load(LevelData)} (collision, loops, objects, rides). For test-play,
 * the checks and the layer view.
 */
public final class DocBuilder {
    private DocBuilder() {}

    public static Stage build(StageDoc doc) {
        return build(doc, null);
    }

    /** The merged level of the document (as the build makes it). */
    public static LevelData level(StageDoc doc, int[] start) {
        StageDoc.use(doc.variant); // the stage's own build's files (both builds may be loaded)
        Map<String, Object> root = DocFormat.toMap(doc, true);
        if (start != null) moveStart(doc, root, start[0], start[1]);
        try {
            LevelData d = StageDescription.toLevel(root);
            if (d.rawEntries == null) d.rawEntries = doc.rawEntries; // a player's own stage: its level tasks
            return d;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Builds the stage; with {@code start} = {x, y} (stage pixels) the player starts there instead
     * (moved up out of the ground if the point is inside it), facing the first start's way.
     */
    public static Stage build(StageDoc doc, int[] start) {
        StageDoc.use(doc.variant);
        Stage s = StageLoader.load(level(doc, start));
        if (start != null) {
            StageObject st = s.first(StageObject.Kind.PLAYER_START);
            int y = st == null ? start[1] : freeSpot(s.collision(), st.x, st.y);
            if (st != null && y != st.y) s = StageLoader.load(level(doc, new int[] {start[0], y}));
        }
        return s;
    }

    /** Replaces the start records with one at stage pixel (x, y), in the section under it. */
    @SuppressWarnings("unchecked")
    private static void moveStart(StageDoc doc, Map<String, Object> root, int x, int y) {
        List<Object> secs = (List<Object>) root.get("sections");
        long facing = 0;
        for (Object[] so : doc.starts()) {
            facing = ((DocObject) so[1]).param(0, 0) != 0 ? 1 : 0;
            break;
        }
        int target = -1;
        for (int i = 0; i < doc.sections.size(); i++) {
            Section s = doc.sections.get(i);
            if (x >= s.px() && x < s.px() + s.widthPx() && (target < 0 || y >= s.py() && y < s.py() + s.heightPx())) target = i;
        }
        if (target < 0) target = 0;
        for (int i = 0; i < secs.size(); i++) {
            Map<String, Object> m = (Map<String, Object>) secs.get(i);
            List<Object> objs = (List<Object>) m.get("objects");
            for (Iterator<Object> it = objs.iterator(); it.hasNext();) {
                long k = ((Number) ((Map<String, Object>) it.next()).get("kind")).longValue();
                if (k == 0 || k == 19) it.remove();
            }
            if (i == target) {
                Section s = doc.sections.get(i);
                Map<String, Object> st = new LinkedHashMap<String, Object>();
                st.put("kind", 0L);
                st.put("id", (long) s.nextObjectId());
                st.put("x", (long) (x - s.px()));
                st.put("y", (long) (y - s.py()));
                st.put("activation", 0L);
                List<Object> p = new ArrayList<Object>();
                p.add(facing);
                st.put("params", p);
                objs.add(0, st);
            }
        }
    }

    /** Feet y at or above (x, y) where a standing body (12 x 28) is free on layer 0. */
    static int freeSpot(CollisionMap map, int x, int y) {
        for (int yy = y; yy > 30; yy--) {
            boolean free = true;
            for (int k = 1; k <= 28 && free; k += 3) {
                for (int dx = -6; dx <= 6 && free; dx += 6) {
                    if (map.solid(x + dx, yy - k, 0) == CollisionMap.SOLID) free = false;
                }
            }
            if (free) return yy;
        }
        return y;
    }
}
