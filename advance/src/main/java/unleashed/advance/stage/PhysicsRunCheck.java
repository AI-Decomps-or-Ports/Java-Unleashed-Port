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
        int jumpHold = 0, dashPhase = 0, boostHold = 0, backOff = 0, tries = 0;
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
            p.setBoostEnergy(p.boostEnergyMax());
            p.update(buttons, map);
            int x = p.x(), y = p.y();
            if (f % 4 == 0) {
                res.trail.add(new int[] {x, y, p.layer()});
            }
            if (p.hasEvent(PlayerEvent.HIT_WALL) && p.isOnGround() && jumpHold == 0 && dashPhase == 0) {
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
            if (p.isOnGround() && jumpHold == 0 && dashPhase == 0) {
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
                    default: dir = -dir; tries = 0; break;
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

    private static boolean overlaps(int[] box, int x, int y, int w, int h) {
        return box[0] < x + w && box[0] + box[2] > x && box[1] < y + h && box[1] + box[3] > y;
    }
}
