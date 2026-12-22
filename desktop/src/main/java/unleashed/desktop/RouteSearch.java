package unleashed.desktop;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import unleashed.advance.game.AdvanceStage;
import unleashed.advance.game.InputRecording;
import unleashed.advance.physics.Buttons;
import unleashed.advance.physics.Player;
import unleashed.advance.physics.Tuning;
import unleashed.advance.stage.GameData;
import unleashed.advance.stage.ReachabilityWalker;
import unleashed.advance.stage.StageLoader;

/**
 * Finds a button recording that takes the real runner from a stage's start to its goal (desktop
 * tool, for proving that a stage can be finished). A beam search over "macro" inputs: every
 * {@code --macro} updates (default 10, a sixth of a second) one of a few human-sized choices (run,
 * boost, jump, roll, spin dash...), scored by how far along the ReachabilityWalker's route the
 * player is. States are deep copies of the whole runner ({@link StateCopy}). No deaths allowed.
 * Then the recording is simplified (needless button changes removed) and checked for timing slack.
 *
 * <pre>
 * desktop route-search --jar game.jar --level n [--beam 48] [--macro 10] [--max-frames 12000]
 *         [--from rec.txt] [--route-x a,b,...] --out /tmp/dir
 * </pre>
 */
final class RouteSearch {
    private static final int R = Buttons.RIGHT, L = Buttons.LEFT, J = Buttons.JUMP, B = Buttons.BOOST, D = Buttons.DOWN, U = Buttons.UP;
    static final int[] ACTIONS = {R, L, R | B, L | B, R | J, L | J, J, 0, D, D | J, R | D, L | D, B, R | J | B, L | J | B};

    static final class Node {
        AdvanceStage s;
        int routeAt;
        Node parent;
        int len;
        double score;
        int lastAction;
    }

    private RouteSearch() {}

