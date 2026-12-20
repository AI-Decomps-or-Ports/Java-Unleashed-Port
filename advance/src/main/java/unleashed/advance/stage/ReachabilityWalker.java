package unleashed.advance.stage;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * A crude route check, not physics: is the goal reachable from the start over the collision
 * map? It explores standing spots on a 4 px grid with simple moves:
 * walk left/right one step with up to 10 px step-up / 24 px step-down (slopes), fall straight
 * down, a fixed set of jump arcs in the original's units (jump speed 20 px per 62 ms tick,
 * gravity 2 px/tick², so about 100 px high; run speed up to 12 px/tick), and the
 * stage's own movers: springs, boost rings and dash panels throw the walker along their launch
 * vector, scripted paths (rails, corkscrews, water runs) carry it from one end to the other,
 * layer switches change its layer, and a loop can be run (its LAYER_SWITCH top flips the layer).
 *
 * <p>The body is a 14 x 30 px box above the feet point (feet centre, y down). Ground is any
 * non-EMPTY pixel just under the feet on the current layer; TOP_ONLY never blocks the body.
 * Progress is measured along the route as the best "closeness" to the goal reached, with
 * {@link Result#reachedGoal} when the feet enter the goal region.
 */
public final class ReachabilityWalker {
    static final int GRID = 4;
    private static final boolean DEBUG = Boolean.getBoolean("walker.debug");
    static final int BODY_W = 14, BODY_H = 30;
    static final int STEP_UP = 10, STEP_DOWN = 24;
    /** Gravity in px per tick per tick (Player.GRAVITY 512 in 8.8 fixed). */
    static final double G = 2.0;

    public static final class Result {
        public boolean reachedGoal;
        /**
         * Fraction 0..1 of the route's waypoints reached: the checkpoints and the goal (a waypoint
         * counts when a visited spot is within 48 px of it). 1 when the goal region is reached.
         */
        public double progress;
        /** Waypoints (x, y) and whether each was reached. */
        public final List<int[]> waypoints = new ArrayList<int[]>();
        public boolean[] waypointReached;
        public int closestX, closestY;
        public int visited;
        /** Some of the spots visited (for drawing), every few states. */
        public final List<int[]> trace = new ArrayList<int[]>();
        /** Feet positions of the path from the start to the closest spot. */
        public final List<int[]> route = new ArrayList<int[]>();
    }

    private final Stage stage;
    private final CollisionMap map;
    private final int gw, gh;
    /** Visited states: (gx, gy, layer). Parent pointers for the route. */
    private final int[] parent;
    /** Exact feet position of each visited state (the grid cell only identifies it). */
    private final int[] exactX, exactY;
    private final StageObject goal;
    private final List<StageObject> movers = new ArrayList<StageObject>();
    private final List<StageObject> switches = new ArrayList<StageObject>();
    private boolean[] firedInAir;
    /** Marker launcher for arcs that leave a ride (they do not catch a rail again at once). */
    private static final StageObject RIDE = new StageObject(StageObject.Kind.OTHER, 0, 0, -1, null);
    /** Platform objects' tops (centre x, top y): walker-only ground, not in the collision map. */
    private final List<int[]> platformTops = new ArrayList<int[]>();

    public ReachabilityWalker(Stage stage) {
        this.stage = stage;
        this.map = stage.collision();
        this.gw = map.width() / GRID + 1;
        this.gh = map.height() / GRID + 1;
        this.parent = new int[gw * gh * 2];
        java.util.Arrays.fill(parent, -2);
        this.exactX = new int[parent.length];
        this.exactY = new int[parent.length];
        this.goal = stage.first(StageObject.Kind.GOAL);
        for (StageObject o : stage.objects()) {
            switch (o.kind) {
                case SPRING:
                case BOOST_RING:
                case DASH_PANEL:
                    movers.add(o);
                    break;
                case LAYER_SWITCH:
                    switches.add(o);
                    break;
                case PLATFORM: {
                    // A one-way top 40 px wide just above the origin; a moving one also at the far end
                    platformTops.add(new int[] {o.x, o.y - 2});
                    if (o.params[0] == StageObject.PLATFORM_MOVING && o.params[4] != 0) {
                        platformTops.add(o.params[1] == 1 ? new int[] {o.x, o.y - 2 + o.params[4]} : new int[] {o.x + o.params[4], o.y - 2});
                    }
                    break;
                }
                default:
                    break;
            }
        }
        firedInAir = new boolean[movers.size()];
    }

    public Result run() {
        StageObject start = stage.first(StageObject.Kind.PLAYER_START);
        if (start == null || goal == null) {
            return new Result();
        }
        return runFrom(start.x, start.y, 0);
    }

    /** Explores from feet position (x, y) on {@code layer}; one walker runs once. */
    public Result runFrom(int startX, int startY, int startLayer) {
        Result res = new Result();
        StageObject start = new StageObject(StageObject.Kind.PLAYER_START, startX, startY, -1, null);
        int gx0 = (goal.params[0] + goal.params[2]) / 2, gy0 = (goal.params[1] + goal.params[3]) / 2;
        double startDist = Math.hypot(start.x - gx0, start.y - gy0);
        double best = Double.MAX_VALUE;
        int bestState = -1;
        ArrayDeque<Integer> queue = new ArrayDeque<Integer>();
        int sx = start.x, sy = settle(start.x, start.y, startLayer);
        if (sy < 0) {
            sy = start.y;
        }
        int s0 = state(sx, sy, startLayer);
        parent[s0] = -1;
        exactX[s0] = sx;
        exactY[s0] = sy;
        queue.add(s0);
        while (!queue.isEmpty()) {
            int s = queue.poll();
            res.visited++;
            int layer = s / (gw * gh), cell = s % (gw * gh);
            int x = exactX[s], y = exactY[s];
            if (DEBUG && res.visited % 10 == 0) {
                System.out.println("pop " + x + "," + y + " L" + layer);
            }
            if (res.visited % 2 == 0) {
                res.trace.add(new int[] {x, y, layer});
            }
            double dist = Math.hypot(x - gx0, y - gy0);
            if (dist < best) {
                best = dist;
                bestState = s;
                res.closestX = x;
                res.closestY = y;
            }
            if (x >= goal.params[0] && x <= goal.params[2] && y >= goal.params[1] && y <= goal.params[3]) {
                res.reachedGoal = true;
                bestState = s;
                res.closestX = x;
                res.closestY = y;
                best = 0;
                break;
            }
            expand(s, x, y, layer, queue);
        }
        res.progress = routeProgress(res, start, gx0, gy0);
        for (int s = bestState; s >= 0; s = parent[s]) {
            int layer = s / (gw * gh), cell = s % (gw * gh);
            res.route.add(0, new int[] {exactX[s], exactY[s], layer});
        }
        return res;
    }

    private double routeProgress(Result res, StageObject start, int goalX, int goalY) {
        List<StageObject> cps = new ArrayList<StageObject>();
        for (StageObject o : stage.objects()) {
            if (o.kind == StageObject.Kind.CHECKPOINT) {
                cps.add(o);
            }
        }
        java.util.Collections.sort(cps, new java.util.Comparator<StageObject>() {
            @Override
            public int compare(StageObject a, StageObject b) {
                return a.originalId - b.originalId;
            }
        });
        res.waypoints.add(new int[] {start.x, start.y});
        for (StageObject c : cps) {
            res.waypoints.add(new int[] {c.x, c.y});
        }
        res.waypoints.add(new int[] {goalX, goalY});
        int n = res.waypoints.size();
        double[] closest = new double[n];
        java.util.Arrays.fill(closest, Double.MAX_VALUE);
        for (int s = 0; s < parent.length; s++) {
            if (parent[s] == -2) {
                continue;
            }
            for (int i = 0; i < n; i++) {
                int[] w = res.waypoints.get(i);
                closest[i] = Math.min(closest[i], Math.hypot(exactX[s] - w[0], exactY[s] - w[1]));
            }
        }
        res.waypointReached = new boolean[n];
        for (int i = 0; i < n; i++) {
            res.waypointReached[i] = closest[i] <= 48 || (i == n - 1 && res.reachedGoal) || i == 0;
        }
        if (res.reachedGoal) {
            return 1;
        }
        int reached = 0;
        for (int i = 1; i < n; i++) {
            if (res.waypointReached[i]) {
                reached++;
            }
        }
        return reached / (double) (n - 1);
    }

    private int state(int x, int y, int layer) {
        int gx = Math.max(0, Math.min(gw - 1, Math.round(x / (float) GRID)));
        int gy = Math.max(0, Math.min(gh - 1, Math.round(y / (float) GRID)));
        return layer * gw * gh + gy * gw + gx;
    }

    private void push(int from, int x, int y, int layer, ArrayDeque<Integer> queue) {
        if (x < 0 || x >= map.width() || y < 0 || y >= map.height()) {
            return;
        }
        layer = applySwitches(x, y, layer, 0);
        int s = state(x, y, layer);
        if (parent[s] == -2) {
            parent[s] = from;
            exactX[s] = x;
            exactY[s] = y;
            queue.add(s);
        }
    }

    private int applySwitches(int x, int y, int layer, int dir) {
        for (StageObject o : switches) {
            int w = o.params[0], h = o.params[1];
            if (Math.abs(x - o.x) <= w / 2 + GRID && y <= o.y && y >= o.y - h) {
                if (dir > 0) {
                    layer = o.params[2];
                } else if (dir < 0) {
                    layer = o.params[3];
                }
            }
        }
        return layer;
    }

    /** Ground under feet (x, y): the pixel at y + 1 is not empty, or a platform top is there. */
    private boolean ground(int x, int y, int layer) {
        for (int[] t : platformTops) {
            if (Math.abs(x - t[0]) <= 20 && y + 1 >= t[1] && y + 1 <= t[1] + 2) {
                return true;
            }
        }
        for (int dx = -4; dx <= 4; dx += 4) {
            if (map.solid(x + dx, y + 1, layer) != CollisionMap.EMPTY) {
                return true;
            }
        }
        return false;
    }

    /** True if the body box with feet at (x, y) overlaps SOLID. */
    private boolean blocked(int x, int y, int layer) {
        for (int yy = y - BODY_H; yy <= y; yy += 6) {
            for (int xx = x - BODY_W / 2; xx <= x + BODY_W / 2; xx += 7) {
                if (map.solid(xx, yy, layer) == CollisionMap.SOLID) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Lets feet at (x, y) drop to the first ground (at most 2000 px); -1 if it falls out or into a wall. */
    private int settle(int x, int y, int layer) {
        for (int yy = y; yy < map.height(); yy++) {
            if (blocked(x, yy, layer) && yy == y) {
                return -1;
            }
            if (ground(x, yy, layer) && map.solid(x, yy, layer) == CollisionMap.EMPTY) {
                return yy;
            }
        }
        return -1;
    }

    private void expand(int s, int x, int y, int layer, ArrayDeque<Integer> queue) {
        if (!ground(x, y, layer)) {
            int ny = settle(x, y, layer);
            if (ny >= 0) {
                push(s, x, ny, layer, queue);
            }
            return;
        }
        // Walk
        for (int dir = -1; dir <= 1; dir += 2) {
            int nx = x + dir * GRID;
            boolean done = false;
            for (int up = 0; up <= STEP_UP && !done; up++) {
                int ny = y - up;
                if (!blocked(nx, ny, layer) && ground(nx, ny, layer) && map.solid(nx, ny, layer) == CollisionMap.EMPTY) {
                    push(s, nx, ny, applySwitches(nx, ny, layer, dir), queue);
                    done = true;
                }
            }
            for (int down = 1; down <= STEP_DOWN && !done; down++) {
                int ny = y + down;
                if (!blocked(nx, ny, layer) && ground(nx, ny, layer) && map.solid(nx, ny, layer) == CollisionMap.EMPTY) {
                    push(s, nx, ny, applySwitches(nx, ny, layer, dir), queue);
                    done = true;
                }
            }
            if (!done && !blocked(nx, y, layer)) {
                // Walk off a ledge: fall
                int ny = settle(nx, y, layer);
                if (ny >= 0) {
                    push(s, nx, ny, applySwitches(nx, ny, layer, dir), queue);
                }
            }
        }
        // Jumps, in the original's units (px per 62 ms tick): jump speed 20 (Player.JUMP_SPEED 5152),
        // gravity 2 (GRAVITY 512), so about 100 px high; run speeds up to 12 px/tick.
        for (int vx = -12; vx <= 12; vx += 4) {
            arc(s, x, y, layer, vx, -20.0, G, queue);
            arc(s, x, y, layer, vx, -11.0, G, queue);
        }
        // Movers touched here
        for (StageObject o : movers) {
            if (touches(o, x, y, 8)) {
                double vx = o.params[0], vy = o.params[1];
                if (DEBUG) {
                    System.out.println("mover " + o + " from " + x + "," + y);
                }
                if (o.kind == StageObject.Kind.DASH_PANEL || (o.kind == StageObject.Kind.SPRING && o.params[3] == 1)) {
                    // Ground launch: run in its direction
                    int dir = vx >= 0 ? 1 : -1;
                    for (int k = 1; k <= 6; k++) {
                        arc(s, x + dir * 2, y - 1, layer, dir * 4 * k, -1, G, queue);
                    }
                } else {
                    // Some air control: also drift a little either way
                    arc(s, x, y - 1, layer, vx, vy, G, queue);
                    arc(s, x, y - 1, layer, vx - 4, vy, G, queue);
                    arc(s, x, y - 1, layer, vx + 4, vy, G, queue);
                }
            }
        }
        // Loops: from near the entry switch, the loop can be run to its exit (entry, top, exit come in threes)
        for (int i = 0; i + 2 < switches.size(); i++) {
            StageObject in = switches.get(i), top = switches.get(i + 1), out = switches.get(i + 2);
            if (top.params[4] != 1 || in.params[4] != 0 || out.params[4] != 0) {
                continue;
            }
            if (Math.abs(in.x - x) <= 48 && y <= in.y && y >= in.y - in.params[1]) {
                int dir = out.x > in.x ? 1 : -1;
                int ny = settle(out.x + dir * 8, out.y - 40, 0);
                if (ny >= 0) {
                    push(s, out.x + dir * 8, ny, 0, queue);
                }
            }
        }
        // Ground paths: a continuous original surface (slopes, quarter pipes, loops) can be run end
        // to end with speed; a run that ends going steeply up throws the walker upward.
        for (StagePath p : stage.groundPaths()) {
            int last = p.xs.length - 1;
            boolean near = false;
            for (int i = 0; i <= last && !near; i++) {
                near = Math.abs(p.xs[i] - x) <= 24 && Math.abs(p.ys[i] - y) <= 24;
            }
            if (!near) {
                continue;
            }
            // Springs and boost rings along the surface fire as the walker runs past
            for (StageObject o : movers) {
                if (o.kind != StageObject.Kind.DASH_PANEL && nearPolyline(p, o.x, o.y, 20)) {
                    fireInAir(s, o, o.x, o.y, layer, queue);
                }
            }
            for (int end = 0; end <= last; end += Math.max(1, last)) {
                int prev = end == 0 ? 1 : last - 1;
                int ex = p.xs[end], ey = p.ys[end];
                int dx = ex - p.xs[prev], dy = ey - p.ys[prev];
                if (dy < 0 && -dy > 2 * Math.abs(dx)) {
                    // Leaves going up a wall: fly up off its end (beside the wall)
                    for (int off = -10; off <= 10; off += 10) {
                        if (!blocked(ex + off, ey, layer)) {
                            arc(s, ex + off, ey, layer, 0, -22, G, queue);
                            arc(s, ex + off, ey, layer, off > 0 ? 3 : off < 0 ? -3 : 0, -22, G, queue);
                            break;
                        }
                    }
                } else {
                    int ny = settle(ex, ey, layer);
                    if (ny >= 0 && ny - ey < 4) {
                        push(s, ex, ny, layer, queue);
                    }
                }
            }
        }
        // Scripted paths: ride from either end to the other, then land or jump off the end;
        // standing next to a rail or water run anywhere along it catches it too
        List<StagePath> paths = stage.scriptedPaths();
        for (int i = 0; i < paths.size(); i++) {
            StagePath p = paths.get(i);
            int last = p.xs.length - 1;
            boolean atEnd = (Math.abs(p.xs[0] - x) <= 24 && Math.abs(p.ys[0] - y) <= 32)
                    || (Math.abs(p.xs[last] - x) <= 24 && Math.abs(p.ys[last] - y) <= 32);
            if (atEnd || (p.behavior != StageObject.BEHAVIOR_CORKSCREW && nearPolyline(p, x, y, 12))) {
                ride(s, p, layer, queue);
            }
        }
    }

    /**
     * Follows a ballistic arc until it lands (pushes the landing spot). At a wall it only moves
     * vertically (and keeps pushing sideways, so it gets onto a ledge above); a ceiling stops the
     * upward motion.
     */
    private void arc(int s, int x0, int y0, int layer, double vx, double vy, double g, ArrayDeque<Integer> queue) {
        arc(s, x0, y0, layer, vx, vy, g, queue, null);
    }

    /** Rides a scripted path: the walker can come off at either end, landing or jumping. */
    private void ride(int s, StagePath p, int layer, ArrayDeque<Integer> queue) {
        int last = p.xs.length - 1;
        for (int end = 0; end <= last; end += last) {
            int ex = p.xs[end], ey = p.ys[end];
            int dir = Integer.signum(ex - p.xs[end == 0 ? 1 : last - 1]);
            push(s, ex, ey, layer, queue);
            for (int vx = -12; vx <= 12; vx += 4) {
                arc(s, ex, ey - 1, layer, vx, -20, G, queue, RIDE);
            }
            arc(s, ex, ey - 1, layer, dir * 14, -6, G, queue, RIDE);
        }
    }

    /** Whether the body with feet at (x, y) touches the object's box (grown by {@code grow}); 24 px box if it has none. */
    private static boolean touches(StageObject o, int x, int y, int grow) {
        int bx, by, bw, bh;
        if (o.boxW > 0 && o.boxH > 0) {
            bx = o.x + o.boxX - grow;
            by = o.y + o.boxY - grow;
            bw = o.boxW + 2 * grow;
            bh = o.boxH + 2 * grow;
        } else {
            bx = o.x - 12 - grow;
            by = o.y - 20 - grow;
            bw = 24 + 2 * grow;
            bh = 24 + 2 * grow;
        }
        return x + BODY_W / 2 > bx && x - BODY_W / 2 < bx + bw && y >= by && y - BODY_H < by + bh;
    }

    private static boolean nearPolyline(StagePath p, int x, int y, double r) {
        for (int i = 0; i < p.segments(); i++) {
            double ax = p.xs[i], ay = p.ys[i], bx = p.xs[i + 1], by = p.ys[i + 1];
            double dx = bx - ax, dy = by - ay, len2 = dx * dx + dy * dy;
            double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / len2));
            if (Math.hypot(ax + t * dx - x, ay + t * dy - y) <= r) {
                return true;
            }
        }
        return false;
    }

    /** Fires an air mover (spring or boost ring touched in the air) once per walk. */
    private void fireInAir(int s, StageObject o, int x, int y, int layer, ArrayDeque<Integer> queue) {
        int i = movers.indexOf(o);
        if (firedInAir[i]) {
            return;
        }
        firedInAir[i] = true;
        double vx = o.params[0], vy = o.params[1];
        // Start from the mover itself, feet a little above its origin (the original snaps the player to
        // the top of the spring's box), nudged out of any wall it sits on
        int sx = o.x, sy = o.y - 12;
        search:
        for (int r = 0; r <= 24; r += 4) {
            for (int[] d : new int[][] {{0, 0}, {-r, 0}, {r, 0}, {0, -r}, {-r, -r}, {r, -r}, {0, r}}) {
                if (!blocked(o.x + d[0], o.y - 12 + d[1], layer)) {
                    sx = o.x + d[0];
                    sy = o.y - 12 + d[1];
                    break search;
                }
            }
        }
        if (DEBUG) {
            System.out.println("fire " + o + " from " + sx + "," + sy);
        }
        arc(s, sx, sy, layer, vx, vy, G, queue, o);
        arc(s, sx, sy, layer, vx - 4, vy, G, queue, o);
        arc(s, sx, sy, layer, vx + 4, vy, G, queue, o);
    }

    private void arc(int s, int x0, int y0, int layer, double vx, double vy, double g, ArrayDeque<Integer> queue, StageObject launcher) {
        boolean riding = launcher == RIDE;
        double x = x0, y = y0;
        int dir = vx > 0 ? 1 : vx < 0 ? -1 : 0;
        if (blocked(x0, y0, layer)) {
            return;
        }
        for (int t = 0; t < 200; t++) {
            double nx = x + vx, ny = y + vy;
            int steps = (int) Math.ceil(Math.max(Math.abs(nx - x), Math.abs(ny - y)) / 2.0);
            steps = Math.max(1, steps);
            double sx = (nx - x) / steps, sy = (ny - y) / steps;
            for (int k = 0; k < steps; k++) {
                double cx = x + sx, cy = y + sy;
                int ix = (int) Math.round(cx), iy = (int) Math.round(cy);
                if (ix < 0 || ix >= map.width() || iy >= map.height()) {
                    return;
                }
                if (iy < BODY_H) {
                    // Above the map top: treat as a ceiling
                    sy = Math.max(0, sy);
                    vy = Math.max(0, vy);
                    cy = y;
                    iy = (int) Math.round(cy);
                }
                layer = applySwitches(ix, iy, layer, dir);
                for (StageObject o : movers) {
                    if (o != launcher && o.kind != StageObject.Kind.DASH_PANEL && !(o.kind == StageObject.Kind.SPRING && o.params[3] == 1)
                            && touches(o, ix, iy, 2)) {
                        fireInAir(s, o, o.x, o.y, layer, queue);
                        return;
                    }
                }
                if (sy > 0 && !riding) {
                    for (StagePath sp : stage.scriptedPaths()) {
                        if (sp.behavior != StageObject.BEHAVIOR_CORKSCREW && nearPolyline(sp, ix, iy, 4)) {
                            ride(s, sp, layer, queue);
                            return;
                        }
                    }
                }
                if (blocked(ix, iy, layer)) {
                    if (!blocked((int) Math.round(x), iy, layer)) {
                        // Wall: no horizontal motion this step (keep pushing, like holding the d-pad)
                        cx = x;
                        ix = (int) Math.round(cx);
                    } else if (sy < 0 && !blocked(ix, (int) Math.round(y), layer)) {
                        // Ceiling
                        sy = 0;
                        vy = 0;
                        cy = y;
                        iy = (int) Math.round(cy);
                    } else {
                        if (sy > 0) {
                            // Falling onto something: land on its top if there is one
                            for (int yy = (int) Math.round(y); yy <= iy; yy++) {
                                if (blocked(ix, yy, layer)) {
                                    break;
                                }
                                if (ground(ix, yy, layer) && map.solid(ix, yy, layer) == CollisionMap.EMPTY) {
                                    push(s, ix, yy, layer, queue);
                                    return;
                                }
                            }
                        }
                        return;
                    }
                }
                if (sy > 0 && ground(ix, iy, layer) && map.solid(ix, iy, layer) == CollisionMap.EMPTY) {
                    push(s, ix, iy, layer, queue);
                    return;
                }
                x = cx;
                y = cy;
            }
            vy = Math.min(vy + g, 18);
        }
    }
}
