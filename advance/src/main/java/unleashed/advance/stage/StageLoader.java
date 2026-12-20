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
        int w = d.widthTiles() * 16, h = d.heightTiles() * 16;
        PixelCollisionMap map = new PixelCollisionMap(w, h);
        List<StageObject> objects = new ArrayList<StageObject>();
        List<StagePath> scripted = new ArrayList<StagePath>();
        List<StagePath> ground = new ArrayList<StagePath>();

        addTiles(d, map, objects);
        for (LevelData.Path p : d.paths) {
            addPath(p, map, objects, scripted, ground);
        }
        addPits(map, objects);
        ObjectMapper.addRecords(d, objects);
        return new LoadedStage(d, map, objects, scripted, ground);
    }

    // ---------------------------------------------------------------- tiles

    private static void addTiles(LevelData d, PixelCollisionMap map, List<StageObject> objects) {
        for (int ty = 0; ty < d.heightTiles(); ty++) {
            int runStart = -1;
            for (int tx = 0; tx <= d.widthTiles(); tx++) {
                int code = tx < d.widthTiles() ? d.collisionCode(tx, ty) : 0;
                if (code == 1 || code == 2) {
                    map.fillRect(tx * 16, ty * 16, 16, 16, 3, CollisionMap.SOLID);
                }
                // Code 3 is never used by the day stages (and the original treats it as nothing solid).
                if (code == 2 && runStart < 0) {
                    runStart = tx;
                } else if (code != 2 && runStart >= 0) {
                    // A run of deadly tiles: one HAZARD on its top surface (unless more code-2 sits above)
                    if (ty == 0 || d.collisionCode(runStart, ty - 1) != 2) {
                        int x0 = runStart * 16, x1 = tx * 16;
                        int depth = 1;
                        while (ty + depth < d.heightTiles() && d.collisionCode(runStart, ty + depth) == 2) {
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
        for (Seg g : segs) {
            if (g.len > 0) {
                rasterSegment(map, g);
            }
        }
        for (int i = 0; i + 1 < n; i++) {
            Seg a = segs[i], b = segs[i + 1];
            if (a.len > 0 && b.len > 0 && (a.layers & b.layers) != 0) {
                int value = a.value == CollisionMap.SOLID || b.value == CollisionMap.SOLID ? CollisionMap.SOLID : CollisionMap.TOP_ONLY;
                rasterJoint(map, a.x1, a.y1, a, b, a.layers & b.layers, value);
            }
        }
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
            objects.add(layerSwitch(entryX, entryFloor + 8, 16, 80, 0, 0, 0, p.id));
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
                new int[] {w, h, layerMovingRight, layerMovingLeft, groundedOnly});
        o.originalId = pathId;
        return o;
    }

    /** Fills the band on the solid side of a segment: 0.5 < distance <= BAND + 0.5 from the line. */
    private static void rasterSegment(PixelCollisionMap map, Seg g) {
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
    private static void rasterJoint(PixelCollisionMap map, int vx, int vy, Seg a, Seg b, int layers, int value) {
        for (int y = Math.max(0, vy - BAND - 1); y <= Math.min(map.height() - 1, vy + BAND + 1); y++) {
            for (int x = Math.max(0, vx - BAND - 1); x <= Math.min(map.width() - 1, vx + BAND + 1); x++) {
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
}
