package unleashed.advance.stage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Turns an original day stage into a {@link Stage} for the Advance engine, at run time, from the
 * player's own game files (read through {@link GameData}). The format and every mapping choice
 * are written up in docs/ADVANCE.md, "Stage format".
 *
 * <p>Collision: tile code 1 is SOLID, code 2 (spike pits, pit bottoms: the original kills on
 * touch) is SOLID with a HAZARD (HAZARD_DEADLY_FLOOR) on top; empty stretches of the bottom row
 * get a HAZARD_PIT. Each walkable original path segment becomes a 16 px band of ground on its solid
 * side (TOP_ONLY when at most 45 degrees steep, SOLID when steeper or upside down). Loops are
 * split over the two layers with LAYER_SWITCH objects. Path stretches that only work because the
 * original snaps Sonic to them (grind rails, corkscrews, water running) get no geometry; they
 * become {@link StagePath}s with an OTHER object at their start.
 */
public final class StageLoader {
    /** Thickness of the ground band under a path segment, in pixels. */
    public static final int BAND = 16;

    // Path flags (path header activation word), see docs/ADVANCE.md
    static final int PATH_KIND_MASK = 0xF;
    static final int PATH_HANGING = 0x800;
    static final int PATH_NEEDS_SPEED = 0x1000;
    static final int PATH_AUTO_SPIN = 0x2000;
    static final int PATH_NO_ATTACH = 0x4000;
    static final int PATH_HAS_SEGMENT_FLAGS = 0x8000;
    // Segment flags (first vertex activation word; only used when PATH_HAS_SEGMENT_FLAGS)
    static final int SEG_TAG_MASK = 0xF;
    static final int SEG_CORKSCREW = 0x100;
    static final int SEG_RAIL = 0x200;
    static final int SEG_ACCELERATE = 0x800;
    static final int SEG_KEEP_TAG = 0x1000;
    static final int SEG_JUMP_STRAIGHT = 0x2000;
    static final int SEG_STRONG_GRAVITY = 0x4000;
    static final int SEG_INVERTED = 0x8000;

    /** Min speed on a PATH_NEEDS_SPEED path: Player.MIN_FLAG4096_PATH_SPEED (8.8 fixed px per 62 ms tick). */
    public static final int WATER_RUN_MIN_SPEED_FIXED = 3449;

    /** The day stages (Sonic): level indices 0, 2, 3 and 5. */
    public static final int[] DAY_STAGES = {0, 2, 3, 5};

    private StageLoader() {}

    public static boolean isDayStage(int levelIndex) {
        return LevelData.isDayStage(levelIndex);
    }

