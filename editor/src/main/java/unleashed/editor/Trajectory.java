package unleashed.editor;

import java.util.ArrayList;
import java.util.List;
import unleashed.advance.physics.Player;
import unleashed.advance.physics.Tuning;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.PhysicsRunCheck;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;

/**
 * Where a spring, dash panel or boost ring sends Sonic: the launch the Advance runner makes
 * (AdvanceStage.fireLauncher: the original's speeds converted by {@link PhysicsRunCheck#toAdvance},
 * no air drag until landing, boost rings with the no-gravity flags in a straight line) played
 * with the real {@link Player} physics on the built stage's collision, without pressing anything,
 * until Sonic lands, leaves the stage or 3 seconds pass. Other objects on the way (another spring,
 * a platform) are not simulated, so a chain shows its first jump only.
 */
public final class Trajectory {
    /** How a predicted launch ends. */
    public enum End { LANDED, OUT_OF_STAGE, FELL, WALL, TIMEOUT }

    /** The predicted flight: feet points (stage px), one per frame, and how it ends. */
    public static final class Flight {
        public final List<int[]> points = new ArrayList<int[]>();
        public End end = End.TIMEOUT;
        /** The launcher it starts from (stage px). */
        public int fromX, fromY;
        public Kind kind;

        public int[] last() {
            return points.isEmpty() ? new int[] {fromX, fromY} : points.get(points.size() - 1);
        }
    }

    /** Longest prediction (frames). */
    public static final int MAX_FRAMES = 180;

    private Trajectory() {}

    /** The flights of every launcher of a built stage. */
    public static List<Flight> all(Stage stage) {
        List<Flight> out = new ArrayList<Flight>();
        Tuning t = Tuning.unleashed();
        for (StageObject o : stage.objects()) {
            if (o.kind == Kind.SPRING || o.kind == Kind.DASH_PANEL || o.kind == Kind.BOOST_RING) out.add(of(stage, o, t));
        }
        return out;
    }

    static int tickSpeedToFrame(int q8PerTick) {
        return q8PerTick * 1000 / 62 / 60;
    }

    /** The flight of one launcher. */
    public static Flight of(Stage stage, StageObject o, Tuning tuning) {
        Flight f = new Flight();
        f.fromX = o.x;
        f.fromY = o.y;
        f.kind = o.kind;
        CollisionMap map = stage.collision();
        Player p = new Player(tuning);
        int vx = PhysicsRunCheck.toAdvance(o.param(0, 0), tuning), vy = PhysicsRunCheck.toAdvance(o.param(1, 0), tuning);
        boolean ground = false;
        if (o.kind == Kind.SPRING) {
            if (o.param(3, 0) != 0) {
                p.spawn(o.x, o.y);
                settle(p, map);
                ground = p.isOnGround();
                p.bounce(vx, 0, true);
            } else {
                p.setAirborne(o.x << 8, (o.y - 2) << 8, 0, 0, false);
                p.bounce(vx, vy, true);
            }
        } else if (o.kind == Kind.DASH_PANEL) {
            p.spawn(o.x, o.y);
            settle(p, map);
            ground = true;
            if (p.isOnGround() && vy == 0) p.launch(vx, 0);
            else p.launch(vx, vy);
        } else {
            int cx = o.boxW > 0 ? o.x + o.boxX + o.boxW / 2 : o.x, cy = o.boxH > 0 ? o.y + o.boxY + o.boxH / 2 : o.y - 12;
            p.setAirborne(cx << 8, (cy + p.hitHeight() / 2) << 8, 0, 0, false);
            if (o.param(3, 0) == 1) {
                p.launchStraight(tickSpeedToFrame(o.param(0, 0) << 8), tickSpeedToFrame(o.param(1, 0) << 8), MAX_FRAMES);
            } else {
                p.launch(vx, vy);
            }
        }
        int w = stage.width(), h = stage.height();
        int stillFrames = 0, lastX = p.x(), lastY = p.y();
        for (int i = 0; i < MAX_FRAMES; i++) {
            p.update(0, map);
            int x = p.x(), y = p.y();
            f.points.add(new int[] {x, y});
            // past an edge (the stage's walls and ceiling stop the physics there: the head is ~30 px above the feet)
            if (x < 8 || x >= w - 8 || y < 34) {
                f.end = End.OUT_OF_STAGE;
                return f;
            }
            if (y >= h || p.isDead()) {
                f.end = End.FELL;
                return f;
            }
            // landed: back on the ground after leaving it (or, for ground launchers, slowed down)
            if (p.isOnGround() && i > 2 && (!ground || Math.abs(p.groundSpeed()) < 256)) {
                f.end = End.LANDED;
                if (!ground) return f;
            }
            if (!p.isOnGround()) ground = false;
            stillFrames = x == lastX && y == lastY ? stillFrames + 1 : 0;
            if (stillFrames > 8) {
                f.end = End.WALL;
                return f;
            }
            lastX = x;
            lastY = y;
        }
        if (f.end != End.LANDED) f.end = End.TIMEOUT;
        return f;
    }

    private static void settle(Player p, CollisionMap map) {
        for (int i = 0; i < 6 && !p.isOnGround(); i++) p.update(0, map);
    }
}
