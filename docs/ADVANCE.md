# Advance mode

**Goal:** the day stages of Gameloft's Sonic Unleashed (2009, J2ME), rebuilt on a Sonic Advance–style
engine. That means momentum physics, real slopes and loops, rolling, spin dash and Advance-style
boost, all using the original game's graphics and stage layouts. The player can switch between
**Classic** (the default: the verified original code) and **Advance** (experimental) on the
launcher's OPTIONS screen (Android: OPTIONS > GAME > GAMEPLAY; PC: SETTINGS > GAME > GAMEPLAY).

Physics are tuned toward the Sonic Advance / Rush feel. The Sonic Advance 2 decompilation (SAT-R/sa2)
is a behaviour reference only: no code is copied from it.

## Rules
- **No game data in git, APKs or CI artifacts.** Stages are converted at run time from the player's
  own unpacked files (`files/game` on Android, or `--jar` on desktop). Screenshots and stage dumps go
  to /tmp only.
- Hand-written collision fixes (for example "tile shape 37 is a 45° slope") are our own metadata and
  may live in code. Never copy tile pixels or level bytes into source.
- **Clean room for SA2:** read the SAT-R/sa2 decomp and the Sonic Physics Guide
  (info.sonicretro.org) only to learn behavior and numbers. Write the code yourself. Copy no code from
  SAT-R/sa2, because it has no license that allows copying.
- Day stages only (Sonic). Night (Werehog) stages and bosses keep running on the Classic engine.
- The `game` module (the verified decomp) is never changed for Advance mode, except for hook points
  listed in docs/GAME-CHANGES.md.
- Commits end with `AI-assisted: Claude`.

## Layout
`advance/` is a pure Java module that depends on `:game` (and through it `:shim`):
- `unleashed.advance.stage`: StageLoader turns an original level into a `Stage`. A `Stage` has a
  `CollisionMap` (per-pixel, 2 layers), a list of `StageObject`s and a tile renderer.
- `unleashed.advance.physics`: the player engine (sensors, ground/air/roll states, moves). It depends
  only on `CollisionMap` and `Buttons`, and is unit-tested on synthetic maps.
- `unleashed.advance.game`: the stage runner (objects, camera, HUD, rendering, results). It joins
  the two packages above and hands control back to the original game's menus and story.

## Feel targets (Advance 2 / Rush)
Acceleration, top speed, friction, slope gravity, jump arc and variable jump height, rolling,
spin dash, the Advance 2 boost mode at top speed, and Unleashed's own ring-energy boost and homing
attack. All of these are tunable constants in one class (`physics.Tuning`), to be checked by
play-testing on real devices.

## Optional sprite pack (not implemented)
The original game has no rolling, spin-dash charge, skid or look-up frames for Sonic, so the
runner draws those moves with the nearest original frames. A fan sprite set exists:
"JAVA UNLEASHED SONIC IN S3A.I.R." (GameBanana mod 666301, by MC SONIC; sprites by Ichika Modding,
extra sprites by SuperPuckMan64). It extends Java Unleashed Sonic with full Sonic 3 A.I.R.-style
animations. Its license is CC BY-NC-ND 4.0, and "using parts in another mod" needs the author's
permission. So:
- never commit it, never bundle it in the APK;
- support it only as an optional pack that the player adds themselves (like the game jar), loaded at
  run time, with a clean fallback to the original frames;
- credit the authors in the launcher credits whenever it is loaded (the row is ready:
  `unleashed.launcher.Texts.spritePackLoaded`, false until a pack loader sets it).
Nothing is done with it without the authors' permission. Until then this stays a design note.

## Physics API
Package `unleashed.advance.physics` (pure Java, depends only on `CollisionMap` and `Buttons`).
Sonic Advance 2 numbers come from reading the behaviour of the SAT-R/sa2 decompilation
(`src/game/shared/stage/player.c`, `include/game/shared/parameters/characters.h`); the code is our own.

**Units.** Pixels, y grows downward. Internally Q8 fixed point (256 = 1 px; speeds in Q8 px/frame),
integer math only (the sine table and atan2 use StrictMath), so a run replays the same from the same
inputs. One `update` per frame at 60 Hz. Angles 0..255: 0 floor, 64 right wall (running up it),
128 ceiling, 192 left wall; positive ground speed moves along (cos a, -sin a).

**Position.** `x()`/`y()` is the *feet* point: the centre of the bottom of the body, on the surface.
Standing on flat ground whose top solid row is Y, `y() == Y`. On walls and ceilings "bottom" follows
the angle. `centerX()`/`centerY()` is the body centre, the pivot for drawing a rotated sprite.

