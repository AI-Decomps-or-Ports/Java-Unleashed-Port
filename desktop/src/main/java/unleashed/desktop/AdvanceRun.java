package unleashed.desktop;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import unleashed.advance.game.AdvanceSession;
import unleashed.advance.game.AdvanceStage;
import unleashed.advance.game.Bot;
import unleashed.advance.physics.Player;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.ReachabilityWalker;
import unleashed.port.Gameplay;

/**
 * Plays one Advance day stage without the rest of the game, update by update (deterministic), with
 * the bot or a key script, and saves screenshots (game art: under /tmp only).
 *
 * <pre>
 * desktop advance --jar game.jar --level n [--script file | --bot | --bot-route] [--out /tmp/dir]
 *         [--size WxH] [--frames n] [--shot-every n] [--shots f1,f2,...] [--sheet] [--debug] [--start x,y]
 * </pre>
 * Script times are seconds of game time (60 updates a second), with the play.sh commands
 * {@code key}, {@code hold}, {@code down}, {@code up} and {@code shot}. Without a script the bot plays.
 */
final class AdvanceRun {
    private AdvanceRun() {}

    static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        String jar = null, script = null, out = "/tmp/advance-run";
        int[] rec = null;
        int level = 0, w = 176, h = 220, maxFrames = 60 * 60 * 3, every = 0;
        boolean route = false, sheet = false, perf = false;
        long drawNs = 0, stepNs = 0, worstDraw = 0;
        int drawn = 0;
        List<Integer> aheadFrames = new ArrayList<>();
        long[] drawTimes = new long[maxFramesCap()];
        List<Integer> shots = new ArrayList<>();
        int startX = -1, startY = -1;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--jar": case "--data": jar = args[++i]; break;
                case "--level": level = Integer.parseInt(args[++i]); break;
                case "--script": script = args[++i]; break;
                case "--rec": rec = unleashed.advance.game.InputRecording.read(new java.io.FileInputStream(args[++i])).perFrame(); break;
                case "--bot": case "--log": case "--left": break;
                case "--bot-route": route = true; break;
                case "--out": out = args[++i]; break;
                case "--frames": maxFrames = Integer.parseInt(args[++i]); break;
                case "--shot-every": every = Integer.parseInt(args[++i]); break;
                case "--shots": for (String s : args[++i].split(",")) shots.add(Integer.parseInt(s.trim())); break;
                case "--sheet": sheet = true; break;
                case "--perf": perf = true; break;
                case "--no-chunks": unleashed.advance.stage.StageLoader.setChunkCache(false); break;
                case "--debug": Gameplay.debugOverlay = true; break;
                case "--start": { String[] p = args[++i].split(","); startX = Integer.parseInt(p[0]); startY = Integer.parseInt(p[1]); break; }
                case "--size": {
                    String[] wh = args[++i].toLowerCase(Locale.ROOT).split("x");
                    w = Integer.parseInt(wh[0]);
                    h = Integer.parseInt(wh[1]);
                    break;
                }
                default: throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        File outDir = new File(out).getCanonicalFile();
        if (!outDir.getPath().startsWith("/tmp/")) throw new IllegalArgumentException("screenshots contain game art: --out must be under /tmp");
        outDir.mkdirs();
        GameData.installPath(new File(jar));
        List<String> log = new ArrayList<>();
        AdvanceSession session = AdvanceSession.start(level, 3, true);
        unleashed.port.Extras.sounds = e -> log.add(unleashed.port.Extras.SFX_NAMES[e]);
        unleashed.port.Extras.soundEffects = true;
        AdvanceStage stage = session.stage();
        if (hasArg(args, "--log")) stage.eventLog = new ArrayList<>();
        if (startX >= 0) teleport(stage, startX, startY);
        if (hasArg(args, "--left")) stage.player().setFacingLeft(true);
        Bot bot = null;
        List<Script.Step> steps = null;
        if (script != null) {
            steps = Script.parse(new File(script));
        } else if (rec != null) {
            // a button recording: no bot
        } else {
            List<int[]> r = route ? new ReachabilityWalker(stage.stage()).run().route : null;
            bot = new Bot(stage, r);
        }
        Image img = javax.microedition.lcdui.DisplayAccess.createScreenImage(w, h); // 5/4 in MOBILE JAVA
        Graphics g = img.getGraphics();
        List<BufferedImage> sheetImgs = new ArrayList<>();
        List<String> sheetNames = new ArrayList<>();
        int step = 0;
        List<long[]> releases = new ArrayList<>(); // frame, key code
        int deaths = 0, lastLives = stage.lives();
        int maxX = 0;
        long t0 = System.nanoTime();
        List<int[]> trail = new ArrayList<>();
        for (int f = 0; f < maxFrames && session.status() == Gameplay.RUNNING && stage.status() == AdvanceStage.RUNNING; f++) {
            if (f % 4 == 0) trail.add(new int[] {stage.player().x(), stage.player().y(), stage.player().layer()});
            if (steps != null) {
                while (step < steps.size() && steps.get(step).time * 60 <= f) {
                    Script.Step s = steps.get(step++);
                    switch (s.command) {
                        case "key": session.keyEvent(Keys.code(s.arg), true); releases.add(new long[] {f + 15, Keys.code(s.arg)}); break;
                        case "hold": session.keyEvent(Keys.code(s.arg), true); releases.add(new long[] {f + Math.round(s.seconds * 60), Keys.code(s.arg)}); break;
                        case "down": session.keyEvent(Keys.code(s.arg), true); break;
                        case "up": session.keyEvent(Keys.code(s.arg), false); break;
                        case "shot": session.draw(g, w, h, 256); save(img, new File(outDir, s.arg + ".png"), sheetImgs, sheetNames, s.arg, sheet); break;
                        case "hurt": stage.setRings(Integer.parseInt(s.arg.trim())); stage.hurtForTest(); break; // hurt holding n rings
                        default: break;
                    }
                }
                for (int i = releases.size() - 1; i >= 0; i--) {
                    if (releases.get(i)[0] <= f) { session.keyEvent((int) releases.get(i)[1], false); releases.remove(i); }
                }
                session.tick();
            } else if (rec != null) {
                stage.step(f < rec.length ? rec[f] : 0);
            } else {
                stage.step(bot.buttons());
            }
            if (perf) {
                long a = System.nanoTime();
                session.draw(g, w, h, 256);
                long d = System.nanoTime() - a;
                if (f >= 120) { drawNs += d; worstDraw = Math.max(worstDraw, d); if (drawn < drawTimes.length) drawTimes[drawn] = d; drawn++; }
            }
            if (perf) {
                // camera: how many updates of running are visible ahead at boost speeds
                session.draw(g, w, h, 256);
                int vx = stage.player().isOnGround() ? stage.player().groundSpeed() : stage.player().velX();
                if (Math.abs(vx) >= 8 * 256 && stage.ride() == 0) {
                    int camX = stage.cameraXForTools();
                    int ahead = vx > 0 ? camX + w - stage.player().x() : stage.player().x() - camX;
                    aheadFrames.add(ahead * 256 / Math.abs(vx));
                }
            }
            if (stage.lives() < lastLives) deaths++;
            lastLives = stage.lives();
            maxX = Math.max(maxX, stage.player().x());
            if ((every > 0 && f % every == 0) || shots.contains(f)) {
                session.draw(g, w, h, 256);
                String name = String.format(Locale.ROOT, "f%05d", f);
                save(img, new File(outDir, name + ".png"), sheetImgs, sheetNames, name + " x" + stage.player().x() + " y" + stage.player().y(), sheet);
            }
        }
        session.draw(g, w, h, 256);
        save(img, new File(outDir, "last.png"), sheetImgs, sheetNames, "last", sheet);
        double secs = (System.nanoTime() - t0) / 1e9;
        Player p = stage.player();
        int status = stage.status() != AdvanceStage.RUNNING ? stage.status() : session.status();
        String st = status == Gameplay.CLEARED ? "CLEARED" : status == Gameplay.FAILED ? "FAILED" : "running";
        System.out.printf(Locale.ROOT, "level %d %s: %s after %d updates (%.1f s game time, %.1f s to compute), time %s, rings %d, lives %d (deaths %d), enemies %d, items %d, end (%d,%d), max x %d%n",
                level, stage.stage().name(), st, stage.frames(), stage.frames() / 60.0, secs, fmt(stage.timeMs()), stage.rings(), stage.lives(), deaths,
                stage.enemies(), stage.items(), p.x(), p.y(), maxX);
        if (perf && !aheadFrames.isEmpty()) {
            java.util.Collections.sort(aheadFrames);
            System.out.printf(Locale.ROOT, "  look-ahead at >= 8 px/update (%d updates): min %d updates, 10%% %d, median %d%n", aheadFrames.size(),
                    aheadFrames.get(0), aheadFrames.get(aheadFrames.size() / 10), aheadFrames.get(aheadFrames.size() / 2));
        }
        if (perf && drawn > 0) {
            long[] d = AdvanceStage.DRAW_NS;
            int n = Math.max(1, stage.frames() * 2);
            System.out.printf(Locale.ROOT, "  per drawn frame: background %.3f ms, stage tiles %.3f, objects and Sonic %.3f, HUD %.3f%n", d[0] / 1e6 / n, d[1] / 1e6 / n, d[2] / 1e6 / n, d[3] / 1e6 / n);
            long[] dt = java.util.Arrays.copyOf(drawTimes, Math.min(drawn, drawTimes.length));
            java.util.Arrays.sort(dt);
            System.out.printf(Locale.ROOT, "  draw %dx%d: mean %.3f ms, median %.3f, 95%% %.3f, worst %.3f over %d frames; update+draw total %.3f ms per frame%n", w, h,
                    drawNs / 1e6 / drawn, dt[dt.length / 2] / 1e6, dt[dt.length * 95 / 100] / 1e6, worstDraw / 1e6, drawn, secs * 1000 / Math.max(1, stage.frames()));
        }
        java.util.Map<String, Integer> counts = new java.util.TreeMap<>();
        for (String s : log) counts.merge(s, 1, Integer::sum);
        System.out.println("  sounds: " + counts);
        if (stage.eventLog != null) for (String e : stage.eventLog) System.out.println("  " + e);
        writeTrail(stage, trail, new File(outDir, "trail.png"));
        if (sheet && !sheetImgs.isEmpty()) writeSheet(sheetImgs, sheetNames, new File(outDir, "sheet.png"));
    }

    private static int maxFramesCap() {
        return 60 * 60 * 10;
    }

    private static boolean hasArg(String[] args, String a) {
        for (String s : args) if (s.equals(a)) return true;
        return false;
    }

    private static void teleport(AdvanceStage stage, int x, int y) throws Exception {
        java.lang.reflect.Method m = AdvanceStage.class.getDeclaredMethod("teleport", int.class, int.class);
        m.setAccessible(true);
        m.invoke(stage, x, y);
    }

    private static String fmt(long ms) {
        return String.format(Locale.ROOT, "%d:%02d.%02d", ms / 60000, ms / 1000 % 60, ms % 1000 / 10);
    }

    private static void save(Image img, File f, List<BufferedImage> sheet, List<String> names, String label, boolean keep) throws Exception {
        int w = img.getWidth(), h = img.getHeight();
        int[] px = new int[w * h];
        img.getRGB(px, 0, w, 0, 0, w, h);
        BufferedImage b = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        b.setRGB(0, 0, w, h, px, 0, w);
        ImageIO.write(b, "png", f);
        if (keep) {
            sheet.add(b);
            names.add(label);
        }
    }

    /** The whole stage (StageDump's picture) with the run's trail: orange on layer 0, green on layer 1. */
    static void writeTrail(AdvanceStage stage, List<int[]> trail, File f) throws Exception {
        BufferedImage img = StageDump.render(stage.stage(), null, null);
        Graphics2D g = img.createGraphics();
        for (int i = 0; i < trail.size(); i++) {
            int[] t = trail.get(i);
            g.setColor(t[2] == 0 ? new Color(255, 140, 0) : new Color(40, 255, 40));
            g.fillRect(t[0] - 1, t[1] - 1, 3, 3);
            if (i % 150 == 0) {
                g.setColor(Color.WHITE);
                g.drawString("" + i * 4 / 60 + "s", t[0] + 3, t[1] - 3);
            }
        }
        ImageIO.write(img, "png", f);
    }

    static void writeSheet(List<BufferedImage> imgs, List<String> names, File f) throws Exception {
        int w = imgs.get(0).getWidth(), h = imgs.get(0).getHeight();
        int cols = Math.max(1, Math.min(4, 1100 / (w + 4))), rows = (imgs.size() + cols - 1) / cols;
        BufferedImage s = new BufferedImage(cols * (w + 4), rows * (h + 16), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = s.createGraphics();
        g.setColor(new Color(40, 40, 50));
        g.fillRect(0, 0, s.getWidth(), s.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        for (int i = 0; i < imgs.size(); i++) {
            int x = i % cols * (w + 4), y = i / cols * (h + 16);
            g.drawImage(imgs.get(i), x, y + 14, null);
            g.setColor(Color.WHITE);
            g.drawString(names.get(i), x + 2, y + 11);
        }
        ImageIO.write(s, "png", f);
        System.out.println("  sheet " + f);
    }
}
