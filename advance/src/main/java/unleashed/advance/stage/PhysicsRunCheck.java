package unleashed.advance.stage;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.physics.Buttons;
import unleashed.advance.physics.Player;
import unleashed.advance.physics.PlayerEvent;
import unleashed.advance.physics.Tuning;

/**
 * Drives the real Advance {@link Player} through a stage with a simple bot, as a test of the
 * collision maps: hold a direction, jump at walls and gaps ahead, and when it makes no progress
 * for 2 s try a spin dash, then a boost, then a run-up from 50 frames back, then turn around. It plays the stage's objects the way a runner would (a minimal stand-in
 * for the real runner): springs, dash panels and boost rings launch the player (original speeds
 * converted with {@link #toAdvance}), layer switches set the layer, scripted paths carry the player
 * from end to end, platform objects are one-way tops, deadly floors and pits kill (the bot then
 * respawns at the last checkpoint). Enemies are ignored (Sonic homes or boosts through them).
 */
public final class PhysicsRunCheck {
    public static final class Result {
        public boolean reachedGoal;
        public int frames, deaths;
        /** Fraction of the checkpoints and goal touched (as ReachabilityWalker.Result.progress). */
        public double progress;
        public final List<int[]> waypoints = new ArrayList<int[]>();
        public boolean[] waypointReached;
        /** Feet positions every 4 frames: x, y, layer. */
        public final List<int[]> trail = new ArrayList<int[]>();
        public int endX, endY;
        public String note = "";
    }

    private PhysicsRunCheck() {}

    /**
     * Converts an original speed (pixels per 62 ms tick, with the original's gravity of 2 px per
     * tick squared) to Q8 px per 60 Hz frame for an engine with gravity {@code t.gravity}, keeping
     * the original's heights and distances: v * sqrt(g_advance / g_original).
     */
    public static int toAdvance(int pxPerTick, Tuning t) {
        double k = Math.sqrt((t.gravity / 256.0) / 2.0);
        return (int) Math.round(pxPerTick * k * 256.0);
    }

    public static Result run(Stage stage, int maxFrames) {
        return run(stage, maxFrames, null);
    }

    /**
     * Like {@link #run(Stage, int)}, but steers along {@code route} (feet points, such as the
     * ReachabilityWalker's route to the goal): it holds the direction of the route point a little
     * ahead of the furthest one reached, and jumps when that point is clearly higher. This tests
     * whether the real engine can follow what the crude walker found.
     */
    public static Result run(Stage stage, int maxFrames, List<int[]> route) {
        return run(stage, maxFrames, route, true);
    }

