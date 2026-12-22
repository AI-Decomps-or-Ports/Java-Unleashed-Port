package unleashed.advance.game;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import javax.microedition.lcdui.Graphics;
import unleashed.advance.physics.Buttons;
import unleashed.advance.physics.HomingTargets;
import unleashed.advance.physics.Player;
import unleashed.advance.physics.PlayerEvent;
import unleashed.advance.physics.Tuning;
import unleashed.advance.stage.CollisionMap;
import unleashed.advance.stage.OriginalSprite;
import unleashed.advance.stage.PhysicsRunCheck;
import unleashed.advance.stage.Stage;
import unleashed.advance.stage.StageObject;
import unleashed.advance.stage.StageObject.Kind;
import unleashed.advance.stage.StagePath;
import unleashed.port.Extras;
import unleashed.port.GameOptions;
import unleashed.port.Gameplay;

/**
 * One day stage played on the Advance engine: the player, the stage's objects, the camera, the
 * HUD and the drawing. {@link #step} is one 60 Hz update; {@link #draw} draws at any view size
 * from 176 to 528 x 220 with the Classic port's HUD bands, alpha/256 of the way from the previous
 * update to the latest (for displays faster than 60 Hz).
 *
 * <p>Objects follow docs/ADVANCE.md, "Stage format". Original speeds (pixels per 62 ms tick under
 * a gravity of 2 px per tick squared) are converted with {@link PhysicsRunCheck#toAdvance} so
 * springs keep their heights and distances; times and the speeds of things that are not thrown
 * (platforms, lifts, enemies) are converted by real time (16.13 ticks per second).
 */
public final class AdvanceStage {
    /** Status (the values of Gameplay.RUNNING, CLEARED, FAILED). */
    public static final int RUNNING = Gameplay.RUNNING, CLEARED = Gameplay.CLEARED, FAILED = Gameplay.FAILED;

    /** Where sound effect events go (Extras.SFX_* values). */
    public interface Sound {
        void play(int effect);
    }

    // ---- numbers (ours unless noted) ----
    /** Boost gauge at the start and after a respawn (the original starts its 0..100 meter at 30). */
    static final int START_ENERGY = 300;
    /** Energy per ring (original: 1 of 100). */
    static final int RING_ENERGY = 10;
    /** Lost rings scattered at most (SA2 caps the scatter at 32). */
    static final int MAX_SCATTER = 32;
    /** Scattered rings: frames before they can be collected, lifetime, blinking from (SA2 / S2: 64, 256). */
    static final int SCATTER_DELAY = 64, SCATTER_LIFE = 256, SCATTER_BLINK = 192;
    /** Frames of the death before respawn. */
    static final int DEATH_FRAMES = 110;
    /** Frames after the goal before the stage counts as cleared. */
    static final int GOAL_FRAMES = 100;
    /** Invincibility item (original: 200 updates of 62 ms). */
    static final int INVINCIBLE_FRAMES = 744;
    /** Air under water, ms (the original's 20000). */
    static final int AIR_FULL = 20000;
    /** Ticks to frames: 62 ms per original update, 1000/60 ms per frame. */
    static int ticksToFrames(int ticks) {
        return ticks * 62 * 60 / 1000;
    }
    /** Original px per tick (Q8 in, Q8 out) to px per frame for things that are not thrown (real time). */
    static int tickSpeedToFrame(int q8PerTick) {
        return q8PerTick * 1000 / 62 / 60;
    }

    private final Stage stage;
    private final Tuning tuning;
    private final Art art;
    private final SonicSkin skin;
    private final SonicSkin.Pose pose = new SonicSkin.Pose();
    private final Camera camera;
    private final Hud hud;
    private final Hud.Values hudValues = new Hud.Values();
    private final Sound sound;
    private final OverlayMap map;
    private Player player;
    /** The level tasks' dialog lines (empty when the stage has none or they cannot be read). */
    private final List<List<unleashed.advance.stage.LevelTasks.Line>> tasks;
    private final TaskDialog dialog;
    // Time Attack extras: best-time banner and ghost run (docs/EXTRAS.md)
    private boolean timeAttack;
    private int bestMs;
    private String bestText;
    private AdvanceGhost ghost;
    private boolean ghostSaved;
    /** Show the level tasks' dialogs (desktop tools and searches can switch them off). */
    public static boolean showDialogs = true;

    final List<Thing> things = new ArrayList<Thing>();
    private final List<Thing> rings = new ArrayList<Thing>(), solids = new ArrayList<Thing>(), enemies = new ArrayList<Thing>(),
            targets = new ArrayList<Thing>(), touchers = new ArrayList<Thing>(), decor = new ArrayList<Thing>();
    private final List<int[]> loose = new ArrayList<int[]>(); // scattered rings: x, y, vx, vy (Q8), age
    private final List<int[]> effects = new ArrayList<int[]>(); // kind, anim, x, y, frame timer, aframe

    // ---- state ----
    private int status = RUNNING;
    private int frames, timeFrames;
    private int ringCount, lives, enemyCount, itemCount;
    private boolean shield;
    private int invincible, air = AIR_FULL;
    private int deadFrames = -1, goalFrames = -1;
    private int respawnX, respawnY, respawnTime;
    private boolean respawnLeft;
    private int prevPX, prevPY;
    private int lastHint = -1, lookFrames;
    // scripted rides
    private static final int RIDE_NONE = 0, RIDE_RAIL = 1, RIDE_CORKSCREW = 2, RIDE_ATTACH = 3, RIDE_LIFT = 4, RIDE_SWING = 5;
    private int ride = RIDE_NONE;
    private StagePath ridePath;
    private double rideAt, rideSpeed;
    private Thing rideThing;
    private int[] pathCooldown;
    private final List<StagePath> paths;
    private int launchAnim = -1;
    private int controlLockGoal;
    private final int[] tmp = new int[4];
    private final int[] hit = new int[4];
    /** When set, notable events (launchers, rides, deaths, checkpoints) are added here (desktop testing). */
    public java.util.List<String> eventLog;

    private void log(String what) {
        if (eventLog != null) eventLog.add(String.format(java.util.Locale.ROOT, "%6d %-40s at (%d,%d) L%d", frames, what, player.x(), player.y(), player.layer()));
    }

    public AdvanceStage(Stage stage, Tuning tuning, int lives, Sound sound) throws IOException {
        this.stage = stage;
        this.tuning = tuning == null ? Tuning.unleashed() : tuning;
        this.lives = lives;
        this.sound = sound;
        this.art = new Art();
        OriginalSprite sonic = art.sprite(Art.SONIC);
        this.skin = new OriginalSonicSkin(sonic);
        this.camera = new Camera(stage.width(), stage.height());
        this.hud = new Hud(art);
        this.paths = stage.scriptedPaths();
        this.pathCooldown = new int[paths.size()];
        this.map = new OverlayMap(stage.collision());
        List<List<unleashed.advance.stage.LevelTasks.Line>> tk;
        try {
            tk = unleashed.advance.stage.LevelTasks.load(stage.levelIndex());
        } catch (Exception e) {
            tk = new ArrayList<List<unleashed.advance.stage.LevelTasks.Line>>();
        }
        this.tasks = tk;
        this.dialog = new TaskDialog(art.font);
        buildThings();
        StageObject start = stage.first(Kind.PLAYER_START);
        respawnX = start != null ? start.x : 32;
        respawnY = start != null ? start.y : 32;
        respawnLeft = start != null && start.param(0, 0) != 0;
        camera.setView(176, Hud.VIEW_HEIGHT);
        spawnPlayer();
    }

    // =========================================================================== setup

    private void buildThings() {
        List<StageObject> objs = stage.objects();
        for (int i = 0; i < objs.size(); i++) {
            StageObject o = objs.get(i);
            // kinds the original creates nothing for (StageObject.originalCreatesActor) are never drawn
            int spriteKind = o.originalKind > 0 && o.originalKind < 42 && StageObject.originalCreatesActor(o.originalKind)
                    ? o.originalKind : -1;
            Thing t = new Thing(o, things.size(), spriteKind >= 0 ? art.sprite(spriteKind) : null);
            if (t.sprite != null && t.anim >= art.animCount(spriteKind)) t.anim = 0;
            things.add(t);
            switch (o.kind) {
                case RING:
                    if (t.bw == 0) { t.bx = -6; t.by = -12; t.bw = 12; t.bh = 12; }
                    rings.add(t);
                    break;
                case ENEMY:
                    t.dir = o.originalFlip ? -1 : 1; // the original: p0 = 1 flips the sprite and faces left
                    t.flip = t.dir < 0;
                    t.boxFromFrame(tmp);
                    enemies.add(t);
                    targets.add(t);
                    break;
                case ITEM_BOX:
                    t.anim = rewardAnim(o.param(0, 0));
                    targets.add(t);
                    touchers.add(t);
                    break;
                case PLATFORM:
                    setupPlatform(t);
                    solids.add(t);
                    touchers.add(t);
                    break;
                case DECORATION:
                    decor.add(t);
                    break;
                case OTHER:
                    if (o.param(0, -1) == StageObject.BEHAVIOR_SWING) {
                        t.anim = 0;
                        t.timer = o.param(3, 0) != 0 ? 45 : 0;
                    }
                    if (o.param(0, -1) == StageObject.BEHAVIOR_RING_REWARD) t.anim = 3;
                    touchers.add(t);
                    break;
                case HAZARD:
                    if (o.param(0, 0) == StageObject.HAZARD_TOUCH) t.anim = Math.max(0, o.param(1, 0));
                    touchers.add(t);
                    break;
                default:
                    touchers.add(t);
                    break;
            }
        }
    }

    /** Item box (original collectible kind 6) monitor animations by reward. */
    static int rewardAnim(int reward) {
        switch (reward) {
            case StageObject.REWARD_RING_BUNDLE: return 0;
            case StageObject.REWARD_BOOST: return 3;
            case StageObject.REWARD_SHIELD: return 6;
            case StageObject.REWARD_INVINCIBLE: return 10;
            case StageObject.REWARD_EXTRA_LIFE: return 13;
            default: return 0;
        }
    }