```java
Player p = new Player(Tuning.advance());     // or Tuning.rush(); null = advance()
p.spawn(int x, int y);                        // feet position; lands on the first update
p.update(int buttons, CollisionMap map);      // Buttons bits

// getters
int x(), y(), xSub(), ySub();                 // feet, px / Q8
int centerX(), centerY(), centerXSub(), centerYSub();
int velX(), velY();                           // world velocity, Q8/frame (on ground: along the surface)
int groundSpeed();                            // Q8, signed, 0 in the air
int angle();                                  // 0..255, 0 in the air
Player.State state();                         // RUN AIR ROLL SPINDASH CROUCH LOOKUP BOOST HOMING HURT DEAD
Player.AnimHint animHint();                   // IDLE WALK RUN DASH ROLL JUMP SPRING FALL SKID CROUCH LOOKUP SPINDASH BOOST HOMING HURT DEAD
boolean facingLeft(), isOnGround(), isCurled(), isAttacking(), isBoostMode(), isBoosting(),
        isInvulnerable(), isDead();
int layer(), getLayer(), invulnerableFrames(), spinDashCharge(), boostEnergy(), boostEnergyMax();
void getHitbox(int[] out4);                   // left, top, width, height in px (rotated on walls)
int hitLeft(), hitTop(), hitWidth(), hitHeight();
int events(); boolean hasEvent(int bit);      // PlayerEvent bits of the last update (+ hooks since)
int lastHomingTarget(), homingTarget();       // ids from HomingTargets
Tuning tuning();

// hooks
void bounce(int vx, int vy);                  // enemy bounce: keeps the pose (curled stays curled)
void bounce(int vx, int vy, boolean springPose); // springs: springPose = true (uncurl, SPRING anim)
void launch(int vx, int vy);                  // dash panel (on ground, vy == 0: sets ground speed) / boost ring (air, DASH anim)
boolean hurt(boolean fromLeft);               // knockback; false while invulnerable/hurt/dead
void kill();                                  // death hop, falls through everything
void setLayer(int layer);                     // 0 or 1, for LAYER_SWITCH objects
void setHomingTargets(HomingTargets t);
void setRings(int rings);                     // SA2 acceleration / boost-mode tier
void addBoostEnergy(int amount); void setBoostEnergy(int energy); // ring-energy gauge, 0..boostEnergyMax
```
Speeds passed to `bounce`/`launch` are Q8 px/frame (`Tuning.q(10.0)` = 2560). `bounce`/`launch` with
`vy == 0` on the ground set the ground speed (horizontal springs also lock left/right 16 frames).
All of them re-arm the air actions (homing, air dash, air boost).

**HomingTargets** (the game implements it): `int find(int x, int y, boolean facingLeft, int range,
int[] out)` picks the target for an attack started at the player's centre and writes its centre;
returns an id or -1. `boolean position(int id, int[] out)` gives its current centre, or false when
gone. `HomingTargets.inCone(...)` is the standard cone (in front, at most 45 degrees above level,
within range). On `HOMING_HIT` the player has already bounced up (4.5 px/frame) and can home again;
the game only has to destroy or damage `lastHomingTarget()`.

**PlayerEvent bits:** JUMPED, LANDED, ROLL_START, SKID_START, SPINDASH_CHARGE, SPINDASH_RELEASE,
BOOST_START, BOOST_END, BOOST_MODE_START, HOMING_START, HOMING_HIT, AIR_DASH, HURT, DIED, BOUNCED,
LAUNCHED, HIT_WALL, SLIPPED, HIT_CEILING.

**Collision.** Floor sensors A/B at +/- width radius below the centre, a wall ray at the centre (6 px
above the feet on flat ground, so low steps block and steps up to 6 px are walked up), ceiling
sensors when rising, all in four angle modes (the map is rotated in 90 degree steps). The angle
comes from three height probes (centre and +/- 8 px); a reading that isn't a straight line within
4 px (a ledge or step) keeps the previous angle. TOP_ONLY pixels count only in floor mode, landing
from above or walking on them. Movement is split into substeps of at most 4 px. Outside the map is
solid, so the runner must `kill()` the player in bottomless pits itself. Steep ceilings (the upper
quarters of a loop) can be landed on from a jump; flatter ones bump your head.

**Moves.** Run (accel 8/256 up to top speed 6, more with rings), skid/turn (64/256), roll (DOWN
at 0.5 or more), crouch/look up, spin dash (DOWN + JUMP to charge, each press +2.0, release DOWN:
6.0 + 0.375 per level up to 9.0), variable jump (release early: rise capped at 3.0), Advance 2 boost
mode (after holding top speed for counter 8.0 at the acceleration rate, ~4.3 s at 0 rings and ~1 s at 150,
top speed becomes 12; ends below 4.5), Unleashed ring boost (BOOST press: 10 px/frame on the ground,
9 px/frame in the air with 20 frames of floating, drains 5 of 1000 per frame), homing attack (JUMP in
the air with a target, 9 px/frame) or air dash (no target, 6 px/frame), once per airtime.
Slipping: below 1.875 on a slope steeper than 50 degrees, left/right lock for 30 frames; on vertical
walls and ceilings you drop off.

**Debug.** `ShapeMap` builds synthetic maps (rects, ramps, rings, ASCII art). The test helper
`TrailPng` (advance/src/test) renders a map plus a path to `/tmp/<name>.png`;
`gradle -q :advance:test` writes `/tmp/adv-physics-*.png` for every scenario.

**Feel notes for the play-test.** All speeds are SA2's, in GBA pixels (240x160). If the original
Gameloft art is drawn at a different scale, scale speeds, gravity and radii together. Sonic's body is
12x28 px standing and 12x18 curled. The Rush preset is a guess, not sourced.

## Stage format
How the original stores a level, as read by the decomp (`Game.loadLevelStep`, steps 7-12 and
87-95), and how `unleashed.advance.stage.StageLoader` turns it into a `Stage`. Everything is read
at run time from the player's own files; nothing here is game data.

### Levels
`Game.stageTypeFlags` = {0, 256, 1, 1, 512|1, 2, 256|2, 512|2}: low byte = tileset (and music),
256 = Werehog (night), 512 = boss. Level pack = `"/" + (12 + levelIndex)`, tileset pack =
`"/" + (8 + tileset)`. Names come from the text pack `/EN`: zone `166 + tileset`, act `162 + n`.

| levelIndex | Stage | Kind | Size (px) | Day music (sound pack /3) |
| --- | --- | --- | --- | --- |
| 0 | Chun-Nan ACT 1 | **day** | 4000 x 560 | 7 |
| 1 | Chun-Nan ACT 2 | night (Werehog) | 4000 x 640 | (8) |
| 2 | Apotos ACT 1 | **day** | 2880 x 1280 | 6 |
| 3 | Apotos ACT 2 | **day** | 2880 x 1120 | 6 |
| 4 | Apotos boss | boss (Sonic) | 992 x 1408 | - |
| 5 | Spagonia ACT 1 | **day** | 2880 x 960 | 5 |
| 6 | Spagonia ACT 2 | night (Werehog) | 3920 x 800 | (8) |
| 7 | Spagonia boss | boss | 3200 x 256 | - |