    /** As above; {@code boostWhenSlow}: hold BOOST on the ground below 5 px/frame (with a full gauge). */
    public static Result run(Stage stage, int maxFrames, List<int[]> route, boolean boostWhenSlow) {
        Result res = new Result();
        Tuning t = Tuning.advance();
        Player p = new Player(t);
        final CollisionMap base = stage.collision();
        final List<int[]> tops = new ArrayList<int[]>();
        List<StageObject> movers = new ArrayList<StageObject>(), switches = new ArrayList<StageObject>(),
                deadly = new ArrayList<StageObject>(), checkpoints = new ArrayList<StageObject>();
        StageObject goal = stage.first(StageObject.Kind.GOAL), start = stage.first(StageObject.Kind.PLAYER_START);
        for (StageObject o : stage.objects()) {
            switch (o.kind) {
                case SPRING: case DASH_PANEL: case BOOST_RING: movers.add(o); break;
                case LAYER_SWITCH: switches.add(o); break;
                case CHECKPOINT: checkpoints.add(o); break;
                case HAZARD:
                    if (o.params[0] != StageObject.HAZARD_TOUCH) {
                        deadly.add(o);
                    }
                    break;
                case PLATFORM: tops.add(new int[] {o.x - 20, o.y - 2, 40}); break;
                default: break;
            }
        }
        CollisionMap map = new CollisionMap() {
            @Override public int width() { return base.width(); }
            @Override public int height() { return base.height(); }
            @Override public int solid(int x, int y, int layer) {
                int v = base.solid(x, y, layer);
                if (v == EMPTY) {
                    for (int[] r : tops) {
                        if (x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + 6) {
                            return TOP_ONLY;
                        }
                    }
                }
                return v;
            }
        };
        res.waypoints.add(new int[] {start.x, start.y});
        for (StageObject c : checkpoints) {
            res.waypoints.add(new int[] {c.x, c.y});
        }
        res.waypoints.add(new int[] {(goal.params[0] + goal.params[2]) / 2, (goal.params[1] + goal.params[3]) / 2});
        res.waypointReached = new boolean[res.waypoints.size()];
        res.waypointReached[0] = true;

        p.spawn(start.x, start.y);
        p.setLayer(0);
        int respawnX = start.x, respawnY = start.y;
        int dir = 1;
        int[] moverCooldown = new int[movers.size()];
        int jumpHold = 0, dashPhase = 0, boostHold = 0, backOff = 0, tries = 0, routeAt = 0;
        int anchorX = start.x, anchorY = start.y, anchorFrame = 0;
        int riding = -1;
        double rideAt = 0;
        int rideDir = 1;
        int[] box = new int[4];
        List<StagePath> paths = stage.scriptedPaths();
        int[] pathCooldown = new int[paths.size()];
        for (int f = 0; f < maxFrames; f++) {
            res.frames = f;
            // ---- riding a scripted path
            if (riding >= 0) {
                StagePath sp = paths.get(riding);
                rideAt += 6.0 * rideDir;
                double len = sp.length();
                if (rideAt <= 0 || rideAt >= len) {
                    int end = rideAt <= 0 ? 0 : sp.xs.length - 1;
                    int prev = end == 0 ? 1 : end - 1;
                    double dx = sp.xs[end] - sp.xs[prev], dy = sp.ys[end] - sp.ys[prev];
                    double dl = Math.max(1, Math.hypot(dx, dy));
                    p.spawn(sp.xs[end], sp.ys[end] - 2);
                    p.update(0, map);
                    p.launch((int) (dx / dl * 6 * 256), (int) (Math.min(0, dy / dl) * 6 * 256));
                    pathCooldown[riding] = 90;
                    riding = -1;
                } else {
                    continue;
                }
            }
            // ---- bot input
            if (route != null && route.size() > 1) {
                int cx = p.x(), cy = p.y();
                for (int k = routeAt; k < Math.min(route.size(), routeAt + 80); k++) {
                    int[] q = route.get(k);
                    if (Math.abs(q[0] - cx) <= 24 && Math.abs(q[1] - cy) <= 32) {
                        routeAt = k;
                    }
                }
                int[] target = route.get(Math.min(route.size() - 1, routeAt + 1));
                if (Math.abs(target[0] - cx) > 4 && backOff == 0) {
                    dir = target[0] > cx ? 1 : -1;
                }
                if (p.isOnGround() && flat(p) && jumpHold == 0 && dashPhase == 0 && target[1] < cy - 24 && Math.abs(target[0] - cx) < 48) {
                    jumpHold = 20;
                }
            }
            int buttons = (backOff > 0 ? -dir : dir) > 0 ? Buttons.RIGHT : Buttons.LEFT;
            if (jumpHold > 0) {
                buttons |= Buttons.JUMP;
                jumpHold--;
            }
            if (dashPhase > 0) {
                // spin dash: crouch, tap jump 4 times, release
                buttons = Buttons.DOWN | (dashPhase % 6 < 3 && dashPhase > 6 ? Buttons.JUMP : 0);
                dashPhase--;
            }
            if (boostHold > 0) {
                buttons |= Buttons.BOOST;
                boostHold--;
            }
            // Unleashed's day stages are built for the boost: use it to get up to speed on the ground
            if (boostWhenSlow && p.isOnGround() && Math.abs(p.groundSpeed()) < 5 * 256 && dashPhase == 0) {
                buttons |= Buttons.BOOST;
            }
            p.setBoostEnergy(p.boostEnergyMax());
            p.update(buttons, map);
            int x = p.x(), y = p.y();
            if (f % 4 == 0) {
                res.trail.add(new int[] {x, y, p.layer()});
            }
            if (p.hasEvent(PlayerEvent.HIT_WALL) && p.isOnGround() && flat(p) && jumpHold == 0 && dashPhase == 0) {
                jumpHold = 18;
            }
            // ---- objects
            p.getHitbox(box);
            for (int i = 0; i < movers.size(); i++) {
                if (moverCooldown[i] > 0) {
                    moverCooldown[i]--;
                    continue;
                }
                StageObject o = movers.get(i);
                boolean hasBox = o.boxW > 0 && o.boxH > 0;
                if (hasBox ? overlaps(box, o.x + o.boxX - 2, o.y + o.boxY - 2, o.boxW + 4, o.boxH + 4)
                        : overlaps(box, o.x - 12, o.y - 20, 24, 24)) {
                    int vx = toAdvance(o.params[0], t), vy = toAdvance(o.params[1], t);
                    if (o.kind == StageObject.Kind.SPRING) {
                        p.bounce(vx, vy, true);
                    } else {
                        p.launch(vx, vy);
                    }
                    if (vx != 0) {
                        dir = vx > 0 ? 1 : -1;
                    }
                    moverCooldown[i] = 20;
                }
            }
            for (StageObject o : switches) {
                if (Math.abs(x - o.x) <= o.params[0] / 2 && y <= o.y && y >= o.y - o.params[1]
                        && (o.params[4] == 0 || p.isOnGround())) {
                    if (p.velX() > 0) {
                        p.setLayer(o.params[2]);
                    } else if (p.velX() < 0) {
                        p.setLayer(o.params[3]);
                    }
                }
            }
            for (int i = 0; i < paths.size(); i++) {
                if (pathCooldown[i] > 0) {
                    pathCooldown[i]--;
                    continue;
                }
                StagePath sp = paths.get(i);
                int last = sp.xs.length - 1;
                if (Math.abs(x - sp.xs[0]) <= 16 && Math.abs(y - sp.ys[0]) <= 24) {
                    riding = i;
                    rideAt = 0;
                    rideDir = 1;
                } else if (Math.abs(x - sp.xs[last]) <= 16 && Math.abs(y - sp.ys[last]) <= 24) {
                    riding = i;
                    rideAt = sp.length();
                    rideDir = -1;
                }
            }
            for (int i = 1; i < res.waypoints.size(); i++) {
                int[] w = res.waypoints.get(i);
                if (!res.waypointReached[i] && Math.hypot(x - w[0], y - w[1]) <= 48) {
                    res.waypointReached[i] = true;
                    if (i < res.waypoints.size() - 1) {
                        respawnX = w[0];
                        respawnY = w[1];
                    }
                }
            }
            if (x >= goal.params[0] && x <= goal.params[2] && y >= goal.params[1] && y <= goal.params[3]) {
                res.reachedGoal = true;
                res.note = "goal";
                break;
            }
            boolean dies = p.isDead();
            for (StageObject o : deadly) {
                int w = o.params[1], h = o.params[2];
                if (x >= o.x - w / 2 && x <= o.x + w / 2 && y >= o.y - h - 2 && y <= o.y) {
                    dies = true;
                }
            }
            if (dies) {
                res.deaths++;
                if (res.deaths > 30) {
                    res.note = "too many deaths";
                    break;
                }
                p = new Player(t);
                p.spawn(respawnX, respawnY - 4);
                p.setLayer(0);
                anchorFrame = f;
                continue;
            }
            // ---- look ahead: jump at walls and gaps
            if (p.isOnGround() && flat(p) && jumpHold == 0 && dashPhase == 0) {
                boolean wall = false, gap = true;
                for (int k = 8; k <= 20 && !wall; k += 4) {
                    for (int h = 8; h <= 24; h += 8) {
                        if (map.solid(x + dir * k, y - h, p.layer()) == CollisionMap.SOLID) {
                            wall = true;
                        }
                    }
                }
                for (int k = 24; k <= 40 && gap; k += 16) {
                    for (int d = 0; d <= 64 && gap; d += 2) {
                        if (map.solid(x + dir * k, y + d, p.layer()) != CollisionMap.EMPTY) {
                            gap = false;
                        }
                    }
                }
                // A spring or dash panel just ahead does the job itself
                for (StageObject o : movers) {
                    if ((o.x - x) * dir >= 0 && Math.abs(o.x - x) <= 48 && Math.abs(o.y - y) <= 32) {
                        gap = false;
                        wall = false;
                    }
                }
                if ((wall && Math.abs(p.groundSpeed()) < 4 * 256) || gap) {
                    jumpHold = 20;
                }
            }
            // ---- stuck handling: no 32 px of progress in 2 s
            if (Math.abs(x - anchorX) + Math.abs(y - anchorY) > 32) {
                anchorX = x;
                anchorY = y;
                anchorFrame = f;
                tries = 0;
            } else if (f - anchorFrame > 120 && p.isOnGround()) {
                anchorFrame = f;
                tries++;
                switch (tries) {
                    case 1: dashPhase = 40; break;
                    case 2: boostHold = 90; jumpHold = 0; break;
                    case 3: backOff = 50; break;
                    default:
                        if (route == null) {
                            dir = -dir;
                        }
                        tries = 0;
                        break;
                }
            }
            if (backOff > 0) {
                backOff--;
                if (backOff == 0) {
                    boostHold = 90;
                }
            }
        }
        res.endX = p.x();
        res.endY = p.y();
        int reached = 0;
        for (int i = 1; i < res.waypointReached.length; i++) {
            if (res.waypointReached[i]) {
                reached++;
            }
        }
        res.progress = res.reachedGoal ? 1 : reached / (double) (res.waypointReached.length - 1);
        return res;
    }