    private void setupPlatform(Thing t) {
        StageObject o = t.o;
        int mode = o.param(0, 0);
        if (mode == StageObject.PLATFORM_MOVING) {
            t.solid = CollisionMap.TOP_ONLY;
            if (t.bw == 0) { t.bx = -20; t.by = -4; t.bw = 40; t.bh = 8; }
            t.vx = o.param(4, 0); // travel left to go, px (signed)
            t.timer = 0;
        } else if (mode == StageObject.PLATFORM_CRUSHER) {
            t.anim = 0;
            t.solid = CollisionMap.SOLID;
            t.boxFromFrame(tmp);
            int speed = o.param(7, 0) << 8;
            int v = tickSpeedToFrame(o.param(6, 0) == 0 ? -speed : speed);
            if (o.param(5, 0) == 1) t.vx = v; else t.vy = v;
        } else {
            t.solid = 0; // lift / air bubble: carries the player, not solid
            t.anim = 1;
            if (t.bw == 0) t.boxFromFrame(tmp);
            if (t.bw == 0) { t.bx = -12; t.by = -24; t.bw = 24; t.bh = 24; }
        }
        updateSolidBox(t);
    }

    private void updateSolidBox(Thing t) {
        t.sl = t.px() + t.bx;
        t.st = t.py() + t.by;
        t.sr = t.sl + t.bw;
        t.sb = t.solid == CollisionMap.TOP_ONLY ? t.st + Math.min(t.bh, 8) : t.st + t.bh;
    }

    private void spawnPlayer() {
        player = new Player(tuning);
        player.spawn(respawnX, respawnY);
        player.setLayer(0);
        player.setFacingLeft(respawnLeft);
        player.setBoostEnergy(START_ENERGY);
        player.setHomingTargets(homing);
        player.update(0, map);
        prevPX = player.xSub();
        prevPY = player.ySub();
        ride = RIDE_NONE;
        deadFrames = -1;
        launchAnim = -1;
        air = AIR_FULL;
        camera.snap(player.x(), player.y(), respawnLeft);
    }

    /** Back to the start: time, rings, objects (the lives stay). */
    public void restart() {
        int keepLives = lives;
        things.clear(); rings.clear(); solids.clear(); enemies.clear(); targets.clear(); touchers.clear(); decor.clear();
        loose.clear(); effects.clear();
        buildThings();
        StageObject start = stage.first(Kind.PLAYER_START);
        respawnX = start != null ? start.x : 32;
        respawnY = start != null ? start.y : 32;
        respawnTime = 0;
        timeFrames = 0;
        ringCount = 0; enemyCount = 0; itemCount = 0; shield = false; invincible = 0;
        goalFrames = -1; status = RUNNING; lives = keepLives;
        dialog.clear();
        ghostSaved = false;
        java.util.Arrays.fill(pathCooldown, 0);
        spawnPlayer();
    }

    /**
     * A Time Attack run: the game's best time for the banner ({@code bestMs} 0 for none, shown as
     * {@code bestText}), and the ghost run when that extra is on.
     */
    public void setTimeAttack(int bestMs, String bestText) {
        this.timeAttack = true;
        this.bestMs = bestMs;
        this.bestText = bestText;
        if (Extras.ghostRun && ghost == null) ghost = new AdvanceGhost(stage.levelIndex());
    }

    // =========================================================================== homing targets

    private final HomingTargets homing = new HomingTargets() {
        @Override
        public int find(int x, int y, boolean facingLeft, int range, int[] out) {
            int best = -1;
            long bestD = Long.MAX_VALUE;
            for (Thing t : targets) {
                if (!t.alive || t.state != 0) continue;
                int tx = t.px() + t.bx + t.bw / 2, ty = t.py() + t.by + t.bh / 2;
                if (!HomingTargets.inCone(x, y, facingLeft, range, tx, ty)) continue;
                long d = (long) (tx - x) * (tx - x) + (long) (ty - y) * (ty - y);
                if (d < bestD) {
                    bestD = d;
                    best = t.index;
                    out[0] = tx;
                    out[1] = ty;
                }
            }
            return best;
        }

        @Override
        public boolean position(int id, int[] out) {
            if (id < 0 || id >= things.size()) return false;
            Thing t = things.get(id);
            if (!t.alive || t.state != 0) return false;
            out[0] = t.px() + t.bx + t.bw / 2;
            out[1] = t.py() + t.by + t.bh / 2;
            return true;
        }
    };

    // =========================================================================== update

    /** One 60 Hz update with the held {@link Buttons}. */
    public void step(int buttons) {
        frames++;
        if (status != RUNNING) {
            return;
        }
        prevPX = player.xSub();
        prevPY = player.ySub();
        for (Thing t : things) {
            t.prevX = t.x;
            t.prevY = t.y;
        }
        if (goalFrames >= 0) {
            // past the goal: run on without control, then hand over
            buttons = player.facingLeft() ? Buttons.LEFT : Buttons.RIGHT;
            if (++goalFrames >= GOAL_FRAMES) {
                status = CLEARED;
                return;
            }
        } else {
            timeFrames++;
        }
        if (deadFrames >= 0) {
            player.update(0, map);
            if (++deadFrames >= DEATH_FRAMES) {
                afterDeath();
            }
            updateThings();
            updateCamera(buttons);
            stepPose();
            return;
        }
        player.setRings(ringCount);
        movePlatforms();
        if (ride != RIDE_NONE) {
            stepRide(buttons);
        } else {
            map.waterSpeed = Math.abs(player.isOnGround() ? player.groundSpeed() : player.velX());
            player.update(buttons, map);
            tryStartRide();
        }
        keepInStage();
        playerEvents();
        if (player.isOnGround()) launchAnim = -1;
        for (int i = 0; i < pathCooldown.length; i++) {
            if (pathCooldown[i] > 0) pathCooldown[i]--;
        }
        if (invincible > 0) invincible--;
        updateThings();
        interact();
        updateLoose();
        updateEffects();
        checkRegions();
        dialog.step();
        if (player.isDead() && deadFrames < 0) {
            deadFrames = 0;
        }
        updateCamera(buttons);
        stepPose();
        if (ghost != null) {
            if (goalFrames < 0) {
                ghost.record(timeFrames, player.x(), player.y() - (ride == RIDE_SWING ? SWING_FEET : 0), sonicAnim(), // drawn as Sonic is (see draw)
                        skin instanceof OriginalSonicSkin ? ((OriginalSonicSkin) skin).aframe() : 0,
                        pose.facingLeft, pose.hidden || player.isDead());
            } else if (!ghostSaved) {
                ghostSaved = true;
                if (ghost.finished(timeFrames)) log("new ghost run");
            }
        }
    }

    /**
     * The original keeps the player inside the level (the camera's bounds, Player.keepInsideUpdateRect)
     * and a fall below the bottom is a fall into a pit. Outside the map is solid for the engine, so
     * this only catches what got past that (a launch or a ride ending outside).
     */
    private void keepInStage() {
        if (player.isDead()) return;
        int x = player.x(), w = stage.width();
        if (x < 0 || x > w) {
            int nx = Math.max(0, Math.min(w, x));
            log("kept inside the stage from x " + x);
            player.setAirborne(nx << 8, player.ySub(), 0, player.velY(), false);
        }
        if (player.y() > stage.height() + 8) {
            log("fell out of the stage");
            player.kill();
            deadFrames = 0;
        }
    }

    private void playerEvents() {
        int ev = player.events();
        if ((ev & PlayerEvent.JUMPED) != 0) sfx(Extras.SFX_JUMP);
        if ((ev & PlayerEvent.BOOST_START) != 0) sfx(Extras.SFX_BOOST);
        if ((ev & PlayerEvent.SPINDASH_RELEASE) != 0) sfx(Extras.SFX_SPIN_DASH);
        if ((ev & PlayerEvent.HOMING_START) != 0) sfx(Extras.SFX_HOMING);
        if ((ev & PlayerEvent.DIED) != 0) sfx(Extras.SFX_DEATH);
        if ((ev & PlayerEvent.HOMING_HIT) != 0) {
            sfx(Extras.SFX_HOMING_HIT);
            int id = player.lastHomingTarget();
            if (id >= 0 && id < things.size()) {
                Thing t = things.get(id);
                if (t.o.kind == Kind.ENEMY) destroyEnemy(t, false);
                else if (t.o.kind == Kind.ITEM_BOX) breakBox(t);
            }
        }
    }

    private void sfx(int effect) {
        if (sound != null) sound.play(effect);
    }

    private void afterDeath() {
        log("respawn, lives " + lives);
        if (lives > 0) {
            lives--;
            ringCount = 0;
            shield = false;
            invincible = 0;
            timeFrames = respawnTime;
            loose.clear();
            spawnPlayer();
        } else {
            status = FAILED;
        }
    }

    // ---------------------------------------------------------------- platforms

    private void movePlatforms() {
        for (Thing t : solids) {
            int ox = t.x, oy = t.y;
            StageObject o = t.o;
            int mode = o.param(0, 0);
            if (mode == StageObject.PLATFORM_MOVING) {
                stepPlatformAnim(t);
                int speed = tickSpeedToFrame(o.param(2, 0) << 8);
                if (speed != 0 && o.param(4, 0) != 0) {
                    if (t.state == 0) {
                        if (++t.timer > ticksToFrames(o.param(3, 0))) { t.state = 1; t.timer = 0; }
                    } else {
                        // travel t.vx px (signed) from the current rest point, then wait and come back
                        int left = (t.vx << 8) - t.cooldown; // cooldown holds the distance done (Q8, signed)
                        int stepQ8 = Math.min(Math.abs(left), speed) * Integer.signum(left);
                        if (o.param(1, 0) == 0) t.x += stepQ8; else t.y += stepQ8;
                        t.cooldown += stepQ8;
                        if (Math.abs((t.vx << 8) - t.cooldown) == 0) {
                            t.state = 0;
                            t.cooldown = 0;
                            t.vx = -t.vx;
                        }
                    }
                }
            } else if (mode == StageObject.PLATFORM_CRUSHER) {
                t.x += t.vx;
                t.y += t.vy;
                int x0 = o.param(1, 0), y0 = o.param(2, 0), x1 = o.param(3, 0), y1 = o.param(4, 0);
                int l = t.px() + t.bx, tp = t.py() + t.by;
                if (t.vx != 0) {
                    if (l <= x0) { t.x = (x0 - t.bx) << 8; t.vx = Math.abs(t.vx); }
                    else if (l + t.bw >= x1) { t.x = (x1 - t.bx - t.bw) << 8; t.vx = -Math.abs(t.vx); }
                } else if (t.vy != 0) {
                    if (tp <= y0) { t.y = (y0 - t.by) << 8; t.vy = Math.abs(t.vy); }
                    else if (tp + t.bh >= y1) { t.y = (y1 - t.by - t.bh) << 8; t.vy = -Math.abs(t.vy); }
                }
            } else if (mode == StageObject.PLATFORM_LIFT) {
                stepLift(t);
            }
            t.moveX = t.x - ox;
            t.moveY = t.y - oy;
            // carry a player standing on it
            if (t.solid != 0 && (t.moveX != 0 || t.moveY != 0) && ride == RIDE_NONE && player.isOnGround()) {
                int fx = player.x(), fy = player.y();
                if (fx >= t.sl - 2 && fx <= t.sr + 2 && fy >= t.st - 2 && fy <= t.st + 3) {
                    player.moveBy(t.moveX, t.moveY);
                }
            }
            updateSolidBox(t);
        }
    }