`StageLoader.load` accepts only 0, 2, 3 and 5 (`StageLoader.DAY_STAGES`); `loadAny` is for tools.

### Packs
A pack is u16 entry count, u16 segment count, u16 first entry of each segment, then per segment
file (`/12`, `/12.1`, ...) an s32 table of absolute offsets. Each non-empty entry starts with one flag
byte that `readPackEntry` drops (`Pack.java`). Level pack entries:

| Entry | Content |
| --- | --- |
| 0 / 3 | layer 0 / 1 size: s16 columns, s16 rows (16 x 16 px tiles) |
| 1 / 4 | layer 0 / 1 tile ids, row-major, 255 = empty |
| 2 / 5 | layer 0 / 1 per-tile flip flags (bit 0 x, bit 1 y, bit 2 rotate) |
| 6 | not read |
| 7 | collision: 2 bits per layer-1 tile, 4 tiles per byte, low bits first |
| 8 | actor records: u8 word count n, then n s16 words `{kind, id, x, y, activation, p0, p1, ...}` |
| 9 | level tasks (tutorial texts); not used |

Layer 1 is the stage (it sets the map size, collision and camera limits). Layer 0 is a narrower
background layer (20 columns, same height) that the original repeats in x and y and scrolls 1:1
with the camera. Tilesets are sprites (entry 0 for layer 0, 1 for layer 1); a tile id is a frame
(or a module if the sprite has no frames), drawn by the decomp's own `Sprite` through
`AdvanceSpriteBridge` (the game classes are in Java's unnamed package, which named packages
cannot import, so one small class in that package bridges to them).

### Collision codes (entry 7)
| Code | Original meaning | Advance map |
| --- | --- | --- |
| 0 | nothing | EMPTY |
| 1 | solid from every side (`Actor.sampleTileCollisions`) | SOLID, both layers |
| 2 | deadly floor: the original kills on touch (`Player.checkLethalTileContact`); spike pits and pit bottoms | SOLID, plus a `HAZARD` {HAZARD_DEADLY_FLOOR, w, h} on top: the runner calls `kill()` |
| 3 | not solid in any reader; never used by the day stages | EMPTY |

Outside the map is solid in the original too. Empty stretches of the map's bottom row get a
`HAZARD` {HAZARD_PIT, w, 16} at the bottom edge so the runner can `kill()` there.

### Paths: the real ground
Most walkable surfaces (every slope, thin platforms, loops, quarter pipes) are not tiles at all:
they are path polylines in the actor records. Kind 100 is a path header (its activation word is
the **path flags**, its p0 the id of the first vertex), kind 101 a vertex (x, y, p0 = next vertex
id or -1; its activation word is the **segment flags** of the segment that starts there).
`Game.buildPathSegments` links them. The original snaps the player onto a segment when its
movement crosses it and then moves it along the line (`Player.tryAttachToPath`). A vertex is the
last empty pixel above the surface (the tiles under a flat path start one row lower).

Path flags: low 4 bits = path kind (1: segments carry a route tag), 0x800 hanging bar (Werehog),
0x1000 needs speed (water running: attach only above 13.5 px per tick, mostly horizontal, no jumping
off), 0x2000 auto spin (tube; unused by day stages), 0x4000 never attach, 0x8000 segment flags present.

Segment flags: low 4 bits = route tag (re-attach filter after a jump), 0x100 corkscrew (the zig-zag
spirals around a pillar; loop animations), 0x200 grind rail (anim 69, speed swings back when it
runs out), 0x400 slope rule for standing still, 0x800 accelerate (+448 instead of normal, on loop
sides and ramps), 0x1000 ignore the route tag, 0x2000 jump straight up off it (halves x speed),
0x4000 stronger slope gravity, 0x8000 upside down (loop tops; never attached from the air).

What `StageLoader` does with them:
- **Ground** (everything else): each segment becomes a band `BAND` = 16 px thick on its solid
  side. The solid side is found per run: flat segments that are not upside down are floors (solid
  below), and that handedness is kept along the run, so a loop's band is on its outside. Bands of
  segments up to 45 degrees are TOP_ONLY (the original's paths are one-way: you jump up through
  them); steeper or upside-down ones are SOLID. Corners are rounded first (`StageLoader.smooth`,
  at most 20 px each side, 6 pieces), because the original's joints jump up to 45 degrees at once
  and a sensor engine reads that as a wall. `Stage.groundPaths()` keeps the unrounded originals.
- **Grind rails** (0x200 runs), **corkscrews** (0x100 runs without 0x8000), **water runs**
  (path flag 0x1000), hanging bars (0x800) and tubes (0x2000) get **no geometry**. Each run is a
  `StagePath` in `Stage.scriptedPaths()` with an `OTHER` object at its first vertex,
  params {behavior, path index} (water run: + min speed 3449, 8.8 fixed px per 62 ms tick). The
  runner scripts them: snap the feet to the polyline and move along it.
- **Attach points**: a ground path whose first segment is steep and starts in mid air (level 2,
  x 142: a vertical climb that the player only reaches from a spring) gets an `OTHER`
  {BEHAVIOR_ATTACH, ground path index, 0, dirX*256, dirY*256} at that vertex. The runner should
  snap an airborne player that crosses it onto the path with ground speed along dir.

### Layers and loops
A loop is a ground run with a stretch that goes against the run's floor direction (the top).
The rising side before it is put on **layer 0 only**, the falling side after it on **layer 1
only**, the top and everything else on both. Three `LAYER_SWITCH` objects per loop, in this order:

