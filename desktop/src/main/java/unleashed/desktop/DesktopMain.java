package unleashed.desktop;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import unleashed.port.Port;

/**
 * Desktop test runner: runs the game on the shim with no phone, headless (or in a window with
 * {@code --window}), feeds it a script of timed keys and saves screenshots as PNG.
 *
 * <pre>
 * DesktopMain --jar game.jar | --data folder
 *             [--script file] [--out folder] [--offset seconds] [--size WxH]
 *             [--frames folder] [--storage folder] [--end seconds] [--window [--scale n]]
 *             [--status] [--fixed-clock] [--hashes file] [--test-stage level file] [--no-test-hint] [--start-level level]
 * </pre>
 * {@code --test-stage level file} plays game level {@code level} (0-9) from a stage file
 * (unleashed.stages.pack.StageOverride.testPlay, docs/STAGE-FORMAT.md): the main menu starts it at
 * once, and no save is written. {@code --no-test-hint} leaves out the test-play's "PAUSE: RETURN TO
 * EDITOR" notice (for frame-for-frame checks). {@code --start-level level} only starts the level at once (from the
 * jar, or from a file set with --test-stage).
 *
 * Script lines (the format of the FreeJ2ME playtest script, play.sh), times in seconds from the
 * script's start:
 * <pre>
 * &lt;t&gt; key &lt;name&gt;           press, hold 0.25 s, release
 * &lt;t&gt; hold &lt;name&gt; &lt;secs&gt;   press, hold secs, release
 * &lt;t&gt; shot &lt;name&gt;           save the latest frame as &lt;out&gt;/&lt;name&gt;.png
 * &lt;t&gt; pause | resume | stop    Port.pause() / resume() / stop() (not in play.sh)
 * &lt;t&gt; stage125 &lt;level&gt;      the main menu starts that 240x320 stage (8: Mazuri act 1; docs/STAGES125.md)
 * </pre>
 * {@code --fixed-clock} runs on a virtual clock ({@link FixedClock}) that moves by exactly the frame
 * period per frame: as fast as the machine allows, and the same script gives the same frames,
 * byte for byte, every run. {@code --hashes file} writes the SHA-1 of every presented frame
 * ({@link FrameHashes}).
 * {@code --status} prints what the game reports for a second screen ({@link StatusLog}).
 * Key names as FreeJ2ME maps them by default (see {@link Keys}). {@code --offset} (default 3.5)
 * is how long after the game starts the script's time 0 is: play.sh launches FreeJ2ME 4 seconds
 * before its time 0, and FreeJ2ME's own start-up takes about half a second of that (measured from
 * the boot screens, which change on a timer).
 * SETTINGS IN GAME (the game's own OPTIONS page and restyled pause menu, docs/GAME-CHANGES.md):
 * {@code -Dunleashed.ingame=on}; {@code -Dunleashed.ingame.touch=on} adds Android's TOUCH row
 * ({@link DesktopInGameSettings}).
 */
public final class DesktopMain {
    private DesktopMain() {
    }