    /**
     * A moving platform's animation, as the original's updateMovingPlatform: stood on, it plays
     * its "touched" animation (variant + 1); when an animation ends, the touched one goes on to
     * variant + 2 and that one back to the variant. Its solid top is the shown frame's collision
     * rectangle, so variant 3 (the stepping stones of the water stages) crumbles 1.6 s after the
     * player steps on it, lets the player drop for 0.8 s, then comes back. Variants 15 and 21 break
     * for good once stood on.
     */
    private void stepPlatformAnim(Thing t) {
        int v = t.o.param(5, 0);
        if (t.sprite == null || v < 0 || v >= art.animCount(t.o.originalKind)) return;
        boolean on = ride == RIDE_NONE && player.isOnGround() && !player.isDead() && t.solid != 0 && t.bw > 0
                && player.x() >= t.sl - 2 && player.x() <= t.sr + 2 && player.y() >= t.st - 2 && player.y() <= t.st + 3;
        if (on && !t.contact && t.anim == v) {
            if (v == 15 || v == 21) {
                if (16 < art.animCount(t.o.originalKind)) t.setAnim(16, true);
                t.state = 3;
            } else if (v + 1 < art.animCount(t.o.originalKind)) {
                t.setAnim(v + 1, true);
            }
        }
        t.contact = on;
        if (t.anim != v && t.animDone()) {
            if (t.state == 3) {
                effect(21, 0, t.px(), t.py());
                t.alive = false;
                return;
            }
            int next = t.anim % 3 == 1 ? v + 2 : v;
            t.setAnim(next < art.animCount(t.o.originalKind) ? next : v, next != v);
        }
        // the solid top is the shown frame's collision rectangle (none: nothing to stand on)
        int f = Math.min(t.aframe, t.frames() - 1);
        if (t.sprite.aframeRectCount(t.anim, f) > 0) {
            t.sprite.aframeRect(t.anim, f, 0, t.flip ? 1 : 0, tmp);
            t.bx = tmp[0]; t.by = tmp[1]; t.bw = tmp[2]; t.bh = tmp[3];
        } else {
            t.bw = 0;
        }
    }

    private void stepLift(Thing t) {
        if (t.cooldown > 0) t.cooldown--;
        switch (t.state) {
            case 0: // waiting for the player
                break;
            case 1: // carrying (stepRide moves it)
                break;
            case 2: // popped: hidden for 20 ticks, then back at its place
                if (t.animDone()) t.hidden = true;
                if (++t.timer > ticksToFrames(20)) {
                    t.timer = 0;
                    t.hidden = false;
                    t.x = t.o.x << 8;
                    t.y = t.o.y << 8;
                    t.setAnim(1, false);
                    t.state = 0;
                }
                break;
            default:
                break;
        }
    }

    // ---------------------------------------------------------------- objects

    private void updateThings() {
        for (Thing t : things) {
            if (!t.alive) continue;
            if (t.cooldown > 0 && t.o.kind != Kind.PLATFORM) t.cooldown--;
            switch (t.o.kind) {
                case ENEMY:
                    stepEnemy(t);
                    break;
                case SPRING: case DASH_PANEL: case BOOST_RING:
                    if (t.state == 1 && t.animDone()) { t.state = 0; t.setAnim(Math.max(0, t.o.originalAnim), false); }
                    break;
                case ITEM_BOX:
                    if (t.state == 1) {
                        t.y -= 192; // the icon rises
                        if (++t.timer > 40) t.alive = false;
                    }
                    break;
                case CHECKPOINT:
                    if (t.state == 1 && t.animDone()) { t.state = 2; t.setAnim(2, false); }
                    break;
                case OTHER:
                    if (t.o.param(0, -1) == StageObject.BEHAVIOR_SWING) stepSwingAngle(t);
                    if (t.o.param(0, -1) == StageObject.BEHAVIOR_RING_REWARD && t.state == 1 && t.animDone()) {
                        scatter(t.px(), t.py() - 8, 10, 30);
                        log("ring reward #" + t.index);
                        sfx(Extras.SFX_RING);
                        t.alive = false;
                    }
                    break;
                case HAZARD:
                    if (t.o.param(0, 0) == StageObject.HAZARD_TOUCH) t.boxFromFrame(tmp);
                    break;
                default:
                    break;
            }
            t.animate();
        }
    }

    /** Enemy speeds (the original's px per 62 ms tick, in real time). */
    static final int ENEMY_WALK = tickSpeedToFrame(512), ENEMY_CHARGE = tickSpeedToFrame(1536);
    /** The leaping enemy (Actor.updateLeapingEnemy): up at 20 px per tick, 2 px per tick less each tick, so 110 px in 21 ticks (1.3 s). */
    static final int LEAP_SPEED = Tuning.q(5.64), LEAP_GRAVITY = 37;
    private static final int E_PATROL = 0, E_TURN = 1, E_WINDUP = 2, E_CHARGE = 3;

    /**
     * Enemies move by the original's rules (Actor.updatePatrollingEnemy, updateLeapingEnemy):
     * the robot and the crab patrol their box (48 px in from each side) at 2 px per tick, play
     * their turn animation at the ends, and when the player is in the box, ahead and within 80 px,
     * wind up and charge at 6 px per tick for up to 80 px. The fish waits until the player is in its
     * box, then leaps 110 px and falls back.
     */
    private void stepEnemy(Thing t) {
        StageObject o = t.o;
        if (t.state == 1) { // destroyed: the smoke plays
            if (++t.timer > 40) t.alive = false;
            return;
        }
        int kind = o.param(0, 4);
        int x0 = o.param(2, o.x - 60), y0 = o.param(3, o.y - 60), x1 = o.param(4, o.x + 60), y1 = o.param(5, o.y);
        player.getHitbox(hit);
        boolean playerInBox = !player.isDead() && hit[0] < x1 && hit[0] + hit[2] > x0 && hit[1] < y1 && hit[1] + hit[3] > y0;
        if (kind == 38) {
            if (t.vy == 0 && t.y == (o.y << 8)) {
                if (playerInBox) { t.vy = -LEAP_SPEED; t.setAnim(1, false); }
                else if (t.anim != 0) t.setAnim(0, false);
            }
            if (t.vy != 0) {
                t.y += t.vy;
                t.vy += LEAP_GRAVITY;
                if (t.vy > 0 && t.anim != 2) t.setAnim(2, false);
                if (t.y >= (o.y << 8) && t.vy > 0) { t.y = o.y << 8; t.vy = 0; t.setAnim(0, false); }
            }
            t.boxFromFrame(tmp);
            return;
        }
        int left = x0 + 48, right = x1 - 48;
        if (left >= right) { left = x0; right = x1; }
        switch (t.vx) {
            case E_PATROL: {
                if (t.anim != 0) t.setAnim(0, false);
                int dx = player.x() - t.px();
                if (playerInBox && dx * t.dir > 0 && Math.abs(dx) <= 80 && !player.isInvulnerable() && t.px() > x0 && t.px() < x1
                        && 3 < art.animCount(o.originalKind)) {
                    t.vx = E_WINDUP;
                    t.setAnim(2, true);
                    break;
                }
                int nx = t.x + t.dir * ENEMY_WALK;
                if ((t.dir > 0 && (nx >> 8) > right) || (t.dir < 0 && (nx >> 8) < left)) {
                    t.vx = E_TURN;
                    t.setAnim(1 < art.animCount(o.originalKind) ? 1 : 0, true);
                    break;
                }
                t.x = nx;
                break;
            }
            case E_TURN:
                if (t.animDone()) { t.dir = -t.dir; t.vx = E_PATROL; t.setAnim(0, false); }
                break;
            case E_WINDUP:
                if (t.animDone()) { t.vx = E_CHARGE; t.vy = t.px(); t.setAnim(3, true); }
                break;
            default: { // charge
                int nx = t.x + t.dir * ENEMY_CHARGE;
                if (Math.abs(t.px() - t.vy) >= 80 || (nx >> 8) > x1 || (nx >> 8) < x0) { t.vx = E_PATROL; t.setAnim(0, false); break; }
                t.x = nx;
                break;
            }
        }
        t.flip = t.dir < 0;
        t.boxFromFrame(tmp);
    }

    private void destroyEnemy(Thing t, boolean bounce) {
        if (t.state != 0) return;
        t.state = 1;
        t.timer = 0;
        enemyCount++;
        sfx(Extras.SFX_ENEMY);
        effect(39, 7, t.px(), t.py());
        t.hidden = true;
        if (bounce && !player.isOnGround()) {
            int vy = player.velY();
            player.bounce(player.velX(), vy > 0 ? -Math.max(vy, Tuning.q(3.0)) : Math.min(vy, -Tuning.q(2.0)), false);
        }
    }

    private void breakBox(Thing t) {
        if (t.state != 0) return;
        log("item box #" + t.index + " reward " + t.o.param(0, 0));
        t.state = 1;
        t.timer = 0;
        itemCount++;
        sfx(Extras.SFX_ITEM);
        t.setAnim(rewardAnim(t.o.param(0, 0)) + 1, false);
        switch (t.o.param(0, 0)) {
            case StageObject.REWARD_RING_BUNDLE:
                addRings(5);
                player.addBoostEnergy(5 * RING_ENERGY);
                break;
            case StageObject.REWARD_BOOST:
                player.addBoostEnergy(300);
                break;
            case StageObject.REWARD_SHIELD:
                shield = true;
                break;
            case StageObject.REWARD_INVINCIBLE:
                invincible = INVINCIBLE_FRAMES;
                break;
            case StageObject.REWARD_EXTRA_LIFE:
                lives = Math.min(99, lives + 1);
                break;
            default:
                addRings(1);
                break;
        }
        if (!player.isOnGround() && player.velY() > 0 && player.isAttacking()) { // jumped on: the Advance monitor bounce
            player.bounce(player.velX(), -Math.max(player.velY(), Tuning.q(3.0)), false);
        }
    }