    /** Result of running one loop: did the player come out on the exit side. */
    public static final class LoopResult {
        public int entryX, entryY, exitX, exitY;
        public boolean passed;
        public int frames, maxLayer, endX, endY;
        public int speedQ8;
        public final List<int[]> trail = new ArrayList<int[]>();
    }

    /**
     * Runs every loop of the stage with the real Player: start on the entry floor 40 to 120 px
     * before the loop's entry switch, set the ground speed toward the loop, hold the direction and play
     * the layer switches; passed = the player went through layer 1 (so it ran the loop) and its
     * feet reach the exit switch's x within 40 px of its floor.
     * Tries ground speeds 7, 9 and 11 px/frame and keeps the first that passes.
     */
    public static List<LoopResult> runLoops(Stage stage) {
        List<LoopResult> out = new ArrayList<LoopResult>();
        List<StageObject> sw = new ArrayList<StageObject>();
        for (StageObject o : stage.objects()) {
            if (o.kind == StageObject.Kind.LAYER_SWITCH) {
                sw.add(o);
            }
        }
        for (int i = 0; i + 2 < sw.size(); i += 3) {
            StageObject in = sw.get(i), out2 = sw.get(i + 2);
            LoopResult best = null;
            for (int speed = 5; speed <= 11; speed += 2) {
                LoopResult r = runLoop(stage, sw, in, out2, Tuning.q(speed));
                best = r;
                if (r.passed) {
                    break;
                }
            }
            out.add(best);
        }
        return out;
    }