| Switch | Where | Stage runs right: {params[2] moving right, params[3] moving left} | Stage runs left | params[4] |
| --- | --- | --- | --- | --- |
| entry | just outside the loop, on the floor it starts from | {0, 0} | {0, 0} | 0 |
| top | at the loop's highest point | {0, 1} | {1, 0} | 1 (grounded only) |
| exit | just outside the loop, on the floor it ends on | {0, 1} | {1, 0} | 0 |

So running the loop forward: layer 0 up the rising side, the top switches to 1, down the falling
side, past the exit back to 0; running it backward works too.

**LAYER_SWITCH params** {width, height, layerMovingRight, layerMovingLeft, groundedOnly,
loopStartX, loopStartY}: a rectangle `x - width/2 .. x + width/2`, `y - height .. y` (x, y = bottom
centre). Every frame the player's feet are inside it (and, if groundedOnly, it is on the ground):
velX > 0 sets `params[2]`, velX < 0 sets `params[3]`, velX == 0 changes nothing. Call
`player.setLayer(n)`. On the entry switch, params 5 and 6 are the point where the loop starts to
rise (-1 on the others). The player starts on layer 0.

Loop radii in the original: 55 to 64 px (11 loops in the day stages). Sonic's sprite is about 30 px
tall (idle frame 27 x 30, origin at the feet), so the art is at about SA2 scale.

### Objects (entry 8)
Record `{kind, id, x, y, activation, p0, p1, ...}`; for ground objects (x, y) is the base. Every
`StageObject` keeps `originalKind` (= its sprite index in pack `/7`), `originalAnim` (the variant p1;
p0 for kind 12; 0 for enemies), `originalFlip` (p0 != 0), `originalId`, and a touch box `boxX, boxY,
boxW, boxH` from the sprite's first collision rectangle (or its drawn bounds).

Speeds are the original's: pixels per 62 ms tick, with gravity 2 px per tick squared (jump 20.1,
run 7, boost top 22.75). To keep its heights and distances on the Advance engine multiply by
sqrt(g_advance / 2) (`PhysicsRunCheck.toAdvance`; 0.286 for gravity 42/256 px per frame squared).

| Kind | Original (runtime type) | Kind | params |
| --- | --- | --- | --- |
| 0, 19 | player | PLAYER_START | {facingLeft} |
| 1, 37 | launcher (65537); variant p1 = animation | 32-39: BOOST_RING, 40-47: DASH_PANEL, else SPRING (37 is the umbrella bounce pad, variant 2) | SPRING {vx, vy, variant, grounded (16, 20: stays on the ground), p5, p6}; DASH_PANEL / BOOST_RING {vx, vy, variant}; vx, vy = p2, p3 * 95 / 100 |
| 4, 39 | patrolling enemy (65542 / 65548) | ENEMY | {kind, variant, x0, y0, x1, y1 (patrol box, absolute), hits} |
| 38 | leaping enemy (65545) | ENEMY | same layout |
| 6 | collectible (65543); variant 8 ring, 0 ring bundle, 3 boost, 6 shield, 10 invincible, 13 life | RING / ITEM_BOX {reward} / DECORATION | repeats (p3 copies, p4, p5 step) are expanded |
| 7 | generic sprite; variant 3 = ring reward (52) | variant 0: DECORATION (the END sign), 3: OTHER {BEHAVIOR_RING_REWARD} | |
| 5, 8, 15, 16, 18, 22-24, 32, 33, 36 | generic sprite | DECORATION {variant} | 22 = arrow signs, 5 = vine leaves, 15 = corkscrew pillar marks |
| 41 | contact-animated (the start marker) | DECORATION | |
| 10 | swinging pole (42) | OTHER {BEHAVIOR_SWING, segments, palette, dir} | |
| 12 | moving / falling platform (44) | PLATFORM {PLATFORM_MOVING, axis, speed, wait, travel, variant} | not in the collision map |
| 13 | lift / air bubble (45) | PLATFORM {PLATFORM_LIFT, duration, variant} | |
| 26 | checkpoint (51) | CHECKPOINT | |
| 27 | crusher (53) | PLATFORM {PLATFORM_CRUSHER, x0, y0, x1, y1, axis, dir, speed} | |
| 28 | touch hazard (54) | HAZARD {HAZARD_TOUCH, variant} | |
| 102 action 3 | region trigger: complete the level | GOAL {x0, y0, x1, y1} | x, y = bottom centre of the region |
| 102, 103, 104 | region / task / state triggers (37, 38, 39) | OTHER {BEHAVIOR_TRIGGER, kind, action, w, h} | |
| 105 | level region (water) | OTHER {BEHAVIOR_WATER, w, h} | |
| 106 | camera region (40) | OTHER {BEHAVIOR_CAMERA_REGION, w, h, flags} | |
| 100, 101 | path header / vertex | (ground, scripted paths, see above) | |

Unmapped (no day stage uses them; they become OTHER {0, kind, variant}): 2, 3, 9, 11 (item box /
breakable, night), 14 and 30 (bosses), 17 (tether), 20 (enemy group), 21, 25 (moving hazard),
29, 31, 34, 35, 40.

### Coordinates
Pixels, y down, origin top-left of the stage. Object (x, y) is the base (feet) centre; for region
objects the bottom centre. A path vertex is the last empty row above the surface, so a player
standing on it in the physics engine (feet = top solid row) is at vertex y + 1.

### Tools
- `desktop stage-dump --jar game.jar [--level n] [--out /tmp/dir]`: whole-stage PNGs (tiles,
  collision layers, scripted paths, objects, walker route, physics bot trail) under /tmp only, and
  a console report (objects, walker, physics bot, every loop run with the real Player).
- `ReachabilityWalker`: a crude search (walk, step, fall, fixed jump arcs in the original's units,
  springs on touch, scripted paths, platform tops, loop shortcuts). `PhysicsRunCheck`: the real
  `Player` with a simple bot, and `runLoops` (every loop run at 7, 9, 11 px per frame).