    private void addRings(int n) {
        if (n > 1) log("+" + n + " rings");
        ringCount = Math.min(999, ringCount + n);
        player.addBoostEnergy(n * RING_ENERGY);
    }

    /** Touches between the player and the objects. */
    private void interact() {
        if (player.isDead() || goalFrames >= 0) return;
        player.getHitbox(hit);
        int hl = hit[0], ht = hit[1], hw = hit[2], hh = hit[3];
        int fx = player.x(), fy = player.y();
        // rings
        for (Thing t : rings) {
            if (t.alive && t.state == 0 && t.touches(hl, ht, hw, hh, 0)) {
                t.state = 1;
                t.alive = false;
                effect(6, 9, t.px(), t.py());
                addRings(1);
                sfx(Extras.SFX_RING);
            }
        }
        // enemies
        boolean attacking = player.isAttacking() || invincible > 0;
        for (Thing t : enemies) {
            if (!t.alive || t.state != 0 || !t.touches(hl, ht, hw, hh, 0)) continue;
            if (attacking) destroyEnemy(t, true);
            else hurtPlayer(t.px() < fx);
        }
        for (Thing t : touchers) {
            if (!t.alive) continue;
            StageObject o = t.o;
            switch (o.kind) {
                case SPRING: case DASH_PANEL: case BOOST_RING:
                    if (t.cooldown == 0 && ride == RIDE_NONE && touchesBox(t, hl, ht, hw, hh, 2)) fireLauncher(t);
                    break;
                case ITEM_BOX:
                    // the original collects every reward on touch (Actor.updateCollectibleState), no attack needed
                    if (t.state == 0 && t.touches(hl, ht, hw, hh, 0)) breakBox(t);
                    break;
                case CHECKPOINT:
                    // the original touches its sprite's box (Actor contact); without one, 20 px around its base
                    boolean onCp = t.bw > 0 && t.bh > 0 ? t.touches(hl, ht, hw, hh, 0)
                            : Math.abs(fx - t.px()) <= 20 && fy <= t.py() + 4 && fy >= t.py() - 56;
                    if (t.state == 0 && onCp) {
                        t.state = 1;
                        t.setAnim(1, true);
                        respawnX = t.px();
                        respawnY = t.bh > 0 ? t.py() + t.by + t.bh - 1 : t.py(); // the post's foot
                        respawnTime = timeFrames;
                        log("checkpoint");
                        respawnLeft = player.facingLeft();
                        sfx(Extras.SFX_ITEM);
                    }
                    break;
                case GOAL:
                    if (fx >= o.param(0, 0) && fx <= o.param(2, 0) && fy >= o.param(1, 0) && fy <= o.param(3, 0)) {
                        goalFrames = 0;
                    }
                    break;
                case LAYER_SWITCH:
                    if (Math.abs(fx - o.x) <= o.param(0, 0) / 2 && fy <= o.y && fy >= o.y - o.param(1, 0)
                            && (o.param(4, 0) == 0 || player.isOnGround())) {
                        int v = player.velX();
                        if (v > 0) player.setLayer(o.param(2, 0));
                        else if (v < 0) player.setLayer(o.param(3, 0));
                    }
                    break;
                case HAZARD: {
                    int type = o.param(0, 0);
                    if (type == StageObject.HAZARD_TOUCH) {
                        if (t.bw > 0 && t.bh > 0 && t.touches(hl, ht, hw, hh, 0)) hurtPlayer(t.px() < fx);
                    } else if (ride == RIDE_NONE) { // a scripted path over a pit carries the player safely
                        int w = o.param(1, 0), h = o.param(2, 0);
                        if (fx >= o.x - w / 2 && fx <= o.x + w / 2 && fy >= o.y - h - 2 && fy <= o.y) {
                            player.kill();
                            deadFrames = 0;
                            log("deadly floor/pit #" + t.index);
                        }
                    }
                    break;
                }
                case PLATFORM:
                    if (o.param(0, 0) == StageObject.PLATFORM_CRUSHER) {
                        int cx = player.centerX(), cy = player.centerY();
                        if (cx > t.sl + 2 && cx < t.sr - 2 && cy > t.st + 2 && cy < t.sb - 2) {
                            player.kill();
                            deadFrames = 0;
                        }
                    } else if (o.param(0, 0) == StageObject.PLATFORM_LIFT && t.state == 0 && ride == RIDE_NONE
                            && t.cooldown == 0 && t.touches(hl, ht, hw, hh, 0)) {
                        startLift(t);
                    }
                    break;
                case OTHER: {
                    int beh = o.param(0, -1);
                    if (beh == StageObject.BEHAVIOR_TRIGGER && o.param(1, 0) == 103 && o.param(2, 0) == 0 && o.param(5, -1) >= 0) {
                        // a task trigger: the player in its region starts the task (Actor.updateRegionActorTrigger); one shot
                        int w = o.param(3, 0), h = o.param(4, 0);
                        if (fx >= o.x - w / 2 && fx <= o.x + w / 2 && fy >= o.y - h && fy <= o.y) {
                            t.alive = false;
                            int task = o.param(5, -1);
                            if (showDialogs && task < tasks.size() && !tasks.get(task).isEmpty()) {
                                log("task " + task + " dialog");
                                dialog.add(tasks.get(task));
                            }
                        }
                    } else if (beh == StageObject.BEHAVIOR_RING_REWARD && t.state == 0 && fx > t.px() + t.bx && fx < t.px() + t.bx + t.bw
                            && player.centerY() > t.py() + t.by && player.centerY() < t.py() + t.by + t.bh) {
                        t.state = 1;
                        t.setAnim(4, true);
                    } else if (beh == StageObject.BEHAVIOR_SWING && ride == RIDE_NONE && t.cooldown == 0 && !player.isOnGround()) {
                        int[] end = swingEnd(t);
                        if (Math.abs(player.centerX() - end[0]) <= 12 && Math.abs(player.centerY() - 10 - end[1]) <= 16) {
                            ride = RIDE_SWING;
                            rideThing = t;
                            sfx(Extras.SFX_SPRING);
                        }
                    }
                    break;
                }
                default:
                    break;
            }
        }
        // scattered rings
        for (int i = loose.size() - 1; i >= 0; i--) {
            int[] r = loose.get(i);
            if (r[4] < SCATTER_DELAY) continue;
            int rx = r[0] >> 8, ry = r[1] >> 8;
            if (rx + 6 > hl && rx - 6 < hl + hw && ry + 6 > ht && ry - 6 < ht + hh) {
                loose.remove(i);
                effect(6, 9, rx, ry + 6);
                addRings(1);
                sfx(Extras.SFX_RING);
            }
        }
    }

    private boolean touchesBox(Thing t, int hl, int ht, int hw, int hh, int grow) {
        if (t.bw > 0 && t.bh > 0) return t.touches(hl, ht, hw, hh, grow);
        int x = t.px() - 12, y = t.py() - 20;
        return hl < x + 24 && hl + hw > x && ht < y + 24 && ht + hh > y;
    }

    /** Springs, dash panels and boost rings: the original's launch speeds, converted. */
    private void fireLauncher(Thing t) {
        StageObject o = t.o;
        int vx = PhysicsRunCheck.toAdvance(o.param(0, 0), tuning), vy = PhysicsRunCheck.toAdvance(o.param(1, 0), tuning);
        int v = o.param(2, 0);
        if (o.kind == Kind.SPRING) {
            if (o.param(3, 0) != 0 && player.isOnGround()) {
                player.bounce(vx, 0, true); // ground spring: stays on the ground
                launchAnim = -1;
            } else {
                player.bounce(vx, vy, true);
                launchAnim = springPose(v);
            }
            t.setAnim(v + 8 < art.animCount(o.originalKind) ? v + 8 : t.anim, true);
            t.state = 1;
        } else if (o.kind == Kind.DASH_PANEL) {
            if (!player.isOnGround() && isFloorPanel(t)) dropOntoPanelGround(t, vx);
            if (player.isOnGround() && vy == 0) player.launch(vx, 0);
            else player.launch(vx, vy);
            launchAnim = -1;
        } else if (o.param(3, 0) == 1) {
            // no gravity, no control (the original's flags p5, p6): a straight line at the ring's speed, in real time
            snapToLauncher(t);
            player.launchStraight(tickSpeedToFrame(o.param(0, 0) << 8), tickSpeedToFrame(o.param(1, 0) << 8), STRAIGHT_MAX_FRAMES);
            launchAnim = vy > 0 ? 66 : vx < 0 ? 64 : 60 + Math.max(0, Math.min(7, v - 32));
        } else {
            snapToLauncher(t);
            player.launch(vx, vy);
            launchAnim = vy > 0 ? 66 : vx < 0 ? 64 : 60 + Math.max(0, Math.min(7, v - 32));
        }
        t.cooldown = 20;
        sfx(Extras.SFX_SPRING);
        log(o.kind + " #" + t.index + " v" + v + " (" + o.param(0, 0) + "," + o.param(1, 0) + ")@" + o.x + "," + o.y);
    }

    /** A floor dash panel (variants 40 and 44: the original puts the player on its ground, see {@link #dropOntoPanelGround}). */
    private static boolean isFloorPanel(Thing t) {
        int v = t.o.param(2, 0);
        return t.o.kind == Kind.DASH_PANEL && t.o.param(1, 0) == 0 && (v == 40 || v == 44);
    }

    /** Feet more than this under a dash panel's ground count as under it (a player leaving a rail end sits a pixel or two low). */
    static final int PANEL_UNDER = 4;

    /** How far below a dash panel's box the ground is looked for when it is touched in the air. */
    static final int PANEL_DROP_MAX = 64;