    static void main(String[] args) throws Exception {
        System.setProperty("java.awt.headless", "true");
        String jar = null, out = "/tmp/route-search", from = null;
        int level = 0, beam = 48, macro = 10, maxFrames = 12000;
        boolean verify = false, explore = false, robust = false, simplifyOnly = false;
        long seed = 1;
        int iters = 400000;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--jar": jar = args[++i]; break;
                case "--level": level = Integer.parseInt(args[++i]); break;
                case "--beam": beam = Integer.parseInt(args[++i]); break;
                case "--macro": macro = Integer.parseInt(args[++i]); break;
                case "--max-frames": maxFrames = Integer.parseInt(args[++i]); break;
                case "--from": from = args[++i]; break;
                case "--out": out = args[++i]; break;
                case "--verify": verify = true; break;
                case "--robust": robust = true; break;
                case "--simplify": simplifyOnly = true; break;
                case "--shift": robustShift = Integer.parseInt(args[++i]); break;
                case "--explore": explore = true; break;
                case "--all-checkpoints": allCheckpoints = true; break;
                case "--seed": seed = Long.parseLong(args[++i]); break;
                case "--iters": iters = Integer.parseInt(args[++i]); break;
                case "--prefix": explorePrefix = Integer.parseInt(args[++i]); break;
                default: throw new IllegalArgumentException("unknown option " + args[i]);
            }
        }
        File outDir = new File(out).getCanonicalFile();
        if (!outDir.getPath().startsWith("/tmp/")) throw new IllegalArgumentException("--out must be under /tmp");
        outDir.mkdirs();
        GameData.installPath(new File(jar));
        final int lvl = level;
        final AdvanceStage pristine = new AdvanceStage(StageLoader.load(lvl), Tuning.unleashed(), 3, null);
        java.util.concurrent.Callable<AdvanceStage> fresh = () -> StateCopy.of(pristine);
        if (simplifyOnly) {
            InputRecording rec = InputRecording.read(new FileInputStream(from));
            if (!clears(fresh, rec.perFrame())) { System.out.println("the recording does not finish the stage" + (allCheckpoints ? " through every checkpoint" : "")); return; }
            rec = simplify(fresh, rec);
            save(new File(outDir, "level" + level + ".rec"), rec, "level " + level + ": " + rec.changes.size() + " button changes");
            slack(fresh, rec);
            return;
        }
        if (robust) {
            robustness(fresh, InputRecording.read(new FileInputStream(from)), macro, seed);
            return;
        }
        if (verify) {
            InputRecording rec = InputRecording.read(new FileInputStream(from));
            AdvanceStage s = fresh.call();
            int st = rec.play(s, 300);
            System.out.println("verify " + from + ": " + (st == AdvanceStage.CLEARED ? "CLEARED" : "status " + st)
                    + " after " + s.frames() + " updates, time " + s.timeMs() + " ms, lives " + s.lives());
            slack(fresh, rec);
            return;
        }
        if (explore) {
            int[] prefix = new int[0];
            if (from != null) { // --explore --from rec [--prefix n]: go on from the recording's first n updates (all without n)
                int[] all = InputRecording.read(new FileInputStream(from)).perFrame();
                prefix = Arrays.copyOf(all, explorePrefix >= 0 ? Math.min(explorePrefix, all.length) : all.length);
            }
            explore(fresh, level, macro, maxFrames, seed, iters, outDir, prefix);
            return;
        }
        AdvanceStage first = fresh.call();
        List<int[]> route = new ReachabilityWalker(first.stage()).run().route;
        System.out.println("level " + level + ": walker route " + route.size() + " points");
        int lives0 = first.lives();

        Node root = new Node();
        root.s = first;
        int[] prefix = new int[0];
        if (from != null) {
            InputRecording rec = InputRecording.read(new FileInputStream(from));
            prefix = rec.perFrame();
            for (int f = 0; f < prefix.length; f++) {
                root.s.step(prefix[f]);
                root.len++;
                root.routeAt = advanceRoute(route, root.routeAt, root.s.player());
            }
            System.out.println("resumed at update " + root.len + " (" + root.s.player().x() + "," + root.s.player().y() + ") route " + root.routeAt);
        }
        List<Node> frontier = new ArrayList<>();
        frontier.add(root);
        Node done = null;
        int bestAt = 0, stall = 0;
        long t0 = System.currentTimeMillis();
        while (done == null && !frontier.isEmpty() && frontier.get(0).len < maxFrames) {
            Map<Long, Node> next = new HashMap<>();
            for (Node n : frontier) {
                for (int a = 0; a < ACTIONS.length; a++) {
                    Node c = new Node();
                    c.s = StateCopy.of(n.s);
                    c.parent = n;
                    c.len = n.len;
                    c.routeAt = n.routeAt;
                    c.lastAction = a;
                    boolean dead = false;
                    for (int k = 0; k < macro; k++) {
                        c.s.step(ACTIONS[a]);
                        c.len++;
                        c.routeAt = advanceRoute(route, c.routeAt, c.s.player());
                        if (c.s.lives() < lives0 || c.s.player().isDead()) { dead = true; break; }
                        if (c.s.reachedGoal()) break;
                    }
                    if (dead) continue;
                    c.score = score(route, c);
                    if (c.s.reachedGoal()) { c.score += 1e9; }
                    if (a != n.lastAction) c.score -= 0.5; // fewer button changes when it does not matter
                    long key = key(c.s);
                    Node old = next.get(key);
                    if (old == null || old.score < c.score) next.put(key, c);
                }
            }
            frontier = new ArrayList<>(next.values());
            frontier.sort(Comparator.comparingDouble((Node n) -> -n.score));
            if (frontier.size() > beam) frontier = new ArrayList<>(frontier.subList(0, beam));
            if (frontier.isEmpty()) break;
            Node best = frontier.get(0);
            if (best.s.reachedGoal()) done = best;
            if (best.routeAt > bestAt) { bestAt = best.routeAt; stall = 0; } else stall++;
            if (best.len % (macro * 30) == 0 || done != null) {
                Player p = best.s.player();
                System.out.printf(Locale.ROOT, "  update %5d: route %d/%d at (%d,%d) L%d v%.1f ride %d, frontier %d, %d s%n", best.len, best.routeAt, route.size(),
                        p.x(), p.y(), p.layer(), (p.isOnGround() ? p.groundSpeed() : p.velX()) / 256.0, best.s.ride(), frontier.size(), (System.currentTimeMillis() - t0) / 1000);
                save(new File(outDir, "partial.rec"), InputRecording.of(level, inputs(best, prefix, macro), best.len), "partial: route " + best.routeAt + "/" + route.size());
            }
            if (stall > 120) {
                System.out.println("  stalled at route " + bestAt + " near " + Arrays.toString(route.get(Math.min(route.size() - 1, bestAt))));
                break;
            }
        }
        if (done == null) {
            System.out.println("no route found; best partial in " + new File(outDir, "partial.rec"));
            return;
        }
        int len = done.len;
        System.out.println("goal reached at update " + len + " (" + String.format(Locale.ROOT, "%.1f", len / 60.0) + " s)");
        InputRecording rec = InputRecording.of(level, inputs(done, prefix, macro), len);
        save(new File(outDir, "raw.rec"), rec, "raw search result");
        rec = simplify(fresh, rec);
        save(new File(outDir, "level" + level + ".rec"), rec, "level " + level + ": " + rec.changes.size() + " button changes");
        slack(fresh, rec);
    }

    /** The per-update buttons that led to {@code n}. */
    private static int[] inputs(Node n, int[] prefix, int macro) {
        int[] out = new int[n.len];
        System.arraycopy(prefix, 0, out, 0, prefix.length);
        for (Node k = n; k.parent != null; k = k.parent) {
            for (int f = k.parent.len; f < k.len; f++) out[f] = ACTIONS[k.lastAction];
        }
        if (n.len > 0 && out.length > 0) { /* nothing else */ }
        return out;
    }

    private static void save(File f, InputRecording r, String comment) throws Exception {
        Files.write(f.toPath(), r.write(comment).getBytes(StandardCharsets.UTF_8));
    }

    static int advanceRoute(List<int[]> route, int at, Player p) {
        int x = p.x(), y = p.y();
        for (int k = at; k < Math.min(route.size(), at + 60); k++) {
            int[] q = route.get(k);
            if (Math.abs(q[0] - x) <= 24 && Math.abs(q[1] - y) <= 32) at = k;
        }
        return at;
    }

    private static double score(List<int[]> route, Node n) {
        Player p = n.s.player();
        int[] t = route.get(Math.min(route.size() - 1, n.routeAt + 6));
        double d = Math.hypot(t[0] - p.x(), t[1] - p.y());
        return n.routeAt * 10.0 - d * 0.2 - n.len * 0.01;
    }

    private static long key(AdvanceStage s) {
        Player p = s.player();
        long k = (p.x() >> 3) & 0xFFF;
        k = k * 4096 + ((p.y() >> 3) & 0xFFF);
        k = k * 2 + p.layer();
        k = k * 8 + s.ride();
        k = k * 2 + (p.isOnGround() ? 1 : 0);
        int v = p.isOnGround() ? p.groundSpeed() : p.velX();
        k = k * 64 + ((v >> 8) + 32 & 63);
        k = k * 32 + ((p.velY() >> 8) + 16 & 31);
        return k;
    }

    static final class Cell {
        AdvanceStage s;
        Node node;
        int chosen, seen, cp;
        long key;
    }

    static boolean allCheckpoints;

    private static long cellKey(AdvanceStage s) {
        Player p = s.player();
        long cp = allCheckpoints ? s.checkpointsReached() : 0;
        int v = Math.abs(p.isOnGround() ? p.groundSpeed() : p.velX()) >> 8;
        int sp = v < 3 ? 0 : v < 7 ? 1 : 2;
        return ((((long) (p.x() >> 5) * 64 + (p.y() >> 5)) * 2 + p.layer()) * 3 + sp) * 16 + cp;
    }

    /**
     * Go-Explore: an archive of the fastest state reaching each cell (32 px, layer, speed band);
     * pick a cell (rarely picked ones first), play a few random human-sized inputs from it (the same
     * input is kept with 3 in 4 odds), keep every new or faster cell; until the goal is reached.
     */
    /** {@code --prefix n}: with {@code --explore --from}, how many updates of the recording to start from (-1: all). */
    static int explorePrefix = -1;

    static void explore(java.util.concurrent.Callable<AdvanceStage> fresh, int level, int macro, int maxFrames, long seed, int iters, File outDir,
            int[] prefix) throws Exception {
        java.util.Random rnd = new java.util.Random(seed);
        Map<Long, Cell> archive = new HashMap<>();
        List<Cell> cells = new ArrayList<>();
        Cell c0 = new Cell();
        c0.s = fresh.call();
        c0.node = new Node();
        for (int f = 0; f < prefix.length; f++) c0.s.step(prefix[f]);
        c0.node.len = prefix.length;
        c0.cp = c0.s.checkpointsReached();
        if (prefix.length > 0) System.out.println("explore from update " + prefix.length + " at (" + c0.s.player().x() + "," + c0.s.player().y() + "), checkpoints " + c0.s.checkpointsReached());
        c0.key = cellKey(c0.s);
        archive.put(c0.key, c0);
        cells.add(c0);
        int lives0 = c0.s.lives();
        long t0 = System.currentTimeMillis();
        Node done = null;
        int maxX = 0, oobs = 0;
        for (int it = 0; it < iters && done == null; it++) {
            // choose: weight 1 / sqrt(1 + chosen)
            double total = 0;
            for (Cell c : cells) total += weight(c);
            double r = rnd.nextDouble() * total;
            Cell from = cells.get(cells.size() - 1);
            for (Cell c : cells) {
                r -= weight(c);
                if (r <= 0) { from = c; break; }
            }
            from.chosen++;
            AdvanceStage s = StateCopy.of(from.s);
            Node n = from.node;
            int a = n.lastAction;
            int steps = 4 + rnd.nextInt(10);
            for (int m = 0; m < steps && done == null; m++) {
                if (m == 0 || rnd.nextInt(4) == 0) a = rnd.nextInt(ACTIONS.length);
                Node c = new Node();
                c.parent = n;
                c.lastAction = a;
                c.len = n.len;
                boolean dead = false;
                for (int k = 0; k < macro; k++) {
                    s.step(ACTIONS[a]);
                    c.len++;
                    if (s.lives() < lives0 || s.player().isDead()) { dead = true; break; }
                    if (s.reachedGoal()) break;
                    Player pp = s.player();
                    if (pp.x() < 0 || pp.x() > s.stage().width() || pp.y() < -64 || pp.y() > s.stage().height() + 32) {
                        if (oobs++ < 3) {
                            save(new File(outDir, "oob" + oobs + ".rec"), InputRecording.of(level, inputs(c, new int[0], macro), c.len),
                                    "left the stage at (" + pp.x() + "," + pp.y() + ") update " + c.len);
                            System.out.println("  out of the stage at (" + pp.x() + "," + pp.y() + ") update " + c.len + ": oob" + oobs + ".rec");
                        }
                        dead = true;
                        break;
                    }
                }
                if (dead || c.len > maxFrames) break;
                if (s.reachedGoal() && allCheckpoints && s.checkpointsReached() < s.checkpointCount()) break;
                n = c;
                if (s.reachedGoal()) {
                    if (!allCheckpoints || s.checkpointsReached() >= s.checkpointCount()) { done = c; break; }
                    break; // too early: the goal without every checkpoint
                }
                long key = cellKey(s);
                Cell old = archive.get(key);
                if (old == null || old.node.len > c.len) {
                    Cell nc = old != null ? old : new Cell();
                    nc.s = StateCopy.of(s);
                    nc.node = c;
                    nc.key = key;
                    nc.cp = s.checkpointsReached();
                    if (old == null) {
                        archive.put(key, nc);
                        cells.add(nc);
                    }
                    if (s.player().x() > maxX) maxX = s.player().x();
                }
            }
            if (it % 5000 == 0) {
                int maxCp = 0;
                long union = 0;
                for (Cell c : cells) { maxCp = Math.max(maxCp, c.cp); union |= c.s.checkpointMask(null); }
                if (it % 20000 == 0) {
                    List<int[]> xy = new ArrayList<>();
                    cells.get(0).s.checkpointMask(xy);
                    StringBuilder cb = new StringBuilder("  checkpoints never touched:");
                    for (int k = 0; k < xy.size(); k++) if ((union >> k & 1) == 0) cb.append(" (").append(xy.get(k)[0]).append(',').append(xy.get(k)[1]).append(')');
                    System.out.println(cb);
                }
                System.out.printf(Locale.ROOT, "  iter %d: %d cells, max x %d, checkpoints %d, %d s%n", it, cells.size(), maxX, maxCp, (System.currentTimeMillis() - t0) / 1000);
            }
        }
        writeArchive(cells, new File(outDir, "cells.txt"));
        if (done == null) {
            System.out.println("goal not reached; " + cells.size() + " cells");
            return;
        }
        System.out.println("goal reached at update " + done.len + " (" + String.format(Locale.ROOT, "%.1f", done.len / 60.0) + " s)");
        InputRecording rec = InputRecording.of(level, inputs(done, prefix, macro), done.len);
        save(new File(outDir, "raw.rec"), rec, "raw explore result");
        rec = simplify(fresh, rec);
        save(new File(outDir, "level" + level + ".rec"), rec, "level " + level + ": " + rec.changes.size() + " button changes");
        slack(fresh, rec);
    }

    private static double weight(Cell c) {
        double w = 1.0 / Math.sqrt(1 + c.chosen);
        if (allCheckpoints) w *= Math.pow(8, c.cp);
        return w;
    }

    private static void writeArchive(List<Cell> cells, File f) throws Exception {
        StringBuilder b = new StringBuilder();
        for (Cell c : cells) {
            Player p = c.s.player();
            b.append(p.x()).append(' ').append(p.y()).append(' ').append(p.layer()).append(' ').append(c.node.len).append(' ').append(c.chosen).append('\n');
        }
        Files.write(f.toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
    }

    static int robustShift = 3;

    private static long placeKey(AdvanceStage s) {
        Player p = s.player();
        return (((long) (p.x() >> 5) * 64 + (p.y() >> 5)) * 2 + p.layer()) * 16 + s.checkpointsReached();
    }

    /**
     * Closed-loop timing slack, the way a person plays: each button change is made 3 updates early
     * and 3 late, and from there a short search (at most 300 tries of a few inputs, about 15 s of
     * play) has to get back onto the route (a place the route reaches at least 2 s later, with as
     * many checkpoints) or to the goal, without losing a life. Reports how many of the mistakes can
     * be made good.
     */
    static void robustness(java.util.concurrent.Callable<AdvanceStage> fresh, InputRecording rec, int macro, long seed) throws Exception {
        int[] pf = rec.perFrame();
        AdvanceStage s = fresh.call();
        int lives0 = s.lives();
        Map<Long, Integer> firstAt = new HashMap<>();
        List<AdvanceStage> snaps = new ArrayList<>(); // a copy every 30 updates
        for (int f = 0; f < pf.length && !s.reachedGoal(); f++) {
            if (f % 30 == 0) snaps.add(StateCopy.of(s));
            s.step(pf[f]);
            firstAt.putIfAbsent(placeKey(s), f);
        }
        int ok = 0, total = 0;
        StringBuilder bad = new StringBuilder();
        java.util.Random rnd = new java.util.Random(seed);
        for (int i = 1; i < rec.changes.size(); i++) {
            int f0 = rec.changes.get(i)[0];
            for (int d : new int[] {-robustShift, robustShift}) {
                int nf = f0 + d;
                if (nf <= rec.changes.get(i - 1)[0] || (i + 1 < rec.changes.size() && nf >= rec.changes.get(i + 1)[0])) continue;
                total++;
                int[] alt = pf.clone();
                int b = rec.changes.get(i)[1], before = rec.changes.get(i - 1)[1];
                for (int f = Math.min(f0, nf); f < Math.max(f0, nf); f++) alt[f] = d < 0 ? b : before;
                int start = Math.min(f0, nf);
                AdvanceStage t = StateCopy.of(snaps.get(start / 30));
                for (int f = start / 30 * 30; f < start; f++) t.step(pf[f]);
                // play the mistake, then the recording on as it was for half a second
                boolean dead = false;
                int until = Math.min(pf.length, Math.max(f0, nf) + 30);
                int f = start;
                for (; f < until && !t.reachedGoal(); f++) {
                    t.step(alt[f]);
                    if (t.lives() < lives0) { dead = true; break; }
                }
                boolean good = !dead && rejoin(t, f, f0 + 120, firstAt, lives0, macro, rnd);
                if (good) ok++;
                else bad.append(' ').append(f0).append(d < 0 ? "-" : "+").append(robustShift);
            }
        }
        System.out.printf(Locale.ROOT, "closed-loop slack: %d of %d button changes made %d updates early or late are made good by a short search (%.0f%%)%n",
                ok, total, robustShift, 100.0 * ok / Math.max(1, total));
        if (bad.length() > 0) System.out.println("  not made good:" + bad);
    }

    /** A small Go-Explore from {@code s} (at update {@code frame}) to a route place first reached at {@code after} or later. */
    private static boolean rejoin(AdvanceStage s, int frame, int after, Map<Long, Integer> firstAt, int lives0, int macro, java.util.Random rnd) {
        if (s.reachedGoal()) return true;
        Integer at = firstAt.get(placeKey(s));
        if (at != null && at >= after) return true;
        List<AdvanceStage> pool = new ArrayList<>();
        List<Integer> poolFrames = new ArrayList<>();
        java.util.Set<Long> seen = new java.util.HashSet<>();
        pool.add(s);
        poolFrames.add(frame);
        seen.add(placeKey(s));
        for (int it = 0; it < 300; it++) {
            int k = rnd.nextInt(pool.size());
            if (rnd.nextInt(3) > 0) k = Math.max(0, pool.size() - 1 - rnd.nextInt(Math.min(pool.size(), 8))); // mostly the newest places
            AdvanceStage t = StateCopy.of(pool.get(k));
            int f = poolFrames.get(k);
            int a = rnd.nextInt(ACTIONS.length);
            for (int m = 0; m < 6; m++) {
                if (rnd.nextInt(4) == 0) a = rnd.nextInt(ACTIONS.length);
                for (int j = 0; j < macro; j++) {
                    t.step(ACTIONS[a]);
                    f++;
                    if (t.lives() < lives0 || t.player().isDead()) { m = 99; break; }
                    if (t.reachedGoal()) return true;
                }
                if (m == 99) break;
                long key = placeKey(t);
                Integer r = firstAt.get(key);
                if (r != null && r >= after) return true;
                if (seen.add(key)) { pool.add(StateCopy.of(t)); poolFrames.add(f); }
            }
        }
        return false;
    }

    static boolean clears(java.util.concurrent.Callable<AdvanceStage> fresh, int[] pf) throws Exception {
        AdvanceStage s = fresh.call();
        int lives = s.lives();
        for (int f = 0; f < pf.length && !s.reachedGoal(); f++) {
            s.step(pf[f]);
            if (s.lives() < lives) return false;
        }
        return s.reachedGoal() && (!allCheckpoints || s.checkpointsReached() >= s.checkpointCount());
    }

    /** Drops button changes that make no difference to finishing (greedy, a few passes). */
    static InputRecording simplify(java.util.concurrent.Callable<AdvanceStage> fresh, InputRecording rec) throws Exception {
        int before = rec.changes.size();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = rec.changes.size() - 1; i >= 1; i--) {
                int[] removed = rec.changes.remove(i);
                if (clears(fresh, rec.perFrame())) continue;
                rec.changes.add(i, removed);
            }
        }
        System.out.println("simplified: " + before + " -> " + rec.changes.size() + " button changes");
        return rec;
    }

    /** How far each button change can move (frames, either way, all others kept) with the stage still finished. */
    static void slack(java.util.concurrent.Callable<AdvanceStage> fresh, InputRecording rec) throws Exception {
        int tight = 0, n = 0;
        int[] hist = new int[5];
        StringBuilder tightList = new StringBuilder();
        for (int i = 1; i < rec.changes.size(); i++) {
            int[] c = rec.changes.get(i);
            int f0 = c[0];
            int s = 0;
            for (int d : new int[] {2, 4, 6, 8}) {
                boolean ok = true;
                for (int sign : new int[] {-1, 1}) {
                    int nf = f0 + sign * d;
                    int lo = rec.changes.get(i - 1)[0] + 1, hi = i + 1 < rec.changes.size() ? rec.changes.get(i + 1)[0] - 1 : rec.end;
                    if (nf < lo || nf > hi) continue;
                    c[0] = nf;
                    if (!clears(fresh, rec.perFrame())) ok = false;
                    c[0] = f0;
                    if (!ok) break;
                }
                if (!ok) break;
                s = d;
            }
            hist[s / 2]++;
            n++;
            if (s < 2) { tight++; tightList.append(' ').append(f0).append(':').append(InputRecording.letters(c[1])); }
        }
        System.out.println("timing slack of " + n + " changes: <2 frames " + hist[0] + ", >=2 " + hist[1] + ", >=4 " + hist[2] + ", >=6 " + hist[3] + ", >=8 " + hist[4]);
        if (tight > 0) System.out.println("  tight (frame-exact) changes:" + tightList);
    }
}
