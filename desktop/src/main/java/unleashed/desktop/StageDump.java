package unleashed.desktop;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.PhysicsRunCheck;
import unleashed.advance.stage.ReachabilityWalker;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageLoader;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StagePath;

/**
 * Writes a whole-stage PNG of an Advance stage: the original tiles, the collision layers, the
 * scripted paths, the objects and the reachability walker's route. Output goes under /tmp only
 * (the images show game art, which must not end up in the repository).
 *
 * <pre>
 * desktop stage-dump --jar game.jar | --data folder [--level n ...] [--out /tmp/dir] [--no-walk] [--crop px]
 * </pre>
 * Without --level it dumps every day stage. Colours: layer-0-only ground red, layer-1-only green,
 * ground on both layers cyan (SOLID) or yellow (TOP_ONLY); scripted paths magenta (rail),
 * orange (corkscrew), blue (water run); layer switches white; the walker's route white dots;
 * the physics bot's trail orange (layer 0) / green (layer 1).
 */
public final class StageDump {
    private StageDump() {}

    public static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        String jar = null;
        String out = "/tmp/stage-dump";
        java.util.List<Integer> levels = new java.util.ArrayList<>();
        boolean walk = true;
        int physicsFrames = 60 * 60 * 4;
        int crop = 1400;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--jar":
                case "--data": jar = args[++i]; break;
                case "--level": levels.add(Integer.parseInt(args[++i])); break;
                case "--out": out = args[++i]; break;
                case "--no-walk": walk = false; break;
                case "--physics-frames": physicsFrames = Integer.parseInt(args[++i]); break;
                case "--crop": crop = Integer.parseInt(args[++i]); break;
                default: throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        if (jar == null) {
            throw new IllegalArgumentException("--jar or --data is required");
        }
        File outDir = new File(out).getCanonicalFile();
        if (!outDir.getPath().startsWith("/tmp/")) {
            throw new IllegalArgumentException("stage dumps contain game art: --out must be under /tmp");
        }
        outDir.mkdirs();
        GameData.installPath(new File(jar));
        if (levels.isEmpty()) {
            for (int l : StageLoader.DAY_STAGES) {
                levels.add(l);
            }
        }
        for (int level : levels) {
            long t0 = System.nanoTime();
            Stage stage = StageLoader.isDayStage(level) ? StageLoader.load(level) : StageLoader.loadAny(level);
            long t1 = System.nanoTime();
            ReachabilityWalker.Result r = walk ? new ReachabilityWalker(stage).run() : null;
            PhysicsRunCheck.Result pr = walk && physicsFrames > 0 ? PhysicsRunCheck.run(stage, physicsFrames, r.route) : null;
            BufferedImage img = render(stage, r, pr);
            File f = new File(outDir, "stage" + level + ".png");
            ImageIO.write(img, "png", f);
            for (int i = 0; i * crop < img.getWidth(); i++) {
                int w = Math.min(crop, img.getWidth() - i * crop);
                ImageIO.write(img.getSubimage(i * crop, 0, w, img.getHeight()), "png", new File(outDir, "stage" + level + "_" + i + ".png"));
            }
            Map<StageObject.Kind, Integer> counts = new java.util.TreeMap<>();
            for (StageObject o : stage.objects()) {
                counts.merge(o.kind, 1, Integer::sum);
            }
            System.out.printf(Locale.ROOT, "level %d \"%s\" %dx%d music %d, load %.0f ms, %d objects %s, %d scripted paths%n",
                    level, stage.name(), stage.width(), stage.height(), stage.musicId(), (t1 - t0) / 1e6,
                    stage.objects().size(), counts, stage.scriptedPaths().size());
            if (r != null) {
                System.out.printf(Locale.ROOT, "  walker: %s, progress %.0f%%, closest (%d,%d), %d states%n",
                        r.reachedGoal ? "REACHED GOAL" : "did not reach goal", r.progress * 100, r.closestX, r.closestY, r.visited);
            }
            if (r != null) {
                StringBuilder wp = new StringBuilder("  waypoints:");
                for (int i = 0; i < r.waypoints.size(); i++) {
                    wp.append(' ').append(r.waypoints.get(i)[0]).append(',').append(r.waypoints.get(i)[1]).append(r.waypointReached[i] ? "+" : "-");
                }
                System.out.println(wp);
            }
            if (pr != null) {
                StringBuilder wp = new StringBuilder();
                for (int i = 0; i < pr.waypoints.size(); i++) {
                    wp.append(pr.waypointReached[i] ? '+' : '-');
                }
                System.out.printf(Locale.ROOT, "  physics bot: %s, %.0f%% along the walker's route, checkpoints [%s], %d frames (%.0f s), %d deaths, ended at (%d,%d) %s%n",
                        pr.reachedGoal ? "REACHED GOAL" : "did not reach goal",
                        (pr.reachedGoal ? 1 : PhysicsRunCheck.alongRoute(r.route, pr.trail)) * 100, wp, pr.frames, pr.frames / 60.0,
                        pr.deaths, pr.endX, pr.endY, pr.note);
            }
            if (walk) {
                for (PhysicsRunCheck.LoopResult lr : PhysicsRunCheck.runLoops(stage)) {
                    System.out.printf(Locale.ROOT, "  loop entry (%d,%d) -> exit (%d,%d): %s at %.0f px/frame, %d frames, used layer 1: %s, ended (%d,%d)%n",
                            lr.entryX, lr.entryY, lr.exitX, lr.exitY, lr.passed ? "PASSED" : "FAILED", lr.speedQ8 / 256.0, lr.frames,
                            lr.maxLayer == 1, lr.endX, lr.endY);
                }
            }
            System.out.println("  wrote " + f);
        }
    }

    static BufferedImage render(Stage stage, ReachabilityWalker.Result walk, PhysicsRunCheck.Result bot) {
        int w = stage.width(), h = stage.height();
        Image tiles = Image.createImage(w, h);
        Graphics g = tiles.getGraphics();
        g.setColor(0x303040);
        g.fillRect(0, 0, w, h);
        stage.drawLayer(g, 0, 0, 0, w, h);
        g.setColor(0x303040);
        // Dim the background layer so the stage layer stands out
        int[] px = new int[w * h];
        tiles.getRGB(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            px[i] = 0xFF000000 | ((c >> 16 & 0xFF) / 3) << 16 | ((c >> 8 & 0xFF) / 3) << 8 | (c & 0xFF) / 3;
        }
        Image fg = Image.createImage(w, h);
        Graphics fgg = fg.getGraphics();
        fgg.drawRGB(px, 0, w, 0, 0, w, h, false);
        stage.drawLayer(fgg, 1, 0, 0, w, h);
        fg.getRGB(px, 0, w, 0, 0, w, h);
        CollisionMap map = stage.collision();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int a = map.solid(x, y, 0), b = map.solid(x, y, 1);
                int overlay;
                if (a == CollisionMap.EMPTY && b == CollisionMap.EMPTY) {
                    continue;
                } else if (a == b) {
                    overlay = a == CollisionMap.SOLID ? 0x00E0FF : 0xFFE000;
                } else if (b == CollisionMap.EMPTY) {
                    overlay = 0xFF3030;
                } else if (a == CollisionMap.EMPTY) {
                    overlay = 0x30FF30;
                } else {
                    overlay = 0xFF8000;
                }
                px[x + y * w] = blend(px[x + y * w], overlay, 0.45);
            }
        }
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, w, h, px, 0, w);
        Graphics2D g2 = img.createGraphics();
        g2.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 9));
        for (StagePath p : stage.scriptedPaths()) {
            Color c = p.behavior == StageObject.BEHAVIOR_GRIND_RAIL ? Color.MAGENTA
                    : p.behavior == StageObject.BEHAVIOR_CORKSCREW ? Color.ORANGE : new Color(80, 140, 255);
            g2.setColor(c);
            g2.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[] {6, 4}, 0));
            for (int i = 0; i < p.segments(); i++) {
                g2.drawLine(p.xs[i], p.ys[i], p.xs[i + 1], p.ys[i + 1]);
            }
        }
        g2.setStroke(new BasicStroke(1));
        if (walk != null) {
            g2.setColor(new Color(255, 255, 255, 200));
            for (int[] t : walk.trace) {
                g2.fillRect(t[0] - 1, t[1] - 1, 2, 2);
            }
            g2.setColor(Color.WHITE);
            for (int[] t : walk.route) {
                g2.setColor(t[2] == 0 ? Color.WHITE : Color.PINK);
                g2.fillRect(t[0] - 1, t[1] - 1, 3, 3);
            }
        }
        if (walk != null) {
            for (int i = 0; i < walk.waypoints.size(); i++) {
                int[] wpt = walk.waypoints.get(i);
                g2.setColor(walk.waypointReached[i] ? Color.GREEN : Color.RED);
                g2.drawOval(wpt[0] - 48, wpt[1] - 48, 96, 96);
                g2.drawString("W" + i, wpt[0] - 4, wpt[1] - 50);
            }
        }
        if (bot != null) {
            for (int[] t : bot.trail) {
                g2.setColor(t[2] == 0 ? new Color(255, 140, 0) : new Color(0, 255, 120));
                g2.fillRect(t[0] - 1, t[1] - 1, 2, 2);
            }
        }
        Map<StageObject.Kind, String> tags = new HashMap<>();
        for (StageObject o : stage.objects()) {
            String tag = tag(o);
            switch (o.kind) {
                case HAZARD:
                    if (o.params[0] == StageObject.HAZARD_TOUCH) {
                        g2.setColor(Color.RED);
                        g2.fillRect(o.x - 2, o.y - 2, 5, 5);
                        g2.drawString("hz", o.x + 4, o.y - 2);
                        break;
                    }
                    // fall through: a region
                case LAYER_SWITCH:
                case GOAL: {
                    boolean hz = o.kind == StageObject.Kind.HAZARD;
                    int rw = o.kind == StageObject.Kind.GOAL ? o.params[2] - o.params[0] : hz ? o.params[1] : o.params[0];
                    int rh = o.kind == StageObject.Kind.GOAL ? o.params[3] - o.params[1] : hz ? o.params[2] : o.params[1];
                    g2.setColor(o.kind == StageObject.Kind.GOAL ? Color.GREEN : hz ? Color.RED : Color.WHITE);
                    g2.drawRect(o.x - rw / 2, o.y - rh, rw, rh);
                    g2.drawString(tag, o.x - rw / 2 + 2, o.y - rh + 9);
                    break;
                }
                case RING:
                    g2.setColor(Color.YELLOW);
                    g2.drawOval(o.x - 3, o.y - 3, 6, 6);
                    break;
                case DECORATION:
                    g2.setColor(Color.GRAY);
                    g2.fillRect(o.x - 1, o.y - 1, 3, 3);
                    break;
                default:
                    g2.setColor(Color.RED);
                    g2.fillRect(o.x - 2, o.y - 2, 5, 5);
                    g2.setColor(Color.WHITE);
                    g2.drawString(tag, o.x + 4, o.y - 2);
            }
        }
        g2.dispose();
        return img;
    }

    private static String tag(StageObject o) {
        switch (o.kind) {
            case PLAYER_START: return "START";
            case SPRING: return "spr" + o.params[0] + "," + o.params[1];
            case DASH_PANEL: return "dash" + o.params[0];
            case BOOST_RING: return "bring";
            case ITEM_BOX: return "item" + o.params[0];
            case ENEMY: return "en" + o.params[0];
            case CHECKPOINT: return "CP";
            case GOAL: return "GOAL";
            case LAYER_SWITCH: return o.params[2] + "|" + o.params[3] + (o.params[4] == 1 ? "g" : "");
            case HAZARD: return o.params[0] == StageObject.HAZARD_PIT ? "PIT" : o.params[0] == StageObject.HAZARD_DEADLY_FLOOR ? "DEADLY" : "hz";
            case PLATFORM: return "plat" + o.params[0];
            case OTHER: return "o" + o.params[0];
            default: return o.kind.name().toLowerCase(Locale.ROOT);
        }
    }

    private static int blend(int base, int over, double a) {
        int r = (int) ((base >> 16 & 0xFF) * (1 - a) + (over >> 16 & 0xFF) * a);
        int g = (int) ((base >> 8 & 0xFF) * (1 - a) + (over >> 8 & 0xFF) * a);
        int b = (int) ((base & 0xFF) * (1 - a) + (over & 0xFF) * a);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }
}
