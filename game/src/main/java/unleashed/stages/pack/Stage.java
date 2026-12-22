package unleashed.stages.pack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One stage, as plain data (docs/STAGE-FORMAT.md, "The model"): what a level pack holds, in its own
 * build's layout and units ({@link #format}). Read and written by {@link StageCodec}; everything is
 * public and mutable for an editor. A stage read from a jar and saved unchanged gives the jar's
 * bytes back (entry for entry, and file for file).
 *
 * <ul>
 * <li>{@link #background}: tile layer 0 (entries 0-2), drawn behind, wrapping, scrolled slower than the
 * ground by the game (its parallax comes from the two layers' sizes, nothing in the pack sets it)</li>
 * <li>{@link #ground}: tile layer 1 (entries 3-5), the stage itself; the stage's size</li>
 * <li>{@link #collision}: one code per ground tile (176x220 entry 7, 240x320 entry 6)</li>
 * <li>{@link #records}: objects, enemies, rings, the player start, paths, triggers, regions, camera
 * regions, in file order (entry 8 / 7); {@link #paths()}, {@link #cameraRegions()} and
 * {@link #triggers()} are views of them</li>
 * <li>{@link #tasks}: the level tasks (cutscene scripts, entry 9 / 8)</li>
 * </ul>
 * What is not in the pack (and so not here): the tileset and music (the game's stage table, by
 * level, Game.stageTypeFlags), the sprites.
 */
public final class Stage {
    /** Which build's layout and units. */
    public final StageFormat format;
    /** The game level this stage was read for (StageOverride numbering: 0-7, 8 Mazuri act 1, 9 Chun-Nan act 3), or -1. */
    public int level = -1;
    public TileLayer background;
    public TileLayer ground;
    public CollisionGrid collision;
    public final List<StageRecord> records = new ArrayList<StageRecord>();
    public LevelTasks tasks = new LevelTasks();

    /**
     * 176x220 entry 6, which the game does not read: in every stage of the jar it is the ground layer's
     * header again (cols, rows). Null: written that way; otherwise these bytes, as read.
     */
    byte[] unusedEntry6;
    /** Bytes after the last whole record (none in either jar), kept as read. */
    byte[] recordsTrailing = new byte[0];
    /** The pack this stage was read from (for saving the jar's own bytes back), or null. */
    PackFile source;

    public Stage(StageFormat format) {
        if (format == null) {
            throw new IllegalArgumentException("no format");
        }
        this.format = format;
    }

    /** A new empty stage: both layers {@code cols} x {@code rows}, no records, no tasks. */
    public static Stage blank(StageFormat format, int cols, int rows) {
        Stage s = new Stage(format);
        s.background = new TileLayer(cols, rows);
        s.ground = new TileLayer(cols, rows);
        s.collision = new CollisionGrid(cols, rows);
        return s;
    }

    /** Width of the stage in its build's pixels. */
    public int widthPx() {
        return ground.cols() * format.tileSize;
    }

    /** Height of the stage in its build's pixels. */
    public int heightPx() {
        return ground.rows() * format.tileSize;
    }

    /** Resizes the ground layer and the collision grid together (kept from the top left). */
    public void resizeGround(int cols, int rows) {
        ground.resize(cols, rows);
        collision.resize(cols, rows);
    }

    // ---------------------------------------------------------------- views

    /** The paths, in the order their start records come. */
    public List<StagePath> paths() {
        return StagePath.build(records);
    }

    /** The camera regions (kind 106). */
    public List<StageRecord> cameraRegions() {
        return ofKind(RecordKinds.CAMERA_REGION);
    }

    /** The triggers (kinds 102, 103, 104) and level regions (105). */
    public List<StageRecord> triggers() {
        List<StageRecord> out = new ArrayList<StageRecord>();
        for (StageRecord r : records) {
            if (r.kind >= RecordKinds.REGION_TRIGGER && r.kind <= RecordKinds.LEVEL_REGION) {
                out.add(r);
            }
        }
        return out;
    }

    /** Everything that is not a path, trigger, region or camera region: the objects. */
    public List<StageRecord> objects() {
        List<StageRecord> out = new ArrayList<StageRecord>();
        for (StageRecord r : records) {
            if (!RecordKinds.isLogic(r.kind)) {
                out.add(r);
            }
        }
        return out;
    }

    /** The records of one kind, in file order. */
    public List<StageRecord> ofKind(int kind) {
        List<StageRecord> out = new ArrayList<StageRecord>();
        for (StageRecord r : records) {
            if (r.kind == kind) {
                out.add(r);
            }
        }
        return out;
    }

    /** The first player start (kind 0 or 19), or null. */
    public StageRecord playerStart() {
        for (StageRecord r : records) {
            if (r.kind == RecordKinds.PLAYER || r.kind == RecordKinds.PLAYER_WEREHOG) {
                return r;
            }
        }
        return null;
    }

    /** The first record with id {@code id}, or null. */
    public StageRecord byId(int id) {
        for (StageRecord r : records) {
            if (r.id == id) {
                return r;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- editing helpers

    /** An id no record has (one more than the highest). */
    public int nextFreeId() {
        int max = 0;
        for (StageRecord r : records) {
            max = Math.max(max, r.id);
        }
        return max + 1;
    }

    /** Adds a record at the end (its id as given). */
    public StageRecord add(StageRecord r) {
        records.add(r);
        return r;
    }

    /**
     * Adds a path through the points (xs[i], ys[i]): a start record and one point record each, with
     * new ids, linked in order. {@code segmentFlags} (may be null) gives each segment's flags; the path
     * flags get {@link StagePath#FLAG_SEGMENT_FLAGS} when there are any.
     */
    public StagePath addPath(int pathFlags, int[] xs, int[] ys, int[] segmentFlags) {
        if (xs.length != ys.length || xs.length < 2) {
            throw new IllegalArgumentException("a path needs 2 or more points");
        }
        int id = nextFreeId();
        StageRecord start = new StageRecord(RecordKinds.PATH_HEADER, id, xs[0], ys[0],
                pathFlags | (segmentFlags != null ? StagePath.FLAG_SEGMENT_FLAGS : 0), id + 1);
        records.add(start);
        for (int i = 0; i < xs.length; i++) {
            int flags = segmentFlags != null && i < segmentFlags.length ? segmentFlags[i] : 0;
            records.add(new StageRecord(RecordKinds.PATH_POINT, id + 1 + i, xs[i], ys[i], flags, i == xs.length - 1 ? -1 : id + 2 + i));
        }
        for (StagePath p : paths()) {
            if (p.start == start) {
                return p;
            }
        }
        throw new IllegalStateException("path not built");
    }

    /** Removes a path: its start and point records. */
    public void removePath(StagePath path) {
        records.remove(path.start);
        for (StageRecord p : path.points) {
            records.remove(p);
        }
    }

    /** A deep copy (keeps what it was read from, so an unchanged copy saves the same bytes). */
    public Stage copy() {
        Stage s = new Stage(format);
        s.level = level;
        s.background = background.copy();
        s.ground = ground.copy();
        s.collision = collision.copy();
        for (StageRecord r : records) {
            s.records.add(r.copy());
        }
        s.tasks = tasks.copy();
        s.unusedEntry6 = unusedEntry6 == null ? null : unusedEntry6.clone();
        s.recordsTrailing = recordsTrailing.clone();
        s.source = source;
        return s;
    }

    // ---------------------------------------------------------------- checks

    /**
     * What would keep this stage from saving ("error: ...") or from playing as meant in the 176x220
     * game ("warning: ..."): sizes, 16-bit values, links to ids no record has, the game's table sizes
     * (Game.parseLevelActorData and buildPathSegments). Empty when all is well.
     */
    public List<String> check() {
        List<String> out = new ArrayList<String>();
        if (background == null || ground == null || collision == null) {
            out.add("error: a layer or the collision grid is missing");
            return out;
        }
        if (collision.cols() != ground.cols() || collision.rows() != ground.rows()) {
            out.add("error: collision grid " + collision.cols() + " x " + collision.rows() + " is not the ground's " + ground.cols() + " x " + ground.rows());
        }
        if (format == StageFormat.CLASSIC_176) {
            byte[] c = collision.codes();
            for (int i = 0; i < c.length; i++) {
                if ((c[i] & 0xFF) > 3) {
                    out.add("error: collision code " + (c[i] & 0xFF) + " at tile " + i % collision.cols() + "," + i / collision.cols() + " (a 176x220 stage holds 0-3)");
                    break;
                }
            }
        }
        Set<Integer> ids = new HashSet<Integer>();
        Map<Integer, Integer> dup = new HashMap<Integer, Integer>();
        for (StageRecord r : records) {
            String p = r.problem();
            if (p != null) {
                out.add("error: " + r + ": " + p);
            }
            if (!ids.add(Integer.valueOf(r.id))) {
                dup.put(Integer.valueOf(r.id), Integer.valueOf(r.id));
            }
        }
        for (Integer d : dup.keySet()) {
            out.add("warning: more than one record has id " + d + " (links find the first)");
        }
        for (StageRecord r : records) {
            for (int id : RecordKinds.linkedIds(r)) {
                if (!ids.contains(Integer.valueOf(id))) {
                    out.add("warning: " + r + " names id " + id + ", which no record has");
                }
            }
            if (r.kind == RecordKinds.REGION_TASK_TRIGGER || (r.kind == RecordKinds.STATE_TRIGGER && r.param(0) % 10 > 2)) {
                int[] tp = r.kind == RecordKinds.REGION_TASK_TRIGGER ? new int[] {6, 7, 8} : new int[] {4, 5, 6};
                for (int i : tp) {
                    if (r.param(i) >= tasks.tasks.size()) {
                        out.add("warning: " + r + " starts level task " + r.param(i) + "; the stage has " + tasks.tasks.size());
                    }
                }
            }
        }
        for (StagePath p : paths()) {
            if (p.broken) {
                out.add("warning: the path from record " + p.start.id + " has a broken link or a cycle");
            }
            if (p.points.size() < 2) {
                out.add("warning: the path from record " + p.start.id + " has " + p.points.size() + " points");
            }
        }
        if (playerStart() == null) {
            out.add("warning: no player start (kind 0 or 19)");
        }
        if (format == StageFormat.CLASSIC_176) {
            int[] n = tableCounts();
            for (int i = 0; i < TABLE_LIMITS.length; i++) {
                limit(out, n[i], TABLE_LIMITS[i], TABLE_NAMES[i]);
            }
        }
        return out;
    }

    /** The 176x220 game's tables (Game.parseLevelActorData, buildPathSegments), in {@link #tableCounts()} order. */
    public static final int[] TABLE_LIMITS = {360, 600, 100, 10, 10};
    static final String[] TABLE_NAMES = {"records (ring copies included)", "path records", "paths", "camera regions", "level regions"};

    /**
     * How much of each of the 176x220 game's tables the records use: {records with ring copies (camera
     * regions not counted), path records, paths, camera regions, level regions}. The editor's limits
     * meter shows these.
     */
    public int[] tableCounts() {
        int slots = 0, pathRecords = 0, cams = 0, regions = 0, paths = 0;
        for (StageRecord r : records) {
            if (r.kind != RecordKinds.CAMERA_REGION) {
                slots++;
            }
            if (r.kind == RecordKinds.COLLECTIBLE && r.param(3) > 0) {
                slots += r.param(3);
            }
            if (r.kind == RecordKinds.PATH_HEADER || r.kind == RecordKinds.PATH_POINT) {
                pathRecords++;
            }
            paths += r.kind == RecordKinds.PATH_HEADER ? 1 : 0;
            cams += r.kind == RecordKinds.CAMERA_REGION ? 1 : 0;
            regions += r.kind == RecordKinds.LEVEL_REGION ? 1 : 0;
        }
        return new int[] {slots, pathRecords, paths, cams, regions};
    }

    private static void limit(List<String> out, int n, int max, String what) {
        if (n > max) {
            out.add("warning: " + n + " " + what + "; the 176x220 game holds " + max);
        }
    }
}