    private static LoopResult runLoop(Stage stage, List<StageObject> switches, StageObject in, StageObject exit, int speed) {
        LoopResult r = new LoopResult();
        CollisionMap map = stage.collision();
        int dir = exit.x > in.x ? 1 : -1;
        int floorY = in.y - 8;
        r.entryX = in.x;
        r.entryY = floorY;
        r.exitX = exit.x;
        r.exitY = exit.y - 8;
        r.speedQ8 = speed;
        // Start on the loop's own ground path, about 100 px before the point where it starts rising
        int[] startPt = pointBefore(stage, in.params[5], in.params[6], 100);
        Player p = null;
        if (startPt != null) {
            Player q = new Player(Tuning.advance());
            q.spawn(startPt[0], startPt[1] + 1);
            q.setLayer(0);
            for (int f = 0; f < 30; f++) {
                q.update(0, map);
            }
            if (q.isOnGround()) {
                p = q;
            }
        }
        if (p == null) {
            r.endX = in.x;
            r.endY = floorY;
            return r;
        }
        p.launch(dir * speed, 0);
        for (int f = 0; f < 600; f++) {
            p.update(dir > 0 ? Buttons.RIGHT : Buttons.LEFT, map);
            int x = p.x(), y = p.y();
            r.trail.add(new int[] {x, y, p.layer()});
            for (StageObject o : switches) {
                if (Math.abs(x - o.x) <= o.params[0] / 2 && y <= o.y && y >= o.y - o.params[1]
                        && (o.params[4] == 0 || p.isOnGround())) {
                    if (p.velX() > 0) {
                        p.setLayer(o.params[2]);
                    } else if (p.velX() < 0) {
                        p.setLayer(o.params[3]);
                    }
                }
            }
            r.maxLayer = Math.max(r.maxLayer, p.layer());
            r.frames = f;
            r.endX = x;
            r.endY = y;
            if ((x - exit.x) * dir >= 0 && Math.abs(y - r.exitY) <= 40 && r.maxLayer == 1) {
                r.passed = true;
                break;
            }
            if (p.isDead()) {
                break;
            }
        }
        return r;
    }