    /**
     * Loads day stage {@code levelIndex} (0, 2, 3 or 5). Night and boss levels are refused (they run
     * on the Classic engine). Throws UncheckedIOException if the game files are missing or broken.
     */
    public static Stage load(int levelIndex) {
        if (!isDayStage(levelIndex)) {
            throw new IllegalArgumentException("level " + levelIndex + " is not a day stage");
        }
        try {
            return build(LevelData.load(levelIndex));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Like {@link #load} but for any level, night and boss too (for tools; their mapping is not checked). */
    public static Stage loadAny(int levelIndex) {
        try {
            return build(LevelData.load(levelIndex));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static LoadedStage build(LevelData d) throws IOException {
        Parts p = parts(d.widthTiles(), d.heightTiles(), d::collisionCode, d.paths, null);
        ObjectMapper.addRecords(d, p.objects);
        return new LoadedStage(d, p.map, p.objects, p.scripted, p.ground);
    }

    /** Collision code (0 to 3, as entry 7) of tile cell (tx, ty). */
    interface TileCodes {
        int code(int tx, int ty);
    }

    /** What the tiles and paths of a stage become: the map and the objects and paths the loader makes. */
    static final class Parts {
        PixelCollisionMap map;
        final List<StageObject> objects = new ArrayList<StageObject>();
        final List<StagePath> scripted = new ArrayList<StagePath>();
        final List<StagePath> ground = new ArrayList<StagePath>();
    }

    /**
     * Collision and loader-made objects from tile codes and paths (the stage's records not included).
     * {@code extra}, if set, adds more ground to the map after the tiles and paths and before the pits
     * are found (the stage editor's own collision shapes).
     */
    static Parts parts(int widthTiles, int heightTiles, TileCodes codes, List<LevelData.Path> paths, StageBuilder.ExtraCollision extra) {
        Parts out = new Parts();
        int w = widthTiles * 16, h = heightTiles * 16;
        out.map = new PixelCollisionMap(w, h);
        addTiles(widthTiles, heightTiles, codes, out.map, out.objects);
        for (LevelData.Path p : paths) {
            addPath(p, out.map, out.objects, out.scripted, out.ground);
        }
        if (extra != null) {
            extra.apply(out.map);
        }
        addPits(out.map, out.objects);
        addAttachPoints(out.map, out.ground, out.objects);
        return out;
    }

    // ---------------------------------------------------------------- tiles

    private static void addTiles(int widthTiles, int heightTiles, TileCodes d, PixelCollisionMap map, List<StageObject> objects) {
        for (int ty = 0; ty < heightTiles; ty++) {
            int runStart = -1;
            for (int tx = 0; tx <= widthTiles; tx++) {
                int code = tx < widthTiles ? d.code(tx, ty) : 0;
                if (code == 1 || code == 2) {
                    map.fillRect(tx * 16, ty * 16, 16, 16, 3, CollisionMap.SOLID);
                }
                // Code 3 is never used by the day stages (and the original treats it as nothing solid).
                if (code == 2 && runStart < 0) {
                    runStart = tx;
                } else if (code != 2 && runStart >= 0) {
                    // A run of deadly tiles: one HAZARD on its top surface (unless more code-2 sits above)
                    if (ty == 0 || d.code(runStart, ty - 1) != 2) {
                        int x0 = runStart * 16, x1 = tx * 16;
                        int depth = 1;
                        while (ty + depth < heightTiles && d.code(runStart, ty + depth) == 2) {
                            depth++;
                        }
                        StageObject o = new StageObject(Kind.HAZARD, (x0 + x1) / 2, ty * 16 + depth * 16, -1,
                                new int[] {StageObject.HAZARD_DEADLY_FLOOR, x1 - x0, depth * 16});
                        objects.add(o);
                    }
                    runStart = -1;
                }
            }
        }
    }

    /** Marks ground path ends that hang in the air on a steep piece (BEHAVIOR_ATTACH). */
    private static void addAttachPoints(PixelCollisionMap map, List<StagePath> ground, List<StageObject> objects) {
        for (int i = 0; i < ground.size(); i++) {
            StagePath gp = ground.get(i);
            int last = gp.xs.length - 1;
            // Only the first vertex: where the original's travel enters the path. (A steep last
            // vertex is where the player flies off the top of a quarter pipe.)
            for (int end = 0; end <= 0; end++) {
                int v = end == 0 ? 0 : last, w = end == 0 ? 1 : last - 1;
                int dx = gp.xs[w] - gp.xs[v], dy = gp.ys[w] - gp.ys[v];
                if (Math.abs(dy) < 2 * Math.abs(dx)) {
                    continue; // not steep: an ordinary floor end
                }
                // The open side is the one beside the steep piece that is empty; the end is supported
                // if there is ground under the end on that side (the player can run into it)
                int ty = gp.ys[v] + (dy < 0 ? -8 : 8);
                int open = map.solid(gp.xs[v] - 6, ty, 0) == CollisionMap.EMPTY ? -1 : 1;
                boolean supported = false;
                for (int yy = gp.ys[v] + 1; yy <= gp.ys[v] + 20 && !supported; yy++) {
                    for (int k = 4; k <= 16 && !supported; k += 4) {
                        supported = map.solid(gp.xs[v] + open * k, yy, 0) != CollisionMap.EMPTY;
                    }
                }
                if (supported) {
                    continue;
                }
                double l = Math.max(1, Math.hypot(dx, dy));
                StageObject o = new StageObject(Kind.OTHER, gp.xs[v], gp.ys[v], -1, new int[] {StageObject.BEHAVIOR_ATTACH, i, end,
                        (int) Math.round(dx / l * 256), (int) Math.round(dy / l * 256)});
                o.originalId = gp.originalPathId;
                objects.add(o);
            }
        }
    }

    /** Bottomless pits: runs of empty pixels in the bottom row (on either layer). */
    private static void addPits(PixelCollisionMap map, List<StageObject> objects) {
        int y = map.height() - 1;
        int start = -1;
        for (int x = 0; x <= map.width(); x++) {
            boolean empty = x < map.width() && (map.solid(x, y, 0) == CollisionMap.EMPTY || map.solid(x, y, 1) == CollisionMap.EMPTY);
            if (empty && start < 0) {
                start = x;
            } else if (!empty && start >= 0) {
                objects.add(new StageObject(Kind.HAZARD, (start + x) / 2, map.height(), -1,
                        new int[] {StageObject.HAZARD_PIT, x - start, 16}));
                start = -1;
            }
        }
    }

    // ---------------------------------------------------------------- paths

    private static void addPath(LevelData.Path p, PixelCollisionMap map, List<StageObject> objects, List<StagePath> scripted, List<StagePath> ground) {
        if ((p.flags & PATH_NO_ATTACH) != 0) {
            return;
        }
        int whole = 0;
        if ((p.flags & PATH_HANGING) != 0) {
            whole = StageObject.BEHAVIOR_HANG;
        } else if ((p.flags & PATH_AUTO_SPIN) != 0) {
            whole = StageObject.BEHAVIOR_TUBE;
        } else if ((p.flags & PATH_NEEDS_SPEED) != 0) {
            whole = StageObject.BEHAVIOR_WATER_RUN;
        }
        int n = p.segments();
        if (whole != 0) {
            addScripted(p, 0, n, whole, objects, scripted);
            return;
        }
        int[] behavior = new int[n];
        for (int s = 0; s < n; s++) {
            int f = p.segFlags[s];
            if ((f & SEG_RAIL) != 0) {
                behavior[s] = StageObject.BEHAVIOR_GRIND_RAIL;
            } else if ((f & SEG_CORKSCREW) != 0 && (f & SEG_INVERTED) == 0) {
                behavior[s] = StageObject.BEHAVIOR_CORKSCREW;
            }
        }
        int s = 0;
        while (s < n) {
            int e = s;
            while (e < n && behavior[e] == behavior[s]) {
                e++;
            }
            if (behavior[s] != 0) {
                addScripted(p, s, e, behavior[s], objects, scripted);
            } else {
                addGround(p, s, e, map, objects);
                ground.add(subPath(p, s, e, StageObject.BEHAVIOR_GROUND));
            }
            s = e;
        }
    }

    private static StagePath subPath(LevelData.Path p, int from, int to, int behavior) {
        int count = to - from + 1;
        int[] xs = new int[count], ys = new int[count], f = new int[count - 1];
        for (int i = 0; i < count; i++) {
            xs[i] = p.xs[from + i];
            ys[i] = p.ys[from + i];
            if (i < count - 1) {
                f[i] = p.segFlags[from + i];
            }
        }
        return new StagePath(behavior, xs, ys, f, p.id, p.flags);
    }

    private static void addScripted(LevelData.Path p, int from, int to, int behavior, List<StageObject> objects, List<StagePath> scripted) {
        StagePath sp = subPath(p, from, to, behavior);
        int[] xs = sp.xs, ys = sp.ys;
        int index = scripted.size();
        scripted.add(sp);
        int[] params = behavior == StageObject.BEHAVIOR_WATER_RUN
                ? new int[] {behavior, index, WATER_RUN_MIN_SPEED_FIXED}
                : new int[] {behavior, index};
        StageObject o = new StageObject(Kind.OTHER, xs[0], ys[0], -1, params);
        o.originalId = p.id;
        objects.add(o);
    }

    /** One straight piece of ground to rasterize. */
    private static final class Seg {
        int x0, y0, x1, y1;
        int layers = 3;
        int value;
        /** Unit direction and unit normal (towards the solid side). */
        double ux, uy, nx, ny, len;
    }

    private static void addGround(LevelData.Path p, int from, int to, PixelCollisionMap map, List<StageObject> objects) {
        int n = to - from;
        // Handedness: flat segments that are not upside down are floors, solid below.
        double vote = 0;
        for (int s = from; s < to; s++) {
            int dx = p.xs[s + 1] - p.xs[s], dy = p.ys[s + 1] - p.ys[s];
            if (Math.abs(dx) >= Math.abs(dy) && dx != 0) {
                boolean inverted = (p.segFlags[s] & SEG_INVERTED) != 0;
                vote += (inverted ? -1 : 1) * dx;
            }
        }
        int hand = vote < 0 ? -1 : 1;
        Seg[] segs = new Seg[n];
        for (int i = 0; i < n; i++) {
            int s = from + i;
            Seg g = new Seg();
            g.x0 = p.xs[s];
            g.y0 = p.ys[s];
            g.x1 = p.xs[s + 1];
            g.y1 = p.ys[s + 1];
            int dx = g.x1 - g.x0, dy = g.y1 - g.y0;
            g.len = Math.hypot(dx, dy);
            if (g.len < 0.5) {
                g.len = 0;
                segs[i] = g;
                continue;
            }
            g.ux = dx / g.len;
            g.uy = dy / g.len;
            g.nx = -g.uy * hand;
            g.ny = g.ux * hand;
            boolean inverted = (p.segFlags[s] & SEG_INVERTED) != 0;
            g.value = inverted || Math.abs(dy) > Math.abs(dx) ? CollisionMap.SOLID : CollisionMap.TOP_ONLY;
            segs[i] = g;
        }
        splitLoops(p, from, hand, segs, objects);
        List<Piece> pieces = smooth(segs, hand);
        for (Piece g : pieces) {
            rasterSegment(map, g);
        }
        for (int i = 0; i + 1 < pieces.size(); i++) {
            Piece a = pieces.get(i), b = pieces.get(i + 1);
            if ((a.layers & b.layers) != 0) {
                int value = a.value == CollisionMap.SOLID || b.value == CollisionMap.SOLID ? CollisionMap.SOLID : CollisionMap.TOP_ONLY;
                rasterJoint(map, a.x1, a.y1, a, b, a.layers & b.layers, value);
            }
        }
    }

    /** A straight piece of the smoothed ground line, in pixels (doubles). */
    private static final class Piece {
        double x0, y0, x1, y1, ux, uy, nx, ny, len;
        int layers, value;

        Piece(double x0, double y0, double x1, double y1, int hand, int layers, int value) {
            this.x0 = x0; this.y0 = y0; this.x1 = x1; this.y1 = y1;
            this.layers = layers; this.value = value;
            len = Math.hypot(x1 - x0, y1 - y0);
            ux = (x1 - x0) / len;
            uy = (y1 - y0) / len;
            nx = -uy * hand;
            ny = ux * hand;
        }
    }

    /** Largest distance from a corner that the rounding may use, in pixels. */
    static final double CORNER_CUT = 20;

    /**
     * Rounds the corners of a ground run: at each vertex where the direction turns by more than
     * 6 degrees, the last {@code d} pixels of the segment before and the first {@code d} of the
     * one after (d = min(CORNER_CUT, 40% of either length)) are replaced by a quadratic curve in 6
     * pieces. The original's paths are polylines with sharp joints (a 27 to 70 degree change on
     * some quarter pipes) that a sensor-based engine reads as a wall; the curve keeps each piece
     * within a few degrees of the next. Flat runs and the run's two ends are unchanged.
     */
    private static List<Piece> smooth(Seg[] segs, int hand) {
        List<Seg> s = new ArrayList<Seg>();
        for (Seg g : segs) {
            if (g.len > 0) {
                s.add(g);
            }
        }
        List<Piece> out = new ArrayList<Piece>();
        int n = s.size();
        double[] cutStart = new double[n], cutEnd = new double[n];
        for (int i = 0; i + 1 < n; i++) {
            Seg a = s.get(i), b = s.get(i + 1);
            double dot = a.ux * b.ux + a.uy * b.uy;
            if (a.x1 != b.x0 || a.y1 != b.y0 || dot > Math.cos(Math.toRadians(6))) {
                continue;
            }
            double d = Math.min(CORNER_CUT, Math.min(0.4 * a.len, 0.4 * b.len));
            cutEnd[i] = d;
            cutStart[i + 1] = d;
        }
        for (int i = 0; i < n; i++) {
            Seg g = s.get(i);
            double sx = g.x0 + g.ux * cutStart[i], sy = g.y0 + g.uy * cutStart[i];
            double ex = g.x1 - g.ux * cutEnd[i], ey = g.y1 - g.uy * cutEnd[i];
            if (Math.hypot(ex - sx, ey - sy) > 0.25) {
                out.add(new Piece(sx, sy, ex, ey, hand, g.layers, g.value));
            }
            if (cutEnd[i] > 0) {
                Seg b = s.get(i + 1);
                int layers = g.layers & b.layers;
                if (layers == 0) {
                    layers = g.layers;
                }
                int value = g.value == CollisionMap.SOLID || b.value == CollisionMap.SOLID ? CollisionMap.SOLID : CollisionMap.TOP_ONLY;
                double cx = g.x1, cy = g.y1;
                double bx = b.x0 + b.ux * cutStart[i + 1], by = b.y0 + b.uy * cutStart[i + 1];
                double px = ex, py = ey;
                for (int k = 1; k <= 6; k++) {
                    double t = k / 6.0;
                    double qx = (1 - t) * (1 - t) * ex + 2 * (1 - t) * t * cx + t * t * bx;
                    double qy = (1 - t) * (1 - t) * ey + 2 * (1 - t) * t * cy + t * t * by;
                    out.add(new Piece(px, py, qx, qy, hand, layers, value));
                    px = qx;
                    py = qy;
                }
            }
        }
        return out;
    }

    /**
     * Finds loops in a ground run and spreads them over the layers (see docs/ADVANCE.md,
     * "Layers and loops"): the rising side is layer 0 only, the falling side layer 1 only, the
     * top both; LAYER_SWITCH objects go before the loop, at its top and after it.
     */
    private static void splitLoops(LevelData.Path p, int from, int hand, Seg[] segs, List<StageObject> objects) {
        int n = segs.length;
        int i = 0;
        while (i < n) {
            if (!isBackward(segs[i], hand)) {
                i++;
                continue;
            }
            int a = i, b = i;
            while (b + 1 < n && isBackward(segs[b + 1], hand)) {
                b++;
            }
            int up = a;
            while (up - 1 >= 0 && segs[up - 1].y1 < segs[up - 1].y0) {
                up--;
            }
            int down = b;
            while (down + 1 < n && segs[down + 1].y1 > segs[down + 1].y0) {
                down++;
            }
            for (int k = up; k < a; k++) {
                segs[k].layers = 1;
            }
            for (int k = b + 1; k <= down; k++) {
                segs[k].layers = 2;
            }
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
            int topX = 0;
            for (int k = up; k <= down; k++) {
                int[][] pts = {{segs[k].x0, segs[k].y0}, {segs[k].x1, segs[k].y1}};
                for (int[] pt : pts) {
                    minX = Math.min(minX, pt[0]);
                    maxX = Math.max(maxX, pt[0]);
                    maxY = Math.max(maxY, pt[1]);
                    if (pt[1] < minY) {
                        minY = pt[1];
                        topX = pt[0];
                    }
                }
            }
            // Switches just outside the loop's bands, at the floor the loop starts from and the one it ends on.
            int entryX = hand > 0 ? minX - BAND - 4 : maxX + BAND + 4;
            int exitX = hand > 0 ? maxX + BAND + 4 : minX - BAND - 4;
            int entryFloor = segs[up].y0, exitFloor = segs[down].y1;
            int forwardLayerMovingRight = hand > 0 ? 0 : 1;
            // Entry: back to the default layer whichever way the player crosses.
            StageObject entry = layerSwitch(entryX, entryFloor + 8, 16, 80, 0, 0, 0, p.id);
            // The entry switch also says where the loop starts rising (on the original line).
            entry.params[5] = segs[up].x0;
            entry.params[6] = segs[up].y0;
            objects.add(entry);
            // Top: running the loop forward (against the floor direction at the top) goes to layer 1.
            objects.add(layerSwitch(topX, minY + 56, 16, 72,
                    hand > 0 ? 0 : 1, hand > 0 ? 1 : 0, 1, p.id));
            // Exit: leaving forward returns to layer 0; coming back into the loop takes layer 1.
            objects.add(layerSwitch(exitX, exitFloor + 8, 16, 80,
                    forwardLayerMovingRight, 1 - forwardLayerMovingRight, 0, p.id));
            i = down + 1;
        }
    }

    private static boolean isBackward(Seg g, int hand) {
        return g.len > 0 && (g.x1 - g.x0) * hand <= -2;
    }

    private static StageObject layerSwitch(int x, int bottomY, int w, int h, int layerMovingRight, int layerMovingLeft, int groundedOnly, int pathId) {
        StageObject o = new StageObject(Kind.LAYER_SWITCH, x, bottomY, -1,
                new int[] {w, h, layerMovingRight, layerMovingLeft, groundedOnly, -1, -1});
        o.originalId = pathId;
        return o;
    }

    /** Fills the band on the solid side of a segment: 0.5 < distance <= BAND + 0.5 from the line. */
    private static void rasterSegment(PixelCollisionMap map, Piece g) {
        int minX = (int) Math.floor(Math.min(g.x0, g.x1) - BAND - 2), maxX = (int) Math.ceil(Math.max(g.x0, g.x1) + BAND + 2);
        int minY = (int) Math.floor(Math.min(g.y0, g.y1) - BAND - 2), maxY = (int) Math.ceil(Math.max(g.y0, g.y1) + BAND + 2);
        for (int y = Math.max(0, minY); y <= Math.min(map.height() - 1, maxY); y++) {
            for (int x = Math.max(0, minX); x <= Math.min(map.width() - 1, maxX); x++) {
                double px = x - g.x0, py = y - g.y0;
                double t = px * g.ux + py * g.uy;
                if (t < 0 || t > g.len) {
                    continue;
                }
                double dist = px * g.nx + py * g.ny;
                if (dist > 0.5 && dist <= BAND + 0.5) {
                    map.merge(x, y, g.layers, g.value);
                }
            }
        }
    }

    /** Fills the wedge between two segments' bands at their shared vertex. */
    private static void rasterJoint(PixelCollisionMap map, double vx, double vy, Piece a, Piece b, int layers, int value) {
        for (int y = Math.max(0, (int) vy - BAND - 1); y <= Math.min(map.height() - 1, (int) vy + BAND + 2); y++) {
            for (int x = Math.max(0, (int) vx - BAND - 1); x <= Math.min(map.width() - 1, (int) vx + BAND + 2); x++) {
                double px = x - vx, py = y - vy;
                if (px * px + py * py > (BAND + 0.5) * (BAND + 0.5)) {
                    continue;
                }
                if (px * a.nx + py * a.ny > 0.5 && px * b.nx + py * b.ny > 0.5) {
                    map.merge(x, y, layers, value);
                }
            }
        }
    }

    /** Draw stages from cached tile chunks (default) or tile by tile (for comparisons). */
    public static void setChunkCache(boolean on) {
        LoadedStage.chunkCache = on;
    }
}