- `StageLoaderTest` (advance/src/test) runs all of this when the jar is there and skips otherwise.

### Findings for the physics and the runner (from running the real Player on these maps)
- 10 of the 11 loops are run by the real Player from a 5-7 px/frame start (`runLoops`); the 11th
  (level 2, x 31-143) is entered from a spring in mid air and needs the runner (BEHAVIOR_ATTACH).
- From a standing start SA2's acceleration (8/256) is too slow for these stages: level 5's first
  loop is 260 px from the start. The stages are built for Unleashed's boost; without it the bot
  does not make the first loop.
- Converted spring speeds keep the original's heights, but SA2's air drag (while rising slower
  than 4 px/frame) eats the distance of flat launches: level 0's (-30, -10) spring before the
  goal (x 454) sends the player 250 px across a spike pit in the original and lands it in the pit
  here. Springs and boost rings should launch without air drag (or for a few frames).
- The bot (`PhysicsRunCheck.run`: hold a direction, jump at walls and gaps on flat ground, boost
  below 5 px/frame, spin dash / boost / run-up / turn when stuck) is a poor player; the walker
  is optimistic (it runs any ground path end to end). Read both as rough bounds.

## Runner (`unleashed.advance.game`)
`AdvanceStage` plays one `Stage`: one `step(buttons)` per 60 Hz update, `draw(g, w, h, alpha)` at any
width from 176 to 528 x 220, with the Classic port's bands (level view y 16 to 204, HUD bars above and
below). `AdvanceSession` wraps it for the game (`unleashed.port.Gameplay.DayStage`): keys, the pause
overlay and the timing. `AdvanceFactory` is what the game's hooks find by name (docs/GAME-CHANGES.md,
"Advance mode").

**Switch.** `unleashed.port.Gameplay.advance` (default true). Android: prefs file `gameplay`, key
`mode` = `advance` | `classic` (`GameplaySettings`), set on the launcher's OPTIONS > GAME > GAMEPLAY
row (until 0.3.0's test builds: OPTIONS' left soft key, "GAMEPLAY: ADVANCE"). Desktop: `--gameplay advance|classic|debug`
(`-Dunleashed.gameplay=...`); `debug` draws the engine's state, speed, angle, layer, energy and
hitbox over the stage.

**Keys** (MIDP codes, so touch, controllers and keys work unchanged): Up / 2 jump (homing attack in
the air), 1 / 3 jump left / right, 4 / 6 / d-pad run, 8 down (7 / 9 down-left / down-right: crouch,
roll, spin dash with jump), 5 / fire boost, * look up, right soft key pause (RESUME, RESTART, QUIT;
up / down and 5 or the left soft key choose). A tap shorter than one update still counts once.