    /**
     * A floor dash panel (variants 40 and 44) touched in the air: as the original
     * (Actor.updatePlayerLauncher, cases 40 / 44: Player.dropUntilGroundContact, then 10 px past the
     * panel's far edge), the player is put on the ground the panel stands on, so the launch runs along
     * it. Without this a player sprung up past a panel from below is launched at its own height, under
     * the ledge (Apotos act 1's last spring sent Sonic round under the goal ledge for ever). Nothing
     * changes when no ground is found within {@link #PANEL_DROP_MAX} px under the panel.
     */
    private void dropOntoPanelGround(Thing t, int vx) {
        int left = t.bw > 0 ? t.px() + t.bx : t.px() - 12, right = t.bw > 0 ? left + t.bw - 1 : t.px() + 12;
        int top = t.bh > 0 ? t.py() + t.by : t.py() - 20, bottom = t.bh > 0 ? top + t.bh - 1 : t.py();
        int x = vx > 0 ? right + 10 : vx < 0 ? left - 10 : (left + right) / 2;
        int from = (top + bottom) / 2 - 16; // the box's middle, raised one tile (dropUntilGroundContact)
        int layer = player.layer();
        if (map.solid(x, from, layer) != CollisionMap.EMPTY) return;
        int floor = Integer.MAX_VALUE, last = bottom + PANEL_DROP_MAX;
        for (int y = from + 1; y <= last; y++) {
            if (map.solid(x, y, layer) != CollisionMap.EMPTY) { floor = y; break; }
        }
        // the original's ground is its paths: a grind rail under the panel counts (it is no collision here)
        for (StagePath p : paths) {
            if (p.behavior != StageObject.BEHAVIOR_GRIND_RAIL) continue;
            for (int i = 0; i + 1 < p.xs.length; i++) {
                int x0 = p.xs[i], x1 = p.xs[i + 1];
                if (x < Math.min(x0, x1) || x > Math.max(x0, x1) || x0 == x1) continue;
                int y = p.ys[i] + (p.ys[i + 1] - p.ys[i]) * (x - x0) / (x1 - x0);
                if (y > from && y <= last && y < floor) floor = y;
            }
        }
        // from above (falling onto the panel) the launch lands on that ground anyway: only a player under it is moved
        if (floor == Integer.MAX_VALUE || player.y() <= floor + PANEL_UNDER) return;
        player.setAirborne(x << 8, (floor - 1) << 8, 0, 0, false);
        log("dash panel #" + t.index + ": onto the ground at (" + x + "," + floor + ")");
    }

    /** The original's jumps fall at 4 px per tick squared (GRAVITY_JUMP): speeds scale by sqrt(g / 4) to keep heights and distances. */
    static final double JUMP_SCALE = Math.sqrt(42 / 256.0 / 4);

    /** Longest straight boost-ring flight (a safety net; the stages chain the rings into ground or the next ring). */
    static final int STRAIGHT_MAX_FRAMES = 180;

    /** Boost rings put the player at their centre before the launch (Actor.updatePlayerLauncher, variants 32-39). */
    private void snapToLauncher(Thing t) {
        int cx = t.bw > 0 ? t.px() + t.bx + t.bw / 2 : t.px(), cy = t.bh > 0 ? t.py() + t.by + t.bh / 2 : t.py() - 12;
        // feet = centre + the body's half height
        player.setAirborne(cx << 8, (cy + player.hitHeight() / 2) << 8, 0, 0, false);
    }

    /** The original's player animation for a spring variant (Actor.initTypeParams, TYPE_LAUNCHER). */
    static int springPose(int v) {
        if (v >= 0 && v <= 7) return 52 + v;
        if (v >= 16 && v <= 23) return 52 + v - 16;
        if (v >= 57 && v <= 64) return 52 + v - 57;
        if (v == 54 || v == 55) return 54;
        return 54;
    }

    private void hurtPlayer(boolean fromLeft) {
        if (player.isInvulnerable() || player.isDead()) return;
        if (ride != RIDE_NONE) endRide(0, 0);
        if (ringCount > 0) {
            if (!player.hurt(fromLeft)) return;
            scatter(player.centerX(), player.centerY(), Math.min(ringCount, MAX_SCATTER), 0);
            ringCount = 0;
            sfx(Extras.SFX_RING_LOSS);
        } else if (shield) {
            if (!player.hurt(fromLeft)) return;
            shield = false;
            sfx(Extras.SFX_HURT);
        } else {
            player.kill();
            deadFrames = 0;
            log("killed (no rings)");
        }
    }

    /**
     * Scatters {@code n} rings from (x, y) the Sonic Advance way: up to 16 in an inner circle at 4
     * px/frame and the rest in an outer one at 2, evenly spread over the upper and lower halves.
     */
    void scatter(int x, int y, int n, int delayDone) {
        int inner = Math.min(16, n);
        for (int i = 0; i < n; i++) {
            boolean outer = i >= inner;
            int count = outer ? n - inner : inner;
            int k = outer ? i - inner : i;
            double a = Math.PI / 2 + (k + 0.5) * 2 * Math.PI / count; // starting straight up
            double sp = outer ? 2.0 : 4.0;
            int vx = (int) Math.round(Math.cos(a) * sp * 256), vy = (int) Math.round(-Math.sin(a) * sp * 256);
            loose.add(new int[] {x << 8, y << 8, vx, vy, delayDone});
        }
    }

    /** Scattered rings still around (for tests). */
    int looseRings() {
        return loose.size();
    }

    private void updateLoose() {
        CollisionMap m = stage.collision();
        for (int i = loose.size() - 1; i >= 0; i--) {
            int[] r = loose.get(i);
            r[4]++;
            if (r[4] >= SCATTER_LIFE) { loose.remove(i); continue; }
            r[3] = Math.min(r[3] + 24, Tuning.q(8));
            int nx = r[0] + r[2], ny = r[1] + r[3];
            if (m.solid(nx >> 8, r[1] >> 8, 0) == CollisionMap.SOLID) { r[2] = -r[2] * 3 / 4; nx = r[0]; }
            if (r[3] > 0 && m.solid(nx >> 8, ny >> 8, 0) != CollisionMap.EMPTY) {
                r[3] = -r[3] * 3 / 4;
                ny = r[1];
            } else if (r[3] < 0 && m.solid(nx >> 8, (ny >> 8) - 8, 0) == CollisionMap.SOLID) {
                r[3] = 0;
                ny = r[1];
            }
            r[0] = nx;
            r[1] = ny;
        }
    }

    private void effect(int kind, int anim, int x, int y) {
        OriginalSprite s = art.sprite(kind);
        if (s == null || anim >= art.animCount(kind)) return;
        effects.add(new int[] {kind, anim, x, y, 0, 0});
    }

    private void updateEffects() {
        for (int i = effects.size() - 1; i >= 0; i--) {
            int[] e = effects.get(i);
            OriginalSprite s = art.sprite(e[0]);
            e[4] += 50;
            int dur = Math.max(1, s.aframeTimeMs(e[1], e[5])) * 3;
            while (e[4] >= dur) {
                e[4] -= dur;
                e[5]++;
                if (e[5] >= s.aframeCount(e[1])) { effects.remove(i); break; }
                dur = Math.max(1, s.aframeTimeMs(e[1], e[5])) * 3;
            }
        }
    }

    private int waterTop = Integer.MIN_VALUE;
    /** Air used per update under water: the original takes two thirds of the frame time (Player.updateTimedRegionCountdown), so its 20000 lasts 30 s. */
    static final int AIR_DRAIN = 1000 * 2 / 3 / 60;

    /** Water (air countdown, water physics) and camera regions. */
    private void checkRegions() {
        int cx = player.centerX(), cy = player.centerY();
        boolean inWater = false;
        int[] region = null;
        if (!player.isUnderwater()) waterTop = Integer.MIN_VALUE;
        for (Thing t : touchers) {
            StageObject o = t.o;
            if (o.kind != Kind.OTHER) continue;
            int beh = o.param(0, -1);
            if (beh != StageObject.BEHAVIOR_WATER && beh != StageObject.BEHAVIOR_CAMERA_REGION) continue;
            int w = o.param(1, 0), h = o.param(2, 0);
            boolean in = cx >= o.x - w / 2 && cx < o.x + w / 2 && cy >= o.y - h && cy < o.y;
            if (!in) continue;
            if (beh == StageObject.BEHAVIOR_WATER) { inWater = true; waterTop = o.y - h; }
            else region = new int[] {o.x - w / 2, o.y - h, o.x + w / 2, o.y};
        }
        camera.region = region;
        if (inWater != player.isUnderwater() && !player.isDead()) {
            // the original's splash (player sprite animation 165) at the surface, on the way in and out
            if (waterTop != Integer.MIN_VALUE) effect(Art.SONIC, 165, player.x(), waterTop);
        }
        player.setUnderwater(inWater && !player.isDead());
        if (inWater && ride != RIDE_LIFT && !player.isDead()) {
            air -= AIR_DRAIN;
            if (air < 0) {
                air = 0;
                log("drowned");
                player.kill();
                deadFrames = 0;
            }
        } else {
            air = AIR_FULL;
        }
    }

    // ---------------------------------------------------------------- scripted rides

    private void tryStartRide() {
        if (player.isDead() || player.state() == Player.State.HURT) return;
        int fx = player.x(), fy = player.y();
        for (int i = 0; i < paths.size(); i++) {
            if (pathCooldown[i] > 0) continue;
            StagePath p = paths.get(i);
            if (p.behavior == StageObject.BEHAVIOR_GRIND_RAIL) {
                if (player.isOnGround() || player.velY() >= 0) {
                    double[] near = nearest(p, fx, fy - 1);
                    if (near != null && near[1] <= 8) {
                        startPathRide(i, RIDE_RAIL, near[0]);
                        return;
                    }
                }
            } else if (p.behavior == StageObject.BEHAVIOR_CORKSCREW) {
                int last = p.xs.length - 1;
                if (Math.abs(fx - p.xs[0]) <= 16 && Math.abs(fy - p.ys[0]) <= 24) { startPathRide(i, RIDE_CORKSCREW, 0); return; }
                if (Math.abs(fx - p.xs[last]) <= 16 && Math.abs(fy - p.ys[last]) <= 24) { startPathRide(i, RIDE_CORKSCREW, p.length()); return; }
            }
        }
        if (!player.isOnGround()) {
            for (Thing t : touchers) {
                StageObject o = t.o;
                if (o.kind != Kind.OTHER || o.param(0, -1) != StageObject.BEHAVIOR_ATTACH || t.cooldown > 0) continue;
                int dx = o.param(3, 0), dy = o.param(4, 0);
                // flying into the path's end, not straight away from it (the original snaps anything that crosses it)
                double vlen = Math.hypot(player.velX(), player.velY()), dlen = Math.max(1, Math.hypot(dx, dy));
                double dot = (player.velX() * (double) dx + player.velY() * (double) dy) / dlen;
                if (Math.abs(fx - o.x) <= 14 && Math.abs(fy - o.y) <= 20 && vlen > 2 * 256 && dot > -0.3 * vlen) {
                    int gi = o.param(1, -1);
                    if (gi >= 0 && gi < stage.groundPaths().size()) {
                        ride = RIDE_ATTACH;
                        log("attach path " + gi);
                        ridePath = stage.groundPaths().get(gi);
                        rideAt = 0;
                        double sp = Math.hypot(player.velX(), player.velY()) / 256.0;
                        rideSpeed = Math.max(5.0, sp);
                        rideThing = t;
                        t.cooldown = 60;
                        return;
                    }
                }
            }
        }
    }