    /** The point {@code back} px before vertex (vx, vy) along the ground path that has it, or null. */
    private static int[] pointBefore(Stage stage, int vx, int vy, double back) {
        for (StagePath gp : stage.groundPaths()) {
            for (int i = 0; i < gp.xs.length; i++) {
                if (gp.xs[i] == vx && gp.ys[i] == vy) {
                    double left = back;
                    int k = i;
                    double x = vx, y = vy;
                    while (k > 0 && left > 0) {
                        double dx = gp.xs[k - 1] - x, dy = gp.ys[k - 1] - y, l = Math.hypot(dx, dy);
                        if (l >= left) {
                            x += dx / l * left;
                            y += dy / l * left;
                            left = 0;
                        } else {
                            x = gp.xs[k - 1];
                            y = gp.ys[k - 1];
                            left -= l;
                            k--;
                        }
                    }
                    return new int[] {(int) Math.round(x), (int) Math.round(y)};
                }
            }
        }
        return null;
    }

    /**
     * How far along {@code route} (feet points, e.g. the ReachabilityWalker's route) the trail came:
     * the route length up to the furthest route point that some trail point passed within 40 px
     * of, divided by the route length (0..1).
     */
    public static double alongRoute(List<int[]> route, List<int[]> trail) {
        if (route.size() < 2) {
            return 0;
        }
        double[] at = new double[route.size()];
        for (int i = 1; i < route.size(); i++) {
            at[i] = at[i - 1] + Math.hypot(route.get(i)[0] - route.get(i - 1)[0], route.get(i)[1] - route.get(i - 1)[1]);
        }
        int best = 0;
        for (int i = route.size() - 1; i > 0 && best == 0; i--) {
            int[] r = route.get(i);
            for (int[] t : trail) {
                if (Math.abs(t[0] - r[0]) <= 40 && Math.abs(t[1] - r[1]) <= 40) {
                    best = i;
                    break;
                }
            }
        }
        return at[best] / Math.max(1, at[route.size() - 1]);
    }

    /** On ground no steeper than about 22 degrees (the bot never jumps off slopes, walls or loops). */
    private static boolean flat(Player p) {
        int a = p.angle() & 255;
        return a <= 16 || a >= 240;
    }

    private static boolean overlaps(int[] box, int x, int y, int w, int h) {
        return box[0] < x + w && box[0] + box[2] > x && box[1] < y + h && box[1] + box[3] > y;
    }
}