    /**
     * ART: JAVA CLASSIC / MOBILE JAVA for every desktop command: "--hd-jar FILE" (the player's 240x320
     * jar), "--art mobile|classic" (default mobile when --hd-jar is given) and "--hud mobile|classic"
     * (default: the same as the art). Removed from args.
     */
    static String[] artOptions(String[] args) throws java.io.IOException {
        java.util.List<String> rest = new java.util.ArrayList<String>();
        String hdJar = System.getenv("UNLEASHED_HD_JAR");
        String art = null;
        String hud = null;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--hd-jar") && i + 1 < args.length) {
                hdJar = args[++i];
            } else if (args[i].equals("--art") && i + 1 < args.length) {
                art = args[++i];
            } else if (args[i].equals("--hud") && i + 1 < args.length) {
                hud = args[++i];
            } else if (args[i].equals("--art-mode") && i + 1 < args.length) {
                String m = args[++i]; // hires (default) | big | nearest (docs/ART.md)
                unleashed.hdart.HdArt.setDrawMode(m.equals("big") ? unleashed.hdart.HdArt.BIG
                        : m.equals("nearest") ? unleashed.hdart.HdArt.NEAREST : unleashed.hdart.HdArt.HIRES);
            } else {
                rest.add(args[i]);
            }
        }
        if (hdJar != null && new java.io.File(hdJar).isFile()) {
            unleashed.hdart.HdArt.install(new unleashed.hdart.HdPacks(unleashed.hdart.HdPacks.fileSource(new java.io.File(hdJar))));
            boolean mobileArt = art == null || art.equals("mobile");
            unleashed.hdart.HdArt.setMobile(mobileArt);
            unleashed.hdart.MobileHud.setMobile(hud == null ? mobileArt : hud.equals("mobile"));
        }
        // the runner draws the MOBILE HUD as its own layer (HUD layer, docs/ART.md): -Dunleashed.hudLayer=off for the 5/4 screen
        javax.microedition.lcdui.DisplayAccess.setHudLayerSupported(!"off".equals(System.getProperty("unleashed.hudLayer")));
        // MOBILE JAVA art in HIRES (or the MOBILE HUD without the layer): the screen is drawn at 5/4 so the 240x320 art keeps its own pixels
        boolean hires = unleashed.hdart.HdArt.hiresScreen();
        javax.microedition.lcdui.DisplayAccess.setRenderScale(hires ? 5 : 1, hires ? 4 : 1);
        return rest.toArray(new String[0]);
    }

    public static void main(String[] args) throws Exception {
        args = artOptions(args);
        if (args.length > 0 && args[0].equals("stage-dump")) {
            StageDump.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args.length > 0 && args[0].equals("stage-export")) {
            StageExport.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args.length > 0 && args[0].equals("sa2-export")) {
            Sa2Export.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args.length > 0 && args[0].equals("advance")) {
            AdvanceRun.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args.length > 0 && args[0].equals("route-search")) {
            RouteSearch.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args.length > 0 && args[0].equals("hd-art")) {
            HdArtExtract.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        if (args.length > 0 && args[0].equals("sprite-sheet")) {
            SpriteSheet.main(java.util.Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        System.setProperty("java.awt.headless", hasArg(args, "--window") ? "false" : "true");
        String jar = null;
        String data = null;
        String script = null;
        String out = ".";
        String frames = null;
        String storage = null;
        double offset = 3.5;
        double end = -1;
        int width = 176;
        int height = 220;
        boolean window = false;
        boolean status = false;
        boolean fixedClock = false;
        String hashes = null;
        int scale = 2;
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            switch (a) {
                case "--jar": jar = args[++i]; break;
                case "--start-level": // PORT (stage editor): the main menu starts this level (0-9) at once
                    unleashed.stages.pack.StageOverride.startWhenReady(Integer.parseInt(args[++i]));
                    break;
                case "--test-stage": { // PORT (stage editor): <level> <stage file>, docs/STAGE-FORMAT.md
                    int level = Integer.parseInt(args[++i]);
                    unleashed.stages.pack.StageOverride.testPlay(level, new File(args[++i])); // the trail goes beside it
                    break;
                }
                case "--no-test-hint": // PORT (stage editor): no "PAUSE: RETURN TO EDITOR" notice (frame-for-frame checks)
                    unleashed.menus.TestPlayMenu.hintEnabled = false;
                    break;
                case "--data": data = args[++i]; break;
                case "--script": script = args[++i]; break;
                case "--out": out = args[++i]; break;
                case "--frames": frames = args[++i]; break;
                case "--storage": storage = args[++i]; break;
                case "--offset": offset = Double.parseDouble(args[++i]); break;
                case "--end": end = Double.parseDouble(args[++i]); break;
                case "--window": window = true; break;
                case "--gameplay": unleashed.port.Gameplay.configure(args[++i]); break; // advance | classic | debug
                case "--status": status = true; break;
                case "--fixed-clock": fixedClock = true; break;
                case "--hashes": hashes = args[++i]; break;
                case "--scale": scale = Integer.parseInt(args[++i]); break;
                case "--size": {
                    String[] wh = args[++i].toLowerCase(Locale.ROOT).split("x");
                    width = Integer.parseInt(wh[0]);
                    height = Integer.parseInt(wh[1]);
                    break;
                }
                default:
                    usage("unknown argument " + a);
            }
        }
        if ((jar == null) == (data == null)) {
            usage("give --jar or --data");
        }
        DesktopInGameSettings.installIfOn(width); // SETTINGS IN GAME: -Dunleashed.ingame=on
        if (fixedClock && window) {
            usage("--fixed-clock runs as fast as it can; it does not go with --window");
        }
        File storageDir = storage != null ? new File(storage) : Files.createTempDirectory("unleashed-rms").toFile();
        File outDir = new File(out);
        outDir.mkdirs();
        if (status) {
            unleashed.port.StageStatus.listener = new StatusLog(outDir);
        }
        GameFiles files = jar != null ? GameFiles.fromJar(new File(jar)) : GameFiles.fromFolder(new File(data));
        DesktopHost host = new DesktopHost(files, width, height, storageDir,
                frames != null ? new File(frames) : null);
        if (hashes != null) {
            host.recordHashes(new File(hashes));
        }

        List<Script.Step> steps = script != null ? Script.parse(new File(script)) : new ArrayList<Script.Step>();
        if (fixedClock) {
            runFixed(host, steps, offset, end, outDir);
            return;
        }
        long startNanos = System.nanoTime();
        host.setStartNanos(startNanos);
        Port.start(host);
        DesktopWindow win = window ? DesktopWindow.open(host, scale) : null;

        double t0 = offset;
        for (Script.Step step : steps) {
            if (host.hasExited()) {
                break;
            }
            sleepUntil(startNanos, t0 + step.time);
            switch (step.command) {
                case "key":
                    Port.keyPressed(Keys.code(step.arg));
                    Thread.sleep(250);
                    Port.keyReleased(Keys.code(step.arg));
                    break;
                case "hold":
                    Port.keyPressed(Keys.code(step.arg));
                    Thread.sleep((long) (step.seconds * 1000));
                    Port.keyReleased(Keys.code(step.arg));
                    break;
                default:
                    perform(host, step.command, step.arg, outDir);
            }
        }
        if (end >= 0) {
            sleepUntil(startNanos, t0 + end);
        } else if (win != null) {
            host.awaitExit();
        } else {
            Thread.sleep(500);
        }
        System.out.printf(Locale.ROOT, "frames presented: %d in %.1f s; sounds created: %d; game exited: %s%n",
                host.frameCount(), (System.nanoTime() - startNanos) / 1e9, host.soundCount(), host.hasExited());
        host.finishFrameDumps();
        System.exit(0);
    }

    /**
     * The index of one of the game's named array slots (Player.P_RINGS, Entity.BOX_LEFT, ...: the decomp's names, see
     * docs/GAME-CHANGES.md), read from its class (the game is in the default package, which this code cannot name).
     */
    private static int slot(String owner, String name) throws ReflectiveOperationException {
        java.lang.reflect.Field f = Class.forName(owner).getDeclaredField(name);
        f.setAccessible(true);
        return f.getInt(null);
    }

    /** The "hurt n" script command: Actor.player holds n rings and is hurt (Player.onActorInteraction, hit kind 0). */
    private static void hurtClassic(int rings) {
        try {
            java.lang.reflect.Field pf = Class.forName("Actor").getDeclaredField("player");
            pf.setAccessible(true);
            Object pl = pf.get(null);
            java.lang.reflect.Field params = Class.forName("Actor").getDeclaredField("params");
            params.setAccessible(true);
            int ringsSlot = slot("Player", "P_RINGS");
            ((int[]) params.get(pl))[ringsSlot] = rings;
            java.lang.reflect.Method hit = pl.getClass().getDeclaredMethod("onActorInteraction", Class.forName("Actor"), int.class);
            hit.setAccessible(true);
            hit.invoke(pl, pl, 0);
            // report the rings thrown (collectibles, type 65543, flying: params[COLLECTIBLE_SCATTERED] == 1) and what one gives back
            int scatteredSlot = slot("Actor", "COLLECTIBLE_SCATTERED");
            Class<?> game = Class.forName("Game");
            Object[] actors = (Object[]) game.getField("levelActors").get(null);
            java.lang.reflect.Field count = game.getDeclaredField("levelActorCount");
            count.setAccessible(true);
            java.lang.reflect.Field type = Class.forName("Actor").getDeclaredField("type");
            type.setAccessible(true);
            java.lang.reflect.Field id = Class.forName("Actor").getDeclaredField("uniqueId");
            id.setAccessible(true);
            int thrown = 0, worthAll = 0;
            for (int i = 0, n = ((Number) count.get(null)).intValue(); i < n; i++) {
                Object a = actors[i];
                if (a == null || type.getInt(a) != 65543 || ((int[]) params.get(a))[scatteredSlot] != 1) continue;
                thrown++;
                if (((Number) id.get(a)).intValue() == 29999) worthAll++; // the 176x220 build's ring that gives all back
            }
            System.out.println("hurt: " + rings + " rings held, " + thrown + " rings thrown, " + worthAll + " worth them all, "
                    + ((int[]) params.get(pl))[ringsSlot] + " left");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("hurt", e);
        }
    }

    private static void teleportClassic(String arg) {
        try {
            String[] xy = arg.split(",");
            java.lang.reflect.Field pf = Class.forName("Actor").getDeclaredField("player");
            pf.setAccessible(true);
            Object pl = pf.get(null);
            // the player lands there in the air, still (state 16 airborne, off any path), like a drop
            // x,y in game pixels; fractions allowed (8.8, e.g. 393.6 for a 240x320 position x 4/5)
            for (String[] fv : new String[][] {{"xFixed", String.valueOf(Math.round(Double.parseDouble(xy[0].trim()) * 256))},
                    {"yFixed", String.valueOf(Math.round(Double.parseDouble(xy[1].trim()) * 256))}, {"velX", "0"}, {"velY", "0"},
                    {"pathIndex", "-1"}, {"pathSpeedFixed", "0"}, {"state", "16"}, {"stateArg", "0"}}) {
                java.lang.reflect.Field f = null;
                for (Class<?> c = pl.getClass(); c != null && f == null; c = c.getSuperclass()) {
                    try { f = c.getDeclaredField(fv[0]); } catch (NoSuchFieldException e) { f = null; }
                }
                f.setAccessible(true);
                if (f.getType() == short.class) {
                    f.setShort(pl, Short.parseShort(fv[1]));
                } else {
                    f.setInt(pl, Integer.parseInt(fv[1]));
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("teleport", e);
        }
    }

    /**
     * The "water n" script command: drops Actor.player into Game.levelRegionRects[n] at its middle, 16 px below its
     * top, airborne and still, so he falls through the water onto the level's own ground (the game's collision
     * puts him there, as a jump in would), not into a block.
     */
    private static void waterClassic(String arg) {
        try {
            int n = arg == null || arg.trim().isEmpty() ? 0 : Integer.parseInt(arg.trim());
            int[][] rects = (int[][]) Class.forName("Game").getField("levelRegionRects").get(null);
            if (rects == null || n >= rects.length || rects[n] == null) {
                System.out.println("water: no level region " + n);
                return;
            }
            int[] r = rects[n];
            int left = slot("Entity", "BOX_LEFT"), top = slot("Entity", "BOX_TOP"), right = slot("Entity", "BOX_RIGHT"), bottom = slot("Entity", "BOX_BOTTOM");
            double x = (r[left] + r[right]) / 2 / 256.0, y = r[top] / 256.0 + 16;
            System.out.println("water: region " + n + " " + (r[left] >> 8) + "," + (r[top] >> 8) + " to " + (r[right] >> 8) + "," + (r[bottom] >> 8)
                    + "; player to " + x + "," + y);
            teleportClassic(x + "," + y);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("water", e);
        }
    }

    private static java.lang.reflect.Field gameField(String name) throws ReflectiveOperationException {
        java.lang.reflect.Field f = Class.forName("Game").getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /** The "progress n" script command: the save as if the story had reached level n (0-7). */
    private static void progressClassic(int level) {
        try {
            gameField("highestUnlockedLevel").setInt(null, level);
            gameField("levelIndex").setInt(null, level);
            System.out.println("progress: level " + level);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("progress", e);
        }
    }

    /**
     * The "stage-select" script command: prints the stage selection as the player sees it, one line:
     * {@code stage-select: zones 4 open 1 name APOTOS rows ACT 1=2,ACT 2=3,VS BOSS=4} (a greyed row ends
     * in "(grey)"; the zones are the tabs that can be opened).
     */
    private static void stageSelectClassic() {
        try {
            Class<?> game = Class.forName("Game");
            int open = gameField("selectedStageGroup").getInt(null);
            int max = gameField("maxSelectableStageGroup").getInt(null);
            int groups = ((int[][]) gameField("stageGroupTextIds").get(null)).length;
            int last = max > groups - 1 || max < 0 ? groups - 1 : max;
            int count = gameField("menuItemCount").getInt(null);
            int[] ids = (int[]) gameField("menuTextIds").get(null);
            int mask = gameField("MENU_TEXT_ID_MASK").getInt(null), disabled = gameField("MENU_ITEM_DISABLED").getInt(null);
            java.lang.reflect.Method row = game.getDeclaredMethod("getLevelIndexForGroupRow", int.class);
            row.setAccessible(true);
            java.lang.reflect.Method text = Class.forName("GameLib").getDeclaredMethod("getText", int.class);
            text.setAccessible(true);
            StringBuilder b = new StringBuilder("stage-select: zones " + (last + 1) + " open " + open + " name "
                    + String.valueOf(text.invoke(null, gameField("TEXT_FIRST_ZONE_NAME").getInt(null) + open)).toUpperCase(Locale.ROOT) + " rows ");
            for (int i = 0; i < count; i++) {
                if (i > 0) b.append(',');
                b.append(String.valueOf(text.invoke(null, ids[i] & mask)).toUpperCase(Locale.ROOT)).append('=').append(row.invoke(null, i));
                if ((ids[i] & disabled) == disabled) b.append("(grey)");
            }
            System.out.println(b);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("stage-select", e);
        }
    }

    /** The "air" script command: prints "air: <params[P_AIR_LEFT]> warning: <the number drawn last frame, -1 none>". */
    private static void airClassic() {
        try {
            java.lang.reflect.Field pf = Class.forName("Actor").getDeclaredField("player");
            pf.setAccessible(true);
            Object pl = pf.get(null);
            java.lang.reflect.Field params = Class.forName("Actor").getDeclaredField("params");
            params.setAccessible(true);
            java.lang.reflect.Field last = Class.forName("ExtrasHooks").getDeclaredField("lastDrownDigit");
            last.setAccessible(true);
            System.out.println("air: " + ((int[]) params.get(pl))[slot("Player", "P_AIR_LEFT")] + " warning: " + last.getInt(null));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("air", e);
        }
    }

    /** The script commands that take no time (key and hold are timed by the caller). */
    private static void perform(DesktopHost host, String command, String arg, File outDir) throws IOException {
        switch (command) {
            case "down": // press and keep holding (for two keys at once)
                Port.keyPressed(Keys.code(arg));
                break;
            case "up":
                Port.keyReleased(Keys.code(arg));
                break;
            case "shot":
                host.saveLatest(new File(outDir, arg + ".png"));
                break;
            case "extras": // switch on extras while the game runs (unleashed.port.Extras.configure)
                unleashed.port.Extras.configure(arg);
                break;
            case "teleport": // Classic: move the original's player (Actor.player) to x,y (desktop testing)
                teleportClassic(arg);
                break;
            case "hurt": // Classic: give the original's player n rings and hurt it as an enemy's touch does (desktop testing)
                hurtClassic(Integer.parseInt(arg.trim()));
                break;
            case "water": // Classic: drop the original's player into the middle of level region n (water; desktop testing)
                waterClassic(arg);
                break;
            case "air": // Classic: print the player's air (params[Player.P_AIR_LEFT], 20000 full) and the drown warning's number (-1 none)
                airClassic();
                break;
            case "options": // switch on unleashed.port.GameOptions while the game runs (ringScatter, drownWarning)
                unleashed.port.GameOptions.configure(arg);
                break;
            case "progress": // a save that reached level n (Game.highestUnlockedLevel and levelIndex; desktop testing)
                progressClassic(Integer.parseInt(arg.trim()));
                break;
            case "stage-select": // prints the stage selection as shown: its zone tabs, the open zone's rows and their levels
                stageSelectClassic();
                break;
            case "stage125": // the main menu starts this 240x320 stage (needs the stages125 extra and MOBILE JAVA art)
                unleashed.stages125.Stages125.requestStart(Integer.parseInt(arg.trim()));
                break;
            case "pause":
                Port.pause();
                break;
            case "resume":
                Port.resume();
                break;
            case "stop":
                Port.stop();
                break;
            default:
                throw new IllegalStateException(command);
        }
    }

    /**
     * {@code --fixed-clock}: the script becomes a timeline on a {@link FixedClock}, run on the game's
     * thread. As in the real-time runner (and play.sh), a step starts when the one before it is done
     * ("key" takes 0.25 s, "hold" its seconds), and the run ends 0.5 s after the last step unless
     * {@code --end} says otherwise.
     */
    private static void runFixed(DesktopHost host, List<Script.Step> steps, double offset, double end, File outDir)
            throws Exception {
        final FixedClock clock = new FixedClock();
        long cursor = 0;
        for (final Script.Step step : steps) {
            long at = Math.max(cursor, Math.round((offset + step.time) * 1000));
            switch (step.command) {
                case "key":
                case "hold": {
                    final int code = Keys.code(step.arg);
                    long held = step.command.equals("key") ? 250 : Math.round(step.seconds * 1000);
                    clock.at(at, () -> Port.keyPressed(code));
                    clock.at(at + held, () -> Port.keyReleased(code));
                    cursor = at + held;
                    break;
                }
                default:
                    clock.at(at, () -> {
                        try {
                            perform(host, step.command, step.arg, outDir);
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                    });
                    cursor = at;
            }
        }
        long endMs = end >= 0 ? Math.max(cursor, Math.round((offset + end) * 1000)) : cursor + 500;
        clock.endAt(endMs);
        unleashed.port.Clock.setSource(clock);
        host.setFixedClock(clock);
        long realStart = System.nanoTime();
        Port.start(host);
        boolean ended = clock.awaitEnd(host, 30L * 60 * 1000);
        if (clock.failure() != null) {
            clock.failure().printStackTrace();
        }
        System.out.printf(Locale.ROOT,
                "frames presented: %d in %.3f s of fixed clock (%.1f s real); sounds created: %d; game exited: %s%n",
                host.frameCount(), clock.elapsedMs() / 1e3, (System.nanoTime() - realStart) / 1e9,
                host.soundCount(), host.hasExited());
        host.finishFrameDumps();
        System.exit(!ended || clock.failure() != null ? 1 : 0);
    }

    private static boolean hasArg(String[] args, String name) {
        for (String a : args) {
            if (a.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static void sleepUntil(long startNanos, double seconds) throws InterruptedException {
        long target = startNanos + (long) (seconds * 1e9);
        long now;
        while ((now = System.nanoTime()) < target) {
            long ms = (target - now) / 1_000_000;
            Thread.sleep(Math.max(1, Math.min(ms, 50)));
        }
    }

    private static void usage(String problem) throws IOException {
        System.err.println(problem);
        System.err.println("usage: DesktopMain --jar game.jar | --data folder [--script file] [--out folder]"
                + " [--offset s] [--size WxH] [--frames folder] [--storage folder] [--end s] [--window [--scale n]]"
                + " [--gameplay advance|classic|debug] [--status] [--fixed-clock] [--hashes file] [--test-stage level file] [--no-test-hint] [--start-level level]");
        System.exit(2);
    }
}