**Pause with MENUS: NEW** (docs/GAME-CHANGES.md, "Settings in game"): the game's own restyled pause
menu instead of the overlay above. `AdvanceHooks` turns it on at the stage's start
(`DayStage.useGamePauseMenu(InGameSettings.enabled)`); the right soft key (or the app coming back from
the background) then freezes the stage (no updates, drawn at its last state) and asks the game for its
menu (`takePauseRequest`); `AdvanceHooks.levelUpdate` opens STATE_PAUSE_MENU (`Game.advanceOpenPauseMenu`).
The menu is the Classic stages' one: the stage dimmed behind, the navy panel with the stage name and
TIME / RINGS (the Advance numbers, `advanceMirror`), RESUME, RESTART, OPTIONS (QUICK OPTIONS: SOUND,
MUSIC, EFFECTS, HUD, TOUCH), HELP, MAIN MENU, EXIT. RESUME / BACK go back to level play, where the stage
carries on (`resume`: keys pressed in the menu don't count, keys still held do); RESTART (after "try
again?", or at once with QUICK RESTART) also restarts the Advance stage (`AdvanceHooks.restartFromPauseMenu`,
lives kept, as the overlay's RESTART); MAIN MENU and EXIT are the original's. With MENUS: ORIGINAL the
overlay is unchanged. Unit test: `AdvanceStageTest.gamePauseMenuFreezesAndResumes` (all four day stages);
checked on desktop on levels 0, 2, 3 and 5 (pause, QUICK OPTIONS with a live HUD change, resume, restart,
main menu), 176 and 391 wide.

**Timing.** At a 60 Hz display each frame is one update. At 120 Hz every second frame runs an update
and each frame is drawn half an update behind (camera, Sonic and moving objects interpolated), so
motion stays even. Other rates: updates follow the clock, frames interpolated. In the original
16 fps pacing the game is switched to 60 fps for the stage. The stage clock is logic time
(updates / 60).

**Sonic** is drawn with the original frames (`SonicSkin`, `OriginalSonicSkin`): the decomp's
animation numbers (Player.java ANIM_*), the original frame times, running animations faster with the
speed. On slopes and loops the original's own pre-rotated frames are used (walk 17-24, run 26-33,
dash 35-42: 8 rotations 40 degrees apart, picked from the surface angle like the original's
slopeStep, mirrored for facing left), so no rotation code is needed. Hints without original frames:
FALL keeps the run frames, LOOKUP uses anim 1, ROLL / JUMP / HOMING the spin ball 6, SPINDASH 7,
SKID 12 / 13, BOOST 68 (the boost frames with the streak), springs the launcher's pose (52-59,
boost rings 60-66), rails the grind ball 69, lifts 160, swings 81. `SonicSkin` is the interface for
an optional sprite pack (not implemented: waiting for the authors' permission).

**Camera** (SA2 / Rush style): look-ahead eased toward 16 x the speed (at most 3/8 of the view:
66 px at 176, 198 at 528; eased twice as fast while it grows, so a boost start is seen in time),
vertical lag (6 px per frame on the ground or the fall speed, a 32 px band in the air), look up /
crouch pan after 0.75 s, inside the stage and inside a CAMERA_REGION while in it. Measured with
`desktop advance --perf` (updates of track visible ahead at 8 px per update or more): 528 wide
30-37 before, 34-37 after; 176 wide 10-13 before, 12-15 after (the original's 176 view leads 32 px).

**HUD**: the original's (pack /5 entry 2, font pack /2), laid out like Game.drawLevelAndHud: lives,
timer, ring counter, speed meter (full at the boost speed), boost gauge, air countdown under water;
spread on wide screens like the Classic port. The parts that never change are drawn once per screen
size into two see-through images (`Hud.cache`).

**Dialogs** (the level tasks, pack entry 9, `stage.LevelTasks`): the day stages' tasks hold the
story talk (Sonic and Chip at the start of each act, a few lines each) and cutscene camera moves.
A task trigger (kind 103, action 0, task p6) that the player's feet enter starts its task once; its
Sonic / Chip / Eggman lines are shown in the original's dialog box (white rounded box over the top
41 px, speaker in yellow, two lines a page, Game.showTaskDialog / drawTaskDialogPanel) while the
play goes on: each page stays 1.5 s plus 50 ms a letter (at most the task's wait, 220 updates).
The original stops the player and waits for 5 on each page; for an Advance stage that breaks the
run, so we chose not to. Camera moves, task sprites and input blocks are skipped.

**Objects.**
- Rings: collected by touch, +10 energy each. Hurt with rings: up to 32 scatter (16 at 4 px/frame,
  the rest at 2), bounce, can be collected after 64 frames, gone after 256 (blinking from 192). Hurt
  without rings: shield used, else death. Big ring (RING_REWARD): scatters 10.
- Springs / dash panels / boost rings: the original's per-tick speeds through
  `PhysicsRunCheck.toAdvance`; springs `bounce` (ground springs 16 / 20 set the ground speed), dash
  panels and boost rings `launch`; all drag-free until landing (`Tuning.launchWithoutDrag`). The
  launcher plays its own fired animation (variant + 8).
  A floor dash panel (variants 40 and 44) touched in the air by a player more than 4 px under the ground it
  stands on (sprung up past it from below) puts the player on that ground first, 10 px past the panel's far
  edge, as the original's `dropUntilGroundContact` does; a grind rail counts as ground (the original's ground
  is its paths). Without it the launch ran under the ledge: Apotos act 1's last spring (#54) and panel #86
  sent Sonic round the boost rings and back onto the spring for ever, never reaching the goal on the rail
  (Classic: the rail and the goal, with no button pressed). `DashPanelDropTest`.
- Item boxes (monitors): opened on touch, as the original collects every reward on contact
  (Actor.updateCollectibleState); a curled player falling on one bounces (the Advance monitor feel).
  The original's rewards (5 rings, +300 energy, shield, invincibility 744 frames, 1-up).
- Enemies move by the original's rules (Actor.updatePatrollingEnemy, updateLeapingEnemy): the
  robot and the crab patrol their box 48 px in from each side at 2 px per tick (0.54 px per update),
  play the turn animation at the ends, and when the player is in the box, ahead and within 80 px,
  wind up and charge at 6 px per tick for up to 80 px; p0 = 1 faces left. The fish waits until the
  player is in its box, then leaps 110 px and falls back in 1.3 s. Destroyed by an attack (bounce
  up when falling), hurt the player otherwise; homing targets with item boxes.
- Checkpoints: touched by the post's sprite box (it hangs 45 px down from the object's point, as
  the original's actor contact); respawn at the post's foot with the clock at the checkpoint's time,
  rings 0, energy 300.
  Lives: as the original (dying with 0 left fails the stage).
- Goal region: the clock stops, Sonic runs on for 100 frames, then CLEARED.
- LAYER_SWITCH exactly as documented above; HAZARD deadly floor / pit: `kill()` (not while riding a
  path over it); touch hazard: `hurt()` with the frame's own collision rect.
- PLATFORM moving: waits, travels, waits, comes back (times and speeds converted by real time),
  TOP_ONLY box in a collision overlay, carries a standing player. Its solid top is the collision
  rectangle of the frame it shows, and stood on it plays its touched animation (variant + 1, then
  variant + 2, Actor.updateMovingPlatform): the stepping stones of the water stages (variant 3)
  crumble 1.6 s after the player steps on, let the player drop for 0.8 s and come back. They plug
  the shafts into Apotos 2's water (a 6 px gap the original's point-sized player can't use either:
  it drops when the stone crumbles). Variants 15 and 21 break for good. Lift (air bubble): carries the
  player up (the original's 8 px per update) until its time runs out or jump; pops and comes back.
  Crusher: SOLID box bouncing in its rectangle; crushes a player caught inside.
- Scripted paths: grind rails (snap when landing within 8 px, slope gravity, a little friction,
  boost speeds up, jump off, leave at the ends); corkscrews (carried end to end at the entry speed);
  water runs (a TOP_ONLY surface while running faster than the original's 13.5 px per update,
  converted); BEHAVIOR_ATTACH (snapped to the ground path, carried up until it is runnable).
- Swings (Actor.updateSwingingActor): the chain (segments x 9 px) turns at a constant 12.5 degrees
  per tick between +-75 degrees and turns back at once (one swing each way in 1.49 s); grabbed in
  the air near its end. Jump: the original's release (Player.updateSwinging), straight up at 21.9 px
  per tick, +-2.6 with left / right, flung out at 7 near the ends; scaled by sqrt(g / 4) for the
  jump gravity, so heights and distances match. Drawn as the original's Actor.drawChain (and the
  240x320 build's, the same code): the flower head, then one bead a link, the first 9 px straight
  below the head, the next ones 9 px along the angle with the original's bend; nothing at the end
  (the swing sprite's animation 2 is another object, the blue hoop of Spagonia's night stage; until
  0.3.0 it was drawn at the end of every swing). Sonic's swing frames (animation 81) are drawn from
  the chain's end, where their hand is; his box hangs 30 px lower (`SwingDrawTest`).
- Boost rings: the player is put at the ring's centre (as the original); rings with the flags
  p5 = p6 = 1 (most of them: Player AIR_NO_GRAVITY | AIR_NO_CONTROL_*) throw it in a straight line at
  the ring's speed converted by real time, with no gravity and no control, until it lands, hits a
  wall or a ceiling or another launcher (`Player.launchStraight`, at most 3 s); the others as springs.
- Water regions: water physics (`Player.setUnderwater`, `Tuning.underwater`, the Sonic Physics
  Guide's ratios): acceleration, friction, top speed and rolling friction halved, gravity x 2/7
  (0.0625 / 0.21875), jump 3.5 / 6.5 and its early-release cap halved, hurt knockback halved; diving
  in from the air halves the horizontal speed and quarters the vertical, leaving while rising
  doubles the rise; the Unleashed boost, springs and the homing attack are unchanged. Splash
  (Sonic anim 165) at the surface. Air countdown as the original's: 20000 drained by two thirds of
  the frame time, so 30 s; refilled by lifts and by leaving the water.
- The player is kept inside the stage horizontally and dies below its bottom (the original keeps
  it in the camera bounds; this only catches launches or rides that end outside).
- Task triggers start the dialogs (see Dialogs); the other triggers do nothing yet.

**Sound effects** go to `Extras.sfx` (played only with the SOUND EFFECTS extra on and the game's sound
on): jump, ring, ring loss, boost, spring (all launchers), homing, homing hit, enemy, item (boxes,
checkpoints, lifts), hurt (shield), spin dash, death. The music is the original's (the level's MIDI,
started by the game's own level music code, so it follows the sound choice and the music volume).

**Second screen** (Duo): the Advance numbers are copied into the original's player and clock every
update, so `StatusReport` / `unleashed.port.StageStatus` report them like the Classic ones.

### Tuning for these stages (`Tuning.unleashed()`, the Advance mode default)
| Value | SA2 (`advance()`) | `unleashed()` | Why |
| --- | --- | --- | --- |
| ringAcceleration | 8, 12, 14, 16, 18 /256 | 16, 18, 20, 22, 24 /256 | Level 5's first loop is 260 px from the start: 5 px/frame is reached in 80 frames / 230 px (SA2: 160 frames / 650 px). Unleashed's own run reaches top speed in about 1.8 s. |
| launchWithoutDrag | false | true | Level 0's flat spring before the goal must clear a 250 px spike pit, as in the original. |
| boostDrain | 5 | 3 | A full gauge (1000) lasts 5.6 s, like the original's meter (100 updates of 62 ms). |
| boostStartMin | 50 | 20 | Short boosts with a nearly empty gauge, like the original. |
| boostKickSpeed | 6.0 | 7.0 | The boost is the move for starting fast and for loops. |
| gauge at start / per ring / boost item | | 300 / 10 / 300 | The original's meter x 10 (30, 1, 30 of 100). |
Everything else (gravity, jump, slopes, rolling, spin dash, boost mode, homing) is unchanged SA2 /
our Unleashed moves. Tests: `UnleashedTuningTest`.

### Testing
- `desktop advance --jar game.jar --level n [--bot | --bot-route | --script file] [--frames n]
  [--shot-every n | --shots a,b] [--sheet] [--size WxH] [--debug] [--log] [--start x,y] --out /tmp/...`:
  plays one stage update by update without the rest of the game (deterministic), writes shots, a
  contact sheet, `trail.png` (the run over the whole stage) and, with `--log`, the launchers, rides,
  checkpoints and deaths. Scripts use play.sh's commands with times in game seconds. `<t> hurt n`
  hurts the player holding n rings (as an enemy's touch).
- `desktop sprite-sheet --jar game.jar --pack /7 --entry 0 --out /tmp/x.png`: every animation of an
  original sprite (for finding animation numbers).
- In the whole game: `-Dunleashed.advance.test=goal|fail|bot` (desktop only) jumps to the goal after
  2 s, loses every life, or lets the bot play, to check the hand-off to results and the story.
- `AdvanceStageTest` (object logic on synthetic stages with the original art; skipped without the
  jar), `SessionTest` (keys), `RouteRecordingTest` (the route proofs), `ChunkCacheTest`, `LevelTasksTest`.
- `desktop route-search --jar game.jar --level n --explore --all-checkpoints --out /tmp/...` finds a route
  (see "Polish pass"); `--simplify`, `--verify` and `--robust [--shift n]` take `--from rec`; `--explore --from rec
  --prefix n` searches on from the recording's first n updates (to repair a route after a change).
- `desktop advance ... --perf [--no-chunks]`: draw time per frame (and by part) and the camera look-ahead.

### Status after the first runner pass (desktop, bot)
- The whole hand-off works on desktop: menu, story, a day stage in Advance, the results (time, trick and
  ring bonus from the Advance numbers), the next stage (night, Classic); the failed screen and its
  restart; Time Attack (result and record); Quit from the Advance pause overlay.
- Level 0 (Chun-Nan 1): from the last two checkpoints the bot reaches the goal (the spring at x 454 clears
  the spike pit). From the start it runs the rails, the first loop, the drums and the right edge, then
  circles the bottom-right loop: a spring there needs steering onto a ledge, which the bot does not do.
- Levels 2, 3 and 5: the bot passes the first loop of level 5 from a standing start without boosting,
  and the start of each stage, but gets stuck where the way on needs a choice (a dash panel or spring
  pointing back, wall-spring shafts, platform hops over spikes). The walker says every stage can be
  finished; a human play-test is the real check.
- Not done then: tutorial texts, water physics, the Time Attack ghost and best-time banner (all done
  in the polish pass below), music in the stand-alone desktop runner, the optional sprite pack loader.

### Polish pass (route proofs, behaviour from the original's code, performance)
**Route proofs.** Every day stage can be finished on the Advance engine through every checkpoint without
losing a life. `RouteRecordingTest` replays one button recording per stage
(`advance/src/test/resources/unleashed/advance/routes/level<n>.rec`: update numbers and button letters only,
format in `InputRecording`) and checks CLEARED, every checkpoint and no death (skipped without the jar):

| Stage | Recording | Stage clock | Button changes | Closed-loop slack (3 / 6 updates off) |
| --- | --- | --- | --- | --- |
| 0 Chun-Nan 1 | 1313 updates | 0:21.66 | 27 | 100% / 100% |
| 2 Apotos 1 | 2635 | 0:43.80 | 69 | 92% / 88% |
| 3 Apotos 2 | 6168 | 1:42.80 | 156 | not measured again |
| 5 Spagonia 1 | 3090 | 0:51.50 | 94 | not measured again |

Since the floor dash panel fix (Objects, dash panels) the Apotos 1 recording ends 0.11 s sooner, and the
Apotos 2 and Spagonia 1 ones were searched again from updates 2700 and 1860 (`--explore --from rec --prefix n`;
they were 6582 updates / 1:49.70 and 2813 / 0:46.88). Their old routes were launched under a ledge by a spring
and a dash panel above it (Apotos 2 #46 / #222, Spagonia 1 #74 / #67), which the original does not do: the
panel puts the player on its rail.

The recordings were found by `desktop route-search --explore --all-checkpoints` (Go-Explore: an archive of
the fastest state reaching each 32 px cell, layer and speed band, with deep copies of the whole runner,
`StateCopy`; inputs are held for 10 updates, a sixth of a second, from run / boost / jump / roll / spin dash
choices) and simplified (`--simplify`: button changes that make no difference dropped). A search-made route
is not a human's: its open-loop timing is often frame-exact (shifting one change breaks what follows, because
the rest of the recording stays fixed). So `--robust` measures closed-loop slack the way a person plays: each
button change made 3 (or 6) updates early or late, then a short search (300 tries, about 15 s of play) must
get back onto the route (a place it reaches 2 s later, with as many checkpoints) or to the goal without a
death. The misses cluster at real platforming: spike pits hopped on moving or crumbling platforms (Apotos 1
start and its water), the underwater section of Apotos 2, the swing and ring chains of Spagonia 1.
Tools: `desktop advance --rec file` replays a recording (shots, sheet, trail, `--log`), `route-search
--verify` checks one, `--beam` is an older route-following beam search.

**Fixed on the way** (each blocked or bent a route; all from the original's code):
- Apotos 2 could not be finished: the shafts into its water are plugged by stepping stones (moving
  platforms, variant 3) with 6 px gaps. The original's stones crumble 1.6 s after they are stood on
  (touched animation 4, no collision rectangle on its last frame); now they do here too.
- Spagonia 1 could not get every checkpoint: checkpoints were touched around their point as if it were the
  post's foot; the post hangs 45 px down from it (its sprite box), so the floor-level one at (1123, 499) was
  out of reach. Now the box is used, as the original's actor contact.
- The player could leave the stage sideways or fall under it (a launch or a ride ending outside); it is now
  kept inside and dies below.
- Boost rings, swings, enemies, item boxes and water as listed under Objects above.

**Feel changes** (no `Tuning.unleashed()` value changed; new: `Tuning.underwater`):
- Camera look-ahead up to 3/8 of the view and twice as fast while growing (numbers under Camera).
- Springs and dash panels: checked against the original; their conversion already keeps the original's
  heights (apex v^2 / 4 px for v px per tick at 2 px per tick squared; ours within the frame step, about 7%)
  and the original skips air drag and its 7 px per tick cap above that speed, which `launchWithoutDrag`
  matches. Lifts (8 px per tick, 2 x duration), moving platforms (speed, wait) were already the original's.
- Swings: +-75 degrees at a constant speed and the original's release (was a +-50 degree sine with a
  tangential throw). Boost-ring chains fly straight (were gravity arcs). Enemies charge (they only patrolled).

**Performance** (`desktop advance --perf`, 528 x 220, route recordings; `--no-chunks` for the tile path):

| | before | after |
| --- | --- | --- |
| JIT desktop, mean draw | 0.21-0.22 ms (median 0.20-0.23) | 0.09-0.14 ms |
| `-Xint` (slow phone stand-in), mean draw | 7.0-7.1 ms | 1.4-1.7 ms |
| `-Xint`, HUD / stage tiles / background | 3.0 / 0.56 / 1.29 ms | 0.19-0.23 / 0.17-0.23 / 0.17-0.21 ms |

What did it: the HUD's fixed parts (the bars, drawn as many clipped repeats on wide screens) cached per
screen size; the two tile layers drawn from 128 px chunks (LRU of 64, made over black and white to keep the
tiles' transparency exactly; `ChunkCacheTest` checks the same picture); and in the shim (same pixels, the
Classic hashes of `:desktop:test` pass) images whose pixels are all fully opaque or fully transparent are
copied a whole opaque run at a time, and `fillRect` copies its first row instead of filling each one.

**For the device play-test:** human timing at the closed-loop misses above (are the spike hops over
crumbling stones in Apotos 1 and 2 fair at 176 wide?); the water feel (SPG's floatiness vs the original's
gentler 0.8 x gravity); non-blocking dialogs over the timer for their few seconds; the Advance ghost and
best-time banner (unit-tested and drawn on desktop, not seen in a real Time Attack menu run); chunk and HUD
caches' memory on old phones (4 MB of chunks); frame time on a real slow phone.