    private void startPathRide(int index, int kind, double at) {
        StagePath p = paths.get(index);
        log("ride " + kind + " path " + index + " at " + (int) at);
        ride = kind;
        ridePath = p;
        rideAt = at;
        int seg = segmentAt(p, at);
        double dx = p.xs[seg + 1] - p.xs[seg], dy = p.ys[seg + 1] - p.ys[seg], l = Math.max(1, Math.hypot(dx, dy));
        double along = (player.velX() * dx + player.velY() * dy) / l / 256.0;
        if (kind == RIDE_CORKSCREW) {
            double sp = Math.max(4.0, Math.abs(player.isOnGround() ? player.groundSpeed() / 256.0 : player.velX() / 256.0));
            rideSpeed = at <= 0 ? sp : -sp;
        } else {
            rideSpeed = Math.abs(along) < 2 ? (dx >= 0 == !player.facingLeft() ? 2 : -2) : along;
        }
        pathCooldown[index] = 1 << 20; // until the ride ends
        rideThing = null;
    }

    private void stepRide(int buttons) {
        int pressed = buttons & ~lastRideButtons;
        lastRideButtons = buttons;
        switch (ride) {
            case RIDE_RAIL:
            case RIDE_CORKSCREW:
            case RIDE_ATTACH: {
                StagePath p = ridePath;
                double len = p.length();
                int seg = segmentAt(p, rideAt);
                double dx = p.xs[seg + 1] - p.xs[seg], dy = p.ys[seg + 1] - p.ys[seg], l = Math.max(1, Math.hypot(dx, dy));
                double ux = dx / l, uy = dy / l;
                if (ride == RIDE_RAIL) {
                    rideSpeed += tuning.gravity / 256.0 * uy * 0.8; // slope gravity along the rail
                    if ((buttons & Buttons.BOOST) != 0 && player.boostEnergy() > 0) {
                        rideSpeed += Math.signum(rideSpeed == 0 ? 1 : rideSpeed) * 0.25;
                        player.addBoostEnergy(-tuning.boostDrain);
                    }
                    rideSpeed -= Math.signum(rideSpeed) * Math.min(Math.abs(rideSpeed), 0.008); // a little friction
                    rideSpeed = Math.max(-12, Math.min(12, rideSpeed));
                } else if (ride == RIDE_ATTACH) {
                    rideSpeed -= tuning.gravity / 256.0 * -uy * 0.5;
                    if (rideSpeed < 1) rideSpeed = 1;
                    if (Math.abs(uy) < 0.7 && uy <= 0.0) {
                        // the climb has turned into a slope the engine can run: hand over
                        endRide(ux * rideSpeed, uy * rideSpeed);
                        return;
                    }
                }
                if ((pressed & Buttons.JUMP) != 0 && ride != RIDE_ATTACH) {
                    double vx = ux * rideSpeed, vy = uy * rideSpeed - tuning.jumpSpeed / 256.0;
                    endRide(vx, vy, true);
                    sfx(Extras.SFX_JUMP);
                    return;
                }
                rideAt += rideSpeed;
                if (rideAt <= 0 || rideAt >= len) {
                    rideAt = Math.max(0, Math.min(len, rideAt));
                    // leave a few pixels above the end, so ground (or a one-way band) right there is landed on
                    double[] end = pointAt(p, rideAt);
                    player.setAirborne((int) Math.round(end[0] * 256), (int) Math.round((end[1] - 3) * 256), 0, 0, false);
                    endRide(ux * rideSpeed, Math.min(uy * rideSpeed, 0.5));
                    return;
                }
                double[] pt = pointAt(p, rideAt);
                int sx = (int) Math.round(pt[0] * 256), sy = (int) Math.round((pt[1] + 1) * 256);
                player.setAirborne(sx, sy, (int) (ux * rideSpeed * 256), (int) (uy * rideSpeed * 256), ride == RIDE_RAIL);
                if (rideSpeed != 0) player.setFacingLeft(rideSpeed * ux < 0);
                rideAngle = (int) Math.round(Math.atan2(-uy * Math.signum(rideSpeed == 0 ? 1 : rideSpeed), ux * Math.signum(rideSpeed == 0 ? 1 : rideSpeed)) * 128 / Math.PI) & 255;
                break;
            }
            case RIDE_LIFT: {
                Thing t = rideThing;
                t.y -= LIFT_SPEED;
                t.timer++;
                player.setAirborne(t.x, t.y + (18 << 8), 0, 0, false);
                if (t.timer >= ticksToFrames(2 * t.o.param(1, 10)) || (pressed & Buttons.JUMP) != 0) {
                    t.state = 2;
                    t.timer = 0;
                    t.setAnim(2, true);
                    t.cooldown = 30;
                    endRide(0, (pressed & Buttons.JUMP) != 0 ? -2.5 : 0);
                }
                break;
            }
            case RIDE_SWING: {
                Thing t = rideThing;
                int[] end = swingEnd(t);
                player.setAirborne(end[0] << 8, (end[1] + SWING_FEET) << 8, 0, 0, false);
                if ((pressed & Buttons.JUMP) != 0) {
                    // the original: straight up, pushed by left / right, flung out near the ends of the swing
                    double vx = 0, ph = swingPhase(t);
                    if ((buttons & Buttons.LEFT) != 0) vx -= SWING_PUSH;
                    if ((buttons & Buttons.RIGHT) != 0) vx += SWING_PUSH;
                    if (Math.abs(ph) >= 5.0 / 6) vx = ph < 0 ? -SWING_FLING : SWING_FLING;
                    t.cooldown = 30;
                    endRide(vx, -SWING_JUMP, true);
                    sfx(Extras.SFX_JUMP);
                }
                break;
            }
            default:
                ride = RIDE_NONE;
        }
    }

    private int lastRideButtons;
    private int rideAngle;
    /** Lift speed: the original's 8 px per update, in real time (Q8 px per frame). */
    static final int LIFT_SPEED = 8 * 256 * 1000 / 62 / 60;

    private void startLift(Thing t) {
        ride = RIDE_LIFT;
        rideThing = t;
        t.state = 1;
        t.timer = 0;
        sfx(Extras.SFX_ITEM);
    }

    private void endRide(double vx, double vy) {
        endRide(vx, vy, false);
    }

    private void endRide(double vx, double vy, boolean curled) {
        if (ridePath != null) {
            for (int i = 0; i < paths.size(); i++) {
                if (paths.get(i) == ridePath) pathCooldown[i] = 40;
            }
        }
        if (ride == RIDE_LIFT && rideThing != null && rideThing.state == 1) {
            rideThing.state = 2;
            rideThing.setAnim(2, true);
            rideThing.cooldown = 30;
        }
        player.setAirborne(player.xSub(), player.ySub(), (int) Math.round(vx * 256), (int) Math.round(vy * 256), curled);
        ride = RIDE_NONE;
        ridePath = null;
        rideThing = null;
    }

    static int segmentAt(StagePath p, double at) {
        double s = 0;
        for (int i = 0; i < p.segments(); i++) {
            double l = Math.hypot(p.xs[i + 1] - p.xs[i], p.ys[i + 1] - p.ys[i]);
            if (at <= s + l || i == p.segments() - 1) return i;
            s += l;
        }
        return 0;
    }

    static double[] pointAt(StagePath p, double at) {
        double s = 0;
        for (int i = 0; i < p.segments(); i++) {
            double l = Math.hypot(p.xs[i + 1] - p.xs[i], p.ys[i + 1] - p.ys[i]);
            if (at <= s + l || i == p.segments() - 1) {
                double f = l == 0 ? 0 : Math.max(0, Math.min(1, (at - s) / l));
                return new double[] {p.xs[i] + (p.xs[i + 1] - p.xs[i]) * f, p.ys[i] + (p.ys[i + 1] - p.ys[i]) * f};
            }
            s += l;
        }
        return new double[] {p.xs[0], p.ys[0]};
    }

