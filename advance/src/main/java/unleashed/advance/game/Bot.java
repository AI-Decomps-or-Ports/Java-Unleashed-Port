package unleashed.advance.game;

import java.util.List;
import unleashed.advance.physics.Buttons;
import unleashed.advance.physics.Player;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.StageObject;

/**
 * A scripted player for desktop tests: holds a direction (along a route, such as the
 * ReachabilityWalker's, when given one), jumps at walls and gaps on flat ground, boosts when slow,
 * homes in the air when something is ahead, and when stuck for 2 s tries a spin dash, a run-up,
 * then the other way. A poor player, but it plays through the real runner (objects, rides, deaths).
 */
public final class Bot {
    private final AdvanceStage s;
    private final List<int[]> route;
    private int dir = 1, routeAt;
    private int jumpHold, dashPhase, backOff, boostHold, tries;
    private int anchorX, anchorY, anchorFrame, frame;
    private boolean jumpWas;
    private int launchFrames;

    public Bot(AdvanceStage s, List<int[]> route) {
        this.s = s;
        this.route = route;
        Player p = s.player();
        anchorX = p.x();
        anchorY = p.y();
        dir = p.facingLeft() ? -1 : 1;
    }

    /** The buttons for the next update. */
    public int buttons() {
        frame++;
        Player p = s.player();
        int x = p.x(), y = p.y();
        if (route != null && route.size() > 1) {
            for (int k = routeAt; k < Math.min(route.size(), routeAt + 80); k++) {
                int[] q = route.get(k);
                if (Math.abs(q[0] - x) <= 24 && Math.abs(q[1] - y) <= 32) routeAt = k;
            }
            int[] target = route.get(Math.min(route.size() - 1, routeAt + 2));
            if (p.hasEvent(unleashed.advance.physics.PlayerEvent.LAUNCHED) || p.hasEvent(unleashed.advance.physics.PlayerEvent.BOUNCED)) {
                launchFrames = 45;
                if (p.velX() != 0) dir = p.velX() > 0 ? 1 : -1;
            }
            if (launchFrames > 0) launchFrames--;
            // keep the direction on slopes and loops and while flying from a launcher
            boolean steer = backOff == 0 && launchFrames == 0 && (!p.isOnGround() || flat(p)) && s.ride() == 0;
            if (Math.abs(target[0] - x) > 4 && steer) dir = target[0] > x ? 1 : -1;
            if (p.isOnGround() && flat(p) && jumpHold == 0 && dashPhase == 0 && target[1] < y - 24 && Math.abs(target[0] - x) < 48) {
                jumpHold = 20;
            }
        }
        int b = (backOff > 0 ? -dir : dir) > 0 ? Buttons.RIGHT : Buttons.LEFT;
        if (jumpHold > 0) {
            b |= Buttons.JUMP;
            jumpHold--;
        }
        if (dashPhase > 0) {
            b = Buttons.DOWN | (dashPhase % 6 < 3 && dashPhase > 6 ? Buttons.JUMP : 0);
            dashPhase--;
        }
        if (boostHold > 0) {
            b |= Buttons.BOOST;
            boostHold--;
        }
        if (p.isOnGround() && Math.abs(p.groundSpeed()) < 5 * 256 && dashPhase == 0 && p.boostEnergy() > 100) b |= Buttons.BOOST;
        // in the air, falling, with nothing under: try the homing attack / air dash once
        if (!p.isOnGround() && p.velY() > 256 && !jumpWas && s.ride() == 0 && frame % 30 == 0) b |= Buttons.JUMP;
        // grinding a rail that dips: jump off now and then (the speed swings back and forth otherwise)
        if (s.ride() == 1 && Math.abs(s.rideSpeed()) < 1.0 && frame % 20 == 0) b |= Buttons.JUMP;
        jumpWas = (b & Buttons.JUMP) != 0;
        // look ahead: jump at walls and gaps on flat ground
        CollisionMap map = s.collision();
        if (p.isOnGround() && flat(p) && jumpHold == 0 && dashPhase == 0) {
            boolean wall = false, gap = true;
            for (int k = 8; k <= 20 && !wall; k += 4) {
                for (int h = 8; h <= 24; h += 8) {
                    if (map.solid(x + dir * k, y - h, p.layer()) == CollisionMap.SOLID) wall = true;
                }
            }
            for (int k = 24; k <= 40 && gap; k += 16) {
                for (int d = 0; d <= 64 && gap; d += 2) {
                    if (map.solid(x + dir * k, y + d, p.layer()) != CollisionMap.EMPTY) gap = false;
                }
            }
            for (Thing t : s.things) {
                StageObject.Kind k = t.o.kind;
                if ((k == StageObject.Kind.SPRING || k == StageObject.Kind.DASH_PANEL) && (t.px() - x) * dir >= 0
                        && Math.abs(t.px() - x) <= 48 && Math.abs(t.py() - y) <= 32) {
                    gap = false;
                    wall = false;
                }
            }
            if ((wall && Math.abs(p.groundSpeed()) < 4 * 256) || gap) jumpHold = 20;
        }
        // stuck: no 32 px of progress in 2 s
        // progress: 48 px sideways, or 96 up or down (jumping on the spot against a wall is not progress)
        if (Math.abs(x - anchorX) > 48 || Math.abs(y - anchorY) > 96 || p.isDead()) {
            anchorX = x;
            anchorY = y;
            anchorFrame = frame;
            if (!p.isDead()) tries = 0;
        } else if (frame - anchorFrame > 150 && (p.isOnGround() || frame - anchorFrame > 400)) {
            anchorFrame = frame;
            tries++;
            switch (tries) {
                case 1: dashPhase = 40; break;
                case 2: boostHold = 90; jumpHold = 0; break;
                case 3: backOff = 50; break;
                default:
                    if (route == null) dir = -dir;
                    tries = 0;
                    break;
            }
        }
        if (backOff > 0 && --backOff == 0) boostHold = 90;
        return b;
    }

    private static boolean flat(Player p) {
        int a = p.angle() & 255;
        return a <= 16 || a >= 240;
    }
}