    /** {arc position, distance} of the nearest point of the polyline to (x, y), or null. */
    static double[] nearest(StagePath p, int x, int y) {
        double best = Double.MAX_VALUE, bestAt = 0, s = 0;
        for (int i = 0; i < p.segments(); i++) {
            double ax = p.xs[i], ay = p.ys[i], dx = p.xs[i + 1] - ax, dy = p.ys[i + 1] - ay;
            double l2 = dx * dx + dy * dy, l = Math.sqrt(l2);
            double f = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / l2));
            double d = Math.hypot(ax + dx * f - x, ay + dy * f - y);
            if (d < best) { best = d; bestAt = s + f * l; }
            s += l;
        }
        return best == Double.MAX_VALUE ? null : new double[] {bestAt, best};
    }

    // ---- swings (Actor.updateSwingingActor): the chain turns at a constant 12.5 degrees per 62 ms tick
    // (2275 / 256 angle units) between +-75 degrees (6 of the player's 12 swing frames each side) and
    // turns back at once: a triangle wave, one swing each way in 24 ticks (1.49 s = 90 updates)

    private static final int SWING_PERIOD = 90;
    /** How far below the swing's end the riding player's feet are (its box hangs from the hand). */
    static final int SWING_FEET = 30;
    private static final double SWING_MAX = Math.toRadians(75);
    /** Release (Player.updateSwinging): up at 5600 (21.9 px per tick, under the jump's 4 px per tick squared gravity), 672 sideways with 1 / 3, 1792 out near the ends; scaled to keep heights and distances. */
    static final double SWING_JUMP = 21.875 * JUMP_SCALE, SWING_PUSH = 2.625 * JUMP_SCALE, SWING_FLING = 7.0 * JUMP_SCALE;

    private void stepSwingAngle(Thing t) {
        t.timer = (t.timer + 1) % SWING_PERIOD;
    }

    /** -1..1 along the swing (triangle wave). */
    private static double swingPhase(Thing t) {
        double u = (double) t.timer / SWING_PERIOD; // 0..1
        return u < 0.5 ? -1 + 4 * u : 3 - 4 * u;
    }

    static double swingAngle(Thing t) {
        return SWING_MAX * swingPhase(t);
    }

    /** Angular speed, radians per update (signed). */
    private static double swingOmega(Thing t) {
        return (t.timer < SWING_PERIOD / 2 ? 1 : -1) * 4 * SWING_MAX / SWING_PERIOD;
    }

    private static double swingLength(Thing t) {
        return Math.max(2, t.o.param(1, 5)) * 9;
    }

    private int[] swingEnd(Thing t) {
        double a = swingAngle(t), l = swingLength(t);
        return new int[] {t.px() + (int) Math.round(Math.sin(a) * l), t.py() + (int) Math.round(Math.cos(a) * l)};
    }

    /** One frame of a swing's drawing: animation, frame and screen position (tests record them). */
    interface SwingPainter {
        void paint(int anim, int frame, int x, int y);
    }

    /** The swing sprite's (pack 7 entry 10) flower head and chain bead. Its animation 2 is another object (night stages' blue hoop), never part of a swing. */
    static final int SWING_HEAD_ANIM = 0, SWING_LINK_ANIM = 1;

    /**
     * Draws a swing as the original (Actor.drawChain, and the 240x320 build's own, the same code) does:
     * the flower head, then the beads, the first 9 px straight below the head and each next one 9 px
     * along the swing's angle, the steps bent down a little towards the middle of the chain (up to a
     * quarter of a step). Nothing at the end: neither build has a handle, Sonic holds the last bead.
     * The original's chain of {@code n} links has {@code n - 1} beads and the player at the last one;
     * here the player hangs {@code n} links down ({@link #swingLength}), so {@code n} beads end at the hand.
     */
    static void drawSwing(int x, int y, double angle, int links, SwingPainter p) {
        p.paint(SWING_HEAD_ANIM, 0, x, y);
        double stepX = 9 * Math.sin(angle), stepY = 9 * Math.cos(angle);
        double lx = x, ly = y + 9;
        for (int k = 1; k <= links; k++) {
            p.paint(SWING_LINK_ANIM, 0, (int) Math.floor(lx), (int) Math.floor(ly));
            // the original's sin((k - 1 << 7) / links) >> 10 on its 256-unit circle: 0 .. 1/4 of a step
            double bend = Math.sin(((k - 1) * 128 / links) * Math.PI / 128) / 4;
            lx += stepX - stepX * bend;
            ly += stepY + stepY * bend;
        }
    }

    // ---------------------------------------------------------------- camera and pose

    private void updateCamera(int buttons) {
        int look = 0;
        Player.State s = player.state();
        if (s == Player.State.LOOKUP) look = -1;
        else if (s == Player.State.CROUCH) look = 1;
        lookFrames = look == 0 ? 0 : lookFrames + 1;
        camera.update(player.x(), player.y(), player.velX(), player.velY(), player.isOnGround() || ride != RIDE_NONE, look, lookFrames);
    }

    private void stepPose() {
        Player.AnimHint h = player.animHint();
        pose.hint = h;
        pose.angle = player.angle();
        pose.onGround = player.isOnGround();
        pose.facingLeft = player.facingLeft();
        pose.speed = player.isOnGround() ? player.groundSpeed() : player.velX();
        pose.launchAnim = launchAnim;
        pose.scriptAnim = -1;
        pose.scriptFrame = 0;
        switch (ride) {
            case RIDE_RAIL:
                pose.scriptAnim = OriginalSonicSkin.GRIND;
                pose.scriptFrame = (frames / 4) & 1;
                break;
            case RIDE_CORKSCREW:
            case RIDE_ATTACH:
                pose.hint = Player.AnimHint.DASH;
                pose.onGround = true;
                pose.angle = rideAngle;
                pose.launchAnim = -1;
                break;
            case RIDE_LIFT:
                pose.scriptAnim = OriginalSonicSkin.LIFT;
                break;
            case RIDE_SWING: {
                pose.scriptAnim = OriginalSonicSkin.SWING;
                int n = 12;
                double a = swingAngle(rideThing) / SWING_MAX; // -1..1
                pose.scriptFrame = (int) Math.round((a + 1) / 2 * (n - 1));
                pose.facingLeft = swingOmega(rideThing) < 0;
                if (pose.facingLeft) pose.scriptFrame = n - 1 - pose.scriptFrame;
                break;
            }
            default:
                break;
        }
        int hk = pose.hint.ordinal();
        pose.hintFrames = hk == lastHint ? pose.hintFrames + 1 : 0;
        lastHint = hk;
        pose.hidden = player.isInvulnerable() && !player.isDead() && (frames & 4) != 0 && player.state() != Player.State.HURT;
        skin.step(pose);
    }

    // =========================================================================== drawing

    /**
     * Draws the stage view (y 16..204), the objects, Sonic and the HUD into {@code g} (w x h),
     * alpha/256 of the way from the previous update to the latest one.
     */
    public void draw(Graphics g, int w, int h, int alpha) {
        if (camera.viewW != w) {
            camera.setView(w, Hud.VIEW_HEIGHT);
            camera.snap(player.x(), player.y(), player.facingLeft());
        }
        alpha = Math.max(0, Math.min(256, alpha));
        int camX = camera.ix(alpha), camY = camera.iy(alpha);
        int top = Hud.VIEW_TOP;
        // HUD = MOBILE: the stage also fills the strips above and below the view, the 240x320 HUD
        // floats over it (as Classic does, docs/ART.md "Bands"); the camera and view are unchanged
        boolean mobileHud = unleashed.hdart.MobileHud.active();
        long t0 = System.nanoTime();
        long t1, t2;
        if (mobileHud) {
            g.setClip(0, 0, w, h);
            g.setColor(0);
            g.fillRect(0, 0, w, h);
            t0 = System.nanoTime();
            stage.drawLayer(g, 0, camX, camY - top, w, h);
            t1 = System.nanoTime();
            stage.drawLayer(g, 1, camX, camY - top, w, h);
            t2 = System.nanoTime();
            g.translate(0, top);
        } else {
            g.setClip(0, top, w, Hud.VIEW_HEIGHT);
            g.setColor(0);
            g.fillRect(0, top, w, Hud.VIEW_HEIGHT);
            g.translate(0, top);
            t0 = System.nanoTime();
            stage.drawLayer(g, 0, camX, camY, w, Hud.VIEW_HEIGHT);
            t1 = System.nanoTime();
            stage.drawLayer(g, 1, camX, camY, w, Hud.VIEW_HEIGHT);
            t2 = System.nanoTime();
        }
        DRAW_NS[0] += t1 - t0;
        DRAW_NS[1] += t2 - t1;
        int l = camX - 64, r = camX + w + 64, tp = camY - 96, b = camY + Hud.VIEW_HEIGHT + 96;
        for (Thing t : decor) drawThing(g, t, camX, camY, alpha, l, r, tp, b);
        for (Thing t : things) {
            if (t.o.kind == Kind.DECORATION || t.o.kind == Kind.RING) continue;
            drawThing(g, t, camX, camY, alpha, l, r, tp, b);
        }
        for (Thing t : rings) drawThing(g, t, camX, camY, alpha, l, r, tp, b);
        if (ghost != null && skin instanceof OriginalSonicSkin) ghost.draw(g, ((OriginalSonicSkin) skin).sprite(), timeFrames, alpha, camX, camY);
        // Sonic
        int fx = lerp(prevPX, player.xSub(), alpha) >> 8, fy = lerp(prevPY, player.ySub(), alpha) >> 8;
        // on a swing the player's feet are SWING_FEET below the hand, but the swing frames (the original's
        // animation 81) are drawn from the hand, as the original draws them from its chain link
        if (ride == RIDE_SWING) fy -= SWING_FEET;
        if (deadFrames < 0 || player.y() < camY + Hud.VIEW_HEIGHT + 64) {
            // ART: MOBILE JAVA: the 240x320 build's boost aura behind Sonic (docs/ART.md)
            if (player.isBoosting() && !player.isDead()) {
                unleashed.hdart.HdArt.boostAura(g, sonicAnim(), frames, fx - camX, fy - camY, pose.facingLeft ? 1 : 0);
            }
            skin.draw(g, pose, fx - camX, fy - camY);
        }
        if (shield && !player.isDead()) {
            g.setColor(0x80C0FF);
            g.drawArc(player.centerX() - camX - 15, player.centerY() - camY - 15, 30, 30, 0, 360);
        }
        if (invincible > 0 && (frames & 2) == 0) {
            g.setColor(0xFFFFA0);
            g.drawArc(player.centerX() - camX - 16, player.centerY() - camY - 16, 32, 32, frames * 12, 120);
            g.drawArc(player.centerX() - camX - 16, player.centerY() - camY - 16, 32, 32, frames * 12 + 180, 120);
        }
        // homing reticle: the target a jump press would home in on (Unleashed / Rush style feedback)
        if (!player.isOnGround() && !player.isDead() && ride == RIDE_NONE && player.homingTarget() < 0) {
            int id = homing.find(player.centerX(), player.centerY(), player.facingLeft(), tuning.homingRange, tmp);
            if (id >= 0) {
                int tx = tmp[0] - camX, ty = tmp[1] - camY, rr = 7 + ((frames >> 2) & 1);
                g.setColor(0xFFE000);
                g.drawLine(tx - rr, ty, tx - rr + 3, ty);
                g.drawLine(tx + rr, ty, tx + rr - 3, ty);
                g.drawLine(tx, ty - rr, tx, ty - rr + 3);
                g.drawLine(tx, ty + rr, tx, ty + rr - 3);
                g.drawArc(tx - rr + 1, ty - rr + 1, 2 * rr - 2, 2 * rr - 2, 0, 360);
            }
        }
        // scattered rings and effects
        OriginalSprite ringSprite = art.sprite(6);
        if (ringSprite != null) {
            for (int[] lr : loose) {
                if (lr[4] >= SCATTER_BLINK && (frames & 4) != 0) continue;
                ringSprite.paintAFrame(g, 8, (frames / 4) % 3, (lr[0] >> 8) - camX, (lr[1] >> 8) - camY + 6, 0);
            }
        }
        for (int[] e : effects) {
            art.sprite(e[0]).paintAFrame(g, e[1], e[5], e[2] - camX, e[3] - camY, 0);
        }
        drawDrownWarning(g, fx - camX, fy - camY);
        g.translate(0, -top);
        // HUD
        hudValues.lives = lives;
        hudValues.rings = ringCount;
        hudValues.timeMs = timeMs();
        int sp = Math.abs(player.isOnGround() ? player.groundSpeed() : (int) Math.hypot(player.velX(), player.velY()));
        hudValues.speedPercent = Math.min(100, sp * 100 / Math.max(1, tuning.boostSpeed));
        hudValues.boostPercent = player.boostEnergy() * 100 / Math.max(1, player.boostEnergyMax());
        hudValues.air = air;
        long t3 = System.nanoTime();
        if (mobileHud) {
            // the 240x320 build's HUD, with the same values (speed bar grows with the speed squared, as Classic's)
            g.setClip(0, 0, w, h);
            int sp100 = Math.max(0, Math.min(100, hudValues.speedPercent));
            int rc = Math.max(0, Math.min(999, ringCount));
            unleashed.hdart.MobileHud.paint(g, w, h, lives, unleashed.hdart.MobileHud.timeText(hudValues.timeMs),
                    "" + rc / 100 + rc / 10 % 10 + rc % 10, sp100 * sp100, 10000, hudValues.boostPercent, 100,
                    false, 0, 1, air, 20000, unleashed.hdart.HdArt.animClockMs());
        } else {
            hud.draw(g, w, h, hudValues);
        }
        DRAW_NS[3] += System.nanoTime() - t3;
        DRAW_NS[2] += t3 - t2;
        drawBestTime(g, w);
        if (goalFrames < 0 && status == RUNNING) dialog.draw(g, w); // not over the results
        if (Gameplay.debugOverlay) drawDebug(g, w, camX, camY);
    }

    /** The number the drown warning drew last, -1 for none (tests). */
    int lastDrownDigit = -1;

    /**
     * DROWN WARNING (unleashed.port.GameOptions), as ExtrasHooks.drawDrownWarning draws it for Classic: in the
     * last 12 s of air, 5..0 in the original's font in a bubble above Sonic ({@code x}, {@code feetY}: his
     * feet on screen, in the view's coordinates). Nothing with the option off.
     */
    private void drawDrownWarning(Graphics g, int x, int feetY) {
        lastDrownDigit = -1;
        if (!GameOptions.drownWarning || player.isDead() || art.font == null) return;
        int digit = GameOptions.drownDigit(air, AIR_FULL);
        if (digit < 0) return;
        int y = Math.max(GameOptions.BUBBLE_H / 2 + 1, feetY - GameOptions.RISE);
        GameOptions.drawBubble(g, x, y, digit);
        art.font.setPalette(0);
        art.font.drawString(g, String.valueOf(digit), x, y, 3);
        lastDrownDigit = digit;
    }

    /** The Extras best-time banner, as ExtrasHooks.drawLevelOverlay draws it for Classic: the first 4 s of a Time Attack run. */
    private void drawBestTime(Graphics g, int w) {
        if (!Extras.bestTimeBanner || !timeAttack || bestMs <= 0 || bestText == null) return;
        long t = timeMs();
        if (t >= 4000 || (t > 3200 && (t / 100) % 2 == 1)) return;
        int cx = w >> 1, y = Hud.VIEW_TOP + 34, halfW = 62;
        g.setColor(0x000000);
        g.fillRect(cx - halfW - 1, y - 8, halfW * 2 + 2, 17);
        g.setColor(0x1E5AD6);
        g.fillRect(cx - halfW, y - 7, halfW * 2, 15);
        art.font.setPalette(4);
        art.font.drawString(g, "BEST  " + bestText, cx, y, 3);
        art.font.setPalette(0);
    }

    /** Drawing time by part (layer 0, layer 1, objects and Sonic, HUD), ns, for the desktop perf report. */
    public static final long[] DRAW_NS = new long[4];

    private void drawThing(Graphics g, Thing t, int camX, int camY, int alpha, int l, int r, int tp, int b) {
        if (!t.alive || t.hidden || t.sprite == null) return;
        int x = lerp(t.prevX, t.x, alpha) >> 8, y = lerp(t.prevY, t.y, alpha) >> 8;
        if (x < l || x > r || y < tp || y > b) return;
        StageObject o = t.o;
        if (o.kind == Kind.OTHER && o.param(0, -1) == StageObject.BEHAVIOR_SWING) {
            final OriginalSprite s = t.sprite;
            final int headFrame = Math.min(t.aframe, s.aframeCount(0) - 1);
            drawSwing(x - camX, y - camY, swingAngle(t), Math.max(2, o.param(1, 5)),
                    (anim, frame, px, py) -> s.paintAFrame(g, anim, anim == SWING_HEAD_ANIM ? headFrame : frame, px, py, 0));
            return;
        }
        if (t.anim < 0 || t.anim >= art.animCount(o.originalKind)) return;
        t.sprite.paintAFrame(g, t.anim, Math.min(t.aframe, t.frames() - 1), x - camX, y - camY, t.flip ? 1 : 0);
    }

    private static int lerp(int a, int b, int alpha) {
        if (Math.abs(b - a) > (64 << 8)) return b;
        return a + (int) ((long) (b - a) * alpha >> 8);
    }

    private void drawDebug(Graphics g, int w, int camX, int camY) {
        g.setColor(0xFFFF00);
        String s1 = String.format(java.util.Locale.ROOT, "%s %s v%.2f a%d L%d", player.state(), player.animHint(),
                (player.isOnGround() ? player.groundSpeed() : player.velX()) / 256.0, player.angle(), player.layer());
        String s2 = "x" + player.x() + " y" + player.y() + " e" + player.boostEnergy() + (player.isBoostMode() ? " BM" : "")
                + (ride != 0 ? " ride" + ride : "") + (player.isDragFree() ? " nodrag" : "");
        g.drawString(s1, 2, 18, Graphics.TOP | Graphics.LEFT);
        g.drawString(s2, 2, 28, Graphics.TOP | Graphics.LEFT);
        // sensors: hitbox
        player.getHitbox(hit);
        g.setColor(0xFF00FF);
        g.drawRect(hit[0] - camX, hit[1] - camY + Hud.VIEW_TOP, hit[2], hit[3]);
    }

    // =========================================================================== getters

    public int status() { return status; }
    /** Logic time in ms (updates / 60). */
    public long timeMs() { return timeFrames * 1000L / 60; }
    public int rings() { return ringCount; }
    public int lives() { return lives; }
    public int enemies() { return enemyCount; }
    public int items() { return itemCount; }
    public Player player() { return player; }
    public Stage stage() { return stage; }
    Art art() { return art; }
    public int frames() { return frames; }
    public boolean reachedGoal() { return goalFrames >= 0; }
    public int ride() { return ride; }
    /** Checkpoints touched so far (route tools). */
    public int checkpointsReached() {
        int n = 0;
        for (Thing t : things) if (t.o.kind == Kind.CHECKPOINT && t.state != 0) n++;
        return n;
    }
    /** Which checkpoints are touched, one bit each in stage order, with their positions in {@code xy} (tools). */
    public long checkpointMask(java.util.List<int[]> xy) {
        long m = 0;
        int i = 0;
        for (Thing t : things) {
            if (t.o.kind != Kind.CHECKPOINT) continue;
            if (xy != null) xy.add(new int[] {t.o.x, t.o.y});
            if (t.state != 0) m |= 1L << i;
            i++;
        }
        return m;
    }

    /** Checkpoints in the stage. */
    public int checkpointCount() {
        int n = 0;
        for (Thing t : things) if (t.o.kind == Kind.CHECKPOINT) n++;
        return n;
    }
    /** Speed along the ridden path, px per frame (signed). */
    double rideSpeed() { return rideSpeed; }
    boolean hasShield() { return shield; }
    int cameraX() { return camera.x; }
    /** The camera's left edge (tools). */
    public int cameraXForTools() { return camera.x; }
    int cameraY() { return camera.y; }
    /** The original animation Sonic shows (debug and tests). */
    int sonicAnim() { return skin instanceof OriginalSonicSkin ? ((OriginalSonicSkin) skin).anim() : -1; }
    /** The collision the player runs on (the stage plus platforms and water runs). */
    CollisionMap collision() { return map; }

    /** Test hook: put the player somewhere. */
    void teleport(int x, int y) {
        respawnX = x;
        respawnY = y;
        spawnPlayer();
    }

    /** Test hook (also the desktop runner's "hurt" script command): set the ring count. */
    public void setRings(int n) { ringCount = n; }

    /** Test hook (also the desktop runner's "hurt" script command): hurt as by an enemy on the left. */
    public void hurtForTest() { hurtPlayer(true); }

    /** Test hook: kill the player. */
    void killForTest() { player.kill(); deadFrames = 0; }

    // =========================================================================== collision overlay

    /**
     * The stage's collision plus the moving platforms (TOP_ONLY boxes), crushers (SOLID) and the
     * water-run surfaces (TOP_ONLY while the player is fast enough). Platforms are not in the
     * stage's map, as the original keeps them as actors.
     */
    final class OverlayMap implements CollisionMap {
        private final CollisionMap base;
        private final List<int[]> water = new ArrayList<int[]>(); // x0, x1, y, min speed Q8
        int waterSpeed;

        OverlayMap(CollisionMap base) {
            this.base = base;
            for (StagePath p : stage.scriptedPaths()) {
                if (p.behavior == StageObject.BEHAVIOR_WATER_RUN) {
                    int x0 = Math.min(p.xs[0], p.xs[p.xs.length - 1]), x1 = Math.max(p.xs[0], p.xs[p.xs.length - 1]);
                    int min = PhysicsRunCheck.toAdvance(StageLoaderMinSpeed.MIN >> 8, tuning);
                    water.add(new int[] {x0, x1, p.ys[0] + 1, min});
                }
            }
        }

        @Override public int width() { return base.width(); }
        @Override public int height() { return base.height(); }

        @Override
        public int solid(int x, int y, int layer) {
            int v = base.solid(x, y, layer);
            if (v == SOLID) return v;
            for (int i = 0, n = solids.size(); i < n; i++) {
                Thing t = solids.get(i);
                if (t.solid != 0 && t.alive && !t.hidden && t.bw > 0 && x >= t.sl && x < t.sr && y >= t.st && y < t.sb) {
                    if (t.solid == SOLID) return SOLID;
                    v = TOP_ONLY;
                }
            }
            if (v == EMPTY) {
                for (int i = 0, n = water.size(); i < n; i++) {
                    int[] w = water.get(i);
                    if (x >= w[0] && x <= w[1] && y >= w[2] && y < w[2] + 4 && waterSpeed >= w[3]) return TOP_ONLY;
                }
            }
            return v;
        }
    }

    /** The water-run minimum speed of the stage format (8.8 px per tick). */
    static final class StageLoaderMinSpeed {
        static final int MIN = unleashed.advance.stage.StageLoader.WATER_RUN_MIN_SPEED_FIXED;
    }
}
